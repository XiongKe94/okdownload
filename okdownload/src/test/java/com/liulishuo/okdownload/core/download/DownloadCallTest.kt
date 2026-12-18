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

import android.net.Uri
import com.liulishuo.okdownload.DownloadListener
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.TestUtils.mockOkDownload
import com.liulishuo.okdownload.core.breakpoint.BlockInfo
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.breakpoint.DownloadStore
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import com.liulishuo.okdownload.core.file.FileLock
import com.liulishuo.okdownload.core.file.MultiPointOutputStream
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.util.concurrent.ExecutionException
import java.util.concurrent.Future

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DownloadCallTest {

    private lateinit var call: DownloadCall

    @Mock
    private lateinit var task: DownloadTask

    @Mock
    private lateinit var info: BreakpointInfo

    @Mock
    private lateinit var store: DownloadStore

    @Mock
    private lateinit var fileLock: FileLock
    private lateinit var blockChainList: ArrayList<DownloadChain>

    companion object {
        @BeforeClass
        @JvmStatic
        fun setupClass() {
            mockOkDownload()
        }

        private fun mockRemoteCheck(): BreakpointRemoteCheck {
            val remoteCheck: BreakpointRemoteCheck = mock()
            whenever(remoteCheck.getCauseOrThrow())
                .thenReturn(ResumeFailedCause.RESPONSE_PRECONDITION_FAILED)
            return remoteCheck
        }
    }

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        whenever(task.uri).thenReturn(mock<Uri>())
        whenever(task.file).thenReturn(File("certain-path"))
        whenever(task.listener).thenReturn(mock<DownloadListener>())
        blockChainList = spy(ArrayList())
        call = spy(DownloadCall(task, false, blockChainList, store))

        val mockFuture: Future<*> = mock()
        doReturn(mockFuture).whenever(call).submitChain(any())
        whenever(mockFuture.isDone).thenReturn(true)

        whenever(info.blockCount).thenReturn(3)
        whenever(info.totalLength).thenReturn(30L)
        whenever(info.getBlock(0)).thenReturn(BlockInfo(0, 10, 0))
        whenever(info.getBlock(1)).thenReturn(BlockInfo(10, 10, 0))
        whenever(info.getBlock(2)).thenReturn(BlockInfo(20, 10, 0))

        whenever(store.get(any())).thenReturn(info)
        whenever(task.url).thenReturn("https://jacksgong.com")
    }

    private fun setupFileStrategy() {
        mockOkDownload()

        val fileStrategy = OkDownload.with().processFileStrategy
        whenever(fileStrategy.fileLock).thenReturn(fileLock)
    }

    @Test
    fun execute_createIfNon() {
        whenever(store.get(any())).thenReturn(null)
        whenever(store.createAndInsert(task)).thenReturn(info)
        doReturn(mockRemoteCheck()).whenever(call).createRemoteCheck(eq(info))
        doReturn(mock<BreakpointLocalCheck>()).whenever(call).createLocalCheck(eq(info), any())
        doNothing().whenever(call).start(any(), eq(info))

        call.execute()

        verify(store).createAndInsert(task)
        verify(call).setInfoToTask(eq(info))
    }

    @Test
    fun execute_remoteCheck() {
        val remoteCheck = mockRemoteCheck()
        doReturn(remoteCheck).whenever(call).createRemoteCheck(eq(info))
        doReturn(mock<BreakpointLocalCheck>()).whenever(call).createLocalCheck(eq(info), any())
        doNothing().whenever(call).start(any(), eq(info))

        call.execute()

        verify(remoteCheck).check()
    }

    @Test
    fun execute_waitForRelease() {
        setupFileStrategy()

        val remoteCheck = mockRemoteCheck()
        doReturn(remoteCheck).whenever(call).createRemoteCheck(eq(info))
        doReturn(mock<BreakpointLocalCheck>()).whenever(call).createLocalCheck(eq(info), any())
        doNothing().whenever(call).start(any(), eq(info))
        whenever(task.file).thenReturn(File("certain-path"))

        call.execute()

        verify(fileLock).waitForRelease(eq(File("certain-path").absolutePath))
    }

    @Test
    fun execute_reuseAnotherInfo() {
        doReturn(mockRemoteCheck()).whenever(call).createRemoteCheck(eq(info))
        doReturn(mock<BreakpointLocalCheck>()).whenever(call).createLocalCheck(eq(info), any())
        doNothing().whenever(call).start(any(), eq(info))

        call.execute()

        val strategy = OkDownload.with().downloadStrategy
        verify(strategy).inspectAnotherSameInfo(eq(task), eq(info), eq(0L))
    }

    @Test
    fun execute_localCheck() {
        val localCheck: BreakpointLocalCheck = mock()
        val remoteCheck = mockRemoteCheck()
        doReturn(remoteCheck).whenever(call).createRemoteCheck(eq(info))
        doReturn(localCheck).whenever(call).createLocalCheck(eq(info), any())
        doNothing().whenever(call).start(any(), eq(info))

        whenever(remoteCheck.isResumable).thenReturn(false)
        call.execute()
        verify(localCheck, never()).check()

        whenever(remoteCheck.isResumable).thenReturn(true)
        call.execute()
        verify(localCheck).check()
    }

    @Test
    fun execute_assembleBlockData() {
        setupFileStrategy()

        val fileStrategy = OkDownload.with().processFileStrategy
        val localCheck: BreakpointLocalCheck = mock()
        val remoteCheck = mockRemoteCheck()
        val failedCauseByRemote: ResumeFailedCause = mock()
        val failedCauseByLocal: ResumeFailedCause = mock()
        doReturn(remoteCheck).whenever(call).createRemoteCheck(eq(info))
        doReturn(localCheck).whenever(call).createLocalCheck(eq(info), any())
        doReturn(failedCauseByRemote).whenever(remoteCheck).getCauseOrThrow()
        doReturn(failedCauseByLocal).whenever(localCheck).getCauseOrThrow()
        doNothing().whenever(call).assembleBlockAndCallbackFromBeginning(
            eq(info), eq(remoteCheck), any()
        )
        doNothing().whenever(call).start(any(), eq(info))

        whenever(remoteCheck.isResumable).thenReturn(false)
        call.execute()
        verify(call).assembleBlockAndCallbackFromBeginning(
            eq(info), eq(remoteCheck), eq(failedCauseByRemote)
        )
        verify(fileStrategy).discardProcess(eq(task))

        whenever(remoteCheck.isResumable).thenReturn(true)
        whenever(localCheck.isDirty).thenReturn(false)
        call.execute()
        verify(call, never()).assembleBlockAndCallbackFromBeginning(
            eq(info), eq(remoteCheck), eq(failedCauseByLocal)
        )
        // callback download from breakpoint.
        val listener = OkDownload.with().callbackDispatcher.dispatch()
        verify(listener).downloadFromBreakpoint(eq(task), eq(info))

        whenever(localCheck.isDirty).thenReturn(true)
        call.execute()
        verify(call).assembleBlockAndCallbackFromBeginning(
            eq(info), eq(remoteCheck), eq(failedCauseByLocal)
        )
        verify(fileStrategy, times(2)).discardProcess(eq(task))
    }

    @Test
    fun execute_start() {
        doReturn(mockRemoteCheck()).whenever(call).createRemoteCheck(eq(info))
        doReturn(mock<BreakpointLocalCheck>()).whenever(call).createLocalCheck(eq(info), any())
        doNothing().whenever(call).start(any(), eq(info))

        call.execute()
        verify(call).start(any(), eq(info))
    }

    @Test
    fun execute_preconditionFailed() {
        setupFileStrategy()

        val cache: DownloadCache = mock()
        doReturn(cache).whenever(call).createCache(eq(info))
        whenever(cache.isPreconditionFailed).thenReturn(true, false)
        val resumeFailedCause: ResumeFailedCause = mock()
        doReturn(resumeFailedCause).whenever(cache).resumeFailedCause
        doNothing().whenever(call).start(eq(cache), eq(info))
        whenever(cache.outputStream).thenReturn(mock<MultiPointOutputStream>())
        doReturn(mockRemoteCheck()).whenever(call).createRemoteCheck(eq(info))
        doReturn(mock<BreakpointLocalCheck>()).whenever(call).createLocalCheck(eq(info), any())

        call.execute()

        verify(call, times(2)).start(eq(cache), eq(info))
        val fileStrategy = OkDownload.with().processFileStrategy
        val id = task.id
        verify(store).remove(eq(id))
        verify(fileStrategy, times(2)).discardProcess(eq(task))
    }

    @Test
    fun execute_preconditionFailedMaxTimes() {
        val dispatcher = OkDownload.with().callbackDispatcher
        val cache: DownloadCache = mock()
        doReturn(cache).whenever(call).createCache(eq(info))

        doNothing().whenever(call).start(eq(cache), eq(info))
        doReturn(mockRemoteCheck()).whenever(call).createRemoteCheck(eq(info))
        doReturn(mock<BreakpointLocalCheck>()).whenever(call).createLocalCheck(eq(info), any())
        doReturn(mock<DownloadListener>()).whenever(dispatcher).dispatch()

        whenever(cache.isPreconditionFailed).thenReturn(true)
        call.execute()

        verify(call, times(DownloadCall.MAX_COUNT_RETRY_FOR_PRECONDITION_FAILED + 1))
            .start(eq(cache), eq(info))

        // only once.
        val listener = OkDownload.with().callbackDispatcher.dispatch()
        verify(listener).taskStart(eq(task))
    }

    @Test
    fun execute_urlIsEmpty() {
        whenever(task.url).thenReturn("")

        call.execute()

        val listener = OkDownload.with().callbackDispatcher.dispatch()

        verify(call, never()).start(any(), any())

        val captor = argumentCaptor<IOException>()
        verify(listener).taskEnd(eq(task), eq(EndCause.ERROR), captor.capture())
        val exception = captor.firstValue
        assertThat(exception.message).isEqualTo("unexpected url: ")
    }

    @Test
    fun execute_finish() {
        setupFileStrategy()

        assertThat(call.isFinishing).isFalse()

        val okDownload = OkDownload.with()
        val dispatcher = OkDownload.with().callbackDispatcher
        val cache: DownloadCache = mock()
        val listener: DownloadListener = mock()
        val fileStrategy = okDownload.processFileStrategy
        val iOException: IOException = mock()
        val multiPointOutputStream: MultiPointOutputStream = mock()

        doNothing().whenever(call).start(eq(cache), eq(info))
        doReturn(mockRemoteCheck()).whenever(call).createRemoteCheck(eq(info))
        doReturn(mock<BreakpointLocalCheck>()).whenever(call).createLocalCheck(eq(info), any())

        doReturn(info).whenever(store).createAndInsert(eq(task))
        doReturn(listener).whenever(dispatcher).dispatch()
        doReturn(cache).whenever(call).createCache(eq(info))
        whenever(cache.realCause).thenReturn(iOException)
        whenever(cache.outputStream).thenReturn(multiPointOutputStream)

        call.isCanceled = true
        call.execute()
        assertThat(call.isFinishing).isTrue()
        // no callback when cancel status, because it has been handled on the cancel operation.
        verify(listener, never()).taskEnd(any(), any(), anyOrNull())

        call.isCanceled = false
        call.execute()
        verify(listener).taskEnd(eq(task), eq(EndCause.COMPLETED), anyOrNull())
        verify(store).onTaskEnd(eq(task.id), eq(EndCause.COMPLETED), anyOrNull())
        val id = task.id
        verify(store).markFileClear(eq(id))
        verify(fileStrategy).completeProcessStream(eq(multiPointOutputStream), eq(task))
        verify(cache, times(1)).redirectLocation = anyOrNull()

        whenever(cache.isPreAllocateFailed).thenReturn(true)
        call.execute()
        verify(listener).taskEnd(task, EndCause.PRE_ALLOCATE_FAILED, iOException)
        verify(cache, times(2)).redirectLocation = anyOrNull()

        whenever(cache.isFileBusyAfterRun).thenReturn(true)
        call.execute()
        verify(listener).taskEnd(task, EndCause.FILE_BUSY, null)
        verify(cache, times(3)).redirectLocation = anyOrNull()

        whenever(cache.isServerCanceled).thenReturn(true)
        call.execute()
        verify(listener).taskEnd(task, EndCause.ERROR, iOException)
        verify(cache, times(4)).redirectLocation = anyOrNull()

        whenever(cache.isUserCanceled).thenReturn(false)
        whenever(cache.isServerCanceled).thenReturn(false)
        whenever(cache.isUnknownError).thenReturn(true)
        call.execute()
        verify(listener, times(2)).taskEnd(task, EndCause.ERROR, iOException)
        verify(cache, times(5)).redirectLocation = anyOrNull()
    }

    @Test
    fun execute_finish_storeThrowsOnTaskEnd() {
        setupFileStrategy()

        val dispatcher = OkDownload.with().callbackDispatcher
        val cache: DownloadCache = mock()
        val listener: DownloadListener = mock()

        doNothing().whenever(call).start(eq(cache), eq(info))
        doReturn(mockRemoteCheck()).whenever(call).createRemoteCheck(eq(info))
        doReturn(mock<BreakpointLocalCheck>()).whenever(call).createLocalCheck(eq(info), any())
        doReturn(listener).whenever(dispatcher).dispatch()
        doReturn(cache).whenever(call).createCache(eq(info))
        whenever(cache.outputStream).thenReturn(mock<MultiPointOutputStream>())
        doThrow(IllegalStateException("db closed")).whenever(store)
            .onTaskEnd(any(), any(), anyOrNull())
        doThrow(IllegalStateException("db closed")).whenever(store).markFileClear(any())

        // must not crash the pool thread, and must still deliver taskEnd.
        call.execute()

        verify(listener).taskEnd(eq(task), eq(EndCause.COMPLETED), anyOrNull())
    }

    @Test
    fun startBlocks_executionException() {
        val cache: DownloadCache = mock()
        call.cache = cache
        val future: Future<*> = mock()
        whenever(future.isDone).thenReturn(false)
        val error = OutOfMemoryError()
        whenever(future.get()).thenThrow(ExecutionException(error))
        doReturn(future).whenever(call).submitChain(any())

        call.startBlocks(listOf(mock()))

        val captor = argumentCaptor<IOException>()
        verify(cache).catchException(captor.capture())
        assertThat(captor.firstValue.cause).isEqualTo(error)
    }

    @Test
    fun finished_callToDispatch() {
        call.finished()

        verify(OkDownload.with().downloadDispatcher).finish(call)
    }

    @Test
    fun compareTo() {
        val compareCall: DownloadCall = mock()
        whenever(compareCall.priority).thenReturn(6)
        whenever(call.priority).thenReturn(3)

        val result = call.compareTo(compareCall)
        assertThat(result).isEqualTo(3)
    }

    @Test
    fun start() {
        val cache: DownloadCache = mock()
        val outputStream: MultiPointOutputStream = mock()
        doNothing().whenever(call).startBlocks(any())
        whenever(cache.outputStream).thenReturn(outputStream)

        call.start(cache, info)
        val captor = argumentCaptor<List<DownloadChain>>()
        verify(call).startBlocks(captor.capture())

        val chainList = captor.firstValue
        assertThat(chainList.size).isEqualTo(3)
        assertThat(chainList[0].blockIndex).isEqualTo(0)
        assertThat(chainList[1].blockIndex).isEqualTo(1)
        assertThat(chainList[2].blockIndex).isEqualTo(2)

        val setRequireStreamBlocksCaptor = argumentCaptor<List<Int>>()
        verify(outputStream).requireStreamBlocks = setRequireStreamBlocksCaptor.capture()

        val blockIndexList = setRequireStreamBlocksCaptor.firstValue
        assertThat(blockIndexList.size).isEqualTo(3)
        assertThat(blockIndexList[0]).isEqualTo(0)
        assertThat(blockIndexList[1]).isEqualTo(1)
        assertThat(blockIndexList[2]).isEqualTo(2)
    }

    @Test
    fun startBlocks() {
        val runningBlockList: ArrayList<DownloadChain> = spy(ArrayList())
        call = spy(DownloadCall(task, false, runningBlockList, store))

        val mockFuture: Future<*> = mock()
        doReturn(mockFuture).whenever(call).submitChain(any())

        val chains: MutableList<DownloadChain> = ArrayList()
        chains.add(mock())
        chains.add(mock())
        chains.add(mock())

        call.startBlocks(chains)

        verify(call, times(3)).submitChain(any())
        verify(runningBlockList).addAll(eq(chains))
        verify(runningBlockList).removeAll(eq(chains))
    }

    @Test
    fun cancel() {
        assertThat(call.cancel()).isTrue()
        // canceled
        assertThat(call.cancel()).isFalse()
    }

    @Test
    fun cancel_cache() {
        val cache: DownloadCache = mock()
        val outputStream: MultiPointOutputStream = mock()
        call.cache = cache
        whenever(cache.outputStream).thenReturn(outputStream)
        call.cancel()

        verify(call.cache!!).setUserCanceled()
        verify(outputStream).cancelAsync()
    }

    @Test
    fun cancel_finishing() {
        call.isFinishing = true
        assertThat(call.cancel()).isFalse()
        val dispatcher = OkDownload.with().downloadDispatcher
        verify(dispatcher, never()).flyingCanceled(eq(call))
    }

    @Suppress("UNCHECKED_CAST")
    @Test
    fun cancel_chains() {
        val mockChain: DownloadChain = mock()
        call.blockChainList.add(mockChain)
        // the list is typed as non-null on Kotlin, but a null element is what this case is about.
        (call.blockChainList as ArrayList<DownloadChain?>).add(null)
        assertThat(call.cancel()).isTrue()
        verify(mockChain).cancel()
        call.blockChainList.clear()
    }

    @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
    @Test
    fun cancel_current_thread_interrupt() {
        val mockThread: Thread = mock()
        call.currentThread = mockThread
        call.cancel()
        verify(mockThread).interrupt()

        call.currentThread = null
        call.isCanceled = false
        call.isFinishing = false
        doReturn(null).whenever(blockChainList as java.util.Collection<*>).toArray()
        assertThat(call.cancel()).isTrue()
    }

    @Test
    fun assembleBlockAndCallbackFromBeginning() {
        val remoteCheck = mockRemoteCheck()
        val failedCause: ResumeFailedCause = mock()

        call.assembleBlockAndCallbackFromBeginning(info, remoteCheck, failedCause)

        val listener = OkDownload.with().callbackDispatcher.dispatch()
        verify(listener).downloadFromBeginning(eq(task), eq(info), eq(failedCause))
    }
}
