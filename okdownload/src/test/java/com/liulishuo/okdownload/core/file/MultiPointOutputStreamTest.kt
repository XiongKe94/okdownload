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

import android.content.Context
import android.net.Uri
import android.os.StatFs
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.TestUtils.mockOkDownload
import com.liulishuo.okdownload.core.breakpoint.BlockInfo
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.breakpoint.DownloadStore
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.exception.PreAllocateException
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicLong

@RunWith(RobolectricTestRunner::class) // for sparseArray.
@Config(manifest = Config.NONE)
class MultiPointOutputStreamTest {

    private lateinit var multiPointOutputStream: MultiPointOutputStream

    private val parentPath = "./p-path/"
    private val existFile = File("./p-path/filename")

    @Mock
    private lateinit var info: BreakpointInfo

    @Mock
    private lateinit var task: DownloadTask

    @Mock
    private lateinit var store: DownloadStore

    @Mock
    private lateinit var syncRunnable: Runnable

    @Mock
    private lateinit var stream0: DownloadOutputStream

    @Mock
    private lateinit var syncFuture: Future<*>

    @Mock
    private lateinit var runSyncThread: Thread

    private val bytes = ByteArray(6)

    companion object {
        @BeforeClass
        @JvmStatic
        fun setupClass() {
            mockOkDownload()
        }
    }

    @Before
    fun setup() {
        whenever(OkDownload.with().context).thenReturn(RuntimeEnvironment.getApplication())
        MockitoAnnotations.openMocks(this)
        whenever(task.file).thenReturn(existFile)
        whenever(task.parentFile).thenReturn(File(parentPath))
        multiPointOutputStream = spy(MultiPointOutputStream(task, info, store, syncRunnable))
        doReturn(syncFuture).whenever(multiPointOutputStream).executeSyncRunnableAsync()
        multiPointOutputStream.syncFuture = syncFuture
        multiPointOutputStream.runSyncThread = runSyncThread
    }

    @After
    fun tearDown() {
        val file = existFile
        if (file.exists()) {
            file.delete()
        }
        if (file.parentFile!!.exists()) {
            file.parentFile!!.delete()
        }
    }

    @Test
    fun write() {
        doReturn(stream0).whenever(multiPointOutputStream).outputStream(any())
        doNothing().whenever(multiPointOutputStream).inspectAndPersist()

        multiPointOutputStream.noSyncLengthMap.put(1, AtomicLong())
        multiPointOutputStream.noSyncLengthMap.put(2, AtomicLong())

        multiPointOutputStream.write(2, bytes, 16)

        verify(stream0).write(eq(bytes), eq(0), eq(16))

        assertThat(multiPointOutputStream.allNoSyncLength.get()).isEqualTo(16L)
        assertThat(multiPointOutputStream.noSyncLengthMap.get(1).get()).isEqualTo(0L)
        assertThat(multiPointOutputStream.noSyncLengthMap.get(2).get()).isEqualTo(16L)

        verify(multiPointOutputStream).inspectAndPersist()
    }

    @Test
    fun write_notRun_withCancelled() {
        multiPointOutputStream.isCanceled = true

        multiPointOutputStream.write(0, bytes, 16)

        verify(multiPointOutputStream, never()).outputStream(0)
        verify(multiPointOutputStream, never()).inspectAndPersist()
    }

    @Test
    fun cancel_syncNotRun_withSyncFutureIsNull() {
        multiPointOutputStream.requireStreamBlocks = arrayListOf(0, 1)
        multiPointOutputStream.allNoSyncLength.set(1)
        doNothing().whenever(multiPointOutputStream).close(any())
        doNothing().whenever(multiPointOutputStream).ensureSync(true, -1)
        multiPointOutputStream.syncFuture = null

        val strategy = OkDownload.with().processFileStrategy
        val fileLock: FileLock = mock()
        whenever(strategy.fileLock).thenReturn(fileLock)

        multiPointOutputStream.cancel()

        assertThat(multiPointOutputStream.noMoreStreamList).containsExactly(0, 1)
        verify(multiPointOutputStream, never()).ensureSync(eq(true), eq(-1))
        verify(multiPointOutputStream).close(eq(0))
        verify(multiPointOutputStream).close(eq(1))
        verify(fileLock, never()).increaseLock(eq(existFile.absolutePath))
        verify(fileLock, never()).decreaseLock(eq(existFile.absolutePath))
        verify(store).onTaskEnd(eq(task.id), eq(EndCause.CANCELED), anyOrNull())
    }

