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
import android.net.Uri
import com.liulishuo.okdownload.TestUtils.assertFile
import com.liulishuo.okdownload.TestUtils.mockOkDownload
import com.liulishuo.okdownload.core.IdentifiedTask
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.breakpoint.BreakpointStoreOnCache
import com.liulishuo.okdownload.core.download.DownloadStrategy
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.After
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DownloadTaskTest {

    companion object {
        @BeforeClass
        @JvmStatic
        fun setupClass() {
            mockOkDownload()
        }
    }

    @Test
    fun addHeader() {
        val url = "mock url"
        val mockFileUri: Uri = mock()
        whenever(mockFileUri.scheme).thenReturn(ContentResolver.SCHEME_FILE)
        whenever(mockFileUri.path).thenReturn("mock path")
        val builder = DownloadTask.Builder(url, mockFileUri)

        val mockKey1 = "mock key1"
        val mockKey2 = "mock key2"
        val mockValue1 = "mock value1"
        val mockValue2 = "mock value2"

        builder.addHeader(mockKey1, mockValue1)
        builder.addHeader(mockKey1, mockValue2)

        builder.addHeader(mockKey2, mockValue2)

        val headerMap = builder.build().headerMapFields
        assertThat(headerMap).isNotNull()

        assertThat(headerMap).containsKey(mockKey1).containsKey(mockKey2)

        val key1Values = headerMap!![mockKey1]
        assertThat(key1Values).containsOnly(mockValue1, mockValue2)

        val key2Values = headerMap[mockKey2]
        assertThat(key2Values).containsOnly(mockValue2)
    }

    @Test
    fun setHeaderMapFields() {
        val url = "mock url"
        val mockFileUri: Uri = mock()
        whenever(mockFileUri.scheme).thenReturn(ContentResolver.SCHEME_FILE)
        whenever(mockFileUri.path).thenReturn("mock path")
        val builder = DownloadTask.Builder(url, mockFileUri)

        val headerMap: Map<String, List<String>> = HashMap()
        builder.setHeaderMapFields(headerMap)
        assertThat(builder.build().headerMapFields).isEqualTo(headerMap)
    }

    private val parentPath = "./p-path/"
    private val filename = "filename"

    @Before
    fun setup() {
        File(parentPath).mkdir()
        File(parentPath, filename).createNewFile()
    }

    @After
    fun tearDown() {
        File(parentPath, filename).delete()
        File(parentPath).delete()
    }

    @Test
    fun enqueue() {
        val tasks = arrayOf(
            DownloadTask.Builder("url1", "path", "filename1").build(),
            DownloadTask.Builder("url2", "path", "filename1").build()
        )

        val listener: DownloadListener = mock()
        DownloadTask.enqueue(tasks, listener)

        assertThat(tasks[0].listener).isEqualTo(listener)
        assertThat(tasks[1].listener).isEqualTo(listener)

        verify(OkDownload.with().downloadDispatcher).enqueue(eq(tasks))
    }

    @Test
    fun equal() {
        // for id
        whenever(OkDownload.with().breakpointStore).thenReturn(spy(BreakpointStoreOnCache()))

        val uri: Uri = mock()
        whenever(uri.path).thenReturn(parentPath)
        whenever(uri.scheme).thenReturn(ContentResolver.SCHEME_FILE)

        // origin is:
        // 1. uri is directory
        // 2. filename is provided
        val task = DownloadTask.Builder("url", uri)
            .setFilename(filename)
            .build()

        // compare to:
        // 1. uri is not directory
        // 2. filename is provided by uri.
        val anotherUri: Uri = mock()
        whenever(anotherUri.path).thenReturn(parentPath + filename)
        whenever(anotherUri.scheme).thenReturn(ContentResolver.SCHEME_FILE)
        var anotherTask = DownloadTask.Builder("url", anotherUri)
            .build()
        assertThat(task == anotherTask).isTrue()

        // compare to:
        // 1. uri is directory
        // 2. filename is not provided
        anotherTask = DownloadTask.Builder("url", uri)
            .build()
        // expect: not same
        assertThat(task == anotherTask).isFalse()

        // compare to:
        // 1. uri is directory
        // 2. filename is provided and different
        anotherTask = DownloadTask.Builder("url", uri)
            .setFilename("another-filename")
            .build()
        // expect: not same
        assertThat(task == anotherTask).isFalse()

        // origin is:
        // 1. uri is directory
        // 2. filename is not provided
        val noFilenameTask = DownloadTask.Builder("url", uri)
            .build()

        // filename is enabled by response
        val info: BreakpointInfo = mock()
        whenever(info.filenameHolder).thenReturn(mock<DownloadStrategy.FilenameHolder>())
        DownloadStrategy().validFilenameFromResponse("response-filename", noFilenameTask, info)

        // compare to:
        // 1. uri is directory
        // 2. filename is provided
        anotherTask = DownloadTask.Builder("url", uri)
            .setFilename("another-filename")
            .build()
        assertThat(noFilenameTask == anotherTask).isFalse()

        // compare to:
        // 1. uri is directory
        // 2. filename is not provided
        anotherTask = DownloadTask.Builder("url", uri)
            .build()

        assertThat(noFilenameTask == anotherTask).isTrue()

        // compare to:
        // 1. uri is directory
        // 2. filename is provided and the same to the response-filename
        anotherTask = DownloadTask.Builder("url", uri)
            .setFilename("response-filename")
            .build()
        assertThat(noFilenameTask == anotherTask).isTrue()
    }

    @Test
    fun toBuilder() {
        // filename is provided specially => set filename
        val uri: Uri = mock()
        whenever(uri.path).thenReturn(parentPath)
        whenever(uri.scheme).thenReturn(ContentResolver.SCHEME_FILE)

        var task = DownloadTask.Builder("url", uri)
            .setFilename("filename1")
            .build()

        var buildTask = task.toBuilder().build()
        assertThat(buildTask.url).isEqualTo("url")
        assertThat(buildTask.uri).isEqualTo(uri)
        assertThat(buildTask.filename).isEqualTo("filename1")

        // another uri is file, use new filename
        val anotherUri: Uri = mock()
        whenever(anotherUri.scheme).thenReturn(ContentResolver.SCHEME_FILE)
        whenever(anotherUri.path).thenReturn(parentPath + filename)

        buildTask = task.toBuilder("anotherUrl", anotherUri).build()
        assertThat(buildTask.url).isEqualTo("anotherUrl")
        assertThat(buildTask.uri).isEqualTo(anotherUri)
        assertThat(buildTask.filename).isEqualTo(filename)

        // same uri provided filename => same file
        whenever(uri.path).thenReturn(parentPath + filename)
        task = DownloadTask.Builder("url", uri)
            .build()
        buildTask = task.toBuilder("anotherUrl", uri).build()
        assertFile(buildTask.file).isEqualTo(task.file)
    }

    @Test
    fun profile() {
        val url = "url"
        val uri: Uri = mock()
        whenever(uri.path).thenReturn("~/path")
        whenever(uri.scheme).thenReturn(ContentResolver.SCHEME_FILE)

        // basic profile
        val task = DownloadTask.Builder(url, uri)
            .setReadBufferSize(1)
            .setFlushBufferSize(2)
            .setSyncBufferSize(3)
            .setSyncBufferIntervalMillis(4)
            .setMinIntervalMillisCallbackProcess(5)
            .setAutoCallbackToUIThread(true)
            .setWifiRequired(true)
            .build()
        assertThat(task.readBufferSize).isEqualTo(1)
        assertThat(task.flushBufferSize).isEqualTo(2)
        assertThat(task.syncBufferSize).isEqualTo(3)
        assertThat(task.syncBufferIntervalMills).isEqualTo(4)
        assertThat(task.minIntervalMillisCallbackProcess).isEqualTo(5)
        assertThat(task.isAutoCallbackToUIThread).isTrue()
        assertThat(task.isWifiRequired).isTrue()

        // setTag
        task.tag = "tag"
        assertThat(task.tag).isEqualTo("tag")
        task.removeTag()
        assertThat(task.tag).isNull()

        // addTag
        task.addTag(1, "tag1")
        task.addTag(2, "tag2")
        assertThat(task.getTag(1)).isEqualTo("tag1")
        assertThat(task.getTag(2)).isEqualTo("tag2")
        task.removeTag(1)
        assertThat(task.getTag(1)).isNull()

        // callback process timestamp
        task.lastCallbackProcessTs = 1L
        assertThat(task.lastCallbackProcessTs).isEqualTo(1L)

        // setTags
        val oldTask = DownloadTask.Builder(url, uri).build()
        val newTask = DownloadTask.Builder(url, uri).build()
        oldTask.tag = "tag"
        oldTask.addTag(0, "tag0")
        newTask.setTags(oldTask)
        assertThat(newTask.tag).isEqualTo("tag")
        assertThat(newTask.getTag(0)).isEqualTo("tag0")
    }

    @Test
    fun operation() {
        val dispatcher = OkDownload.with().downloadDispatcher

        val url = "url"
        val uri: Uri = mock()
        whenever(uri.scheme).thenReturn(ContentResolver.SCHEME_FILE)
        whenever(uri.path).thenReturn("~/path")
        val task = DownloadTask.Builder(url, uri).build()

        // enqueue
        val listener: DownloadListener = mock()
        task.enqueue(listener)
        assertThat(task.listener).isEqualTo(listener)
        verify(dispatcher).enqueue(eq(task))

        // cancel
        task.cancel()
        verify(dispatcher).cancel(eq(task))

        // execute
        task.execute(listener)
        assertThat(task.listener).isEqualTo(listener)
        verify(dispatcher).execute(eq(task))
    }

    @Test
    fun taskBuilder_constructWithFile() {
        val url = "https://jacksgong.com"
        val noExistFile = File(parentPath, "no-exist")
        var task = DownloadTask.Builder(url, noExistFile).build()
        assertThat(task.filename).isEqualTo(noExistFile.name)
        assertThat(task.file!!.absolutePath).isEqualTo(noExistFile.absolutePath)

        val existFile = File(parentPath, filename)
        task = DownloadTask.Builder(url, existFile).build()
        assertThat(task.filename).isEqualTo(existFile.name)
        assertThat(task.file!!.absolutePath).isEqualTo(existFile.absolutePath)

        val existParentFile = File(parentPath)
        task = DownloadTask.Builder(url, existParentFile).build()
        assertThat(task.filename).isNull()
        assertThat(task.file).isNull()
        assertFile(task.parentFile).isEqualTo(existParentFile)

        val onlyFile = File("/path")
        task = DownloadTask.Builder(url, onlyFile).build()
        assertThat(task.filename).isEqualTo("path")
        assertFile(task.file).isEqualTo(onlyFile)
        assertFile(task.parentFile).isEqualTo(File("/"))
    }

    @Test
    fun taskHideWrapper() {
        val task: DownloadTask = mock()

        DownloadTask.TaskHideWrapper.setLastCallbackProcessTs(task, 10L)
        verify(task).lastCallbackProcessTs = eq(10L)

        DownloadTask.TaskHideWrapper.getLastCallbackProcessTs(task)
        verify(task).lastCallbackProcessTs

        val info: BreakpointInfo = mock()
        DownloadTask.TaskHideWrapper.setBreakpointInfo(task, info)
        verify(task).setBreakpointInfo(eq(info))
    }

    @Test
    fun getInfo() {
        mockOkDownload()

        val info: BreakpointInfo = mock()
        val store = OkDownload.with().breakpointStore

        whenever(store.get(1)).thenReturn(info)
        whenever(store.findOrCreateId(any())).thenReturn(1)

        val task = DownloadTask.Builder("https://jacksgong.com", File(parentPath))
            .build()

        assertThat(task.info).isEqualTo(info)
    }

    @Test
    fun mockTaskForCompare() {
        var task = DownloadTask.Builder("https://jacksgong.com", parentPath, filename)
            .build()

        var identifiedTask: IdentifiedTask = task.mock(0)
        assertThat(identifiedTask.compareIgnoreId(task)).isTrue()

        task = DownloadTask.Builder("https://www.jacksgong.com", File(parentPath))
            .build()
        identifiedTask = task.mock(0)
        assertThat(identifiedTask.compareIgnoreId(task)).isTrue()

        task = DownloadTask.Builder("https://jacksgong.com", "non-exist-parent", "non-exist")
            .build()
        identifiedTask = task.mock(0)
        assertThat(identifiedTask.compareIgnoreId(task)).isTrue()
    }

    @Test
    fun constructor_path() {
        // exist[filename and parent path]
        var task = DownloadTask.Builder("https://jacksgong.com", parentPath, filename)
            .build()
        assertThat(task.filename).isEqualTo(filename)
        assertThat(task.file!!.absolutePath)
            .isEqualTo(File(parentPath, filename).absolutePath)

        // exist[filename and parent path] but force filename from response
        task = DownloadTask.Builder("https://jacksgong.com", parentPath, filename)
            .setFilenameFromResponse(true)
            .build()
        assertThat(task.filename).isNull()
        assertThat(task.file).isNull()
        assertFile(task.parentFile).isEqualTo(File(parentPath))

        // exist[parent path] and provide[filename through setFilename]
        task = DownloadTask.Builder("https://jacksgong.com", File(parentPath))
            .setFilename(filename)
            .build()
        assertThat(task.filename).isEqualTo(filename)
        assertFile(task.file).isEqualTo(File(parentPath, filename))
        assertFile(task.parentFile).isEqualTo(File(parentPath))

        // exist[parent path] but not provide[filename]
        task = DownloadTask.Builder("https://jacksgong.com", File(parentPath))
            .build()
        assertThat(task.filename).isNull()
        assertThat(task.file).isNull()
        assertFile(task.parentFile).isEqualTo(File(parentPath))

        // unknown filename or parent path
        task = DownloadTask.Builder("https://jacksgong.com", File("/not-exist"))
            .build()
        assertThat(task.filename).isEqualTo("not-exist")
        assertFile(task.file).isEqualTo(File("/not-exist"))
        assertFile(task.parentFile).isEqualTo(File("/"))

        // unknown filename or parent path but set filename from response
        task = DownloadTask.Builder("https://jacksgong.com", File("not-exist"))
            .setFilenameFromResponse(true)
            .build()
        assertThat(task.filename).isNull()
        assertThat(task.file).isNull()
        assertFile(task.parentFile).isEqualTo(File("not-exist"))

        // there is filename and parent path but all not exist
        task = DownloadTask.Builder("https://jacksgong.com", File("not-exist/filename"))
            .build()
        assertThat(task.filename).isEqualTo("filename")
        assertFile(task.file).isEqualTo(File("not-exist/filename"))
        assertFile(task.parentFile).isEqualTo(File("not-exist"))

        task = DownloadTask.Builder("https://jacksgong.com", "not-exist", "filename")
            .build()
        assertThat(task.filename).isEqualTo("filename")
        assertFile(task.file).isEqualTo(File("not-exist", "filename"))
        assertFile(task.parentFile).isEqualTo(File("not-exist"))

        // there is filename and parent path but all not exist and set filename from response
        task = DownloadTask.Builder("https://jacksgong.com", "not-exist", "filename")
            .setFilenameFromResponse(true)
            .build()
        assertThat(task.filename).isNull()
        assertThat(task.file).isNull()
        assertFile(task.parentFile).isEqualTo(File("not-exist"))

        // there is filename and parent path but all not exist and set filename not from response
        task = DownloadTask.Builder("https://jacksgong.com", "not-exist", "filename")
            .setFilenameFromResponse(false)
            .build()
        assertThat(task.filename).isEqualTo("filename")
        assertFile(task.file).isEqualTo(File("not-exist/filename"))
        assertFile(task.parentFile).isEqualTo(File("not-exist"))

        task = DownloadTask.Builder("https://jacksgong.com", File(parentPath, "unknown-filename"))
            .setFilenameFromResponse(false)
            .build()
        assertThat(task.filename).isEqualTo("unknown-filename")
        assertFile(task.file).isEqualTo(File(parentPath, "unknown-filename"))
        assertFile(task.parentFile).isEqualTo(File(parentPath))

        // provide null filename.
        task = DownloadTask.Builder("https://jacksgong.com", "not-exist", null)
            .build()
        assertThat(task.filename).isNull()
        assertThat(task.file).isNull()
        assertFile(task.parentFile).isEqualTo(File("not-exist"))

        // provide is not directory but force filename from response.
        assertThatThrownBy {
            DownloadTask.Builder("https://jacksgong.com", File(parentPath, filename))
                .setFilenameFromResponse(true)
                .build()
        }.isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining(
                "If you want filename from response please make sure you " +
                    "provide path is directory " + File(parentPath, filename).absolutePath
            )

        // The checks below never ran on the Java version: ExpectedException ended the test at
        // the first throw above. They are now executed for real.

        // no valid filename but force filename not from response
        assertThatThrownBy {
            DownloadTask.Builder("https://jacksgong.com", File(parentPath))
                .setFilenameFromResponse(false)
                .build()
        }.isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining(
                "If you don't want filename from response please make sure" +
                    " you have already provided valid filename or not directory path " +
                    File(parentPath).absolutePath
            )

        // connection count.
        assertThat(task.setConnectionCount).isNull()
        task = DownloadTask.Builder("https://jacksgong.com", "not-exist", null)
            .setConnectionCount(2)
            .build()
        assertThat(task.setConnectionCount).isEqualTo(2)

        // pre-allocate-length
        assertThat(task.setPreAllocateLength).isNull()
        task = DownloadTask.Builder("https://jacksgong.com", "not-exist", null)
            .setPreAllocateLength(true)
            .build()
        assertThat(task.setPreAllocateLength).isTrue()
    }

    @Test
    fun taskToString() {
        val task = DownloadTask.Builder(
            "https://jacksgong.com",
            File(parentPath, filename)
        ).build()
        assertThat(task.toString())
            .endsWith(
                "@" + task.id + "@https://jacksgong.com@" +
                    File(parentPath, filename).absolutePath
            )
    }

    @Test
    fun replaceListener() {
        val task = DownloadTask.Builder(
            "https://jacksgong.com",
            File(parentPath, filename)
        ).build()

        val listener: DownloadListener = mock()
        task.enqueue(listener)
        assertThat(task.listener).isEqualTo(listener)

        val another: DownloadListener = mock()
        task.replaceListener(another)
        assertThat(task.listener).isEqualTo(another)
    }

    @Test
    fun mockTaskForCompare_justId() {
        val task: IdentifiedTask = DownloadTask.mockTaskForCompare(1)
        assertThat(task.id).isEqualTo(1)
        assertThat(task.url).isEqualTo(IdentifiedTask.EMPTY_URL)
        assertThat(task.filename).isNull()
        assertThat(task.parentFile).isEqualTo(IdentifiedTask.EMPTY_FILE)
    }

    @Test
    fun redirectLocation() {
        val redirectLocation = "http://redirect"
        val task = DownloadTask.Builder(
            "https://jacksgong.com",
            File(parentPath, filename)
        ).build()
        task.redirectLocation = redirectLocation
        assertThat(task.redirectLocation).isEqualTo(redirectLocation)
    }
}
