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

import com.liulishuo.okdownload.DownloadListener
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.TestUtils.mockOkDownload
import com.liulishuo.okdownload.core.Util.ACCEPT_RANGES
import com.liulishuo.okdownload.core.Util.CHUNKED_CONTENT_LENGTH
import com.liulishuo.okdownload.core.Util.CONTENT_DISPOSITION
import com.liulishuo.okdownload.core.Util.CONTENT_LENGTH
import com.liulishuo.okdownload.core.Util.CONTENT_RANGE
import com.liulishuo.okdownload.core.Util.ETAG
import com.liulishuo.okdownload.core.Util.IF_MATCH
import com.liulishuo.okdownload.core.Util.METHOD_HEAD
import com.liulishuo.okdownload.core.Util.RANGE
import com.liulishuo.okdownload.core.Util.TRANSFER_ENCODING
import com.liulishuo.okdownload.core.Util.VALUE_CHUNKED
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.connection.DownloadConnection
import com.liulishuo.okdownload.core.exception.DownloadSecurityException
import org.assertj.core.api.Assertions.assertThat
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.net.HttpURLConnection

class ConnectTrialTest {

    private lateinit var connectTrial: ConnectTrial

    @Mock
    private lateinit var task: DownloadTask

    @Mock
    private lateinit var info: BreakpointInfo

    @Mock
    private lateinit var connection: DownloadConnection

    @Mock
    private lateinit var connected: DownloadConnection.Connected