    @Test
    fun cancel_syncNotRun_withSyncFutureHasDone() {
        multiPointOutputStream.requireStreamBlocks = arrayListOf(0, 1)
        multiPointOutputStream.allNoSyncLength.set(1)
        doNothing().whenever(multiPointOutputStream).close(any())
        doNothing().whenever(multiPointOutputStream).ensureSync(true, -1)
        multiPointOutputStream.syncFuture = mock<Future<*>>()
        whenever(multiPointOutputStream.syncFuture!!.isDone).thenReturn(true)

        val strategy = OkDownload.with().processFileStrategy
        val fileLock: FileLock = mock()
        whenever(strategy.fileLock).thenReturn(fileLock)

        multiPointOutputStream.cancel()

        assertThat(multiPointOutputStream.noMoreStreamList).containsExactly(0, 1)
        verify(multiPointOutputStream, never()).ensureSync(eq(true), eq(-1))
        verify(multiPointOutputStream).close(eq(0))
        verify(multiPointOutputStream).close(eq(1))
        verify(fileLock, never()).increaseLock(eq(existFile.absolutePath))
        verify(fileLock, never()).decreaseLock(eq(existFile.absolutePath))
        verify(store).onTaskEnd(eq(task.id), eq(EndCause.CANCELED), anyOrNull())
    }

    @Test
    fun cancel_notRun_withRequireStreamBlocksNotInitial() {
        multiPointOutputStream.allNoSyncLength.set(1)
        val strategy = OkDownload.with().processFileStrategy
        val fileLock: FileLock = mock()
        whenever(strategy.fileLock).thenReturn(fileLock)

        multiPointOutputStream.cancel()

        verify(multiPointOutputStream, never()).ensureSync(any(), any())
        verify(fileLock, never()).increaseLock(eq(existFile.absolutePath))
        verify(fileLock, never()).decreaseLock(eq(existFile.absolutePath))
        verify(multiPointOutputStream, never()).close(any())
        verify(store, never()).onTaskEnd(any(), any(), any())
    }

    @Test
    fun cancel_notRun_withCancelled() {
        multiPointOutputStream.allNoSyncLength.set(1)
        multiPointOutputStream.isCanceled = true
        val strategy = OkDownload.with().processFileStrategy
        val fileLock: FileLock = mock()
        whenever(strategy.fileLock).thenReturn(fileLock)

        multiPointOutputStream.cancel()

        assertThat(multiPointOutputStream.noMoreStreamList).hasSize(0)
        verify(multiPointOutputStream, never()).ensureSync(any(), any())
        verify(fileLock, never()).increaseLock(eq(existFile.absolutePath))
        verify(fileLock, never()).decreaseLock(eq(existFile.absolutePath))
        verify(multiPointOutputStream, never()).close(any())
        verify(store, never()).onTaskEnd(any(), any(), any())
    }

    @Test
    fun cancel() {
        multiPointOutputStream.requireStreamBlocks = arrayListOf(0, 1)
        multiPointOutputStream.noSyncLengthMap.put(0, AtomicLong())
        multiPointOutputStream.noSyncLengthMap.put(1, AtomicLong())
        multiPointOutputStream.allNoSyncLength.set(1)

        val strategy = OkDownload.with().processFileStrategy
        val fileLock: FileLock = mock()
        whenever(strategy.fileLock).thenReturn(fileLock)

        doNothing().whenever(multiPointOutputStream).close(any())
        doNothing().whenever(multiPointOutputStream).ensureSync(true, -1)

        multiPointOutputStream.cancel()

        assertThat(multiPointOutputStream.noMoreStreamList).containsExactly(0, 1)
        verify(multiPointOutputStream).ensureSync(eq(true), eq(-1))
        verify(multiPointOutputStream).close(eq(0))
        verify(multiPointOutputStream).close(eq(1))
        verify(fileLock).increaseLock(eq(existFile.absolutePath))
        verify(fileLock).decreaseLock(eq(existFile.absolutePath))
        verify(store).onTaskEnd(eq(task.id), eq(EndCause.CANCELED), anyOrNull())
    }

