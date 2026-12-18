/*
 * Copyright (c) 2017 LingoChamp Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.liulishuo.okdownload.core.download

import androidx.annotation.RestrictTo
import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.breakpoint.DownloadStore
import com.liulishuo.okdownload.core.connection.DownloadConnection
import com.liulishuo.okdownload.core.dispatcher.CallbackDispatcher
import com.liulishuo.okdownload.core.exception.InterruptException
import com.liulishuo.okdownload.core.file.MultiPointOutputStream
import com.liulishuo.okdownload.core.interceptor.BreakpointInterceptor
import com.liulishuo.okdownload.core.interceptor.FetchDataInterceptor
import com.liulishuo.okdownload.core.interceptor.Interceptor
import com.liulishuo.okdownload.core.interceptor.RetryInterceptor
import com.liulishuo.okdownload.core.interceptor.connect.CallServerInterceptor
import com.liulishuo.okdownload.core.interceptor.connect.HeaderInterceptor
import java.io.IOException
import java.util.concurrent.ExecutorService
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class DownloadChain private constructor(
    val blockIndex: Int,
    val task: DownloadTask,
    val info: BreakpointInfo,
    val cache: DownloadCache,
    val downloadStore: DownloadStore
) : Runnable {

    @VisibleForTesting
    val connectInterceptorList: MutableList<Interceptor.Connect> = ArrayList()

    @VisibleForTesting
    val fetchInterceptorList: MutableList<Interceptor.Fetch> = ArrayList()

    @VisibleForTesting
    var connectIndex = 0

    @VisibleForTesting
    var fetchIndex = 0

    var responseContentLength = 0L

    @Volatile
    private var connectionField: DownloadConnection? = null

    @VisibleForTesting
    var noCallbackIncreaseBytes = 0L

    @VisibleForTesting
    @Volatile
    var currentThread: Thread? = null

    private val callbackDispatcher: CallbackDispatcher = OkDownload.with().callbackDispatcher

    fun cancel() {
        if (finished.get()) return
        val currentThread = currentThread ?: return

        currentThread.interrupt()
    }

    var connection: DownloadConnection?
        @Synchronized get() = connectionField
        @Synchronized set(connection) {
            connectionField = connection
        }

    fun setRedirectLocation(location: String?) {
        cache.redirectLocation = location
    }

    val outputStream: MultiPointOutputStream
        get() = cache.outputStream

    @Synchronized
    @Throws(IOException::class)
    fun getConnectionOrCreate(): DownloadConnection {
        if (cache.isInterrupt) throw InterruptException.SIGNAL

        var connection = connectionField
        if (connection == null) {
            val url = cache.redirectLocation ?: info.url

            Util.d(TAG, "create connection on url: $url")

            connection = OkDownload.with().connectionFactory.create(url)
            connectionField = connection
        }
        return connection
    }

    fun increaseCallbackBytes(increaseBytes: Long) {
        noCallbackIncreaseBytes += increaseBytes
    }

    fun flushNoCallbackIncreaseBytes() {
        if (noCallbackIncreaseBytes == 0L) return
        if (cache.isUserCanceled) {
            // upstream #125: taskEnd(CANCELED) may already be dispatched, a progress callback
            // after it would recreate the listener model.
            noCallbackIncreaseBytes = 0
            return
        }

        callbackDispatcher.dispatch().fetchProgress(task, blockIndex, noCallbackIncreaseBytes)
        noCallbackIncreaseBytes = 0
    }

    @VisibleForTesting
    @Throws(IOException::class)
    fun start() {
        val dispatcher = OkDownload.with().callbackDispatcher
        // connect chain
        val retryInterceptor = RetryInterceptor()
        val breakpointInterceptor = BreakpointInterceptor()
        connectInterceptorList.add(retryInterceptor)
        connectInterceptorList.add(breakpointInterceptor)
        connectInterceptorList.add(HeaderInterceptor())
        connectInterceptorList.add(CallServerInterceptor())

        connectIndex = 0
        val connected = processConnect()
        if (cache.isInterrupt) {
            throw InterruptException.SIGNAL
        }

        dispatcher.dispatch().fetchStart(task, blockIndex, responseContentLength)
        // fetch chain
        val fetchDataInterceptor = FetchDataInterceptor(
            blockIndex, connected.getInputStream(),
            outputStream, task
        )
        fetchInterceptorList.add(retryInterceptor)
        fetchInterceptorList.add(breakpointInterceptor)
        fetchInterceptorList.add(fetchDataInterceptor)

        fetchIndex = 0
        val totalFetchedBytes = processFetch()
        dispatcher.dispatch().fetchEnd(task, blockIndex, totalFetchedBytes)
    }

    fun resetConnectForRetry() {
        connectIndex = 1
        releaseConnection()
    }

    @Synchronized
    fun releaseConnection() {
        val connection = connectionField
        if (connection != null) {
            connection.release()
            Util.d(
                TAG, "release connection " + connection + " task[" + task.id +
                    "] block[" + blockIndex + "]"
            )
        }
        connectionField = null
    }

    @Throws(IOException::class)
    fun processConnect(): DownloadConnection.Connected {
        if (cache.isInterrupt) throw InterruptException.SIGNAL
        return connectInterceptorList[connectIndex++].interceptConnect(this)
    }

    @Throws(IOException::class)
    fun processFetch(): Long {
        if (cache.isInterrupt) throw InterruptException.SIGNAL
        return fetchInterceptorList[fetchIndex++].interceptFetch(this)
    }

    @Throws(IOException::class)
    fun loopFetch(): Long {
        if (fetchIndex == fetchInterceptorList.size) {
            // last one is fetch data interceptor
            fetchIndex--
        }
        return processFetch()
    }

    @VisibleForTesting
    val finished = AtomicBoolean(false)

    val isFinished: Boolean
        get() = finished.get()

    override fun run() {
        if (isFinished) {
            throw IllegalAccessError("The chain has been finished!")
        }
        currentThread = Thread.currentThread()

        try {
            start()
        } catch (ignored: IOException) {
            // interrupt.
        } catch (e: RuntimeException) {
            // upstream #238 #340: an unexpected RuntimeException must end the task as ERROR
            // instead of being swallowed by the executor and reported as COMPLETED.
            Util.w(TAG, "block[$blockIndex] of task[${task.id}] failed with unexpected $e")
            cache.catchException(IOException(e))
            // the block may have failed before it got a stream; let the sync thread know it
            // won't write anymore (same as RetryInterceptor does for IOException).
            try {
                outputStream.catchBlockConnectException(blockIndex)
            } catch (ignored: RuntimeException) {
            }
        } finally {
            finished.set(true)
            releaseConnectionAsync()
        }
    }

    @VisibleForTesting
    fun releaseConnectionAsync() {
        EXECUTOR.execute(releaseConnectionRunnable)
    }

    private val releaseConnectionRunnable = Runnable { releaseConnection() }

    companion object {
        private val EXECUTOR: ExecutorService = ThreadPoolExecutor(
            0, Int.MAX_VALUE,
            60, TimeUnit.SECONDS, SynchronousQueue(),
            Util.threadFactory("OkDownload Cancel Block", false)
        )

        private const val TAG = "DownloadChain"

        @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        fun createChain(
            blockIndex: Int,
            task: DownloadTask,
            info: BreakpointInfo,
            cache: DownloadCache,
            store: DownloadStore
        ): DownloadChain = DownloadChain(blockIndex, task, info, cache, store)
    }
}
