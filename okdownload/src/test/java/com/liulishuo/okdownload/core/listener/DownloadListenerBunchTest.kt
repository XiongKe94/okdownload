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


package com.liulishuo.okdownload.core.listener

import com.liulishuo.okdownload.DownloadListener
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify

class DownloadListenerBunchTest {

    private lateinit var listenerBunch: DownloadListenerBunch

    @Mock
    private lateinit var listener1: DownloadListener

    @Mock
    private lateinit var listener2: DownloadListener

    @Mock
    private lateinit var task: DownloadTask

    @Mock
    private lateinit var info: BreakpointInfo

    @Mock
    private lateinit var resumeFailedCause: ResumeFailedCause

    @Mock
    private lateinit var headerFields: Map<String, List<String>>

    @Mock
    private lateinit var endCause: EndCause

    @Mock
    private lateinit var realCause: Exception

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        val builder = DownloadListenerBunch.Builder()
        listenerBunch = builder.append(listener1).append(listener2).build()
    }

    @Test
    fun build() {
        val builder = DownloadListenerBunch.Builder()
        val listenerBunch = builder.append(listener1).append(listener2).build()
        assertThat(listenerBunch.listenerList).containsExactly(listener1, listener2)
    }

    @Test
    fun taskStart() {
        listenerBunch.taskStart(task)

        verify(listener1).taskStart(eq(task))
        verify(listener2).taskStart(eq(task))
    }

    @Test
    fun connectTrialStart() {
        listenerBunch.connectTrialStart(task, headerFields)

        verify(listener1).connectTrialStart(eq(task), eq(headerFields))
        verify(listener2).connectTrialStart(eq(task), eq(headerFields))
    }

    @Test
    fun connectTrialEnd() {
        listenerBunch.connectTrialEnd(task, 200, headerFields)

        verify(listener1).connectTrialEnd(eq(task), eq(200), eq(headerFields))
        verify(listener2).connectTrialEnd(eq(task), eq(200), eq(headerFields))
    }

    @Test
    fun downloadFromBeginning() {
        listenerBunch.downloadFromBeginning(task, info, resumeFailedCause)

        verify(listener1).downloadFromBeginning(eq(task), eq(info), eq(resumeFailedCause))
        verify(listener2).downloadFromBeginning(eq(task), eq(info), eq(resumeFailedCause))
    }

    @Test
    fun downloadFromBreakpoint() {
        listenerBunch.downloadFromBreakpoint(task, info)

        verify(listener1).downloadFromBreakpoint(eq(task), eq(info))
        verify(listener2).downloadFromBreakpoint(eq(task), eq(info))
    }

    @Test
    fun connectStart() {
        listenerBunch.connectStart(task, 1, headerFields)

        verify(listener1).connectStart(eq(task), eq(1), eq(headerFields))
        verify(listener2).connectStart(eq(task), eq(1), eq(headerFields))
    }

    @Test
    fun connectEnd() {
        listenerBunch.connectEnd(task, 1, 1, headerFields)

        verify(listener1).connectEnd(eq(task), eq(1), eq(1), eq(headerFields))
        verify(listener2).connectEnd(eq(task), eq(1), eq(1), eq(headerFields))
    }

    @Test
    fun fetchStart() {
        listenerBunch.fetchStart(task, 1, 1L)

        verify(listener1).fetchStart(eq(task), eq(1), eq(1L))
        verify(listener2).fetchStart(eq(task), eq(1), eq(1L))
    }

    @Test
    fun fetchProgress() {
        listenerBunch.fetchProgress(task, 1, 1L)

        verify(listener1).fetchProgress(eq(task), eq(1), eq(1L))
        verify(listener2).fetchProgress(eq(task), eq(1), eq(1L))
    }

    @Test
    fun fetchEnd() {
        listenerBunch.fetchEnd(task, 1, 1L)

        verify(listener1).fetchEnd(eq(task), eq(1), eq(1L))
        verify(listener2).fetchEnd(eq(task), eq(1), eq(1L))
    }

    @Test
    fun taskEnd() {
        listenerBunch.taskEnd(task, endCause, realCause)

        verify(listener1).taskEnd(eq(task), eq(endCause), eq(realCause))
        verify(listener2).taskEnd(eq(task), eq(endCause), eq(realCause))
    }

    @Test
    fun contain() {
        assertThat(listenerBunch.contain(listener1)).isTrue()
        assertThat(listenerBunch.contain(listener2)).isTrue()
        assertThat(listenerBunch.contain(mock<DownloadListener>())).isFalse()
    }

    @Test
    fun indexOf() {
        assertThat(listenerBunch.indexOf(listener1)).isZero()
        assertThat(listenerBunch.indexOf(listener2)).isOne()
        assertThat(listenerBunch.indexOf(mock<DownloadListener>())).isEqualTo(-1)
    }
}
