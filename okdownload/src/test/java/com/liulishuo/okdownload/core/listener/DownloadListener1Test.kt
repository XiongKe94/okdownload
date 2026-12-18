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

import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import com.liulishuo.okdownload.core.listener.assist.Listener1Assist
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DownloadListener1Test {
    private lateinit var listener1: DownloadListener1

    @Mock
    private lateinit var task: DownloadTask

    @Mock
    private lateinit var info: BreakpointInfo

    @Mock
    private lateinit var assist: Listener1Assist

    private lateinit var tmpFields: Map<String, List<String>>

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        listener1 = spy(object : DownloadListener1(assist) {
            override fun taskStart(task: DownloadTask, model: Listener1Assist.Listener1Model) {}

            override fun retry(task: DownloadTask, cause: ResumeFailedCause) {}

            override fun connected(
                task: DownloadTask, blockCount: Int, currentOffset: Long,
                totalLength: Long
            ) {
            }

            override fun progress(task: DownloadTask, currentOffset: Long, totalLength: Long) {}

            override fun taskEnd(
                task: DownloadTask, cause: EndCause,
                realCause: Exception?,
                model: Listener1Assist.Listener1Model
            ) {
            }
        })

        tmpFields = HashMap()

        whenever(task.id).thenReturn(1)
    }

    @Test
    fun taskStart() {
        listener1.taskStart(task)
        verify(listener1.assist).taskStart(eq(task))
    }

    @Test
    fun downloadFromBeginning() {
        val cause: ResumeFailedCause = mock()
        listener1.downloadFromBeginning(task, info, cause)
        verify(listener1.assist).downloadFromBeginning(eq(task), eq(info), eq(cause))
    }

    @Test
    fun downloadFromBreakpoint() {
        listener1.downloadFromBreakpoint(task, info)
        verify(listener1.assist).downloadFromBreakpoint(eq(task), eq(info))
    }

    @Test
    fun connectEnd() {
        listener1.connectEnd(task, 1, 200, tmpFields)
        verify(listener1.assist).connectEnd(eq(task))
    }

    @Test
    fun fetchProgress() {
        listener1.fetchProgress(task, 1, 2)
        verify(listener1.assist).fetchProgress(eq(task), eq(2L))
    }

    @Test
    fun isAlwaysRecoverAssistModel() {
        whenever(assist.isAlwaysRecoverAssistModel).thenReturn(true)
        assertThat(listener1.isAlwaysRecoverAssistModel).isTrue()
        whenever(assist.isAlwaysRecoverAssistModel).thenReturn(false)
        assertThat(listener1.isAlwaysRecoverAssistModel).isFalse()
    }

    @Test
    fun setAlwaysRecoverAssistModel() {
        listener1.isAlwaysRecoverAssistModel = true
        verify(assist).isAlwaysRecoverAssistModel = eq(true)
        listener1.isAlwaysRecoverAssistModel = false
        verify(assist).isAlwaysRecoverAssistModel = eq(false)
    }

    @Test
    fun setAlwaysRecoverAssistModelIfNotSet() {
        listener1.setAlwaysRecoverAssistModelIfNotSet(true)
        verify(assist).setAlwaysRecoverAssistModelIfNotSet(eq(true))
        listener1.setAlwaysRecoverAssistModelIfNotSet(false)
        verify(assist).setAlwaysRecoverAssistModelIfNotSet(eq(false))
    }
}
