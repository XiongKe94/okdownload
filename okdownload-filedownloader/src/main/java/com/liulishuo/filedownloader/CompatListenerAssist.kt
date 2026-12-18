/*
 * Copyright (c) 2018 LingoChamp Inc.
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

package com.liulishuo.filedownloader

import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.liulishuo.filedownloader.exception.FileDownloadNetworkPolicyException
import com.liulishuo.filedownloader.exception.FileDownloadOutOfSpaceException
import com.liulishuo.filedownloader.exception.FileDownloadSecurityException
import com.liulishuo.filedownloader.util.FileDownloadUtils
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.exception.DownloadSecurityException
import com.liulishuo.okdownload.core.exception.NetworkPolicyException
import com.liulishuo.okdownload.core.exception.PreAllocateException
import java.util.concurrent.Executor
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class CompatListenerAssist internal constructor(
    private val callback: CompatListenerAssistCallback,
    private val uiHandler: Handler = Handler(Looper.getMainLooper())
) {

    var isResumable: Boolean = false

    var etag: String? = null

    @VisibleForTesting
    val taskConnected: AtomicBoolean = AtomicBoolean(false)

    var exception: Exception? = null
        private set

    var isReuseOldFile: Boolean = false
        private set

    fun taskStart(task: DownloadTask) {
        val downloadTaskAdapter = FileDownloadUtils.findDownloadTaskAdapter(task) ?: return
        val soFarBytes = downloadTaskAdapter.soFarBytesInLong
        val totalBytes = downloadTaskAdapter.totalBytesInLong
        callback.pending(downloadTaskAdapter, soFarBytes, totalBytes)
        callback.started(downloadTaskAdapter)
    }

    fun connectStart(task: DownloadTask) {
        if (taskConnected.compareAndSet(false, true)) {
            val downloadTaskAdapter = FileDownloadUtils.findDownloadTaskAdapter(task) ?: return
            val soFarBytes = downloadTaskAdapter.soFarBytesInLong
            val totalBytes = downloadTaskAdapter.totalBytesInLong
            downloadTaskAdapter.progressAssist!!.initSofarBytes(soFarBytes)
            downloadTaskAdapter.progressAssist!!.calculateCallbackMinIntervalBytes(totalBytes)
            callback.connected(downloadTaskAdapter, etag, isResumable, soFarBytes, totalBytes)
        }
    }

    fun fetchProgress(task: DownloadTask, increaseBytes: Long) {
        val downloadTaskAdapter = FileDownloadUtils.findDownloadTaskAdapter(task) ?: return
        downloadTaskAdapter.progressAssist!!
            .onProgress(downloadTaskAdapter, increaseBytes, callback)
    }

    fun taskEnd(task: DownloadTask, cause: EndCause, realCause: Exception?) {
        val downloadTaskAdapter = FileDownloadUtils.findDownloadTaskAdapter(task) ?: return
        downloadTaskAdapter.progressAssist!!.clearProgress()
        exception = realCause
        when (cause) {
            EndCause.PRE_ALLOCATE_FAILED, EndCause.ERROR ->
                handleError(downloadTaskAdapter, realCause)

            EndCause.CANCELED -> handleCanceled(downloadTaskAdapter)
            EndCause.FILE_BUSY, EndCause.SAME_TASK_BUSY ->
                handleWarn(downloadTaskAdapter, cause, realCause)

            EndCause.COMPLETED -> handleComplete(downloadTaskAdapter)
        }
        onTaskFinish(downloadTaskAdapter)
    }

    @VisibleForTesting
    fun handleWarn(
        downloadTaskAdapter: DownloadTaskAdapter,
        cause: EndCause?,
        realCause: Exception?
    ) {
        Util.w(TAG, "handle warn, cause: " + cause + "real cause: " + realCause)
        callback.warn(downloadTaskAdapter)
    }

    @VisibleForTesting
    fun handleCanceled(downloadTaskAdapter: DownloadTaskAdapter) {
        callback.paused(
            downloadTaskAdapter,
            downloadTaskAdapter.progressAssist!!.sofarBytes,
            downloadTaskAdapter.totalBytesInLong
        )
    }

    @VisibleForTesting
    fun handleError(downloadTaskAdapter: DownloadTaskAdapter, realCause: Exception?) {
        val retryAssist = downloadTaskAdapter.retryAssist
        if (retryAssist != null && retryAssist.canRetry()) {
            Log.d(TAG, "handle retry " + Thread.currentThread().name)
            val retryingTime = retryAssist.retriedTimes + 1
            callback.retry(
                downloadTaskAdapter, realCause, retryingTime,
                downloadTaskAdapter.progressAssist!!.sofarBytes
            )
            retryAssist.doRetry(downloadTaskAdapter.downloadTask)
            return
        }

        Log.d(TAG, "handle error")

        val throwable: Throwable = when (realCause) {
            is NetworkPolicyException -> FileDownloadNetworkPolicyException()
            is PreAllocateException -> FileDownloadOutOfSpaceException(
                realCause.freeSpace,
                realCause.requireSpace,
                downloadTaskAdapter.progressAssist!!.sofarBytes,
                realCause
            )

            is DownloadSecurityException -> FileDownloadSecurityException(realCause.message)
            else -> Throwable(realCause)
        }
        callback.error(downloadTaskAdapter, throwable)
    }

    @VisibleForTesting
    fun onTaskFinish(downloadTaskAdapter: DownloadTaskAdapter) {
        Util.d(
            TAG,
            "on task finish, have finish listener: " + downloadTaskAdapter.isContainFinishListener
        )
        for (listener in downloadTaskAdapter.finishListeners) {
            listener.over(downloadTaskAdapter)
        }
        FileDownloadList.impl.remove(downloadTaskAdapter)
    }

    @VisibleForTesting
    fun handleComplete(downloadTaskAdapter: DownloadTaskAdapter) {
        isReuseOldFile = !taskConnected.get()
        if (downloadTaskAdapter.downloadTask.isAutoCallbackToUIThread) {
            EXECUTOR.execute { handleBlockComplete(downloadTaskAdapter) }
        } else {
            try {
                callback.blockComplete(downloadTaskAdapter)
                callback.completed(downloadTaskAdapter)
            } catch (throwable: Throwable) {
                handleError(downloadTaskAdapter, Exception(throwable))
            }
        }
    }

    @VisibleForTesting
    fun handleBlockComplete(downloadTaskAdapter: DownloadTaskAdapter) {
        try {
            callback.blockComplete(downloadTaskAdapter)
            uiHandler.post { callback.completed(downloadTaskAdapter) }
        } catch (throwable: Throwable) {
            uiHandler.post { handleError(downloadTaskAdapter, Exception(throwable)) }
        }
    }

    interface CompatListenerAssistCallback {

        /**
         * compat with [FileDownloadListener.pending]
         */
        fun pending(task: BaseDownloadTask, soFarBytes: Long, totalBytes: Long)

        /**
         * compat with [FileDownloadListener.started]
         */
        fun started(task: BaseDownloadTask)

        /**
         * compat with [FileDownloadListener.connected]
         */
        fun connected(
            task: BaseDownloadTask,
            etag: String?,
            isContinue: Boolean,
            soFarBytes: Long,
            totalBytes: Long
        )

        /**
         * compat with [FileDownloadListener.progress]
         */
        fun progress(task: BaseDownloadTask, soFarBytes: Long, totalBytes: Long)

        /**
         * compat with [FileDownloadListener.blockComplete]
         */
        @Throws(Throwable::class)
        fun blockComplete(task: BaseDownloadTask)

        /**
         * compat with [FileDownloadListener.retry]
         */
        fun retry(task: BaseDownloadTask, ex: Throwable?, retryingTimes: Int, soFarBytes: Long)

        /**
         * compat with [FileDownloadListener.completed]
         */
        fun completed(task: BaseDownloadTask)

        /**
         * compat with [FileDownloadListener.paused]
         */
        fun paused(task: BaseDownloadTask, soFarBytes: Long, totalBytes: Long)

        /**
         * compat with [FileDownloadListener.error]
         */
        fun error(task: BaseDownloadTask, e: Throwable)

        /**
         * compat with [FileDownloadListener.warn]
         */
        fun warn(task: BaseDownloadTask)
    }

    private companion object {
        val EXECUTOR: Executor = ThreadPoolExecutor(
            0, Int.MAX_VALUE, 60, TimeUnit.SECONDS, SynchronousQueue(),
            Util.threadFactory("OkDownload Block Complete", false)
        )
        const val TAG = "CompatListenerAssist"
    }
}
