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

import com.liulishuo.filedownloader.util.FileDownloadUtils
import com.liulishuo.okdownload.TestUtils
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DownloadTaskAdapterTest {

    @Before
    fun setup() {
        TestUtils.mockOkDownload()
    }

    @Test
    fun build() {
        val mockListener: FileDownloadListener = mock()
        val taskAdapter = FileDownloader.impl.create("url")
            .setPath("/path/p")
            .setListener(mockListener)
            .setCallbackProgressTimes(200)
            .setCallbackProgressMinInterval(50)
            .setTag("tag")
            .setTag(1, "t")
            .setForceReDownload(true)
            .setAutoRetryTimes(4)
            .setSyncCallback(true)
            .setWifiRequired(true) as DownloadTaskAdapter
        taskAdapter.insureAssembleDownloadTask()

        assertThat(taskAdapter.path).isEqualTo("/path/p")
        assertThat(taskAdapter.url).isEqualTo("url")
        assertThat(taskAdapter.listener).isEqualTo(mockListener)
        assertThat(taskAdapter.callbackProgressTimes).isEqualTo(200)
        assertThat(taskAdapter.callbackProgressMinInterval).isEqualTo(50)
        assertThat(taskAdapter.tag).isEqualTo("tag")
        assertThat(taskAdapter.getTag(1)).isEqualTo("t")
        assertThat(taskAdapter.isForceReDownload).isTrue()
        assertThat(taskAdapter.autoRetryTimes).isEqualTo(4)
        assertThat(taskAdapter.isSyncCallback).isTrue()
        assertThat(taskAdapter.isWifiRequired).isTrue()
        assertThat(taskAdapter.isPathAsDirectory).isFalse()

        val anotherTask = FileDownloader.impl.create("url")
            .setListener(mockListener)
            .setPath("pp", true) as DownloadTaskAdapter
        anotherTask.insureAssembleDownloadTask()

        assertThat(anotherTask.isPathAsDirectory).isTrue()
    }

    @Test
    fun build_default() {
        val mockListener: FileDownloadListener = mock()
        val taskAdapter =
            FileDownloader.impl.create("url").setListener(mockListener) as DownloadTaskAdapter
        FileDownloadUtils.defaultSaveRootPath = "/sdcard"
        taskAdapter.insureAssembleDownloadTask()

        assertThat(taskAdapter.path)
            .isEqualTo(FileDownloadUtils.getDefaultSaveFilePath("url"))
        assertThat(taskAdapter.callbackProgressMinInterval)
            .isEqualTo(DownloadTaskAdapter.DEFAULT_CALLBACK_PROGRESS_MIN_INTERVAL_MILLIS)
        assertThat(taskAdapter.isSyncCallback).isFalse()
        assertThat(taskAdapter.isWifiRequired).isFalse()
        assertThat(taskAdapter.isForceReDownload).isFalse()
    }

    @Test
    fun addHeader() {
        val taskAdapter = FileDownloader.impl.create("url")
        taskAdapter.addHeader("a:b")
        taskAdapter.addHeader("c", "d")

        assertThat(taskAdapter.builder.headerMap.containsKey("a")).isTrue()
        assertThat(taskAdapter.builder.headerMap.containsKey("c")).isTrue()
        assertThat(taskAdapter.builder.headerMap["a"]).isEqualTo("b")
        assertThat(taskAdapter.builder.headerMap["c"]).isEqualTo("d")
    }

    @Test
    fun marAdded2List() {
        val taskAdapter = FileDownloader.impl.create("url")
        taskAdapter.markAdded2List()
        assertThat(taskAdapter.isMarkedAdded2List).isTrue()
    }

    @Test
    fun setAttachKeyDefault() {
        val mockListener: FileDownloadListener = mock()
        val taskAdapter = FileDownloader.impl.create("url")

        taskAdapter.setAttachKeyDefault()
        assertThat(taskAdapter.attachKey).isEqualTo(taskAdapter.hashCode())

        taskAdapter.setListener(mockListener)
        taskAdapter.setAttachKeyDefault()

        assertThat(taskAdapter.attachKey).isEqualTo(mockListener.hashCode())
    }

    @Test
    fun assembleDownloadTask() {
        val mockListener: FileDownloadListener = mock()
        val taskAdapter = FileDownloader.impl.create("url").setPath("path") as DownloadTaskAdapter
        taskAdapter.setListener(mockListener)

        taskAdapter.insureAssembleDownloadTask()

        assertThat(taskAdapter.downloadTask).isNotNull()
        assertThat(taskAdapter.compatListener).isNotNull()
        assertThat(taskAdapter.progressAssist).isNotNull()
        assertThat(taskAdapter.retryAssist).isNull()
        assertThat(taskAdapter.statusAssist.downloadTask).isEqualTo(taskAdapter.downloadTask)
        assertThat(FileDownloadUtils.findDownloadTaskAdapter(taskAdapter.downloadTask))
            .isEqualTo(taskAdapter)

        taskAdapter.downloadTaskOrNull = null
        taskAdapter.setAutoRetryTimes(3)

        taskAdapter.insureAssembleDownloadTask()

        assertThat(taskAdapter.downloadTask).isNotNull()
        assertThat(taskAdapter.compatListener).isNotNull()
        assertThat(taskAdapter.progressAssist).isNotNull()
        assertThat(taskAdapter.retryAssist).isNotNull()
        assertThat(taskAdapter.statusAssist.downloadTask).isEqualTo(taskAdapter.downloadTask)
        assertThat(FileDownloadUtils.findDownloadTaskAdapter(taskAdapter.downloadTask))
            .isEqualTo(taskAdapter)
    }
}
