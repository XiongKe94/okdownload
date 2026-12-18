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

package com.liulishuo.okdownload.core.file

import android.net.Uri
import android.os.StatFs
import android.os.SystemClock
import android.util.SparseArray
import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.breakpoint.DownloadStore
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.exception.PreAllocateException
import java.io.FileNotFoundException
import java.io.IOException
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Future
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.LockSupport

class MultiPointOutputStream internal constructor(
    private val task: DownloadTask,
    private val info: BreakpointInfo,
    private val store: DownloadStore,
    syncRunnable: Runnable?
) {
    @VisibleForTesting
    val outputStreamMap = SparseArray<DownloadOutputStream>()

    @VisibleForTesting
    val noSyncLengthMap = SparseArray<AtomicLong>()

    @VisibleForTesting
    val allNoSyncLength = AtomicLong()

    @VisibleForTesting
    val lastSyncTimestamp = AtomicLong()

    @VisibleForTesting
    var isCanceled = false

    private val flushBufferSize: Int = task.flushBufferSize
    private val syncBufferSize: Int = task.syncBufferSize
    private val syncBufferIntervalMills: Int = task.syncBufferIntervalMills
    private val supportSeek: Boolean = OkDownload.with().outputStreamFactory.supportSeek()
    private val isPreAllocateLength: Boolean =
        OkDownload.with().processFileStrategy.isPreAllocateLength(task)

    @VisibleForTesting
    @Volatile
    var syncFuture: Future<*>? = null

    @VisibleForTesting
    @Volatile
    var runSyncThread: Thread? = null

    @VisibleForTesting
    val parkedRunBlockThreadMap = SparseArray<Thread>()

    private val syncRunnable: Runnable = syncRunnable ?: Runnable { runSyncDelayException() }
    private var path: String? = null

    @VisibleForTesting
    @Volatile
    var syncException: IOException? = null

    @VisibleForTesting
    var noMoreStreamList: ArrayList<Int> = ArrayList()

    var requireStreamBlocks: List<Int>? = null

    init {
        val file = task.file
        if (file != null) path = file.absolutePath
    }

    constructor(
        task: DownloadTask,
        info: BreakpointInfo,
        store: DownloadStore
    ) : this(task, info, store, null)

    @Synchronized
    @Throws(IOException::class)
    fun write(blockIndex: Int, bytes: ByteArray, length: Int) {
        // if this task has been canceled, there is no need to write because of the output stream
        // has been closed and there is no need to create a new output stream if this is a first
        // write of this task block
        if (isCanceled) return

        outputStream(blockIndex).write(bytes, 0, length)

        // because we add the length value after flush and sync,
        // so the length only possible less than or equal to the real persist length.
        allNoSyncLength.addAndGet(length.toLong())
        noSyncLengthMap.get(blockIndex).addAndGet(length.toLong())

        inspectAndPersist()
    }

    fun cancelAsync() {
        FILE_IO_EXECUTOR.execute { cancel() }
    }

    @Synchronized
    fun cancel() {
        val requireStreamBlocks = requireStreamBlocks ?: return
        if (isCanceled) return
        isCanceled = true
        // must ensure sync thread is finished, then can invoke 'ensureSync(true, -1)'
        // in try block, otherwise, try block will be blocked in 'ensureSync(true, -1)' and
        // codes in finally block will not be invoked
        noMoreStreamList.addAll(requireStreamBlocks)
        try {
            if (allNoSyncLength.get() <= 0) return
            val syncFuture = syncFuture
            if (syncFuture != null && !syncFuture.isDone) {
                inspectValidPath()
                OkDownload.with().processFileStrategy.fileLock.increaseLock(path)
                try {
                    ensureSync(true, -1)
                } finally {
                    OkDownload.with().processFileStrategy.fileLock.decreaseLock(path)
                }
            }
        } finally {
            // close all output stream.
            for (blockIndex in requireStreamBlocks) {
                try {
                    close(blockIndex)
                } catch (e: IOException) {
                    // just ignored and print log.
                    Util.d(
                        TAG, "OutputStream close failed task[" + task.id +
                            "] block[" + blockIndex + "]" + e
                    )
                }
            }

            store.onTaskEnd(task.id, EndCause.CANCELED, null)
        }
    }

    @VisibleForTesting
    val doneState = StreamsState()

    @Throws(IOException::class)
    fun done(blockIndex: Int) {
        noMoreStreamList.add(blockIndex)

        try {
            syncException?.let { throw it }

            val syncFuture = syncFuture
            if (syncFuture != null && !syncFuture.isDone) {
                val noSyncLength = noSyncLengthMap.get(blockIndex)
                if (noSyncLength != null && noSyncLength.get() > 0) {
                    inspectStreamState(doneState)
                    val isNoMoreStream = doneState.isNoMoreStream

                    // ensure this block is synced.
                    ensureSync(isNoMoreStream, blockIndex)
                }
            } else {
                if (syncFuture == null) {
                    Util.d(
                        TAG, "OutputStream done but no need to ensure sync, because the " +
                            "sync job not run yet. task[" + task.id +
                            "] block[" + blockIndex + "]"
                    )
                } else {
                    Util.d(
                        TAG, "OutputStream done but no need to ensure sync, because the " +
                            "syncFuture.isDone[" + syncFuture.isDone + "] task[" + task.id +
                            "] block[" + blockIndex + "]"
                    )
                }
            }
        } finally {
            close(blockIndex)
        }
    }

    @VisibleForTesting
    fun ensureSync(isNoMoreStream: Boolean, blockIndex: Int) {
        // sync job not run yet.
        val syncFuture = syncFuture
        if (syncFuture == null || syncFuture.isDone) return

        if (!isNoMoreStream) {
            synchronized(parkedRunBlockThreadMap) {
                parkedRunBlockThreadMap.put(blockIndex, Thread.currentThread())
            }
        }

        if (runSyncThread != null) {
            unparkThread(runSyncThread)
        } else {
            // wait for runSyncThread is valid.
            while (true) {
                if (isRunSyncThreadValid()) {
                    unparkThread(runSyncThread)
                    break
                } else {
                    parkThread(25)
                }
            }
        }

        if (isNoMoreStream) {
            unparkThread(runSyncThread)
            try {
                syncFuture.get()
            } catch (ignored: InterruptedException) {
            } catch (ignored: ExecutionException) {
            }
        } else {
            // Wait until the sync thread releases this block. Re-checked after every (timed) park,
            // so a sync thread that finished or died between the isDone check above and here
            // can't leave this block thread parked forever (upstream "stuck task" reports).
            while (isBlockThreadParked(blockIndex) && !syncFuture.isDone) {
                parkThread()
            }
        }
    }

    private fun isBlockThreadParked(blockIndex: Int): Boolean =
        synchronized(parkedRunBlockThreadMap) {
            parkedRunBlockThreadMap.get(blockIndex) === Thread.currentThread()
        }

    // convenient for test
    @VisibleForTesting
    fun isRunSyncThreadValid(): Boolean = runSyncThread != null

    @Throws(IOException::class)
    fun inspectComplete(blockIndex: Int) {
        val blockInfo = info.getBlock(blockIndex)
        // upstream #339 #345: a chunked block has no expected length to compare with.
        if (blockInfo.contentLength == Util.CHUNKED_CONTENT_LENGTH) return
        if (!Util.isCorrectFull(blockInfo.currentOffset, blockInfo.contentLength)) {
            throw IOException(
                "The current offset on block-info isn't update correct, " +
                    blockInfo.currentOffset + " != " + blockInfo.contentLength +
                    " on " + blockIndex
            )
        }
    }

    @VisibleForTesting
    @Throws(IOException::class)
    fun inspectAndPersist() {
        syncException?.let { throw it }
        if (syncFuture == null) {
            synchronized(syncRunnable) {
                if (syncFuture == null) {
                    syncFuture = executeSyncRunnableAsync()
                }
            }
        }
    }

    @VisibleForTesting
    @Synchronized
    @Throws(IOException::class)
    fun close(blockIndex: Int) {
        val outputStream = outputStreamMap.get(blockIndex)
        if (outputStream != null) {
            outputStream.close()
            // upstream #415: keep outputStreamMap and noSyncLengthMap consistent.
            synchronized(noSyncLengthMap) {
                outputStreamMap.remove(blockIndex)
                val noSyncLength = noSyncLengthMap.get(blockIndex)
                noSyncLengthMap.remove(blockIndex)
                // what is left can't be flushed through this stream anymore.
                if (noSyncLength != null) allNoSyncLength.addAndGet(-noSyncLength.get())
            }
            Util.d(TAG, "OutputStream close task[" + task.id + "] block[" + blockIndex + "]")
        }
    }

    // convenient for test
    @VisibleForTesting
    fun parkThread(milliseconds: Long) {
        LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(milliseconds))
    }

    @VisibleForTesting
    fun parkThread() {
        // timed: the caller re-checks its wake-up condition, see ensureSync
        LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(PARK_CHECK_INTERVAL_MILLIS))
    }

    // convenient for test
    @VisibleForTesting
    fun unparkThread(thread: Thread?) {
        LockSupport.unpark(thread)
    }

    // convenient for test
    @VisibleForTesting
    fun executeSyncRunnableAsync(): Future<*> = FILE_IO_EXECUTOR.submit(syncRunnable)

    @VisibleForTesting
    fun inspectStreamState(state: StreamsState) {
        state.newNoMoreStreamBlockList.clear()

        @Suppress("UNCHECKED_CAST")
        val clonedList = noMoreStreamList.clone() as List<Int>
        val uniqueBlockList: Set<Int> = HashSet(clonedList)
        val noMoreStreamBlockCount = uniqueBlockList.size
        val requireStreamBlocks = requireStreamBlocks!!
        if (noMoreStreamBlockCount != requireStreamBlocks.size) {
            Util.d(
                TAG, "task[" + task.id + "] current need fetching block count " +
                    requireStreamBlocks.size + " is not equal to no more stream block count " +
                    noMoreStreamBlockCount
            )
            state.isNoMoreStream = false
        } else {
            Util.d(
                TAG, "task[" + task.id + "] current need fetching block count " +
                    requireStreamBlocks.size + " is equal to no more stream block count " +
                    noMoreStreamBlockCount
            )
            state.isNoMoreStream = true
        }

        val streamMap = outputStreamMap.clone()
        val size = streamMap.size()
        for (i in 0 until size) {
            val blockIndex = streamMap.keyAt(i)
            if (noMoreStreamList.contains(blockIndex) &&
                !state.noMoreStreamBlockList.contains(blockIndex)
            ) {
                // blockIndex indicate this block is no more stream.
                // and this is new one
                state.noMoreStreamBlockList.add(blockIndex)
                state.newNoMoreStreamBlockList.add(blockIndex)
            }
        }
    }

    fun catchBlockConnectException(blockIndex: Int) {
        noMoreStreamList.add(blockIndex)
    }

    @VisibleForTesting
    class StreamsState {
        var isNoMoreStream = false

        var noMoreStreamBlockList: MutableList<Int> = ArrayList()

        // the new no more stream block list to last inspect.
        var newNoMoreStreamBlockList: MutableList<Int> = ArrayList()

        val isStreamsEndOrChanged: Boolean
            get() = isNoMoreStream || newNoMoreStreamBlockList.size > 0
    }

    @VisibleForTesting
    var state = StreamsState()

    @VisibleForTesting
    fun runSyncDelayException() {
        try {
            runSync()
        } catch (e: Exception) {
            // upstream #238 #340: a RuntimeException (e.g. from the store) used to kill the sync
            // thread silently, leaving block threads parked in ensureSync forever.
            syncException = e as? IOException ?: IOException(e)
            Util.w(
                TAG, "Sync to breakpoint-store for task[" + task.id + "] " +
                    "failed with cause: " + e
            )
        } finally {
            // never leave a block thread parked once the sync thread is gone.
            unparkAllParkedRunBlockThreads()
        }
    }

    private fun unparkAllParkedRunBlockThreads() {
        val parkedThreads = synchronized(parkedRunBlockThreadMap) {
            val threads = (0 until parkedRunBlockThreadMap.size())
                .mapNotNull { parkedRunBlockThreadMap.valueAt(it) }
            parkedRunBlockThreadMap.clear()
            threads
        }
        parkedThreads.forEach { unparkThread(it) }
    }

    @VisibleForTesting
    @Throws(IOException::class)
    fun runSync() {
        Util.d(
            TAG, "OutputStream start flush looper task[" + task.id + "] with " +
                "syncBufferIntervalMills[" + syncBufferIntervalMills + "] " + "syncBufferSize[" +
                syncBufferSize + "]"
        )
        runSyncThread = Thread.currentThread()

        var nextParkMills = syncBufferIntervalMills.toLong()

        flushProcess()

        while (true) {
            parkThread(nextParkMills)

            inspectStreamState(state)

            // if is no more stream, we will flush all data and quit.
            if (state.isStreamsEndOrChanged) {
                Util.d(
                    TAG, "runSync state change isNoMoreStream[" + state.isNoMoreStream + "]" +
                        " newNoMoreStreamBlockList[" + state.newNoMoreStreamBlockList + "]"
                )
                if (allNoSyncLength.get() > 0) {
                    flushProcess()
                }

                for (blockIndex in state.newNoMoreStreamBlockList) {
                    val parkedThread = synchronized(parkedRunBlockThreadMap) {
                        parkedRunBlockThreadMap.get(blockIndex)
                            .also { parkedRunBlockThreadMap.remove(blockIndex) }
                    }
                    if (parkedThread != null) unparkThread(parkedThread)
                }

                if (state.isNoMoreStream) {
                    unparkAllParkedRunBlockThreads()
                    break
                } else {
                    continue
                }
            }

            if (isNoNeedFlushForLength()) {
                nextParkMills = syncBufferIntervalMills.toLong()
                continue
            }

            nextParkMills = getNextParkMillisecond()
            if (nextParkMills > 0) {
                continue
            }

            flushProcess()
            nextParkMills = syncBufferIntervalMills.toLong()
        }

        Util.d(TAG, "OutputStream stop flush looper task[" + task.id + "]")
    }

    // convenient for test.
    @VisibleForTesting
    fun isNoNeedFlushForLength(): Boolean = allNoSyncLength.get() < syncBufferSize

    // convenient for test.
    @VisibleForTesting
    fun getNextParkMillisecond(): Long {
        val farToLastSyncMills = now() - lastSyncTimestamp.get()
        return syncBufferIntervalMills - farToLastSyncMills
    }

    // convenient for test.
    @VisibleForTesting
    fun now(): Long = SystemClock.uptimeMillis()

    @VisibleForTesting
    @Throws(IOException::class)
    fun flushProcess() {
        var success: Boolean
        // upstream #415: snapshot under the lock (keys of noSyncLengthMap may differ from the
        // index order of outputStreamMap), but don't hold the lock during the flush I/O.
        val blockIndexes: IntArray
        val noSyncLengths: Array<AtomicLong>
        val streams: Array<DownloadOutputStream?>
        synchronized(noSyncLengthMap) {
            val size = noSyncLengthMap.size()
            blockIndexes = IntArray(size) { noSyncLengthMap.keyAt(it) }
            noSyncLengths = Array(size) { noSyncLengthMap.valueAt(it) }
            streams = Array(size) { outputStreamMap.get(blockIndexes[it]) }
        }

        val increaseLengthMap = SparseArray<Long>(blockIndexes.size)

        try {
            for (i in blockIndexes.indices) {
                val blockIndex = blockIndexes[i]
                val outputStream = streams[i] ?: continue
                // because we get no sync length value before flush and sync,
                // so the length only possible less than or equal to the real persist
                // length.
                val noSyncLength = noSyncLengths[i].get()
                if (noSyncLength > 0) {
                    increaseLengthMap.put(blockIndex, noSyncLength)
                    outputStream.flushAndSync()
                }
            }
            success = true
        } catch (ex: IOException) {
            Util.w(TAG, "OutputStream flush and sync data to filesystem failed $ex")
            success = false
        }

        if (success) {
            val increaseLengthSize = increaseLengthMap.size()
            var allIncreaseLength = 0L
            for (i in 0 until increaseLengthSize) {
                val blockIndex = increaseLengthMap.keyAt(i)
                val noSyncLength = increaseLengthMap.valueAt(i)
                store.onSyncToFilesystemSuccess(info, blockIndex, noSyncLength)
                synchronized(noSyncLengthMap) {
                    // if the block was closed meanwhile, close() already took its no-sync
                    // length out of allNoSyncLength.
                    val noSyncLengthOfBlock = noSyncLengthMap.get(blockIndex)
                    if (noSyncLengthOfBlock != null) {
                        noSyncLengthOfBlock.addAndGet(-noSyncLength)
                        allIncreaseLength += noSyncLength
                    }
                }
                Util.d(
                    TAG, "OutputStream sync success (" + task.id + ") " +
                        "block(" + blockIndex + ") " + " syncLength(" + noSyncLength + ")" +
                        " currentOffset(" + info.getBlock(blockIndex).currentOffset +
                        ")"
                )
            }
            allNoSyncLength.addAndGet(-allIncreaseLength)
            lastSyncTimestamp.set(SystemClock.uptimeMillis())
        }
    }

    @Volatile
    private var firstOutputStream = true

    @VisibleForTesting
    @Synchronized
    @Throws(IOException::class)
    fun outputStream(blockIndex: Int): DownloadOutputStream {
        var outputStream = outputStreamMap.get(blockIndex)

        if (outputStream == null) {
            // upstream #82: mark dirty before the file is created/opened, otherwise a process
            // killed right after creating the file leaves a clean breakpoint with a broken file.
            if (firstOutputStream) {
                store.markFileDirty(task.id)
            }

            val uri: Uri
            val isFileScheme = Util.isUriFileScheme(task.uri)
            if (isFileScheme) {
                val file = task.file ?: throw FileNotFoundException("Filename is not ready!")

                val parentFile = task.parentFile
                if (!parentFile.exists() && !parentFile.mkdirs()) {
                    throw IOException("Create parent folder failed!")
                }

                if (file.createNewFile()) {
                    Util.d(TAG, "Create new file: " + file.name)
                }

                uri = Uri.fromFile(file)
            } else {
                uri = task.uri
            }

            val newOutputStream = OkDownload.with().outputStreamFactory.create(
                OkDownload.with().context,
                uri,
                flushBufferSize
            )
            try {
                if (supportSeek) {
                    val seekPoint = info.getBlock(blockIndex).rangeLeft
                    if (seekPoint > 0) {
                        // seek to target point
                        newOutputStream.seek(seekPoint)
                        Util.d(
                            TAG, "Create output stream write from (" + task.id +
                                ") block(" + blockIndex + ") " + seekPoint
                        )
                    }
                }

                if (!info.isChunked && firstOutputStream && isPreAllocateLength) {
                    // pre allocate length
                    val totalLength = info.totalLength
                    if (isFileScheme) {
                        val file = task.file!!
                        val requireSpace = totalLength - file.length()
                        if (requireSpace > 0) {
                            inspectFreeSpace(StatFs(file.absolutePath), requireSpace)
                            newOutputStream.setLength(totalLength)
                        }
                    } else {
                        newOutputStream.setLength(totalLength)
                    }
                }
            } catch (t: Throwable) {
                // upstream #349 #279: the stream isn't tracked yet, close it or the fd leaks.
                try {
                    newOutputStream.close()
                } catch (closeError: IOException) {
                    Util.w(TAG, "close output stream failed after create failed: $closeError")
                }
                throw t
            }

            synchronized(noSyncLengthMap) {
                // make sure the length of noSyncLengthMap is equal to outputStreamMap
                outputStreamMap.put(blockIndex, newOutputStream)
                noSyncLengthMap.put(blockIndex, AtomicLong())
            }

            firstOutputStream = false
            outputStream = newOutputStream
        }

        return outputStream
    }

    @VisibleForTesting
    @Throws(PreAllocateException::class)
    fun inspectFreeSpace(statFs: StatFs, requireSpace: Long) {
        val freeSpace = Util.getFreeSpaceBytes(statFs)
        if (freeSpace < requireSpace) {
            throw PreAllocateException(requireSpace, freeSpace)
        }
    }

    private fun inspectValidPath() {
        if (path == null && task.file != null) path = task.file!!.absolutePath
    }

    private companion object {
        private const val TAG = "MultiPointOutputStream"
        /** Upper bound of one wait in [parkThread]; the waiter re-checks its condition after it. */
        private const val PARK_CHECK_INTERVAL_MILLIS = 1_000L
        private val FILE_IO_EXECUTOR: ExecutorService = ThreadPoolExecutor(
            0,
            Int.MAX_VALUE,
            60, TimeUnit.SECONDS, SynchronousQueue(),
            Util.threadFactory("OkDownload file io", false)
        )
    }
}
