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
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class ListenerModelHandlerTest {

    private lateinit var handler: ListenerModelHandler<ListenerModelHandler.ListenerModel>

    @Mock
    private lateinit var model: ListenerModelHandler.ListenerModel

    @Mock
    private lateinit var creator: ListenerModelHandler.ModelCreator<ListenerModelHandler.ListenerModel>

    @Mock
    private lateinit var task: DownloadTask

    @Mock
    private lateinit var info: BreakpointInfo

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        handler = spy(ListenerModelHandler(creator))

        whenever(creator.create(any())).thenReturn(model)
    }

    @Test
    fun isAlwaysRecover() {
        // default value is false
        assertThat(handler.isAlwaysRecoverAssistModel).isFalse()

        handler.isAlwaysRecoverAssistModel = true
        assertThat(handler.isAlwaysRecoverAssistModel).isTrue()

        handler.isAlwaysRecoverAssistModel = false
        assertThat(handler.isAlwaysRecoverAssistModel).isFalse()

        // already set
        handler.setAlwaysRecoverAssistModelIfNotSet(true)
        assertThat(handler.isAlwaysRecoverAssistModel).isFalse()
    }

    @Test
    fun addAndGetModel_provideInfo() {
        val model = handler.addAndGetModel(task, info)
        assertThat(model).isEqualTo(this.model)

        verify(creator).create(any())
        assertThat(handler.singleTaskModel).isEqualTo(model)
        assertThat(handler.modelList.size()).isZero()

        verify(model).onInfoValid(eq(info))

        handler.addAndGetModel(task, info)
        assertThat(handler.modelList.size()).isOne()
    }

    @Test
    fun addAndGetModel_noInfo() {
        val model = handler.addAndGetModel(task, null)
        assertThat(model).isEqualTo(this.model)

        verify(creator).create(any())
        assertThat(handler.singleTaskModel).isEqualTo(model)
        assertThat(handler.modelList.size()).isZero()

        verify(model, never()).onInfoValid(eq(info))
    }

    @Test
    fun getOrRecoverModel_notAlwaysRecoverAssistModel() {
        doReturn(false).whenever(handler).isAlwaysRecoverAssistModel

        handler.singleTaskModel = model
        assertThat(handler.getOrRecoverModel(task, info)).isEqualTo(model)
        verify(handler, never()).addAndGetModel(eq(task), eq(info))

        handler.singleTaskModel = null
        handler.modelList.put(task.id, model)
        assertThat(handler.getOrRecoverModel(task, info)).isEqualTo(model)
        verify(handler, never()).addAndGetModel(eq(task), eq(info))

        handler.modelList.clear()
        doReturn(model).whenever(handler).addAndGetModel(task, info)
        assertThat(handler.getOrRecoverModel(task, info)).isNull()
        verify(handler, never()).addAndGetModel(eq(task), eq(info))
    }

    @Test
    fun getOrRecoverModel_alwaysRecoverAssistModel() {
        doReturn(true).whenever(handler).isAlwaysRecoverAssistModel
        doReturn(model).whenever(handler).addAndGetModel(task, info)

        handler.singleTaskModel = model
        assertThat(handler.getOrRecoverModel(task, info)).isEqualTo(model)
        verify(handler, never()).addAndGetModel(eq(task), eq(info))

        handler.singleTaskModel = null
        handler.modelList.put(task.id, model)
        assertThat(handler.getOrRecoverModel(task, info)).isEqualTo(model)
        verify(handler, never()).addAndGetModel(eq(task), eq(info))

        // create one
        handler.modelList.clear()
        doReturn(model).whenever(handler).addAndGetModel(task, info)
        assertThat(handler.getOrRecoverModel(task, info)).isEqualTo(model)
        verify(handler).addAndGetModel(eq(task), eq(info))
    }

    @Test
    fun removeOrCreate_withInfo() {
        handler.singleTaskModel = model
        assertThat(handler.removeOrCreate(task, info)).isEqualTo(model)
        verify(creator, never()).create(any())
        verify(model, never()).onInfoValid(eq(info))

        handler.singleTaskModel = null
        handler.modelList.put(task.id, model)
        assertThat(handler.removeOrCreate(task, info)).isEqualTo(model)
        verify(creator, never()).create(any())
        verify(model, never()).onInfoValid(eq(info))

        handler.modelList.clear()
        assertThat(handler.removeOrCreate(task, info)).isEqualTo(model)
        verify(creator).create(any())
        verify(model).onInfoValid(eq(info))
    }

    @Test
    fun removeOrCreate_noInfo() {
        handler.modelList.clear()
        assertThat(handler.removeOrCreate(task, null)).isEqualTo(model)
        verify(creator).create(any())
        verify(model, never()).onInfoValid(any())
    }
}
