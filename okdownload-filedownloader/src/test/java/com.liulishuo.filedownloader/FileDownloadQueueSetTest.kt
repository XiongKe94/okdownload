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

import com.liulishuo.okdownload.TestUtils
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class FileDownloadQueueSetTest {

    @Mock
    private lateinit var listener: FileDownloadListener

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        TestUtils.mockOkDownload()
    }

//    @Test
//    fun start() {
//        val queueSet = spy(FileDownloadQueueSet(listener))
//        val mockFinishListener: BaseDownloadTask.FinishListener = mock()
//        val task1: BaseDownloadTask = FileDownloader.impl.create("url1")
//        val task2: BaseDownloadTask = FileDownloader.impl.create("url2")
//        doNothing().whenever(queueSet).realStart()
//
//        val directory = "directory"
//        val autoRetryTimes = 5
//        val syncCallback = true
//        val foreDownload = true
//        val callbackProgressTimes = 300
//        val minCallbackInterval = 20
//        val tag = "tag"
//        val wifiRequired = true
//        queueSet.setDirectory(directory)
//            .setAutoRetryTimes(autoRetryTimes)
//            .setSyncCallback(syncCallback)
//            .setForceReDownload(foreDownload)
//            .setCallbackProgressTimes(callbackProgressTimes)
//            .setCallbackProgressMinInterval(minCallbackInterval)
//            .setTag(tag)
//            .addTaskFinishListener(mockFinishListener)
//            .setWifiRequired(wifiRequired)
//            .downloadTogether(task1, task2)
//            .start()
//
//        for (task in queueSet.tasks!!) {
//            assertThat(task is DownloadTaskAdapter).isEqualTo(true)
//            assertThat(task.path).isEqualTo(directory)
//            assertThat(task.isPathAsDirectory).isEqualTo(true)
//            assertThat(task.autoRetryTimes).isEqualTo(autoRetryTimes)
//            assertThat(task.isForceReDownload).isEqualTo(foreDownload)
//            assertThat(task.callbackProgressTimes).isEqualTo(callbackProgressTimes)
//            assertThat(task.callbackProgressMinInterval).isEqualTo(minCallbackInterval)
//            assertThat(task.tag).isEqualTo(tag)
//            assertThat((task as DownloadTaskAdapter).finishListeners).hasSize(1)
//            assertThat(task.finishListeners[0]).isEqualTo(mockFinishListener)
//            assertThat(task.isWifiRequired).isEqualTo(wifiRequired)
//            assertThat(task.downloadTask != null).isEqualTo(true)
//            assertThat(task.compatListener != null).isEqualTo(true)
//        }
//
//        val task3: BaseDownloadTask = FileDownloader.impl.create("url3")
//        queueSet.ignoreEachTaskInternalProgress()
//            .downloadTogether(task3)
//            .start()
//
//        assertThat(task3.callbackProgressTimes).isEqualTo(-1)
//
//        val task4: BaseDownloadTask = FileDownloader.impl.create("url4")
//        queueSet.disableCallbackProgressTimes()
//            .downloadTogether(task4)
//            .start()
//
//        assertThat(task4.callbackProgressTimes).isEqualTo(0)
//    }

    @Test
    fun downloadTogether() {
        val task1: BaseDownloadTask = FileDownloader.impl.create("url1")
        val queueSet = FileDownloadQueueSet(listener)

        queueSet.downloadTogether(task1)

        assertThat(queueSet.isSerial).isEqualTo(false)
        assertThat(queueSet.tasks).hasSize(1)
        assertThat(queueSet.tasks!![0]).isEqualTo(task1)

        queueSet.nullifyFirstTask()
        assertThat(queueSet.tasks!![0]).isEqualTo(null)

        val tasks = ArrayList<BaseDownloadTask>()
        tasks.add(task1)
        queueSet.downloadTogether(tasks)

        assertThat(queueSet.isSerial).isEqualTo(false)
        assertThat(queueSet.tasks).hasSize(1)
        assertThat(queueSet.tasks!![0]).isEqualTo(task1)
    }

    @Test
    fun downloadSequentially() {
        val task1: BaseDownloadTask = FileDownloader.impl.create("url1")
        val queueSet = FileDownloadQueueSet(listener)

        queueSet.downloadSequentially(task1)

        assertThat(queueSet.isSerial).isEqualTo(true)
        assertThat(queueSet.tasks).hasSize(1)
        assertThat(queueSet.tasks!![0]).isEqualTo(task1)

        queueSet.nullifyFirstTask()
        assertThat(queueSet.tasks!![0]).isEqualTo(null)

        val tasks = ArrayList<BaseDownloadTask>()
        tasks.add(task1)
        queueSet.downloadSequentially(tasks)

        assertThat(queueSet.isSerial).isEqualTo(true)
        assertThat(queueSet.tasks).hasSize(1)
        assertThat(queueSet.tasks!![0]).isEqualTo(task1)
    }

    /**
     * `tasks` is typed `Array<out BaseDownloadTask>`, so Kotlin can't write `null` into it
     * directly; the backing JVM array is a plain `BaseDownloadTask[]`, as the Java test used.
     */
    @Suppress("UNCHECKED_CAST")
    private fun FileDownloadQueueSet.nullifyFirstTask() {
        (tasks as Array<BaseDownloadTask?>)[0] = null
    }
}
