/*
 * Copyright (c) 2018 LingoChamp Inc.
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

package com.liulishuo.filedownloader.util

import com.liulishuo.filedownloader.CompatListenerAdapter
import com.liulishuo.filedownloader.DownloadTaskAdapter
import com.liulishuo.filedownloader.FileDownloadList
import com.liulishuo.filedownloader.FileDownloader
import com.liulishuo.okdownload.DownloadListener
import com.liulishuo.okdownload.DownloadSerialQueue
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.UnifiedListenerManager
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class FileDownloadSerialQueueTest {

    private lateinit var serialQueue: DownloadSerialQueue
    private lateinit var listenerManager: UnifiedListenerManager
    private lateinit var hostListener: DownloadListener
    private lateinit var fileDownloadSerialQueue: FileDownloadSerialQueue
    private lateinit var fileDownloadList: FileDownloadList

    @Before
    fun setup() {
        hostListener = mock()
        fileDownloadList = mock()
        serialQueue = spy(DownloadSerialQueue())
        listenerManager = spy(UnifiedListenerManager())
        FileDownloadList.setSingleton(fileDownloadList)

        doReturn(hostListener).whenever(listenerManager).hostListener

        fileDownloadSerialQueue = FileDownloadSerialQueue(serialQueue, listenerManager)
    }

    @After
    fun tearDown() {
        FileDownloadList.setSingleton(null)
    }

    @Test
    fun constructor() {
        assertThat(fileDownloadSerialQueue.listenerManager).isEqualTo(listenerManager)
        assertThat(fileDownloadSerialQueue.serialQueue).isEqualTo(serialQueue)

        verify(serialQueue).setListener(hostListener)
    }

    @Test
    fun enqueue() {
        val mockBaseTask = spy(FileDownloader.impl.create("url"))
        val mockDownloadTask: DownloadTask = mock()
        val mockCompatListener: CompatListenerAdapter = mock()
        val taskId = 1
        doReturn(taskId).whenever(mockBaseTask).id
        doReturn(mockDownloadTask).whenever(mockBaseTask).downloadTask
        doReturn(mockCompatListener).whenever(mockBaseTask).compatListener
        doNothing().whenever(mockBaseTask).insureAssembleDownloadTask()

        fileDownloadSerialQueue.enqueue(mockBaseTask)

        verify(mockBaseTask).insureAssembleDownloadTask()
        verify(fileDownloadList).addIndependentTask(mockBaseTask)
        verify(listenerManager).addAutoRemoveListenersWhenTaskEnd(taskId)
        verify(listenerManager).attachListener(mockDownloadTask, mockCompatListener)
        verify(serialQueue).enqueue(mockDownloadTask)
    }

    @Test
    fun pause() {
        fileDownloadSerialQueue.pause()
        verify(serialQueue).pause()
    }

    @Test
    fun resume() {
        fileDownloadSerialQueue.resume()
        verify(serialQueue).resume()
    }

    @Test
    fun getWorkingTaskId() {
        fileDownloadSerialQueue.workingTaskId
        verify(serialQueue).workingTaskId
    }

    @Test
    fun getWaitingTaskCount() {
        fileDownloadSerialQueue.waitingTaskCount
        verify(serialQueue).waitingTaskCount
    }

    @Test
    fun shutDown() {
        val downloadTask1: DownloadTask = mock()
        val downloadTask2: DownloadTask = mock()
        val downloadTask3: DownloadTask = mock()
        val downloadTaskAdapter1: DownloadTaskAdapter = mock()
        val downloadTaskAdapter2: DownloadTaskAdapter = mock()
        val downloadTaskAdapter3: DownloadTaskAdapter = mock()
        whenever(downloadTask1.getTag(DownloadTaskAdapter.KEY_TASK_ADAPTER))
            .thenReturn(downloadTaskAdapter1)
        whenever(downloadTask2.getTag(DownloadTaskAdapter.KEY_TASK_ADAPTER))
            .thenReturn(downloadTaskAdapter2)
        whenever(downloadTask3.getTag(DownloadTaskAdapter.KEY_TASK_ADAPTER))
            .thenReturn(downloadTaskAdapter3)
        val downloadTasks = arrayOf(downloadTask1, downloadTask2, downloadTask3)
        doReturn(downloadTasks).whenever(serialQueue).shutdown()

        val result = fileDownloadSerialQueue.shutdown()

        assertThat(result).hasSize(downloadTasks.size)
        verify(fileDownloadList).remove(downloadTaskAdapter1)
        verify(fileDownloadList).remove(downloadTaskAdapter2)
        verify(fileDownloadList).remove(downloadTaskAdapter3)
    }
}
