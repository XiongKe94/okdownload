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

import android.util.SparseArray
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.breakpoint.BlockInfo
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class Listener4AssistTest {

    @Mock
    private lateinit var info: BreakpointInfo

    @Mock
    private lateinit var task: DownloadTask

    @Mock
    private lateinit var callback: Listener4Assist.Listener4Callback

    @Mock
    private lateinit var assistExtend: Listener4Assist.AssistExtend

    @Mock
    private lateinit var handler: ListenerModelHandler<Listener4Assist.Listener4Model>

    private lateinit var model: Listener4Assist.Listener4Model

    private lateinit var assist: Listener4Assist<Listener4Assist.Listener4Model>

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        whenever(task.id).thenReturn(1)
        whenever(task.info).thenReturn(info)
        whenever(info.id).thenReturn(1)
        whenever(info.blockCount).thenReturn(3)
        for (i in 0 until 3) {
            whenever(info.getBlock(i)).thenReturn(mock<BlockInfo>())
        }
        model = Listener4Assist.Listener4Model(1)
        model.onInfoValid(info)

        assist = Listener4Assist(handler)
        assist.assistExtend = assistExtend
        assist.callback = callback
    }

    @Test
    fun setCallback() {
        assist.callback = callback
        assertThat(assist.callback).isEqualTo(callback)
    }

    @Test
    fun setAssistExtend() {
        assist.assistExtend = assistExtend
        assertThat(assist.assistExtend).isEqualTo(assistExtend)
    }

    @Test
    fun infoReady_dispatch() {
        // dispatch
        whenever(assistExtend.dispatchInfoReady(eq(task), eq(info), eq(true), any()))
            .thenReturn(true)
        assist.infoReady(task, info, true)
        verify(assist.callback!!, never()).infoReady(eq(task), eq(info), eq(true), any())
        verify(handler).addAndGetModel(eq(task), eq(info))
    }

    @Test
    fun infoReady_noDispatch() {
        whenever(handler.addAndGetModel(task, info)).thenReturn(model)
        whenever(assistExtend.dispatchInfoReady(eq(task), eq(info), eq(true), any()))
            .thenReturn(false)
        assist.infoReady(task, info, true)
        verify(assist.callback!!).infoReady(eq(task), eq(info), eq(true), eq(model))
        verify(handler).addAndGetModel(eq(task), eq(info))
    }

    @Test
    fun fetchProgress_noModel() {
        whenever(handler.getOrRecoverModel(task, info)).thenReturn(null)
        assist.fetchProgress(task, 0, 0)
        verify(callback, never()).progress(eq(task), eq(0L))
        verify(assistExtend, never()).dispatchFetchProgress(eq(task), eq(0), eq(0L), any())
        verify(handler).getOrRecoverModel(eq(task), eq(info))
    }

    @Test
    fun fetchProgress_dispatch() {
        whenever(handler.getOrRecoverModel(task, info)).thenReturn(model)

        val blockIndex = 0
        val increaseBytes = 2L
        whenever(
            assistExtend.dispatchFetchProgress(eq(task), eq(blockIndex), eq(increaseBytes), any())
        ).thenReturn(true)
        assist.fetchProgress(task, blockIndex, increaseBytes)
        verify(callback, never()).progress(eq(task), any())
        verify(callback, never()).progressBlock(eq(task), eq(0), any())
        verify(handler).getOrRecoverModel(eq(task), eq(info))
    }

    @Test
    fun fetchProgress() {
        whenever(handler.getOrRecoverModel(task, info)).thenReturn(model)

        assist.fetchProgress(task, 0, 3)

        assertThat(model.currentOffset).isEqualTo(3L)
        assertThat(model.blockCurrentOffsetMap.get(0)).isEqualTo(3L)
        assertThat(model.blockCurrentOffsetMap.get(1)).isEqualTo(0L)
        assertThat(model.blockCurrentOffsetMap.get(2)).isEqualTo(0L)
        verify(callback).progressBlock(eq(task), eq(0), eq(3L))
        verify(callback).progress(eq(task), eq(3L))
        verify(handler).getOrRecoverModel(eq(task), eq(info))

        assist.fetchProgress(task, 1, 2)
        // not effect to single-task-model
        assertThat(model.currentOffset).isEqualTo(5L)
        assertThat(model.blockCurrentOffsetMap.get(1)).isEqualTo(2L)
        verify(callback).progressBlock(eq(task), eq(1), eq(2L))
        verify(callback).progress(eq(task), eq(5L))
    }

    @Test
    fun fetchProgress_modelWithoutInfo_noNpe() {
        // upstream #350: a model recovered with a null info has no block offsets yet.
        val emptyModel = Listener4Assist.Listener4Model(1)
        whenever(handler.getOrRecoverModel(task, info)).thenReturn(emptyModel)

        assist.fetchProgress(task, 2, 4)

        assertThat(emptyModel.getBlockCurrentOffset(2)).isEqualTo(4L)
        assertThat(emptyModel.currentOffset).isEqualTo(4L)
        verify(callback).progressBlock(eq(task), eq(2), eq(4L))
    }

    @Test
    fun taskEnd_notHoldingAssistLock() {
        // upstream #374: user code must not run while holding the assist lock.
        whenever(handler.removeOrCreate(task, info)).thenReturn(model)
        var holdsLock: Boolean? = null
        whenever(callback.taskEnd(eq(task), eq(EndCause.COMPLETED), anyOrNull(), any()))
            .then { holdsLock = Thread.holdsLock(assist); Unit }

        assist.taskEnd(task, EndCause.COMPLETED, null)

        assertThat(holdsLock).isFalse()
    }

    @Test
    fun fetchEnd_dispatch() {
        whenever(handler.getOrRecoverModel(task, info)).thenReturn(model)

        val blockIndex = 0

        whenever(assistExtend.dispatchBlockEnd(eq(task), eq(blockIndex), any())).thenReturn(true)
        assist.fetchEnd(task, blockIndex)
        verify(callback, never()).blockEnd(eq(task), eq(blockIndex), any())
        verify(handler).getOrRecoverModel(eq(task), eq(info))
    }

    @Test
    fun fetchEnd() {
        whenever(handler.getOrRecoverModel(task, info)).thenReturn(model)
        assist.fetchEnd(task, 1)
        val blockInfo1 = info.getBlock(1)
        verify(callback).blockEnd(eq(task), eq(1), eq(blockInfo1))
        verify(handler).getOrRecoverModel(eq(task), eq(info))
    }

    @Test
    fun taskEnd_dispatch() {
        whenever(handler.removeOrCreate(task, info)).thenReturn(model)

        whenever(assistExtend.dispatchTaskEnd(eq(task), any(), anyOrNull(), any()))
            .thenReturn(true)
        assist.taskEnd(task, EndCause.COMPLETED, null)
        verify(callback, never())
            .taskEnd(eq(task), eq(EndCause.COMPLETED), anyOrNull(), any())
    }

    @Test
    fun taskEnd_noModel() {
        whenever(handler.removeOrCreate(task, info)).thenReturn(model)
        assist.taskEnd(task, EndCause.COMPLETED, null)
        verify(callback).taskEnd(eq(task), eq(EndCause.COMPLETED), anyOrNull(), any())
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

    @Test
    fun getBlockCurrentOffsetMap() {
        model.blockCurrentOffsetMap = mock()
        assertThat(model.blockCurrentOffsetMap).isEqualTo(model.blockCurrentOffsetMap)
    }

    @Test
    fun getBlockCurrentOffset() {
        model.blockCurrentOffsetMap.put(1, 2L)
        assertThat(model.getBlockCurrentOffset(1)).isEqualTo(2L)
    }

    @Test
    fun cloneBlockCurrentOffsetMap() {
        val map: SparseArray<Long> = mock()
        val cloned: SparseArray<Long> = mock()
        model.blockCurrentOffsetMap = map
        whenever(map.clone()).thenReturn(cloned)

        assertThat(model.cloneBlockCurrentOffsetMap()).isEqualTo(cloned)
    }
}
