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
import com.liulishuo.okdownload.core.breakpoint.BlockInfo
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import com.liulishuo.okdownload.core.listener.assist.Listener4Assist
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.eq
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DownloadListener4Test {

    private lateinit var listener4: DownloadListener4

    @Mock
    private lateinit var info: BreakpointInfo

    @Mock
    private lateinit var task: DownloadTask

    @Mock
    private lateinit var resumeFailedCause: ResumeFailedCause

    @Mock
    private lateinit var assist: Listener4Assist<Listener4Assist.Listener4Model>

    @Mock
    private lateinit var assistExtend: Listener4Assist.AssistExtend

    @Mock
    private lateinit var endCause: EndCause

    @Mock
    private lateinit var tmpFields: Map<String, List<String>>

    @Mock
    private lateinit var exception: Exception

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        listener4 = spy(object : DownloadListener4(assist) {
            override fun taskStart(task: DownloadTask) {}

            override fun connectStart(
                task: DownloadTask, blockIndex: Int,
                requestHeaderFields: Map<String, List<String>>
            ) {
            }

            override fun connectEnd(
                task: DownloadTask, blockIndex: Int, responseCode: Int,
                responseHeaderFields: Map<String, List<String>>
            ) {
            }

            override fun infoReady(
                task: DownloadTask, info: BreakpointInfo,
                fromBreakpoint: Boolean,
                model: Listener4Assist.Listener4Model
            ) {
            }

            override fun progressBlock(
                task: DownloadTask, blockIndex: Int,
                currentBlockOffset: Long
            ) {
            }

            override fun progress(task: DownloadTask, currentOffset: Long) {}

            override fun blockEnd(task: DownloadTask, blockIndex: Int, info: BlockInfo) {}

            override fun taskEnd(
                task: DownloadTask, cause: EndCause, realCause: Exception?,
                model: Listener4Assist.Listener4Model
            ) {
            }
        })
    }

    @Test
    fun setAssistExtend() {
        listener4.setAssistExtend(assistExtend)
        verify(assist).assistExtend = assistExtend
    }

    @Test
    fun empty() {
        listener4.connectTrialStart(task, tmpFields)
        listener4.connectTrialEnd(task, 0, tmpFields)
        listener4.fetchStart(task, 0, 0)
    }

    @Test
    fun downloadFromBeginning() {
        listener4.downloadFromBeginning(task, info, resumeFailedCause)
        verify(assist).infoReady(eq(task), eq(info), eq(false))
    }

    @Test
    fun downloadFromBreakpoint() {
        listener4.downloadFromBreakpoint(task, info)
        verify(assist).infoReady(eq(task), eq(info), eq(true))
    }

    @Test
    fun fetchProgress() {
        listener4.fetchProgress(task, 1, 2)
        verify(assist).fetchProgress(eq(task), eq(1), eq(2L))
    }

    @Test
    fun fetchEnd() {
        listener4.fetchEnd(task, 1, 2)
        verify(assist).fetchEnd(eq(task), eq(1))
    }

    @Test
    fun taskEnd() {
        listener4.taskEnd(task, endCause, exception)
        verify(assist).taskEnd(eq(task), eq(endCause), eq(exception))
    }

    @Test
    fun isAlwaysRecoverAssistModel() {
        whenever(assist.isAlwaysRecoverAssistModel).thenReturn(true)
        assertThat(listener4.isAlwaysRecoverAssistModel).isTrue()
        whenever(assist.isAlwaysRecoverAssistModel).thenReturn(false)
        assertThat(listener4.isAlwaysRecoverAssistModel).isFalse()
    }

    @Test
    fun setAlwaysRecoverAssistModel() {
        listener4.isAlwaysRecoverAssistModel = true
        verify(assist).isAlwaysRecoverAssistModel = eq(true)
        listener4.isAlwaysRecoverAssistModel = false
        verify(assist).isAlwaysRecoverAssistModel = eq(false)
    }

    @Test
    fun setAlwaysRecoverAssistModelIfNotSet() {
        listener4.setAlwaysRecoverAssistModelIfNotSet(true)
        verify(assist).setAlwaysRecoverAssistModelIfNotSet(eq(true))
        listener4.setAlwaysRecoverAssistModelIfNotSet(false)
        verify(assist).setAlwaysRecoverAssistModelIfNotSet(eq(false))
    }
}
