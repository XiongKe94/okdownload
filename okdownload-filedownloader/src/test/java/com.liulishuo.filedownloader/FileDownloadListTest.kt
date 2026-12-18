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

package com.liulishuo.filedownloader

import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.TestUtils
import org.assertj.core.api.Assertions.assertThat
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class FileDownloadListTest {

    @Mock
    private lateinit var listener: FileDownloadListener

    @Before
    fun setupClass() {
        MockitoAnnotations.openMocks(this)

        TestUtils.mockOkDownload()
    }

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        FileDownloadList.setSingleton(FileDownloadList())
        val task1 = spy(
            FileDownloader.impl.create("url1").setPath("path1").setListener(listener)
                as DownloadTaskAdapter
        )
        doReturn(1).whenever(task1).id
        val task2 = spy(
            FileDownloader.impl.create("url2").setPath("path2").setListener(listener)
                as DownloadTaskAdapter
        )
        doReturn(2).whenever(task2).id
        val task3 = spy(
            FileDownloader.impl.create("url3").setPath("path3").setListener(listener)
                as DownloadTaskAdapter
        )
        doReturn(3).whenever(task3).id

        FileDownloadList.impl.list.add(task1)
        FileDownloadList.impl.list.add(task2)
        FileDownloadList.impl.list.add(task3)
        task1.markAdded2List()
        task2.markAdded2List()
        task3.markAdded2List()
    }

    @Test
    fun get() {
        var task = FileDownloadList.impl[0]
        assertNull(task)

        val firstAddedTask = FileDownloadList.impl.list[0]
        firstAddedTask.insureAssembleDownloadTask()
        val downloadDispatcher = OkDownload.with().downloadDispatcher
        whenever(downloadDispatcher.isRunning(firstAddedTask.downloadTask)).thenReturn(false)
        task = FileDownloadList.impl[firstAddedTask.id]
        assertNull(task)

        val secondAddedTask = FileDownloadList.impl.list[1]
        whenever(downloadDispatcher.isRunning(secondAddedTask.downloadTask)).thenReturn(true)
        task = FileDownloadList.impl[secondAddedTask.id]
        assertThat(task).isEqualTo(secondAddedTask)
    }

    @Test
    fun addQueueTask() {
        val addedTask = FileDownloadList.impl.list[0]
        val oldSize = FileDownloadList.impl.list.size

        FileDownloadList.impl.addQueueTask(addedTask)

        assertThat(FileDownloadList.impl.list).hasSize(oldSize)

        val newTask = spy(FileDownloader.impl.create("url"))
        doNothing().whenever(newTask).insureAssembleDownloadTask()

        FileDownloadList.impl.addQueueTask(newTask)

        assertThat(FileDownloadList.impl.list).hasSize(oldSize + 1)
        verify(newTask).markAdded2List()
        verify(newTask).insureAssembleDownloadTask()
    }

    @Test
    fun addIndependentTask() {
        val oldSize = FileDownloadList.impl.list.size
        val mockIndependentTask = spy(FileDownloader.impl.create("url"))

        FileDownloadList.impl.addIndependentTask(mockIndependentTask)

        assertThat(FileDownloadList.impl.list).hasSize(oldSize + 1)
        verify(mockIndependentTask).setAttachKeyDefault()
        verify(mockIndependentTask).markAdded2List()

        FileDownloadList.impl.addIndependentTask(mockIndependentTask)

        assertThat(FileDownloadList.impl.list).hasSize(oldSize + 1)
    }

    @Test
    fun assembleTasksToStart() {
        var tasks = FileDownloadList.impl.assembleTasksToStart(listener)
        assertThat(tasks).hasSize(FileDownloadList.impl.list.size)
        for (task in tasks) {
            verify(task).setAttachKeyByQueue(listener.hashCode())
        }

        tasks = FileDownloadList.impl.assembleTasksToStart(mock())
        assertThat(tasks).hasSize(0)

        for (downloadTaskAdapter in FileDownloadList.impl.list) {
            doReturn(true).whenever(downloadTaskAdapter).isAttached
        }
        tasks = FileDownloadList.impl.assembleTasksToStart(listener)
        assertThat(tasks).hasSize(0)
    }

    @Test
    fun getByFileDownloadListener() {
        val mockNewListener: FileDownloadListener = mock()
        val oldSize = FileDownloadList.impl.list.size
        var result = FileDownloadList.impl.getByFileDownloadListener(mockNewListener)

        assertThat(result).isEmpty()

        result = FileDownloadList.impl.getByFileDownloadListener(listener)
        assertThat(result).hasSize(oldSize)
    }

    @Test
    fun remove_willRunningTask() {
        @Suppress("DEPRECATION")
        assertThat(FileDownloadList.impl.remove(null, null)).isFalse()
        val downloadTaskAdapter = FileDownloadList.impl.list[0]
        assertThat(FileDownloadList.impl.remove(downloadTaskAdapter)).isTrue()
    }

    @Test
    fun remove_guardedByListLock() {
        // upstream PR #493: remove() must take the same lock as the other list accesses
        val list = FileDownloadList.impl.list
        val task = list[0]
        val removed = CountDownLatch(1)
        val remover = Thread {
            FileDownloadList.impl.remove(task)
            removed.countDown()
        }

        synchronized(list) {
            remover.start()
            assertThat(removed.await(200, TimeUnit.MILLISECONDS)).isFalse()
            assertThat(list).contains(task)
        }

        assertThat(removed.await(5, TimeUnit.SECONDS)).isTrue()
        assertThat(list).doesNotContain(task)
    }
}
