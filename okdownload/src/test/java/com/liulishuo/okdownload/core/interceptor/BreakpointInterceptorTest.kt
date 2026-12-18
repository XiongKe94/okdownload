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


package com.liulishuo.okdownload.core.interceptor

import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.TestUtils.mockDownloadChain
import com.liulishuo.okdownload.TestUtils.mockOkDownload
import com.liulishuo.okdownload.core.Util.CHUNKED_CONTENT_LENGTH
import com.liulishuo.okdownload.core.Util.CONTENT_LENGTH
import com.liulishuo.okdownload.core.Util.CONTENT_RANGE
import com.liulishuo.okdownload.core.breakpoint.BlockInfo
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.breakpoint.DownloadStore
import com.liulishuo.okdownload.core.cause.ResumeFailedCause.CONTENT_LENGTH_CHANGED
import com.liulishuo.okdownload.core.connection.DownloadConnection
import com.liulishuo.okdownload.core.download.DownloadCache
import com.liulishuo.okdownload.core.download.DownloadChain
import com.liulishuo.okdownload.core.exception.RetryException
import com.liulishuo.okdownload.core.file.MultiPointOutputStream
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.File

class BreakpointInterceptorTest {

    private lateinit var interceptor: BreakpointInterceptor

    @Mock
    private lateinit var info: BreakpointInfo

    @Mock
    private lateinit var store: DownloadStore

    @Mock
    private lateinit var connected: DownloadConnection.Connected

    @Mock
    private lateinit var cache: DownloadCache

    @Mock
    private lateinit var blockInfo: BlockInfo

    @Mock
    private lateinit var task: DownloadTask

    private lateinit var chain: DownloadChain

    private val existPath = "./exist-path"

    companion object {
        @BeforeClass
        @JvmStatic
        fun setupClass() {
            mockOkDownload()
        }
    }

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        chain = mockDownloadChain()
        whenever(chain.downloadStore).thenReturn(store)
        whenever(store.update(info)).thenReturn(true)
        whenever(chain.task).thenReturn(task)

