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
import com.liulishuo.okdownload.SpeedCalculator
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
class Listener4SpeedAssistExtendTest {

    @Mock
    private lateinit var task: DownloadTask

    @Mock
    private lateinit var info: BreakpointInfo

    @Mock
    private lateinit var callback: Listener4SpeedAssistExtend.Listener4SpeedCallback

    private lateinit var model: Listener4SpeedAssistExtend.Listener4SpeedModel
    private lateinit var assistExtend: Listener4SpeedAssistExtend

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        whenever(task.id).thenReturn(1)

        whenever(info.id).thenReturn(1)

        val blockOffsetMap = SparseArray<Long>()
        val blockSpeeds = SparseArray<SpeedCalculator>()

        for (i in 0 until 3) {
            whenever(info.getBlock(i)).thenReturn(mock<BlockInfo>())
            blockOffsetMap.put(i, i.toLong())
            blockSpeeds.put(i, mock<SpeedCalculator>())
        }

        model = Listener4SpeedAssistExtend.Listener4SpeedModel(1)
        model.info = info
        model.blockSpeeds = blockSpeeds
        model.blockCurrentOffsetMap = blockOffsetMap
        model.taskSpeed = mock()
        assistExtend = Listener4SpeedAssistExtend()
        assistExtend.callback = callback
    }

    @Test
    fun dispatchFetchProgress() {
        val result = assistExtend.dispatchFetchProgress(task, 0, 1L, model)
        assertThat(result).isTrue()

        verify(model.blockSpeeds!!.get(0)).downloading(eq(1L))
        verify(model.blockSpeeds!!.get(1), never()).downloading(eq(1L))
        verify(model.blockSpeeds!!.get(2), never()).downloading(eq(1L))
        verify(model.taskSpeed!!).downloading(eq(1L))
        verify(callback).progressBlock(
            eq(task), eq(0), eq(model.blockCurrentOffsetMap.get(0)),
            eq(model.getBlockSpeed(0))
        )
    }

    @Test
    fun dispatchFetchProgress_withUnValidModel_noNpe() {
        // upstream #350: model without info has no speed calculators yet.
        val invalidModel = Listener4SpeedAssistExtend.Listener4SpeedModel(1)

        val result = assistExtend.dispatchFetchProgress(task, 1, 3L, invalidModel)
        assertThat(result).isTrue()

        assertThat(invalidModel.taskSpeed).isNotNull()
        assertThat(invalidModel.blockSpeeds!!.get(1)).isNotNull()
        verify(callback).progressBlock(
            eq(task), eq(1), eq(0L), eq(invalidModel.getBlockSpeed(1))
        )
        verify(callback).progress(eq(task), eq(0L), eq(invalidModel.taskSpeed!!))
    }

    @Test
    fun dispatchBlockEnd() {
        val result = assistExtend.dispatchBlockEnd(task, 0, model)
        assertThat(result).isTrue()

        verify(model.blockSpeeds!!.get(0)).endTask()
        val blockInfo0 = info.getBlock(0)
        val blockSpeed0 = model.getBlockSpeed(0)
        verify(callback).blockEnd(eq(task), eq(0), eq(blockInfo0), eq(blockSpeed0))
    }

    @Test
    fun dispatchTaskEnd() {
        val result = assistExtend.dispatchTaskEnd(task, EndCause.COMPLETED, null, model)
        assertThat(result).isTrue()

        verify(model.taskSpeed!!).endTask()
        verify(callback).taskEnd(
            eq(task), eq(EndCause.COMPLETED), anyOrNull(),
            eq(model.taskSpeed!!)
        )
    }

    @Test
    fun dispatchTaskEnd_withUnValidModel() {
        val invalidModel = Listener4SpeedAssistExtend.Listener4SpeedModel(1)

        assertThat(invalidModel.blockSpeeds).isEqualTo(null)
        assertThat(invalidModel.taskSpeed).isEqualTo(null)

        val result = assistExtend.dispatchTaskEnd(task, EndCause.CANCELED, null, invalidModel)
        assertThat(result).isTrue()

        // `any()` only matches non-null values, same as the former `notNull()`.
        verify(callback).taskEnd(eq(task), eq(EndCause.CANCELED), anyOrNull(), any())
    }
}