    @Test
    fun ensureSync_syncJobNotRunYet() {
        multiPointOutputStream.syncFuture = null
        multiPointOutputStream.ensureSync(true, -1)
        verify(multiPointOutputStream, never()).unparkThread(any())
        verify(multiPointOutputStream, never()).parkThread()
        assertThat(multiPointOutputStream.parkedRunBlockThreadMap.size()).isZero()

        multiPointOutputStream.syncFuture = syncFuture
        whenever(syncFuture.isDone).thenReturn(true)
        multiPointOutputStream.ensureSync(true, -1)
        verify(multiPointOutputStream, never()).unparkThread(any())
        verify(multiPointOutputStream, never()).parkThread()
        assertThat(multiPointOutputStream.parkedRunBlockThreadMap.size()).isZero()
    }

    @Test
    fun ensureSync_noMoreStream() {
        doNothing().whenever(multiPointOutputStream).unparkThread(anyOrNull())
        doNothing().whenever(multiPointOutputStream).parkThread()
        doNothing().whenever(multiPointOutputStream).parkThread(25)

        multiPointOutputStream.ensureSync(true, -1)

        verify(multiPointOutputStream, times(2)).unparkThread(eq(runSyncThread))
        verify(syncFuture).get()
        verify(multiPointOutputStream, never()).parkThread()
        assertThat(multiPointOutputStream.parkedRunBlockThreadMap.size()).isZero()
    }

    @Test
    fun ensureSync_notNoMoreStream() {
        doNothing().whenever(multiPointOutputStream).unparkThread(anyOrNull())
        doNothing().whenever(multiPointOutputStream).parkThread()
        doNothing().whenever(multiPointOutputStream).parkThread(25)
        // not done at the entry check and at the first wait check, done after one park
        whenever(syncFuture.isDone).thenReturn(false, false, true)

        multiPointOutputStream.ensureSync(false, 1)

        verify(multiPointOutputStream).unparkThread(eq(runSyncThread))
        verify(multiPointOutputStream).parkThread()
        assertThat(multiPointOutputStream.parkedRunBlockThreadMap.size()).isOne()
        assertThat(multiPointOutputStream.parkedRunBlockThreadMap.get(1))
            .isEqualTo(Thread.currentThread())
    }

    @Test
    fun ensureSync_notNoMoreStream_alreadyReleased_noPark() {
        doNothing().whenever(multiPointOutputStream).unparkThread(anyOrNull())
        doNothing().whenever(multiPointOutputStream).parkThread()
        // the sync thread releases this block (removes it from the map) before it gets to park
        doAnswer {
            multiPointOutputStream.parkedRunBlockThreadMap.remove(1)
            null
        }.whenever(multiPointOutputStream).unparkThread(eq(runSyncThread))

        multiPointOutputStream.ensureSync(false, 1)

        verify(multiPointOutputStream, never()).parkThread()
    }

    @Test
    fun ensureSync_notNoMoreStream_syncThreadFinished_stopWaiting() {
        doNothing().whenever(multiPointOutputStream).unparkThread(anyOrNull())
        doNothing().whenever(multiPointOutputStream).parkThread()
        // the sync job ends without releasing this block: the waiter must not park forever
        whenever(syncFuture.isDone).thenReturn(false, false, false, true)

        multiPointOutputStream.ensureSync(false, 1)

        verify(multiPointOutputStream, times(2)).parkThread()
    }