    private val etag = "etag"
    private val url = "https://jacksgong.com"

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)

        connectTrial = spy(ConnectTrial(task, info))

        setupConnection()
        whenever(connection.execute()).thenReturn(connected)
        whenever(task.url).thenReturn(url)
        whenever(info.url).thenReturn(url)
        whenever(info.etag).thenReturn(etag)
    }

    private fun setupConnection() {
        mockOkDownload()
        val factory = OkDownload.with().connectionFactory
        whenever(factory.create(url)).thenReturn(connection)
    }

    @Test
    fun executeTrial() {
        val redirectLocation = "http://location"
        whenever(connected.redirectLocation).thenReturn(redirectLocation)

        connectTrial.executeTrial()

        val downloadStrategy = OkDownload.with().downloadStrategy
        verify(downloadStrategy).inspectNetworkOnWifi(eq(task))
        verify(downloadStrategy).inspectNetworkAvailable()
        verify(connection).addHeader(eq(IF_MATCH), eq(etag))
        verify(connection).addHeader(eq(RANGE), eq("bytes=0-0"))

        verify(task).redirectLocation = redirectLocation
        verify(connection).execute()
        verify(connection).release()
    }

    @Test
    fun executeTrial_userHeader() {
        val userHeader = HashMap<String, List<String>>()
        userHeader["header1"] = arrayListOf("header1-value1", "header1-value2")
        userHeader["header2"] = arrayListOf("header2-value")
        whenever(task.headerMapFields).thenReturn(userHeader)

        connectTrial.executeTrial()

        verify(connection).addHeader(eq("header1"), eq("header1-value1"))
        verify(connection).addHeader(eq("header1"), eq("header1-value2"))
        verify(connection).addHeader(eq("header2"), eq("header2-value"))
    }

    @Test
    fun executeTrial_needTrialHeadMethod() {
        doReturn(true).whenever(connectTrial)
            .isNeedTrialHeadMethodForInstanceLength(any(), eq(connected))
        connectTrial.executeTrial()

        verify(connectTrial).isNeedTrialHeadMethodForInstanceLength(any(), eq(connected))
        verify(connectTrial).trialHeadMethodForInstanceLength()
    }

    @Test
    fun executeTrial_noNeedTrialHeadMethod() {
        doReturn(false).whenever(connectTrial)
            .isNeedTrialHeadMethodForInstanceLength(any(), eq(connected))
        connectTrial.executeTrial()

        verify(connectTrial).isNeedTrialHeadMethodForInstanceLength(any(), eq(connected))
        verify(connectTrial, never()).trialHeadMethodForInstanceLength()
    }

    @Test
    fun getInstanceLength() {
        whenever(connected.getResponseHeaderField(CONTENT_RANGE))
            .thenReturn("bytes 21010-47021/47022")
//        whenever(connected.getResponseHeaderField(CONTENT_LENGTH))
//            .thenReturn("100")
        connectTrial.executeTrial()
        assertThat(connectTrial.instanceLength).isEqualTo(47022L)
        assertThat(connectTrial.isChunked).isFalse()

        whenever(connected.getResponseHeaderField(CONTENT_RANGE))
            .thenReturn(null)
//        connectTrial.executeTrial()
//        assertThat(connectTrial.instanceLength).isEqualTo(100L)
//        assertThat(connectTrial.isChunked).isFalse()

//        whenever(connected.getResponseHeaderField(CONTENT_LENGTH))
//            .thenReturn(null)
        connectTrial.executeTrial()
        assertThat(connectTrial.instanceLength).isEqualTo(CHUNKED_CONTENT_LENGTH)
        assertThat(connectTrial.isChunked).isTrue()
    }

    @Test
    fun isAcceptRange() {
        whenever(connected.getResponseCode()).thenReturn(HttpURLConnection.HTTP_PARTIAL)
        connectTrial.executeTrial()
        assertThat(connectTrial.isAcceptRange).isTrue()

        whenever(connected.getResponseCode()).thenReturn(0)
        connectTrial.executeTrial()
        assertThat(connectTrial.isAcceptRange).isFalse()

        whenever(connected.getResponseHeaderField(ACCEPT_RANGES)).thenReturn("bytes")
        connectTrial.executeTrial()
        assertThat(connectTrial.isAcceptRange).isTrue()
    }

    @Test
    fun isEtagOverdue() {
        whenever(connected.getResponseHeaderField(ETAG)).thenReturn(etag)
        connectTrial.executeTrial()
        assertThat(connectTrial.isEtagOverdue).isFalse()

        whenever(connected.getResponseHeaderField(ETAG)).thenReturn("newEtag")
        connectTrial.executeTrial()
        assertThat(connectTrial.isEtagOverdue).isTrue()
        assertThat(connectTrial.responseEtag).isEqualTo("newEtag")
    }

    @Test
    fun getResponseFilename() {
        connectTrial.executeTrial()
        assertThat(connectTrial.responseFilename).isNull()

        whenever(connected.getResponseHeaderField(CONTENT_DISPOSITION))
            .thenReturn("attachment;      filename=\"hello world\"")
        connectTrial.executeTrial()
        assertThat(connectTrial.responseFilename).isEqualTo("hello world")

        whenever(connected.getResponseHeaderField(CONTENT_DISPOSITION))
            .thenReturn("attachment; filename=\"hello world\"")
        connectTrial.executeTrial()
        assertThat(connectTrial.responseFilename).isEqualTo("hello world")

        whenever(connected.getResponseHeaderField(CONTENT_DISPOSITION))
            .thenReturn("attachment; filename=genome.jpeg\nabc")
        connectTrial.executeTrial()
        assertThat(connectTrial.responseFilename).isEqualTo("genome.jpeg")

        whenever(connected.getResponseHeaderField(CONTENT_DISPOSITION))
            .thenReturn("attachment; filename=../data/data/genome.png")
        var thrown = assertThrows(DownloadSecurityException::class.java) {
            connectTrial.executeTrial()
        }
        assertThat(thrown.message).contains(
            "The filename [../data/data/genome.png] from the response is not " +
                "allowable, because it contains '../', which can raise the directory traversal " +
                "vulnerability"
        )

        // With the former ExpectedException rule this part never ran, it is asserted on its own now.
        whenever(connected.getResponseHeaderField(CONTENT_DISPOSITION))
            .thenReturn("attachment; filename=a/b/../abc")
        thrown = assertThrows(DownloadSecurityException::class.java) {
            connectTrial.executeTrial()
        }
        assertThat(thrown.message).contains(
            "The filename [a/b/../abc] from the response is not " +
                "allowable, because it contains '../', which can raise the directory traversal " +
                "vulnerability"
        )
    }

    @Test
    fun getResponseCode() {
        whenever(connected.getResponseCode()).thenReturn(1)
        connectTrial.executeTrial()
        assertThat(connectTrial.responseCode).isEqualTo(1)
    }

    @Test
    fun isNeedTrialHeadMethodForInstanceLength_oldOneIsValid_false() {
        assertThat(connectTrial.isNeedTrialHeadMethodForInstanceLength(1, connected)).isFalse()
    }

    @Test
    fun isNeedTrialHeadMethodForInstanceLength_contentRangeValid_false() {
        whenever(connected.getResponseHeaderField(CONTENT_RANGE)).thenReturn("has value")
        assertThat(
            connectTrial
                .isNeedTrialHeadMethodForInstanceLength(CHUNKED_CONTENT_LENGTH, connected)
        ).isFalse()
    }

    @Test
    fun isNeedTrialHeadMethodForInstanceLength_chunked_false() {
        whenever(connected.getResponseHeaderField(TRANSFER_ENCODING)).thenReturn(VALUE_CHUNKED)
        assertThat(
            connectTrial
                .isNeedTrialHeadMethodForInstanceLength(CHUNKED_CONTENT_LENGTH, connected)
        ).isFalse()
    }

    @Test
    fun isNeedTrialHeadMethodForInstanceLength_contentLengthNotResponse_false() {
        whenever(connected.getResponseHeaderField(CONTENT_LENGTH)).thenReturn(null)
        assertThat(
            connectTrial
                .isNeedTrialHeadMethodForInstanceLength(CHUNKED_CONTENT_LENGTH, connected)
        ).isFalse()
    }

    @Test
    fun isNeedTrialHeadMethodForInstanceLength_true() {
        whenever(connected.getResponseHeaderField(CONTENT_RANGE)).thenReturn(null)
        whenever(connected.getResponseHeaderField(TRANSFER_ENCODING)).thenReturn("not chunked")
        whenever(connected.getResponseHeaderField(CONTENT_LENGTH)).thenReturn("1")
        assertThat(
            connectTrial
                .isNeedTrialHeadMethodForInstanceLength(CHUNKED_CONTENT_LENGTH, connected)
        ).isTrue()
    }

    @Test
    fun trialHeadMethodForInstanceLength() {
        val factory = OkDownload.with().connectionFactory
        val connection: DownloadConnection = mock()
        whenever(factory.create(any())).thenReturn(connection)

        val connected: DownloadConnection.Connected = mock()
        whenever(connection.execute()).thenReturn(connected)

        whenever(connected.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK)
        whenever(connected.getResponseHeaderField(CONTENT_LENGTH)).thenReturn("10")

        val callbackDispatcher = OkDownload.with().callbackDispatcher
        val listener: DownloadListener = mock()
        whenever(callbackDispatcher.dispatch()).thenReturn(listener)

        connectTrial.trialHeadMethodForInstanceLength()

        verify(connection).setRequestMethod(eq(METHOD_HEAD))
        verify(listener).connectTrialStart(eq(task), any())
        verify(listener).connectTrialEnd(eq(task), any(), any())
        assertThat(connectTrial.instanceLength).isEqualTo(10L)
    }

    @Test
    fun trialHeadMethodForInstanceLength_non2xx_ignoreContentLength() {
        val factory = OkDownload.with().connectionFactory
        val connection: DownloadConnection = mock()
        whenever(factory.create(any())).thenReturn(connection)
        val connected: DownloadConnection.Connected = mock()
        whenever(connection.execute()).thenReturn(connected)
        whenever(connected.getResponseCode()).thenReturn(HttpURLConnection.HTTP_BAD_METHOD)
        // the length of the error body
        whenever(connected.getResponseHeaderField(CONTENT_LENGTH)).thenReturn("10")

        connectTrial.trialHeadMethodForInstanceLength()

        assertThat(connectTrial.instanceLength).isNotEqualTo(10L)
        verify(connection).release()
    }

    @Test
    fun executeTrial_200WithoutContentRange_useContentLength() {
        whenever(connected.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK)
        whenever(connected.getResponseHeaderField(CONTENT_RANGE)).thenReturn(null)
        whenever(connected.getResponseHeaderField(CONTENT_LENGTH)).thenReturn("100")

        connectTrial.executeTrial()

        assertThat(connectTrial.instanceLength).isEqualTo(100L)
        assertThat(connectTrial.isChunked).isFalse()
        verify(connectTrial, never()).trialHeadMethodForInstanceLength()
    }

    @Test
    fun executeTrial_200Chunked_stayChunked() {
        whenever(connected.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK)
        whenever(connected.getResponseHeaderField(TRANSFER_ENCODING)).thenReturn(VALUE_CHUNKED)

        connectTrial.executeTrial()

        assertThat(connectTrial.isChunked).isTrue()
        verify(connectTrial, never()).trialHeadMethodForInstanceLength()
    }

    @Test
    fun trialHeadMethodForInstanceLength_userHeader() {
        val userHeader = HashMap<String, List<String>>()
        userHeader["header1"] = arrayListOf("header1-value1", "header1-value2")
        userHeader["header2"] = arrayListOf("header2-value")
        whenever(task.headerMapFields).thenReturn(userHeader)

        connectTrial.trialHeadMethodForInstanceLength()

        verify(connection).addHeader(eq("header1"), eq("header1-value1"))
        verify(connection).addHeader(eq("header1"), eq("header1-value2"))
        verify(connection).addHeader(eq("header2"), eq("header2-value"))
    }
}
