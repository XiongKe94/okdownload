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


package com.liulishuo.okdownload.core.download

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.net.Uri
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.TestUtils.mockOkDownload
import com.liulishuo.okdownload.core.breakpoint.BlockInfo
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.ResumeFailedCause.FILE_NOT_EXIST
import com.liulishuo.okdownload.core.cause.ResumeFailedCause.INFO_DIRTY
import com.liulishuo.okdownload.core.cause.ResumeFailedCause.OUTPUT_STREAM_NOT_SUPPORT
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class BreakpointLocalCheckTest {

    private lateinit var check: BreakpointLocalCheck

    @Mock
    private lateinit var task: DownloadTask

    @Mock
    private lateinit var info: BreakpointInfo

    @Mock
    private lateinit var fileOnInfo: File

    @Mock
    private lateinit var fileOnTask: File

    @Mock
    private lateinit var blockInfo: BlockInfo

    @Mock
    private lateinit var contentUri: Uri

    @Mock
    private lateinit var fileUri: Uri

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        check = spy(BreakpointLocalCheck(task, info, -1))

        whenever(info.blockCount).thenReturn(1)
        whenever(info.isChunked).thenReturn(false)
        whenever(info.file).thenReturn(fileOnInfo)
        whenever(task.file).thenReturn(fileOnInfo)
        whenever(info.getBlock(0)).thenReturn(blockInfo)
        whenever(blockInfo.contentLength).thenReturn(1L)

        whenever(contentUri.scheme).thenReturn(ContentResolver.SCHEME_CONTENT)
        whenever(fileUri.scheme).thenReturn(ContentResolver.SCHEME_FILE)
    }

    @Test
    fun getCauseOrThrow_infoDirty() {
        check.infoRight = false
        check.fileExist = true
        check.outputStreamSupport = true
        assertThat(check.getCauseOrThrow()).isEqualTo(INFO_DIRTY)
    }

    @Test
    fun getCauseOrThrow_fileNotExist() {
        check.infoRight = true
        check.fileExist = false
        check.outputStreamSupport = true
        assertThat(check.getCauseOrThrow()).isEqualTo(FILE_NOT_EXIST)
    }

    @Test
    fun getCauseOrThrow_outputStreamNotSupport() {
        check.infoRight = true
        check.fileExist = true
        check.outputStreamSupport = false
        assertThat(check.getCauseOrThrow()).isEqualTo(OUTPUT_STREAM_NOT_SUPPORT)
    }

    @Test(expected = IllegalStateException::class)
    fun getCauseOrThrow_notDirty() {
        check.infoRight = true
        check.fileExist = true
        check.outputStreamSupport = true
        check.getCauseOrThrow()
    }

    @Test
    fun isInfoRightToResume_noBlock() {
        whenever(info.blockCount).thenReturn(0)
        assertThat(check.isInfoRightToResume()).isFalse()
    }

    @Test
    fun isInfoRightToResume_chunked() {
        whenever(info.isChunked).thenReturn(true)
        assertThat(check.isInfoRightToResume()).isFalse()
    }

    @Test
    fun isInfoRightToResume_noFile() {
        whenever(info.file).thenReturn(null)
        assertThat(check.isInfoRightToResume()).isFalse()
    }

    @Test
    fun isInfoRightToResume_fileNotEqual() {
        whenever(task.file).thenReturn(fileOnTask)
        assertThat(check.isInfoRightToResume()).isFalse()
    }

    @Test
    fun isInfoRightToResume_fileLengthLargerThanTotalLength() {
        whenever(fileOnInfo.length()).thenReturn(2L)
        whenever(info.totalLength).thenReturn(1L)
        assertThat(check.isInfoRightToResume()).isFalse()
    }

    @Test
    fun isInfoRightToResume_instanceLengthEqual() {
        check = spy(BreakpointLocalCheck(task, info, 2))

        whenever(info.blockCount).thenReturn(1)
        whenever(info.isChunked).thenReturn(false)
        whenever(info.file).thenReturn(fileOnInfo)
        whenever(task.file).thenReturn(fileOnInfo)
        whenever(info.getBlock(0)).thenReturn(blockInfo)
        whenever(blockInfo.contentLength).thenReturn(1L)
        whenever(contentUri.scheme).thenReturn(ContentResolver.SCHEME_CONTENT)
        whenever(fileUri.scheme).thenReturn(ContentResolver.SCHEME_FILE)

        whenever(info.totalLength).thenReturn(1L)
        assertThat(check.isInfoRightToResume()).isFalse()
    }

    @Test
    fun isInfoRightToResume_blockRight() {
        whenever(blockInfo.contentLength).thenReturn(0L)
        assertThat(check.isInfoRightToResume()).isFalse()
    }

    @Test
    fun isInfoRightToResume() {
        whenever(info.blockCount).thenReturn(1)
        whenever(info.isChunked).thenReturn(false)
        whenever(info.file).thenReturn(fileOnInfo)
        whenever(task.file).thenReturn(fileOnInfo)
        whenever(info.getBlock(0)).thenReturn(blockInfo)
        whenever(blockInfo.contentLength).thenReturn(1L)

        assertThat(check.isInfoRightToResume()).isTrue()
    }

    @Test
    fun isOutputStreamSupportResume_support() {
        mockOkDownload()

        // support seek
        val factory = OkDownload.with().outputStreamFactory
        whenever(factory.supportSeek()).thenReturn(true)
        assertThat(check.isOutputStreamSupportResume()).isTrue()

        // not support seek
        whenever(factory.supportSeek()).thenReturn(false)
        // just one block
        whenever(info.blockCount).thenReturn(1)
        // not pre allocate length
        val strategy = OkDownload.with().processFileStrategy
        whenever(strategy.isPreAllocateLength(task)).thenReturn(false)
        assertThat(check.isOutputStreamSupportResume()).isTrue()
    }

    @Test
    fun isOutputStreamSupportResume_notSupport() {
        mockOkDownload()

        val factory = OkDownload.with().outputStreamFactory
        whenever(factory.supportSeek()).thenReturn(false)
        whenever(info.blockCount).thenReturn(2)

        assertThat(check.isOutputStreamSupportResume()).isFalse()

        whenever(info.blockCount).thenReturn(1)
        // pre allocate length but not support seek
        val strategy = OkDownload.with().processFileStrategy
        doReturn(true).whenever(strategy).isPreAllocateLength(task)
        assertThat(check.isOutputStreamSupportResume()).isFalse()
    }

    @Test
    fun isFileExistToResume_contentUri() {
        mockOkDownload()

        val okDownload = OkDownload.with()
        val context: Context = mock()
        whenever(okDownload.context).thenReturn(context)
        val resolver: ContentResolver = mock()
        whenever(context.contentResolver).thenReturn(resolver)

        whenever(task.uri).thenReturn(contentUri)
        assertThat(check.isFileExistToResume()).isFalse()

        // size > 0
        val cursor: Cursor = mock()
        whenever(resolver.query(contentUri, null, null, null, null)).thenReturn(cursor)
        doReturn(1L).whenever(cursor).getLong(any())
        assertThat(check.isFileExistToResume()).isTrue()
    }

    @Test
    fun isFileExistToResume_fileUri() {
        whenever(task.uri).thenReturn(fileUri)
        whenever(task.file).thenReturn(null)
        assertThat(check.isFileExistToResume()).isFalse()

        val file: File = mock()
        whenever(task.file).thenReturn(file)
        whenever(file.exists()).thenReturn(false)
        assertThat(check.isFileExistToResume()).isFalse()

        whenever(file.exists()).thenReturn(true)
        assertThat(check.isFileExistToResume()).isTrue()
    }

    @Test
    fun check_notDirty() {
        doReturn(true).whenever(check).isFileExistToResume()
        doReturn(true).whenever(check).isInfoRightToResume()
        doReturn(true).whenever(check).isOutputStreamSupportResume()

        check.check()

        assertThat(check.isDirty).isFalse()
    }

    @Test
    fun check_fileNotExist() {
        doReturn(false).whenever(check).isFileExistToResume()
        doReturn(true).whenever(check).isInfoRightToResume()
        doReturn(true).whenever(check).isOutputStreamSupportResume()

        check.check()

        assertThat(check.isDirty).isTrue()
    }

    @Test
    fun check_infoNotRight() {
        doReturn(true).whenever(check).isFileExistToResume()
        doReturn(false).whenever(check).isInfoRightToResume()
        doReturn(true).whenever(check).isOutputStreamSupportResume()

        check.check()

        assertThat(check.isDirty).isTrue()
    }

    @Test
    fun check_outputStreamNotSupport() {
        doReturn(true).whenever(check).isFileExistToResume()
        doReturn(true).whenever(check).isInfoRightToResume()
        doReturn(false).whenever(check).isOutputStreamSupportResume()

        check.check()

        assertThat(check.isDirty).isTrue()
    }
}