    @Test
    fun ensureSync_loop() {
        doNothing().whenever(multiPointOutputStream).unparkThread(anyOrNull())
        doNothing().whenever(multiPointOutputStream).parkThread()
        doNothing().whenever(multiPointOutputStream).parkThread(25)
        multiPointOutputStream.runSyncThread = null
        whenever(multiPointOutputStream.isRunSyncThreadValid()).thenReturn(false, true)
        // the sync job finishes after the first wait, so the waiter stops
        whenever(syncFuture.isDone).thenReturn(false, false, true)

        multiPointOutputStream.ensureSync(false, 1)

        verify(multiPointOutputStream).parkThread(eq(25L))
        verify(multiPointOutputStream).unparkThread(anyOrNull())
    }

    @Test
    fun done_noMoreStream() {
        val doneState = multiPointOutputStream.doneState
        doNothing().whenever(multiPointOutputStream).close(1)
        doNothing().whenever(multiPointOutputStream).ensureSync(true, 1)
        doNothing().whenever(multiPointOutputStream).inspectStreamState(doneState)
        multiPointOutputStream.noSyncLengthMap.put(1, AtomicLong(10))
        multiPointOutputStream.doneState.isNoMoreStream = true

        multiPointOutputStream.done(1)

        assertThat(multiPointOutputStream.noMoreStreamList).containsExactly(1)
        verify(multiPointOutputStream).ensureSync(eq(true), eq(1))
        verify(multiPointOutputStream).close(eq(1))
    }

    @Test
    fun done_notNoMoreStream() {
        val doneState = multiPointOutputStream.doneState
        doNothing().whenever(multiPointOutputStream).close(1)
        doNothing().whenever(multiPointOutputStream).ensureSync(false, 1)
        doNothing().whenever(multiPointOutputStream).inspectStreamState(doneState)
        multiPointOutputStream.noSyncLengthMap.put(1, AtomicLong(10))
        multiPointOutputStream.doneState.isNoMoreStream = false

        multiPointOutputStream.done(1)

        assertThat(multiPointOutputStream.noMoreStreamList).containsExactly(1)
        verify(multiPointOutputStream).ensureSync(eq(false), eq(1))
        verify(multiPointOutputStream).close(eq(1))
    }

    @Test(expected = IOException::class)
    fun done_syncException() {
        multiPointOutputStream.syncException = IOException()
        multiPointOutputStream.done(1)
    }

    @Test
    fun done_syncNotRun() {
        doNothing().whenever(multiPointOutputStream).close(1)
        multiPointOutputStream.noSyncLengthMap.put(1, AtomicLong(10))
        multiPointOutputStream.syncFuture = null

        multiPointOutputStream.done(1)

        assertThat(multiPointOutputStream.noMoreStreamList).containsExactly(1)
        verify(multiPointOutputStream, never()).ensureSync(eq(false), eq(1))
        verify(multiPointOutputStream).close(eq(1))
    }

    @Test
    fun runSyncDelayException() {
        val exception: IOException = mock()
        doThrow(exception).whenever(multiPointOutputStream).runSync()

        multiPointOutputStream.runSyncDelayException()
        assertThat(multiPointOutputStream.syncException).isEqualTo(exception)
    }

    @Test
    fun runSync() {
        val state = spy(MultiPointOutputStream.StreamsState())
        multiPointOutputStream.state = state

        whenever(state.isStreamsEndOrChanged).thenReturn(false, false, false, true)
        doNothing().whenever(multiPointOutputStream).parkThread(any())
        doNothing().whenever(multiPointOutputStream).unparkThread(any())
        doNothing().whenever(multiPointOutputStream).flushProcess()
        doNothing().whenever(multiPointOutputStream).inspectStreamState(state)

        val thread0: Thread = mock()
        val thread1: Thread = mock()
        multiPointOutputStream.parkedRunBlockThreadMap.put(0, thread0)
        multiPointOutputStream.parkedRunBlockThreadMap.put(1, thread1)
        multiPointOutputStream.allNoSyncLength.set(1)
        state.newNoMoreStreamBlockList.add(0)
        state.newNoMoreStreamBlockList.add(1)
        state.isNoMoreStream = true

        whenever(multiPointOutputStream.isNoNeedFlushForLength()).thenReturn(true, false)
        whenever(multiPointOutputStream.getNextParkMillisecond()).thenReturn(1L, -1L)

        multiPointOutputStream.runSync()

        // first default + scheduler one + last one.
        verify(multiPointOutputStream, times(3)).flushProcess()
        assertThat(multiPointOutputStream.parkedRunBlockThreadMap.size()).isZero()
        verify(multiPointOutputStream).unparkThread(eq(thread0))
        verify(multiPointOutputStream).unparkThread(eq(thread1))
    }

