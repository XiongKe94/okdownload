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


package com.liulishuo.okdownload.core.listener.assist

import com.liulishuo.okdownload.DownloadTask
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
import org.mockito.kotlin.eq
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class Listener1AssistTest {

    private lateinit var assist: Listener1Assist

    @Mock
    private lateinit var callback: Listener1Assist.Listener1Callback

    @Mock
    private lateinit var task: DownloadTask

    @Mock
    private lateinit var info: BreakpointInfo

    @Mock
    private lateinit var cause: ResumeFailedCause

    @Mock
    private lateinit var handler: ListenerModelHandler<Listener1Assist.Listener1Model>

    @Mock
    private lateinit var model: Listener1Assist.Listener1Model

    private val taskId = 1

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        assist = Listener1Assist(handler)
        assist.setCallback(callback)

        whenever(task.id).thenReturn(taskId)
        whenever(task.info).thenReturn(info)
    }

    @Test
    fun taskStart() {
        whenever(handler.addAndGetModel(task, null)).thenReturn(model)
        assist.taskStart(task)

        verify(callback).taskStart(eq(task), eq(model))
    }

    @Test
    fun taskEnd() {
        whenever(handler.removeOrCreate(task, info)).thenReturn(model)

        assist.taskEnd(task, EndCause.COMPLETED, null)
        verify(handler).removeOrCreate(eq(task), anyOrNull())

        verify(callback).taskEnd(eq(task), eq(EndCause.COMPLETED), anyOrNull(), eq(model))
    }

    @Test
    fun downloadFromBeginning() {
        // no model
        whenever(handler.getOrRecoverModel(task, info)).thenReturn(null)
        assist.downloadFromBeginning(task, info, cause)
        verify(this.model, never()).onInfoValid(eq(info))

        var model = spy(Listener1Assist.Listener1Model(1))
        whenever(handler.getOrRecoverModel(task, info)).thenReturn(model)
        assist.downloadFromBeginning(task, info, cause)
        verify(model).onInfoValid(eq(info))

        model = Listener1Assist.Listener1Model(1)
        whenever(handler.getOrRecoverModel(task, info)).thenReturn(model)
        assist.downloadFromBeginning(task, info, cause)
        assertThat(model.isStarted).isTrue()
        assertThat(model.isFromResumed).isFalse()
        assertThat(model.isFirstConnect).isTrue()
        verify(callback, never()).retry(eq(task), eq(cause))

        // retry
        model.isStarted = true
        whenever(handler.getOrRecoverModel(task, info)).thenReturn(model)
        assist.downloadFromBeginning(task, info, cause)
        verify(callback).retry(eq(task), eq(cause))
    }

    @Test
    fun downloadFromBreakpoint() {
        // no model
        whenever(handler.getOrRecoverModel(task, info)).thenReturn(null)
        assist.downloadFromBreakpoint(task, info)
        verify(model, never()).onInfoValid(eq(info))

        whenever(handler.getOrRecoverModel(task, info)).thenReturn(model)
        assist.downloadFromBreakpoint(task, info)
        verify(model).onInfoValid(eq(info))

        // assign
        val model = Listener1Assist.Listener1Model(1)
        whenever(handler.getOrRecoverModel(task, info)).thenReturn(model)
        assist.downloadFromBreakpoint(task, info)
        assertThat(model.isStarted).isTrue()
        assertThat(model.isFromResumed).isTrue()
        assertThat(model.isFirstConnect).isTrue()
    }

    @Test
    fun connectEnd() {
        // no model
        whenever(handler.getOrRecoverModel(task, info)).thenReturn(null)
        assist.connectEnd(task)
        verify(callback, never()).connected(eq(task), any(), any(), any())

        // callback
        val model = Listener1Assist.Listener1Model(1)
        model.onInfoValid(info)
        model.blockCount = 1
        model.currentOffset.set(2)
        model.totalLength = 3
        whenever(handler.getOrRecoverModel(task, info)).thenReturn(model)
        assist.connectEnd(task)
        verify(callback).connected(eq(task), eq(1), eq(2L), eq(3L))

        // assign
        model.isFromResumed = true
        model.isFirstConnect = true
        assist.connectEnd(task)
        assertThat(model.isFirstConnect).isFalse()
    }

    @Test
    fun fetchProgress() {
        // no model
        whenever(handler.getOrRecoverModel(task, info)).thenReturn(null)
        assist.fetchProgress(task, 1)
        verify(callback, never()).progress(eq(task), any(), any())

        // callback
        val model = Listener1Assist.Listener1Model(1)
        model.currentOffset.set(2)
        model.totalLength = 3
        whenever(handler.getOrRecoverModel(task, info)).thenReturn(model)
        assist.fetchProgress(task, 1)
        verify(callback).progress(eq(task), eq(2L + 1L), eq(3L))
    }

    @Test
    fun isAlwaysRecoverAssistModel() {
        whenever(handler.isAlwaysRecoverAssistModel).thenReturn(true)
        assertThat(assist.isAlwaysRecoverAssistModel).isTrue()
        whenever(handler.isAlwaysRecoverAssistModel).thenReturn(false)
        assertThat(assist.isAlwaysRecoverAssistModel).isFalse()
    }

    @Test
    fun setAlwaysRecoverAssistModel() {
        assist.isAlwaysRecoverAssistModel = true
        verify(handler).isAlwaysRecoverAssistModel = eq(true)
        assist.isAlwaysRecoverAssistModel = false
        verify(handler).isAlwaysRecoverAssistModel = eq(false)
    }

    @Test
    fun setAlwaysRecoverAssistModelIfNotSet() {
        assist.setAlwaysRecoverAssistModelIfNotSet(true)
        verify(handler).setAlwaysRecoverAssistModelIfNotSet(eq(true))
        assist.setAlwaysRecoverAssistModelIfNotSet(false)
        verify(handler).setAlwaysRecoverAssistModelIfNotSet(eq(false))
    }
}
