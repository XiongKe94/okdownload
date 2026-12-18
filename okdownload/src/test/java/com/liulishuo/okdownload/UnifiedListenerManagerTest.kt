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


package com.liulishuo.okdownload

import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import com.liulishuo.okdownload.core.listener.DownloadListener1
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class UnifiedListenerManagerTest {
    private lateinit var listenerManager: UnifiedListenerManager

    @Mock
    private lateinit var listener: DownloadListener

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        listenerManager = spy(UnifiedListenerManager())
    }

    @Test
    fun detachListener() {
        val list = ArrayList<DownloadListener>()
        list.add(listener)
        listenerManager.realListenerMap.put(1, list)

        val task = mockTask(1)
        listenerManager.detachListener(task, listener)

        assertThat(listenerManager.realListenerMap.size()).isZero()

        // detach by listener ignore host task.
        list.add(listener)
        listenerManager.realListenerMap.put(2, list)
        assertThat(listenerManager.realListenerMap.size()).isEqualTo(1)

        listenerManager.detachListener(listener)
        assertThat(listenerManager.realListenerMap.size()).isZero()
    }

    @Test
    fun attachListener() {
        val task = mockTask(2)
        listenerManager.attachListener(task, listener)

        assertThat(listenerManager.realListenerMap.size()).isEqualTo(1)
        assertThat(listenerManager.realListenerMap.get(2)).containsExactly(listener)

        val listener1: DownloadListener1 = mock()
        listenerManager.attachListener(task, listener1)
        verify(listener1).setAlwaysRecoverAssistModelIfNotSet(eq(true))
    }

    @Test
    fun attachAndEnqueueIfNotRun() {
        val task = mockTask(1)
        doNothing().whenever(listenerManager).attachListener(eq(task), eq(listener))
        doReturn(true).whenever(listenerManager).isTaskPendingOrRunning(eq(task))

        listenerManager.attachAndEnqueueIfNotRun(task, listener)
        assertThat(listenerManager.realListenerMap.size()).isZero()
        verify(task, never()).enqueue(eq(listenerManager.hostListener))
        verify(listenerManager).attachListener(eq(task), eq(listener))

        doReturn(false).whenever(listenerManager).isTaskPendingOrRunning(eq(task))
        listenerManager.attachAndEnqueueIfNotRun(task, listener)
        verify(task).enqueue(eq(listenerManager.hostListener))
        verify(listenerManager, times(2)).attachListener(eq(task), eq(listener))
    }

    @Test
    fun executeTaskWithUnifiedListener() {
        val task = mockTask(1)
        doNothing().whenever(listenerManager).attachListener(eq(task), eq(listener))
        val hostListener = listenerManager.hostListener
        doNothing().whenever(task).execute(eq(hostListener))

        listenerManager.executeTaskWithUnifiedListener(task, listener)

        verify(listenerManager).attachListener(eq(task), eq(listener))
        verify(task).execute(eq(listenerManager.hostListener))
    }

    @Test
    fun hostListener() {
        val listener1: DownloadListener = mock()
        val listener2: DownloadListener = mock()
        val list = ArrayList<DownloadListener>()
        list.add(listener1)
        list.add(listener2)
        listenerManager.realListenerMap.put(1, list)

        val headerFields: Map<String, List<String>> = mock()
        val info: BreakpointInfo = mock()
        val resumeFailedCause: ResumeFailedCause = mock()
        val endCause: EndCause = mock()
        val exception: Exception = mock()

        val task = mockTask(1)
        val noAttachTask = mockTask(2)
        val listener = listenerManager.hostListener

        listener.taskStart(task)
        listener.taskStart(noAttachTask)
        verify(listener1).taskStart(eq(task))
        verify(listener2).taskStart(eq(task))

        listener.connectTrialStart(task, headerFields)
        listener.connectTrialStart(noAttachTask, headerFields)
        verify(listener1).connectTrialStart(eq(task), eq(headerFields))
        verify(listener2).connectTrialStart(eq(task), eq(headerFields))

        listener.connectTrialEnd(task, 200, headerFields)
        listener.connectTrialEnd(noAttachTask, 200, headerFields)
        verify(listener1).connectTrialEnd(eq(task), eq(200), eq(headerFields))
        verify(listener2).connectTrialEnd(eq(task), eq(200), eq(headerFields))

        listener.downloadFromBeginning(task, info, resumeFailedCause)
        listener.downloadFromBeginning(noAttachTask, info, resumeFailedCause)
        verify(listener1).downloadFromBeginning(eq(task), eq(info), eq(resumeFailedCause))
        verify(listener2).downloadFromBeginning(eq(task), eq(info), eq(resumeFailedCause))

        listener.downloadFromBreakpoint(task, info)
        listener.downloadFromBreakpoint(noAttachTask, info)
        verify(listener1).downloadFromBreakpoint(eq(task), eq(info))
        verify(listener2).downloadFromBreakpoint(eq(task), eq(info))

        listener.connectStart(task, 1, headerFields)
        listener.connectStart(noAttachTask, 1, headerFields)
        verify(listener1).connectStart(eq(task), eq(1), eq(headerFields))
        verify(listener2).connectStart(eq(task), eq(1), eq(headerFields))

        listener.connectEnd(task, 1, 200, headerFields)
        listener.connectEnd(noAttachTask, 1, 200, headerFields)
        verify(listener1).connectEnd(eq(task), eq(1), eq(200), eq(headerFields))
        verify(listener2).connectEnd(eq(task), eq(1), eq(200), eq(headerFields))

        listener.fetchStart(task, 1, 2L)
        listener.fetchStart(noAttachTask, 1, 2L)
        verify(listener1).fetchStart(eq(task), eq(1), eq(2L))
        verify(listener2).fetchStart(eq(task), eq(1), eq(2L))

        listener.fetchProgress(task, 1, 2L)
        listener.fetchProgress(noAttachTask, 1, 2L)
        verify(listener1).fetchProgress(eq(task), eq(1), eq(2L))
        verify(listener2).fetchProgress(eq(task), eq(1), eq(2L))

        listener.fetchEnd(task, 1, 2L)
        listener.fetchEnd(noAttachTask, 1, 2L)
        verify(listener1).fetchEnd(eq(task), eq(1), eq(2L))
        verify(listener2).fetchEnd(eq(task), eq(1), eq(2L))

        listener.taskEnd(task, endCause, exception)
        listener.taskEnd(noAttachTask, endCause, exception)
        verify(listener1).taskEnd(eq(task), eq(endCause), eq(exception))
        verify(listener2).taskEnd(eq(task), eq(endCause), eq(exception))
    }

    @Test
    fun taskEnd_detachListener() {
        val listener1: DownloadListener = mock()
        val list = ArrayList<DownloadListener>()
        list.add(listener1)
        listenerManager.realListenerMap.put(1, list)

        val task = mockTask(1)
        val listener = listenerManager.hostListener

        listenerManager.autoRemoveListenerIdList.add(1)
        listener.taskEnd(task, EndCause.CANCELED, null)
        assertThat(listenerManager.realListenerMap.size()).isZero()
    }

    @Test
    fun detachListener_taskId() {
        val listenerList = ArrayList<DownloadListener>()
        listenerList.add(mock())
        listenerManager.realListenerMap.put(1, listenerList)

        listenerManager.detachListener(1)
        assertThat(listenerManager.realListenerMap.size()).isZero()
    }

    @Test
    fun addAutoRemoveListenersWhenTaskEnd() {
        listenerManager.addAutoRemoveListenersWhenTaskEnd(1)
        listenerManager.addAutoRemoveListenersWhenTaskEnd(1)
        assertThat(listenerManager.autoRemoveListenerIdList).containsExactly(1)
    }

    @Test
    fun removeAutoRemoveListenersWhenTaskEnd() {
        listenerManager.autoRemoveListenerIdList.add(1)
        listenerManager.removeAutoRemoveListenersWhenTaskEnd(1)
        assertThat(listenerManager.autoRemoveListenerIdList).isEmpty()
    }

    private fun mockTask(id: Int): DownloadTask {
        val task: DownloadTask = mock()
        whenever(task.id).thenReturn(id)
        return task
    }
}