    @Test
    fun isNoNeedFlushForLength() {
        multiPointOutputStream.allNoSyncLength.set(0)
        // syncBufferSize is 0.
        assertThat(multiPointOutputStream.isNoNeedFlushForLength()).isFalse()
        multiPointOutputStream.allNoSyncLength.set(-1)
        assertThat(multiPointOutputStream.isNoNeedFlushForLength()).isTrue()
    }

    @Test
    fun getNextParkMillisecond() {
        // syncBufferIntervalMills is 0.
        whenever(multiPointOutputStream.now()).thenReturn(2L)
        multiPointOutputStream.lastSyncTimestamp.set(1L)

        assertThat(multiPointOutputStream.getNextParkMillisecond()).isEqualTo(-1L)
    }

    @Test
    fun flushProcess() {
        val outputStream: DownloadOutputStream = mock()
        doReturn(outputStream).whenever(multiPointOutputStream).outputStream(1)
        whenever(info.getBlock(1)).thenReturn(mock<BlockInfo>())

        multiPointOutputStream.allNoSyncLength.addAndGet(10)
        multiPointOutputStream.noSyncLengthMap.put(1, AtomicLong(10))
        multiPointOutputStream.outputStreamMap.put(1, mock<DownloadOutputStream>())

        multiPointOutputStream.flushProcess()

        verify(store).onSyncToFilesystemSuccess(info, 1, 10)
        assertThat(multiPointOutputStream.allNoSyncLength.get()).isZero()
        assertThat(multiPointOutputStream.noSyncLengthMap.get(1).get()).isZero()
    }

    @Test
    fun inspectAndPersist() {
        val newFuture: Future<*> = mock()
        doReturn(newFuture).whenever(multiPointOutputStream).executeSyncRunnableAsync()

        multiPointOutputStream.syncFuture = syncFuture
        multiPointOutputStream.inspectAndPersist()
        // not change
        assertThat(multiPointOutputStream.syncFuture).isEqualTo(syncFuture)

        multiPointOutputStream.syncFuture = null
        multiPointOutputStream.inspectAndPersist()
        // changed
        assertThat(multiPointOutputStream.syncFuture).isEqualTo(newFuture)
    }

    @Test(expected = IOException::class)
    fun inspectAndPersist_syncException() {
        multiPointOutputStream.syncException = IOException()
        multiPointOutputStream.inspectAndPersist()
    }

    @Test(expected = IOException::class)
    fun inspectComplete_notFull() {
        val blockInfo: BlockInfo = mock()
        whenever(info.getBlock(1)).thenReturn(blockInfo)

        whenever(blockInfo.contentLength).thenReturn(9L)
        whenever(blockInfo.currentOffset).thenReturn(10L)

        multiPointOutputStream.inspectComplete(1)
    }

    @Test(expected = IOException::class)
    fun inspectComplete_syncException() {
        multiPointOutputStream.syncException = IOException()
        multiPointOutputStream.inspectAndPersist()
    }