        interceptor = spy(BreakpointInterceptor())
        File(existPath).createNewFile()
    }

    @After
    fun tearDown() {
        File(existPath).delete()
    }

    @Test
    fun interceptConnect_process() {
        whenever(store.update(any())).thenReturn(true)

        interceptor.interceptConnect(chain)

        verify(store).update(chain.info)
        verify(chain).processConnect()
    }

    @Test
    fun interceptFetch_finish() {
        val blockInfo2 = BlockInfo(10, 20, 0)

        whenever(chain.responseContentLength).thenReturn(10L)
        whenever(chain.info).thenReturn(info)
        whenever(chain.outputStream).thenReturn(mock<MultiPointOutputStream>())
        whenever(chain.blockIndex).thenReturn(1)
        whenever(info.getBlock(1)).thenReturn(blockInfo2)
        whenever(info.blockCount).thenReturn(2)
        whenever(chain.loopFetch()).thenReturn(1L, 1L, 2L, 1L, 5L, -1L)

        val contentLength = interceptor.interceptFetch(chain)
        verify(chain, times(6)).loopFetch()
        verify(chain).flushNoCallbackIncreaseBytes()

        assertThat(contentLength).isEqualTo(10L)
    }

    @Test
    fun interceptFetch_chunked() {
        val blockInfo = BlockInfo(0, 0, 0)

        whenever(chain.responseContentLength).thenReturn(CHUNKED_CONTENT_LENGTH)
        whenever(chain.info).thenReturn(info)
        whenever(chain.outputStream).thenReturn(mock<MultiPointOutputStream>())
        whenever(info.getBlock(any())).thenReturn(blockInfo)
        whenever(chain.loopFetch()).thenReturn(1L, 1L, 2L, 1L, 5L, -1L)

        val contentLength = interceptor.interceptFetch(chain)
        verify(chain, times(6)).loopFetch()

        assertThat(contentLength).isEqualTo(10L)
    }

    @Test
    fun getRangeRightFromContentRange() {
        assertThat(BreakpointInterceptor.getRangeRightFromContentRange("bytes 1-111/222"))
            .isEqualTo(111L)

        assertThat(BreakpointInterceptor.getRangeRightFromContentRange("bytes 1 -111/222"))
            .isEqualTo(111L)

        assertThat(BreakpointInterceptor.getRangeRightFromContentRange("bytes 1 - 111/222"))
            .isEqualTo(111L)

        assertThat(BreakpointInterceptor.getRangeRightFromContentRange("bytes 1 - 111 /222"))
            .isEqualTo(111L)

        assertThat(BreakpointInterceptor.getRangeRightFromContentRange("bytes 1 - 111 / 222"))
            .isEqualTo(111L)
    }

    @Test
    fun getExactContentLength_contentRange() {
        whenever(connected.getResponseHeaderField(CONTENT_RANGE)).thenReturn("bytes 0-111/222")
        assertThat(interceptor.getExactContentLengthRangeFrom0(connected)).isEqualTo(112L)
    }

    @Test
    fun getExactContentLength_contentLength() {
        whenever(connected.getResponseHeaderField(CONTENT_LENGTH)).thenReturn("123")
        assertThat(interceptor.getExactContentLengthRangeFrom0(connected)).isEqualTo(123L)
    }

    @Test
    fun interceptConnect_singleBlockCheck() {
        mockOkDownload()

        whenever(chain.processConnect()).thenReturn(connected)
        whenever(chain.info).thenReturn(info)
        whenever(chain.cache).thenReturn(cache)
        whenever(info.getBlock(0)).thenReturn(blockInfo)
        whenever(info.blockCount).thenReturn(1)
        whenever(info.isChunked).thenReturn(false)

        whenever(info.totalLength).thenReturn(1L)
        doReturn(2L).whenever(interceptor).getExactContentLengthRangeFrom0(connected)

        interceptor.interceptConnect(chain)

        val captor = argumentCaptor<BlockInfo>()

        verify(info).addBlock(captor.capture())
        verify(info).resetBlockInfos()

        val addBlockInfo = captor.firstValue
        assertThat(addBlockInfo.rangeLeft).isZero()
        assertThat(addBlockInfo.contentLength).isEqualTo(2L)
        val listener = OkDownload.with().callbackDispatcher.dispatch()
        verify(listener).downloadFromBeginning(eq(task), eq(info), eq(CONTENT_LENGTH_CHANGED))
    }

    @Test(expected = RetryException::class)
    fun interceptConnect_singleBlockCheck_fromBreakpoint() {
        whenever(chain.processConnect()).thenReturn(connected)
        whenever(chain.info).thenReturn(info)
        whenever(chain.cache).thenReturn(cache)
        whenever(info.getBlock(0)).thenReturn(blockInfo)
        whenever(info.blockCount).thenReturn(1)
        whenever(info.isChunked).thenReturn(false)

        whenever(info.totalLength).thenReturn(1L)
        doReturn(2L).whenever(interceptor).getExactContentLengthRangeFrom0(connected)

        whenever(blockInfo.rangeLeft).thenReturn(1L)

        interceptor.interceptConnect(chain)
    }

    @Test
    fun interceptConnect_singleBlockCheck_expect() {
        whenever(chain.processConnect()).thenReturn(connected)
        whenever(chain.info).thenReturn(info)
        whenever(chain.cache).thenReturn(cache)
        whenever(info.blockCount).thenReturn(1)
        whenever(info.isChunked).thenReturn(false)
        whenever(info.getBlock(0)).thenReturn(blockInfo)

        whenever(info.totalLength).thenReturn(2L)
        doReturn(2L).whenever(interceptor).getExactContentLengthRangeFrom0(connected)

        interceptor.interceptConnect(chain)

        verify(info, never()).resetBlockInfos()
        verify(info, never()).addBlock(any())
    }

    @Test
    fun interceptConnect_notSingleBlockOrChunked() {
        whenever(chain.processConnect()).thenReturn(connected)
        whenever(chain.info).thenReturn(info)
        whenever(chain.cache).thenReturn(cache)

        // not single block
        whenever(info.blockCount).thenReturn(2)
        whenever(info.isChunked).thenReturn(false)
        interceptor.interceptConnect(chain)
        verify(info, never()).resetBlockInfos()
        verify(info, never()).addBlock(any())

        // chunked
        whenever(info.blockCount).thenReturn(1)
        whenever(info.isChunked).thenReturn(true)
        interceptor.interceptConnect(chain)
        verify(info, never()).resetBlockInfos()
        verify(info, never()).addBlock(any())
    }
}
