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


package com.liulishuo.okdownload.core

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.net.ConnectivityManager
import android.net.NetworkInfo
import android.net.Uri
import android.os.StatFs
import com.liulishuo.okdownload.BuildConfig
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.TestUtils.mockOkDownload
import com.liulishuo.okdownload.core.Util.CHUNKED_CONTENT_LENGTH
import com.liulishuo.okdownload.core.Util.IF_MATCH
import com.liulishuo.okdownload.core.Util.RANGE
import com.liulishuo.okdownload.core.Util.USER_AGENT
import com.liulishuo.okdownload.core.breakpoint.BlockInfo
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.connection.DownloadConnection
import org.assertj.core.api.Assertions.assertThat
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class UtilTest {

    @Mock
    private lateinit var logger: Util.Logger

    @Mock
    private lateinit var e: Exception

    private val tag = "tag"
    private val msg = "msg"

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
    }

    @Test
    fun setLogger() {
        Util.logger = logger
        assertThat(Util.logger).isEqualTo(logger)
    }

    @Test
    fun e() {
        Util.logger = logger
        Util.enableConsoleLog()
        Util.e(tag, msg, e)
        verify(logger, never()).e(eq(tag), eq(msg), eq(e))

        Util.logger = logger
        Util.e(tag, msg, e)
        verify(logger).e(eq(tag), eq(msg), eq(e))
    }

    @Test
    fun w() {
        Util.logger = logger
        Util.enableConsoleLog()
        Util.w(tag, msg)
        verify(logger, never()).w(eq(tag), eq(msg))

        Util.logger = logger
        Util.w(tag, msg)
        verify(logger).w(eq(tag), eq(msg))
    }

    @Test
    fun d() {
        Util.logger = logger
        Util.enableConsoleLog()
        Util.d(tag, msg)
        verify(logger, never()).d(eq(tag), eq(msg))

        Util.logger = logger
        Util.d(tag, msg)
        verify(logger).d(eq(tag), eq(msg))
    }

    @Test
    fun i() {
        Util.logger = logger
        Util.enableConsoleLog()
        Util.i(tag, msg)
        verify(logger, never()).i(eq(tag), eq(msg))

        Util.logger = logger
        Util.i(tag, msg)
        verify(logger).i(eq(tag), eq(msg))
    }

    @Test
    fun isEmpty() {
        assertThat(Util.isEmpty(null)).isTrue()
        assertThat(Util.isEmpty("")).isTrue()
        assertThat(Util.isEmpty("1")).isFalse()
    }

    @Test
    fun threadFactory() {
        val name = "name"
        val daemon = true
        val factory = Util.threadFactory(name, daemon)

        assertThat(factory.newThread(mock<Runnable>()).name).isEqualTo(name)
        assertThat(factory.newThread(mock<Runnable>()).isDaemon).isEqualTo(daemon)
    }

    @Test
    fun md5() {
        assertThat(Util.md5("abc")).isEqualTo("900150983cd24fb0d6963f7d28e17f72")
        assertThat(Util.md5("")).isEqualTo("d41d8cd98f00b204e9800998ecf8427e")
    }

    @Test
    fun isCorrectFull() {
        assertThat(Util.isCorrectFull(1, 2)).isFalse()
        assertThat(Util.isCorrectFull(2, 2)).isTrue()
    }

    @Test
    fun resetBlockIfDirty_offsetLessThan0_reset() {
        Util.logger = logger
        val info: BlockInfo = mock()
        whenever(info.currentOffset).thenReturn(-1L)

        Util.resetBlockIfDirty(info)

        verify(info).resetBlock()
    }

    @Test
    fun resetBlockIfDirty_offsetLargerThanContent_reset() {
        Util.logger = logger
        val info = spy(BlockInfo(0, 1, 0))
        info.increaseCurrentOffset(2)

        Util.resetBlockIfDirty(info)

        verify(info).resetBlock()
    }

    // Note: this was not annotated with @Test in the original Java test either.
    fun resetBlockIfDirty() {
        Util.logger = logger
        val info = spy(BlockInfo(0, 2, 0))
        info.increaseCurrentOffset(1)

        Util.resetBlockIfDirty(info)

        verify(info, never()).resetBlock()
    }

    @Test
    fun getFreeSpaceBytes() {
        val statFs: StatFs = mock()
        whenever(statFs.availableBytes).thenReturn(2L)
        assertThat(Util.getFreeSpaceBytes(statFs)).isEqualTo(2L)
    }

    @Test
    fun humanReadableBytes() {
        assertThat(Util.humanReadableBytes(1054, true)).isEqualTo("1.1 kB")
        assertThat(Util.humanReadableBytes(1054, false)).isEqualTo("1.0 KiB")
    }

    @Test
    fun createDefaultDatabase() {
        Util.createDefaultDatabase(mock<Context>())
    }

    @Test
    fun createDefaultConnectionFactory() {
        Util.createDefaultConnectionFactory()
    }

    @Test
    fun assembleBlock_oneBlock() {
        mockOkDownload()
        val task: DownloadTask = mock()
        val info: BreakpointInfo = mock()
        val capture = argumentCaptor<BlockInfo>()

        whenever(OkDownload.with().downloadStrategy.isUseMultiBlock(false))
            .thenReturn(false)
        Util.assembleBlock(task, info, 10, false)

        verify(info).addBlock(capture.capture())
        val infoList = capture.allValues
        assertThat(infoList.size).isOne()
        val blockInfo = infoList[0]
        assertThat(blockInfo.startOffset).isZero()
        assertThat(blockInfo.currentOffset).isZero()
        assertThat(blockInfo.contentLength).isEqualTo(10L)
    }

    @Test
    fun assembleBlock_multiBlock() {
        mockOkDownload()
        val task: DownloadTask = mock()
        val info: BreakpointInfo = mock()
        val capture = argumentCaptor<BlockInfo>()

        whenever(OkDownload.with().downloadStrategy.isUseMultiBlock(false))
            .thenReturn(true)
        whenever(OkDownload.with().downloadStrategy.determineBlockCount(task, 10))
            .thenReturn(3)
        Util.assembleBlock(task, info, 10, false)

        // Since "Fix download on targetSdk 29" assembleBlock always uses a single block.
        verify(info).addBlock(capture.capture())
        val blockInfo = capture.firstValue
        assertThat(blockInfo.startOffset).isZero()
        assertThat(blockInfo.currentOffset).isZero()
        assertThat(blockInfo.contentLength).isEqualTo(10L)
    }

    @Test
    fun parseContentLength() {
        assertThat(Util.parseContentLength(null)).isEqualTo(CHUNKED_CONTENT_LENGTH)
        assertThat(Util.parseContentLength("123")).isEqualTo(123L)

        assertThat(Util.parseContentLength("-")).isEqualTo(CHUNKED_CONTENT_LENGTH)
    }

    @Test
    fun parseContentLengthFromContentRange() {
        val length801ContentRange = "bytes 200-1000/67589"
        assertThat(Util.parseContentLengthFromContentRange(length801ContentRange)).isEqualTo(801)

        assertThat(Util.parseContentLengthFromContentRange(null)).isEqualTo(CHUNKED_CONTENT_LENGTH)
        assertThat(Util.parseContentLengthFromContentRange("")).isEqualTo(CHUNKED_CONTENT_LENGTH)
        assertThat(Util.parseContentLengthFromContentRange("invalid"))
            .isEqualTo(CHUNKED_CONTENT_LENGTH)
    }

    @Suppress("DEPRECATION")
    @Test
    fun isNetworkNotOnWifiType() {
        assertThat(Util.isNetworkNotOnWifiType(null)).isTrue()

        val manager: ConnectivityManager = mock()
        whenever(manager.activeNetworkInfo).thenReturn(null)
        assertThat(Util.isNetworkNotOnWifiType(manager)).isTrue()

        val info: NetworkInfo = mock()
        whenever(manager.activeNetworkInfo).thenReturn(info)

        whenever(info.type).thenReturn(ConnectivityManager.TYPE_MOBILE)
        assertThat(Util.isNetworkNotOnWifiType(manager)).isTrue()

        whenever(info.type).thenReturn(ConnectivityManager.TYPE_WIFI)
        assertThat(Util.isNetworkNotOnWifiType(manager)).isFalse()
    }

    @Suppress("DEPRECATION")
    @Test
    fun isNetworkAvailable() {
        assertThat(Util.isNetworkAvailable(null)).isTrue()

        val manager: ConnectivityManager = mock()
        whenever(manager.activeNetworkInfo).thenReturn(null)
        assertThat(Util.isNetworkAvailable(manager)).isFalse()

        val info: NetworkInfo = mock()
        whenever(manager.activeNetworkInfo).thenReturn(info)

        whenever(info.isConnected).thenReturn(false)
        assertThat(Util.isNetworkAvailable(manager)).isFalse()

        whenever(info.isConnected).thenReturn(true)
        assertThat(Util.isNetworkAvailable(manager)).isTrue()
    }

    @Test
    fun getFilenameFromContentUri() {
        mockOkDownload()

        val contentUri: Uri = mock()
        val resolver: ContentResolver = mock()
        val okDownload = OkDownload.with()
        val context: Context = mock()
        whenever(okDownload.context).thenReturn(context)
        whenever(context.contentResolver).thenReturn(resolver)

        // null cursor
        whenever(resolver.query(contentUri, null, null, null, null)).thenReturn(null)
        assertThat(Util.getFilenameFromContentUri(contentUri)).isNull()

        // valid cursor
        val cursor: Cursor = mock()
        whenever(resolver.query(contentUri, null, null, null, null)).thenReturn(cursor)
        whenever(cursor.getString(any())).thenReturn("filename")
        assertThat(Util.getFilenameFromContentUri(contentUri)).isEqualTo("filename")
    }

    @Test
    fun getSizeFromContentUri() {
        mockOkDownload()

        val contentUri: Uri = mock()
        val resolver: ContentResolver = mock()
        val okDownload = OkDownload.with()
        val context: Context = mock()
        whenever(okDownload.context).thenReturn(context)
        whenever(context.contentResolver).thenReturn(resolver)

        // null cursor
        whenever(resolver.query(contentUri, null, null, null, null)).thenReturn(null)
        assertThat(Util.getSizeFromContentUri(contentUri)).isZero()

        // valid cursor
        val cursor: Cursor = mock()
        whenever(resolver.query(contentUri, null, null, null, null)).thenReturn(cursor)
        whenever(cursor.getLong(any())).thenReturn(1L)
        assertThat(Util.getSizeFromContentUri(contentUri)).isOne()
        verify(cursor).close()
    }

    @Test
    fun addUserRequestHeaderField() {
        val userHeaderMap = HashMap<String, List<String>>()
        userHeaderMap["header1"] = arrayListOf("header1-value1", "header1-value2")
        userHeaderMap["header2"] = arrayListOf("header2-value")

        val connection: DownloadConnection = mock()

        Util.addUserRequestHeaderField(userHeaderMap, connection)

        val nameCaptor = argumentCaptor<String>()
        val valueCaptor = argumentCaptor<String>()

        verify(connection, times(3))
            .addHeader(nameCaptor.capture(), valueCaptor.capture())

        assertThat(nameCaptor.allValues)
            .containsExactlyInAnyOrder("header1", "header1", "header2")
        assertThat(valueCaptor.allValues)
            .containsExactlyInAnyOrder("header1-value1", "header1-value2", "header2-value")
    }

    @Test
    fun inspectUserHeader() {
        val userHeaderMap = HashMap<String, List<String>>()
        userHeaderMap["header1"] = ArrayList()
        userHeaderMap["header2"] = ArrayList()

        Util.inspectUserHeader(userHeaderMap)

        userHeaderMap[RANGE] = ArrayList()
        var thrown = assertThrows(IOException::class.java) {
            Util.inspectUserHeader(userHeaderMap)
        }
        assertThat(thrown.message).contains("$IF_MATCH and $RANGE only can be handle by internal!")
        userHeaderMap.remove(RANGE)

        // With the former ExpectedException rule this part never ran, it is asserted on its own now.
        userHeaderMap[IF_MATCH] = ArrayList()
        thrown = assertThrows(IOException::class.java) {
            Util.inspectUserHeader(userHeaderMap)
        }
        assertThat(thrown.message).contains("$IF_MATCH and $RANGE only can be handle by internal!")
    }

    @Test
    fun addDefaultUserAgent() {
        val connection: DownloadConnection = mock()

        Util.addDefaultUserAgent(connection)

        val keyCaptor = argumentCaptor<String>()
        val valueCaptor = argumentCaptor<String>()

        verify(connection).addHeader(keyCaptor.capture(), valueCaptor.capture())

        assertThat(keyCaptor.firstValue).isEqualTo(USER_AGENT)
        assertThat(valueCaptor.firstValue).isEqualTo("OkDownload/" + BuildConfig.VERSION_NAME)
    }
}