    @Test
    fun outputStream() {
        prepareOutputStreamEnv()

        val blockInfo: BlockInfo = mock()
        whenever(info.getBlock(0)).thenReturn(blockInfo)
        whenever(blockInfo.rangeLeft).thenReturn(10L)
        whenever(info.totalLength).thenReturn(20L)
        whenever(info.isChunked).thenReturn(false)

        assertThat(multiPointOutputStream.outputStreamMap.get(0)).isNull()
        val outputStream = multiPointOutputStream.outputStream(0)

        assertThat(outputStream).isNotNull()
        assertThat(multiPointOutputStream.outputStreamMap.get(0)).isEqualTo(outputStream)
        verify(outputStream).seek(eq(10L))
        verify(outputStream).setLength(eq(20L))
        val id = task.id
        verify(store).markFileDirty(id)
    }

    @Test
    fun close_noExist() {
        val stream0: DownloadOutputStream = mock()
        val stream1: DownloadOutputStream = mock()
        multiPointOutputStream.outputStreamMap.put(0, stream0)
        multiPointOutputStream.outputStreamMap.put(1, stream1)

        multiPointOutputStream.close(2)

        verify(stream0, never()).close()
        verify(stream1, never()).close()
        assertThat(multiPointOutputStream.outputStreamMap.size()).isEqualTo(2)
    }

    @Test
    fun close() {
        val stream0: DownloadOutputStream = mock()
        val stream1: DownloadOutputStream = mock()
        multiPointOutputStream.outputStreamMap.put(0, stream0)
        multiPointOutputStream.outputStreamMap.put(1, stream1)

        multiPointOutputStream.close(1)

        verify(stream0, never()).close()
        verify(stream1).close()
        assertThat(multiPointOutputStream.outputStreamMap.size()).isEqualTo(1)
        assertThat(multiPointOutputStream.outputStreamMap.get(0)).isEqualTo(stream0)
    }

    @Test
    fun inspectStreamState() {
        val state = MultiPointOutputStream.StreamsState()
        multiPointOutputStream.outputStreamMap.put(0, stream0)
        multiPointOutputStream.outputStreamMap.put(0, stream0)
        multiPointOutputStream.outputStreamMap.put(1, stream0)
        multiPointOutputStream.outputStreamMap.put(1, stream0)
        multiPointOutputStream.requireStreamBlocks = arrayListOf(0, 1)

        // no noMoreStreamList
        multiPointOutputStream.inspectStreamState(state)
        assertThat(state.isNoMoreStream).isFalse()
        assertThat(state.noMoreStreamBlockList).isEmpty()
        assertThat(state.newNoMoreStreamBlockList).isEmpty()

        // 1 noMoreStreamList
        multiPointOutputStream.noMoreStreamList.add(1)
        multiPointOutputStream.inspectStreamState(state)
        assertThat(state.isNoMoreStream).isFalse()
        assertThat(state.noMoreStreamBlockList).containsExactly(1)
        assertThat(state.newNoMoreStreamBlockList).containsExactly(1)

        // 1,0 noMoreStreamList
        multiPointOutputStream.noMoreStreamList.add(0)
        multiPointOutputStream.inspectStreamState(state)
        assertThat(state.isNoMoreStream).isTrue()
        assertThat(state.noMoreStreamBlockList).containsExactly(1, 0)
        assertThat(state.newNoMoreStreamBlockList).containsExactly(0)

        // 1,0 noMoreStreamList again
        multiPointOutputStream.inspectStreamState(state)
        assertThat(state.isNoMoreStream).isTrue()
        assertThat(state.noMoreStreamBlockList).containsExactly(1, 0)
        assertThat(state.newNoMoreStreamBlockList).isEmpty()
    }

    @Test
    fun setRequireStreamBlocks() {
        assertThat(multiPointOutputStream.requireStreamBlocks).isEqualTo(null)
        val requireStreamBlocks: List<Int> = arrayListOf(0, 1, 2)
        multiPointOutputStream.requireStreamBlocks = requireStreamBlocks
        assertThat(multiPointOutputStream.requireStreamBlocks).isEqualTo(requireStreamBlocks)
    }

    @Test
    fun outputStream_contain_returnDirectly() {
        val outputStream: DownloadOutputStream = mock()
        multiPointOutputStream.outputStreamMap.put(1, outputStream)
        assertThat(multiPointOutputStream.outputStream(1)).isEqualTo(outputStream)
    }

