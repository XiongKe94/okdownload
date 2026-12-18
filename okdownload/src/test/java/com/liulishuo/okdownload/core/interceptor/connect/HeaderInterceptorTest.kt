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


package com.liulishuo.okdownload.core.interceptor.connect

import com.liulishuo.okdownload.BuildConfig
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.TestUtils.mockDownloadChain
import com.liulishuo.okdownload.TestUtils.mockOkDownload
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.Util.CHUNKED_CONTENT_LENGTH
import com.liulishuo.okdownload.core.Util.CONTENT_LENGTH
import com.liulishuo.okdownload.core.Util.CONTENT_RANGE
import com.liulishuo.okdownload.core.Util.IF_MATCH
import com.liulishuo.okdownload.core.Util.RANGE
import com.liulishuo.okdownload.core.Util.USER_AGENT
import com.liulishuo.okdownload.core.breakpoint.BlockInfo
import com.liulishuo.okdownload.core.connection.DownloadConnection
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class HeaderInterceptorTest {

    private lateinit var interceptor: HeaderInterceptor

    companion object {
        @BeforeClass
        @JvmStatic
        fun setupClass() {
            mockOkDownload()
            Util.logger = mock()
        }
    }

    @Before
    fun setup() {
        interceptor = HeaderInterceptor()
    }

    @Test
    fun interceptConnect_range() {
        val chain = mockDownloadChain()
        var connection = chain.getConnectionOrCreate()
        val info = chain.info

        whenever(info.blockCount).thenReturn(3)

        whenever(info.getBlock(0)).thenReturn(BlockInfo(0, 10, 0))

        interceptor.interceptConnect(chain)

        var nameCaptor = argumentCaptor<String>()
        var valueCaptor = argumentCaptor<String>()

        verify(connection, times(2)).addHeader(nameCaptor.capture(), valueCaptor.capture())

        assertThat(nameCaptor.allValues).containsExactlyInAnyOrder(RANGE, USER_AGENT)
        assertThat(valueCaptor.allValues)
            .containsExactlyInAnyOrder("bytes=0-9", "OkDownload/" + BuildConfig.VERSION_NAME)

        whenever(chain.blockIndex).thenReturn(1)
        whenever(info.getBlock(1)).thenReturn(BlockInfo(10, 10, 0))
        // new one.
        connection = mock()
        whenever(chain.getConnectionOrCreate()).thenReturn(connection)

        interceptor.interceptConnect(chain)

        nameCaptor = argumentCaptor()
        valueCaptor = argumentCaptor()
        verify(connection, times(2)).addHeader(nameCaptor.capture(), valueCaptor.capture())

        assertThat(nameCaptor.allValues).containsExactlyInAnyOrder(RANGE, USER_AGENT)
        assertThat(valueCaptor.allValues)
            .containsExactlyInAnyOrder("bytes=10-19", "OkDownload/" + BuildConfig.VERSION_NAME)

        whenever(chain.blockIndex).thenReturn(2)
        whenever(info.getBlock(2)).thenReturn(BlockInfo(20, 10, 0))
        // new one.
        connection = mock<DownloadConnection>()
        whenever(chain.getConnectionOrCreate()).thenReturn(connection)

        interceptor.interceptConnect(chain)

        nameCaptor = argumentCaptor()
        valueCaptor = argumentCaptor()
        verify(connection, times(2)).addHeader(nameCaptor.capture(), valueCaptor.capture())

        assertThat(nameCaptor.allValues).containsExactlyInAnyOrder(RANGE, USER_AGENT)
        assertThat(valueCaptor.allValues)
            .containsExactlyInAnyOrder("bytes=20-29", "OkDownload/" + BuildConfig.VERSION_NAME)
    }

    @Test
    fun interceptConnect() {
        val customHeader = HashMap<String, List<String>>()
        customHeader["header1"] = arrayListOf("header1-value1", "header1-value2")
        customHeader["header2"] = arrayListOf("header2-value")

        val chain = mockDownloadChain()
        // resuming (currentOffset > 0), so If-Match is sent.
        whenever(chain.info.getBlock(0))
            .thenReturn(BlockInfo(0, 10, 5))
        val connection = chain.getConnectionOrCreate()
        val connected = chain.processConnect()
        val info = chain.info

        val task = chain.task
        whenever(task.headerMapFields).thenReturn(customHeader)
        whenever(info.etag).thenReturn("etag1")

        interceptor.interceptConnect(chain)

        val nameCaptor = argumentCaptor<String>()
        val valueCaptor = argumentCaptor<String>()

        verify(connection, times(6))
            .addHeader(nameCaptor.capture(), valueCaptor.capture())

        assertThat(nameCaptor.allValues)
            .containsExactlyInAnyOrder(
                "header1", "header1", "header2", RANGE, IF_MATCH,
                USER_AGENT
            )
        assertThat(valueCaptor.allValues)
            .containsExactlyInAnyOrder(
                "header1-value1", "header1-value2", "header2-value",
                "bytes=5-9", "etag1", "OkDownload/" + BuildConfig.VERSION_NAME
            )

        verify(OkDownload.with().downloadStrategy)
            .resumeAvailableResponseCheck(eq(connected), eq(0), eq(info))
        verify(
            OkDownload.with().downloadStrategy
                .resumeAvailableResponseCheck(connected, 0, info)
        ).inspect()

        val contentLengthCaptor = argumentCaptor<Long>()
        verify(chain).responseContentLength = contentLengthCaptor.capture()
        assertThat(contentLengthCaptor.firstValue).isEqualTo(CHUNKED_CONTENT_LENGTH)

        whenever(connected.getResponseHeaderField(CONTENT_LENGTH)).thenReturn("10")
        interceptor.interceptConnect(chain)
        verify(chain, times(2)).responseContentLength = contentLengthCaptor.capture()
        assertThat(contentLengthCaptor.allValues).containsOnly(-1L, 10L)

        whenever(connected.getResponseHeaderField(CONTENT_LENGTH)).thenReturn(null)
        whenever(connected.getResponseHeaderField(CONTENT_RANGE)).thenReturn("bytes 2-5/333")
        interceptor.interceptConnect(chain)
        verify(chain, times(3)).responseContentLength = contentLengthCaptor.capture()
        assertThat(contentLengthCaptor.allValues).containsOnly(-1L, 10L, 4L)
    }

    @Test
    fun interceptConnect_userProvideUserAgent() {
        val customHeader = HashMap<String, List<String>>()
        customHeader[USER_AGENT] = arrayListOf("header1-value1", "header1-value2")
        customHeader["header2"] = arrayListOf("header2-value")

        val chain = mockDownloadChain()
        whenever(chain.info.getBlock(0))
            .thenReturn(BlockInfo(0, 10, 0))
        val connection = chain.getConnectionOrCreate()
        chain.processConnect()

        val task = chain.task
        whenever(task.headerMapFields).thenReturn(customHeader)

        interceptor.interceptConnect(chain)

        val nameCaptor = argumentCaptor<String>()
        val valueCaptor = argumentCaptor<String>()

        verify(connection, times(4))
            .addHeader(nameCaptor.capture(), valueCaptor.capture())

        assertThat(nameCaptor.allValues)
            .containsExactlyInAnyOrder(USER_AGENT, USER_AGENT, RANGE, "header2")
        assertThat(valueCaptor.allValues)
            .containsExactlyInAnyOrder(
                "header1-value1", "header1-value2", "header2-value",
                "bytes=0-9"
            )
    }

    @Test
    fun interceptConnect_chunkResourceRange() {
        val chain = mockDownloadChain()
        val connection = chain.getConnectionOrCreate()
        val info = chain.info

        whenever(info.isChunked).thenReturn(true)
        whenever(info.blockCount).thenReturn(1)
        whenever(info.getBlock(0)).thenReturn(BlockInfo(0, CHUNKED_CONTENT_LENGTH))

        interceptor.interceptConnect(chain)

        val nameCaptor = argumentCaptor<String>()
        val valueCaptor = argumentCaptor<String>()
        verify(connection, times(2)).addHeader(nameCaptor.capture(), valueCaptor.capture())

        assertThat(nameCaptor.allValues).containsExactlyInAnyOrder(RANGE, USER_AGENT)
        assertThat(valueCaptor.allValues)
            .containsExactlyInAnyOrder("bytes=0-", "OkDownload/" + BuildConfig.VERSION_NAME)
    }

    @Test
    fun interceptConnect_noIfMatchWhenNotResuming() {
        val chain = mockDownloadChain()
        val connection = chain.getConnectionOrCreate()
        val info = chain.info
        whenever(info.getBlock(0)).thenReturn(BlockInfo(0, 10, 0))
        whenever(info.etag).thenReturn("etag1")

        interceptor.interceptConnect(chain)

        val nameCaptor = argumentCaptor<String>()
        val valueCaptor = argumentCaptor<String>()
        verify(connection, times(2)).addHeader(nameCaptor.capture(), valueCaptor.capture())
        assertThat(nameCaptor.allValues).containsExactlyInAnyOrder(RANGE, USER_AGENT)
        assertThat(valueCaptor.allValues)
            .containsExactlyInAnyOrder("bytes=0-9", "OkDownload/" + BuildConfig.VERSION_NAME)
    }
}
