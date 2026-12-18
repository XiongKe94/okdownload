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

import com.liulishuo.filedownloader.DownloadTaskAdapter
import com.liulishuo.filedownloader.FileDownloader
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.TestUtils
import org.assertj.core.api.Assertions.assertThat
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class FileDownloadUtilsTest {

    @Before
    fun setup() {
        TestUtils.mockOkDownload()
    }

    @Test
    fun findDownloadTaskAdapter() {
        val downloadTask: DownloadTask = mock()
        var downloadTaskAdapter = FileDownloadUtils.findDownloadTaskAdapter(downloadTask)
        assertNull(downloadTaskAdapter)

        val url = "url"
        val path = "path"
        val mockDownloadTaskAdapter =
            FileDownloader.impl.create(url).setPath(path) as DownloadTaskAdapter
        mockDownloadTaskAdapter.insureAssembleDownloadTask()
        downloadTaskAdapter =
            FileDownloadUtils.findDownloadTaskAdapter(mockDownloadTaskAdapter.downloadTask)
        assertThat(downloadTaskAdapter).isEqualTo(mockDownloadTaskAdapter)

        val sameIdTask = FileDownloader.impl.create(url).setPath(path) as DownloadTaskAdapter
        sameIdTask.insureAssembleDownloadTask()
        assertThat(sameIdTask.id).isEqualTo(mockDownloadTaskAdapter.id)
        downloadTaskAdapter = FileDownloadUtils.findDownloadTaskAdapter(sameIdTask.downloadTask)
        assertThat(downloadTaskAdapter).isEqualTo(sameIdTask)
        assertThat(sameIdTask).isNotEqualTo(mockDownloadTaskAdapter)
    }
}