    @Test
    fun outputStream_rangeLeft0_noSeek() {
        prepareOutputStreamEnv()

        val blockInfo: BlockInfo = mock()
        whenever(info.getBlock(0)).thenReturn(blockInfo)
        whenever(blockInfo.rangeLeft).thenReturn(0L)
        whenever(info.totalLength).thenReturn(20L)
        whenever(info.isChunked).thenReturn(false)

        val outputStream = multiPointOutputStream.outputStream(0)
        verify(outputStream, never()).seek(any())
        verify(outputStream).setLength(eq(20L))
    }

    @Test
    fun outputStream_chunked_noPreAllocate() {
        prepareOutputStreamEnv()

        val blockInfo: BlockInfo = mock()
        whenever(info.getBlock(0)).thenReturn(blockInfo)
        whenever(blockInfo.rangeLeft).thenReturn(0L)
        whenever(info.isChunked).thenReturn(true)

        val outputStream = multiPointOutputStream.outputStream(0)
        verify(outputStream, never()).seek(any())
        verify(outputStream, never()).setLength(any())
    }

    @Test
    fun outputStream_nonFileScheme() {
        prepareOutputStreamEnv()

        val uri = task.uri
        whenever(uri.scheme).thenReturn("content")

        val blockInfo: BlockInfo = mock()
        whenever(info.getBlock(0)).thenReturn(blockInfo)
        whenever(blockInfo.rangeLeft).thenReturn(0L)
        whenever(info.totalLength).thenReturn(20L)
        whenever(info.isChunked).thenReturn(false)

        val outputStream = multiPointOutputStream.outputStream(0)
        verify(outputStream, never()).seek(any())
        verify(outputStream).setLength(eq(20L))
        verify(multiPointOutputStream, never()).inspectFreeSpace(any(), any())
    }

    @Test
    fun inspectFreeSpace_freeSpaceNotEnough() {
        val statFs: StatFs = mock()
        whenever(statFs.availableBytes).thenReturn(2L)

        val thrown = assertThrows(PreAllocateException::class.java) {
            multiPointOutputStream.inspectFreeSpace(statFs, 3)
        }
        assertThat(thrown.message).contains("There is Free space less than Require space: 2 < 3")
    }

    @Test
    fun inspectFreeSpace() {
        val statFs: StatFs = mock()
        whenever(statFs.availableBytes).thenReturn(2L)

        multiPointOutputStream.inspectFreeSpace(statFs, 2)
    }

    @Test
    fun catchBlockConnectException() {
        multiPointOutputStream.catchBlockConnectException(2)
        assertThat(multiPointOutputStream.noMoreStreamList).hasSize(1)
        assertThat(multiPointOutputStream.noMoreStreamList).containsExactly(2)
    }

    @Test
    fun inspectComplete_ignoreWithChunkResource() {
        val blockInfo: BlockInfo = mock()
        whenever(info.getBlock(1)).thenReturn(blockInfo)

        whenever(blockInfo.contentLength).thenReturn(-1L)
        whenever(blockInfo.currentOffset).thenReturn(10L)

        multiPointOutputStream.inspectComplete(1)
    }

    @Test
    fun runSyncDelayException_runtimeException() {
        val runtimeException = IllegalStateException("store failed")
        doThrow(runtimeException).whenever(multiPointOutputStream).runSync()
        doNothing().whenever(multiPointOutputStream).unparkThread(any())
        val thread0: Thread = mock()
        multiPointOutputStream.parkedRunBlockThreadMap.put(0, thread0)

        multiPointOutputStream.runSyncDelayException()

        val syncException = multiPointOutputStream.syncException
        assertThat(syncException).isInstanceOf(IOException::class.java)
        assertThat(syncException!!.cause).isEqualTo(runtimeException)
        // parked block threads must not hang forever
        verify(multiPointOutputStream).unparkThread(eq(thread0))
        assertThat(multiPointOutputStream.parkedRunBlockThreadMap.size()).isZero()
    }

