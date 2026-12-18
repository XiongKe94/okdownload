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


package com.liulishuo.okdownload.core.dispatcher

import com.liulishuo.okdownload.DownloadListener
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.TestUtils.mockOkDownload
import com.liulishuo.okdownload.core.IdentifiedTask
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.breakpoint.DownloadStore
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.EndCause.CANCELED
import com.liulishuo.okdownload.core.cause.EndCause.FILE_BUSY
import com.liulishuo.okdownload.core.cause.EndCause.SAME_TASK_BUSY
import com.liulishuo.okdownload.core.download.DownloadCall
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
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.UnknownHostException
import java.util.concurrent.ExecutorService

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DownloadDispatcherTest {

    private lateinit var dispatcher: DownloadDispatcher

    private lateinit var readyAsyncCalls: MutableList<DownloadCall>

    private lateinit var runningAsyncCalls: MutableList<DownloadCall>
    private lateinit var runningSyncCalls: MutableList<DownloadCall>
    private lateinit var finishingCalls: MutableList<DownloadCall>

    @Mock
    private lateinit var store: DownloadStore
    private val existFile = File("./p-path/filename")

    companion object {
        @BeforeClass
        @JvmStatic
        fun setupClass() {
            mockOkDownload()
            Util.logger = mock()
        }
    }

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        readyAsyncCalls = spy(ArrayList())
        runningAsyncCalls = spy(ArrayList())
        runningSyncCalls = spy(ArrayList())
        finishingCalls = spy(ArrayList())

        dispatcher = spy(
            DownloadDispatcher(
                readyAsyncCalls, runningAsyncCalls, runningSyncCalls,
                finishingCalls
            )
        )
        dispatcher.setDownloadStore(store)

        doReturn(mock<ExecutorService>()).whenever(dispatcher).executorService
        doNothing().whenever(dispatcher).syncRunCall(any())

        existFile.parentFile!!.mkdirs()
        existFile.createNewFile()
    }

    @After
    fun tearDown() {
        existFile.delete()
        existFile.parentFile!!.delete()
    }

    private fun mockTask(): DownloadTask {
        val mockTask: DownloadTask = mock()
        whenever(mockTask.listener).thenReturn(mock<DownloadListener>())
        whenever(mockTask.file).thenReturn(File("/sdcard/abc" + mockTask.hashCode()))
        return mockTask
    }

    @Test
    fun enqueue_conflict_notEnqueue() {
        val mockReadyTask = mockTask()
        val readyCall = DownloadCall.create(mockReadyTask, true, store)
        readyAsyncCalls.add(readyCall)

        val mockRunningAsyncTask = mockTask()
        val runningAsyncCall = spy(DownloadCall.create(mockRunningAsyncTask, true, store))
        runningAsyncCalls.add(runningAsyncCall)

        val mockRunningSyncTask = mockTask()
        val runningSyncCall = DownloadCall.create(mockRunningSyncTask, false, store)
        runningSyncCalls.add(runningSyncCall)

        dispatcher.enqueue(mockReadyTask)
        dispatcher.enqueue(mockRunningAsyncTask)
        dispatcher.execute(mockRunningSyncTask)

        assertThat(readyAsyncCalls).containsOnlyOnce(readyCall)
        assertThat(runningAsyncCalls).containsOnlyOnce(runningAsyncCall)
        assertThat(runningSyncCalls).containsOnlyOnce(runningSyncCall)

        verifyTaskEnd(mockReadyTask, SAME_TASK_BUSY, null)
        verifyTaskEnd(mockRunningAsyncTask, SAME_TASK_BUSY, null)
        verifyTaskEnd(mockRunningSyncTask, SAME_TASK_BUSY, null)

        val mockFileBusyTask1 = mockTask()
        doReturn(mockReadyTask.file).whenever(mockFileBusyTask1).file
        dispatcher.enqueue(mockFileBusyTask1)
        verifyTaskEnd(mockFileBusyTask1, FILE_BUSY, null)

        val mockFileBusyTask2 = mockTask()
        doReturn(mockRunningAsyncTask.file).whenever(mockFileBusyTask2).file
        dispatcher.execute(mockFileBusyTask2)
        verifyTaskEnd(mockFileBusyTask2, FILE_BUSY, null)

        val mockFileBusyTask3 = mockTask()
        doReturn(mockRunningSyncTask.file).whenever(mockFileBusyTask3).file
        dispatcher.enqueue(mockFileBusyTask3)
        verifyTaskEnd(mockFileBusyTask3, FILE_BUSY, null)

        // ignore canceled
        assertThat(runningAsyncCalls.size).isEqualTo(1)
        whenever(runningAsyncCall.isCanceled).thenReturn(true)
        dispatcher.enqueue(mockRunningAsyncTask)
        assertThat(runningAsyncCalls.size).isEqualTo(2)
    }

    private fun verifyTaskEnd(task: DownloadTask, cause: EndCause, realCause: Exception?) {
        verify(OkDownload.with().callbackDispatcher.dispatch()).taskEnd(task, cause, realCause)
    }

    @Test
    fun enqueue_maxTaskCountControl() {
        maxRunningTask()

        val mockTask = mockTask()
        dispatcher.enqueue(mockTask)

        assertThat(readyAsyncCalls).hasSize(1)
        assertThat(readyAsyncCalls[0].task).isEqualTo(mockTask)

        assertThat(runningSyncCalls).isEmpty()
        assertThat(runningAsyncCalls).hasSize(dispatcher.maxParallelRunningCount)
    }

    @Test
    fun enqueue_countIgnoreCanceled() {
        maxRunningTask()

        assertThat(runningAsyncCalls).hasSize(dispatcher.maxParallelRunningCount)

        val task = mockTask()
        val canceledCall = runningAsyncCalls[0]
        dispatcher.cancel(canceledCall.task)
        // maybe here is bad design, because of here relate to DownloadCall#cancel we have to invoke
        // flyingCanceled manually which does on DownloadCall#cancel
        dispatcher.flyingCanceled(canceledCall)

        dispatcher.enqueue(task)

        assertThat(readyAsyncCalls).hasSize(0)
        assertThat(runningAsyncCalls).hasSize(dispatcher.maxParallelRunningCount + 1)
        assertThat(runningAsyncCalls[dispatcher.maxParallelRunningCount].task).isEqualTo(task)
        assertThat(runningSyncCalls).isEmpty()
    }

    @Test
    fun enqueue_priority() {
        val mockTask1 = mockTask()
        whenever(mockTask1.priority).thenReturn(1)

        val mockTask2 = mockTask()
        whenever(mockTask2.priority).thenReturn(2)

        val mockTask3 = mockTask()
        whenever(mockTask3.priority).thenReturn(3)

        maxRunningTask()

        dispatcher.enqueue(mockTask2)
        dispatcher.enqueue(mockTask1)
        dispatcher.enqueue(mockTask3)

        assertThat(readyAsyncCalls[0].task).isEqualTo(mockTask3)
        assertThat(readyAsyncCalls[1].task).isEqualTo(mockTask2)
        assertThat(readyAsyncCalls[2].task).isEqualTo(mockTask1)
    }

    private fun maxRunningTask() {
        for (i in 0 until dispatcher.maxParallelRunningCount) {
            dispatcher.enqueue(mockTask())
        }
    }

    @Test
    fun enqueue_tasks() {
        mockOkDownload()
        val callbackDispatcher = OkDownload.with().callbackDispatcher

        val tasks = arrayOf<DownloadTask>(mock(), mock(), mock())

        doReturn(true).whenever(dispatcher).inspectCompleted(any(), any())
        doReturn(true).whenever(dispatcher).inspectForConflict(any(), any(), any(), any())

        dispatcher.enqueue(tasks)

        verify(callbackDispatcher).endTasks(any(), any(), any())
    }

    @Test
    fun enqueue_tasksWithNetworkNotAvailable() {
        mockOkDownload()
        val callbackDispatcher = OkDownload.with().callbackDispatcher
        val downloadStrategy = OkDownload.with().downloadStrategy

        val tasks = arrayOf<DownloadTask>(mock(), mock(), mock())

        doThrow(UnknownHostException::class).whenever(downloadStrategy).inspectNetworkAvailable()
        dispatcher.enqueue(tasks)

        val listCaptor = argumentCaptor<MutableCollection<DownloadTask>>()

        verify(callbackDispatcher, never()).endTasks(any(), any(), any())
        assertThat(readyAsyncCalls).isEmpty()
        verify(dispatcher, never()).executorService

        val causeCaptor = argumentCaptor<Exception>()
        verify(callbackDispatcher).endTasksWithError(listCaptor.capture(), causeCaptor.capture())

        assertThat(listCaptor.firstValue).containsExactly(*tasks)
        assertThat(causeCaptor.firstValue).isExactlyInstanceOf(UnknownHostException::class.java)
    }

    @Test
    fun execute() {
        val mockTask = mockTask()

        dispatcher.execute(mockTask)

        val callCaptor = argumentCaptor<DownloadCall>()

        verify(runningSyncCalls).add(callCaptor.capture())
        val call = callCaptor.firstValue

        assertThat(call.task).isEqualTo(mockTask)
        verify(dispatcher).syncRunCall(call)
    }

    @Test
    fun cancel_readyAsyncCall() {
        mockOkDownload()
        val listener = OkDownload.with().callbackDispatcher.dispatch()

        val task: DownloadTask = mock()
        whenever(task.id).thenReturn(1)
        val call = spy(DownloadCall.create(task, false, store))
        readyAsyncCalls.add(call)
        dispatcher.cancel(task)
        verify(call, never()).cancel()
        verify(store, never()).onTaskEnd(eq(1), eq(CANCELED), anyOrNull())

        verify(listener).taskEnd(eq(task), eq(CANCELED), anyOrNull())
        assertThat(readyAsyncCalls.isEmpty()).isTrue()
    }

    @Test
    fun cancel_runningAsync() {
        mockOkDownload()

        val listener = OkDownload.with().callbackDispatcher.dispatch()
        val task: DownloadTask = mock()
        whenever(task.id).thenReturn(1)
        val call = spy(DownloadCall.create(task, false, store))

        runningAsyncCalls.add(call)
        dispatcher.cancel(task)
        verify(call).cancel()
        verify(listener).taskEnd(eq(task), eq(CANCELED), anyOrNull())
    }

    @Test
    fun cancel_runningSync() {
        val listener = OkDownload.with().callbackDispatcher.dispatch()
        val task: DownloadTask = mock()
        whenever(task.id).thenReturn(1)
        val call = spy(DownloadCall.create(task, false, store))

        runningSyncCalls.add(call)
        dispatcher.cancel(task)
        verify(call).cancel()
        verify(listener).taskEnd(eq(task), eq(CANCELED), anyOrNull())
    }

    @Test
    fun cancel_notSameReferenceButSameId_runningSync() {
        val listener = OkDownload.with().callbackDispatcher.dispatch()
        val runningSyncTask: DownloadTask = mock()
        val runningAsyncTask: DownloadTask = mock()
        val readyAsyncTask: DownloadTask = mock()
        whenever(runningSyncTask.id).thenReturn(1)
        whenever(runningAsyncTask.id).thenReturn(1)
        whenever(readyAsyncTask.id).thenReturn(1)

        val sameIdTask: DownloadTask = mock()
        whenever(sameIdTask.id).thenReturn(1)

        val runningSyncCall = spy(DownloadCall.create(runningSyncTask, false, store))
        runningSyncCalls.add(runningSyncCall)

        dispatcher.cancel(sameIdTask)

        verify(runningSyncCall).cancel()
        verify(listener).taskEnd(eq(runningSyncTask), eq(CANCELED), anyOrNull())
    }

    @Test
    fun cancel_notSameReferenceButSameId_runningAsync() {
        val listener = OkDownload.with().callbackDispatcher.dispatch()
        val runningSyncTask: DownloadTask = mock()
        val runningAsyncTask: DownloadTask = mock()
        val readyAsyncTask: DownloadTask = mock()
        whenever(runningSyncTask.id).thenReturn(1)
        whenever(runningAsyncTask.id).thenReturn(1)
        whenever(readyAsyncTask.id).thenReturn(1)

        val sameIdTask: DownloadTask = mock()
        whenever(sameIdTask.id).thenReturn(1)

        val runningAsyncCall = spy(DownloadCall.create(runningAsyncTask, false, store))
        runningAsyncCalls.add(runningAsyncCall)

        dispatcher.cancel(sameIdTask)

        verify(runningAsyncCall).cancel()
        verify(listener).taskEnd(eq(runningAsyncTask), eq(CANCELED), anyOrNull())
    }

    @Test
    fun cancel_notSameReferenceButSameId_readyAsync() {
        val listener = OkDownload.with().callbackDispatcher.dispatch()
        val runningSyncTask: DownloadTask = mock()
        val runningAsyncTask: DownloadTask = mock()
        val readyAsyncTask: DownloadTask = mock()
        whenever(runningSyncTask.id).thenReturn(1)
        whenever(runningAsyncTask.id).thenReturn(1)
        whenever(readyAsyncTask.id).thenReturn(1)

        val readyAsyncCall = spy(DownloadCall.create(readyAsyncTask, false, store))
        readyAsyncCalls.add(readyAsyncCall)

        val sameIdTask: DownloadTask = mock()
        whenever(sameIdTask.id).thenReturn(1)

        dispatcher.cancel(sameIdTask)

        verify(listener).taskEnd(eq(readyAsyncTask), eq(CANCELED), anyOrNull())
    }

    @Test
    fun cancel_withId() {
        doReturn(true).whenever(dispatcher).cancelLocked(any<IdentifiedTask>())
        dispatcher.cancel(1)
        val captor = argumentCaptor<IdentifiedTask>()
        verify(dispatcher).cancelLocked(captor.capture())
        assertThat(captor.firstValue.id).isEqualTo(1)
    }

    @Test
    fun cancel_bunch() {
        mockOkDownload()

        val callbackDispatcher = OkDownload.with().callbackDispatcher

        val readyASyncCallTask: DownloadTask = mock()
        whenever(readyASyncCallTask.id).thenReturn(1)
        val readyAsyncCall = spy(DownloadCall.create(readyASyncCallTask, false, store))
        readyAsyncCalls.add(readyAsyncCall)

        val runningAsyncCallTask: DownloadTask = mock()
        whenever(runningAsyncCallTask.id).thenReturn(2)
        val runningAsyncCall = spy(DownloadCall.create(runningAsyncCallTask, false, store))
        runningSyncCalls.add(runningAsyncCall)

        val runningSyncCallTask: DownloadTask = mock()
        whenever(runningSyncCallTask.id).thenReturn(3)
        val runningSyncCall = spy(DownloadCall.create(runningSyncCallTask, false, store))
        runningSyncCalls.add(runningSyncCall)

        val tasks = arrayOf(readyASyncCallTask, runningAsyncCallTask, runningSyncCallTask)

        dispatcher.cancel(tasks)

        val callbackCanceledList = argumentCaptor<MutableCollection<DownloadTask>>()
        verify(callbackDispatcher).endTasksWithCanceled(callbackCanceledList.capture())
        assertThat(callbackCanceledList.firstValue)
            .containsExactly(readyASyncCallTask, runningAsyncCallTask, runningSyncCallTask)

        verify(store, never()).onTaskEnd(eq(1), eq(CANCELED), anyOrNull())

        verify(readyAsyncCall, never()).cancel()
        verify(runningAsyncCall).cancel()
        verify(runningSyncCall).cancel()
    }

    private fun mockTask(id: Int): DownloadTask {
        val task: DownloadTask = mock()
        whenever(task.id).thenReturn(id)
        return task
    }

    @Test
    fun cancelAll() {
        val mockReadyAsyncCalls: MutableList<DownloadCall> = ArrayList()
        mockReadyAsyncCalls.add(spy(DownloadCall.create(mockTask(1), true, store)))
        mockReadyAsyncCalls.add(spy(DownloadCall.create(mockTask(2), true, store)))
        mockReadyAsyncCalls.add(spy(DownloadCall.create(mockTask(3), true, store)))
        mockReadyAsyncCalls.add(spy(DownloadCall.create(mockTask(4), true, store)))
        readyAsyncCalls.addAll(mockReadyAsyncCalls)

        runningAsyncCalls.add(spy(DownloadCall.create(mockTask(5), true, store)))
        runningAsyncCalls.add(spy(DownloadCall.create(mockTask(6), true, store)))
        runningAsyncCalls.add(spy(DownloadCall.create(mockTask(7), true, store)))
        runningAsyncCalls.add(spy(DownloadCall.create(mockTask(8), true, store)))

        runningSyncCalls.add(spy(DownloadCall.create(mockTask(9), false, store)))
        runningSyncCalls.add(spy(DownloadCall.create(mockTask(10), false, store)))
        runningSyncCalls.add(spy(DownloadCall.create(mockTask(11), false, store)))
        runningSyncCalls.add(spy(DownloadCall.create(mockTask(12), false, store)))

        dispatcher.cancelAll()

        // verify readyAsyncCalls
        assertThat(readyAsyncCalls).isEmpty()
        val callCaptor = argumentCaptor<MutableCollection<DownloadTask>>()
        verify(OkDownload.with().callbackDispatcher).endTasksWithCanceled(callCaptor.capture())
        assertThat(callCaptor.firstValue).hasSize(12)
        for (call in mockReadyAsyncCalls) {
            verify(call, never()).cancel()
        }

        // verify runningAsyncCalls
        assertThat(runningAsyncCalls).hasSize(4)
        for (call in runningAsyncCalls) {
            verify(call).cancel()
        }

        // verify runningSyncCalls
        assertThat(runningSyncCalls).hasSize(4)
        for (call in runningSyncCalls) {
            verify(call).cancel()
        }
    }

    @Test(expected = AssertionError::class)
    fun finish_removeFailed_exception() {
        dispatcher.finish(mock())
    }

    @Test
    fun finish_asyncExecuted() {
        val mockRunningCall = DownloadCall.create(mockTask(), true, store)
        runningAsyncCalls.add(mockRunningCall)
        val mockReadyCall = DownloadCall.create(mockTask(), true, store)
        readyAsyncCalls.add(mockReadyCall)

        dispatcher.finish(mockRunningCall)

        verify(runningAsyncCalls).remove(mockRunningCall)

        assertThat(runningAsyncCalls).containsExactly(mockReadyCall)
        assertThat(readyAsyncCalls).isEmpty()

        val executorService = dispatcher.executorService
        verify(executorService).execute(mockReadyCall)
    }

    @Test
    fun finish_removeCallFromRightList() {
        val finishingSyncCall = DownloadCall.create(mockTask(1), false, store)
        val finishingAsyncCall = DownloadCall.create(mockTask(2), true, store)
        val runningAsyncCall = DownloadCall.create(mockTask(3), true, store)
        val runningSyncCall = DownloadCall.create(mockTask(4), false, store)
        finishingCalls.add(finishingAsyncCall)
        finishingCalls.add(finishingSyncCall)
        runningAsyncCalls.add(runningAsyncCall)
        runningSyncCalls.add(runningSyncCall)

        dispatcher.finish(finishingAsyncCall)

        assertThat(finishingCalls).hasSize(1)
        verify(finishingCalls).remove(finishingAsyncCall)
        verify(runningAsyncCalls, never()).remove(any<DownloadCall>())
        verify(runningSyncCalls, never()).remove(any<DownloadCall>())

        dispatcher.finish(finishingSyncCall)

        assertThat(finishingCalls).hasSize(0)
        verify(finishingCalls).remove(finishingSyncCall)
        verify(runningAsyncCalls, never()).remove(any<DownloadCall>())
        verify(runningSyncCalls, never()).remove(any<DownloadCall>())

        dispatcher.finish(runningAsyncCall)
        verify(runningAsyncCalls).remove(runningAsyncCall)
        verify(runningSyncCalls, never()).remove(any<DownloadCall>())

        dispatcher.finish(runningSyncCall)
        verify(runningSyncCalls).remove(any<DownloadCall>())
    }

    @Test
    fun isFileConflictAfterRun() {
        val mockAsyncTask = mockTask()
        val samePathTask = mockTask()
        doReturn(mockAsyncTask.file).whenever(samePathTask).file
        val call = spy(DownloadCall.create(mockAsyncTask, true, store))
        runningAsyncCalls.add(call)

        var isConflict = dispatcher.isFileConflictAfterRun(samePathTask)
        assertThat(isConflict).isTrue()

        // ignore canceled
        whenever(call.isCanceled).thenReturn(true)
        isConflict = dispatcher.isFileConflictAfterRun(samePathTask)
        assertThat(isConflict).isFalse()
        // not canceled and another path task
        whenever(call.isCanceled).thenReturn(false)

        val mockSyncTask = mockTask()
        doReturn(mockSyncTask.file).whenever(samePathTask).file
        runningSyncCalls.add(DownloadCall.create(mockSyncTask, false, store))

        isConflict = dispatcher.isFileConflictAfterRun(samePathTask)
        assertThat(isConflict).isTrue()

        val noSamePathTask = mockTask()
        isConflict = dispatcher.isFileConflictAfterRun(noSamePathTask)
        assertThat(isConflict).isFalse()
    }

    @Test
    fun setMaxParallelRunningCount() {
        doReturn(mock<MockDownloadDispatcher>()).whenever(OkDownload.with()).downloadDispatcher
        assertThrows(IllegalStateException::class.java) {
            DownloadDispatcher.setMaxParallelRunningCount(1)
        }

        // The rest of this test never ran with the former ExpectedException rule. It stubbed
        // `getBreakpointStore()` with the dispatcher, which is an obvious typo for
        // `getDownloadDispatcher()` (Mockito would reject it as a wrong return type).
        doReturn(dispatcher).whenever(OkDownload.with()).downloadDispatcher

        DownloadDispatcher.setMaxParallelRunningCount(0)
        assertThat(dispatcher.maxParallelRunningCount).isEqualTo(1)

        DownloadDispatcher.setMaxParallelRunningCount(2)
        assertThat(dispatcher.maxParallelRunningCount).isEqualTo(2)
    }

    @Test
    fun setMaxParallelRunningCount_startsReadyCalls() {
        doReturn(dispatcher).whenever(OkDownload.with()).downloadDispatcher
        DownloadDispatcher.setMaxParallelRunningCount(1)

        runningAsyncCalls.add(DownloadCall.create(mockTask(), true, store))
        val readyCall1 = DownloadCall.create(mockTask(), true, store)
        val readyCall2 = DownloadCall.create(mockTask(), true, store)
        readyAsyncCalls.add(readyCall1)
        readyAsyncCalls.add(readyCall2)

        DownloadDispatcher.setMaxParallelRunningCount(3)

        assertThat(readyAsyncCalls).isEmpty()
        assertThat(runningAsyncCalls).contains(readyCall1, readyCall2)
        verify(dispatcher.executorService).execute(readyCall1)
        verify(dispatcher.executorService).execute(readyCall2)
    }

    @Test
    fun cancelAll_iteratesCallsUnderLock() {
        readyAsyncCalls.add(spy(DownloadCall.create(mockTask(1), true, store)))
        runningAsyncCalls.add(spy(DownloadCall.create(mockTask(2), true, store)))
        runningSyncCalls.add(spy(DownloadCall.create(mockTask(3), false, store)))

        val holdsLock = ArrayList<Boolean>()
        for (calls in listOf(readyAsyncCalls, runningAsyncCalls, runningSyncCalls)) {
            doAnswer {
                holdsLock.add(Thread.holdsLock(dispatcher))
                it.callRealMethod()
            }.whenever(calls).iterator()
        }

        dispatcher.cancelAll()

        assertThat(holdsLock).isNotEmpty()
        assertThat(holdsLock).containsOnly(true)
    }

    @Test
    fun inspectCompleted() {
        mockOkDownload()
        val callbackDispatcher = OkDownload.with().callbackDispatcher

        val task: DownloadTask = mock()
        whenever(task.isPassIfAlreadyCompleted).thenReturn(true)
        whenever(task.id).thenReturn(0)
        whenever(task.url).thenReturn("url")
        whenever(task.parentFile).thenReturn(existFile.parentFile)

        val store = OkDownload.with().breakpointStore
        doReturn(existFile.name).whenever(store).getResponseFilename("url")

        // valid filename failed.
        val downloadStrategy = OkDownload.with().downloadStrategy
        doReturn(false).whenever(downloadStrategy).validFilenameFromStore(task)
        assertThat(dispatcher.inspectCompleted(task)).isFalse()
        verify(callbackDispatcher, never()).dispatch()

        //  valid filename success.
        doReturn(true).whenever(downloadStrategy).validFilenameFromStore(task)
        assertThat(dispatcher.inspectCompleted(task)).isTrue()
        val listener = callbackDispatcher.dispatch()
        verify(listener).taskEnd(eq(task), eq(EndCause.COMPLETED), anyOrNull())
        verify(downloadStrategy).validInfoOnCompleted(eq(task), eq(this.store))
    }

    @Test
    fun inspectCompleted_collection() {
        mockOkDownload()
        val downloadStrategy = OkDownload.with().downloadStrategy
        val callbackDispatcher = OkDownload.with().callbackDispatcher
        val listener = callbackDispatcher.dispatch()

        val task: DownloadTask = mock()
        whenever(task.isPassIfAlreadyCompleted).thenReturn(true)
        whenever(task.id).thenReturn(0)
        whenever(task.url).thenReturn("url")
        whenever(task.parentFile).thenReturn(existFile.parentFile)

        val store = OkDownload.with().breakpointStore
        doReturn(existFile.name).whenever(store).getResponseFilename("url")
        doReturn(true).whenever(downloadStrategy).validFilenameFromStore(task)
        val completedCollection: MutableCollection<DownloadTask> = ArrayList()

        assertThat(dispatcher.inspectCompleted(task, completedCollection)).isTrue()
        verify(listener, never()).taskEnd(eq(task), any(), anyOrNull())
        assertThat(completedCollection).containsExactly(task)
    }

    @Test
    fun inspectForConflict_sameTask() {
        mockOkDownload()
        val callbackDispatcher = OkDownload.with().callbackDispatcher
        val listener = callbackDispatcher.dispatch()

        val task: DownloadTask = mock()
        val calls: MutableCollection<DownloadCall> = ArrayList()
        val sameTaskList: MutableCollection<DownloadTask> = ArrayList()
        val fileBusyList: MutableCollection<DownloadTask> = ArrayList()

        val call: DownloadCall = mock()
        whenever(call.equalsTask(task)).thenReturn(true)
        calls.add(call)

        assertThat(dispatcher.inspectForConflict(task, calls, sameTaskList, fileBusyList)).isTrue()
        assertThat(sameTaskList).containsExactly(task)
        assertThat(fileBusyList).isEmpty()
        verify(listener, never()).taskEnd(eq(task), any(), anyOrNull())
    }

    @Test
    fun inspectForConflict_sameTask_isFinishing() {
        val task: DownloadTask = mock()
        val call: DownloadCall = mock()
        whenever(call.equalsTask(task)).thenReturn(true)
        whenever(call.isFinishing).thenReturn(true)
        val calls: MutableCollection<DownloadCall> = ArrayList()
        val sameTaskList: MutableCollection<DownloadTask> = ArrayList()
        val fileBusyList: MutableCollection<DownloadTask> = ArrayList()
        calls.add(call)

        assertThat(dispatcher.inspectForConflict(task, calls, sameTaskList, fileBusyList))
            .isFalse()
        assertThat(fileBusyList).isEmpty()
        assertThat(sameTaskList).isEmpty()
        assertThat(finishingCalls).hasSize(1)
    }

    @Test
    fun inspectForConflict_fileBusy() {
        mockOkDownload()
        val callbackDispatcher = OkDownload.with().callbackDispatcher
        val listener = callbackDispatcher.dispatch()

        val task: DownloadTask = mock()
        val calls: MutableCollection<DownloadCall> = ArrayList()
        val sameTaskList: MutableCollection<DownloadTask> = ArrayList()
        val fileBusyList: MutableCollection<DownloadTask> = ArrayList()

        val call: DownloadCall = mock()
        val file: File = mock()
        whenever(task.file).thenReturn(file)
        whenever(call.file).thenReturn(file)

        calls.add(call)

        assertThat(dispatcher.inspectForConflict(task, calls, sameTaskList, fileBusyList)).isTrue()
        assertThat(sameTaskList).isEmpty()
        assertThat(fileBusyList).containsExactly(task)
        verify(listener, never()).taskEnd(eq(task), any(), anyOrNull())
    }

    @Test
    fun findSameTask_readyAsyncCall() {
        val task: DownloadTask = mock()
        val store: DownloadStore = mock()
        val canceledCall = spy(DownloadCall.create(mock(), true, store))
        val nonCanceledCall = spy(DownloadCall.create(mock(), true, store))
        whenever(canceledCall.isCanceled).thenReturn(true)
        whenever(canceledCall.equalsTask(task)).thenReturn(true)
        whenever(nonCanceledCall.equalsTask(task)).thenReturn(true)

        readyAsyncCalls.add(canceledCall)
        readyAsyncCalls.add(nonCanceledCall)

        assertThat(dispatcher.findSameTask(task)).isEqualTo(nonCanceledCall.task)
    }

    @Test
    fun findSameTask_runningAsyncCall() {
        val task: DownloadTask = mock()
        val store: DownloadStore = mock()
        val canceledCall = spy(DownloadCall.create(mock(), true, store))
        val nonCanceledCall = spy(DownloadCall.create(mock(), true, store))

        whenever(canceledCall.equalsTask(task)).thenReturn(true)
        whenever(canceledCall.isCanceled).thenReturn(true)
        whenever(nonCanceledCall.equalsTask(task)).thenReturn(true)

        runningAsyncCalls.add(canceledCall)
        runningAsyncCalls.add(nonCanceledCall)

        assertThat(dispatcher.findSameTask(task)).isEqualTo(nonCanceledCall.task)
    }

    @Test
    fun findSameTask_runningSyncCall() {
        val task: DownloadTask = mock()
        val store: DownloadStore = mock()
        val canceledCall = spy(DownloadCall.create(mock(), false, store))
        val nonCanceledCall = spy(DownloadCall.create(mock(), false, store))
        whenever(canceledCall.isCanceled).thenReturn(true)
        whenever(canceledCall.equalsTask(task)).thenReturn(true)
        whenever(nonCanceledCall.equalsTask(task)).thenReturn(true)

        runningSyncCalls.add(canceledCall)
        runningSyncCalls.add(nonCanceledCall)

        assertThat(dispatcher.findSameTask(task)).isEqualTo(nonCanceledCall.task)
    }

    @Test
    fun findSameTask_nonMatch() {
        val task: DownloadTask = mock()
        assertThat(dispatcher.findSameTask(task)).isNull()
    }

    @Test
    fun isRunning_async_true() {
        val mockRunningCall = spy(DownloadCall.create(mockTask(), true, store))
        runningAsyncCalls.add(mockRunningCall)
        whenever(mockRunningCall.isCanceled).thenReturn(false)

        val result = dispatcher.isRunning(mockRunningCall.task)

        assertThat(result).isEqualTo(true)
    }

    @Test
    fun isRunning_async_false() {
        val mockRunningCall = spy(DownloadCall.create(mockTask(1), true, store))
        runningAsyncCalls.add(mockRunningCall)

        // because of cancelled
        whenever(mockRunningCall.isCanceled).thenReturn(true)

        var result = dispatcher.isRunning(mockRunningCall.task)

        assertThat(result).isEqualTo(false)

        // because of no running task
        runningAsyncCalls.clear()
        whenever(mockRunningCall.isCanceled).thenReturn(false)

        result = dispatcher.isRunning(mockRunningCall.task)

        assertThat(result).isEqualTo(false)

        // because of the task is not in the running list
        runningAsyncCalls.add(mockRunningCall)

        result = dispatcher.isRunning(mockTask(2))

        assertThat(result).isEqualTo(false)
    }

    @Test
    fun isRunning_sync_true() {
        val mockRunningCall = spy(DownloadCall.create(mockTask(), false, store))
        runningSyncCalls.add(mockRunningCall)
        whenever(mockRunningCall.isCanceled).thenReturn(false)

        val result = dispatcher.isRunning(mockRunningCall.task)

        assertThat(result).isEqualTo(true)
    }

    @Test
    fun isRunning_sync_false() {
        val mockRunningCall = spy(DownloadCall.create(mockTask(1), false, store))
        runningSyncCalls.add(mockRunningCall)

        // because of cancelled
        whenever(mockRunningCall.isCanceled).thenReturn(true)

        var result = dispatcher.isRunning(mockRunningCall.task)

        assertThat(result).isEqualTo(false)

        // because of no running task
        runningSyncCalls.clear()
        whenever(mockRunningCall.isCanceled).thenReturn(false)

        result = dispatcher.isRunning(mockRunningCall.task)

        assertThat(result).isEqualTo(false)

        // because of the task is not in the running list
        runningSyncCalls.add(mockRunningCall)

        result = dispatcher.isRunning(mockTask(2))

        assertThat(result).isEqualTo(false)
    }

    @Test
    fun isPending_true() {
        val mockReadyCall = spy(DownloadCall.create(mockTask(1), true, store))
        whenever(mockReadyCall.isCanceled).thenReturn(false)
        readyAsyncCalls.add(mockReadyCall)

        val result = dispatcher.isPending(mockReadyCall.task)

        assertThat(result).isEqualTo(true)
    }

    @Test
    fun isPending_false() {
        // because of no pending task
        var result = dispatcher.isPending(mockTask(0))

        assertThat(result).isEqualTo(false)

        // because of the task is not in pending list
        val pendingCall1 = spy(DownloadCall.create(mockTask(1), true, store))
        whenever(pendingCall1.isCanceled).thenReturn(false)
        readyAsyncCalls.add(pendingCall1)

        result = dispatcher.isPending(mockTask(0))

        assertThat(result).isEqualTo(false)

        // because of the task is cancelled
        whenever(pendingCall1.isCanceled).thenReturn(true)

        result = dispatcher.isPending(pendingCall1.task)

        assertThat(result).isEqualTo(false)
    }

    private class MockDownloadDispatcher : DownloadDispatcher()
}
