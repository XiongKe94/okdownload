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

import android.os.Handler
import com.liulishuo.okdownload.DownloadListener
import com.liulishuo.okdownload.DownloadMonitor
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.TestUtils
import com.liulishuo.okdownload.TestUtils.mockOkDownload
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class CallbackDispatcherTest {

    private lateinit var dispatcher: CallbackDispatcher
    private lateinit var transmit: CallbackDispatcher.DefaultTransmitListener

    @Mock
    private lateinit var handler: Handler

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        whenever(handler.post(any())).thenAnswer { invocation ->
            val runnable: Runnable = invocation.getArgument(0)
            runnable.run()
            null
        }
        TestUtils.initProvider()
        transmit = spy(CallbackDispatcher.DefaultTransmitListener(handler))
        dispatcher = spy(CallbackDispatcher(handler, transmit))
    }

    @Test
    fun dispatch_ui() {
        val task: DownloadTask = mock()
        val listener: DownloadListener = mock()
        whenever(task.listener).thenReturn(listener)
        val info: BreakpointInfo = mock()
        val headerFields: Map<String, List<String>> = mock()
        val resumeFailedCause: ResumeFailedCause = mock()
        val endCause: EndCause = mock()
        val exception: Exception = mock()

        whenever(task.isAutoCallbackToUIThread).thenReturn(true)

        dispatcher.dispatch().taskStart(task)
        verify(listener).taskStart(eq(task))

        dispatcher.dispatch().connectTrialStart(task, headerFields)
        verify(listener).connectTrialStart(eq(task), eq(headerFields))

        dispatcher.dispatch().connectTrialEnd(task, 200, headerFields)
        verify(listener).connectTrialEnd(eq(task), eq(200), eq(headerFields))

        dispatcher.dispatch().downloadFromBeginning(task, info, resumeFailedCause)
        verify(listener).downloadFromBeginning(eq(task), eq(info), eq(resumeFailedCause))

        dispatcher.dispatch().downloadFromBreakpoint(task, info)
        verify(listener).downloadFromBreakpoint(eq(task), eq(info))

        dispatcher.dispatch().connectStart(task, 1, headerFields)
        verify(listener).connectStart(eq(task), eq(1), eq(headerFields))

        dispatcher.dispatch().connectEnd(task, 2, 200, headerFields)
        verify(listener).connectEnd(eq(task), eq(2), eq(200), eq(headerFields))

        dispatcher.dispatch().fetchStart(task, 1, 2L)
        verify(listener).fetchStart(eq(task), eq(1), eq(2L))

        dispatcher.dispatch().fetchProgress(task, 1, 2L)
        verify(listener).fetchProgress(eq(task), eq(1), eq(2L))

        dispatcher.dispatch().fetchEnd(task, 1, 2L)
        verify(listener).fetchEnd(eq(task), eq(1), eq(2L))

        dispatcher.dispatch().taskEnd(task, endCause, exception)
        verify(listener).taskEnd(eq(task), eq(endCause), eq(exception))
    }

    @Test
    fun dispatch_nonUi() {
        val task: DownloadTask = mock()
        val listener: DownloadListener = mock()
        whenever(task.listener).thenReturn(listener)
        val info: BreakpointInfo = mock()
        val headerFields: Map<String, List<String>> = mock()
        val resumeFailedCause: ResumeFailedCause = mock()
        val endCause: EndCause = mock()
        val exception: Exception = mock()

        whenever(task.isAutoCallbackToUIThread).thenReturn(false)

        dispatcher.dispatch().taskStart(task)
        verify(listener).taskStart(eq(task))
        verify(transmit).inspectTaskStart(eq(task))

        dispatcher.dispatch().connectTrialStart(task, headerFields)
        verify(listener).connectTrialStart(eq(task), eq(headerFields))

        dispatcher.dispatch().connectTrialEnd(task, 200, headerFields)
        verify(listener).connectTrialEnd(eq(task), eq(200), eq(headerFields))

        dispatcher.dispatch().downloadFromBeginning(task, info, resumeFailedCause)
        verify(listener).downloadFromBeginning(eq(task), eq(info), eq(resumeFailedCause))
        verify(transmit).inspectDownloadFromBeginning(eq(task), eq(info), eq(resumeFailedCause))

        dispatcher.dispatch().downloadFromBreakpoint(task, info)
        verify(listener).downloadFromBreakpoint(eq(task), eq(info))
        verify(transmit).inspectDownloadFromBreakpoint(eq(task), eq(info))

        dispatcher.dispatch().connectStart(task, 1, headerFields)
        verify(listener).connectStart(eq(task), eq(1), eq(headerFields))

        dispatcher.dispatch().connectEnd(task, 2, 200, headerFields)
        verify(listener).connectEnd(eq(task), eq(2), eq(200), eq(headerFields))

        dispatcher.dispatch().fetchStart(task, 1, 2L)
        verify(listener).fetchStart(eq(task), eq(1), eq(2L))

        dispatcher.dispatch().fetchProgress(task, 1, 2L)
        verify(listener).fetchProgress(eq(task), eq(1), eq(2L))

        dispatcher.dispatch().fetchEnd(task, 1, 2L)
        verify(listener).fetchEnd(eq(task), eq(1), eq(2L))

        dispatcher.dispatch().taskEnd(task, endCause, exception)
        verify(listener).taskEnd(eq(task), eq(endCause), eq(exception))
        verify(transmit).inspectTaskEnd(eq(task), eq(endCause), eq(exception))
    }

    @Test
    fun monitor_taskStart() {
        mockOkDownload()

        val monitor: DownloadMonitor = mock()
        val okDownload = OkDownload.with()
        whenever(okDownload.monitor).thenReturn(monitor)

        val task: DownloadTask = mock()

        transmit.inspectTaskStart(task)
        verify(monitor).taskStart(eq(task))
    }

    @Test
    fun monitor_trialConnectEnd() {
        mockOkDownload()

        val monitor: DownloadMonitor = mock()
        val okDownload = OkDownload.with()
        whenever(okDownload.monitor).thenReturn(monitor)

        val task: DownloadTask = mock()
        val info: BreakpointInfo = mock()
        val resumeFailedCause: ResumeFailedCause = mock()

        transmit.inspectDownloadFromBeginning(task, info, resumeFailedCause)
        verify(monitor).taskDownloadFromBeginning(eq(task), eq(info), eq(resumeFailedCause))

        transmit.inspectDownloadFromBreakpoint(task, info)
        verify(monitor).taskDownloadFromBreakpoint(eq(task), eq(info))
    }

    @Test
    fun monitor_taskEnd() {
        mockOkDownload()

        val monitor: DownloadMonitor = mock()
        val okDownload = OkDownload.with()
        whenever(okDownload.monitor).thenReturn(monitor)

        val task: DownloadTask = mock()
        val endCause: EndCause = mock()
        val exception: Exception = mock()

        transmit.inspectTaskEnd(task, endCause, exception)
        verify(monitor).taskEnd(eq(task), eq(endCause), eq(exception))
    }

    @Test
    fun endTasks() {
        val completedTaskCollection: MutableCollection<DownloadTask> = ArrayList()
        val sameTaskConflictCollection: MutableCollection<DownloadTask> = ArrayList()
        val fileBusyCollection: MutableCollection<DownloadTask> = ArrayList()

        dispatcher.endTasks(completedTaskCollection, sameTaskConflictCollection, fileBusyCollection)
        verify(handler, never()).post(any())

        val autoUiTask: DownloadTask = mock()
        val nonUiTask: DownloadTask = mock()

        val nonUiListener: DownloadListener = mock()
        val autoUiListener: DownloadListener = mock()

        whenever(autoUiTask.listener).thenReturn(autoUiListener)
        whenever(autoUiTask.isAutoCallbackToUIThread).thenReturn(true)

        whenever(nonUiTask.listener).thenReturn(nonUiListener)
        whenever(nonUiTask.isAutoCallbackToUIThread).thenReturn(false)

        completedTaskCollection.add(autoUiTask)
        completedTaskCollection.add(nonUiTask)

        sameTaskConflictCollection.add(autoUiTask)
        sameTaskConflictCollection.add(nonUiTask)

        fileBusyCollection.add(autoUiTask)
        fileBusyCollection.add(nonUiTask)

        dispatcher.endTasks(completedTaskCollection, sameTaskConflictCollection, fileBusyCollection)

        verify(nonUiListener)
            .taskEnd(eq(nonUiTask), eq(EndCause.COMPLETED), anyOrNull())
        verify(nonUiListener)
            .taskEnd(eq(nonUiTask), eq(EndCause.SAME_TASK_BUSY), anyOrNull())
        verify(nonUiListener)
            .taskEnd(eq(nonUiTask), eq(EndCause.FILE_BUSY), anyOrNull())

        verify(handler).post(any())
        verify(autoUiListener)
            .taskEnd(eq(autoUiTask), eq(EndCause.COMPLETED), anyOrNull())
        verify(autoUiListener)
            .taskEnd(eq(autoUiTask), eq(EndCause.SAME_TASK_BUSY), anyOrNull())
        verify(autoUiListener)
            .taskEnd(eq(autoUiTask), eq(EndCause.FILE_BUSY), anyOrNull())
    }

    @Test
    fun endTasksWithError() {
        val errorCollection: MutableCollection<DownloadTask> = ArrayList()
        val realCause: Exception = mock()

        val autoUiTask: DownloadTask = mock()
        val nonUiTask: DownloadTask = mock()

        val nonUiListener: DownloadListener = mock()
        val autoUiListener: DownloadListener = mock()

        whenever(autoUiTask.listener).thenReturn(autoUiListener)
        whenever(autoUiTask.isAutoCallbackToUIThread).thenReturn(true)

        whenever(nonUiTask.listener).thenReturn(nonUiListener)
        whenever(nonUiTask.isAutoCallbackToUIThread).thenReturn(false)

        errorCollection.add(autoUiTask)
        errorCollection.add(nonUiTask)

        dispatcher.endTasksWithError(errorCollection, realCause)

        verify(nonUiListener).taskEnd(eq(nonUiTask), eq(EndCause.ERROR), eq(realCause))
        verify(handler).post(any())
        verify(autoUiListener).taskEnd(eq(autoUiTask), eq(EndCause.ERROR), eq(realCause))
    }

    @Test
    fun endTasksWithCanceled() {
        val canceledCollection: MutableCollection<DownloadTask> = ArrayList()

        val autoUiTask: DownloadTask = mock()
        val nonUiTask: DownloadTask = mock()

        val nonUiListener: DownloadListener = mock()
        val autoUiListener: DownloadListener = mock()

        whenever(autoUiTask.listener).thenReturn(autoUiListener)
        whenever(autoUiTask.isAutoCallbackToUIThread).thenReturn(true)

        whenever(nonUiTask.listener).thenReturn(nonUiListener)
        whenever(nonUiTask.isAutoCallbackToUIThread).thenReturn(false)

        canceledCollection.add(autoUiTask)
        canceledCollection.add(nonUiTask)

        dispatcher.endTasksWithCanceled(canceledCollection)

        verify(nonUiListener)
            .taskEnd(eq(nonUiTask), eq(EndCause.CANCELED), anyOrNull())
        verify(handler).post(any())
        verify(autoUiListener)
            .taskEnd(eq(autoUiTask), eq(EndCause.CANCELED), anyOrNull())
    }

    @Test
    fun isFetchProcessMoment_noMinInterval() {
        val task: DownloadTask = mock()
        whenever(task.minIntervalMillisCallbackProcess).thenReturn(0)
        assertThat(dispatcher.isFetchProcessMoment(task)).isTrue()
    }

    @Test
    fun isFetchProcessMoment_largeThanMinInterval() {
        val task: DownloadTask = mock()
        whenever(task.minIntervalMillisCallbackProcess).thenReturn(1)
        assertThat(dispatcher.isFetchProcessMoment(task)).isTrue()
    }

    @Test
    fun isFetchProcessMoment_lessThanMinInterval() {
        val task: DownloadTask = mock()
        whenever(task.minIntervalMillisCallbackProcess).thenReturn(Int.MAX_VALUE)
        assertThat(dispatcher.isFetchProcessMoment(task)).isFalse()
    }

    @Test
    fun fetchProgress_setMinInterval() {
        val task = spy(
            DownloadTask.Builder("https://jacksgong.com", "parentPath", "filename")
                .setMinIntervalMillisCallbackProcess(1)
                .build()
        )
        val listener: DownloadListener = mock()
        doReturn(listener).whenever(task).listener

        dispatcher.dispatch().fetchProgress(task, 1, 2)
        assertThat(DownloadTask.TaskHideWrapper.getLastCallbackProcessTs(task)).isNotZero()
    }
}