    @Test
    fun close_removeNoSyncLength() {
        val stream1: DownloadOutputStream = mock()
        multiPointOutputStream.outputStreamMap.put(1, stream1)
        multiPointOutputStream.noSyncLengthMap.put(0, AtomicLong())
        multiPointOutputStream.noSyncLengthMap.put(1, AtomicLong(3))
        multiPointOutputStream.allNoSyncLength.set(3)

        multiPointOutputStream.close(1)

        assertThat(multiPointOutputStream.noSyncLengthMap.size()).isEqualTo(1)
        assertThat(multiPointOutputStream.noSyncLengthMap.get(1)).isNull()
        assertThat(multiPointOutputStream.allNoSyncLength.get()).isZero()
    }

    @Test
    fun flushProcess_inconsistentMaps() {
        whenever(info.getBlock(2)).thenReturn(mock<BlockInfo>())
        val stream2: DownloadOutputStream = mock()
        // block 0 has a no-sync entry but no stream anymore.
        multiPointOutputStream.noSyncLengthMap.put(0, AtomicLong(5))
        multiPointOutputStream.noSyncLengthMap.put(2, AtomicLong(10))
        multiPointOutputStream.outputStreamMap.put(2, stream2)
        multiPointOutputStream.allNoSyncLength.set(15)

        multiPointOutputStream.flushProcess()

        verify(stream2).flushAndSync()
        verify(store).onSyncToFilesystemSuccess(info, 2, 10)
        verify(store, never()).onSyncToFilesystemSuccess(eq(info), eq(0), any())
        assertThat(multiPointOutputStream.noSyncLengthMap.get(2).get()).isZero()
        assertThat(multiPointOutputStream.allNoSyncLength.get()).isEqualTo(5L)
    }

    @Test
    fun outputStream_markFileDirtyBeforeCreateFile() {
        prepareOutputStreamEnv()
        val blockInfo: BlockInfo = mock()
        whenever(info.getBlock(0)).thenReturn(blockInfo)
        whenever(info.isChunked).thenReturn(true)
        val factory = OkDownload.with().outputStreamFactory

        multiPointOutputStream.outputStream(0)

        inOrder(store, factory) {
            verify(store).markFileDirty(task.id)
            verify(factory).create(any<Context>(), any<Uri>(), any())
        }
    }

    @Test
    fun outputStream_closeStreamWhenSetupFailed() {
        prepareOutputStreamEnv()
        val outputStream: DownloadOutputStream = mock()
        whenever(
            OkDownload.with().outputStreamFactory.create(any<Context>(), any<Uri>(), any())
        ).thenReturn(outputStream)
        val blockInfo: BlockInfo = mock()
        whenever(info.getBlock(0)).thenReturn(blockInfo)
        whenever(blockInfo.rangeLeft).thenReturn(10L)
        val seekError = IOException("seek failed")
        doThrow(seekError).whenever(outputStream).seek(any())

        val thrown = assertThrows(IOException::class.java) {
            multiPointOutputStream.outputStream(0)
        }

        assertThat(thrown).isEqualTo(seekError)
        verify(outputStream).close()
        assertThat(multiPointOutputStream.outputStreamMap.get(0)).isNull()
        assertThat(multiPointOutputStream.noSyncLengthMap.get(0)).isNull()
    }

    private fun prepareOutputStreamEnv() {
        whenever(OkDownload.with().outputStreamFactory.supportSeek()).thenReturn(true)
        whenever(OkDownload.with().processFileStrategy.isPreAllocateLength(task)).thenReturn(true)
        whenever(
            OkDownload.with().outputStreamFactory.create(any<Context>(), any<Uri>(), any())
        ).thenReturn(mock<DownloadOutputStream>())
        // recreate for new values of support-seek and pre-allocate-length.
        multiPointOutputStream = spy(MultiPointOutputStream(task, info, store))
        doNothing().whenever(multiPointOutputStream).inspectFreeSpace(any(), any())

        val uri: Uri = mock()
        whenever(task.uri).thenReturn(uri)
        whenever(uri.scheme).thenReturn("file")
    }
}
