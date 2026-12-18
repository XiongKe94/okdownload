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

import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.core.NamedRunnable
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.breakpoint.DownloadStore
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import java.io.File
import java.io.IOException
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Future
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

class DownloadCall internal constructor(
    val task: DownloadTask,
    val asyncExecuted: Boolean,
    @get:VisibleForTesting
    val blockChainList: ArrayList<DownloadChain>,
    private val store: DownloadStore
) : NamedRunnable("download call: " + task.id), Comparable<DownloadCall> {

    @VisibleForTesting
    @Volatile
    var cache: DownloadCache? = null

    @Volatile
    var isCanceled = false
        @VisibleForTesting set

    @Volatile
    var isFinishing = false
        @VisibleForTesting set

    @VisibleForTesting
    @Volatile
    var currentThread: Thread? = null

    private constructor(task: DownloadTask, asyncExecuted: Boolean, store: DownloadStore) :
        this(task, asyncExecuted, ArrayList<DownloadChain>(), store)

    fun cancel(): Boolean {
        synchronized(this) {
            if (isCanceled) return false
            if (isFinishing) return false
            isCanceled = true
        }

        val startCancelTime = SystemClock.uptimeMillis()

        OkDownload.with().downloadDispatcher.flyingCanceled(this)

        val cache = cache
        cache?.setUserCanceled()

        // ArrayList#clone is not a thread safe operation,
        // so chains#size may > chains#elementData.length and this will cause
        // ConcurrentModificationException during iterate the ArrayList(ArrayList#next).
        // This is a reproduce example:
        // https://repl.it/talk/share/ConcurrentModificationException/18566.
        // So don't use clone anymore.
        @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
        val chains: Array<Any?>? = (blockChainList as java.util.Collection<*>).toArray()
        if (chains.isNullOrEmpty()) {
            val currentThread = currentThread
            if (currentThread != null) {
                Util.d(
                    TAG,
                    "interrupt thread with cancel operation because of chains are not running " +
                        task.id
                )
                currentThread.interrupt()
            }
        } else {
            for (chain in chains) {
                if (chain is DownloadChain) chain.cancel()
            }
        }

        if (cache != null) cache.outputStream.cancelAsync()

        Util.d(
            TAG, "cancel task " + task.id + " consume: " +
                (SystemClock.uptimeMillis() - startCancelTime) + "ms"
        )
        return true
    }

    @Throws(InterruptedException::class)
    public override fun execute() {
        currentThread = Thread.currentThread()

        var retry: Boolean
        var retryCount = 0

        // ready param
        val okDownload = OkDownload.with()
        val fileStrategy = okDownload.processFileStrategy

        // inspect task start
        inspectTaskStart()
        do {
            // 0. check basic param before start
            if (task.url.isEmpty()) {
                this.cache = DownloadCache.PreError(IOException("unexpected url: " + task.url))
                break
            }

            if (isCanceled) break

            // 1. create basic info if not exist
            val info: BreakpointInfo
            try {
                val infoOnStore = store[task.id]
                info = infoOnStore ?: store.createAndInsert(task)
                setInfoToTask(info)
            } catch (e: IOException) {
                this.cache = DownloadCache.PreError(e)
                break
            }
            if (isCanceled) break

            // ready cache.
            val cache = createCache(info)
            this.cache = cache

            // 2. remote check.
            val remoteCheck = createRemoteCheck(info)
            try {
                remoteCheck.check()
            } catch (e: IOException) {
                cache.catchException(e)
                break
            }
            cache.redirectLocation = task.redirectLocation

            // 3. waiting for file lock release after file path is confirmed.
            fileStrategy.fileLock.waitForRelease(task.file!!.absolutePath)

            // 4. reuse another info if another info is idle and available for reuse.
            OkDownload.with().downloadStrategy
                .inspectAnotherSameInfo(task, info, remoteCheck.instanceLength)

            try {
                if (remoteCheck.isResumable) {
                    // 5. local check
                    val localCheck = createLocalCheck(info, remoteCheck.instanceLength)
                    localCheck.check()
                    if (localCheck.isDirty) {
                        Util.d(
                            TAG, "breakpoint invalid: download from beginning because of " +
                                "local check is dirty " + task.id + " " + localCheck
                        )
                        // 6. assemble block data
                        fileStrategy.discardProcess(task)
                        assembleBlockAndCallbackFromBeginning(
                            info, remoteCheck,
                            localCheck.getCauseOrThrow()
                        )
                    } else {
                        okDownload.callbackDispatcher.dispatch()
                            .downloadFromBreakpoint(task, info)
                    }
                } else {
                    Util.d(
                        TAG, "breakpoint invalid: download from beginning because of " +
                            "remote check not resumable " + task.id + " " + remoteCheck
                    )
                    // 6. assemble block data
                    fileStrategy.discardProcess(task)
                    assembleBlockAndCallbackFromBeginning(
                        info, remoteCheck,
                        remoteCheck.getCauseOrThrow()
                    )
                }
            } catch (e: IOException) {
                cache.setUnknownError(e)
                break
            }

            // 7. start with cache and info.
            start(cache, info)

            if (isCanceled) break

            // 8. retry if precondition failed.
            if (cache.isPreconditionFailed &&
                retryCount++ < MAX_COUNT_RETRY_FOR_PRECONDITION_FAILED
            ) {
                store.remove(task.id)
                retry = true
            } else {
                retry = false
            }
        } while (retry)

        // finish
        isFinishing = true
        blockChainList.clear()

        val cache = cache
        if (isCanceled || cache == null) return

        val cause: EndCause
        var realCause: Exception? = null
        if (cache.isServerCanceled || cache.isUnknownError || cache.isPreconditionFailed) {
            // error
            cause = EndCause.ERROR
            realCause = cache.realCause
        } else if (cache.isFileBusyAfterRun) {
            cause = EndCause.FILE_BUSY
        } else if (cache.isPreAllocateFailed) {
            cause = EndCause.PRE_ALLOCATE_FAILED
            realCause = cache.realCause
        } else {
            cause = EndCause.COMPLETED
        }
        inspectTaskEnd(cache, cause, realCause)
    }

    private fun inspectTaskStart() {
        store.onTaskStart(task.id)
        OkDownload.with().callbackDispatcher.dispatch().taskStart(task)
    }

    private fun inspectTaskEnd(cache: DownloadCache, cause: EndCause, realCause: Exception?) {
        // non-cancel handled on here
        if (cause == EndCause.CANCELED) {
            throw IllegalAccessError("can't recognize cancelled on here")
        }

        synchronized(this) {
            if (isCanceled) return
            isFinishing = true
        }

        // upstream #216 #204: a store failure here runs on the pool thread and would crash the
        // app, and would also skip the taskEnd callback below.
        try {
            store.onTaskEnd(task.id, cause, realCause)
        } catch (e: Exception) {
            Util.w(TAG, "store.onTaskEnd failed for task[" + task.id + "]: " + e)
        }
        if (cause == EndCause.COMPLETED) {
            try {
                store.markFileClear(task.id)
            } catch (e: Exception) {
                Util.w(TAG, "store.markFileClear failed for task[" + task.id + "]: " + e)
            }
            OkDownload.with().processFileStrategy
                .completeProcessStream(cache.outputStream, task)
        }

        OkDownload.with().callbackDispatcher.dispatch().taskEnd(task, cause, realCause)
    }

    // this method is convenient for unit-test.
    @VisibleForTesting
    fun createCache(info: BreakpointInfo): DownloadCache {
        val outputStream = OkDownload.with().processFileStrategy
            .createProcessStream(task, info, store)
        return DownloadCache(outputStream)
    }

    // this method is convenient for unit-test.
    @get:VisibleForTesting
    val priority: Int
        get() = task.priority

    @VisibleForTesting
    @Throws(InterruptedException::class)
    fun start(cache: DownloadCache, info: BreakpointInfo) {
        val blockCount = info.blockCount
        val blockChainList: MutableList<DownloadChain> = ArrayList(info.blockCount)
        val blockIndexList: MutableList<Int> = ArrayList()
        for (i in 0 until blockCount) {
            val blockInfo = info.getBlock(i)
            if (Util.isCorrectFull(blockInfo.currentOffset, blockInfo.contentLength)) {
                continue
            }

            Util.resetBlockIfDirty(blockInfo)
            val chain = DownloadChain.createChain(i, task, info, cache, store)
            blockChainList.add(chain)
            blockIndexList.add(chain.blockIndex)
        }

        if (isCanceled) {
            return
        }

        cache.outputStream.requireStreamBlocks = blockIndexList

        startBlocks(blockChainList)
    }

    override fun interrupted(e: InterruptedException) {}

    @VisibleForTesting
    public override fun finished() {
        OkDownload.with().downloadDispatcher.finish(this)
        Util.d(TAG, "call is finished " + task.id)
    }

    @VisibleForTesting
    @Throws(InterruptedException::class)
    fun startBlocks(tasks: List<DownloadChain>) {
        val futures = ArrayList<Future<*>>(tasks.size)
        try {
            for (chain in tasks) {
                futures.add(submitChain(chain))
            }

            blockChainList.addAll(tasks)

            for (future in futures) {
                if (!future.isDone) {
                    try {
                        future.get()
                    } catch (ignore: CancellationException) {
                    } catch (e: ExecutionException) {
                        // DownloadChain handles IOException/RuntimeException itself, so this is
                        // an Error thrown on the block thread: don't let it end as COMPLETED.
                        val cause = e.cause ?: e
                        cache?.catchException(cause as? IOException ?: IOException(cause))
                    }
                }
            }
        } catch (t: Throwable) {
            for (future in futures) {
                future.cancel(true)
            }
            throw t
        } finally {
            blockChainList.removeAll(tasks)
        }
    }

    // convenient for unit-test
    @VisibleForTesting
    fun createLocalCheck(info: BreakpointInfo, responseInstanceLength: Long): BreakpointLocalCheck =
        BreakpointLocalCheck(task, info, responseInstanceLength)

    // convenient for unit-test
    @VisibleForTesting
    fun createRemoteCheck(info: BreakpointInfo): BreakpointRemoteCheck =
        BreakpointRemoteCheck(task, info)

    // convenient for unit-test
    @VisibleForTesting
    fun setInfoToTask(info: BreakpointInfo) {
        DownloadTask.TaskHideWrapper.setBreakpointInfo(task, info)
    }

    @VisibleForTesting
    fun assembleBlockAndCallbackFromBeginning(
        info: BreakpointInfo,
        remoteCheck: BreakpointRemoteCheck,
        failedCause: ResumeFailedCause
    ) {
        Util.assembleBlock(task, info, remoteCheck.instanceLength, remoteCheck.isAcceptRange)
        OkDownload.with().callbackDispatcher.dispatch()
            .downloadFromBeginning(task, info, failedCause)
    }

    @VisibleForTesting
    fun submitChain(chain: DownloadChain): Future<*> = EXECUTOR.submit(chain)

    fun equalsTask(task: DownloadTask): Boolean = this.task == task

    val file: File?
        get() = task.file

    override fun compareTo(other: DownloadCall): Int = other.priority - priority

    companion object {
        private val EXECUTOR: ExecutorService = ThreadPoolExecutor(
            0, Int.MAX_VALUE,
            60, TimeUnit.SECONDS, SynchronousQueue(),
            Util.threadFactory("OkDownload Block", false)
        )

        private const val TAG = "DownloadCall"

        internal const val MAX_COUNT_RETRY_FOR_PRECONDITION_FAILED = 1

        fun create(task: DownloadTask, asyncExecuted: Boolean, store: DownloadStore): DownloadCall =
            DownloadCall(task, asyncExecuted, store)
    }
}
