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


package com.liulishuo.okdownload

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.net.Uri
import com.liulishuo.okdownload.StatusUtil.Status.COMPLETED
import com.liulishuo.okdownload.StatusUtil.Status.PENDING
import com.liulishuo.okdownload.StatusUtil.Status.RUNNING
import com.liulishuo.okdownload.StatusUtil.Status.UNKNOWN
import com.liulishuo.okdownload.TestUtils.assertFile
import com.liulishuo.okdownload.TestUtils.mockOkDownload
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class StatusUtilTest {
    private lateinit var file: File
    private val url = "url"

    @Before
    fun setup() {
        file = File("p-path/filename")
        // for new instance of store
        mockOkDownload()
    }

    @After
    fun tearDown() {
        if (file.exists()) file.delete()
        if (file.parentFile!!.exists()) file.parentFile!!.delete()
    }

    @Test
    fun getStatus() {
        file.parentFile!!.mkdirs()
        file.createNewFile()
        assertThat(file.exists()).isTrue()

        var status = StatusUtil.getStatus(url, file.parent!!, file.name)
        assertThat(status).isEqualTo(COMPLETED)

        // no filename
        status = StatusUtil.getStatus(url, file.parentFile!!.path, null)
        assertThat(status).isEqualTo(UNKNOWN)

        val dispatcher = OkDownload.with().downloadDispatcher
        doReturn(true).whenever(dispatcher).isRunning(any())
        status = StatusUtil.getStatus(url, file.parentFile!!.path, null)

        assertThat(status).isEqualTo(RUNNING)

        doReturn(true).whenever(dispatcher).isPending(any())
        status = StatusUtil.getStatus(url, file.parentFile!!.path, null)
        assertThat(status).isEqualTo(PENDING)
    }

    @Test
    fun isCompleted() {
        assertThat(file.exists()).isFalse()
        var isCompleted = StatusUtil.isCompleted(url, file.parentFile!!.path, file.name)
        assertThat(isCompleted).isFalse()

        file.parentFile!!.mkdirs()
        file.createNewFile()
        isCompleted = StatusUtil.isCompleted(url, file.parentFile!!.path, file.name)
        assertThat(isCompleted).isTrue()

        val store = OkDownload.with().breakpointStore
        doReturn(mock<BreakpointInfo>()).whenever(store).get(any())
        isCompleted = StatusUtil.isCompleted(url, file.parentFile!!.path, file.name)
        assertThat(isCompleted).isFalse()
    }

    @Test
    fun isCompletedOrUnknown_infoNotExist() {
        val task: DownloadTask = mock()
        whenever(task.url).thenReturn("url")
        whenever(task.parentFile).thenReturn(file.parentFile)
        file.parentFile!!.mkdirs()
        file.createNewFile()

        val store = OkDownload.with().breakpointStore
        // on memory cache ---> unknown
        doReturn(true).whenever(store).isOnlyMemoryCache
        assertThat(StatusUtil.isCompletedOrUnknown(task)).isEqualTo(StatusUtil.Status.UNKNOWN)
        doReturn(false).whenever(store).isOnlyMemoryCache

        // file dirty ---> unknown
        doReturn(true).whenever(store).isFileDirty(1)
        whenever(task.id).thenReturn(1)
        assertThat(StatusUtil.isCompletedOrUnknown(task)).isEqualTo(StatusUtil.Status.UNKNOWN)
        doReturn(false).whenever(store).isFileDirty(1)

        // filename is null and can't find ---> unknown
        doReturn(null).whenever(store).getResponseFilename(any())
        assertThat(StatusUtil.isCompletedOrUnknown(task)).isEqualTo(StatusUtil.Status.UNKNOWN)

        // filename is null but found on store but not exist ---> unknown
        doReturn("no-exist-filename").whenever(store).getResponseFilename(any())
        assertThat(StatusUtil.isCompletedOrUnknown(task)).isEqualTo(StatusUtil.Status.UNKNOWN)

        // filename is null but found on store and exist ---> completed
        doReturn(file.name).whenever(store).getResponseFilename(any())
        assertThat(StatusUtil.isCompletedOrUnknown(task)).isEqualTo(StatusUtil.Status.COMPLETED)

        // file name not null and exist
        whenever(task.filename).thenReturn(file.name)
        assertThat(StatusUtil.isCompletedOrUnknown(task)).isEqualTo(StatusUtil.Status.COMPLETED)

        // info is only memory cache
        whenever(store.isOnlyMemoryCache).thenReturn(true)
        assertThat(StatusUtil.isCompletedOrUnknown(task)).isEqualTo(StatusUtil.Status.UNKNOWN)
    }

    @Test
    fun isCompletedOrUnknown_infoExist() {
        val task: DownloadTask = mock()
        file.parentFile!!.mkdirs()
        file.createNewFile()

        // case of info exist
        val store = OkDownload.with().breakpointStore
        val info: BreakpointInfo = mock()
        doReturn(info).whenever(store).get(any())

        // info exist but no filename ---> unknown
        assertThat(StatusUtil.isCompletedOrUnknown(task)).isEqualTo(StatusUtil.Status.UNKNOWN)

        // info exist but filename not the same ---> unknown
        whenever(task.filename).thenReturn("filename")
        assertThat(StatusUtil.isCompletedOrUnknown(task)).isEqualTo(StatusUtil.Status.UNKNOWN)

        // info exist and filename is the same but file not exist --> unknown
        whenever(info.filename).thenReturn("filename")
        assertThat(StatusUtil.isCompletedOrUnknown(task)).isEqualTo(StatusUtil.Status.UNKNOWN)

        // info exist and filename is null and file from info is exist --> idle
        whenever(info.file).thenReturn(file)
        whenever(task.parentFile).thenReturn(file.parentFile)
        whenever(task.filename).thenReturn(null)
        whenever(info.totalLength).thenReturn(1L)
        assertThat(StatusUtil.isCompletedOrUnknown(task)).isEqualTo(StatusUtil.Status.IDLE)

        // info exist and filename is the same but offset not the same to total ---> idle
        whenever(task.filename).thenReturn("filename")
        whenever(task.file).thenReturn(file)
        whenever(info.file).thenReturn(file)
        assertThat(StatusUtil.isCompletedOrUnknown(task)).isEqualTo(StatusUtil.Status.IDLE)

        // info exist and filename is the same and offset the same to total ---> completed
        whenever(info.totalOffset).thenReturn(1L)
        assertThat(StatusUtil.isCompletedOrUnknown(task)).isEqualTo(StatusUtil.Status.COMPLETED)

        whenever(info.totalLength).thenReturn(0L)
        assertThat(StatusUtil.isCompletedOrUnknown(task)).isEqualTo(StatusUtil.Status.UNKNOWN)
    }

    @Test
    fun isCompletedOrUnknown_contentUri() {
        // upstream #90: File.exists() is meaningless for content:// tasks.
        val contentUri: Uri = mock()
        whenever(contentUri.scheme).thenReturn(ContentResolver.SCHEME_CONTENT)
        val context: Context = mock()
        val resolver: ContentResolver = mock()
        val okDownload = OkDownload.with()
        whenever(okDownload.context).thenReturn(context)
        whenever(context.contentResolver).thenReturn(resolver)
        val cursor: Cursor = mock()
        whenever(resolver.query(contentUri, null, null, null, null)).thenReturn(cursor)

        val task: DownloadTask = mock()
        whenever(task.id).thenReturn(1)
        whenever(task.url).thenReturn(url)
        whenever(task.uri).thenReturn(contentUri)
        whenever(task.filename).thenReturn("filename")
        whenever(task.file).thenReturn(File("content-not-a-real-file"))

        // content has data, no info, not dirty ---> completed
        whenever(cursor.getLong(any())).thenReturn(10L)
        assertThat(StatusUtil.isCompletedOrUnknown(task)).isEqualTo(COMPLETED)

        // content is empty ---> unknown
        whenever(cursor.getLong(any())).thenReturn(0L)
        assertThat(StatusUtil.isCompletedOrUnknown(task)).isEqualTo(UNKNOWN)

        // info exist with same file and offset == length ---> completed
        whenever(cursor.getLong(any())).thenReturn(10L)
        val info: BreakpointInfo = mock()
        whenever(info.file).thenReturn(File("content-not-a-real-file"))
        whenever(info.totalLength).thenReturn(10L)
        whenever(info.totalOffset).thenReturn(10L)
        val store = OkDownload.with().breakpointStore
        doReturn(info).whenever(store).get(any())
        assertThat(StatusUtil.isCompletedOrUnknown(task)).isEqualTo(COMPLETED)
    }

    @Test
    fun getCurrentInfo() {
        val store = OkDownload.with().breakpointStore
        val origin: BreakpointInfo = mock()

        doReturn(origin).whenever(store).get(any())

        StatusUtil.getCurrentInfo(mock<DownloadTask>())
        verify(origin).copy()
    }

    @Test
    fun createFinder() {
        var task = StatusUtil.createFinder(url, file.parent!!, null)
        assertThat(task.file).isNull()

        assertFile(task.parentFile).isEqualTo(file.parentFile)

        task = StatusUtil.createFinder(url, file.parent!!, file.name)
        assertFile(task.file).isEqualTo(file)
    }

    @Test
    fun isSameTaskPendingOrRunning() {
        mockOkDownload()

        val task: DownloadTask = mock()
        val dispatcher = OkDownload.with().downloadDispatcher
        whenever(dispatcher.findSameTask(task)).thenReturn(task)
        assertThat(StatusUtil.isSameTaskPendingOrRunning(task)).isTrue()

        whenever(dispatcher.findSameTask(task)).thenReturn(null)
        assertThat(StatusUtil.isSameTaskPendingOrRunning(task)).isFalse()
    }

    @Test
    fun getCurrentInfo_urlParentPathFilename() {
        val store = OkDownload.with().breakpointStore
        val origin: BreakpointInfo = mock()

        doReturn(origin).whenever(store).get(any())

        StatusUtil.getCurrentInfo("https://jacksgong.com", "parentPath", "filename")
        verify(origin).copy()
    }
}
