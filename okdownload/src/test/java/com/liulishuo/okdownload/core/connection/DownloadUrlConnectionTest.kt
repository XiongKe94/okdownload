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


package com.liulishuo.okdownload.core.connection

import com.liulishuo.okdownload.RedirectUtil
import org.assertj.core.api.Assertions.assertThat
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.ProtocolException
import java.net.Proxy
import java.net.URL
import java.net.URLConnection

class DownloadUrlConnectionTest {
    @Mock
    private lateinit var proxy: Proxy

    @Mock
    private lateinit var urlConnection: URLConnection

    @Mock
    private lateinit var url: URL

    @Mock
    private lateinit var headerFields: Map<String, List<String>>

    @Mock
    private lateinit var inputStream: InputStream

    private lateinit var redirectHandler: DownloadUrlConnection.RedirectHandler

    private lateinit var downloadUrlConnection: DownloadUrlConnection

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        whenever(url.openConnection()).thenReturn(urlConnection)
        whenever(url.openConnection(proxy)).thenReturn(urlConnection)

        redirectHandler = spy(DownloadUrlConnection.RedirectHandler())
        downloadUrlConnection = spy(DownloadUrlConnection(urlConnection, redirectHandler))
    }

    @Test
    fun construct_noConfiguration_noAssigned() {
        val factory = DownloadUrlConnection.Factory()

        factory.create("https://jacksgong.com")

        verify(urlConnection, never()).connectTimeout = any()
        verify(urlConnection, never()).readTimeout = any()
    }

    @Test
    fun construct_validConfiguration_Assigned() {
        val factory = DownloadUrlConnection.Factory(
            DownloadUrlConnection.Configuration()
                .proxy(proxy)
                .connectTimeout(123)
                .readTimeout(456)
        )

        factory.create(url)

        verify(url).openConnection(proxy)
        verify(urlConnection).connectTimeout = 123
        verify(urlConnection).readTimeout = 456
    }

    @Test
    fun addHeader() {
        downloadUrlConnection.addHeader("name1", "value1")
        verify(urlConnection).addRequestProperty(eq("name1"), eq("value1"))
    }

    @Test
    fun execute() {
        doNothing().whenever(redirectHandler).handleRedirect(
            any(),
            any(),
            any()
        )
        downloadUrlConnection.execute()
        verify(urlConnection).connect()
    }

    @Test
    fun handleRedirect() {
        val handler = DownloadUrlConnection.RedirectHandler()
        val headers = HashMap<String, List<String>>()
        val redirectLocation = "http://13.png"
        whenever(downloadUrlConnection.getResponseCode()).thenReturn(302).thenReturn(206)
        whenever(downloadUrlConnection.getResponseHeaderField("Location"))
            .thenReturn(redirectLocation)
        doNothing().whenever(downloadUrlConnection).configUrlConnection()
        doNothing().whenever(urlConnection).connect()

        handler.handleRedirect(downloadUrlConnection, downloadUrlConnection, headers)

        verify(downloadUrlConnection).release()
        verify(downloadUrlConnection).configUrlConnection()
        verify(urlConnection).connect()
        assertThat(handler.redirectLocation).isEqualTo(redirectLocation)
    }

    @Test
    fun handleRedirect_error() {
        val handler = DownloadUrlConnection.RedirectHandler()
        val headers = HashMap<String, List<String>>()
        val redirectLocation = "http://13.png"
        whenever(downloadUrlConnection.getResponseCode()).thenReturn(302)
        whenever(downloadUrlConnection.getResponseHeaderField("Location"))
            .thenReturn(redirectLocation)
        doNothing().whenever(downloadUrlConnection).configUrlConnection()
        doNothing().whenever(urlConnection).connect()

        val thrown = assertThrows(ProtocolException::class.java) {
            handler.handleRedirect(downloadUrlConnection, downloadUrlConnection, headers)
        }
        assertThat(thrown.message)
            .contains("Too many redirect requests: " + (RedirectUtil.MAX_REDIRECT_TIMES + 1))
    }

    @Test
    fun getResponseCode() {
        assertThat(downloadUrlConnection.getResponseCode())
            .isEqualTo(DownloadConnection.NO_RESPONSE_CODE)
    }

    @Test
    fun getInputStream() {
        whenever(urlConnection.getInputStream()).thenReturn(inputStream)
        assertThat(downloadUrlConnection.getInputStream()).isEqualTo(inputStream)
    }

    @Test
    fun getResponseHeaderFields() {
        whenever(urlConnection.headerFields).thenReturn(headerFields)
        assertThat(downloadUrlConnection.responseHeaderFields).isEqualTo(headerFields)
    }

    @Test
    fun getResponseHeaderField() {
        whenever(urlConnection.getHeaderField("key1")).thenReturn("value1")
        assertThat(downloadUrlConnection.getResponseHeaderField("key1")).isEqualTo("value1")
    }

    @Test
    fun release() {
        whenever(urlConnection.getInputStream()).thenReturn(inputStream)
        downloadUrlConnection.release()
        verify(inputStream).close()
    }

    @Test
    fun release_runtimeException_notThrown() {
        // upstream #474: getInputStream may throw unchecked exceptions
        whenever(urlConnection.getInputStream()).thenThrow(IllegalStateException("closed"))
        downloadUrlConnection.release()
    }

    @Test
    fun release_errorResponse_closeErrorStream() {
        val httpConnection = mock<HttpURLConnection>()
        val errorStream = mock<InputStream>()
        whenever(httpConnection.getInputStream()).thenThrow(IOException("404"))
        whenever(httpConnection.errorStream).thenReturn(errorStream)

        DownloadUrlConnection(httpConnection).release()

        verify(errorStream).close()
        verify(httpConnection, never()).disconnect()
    }

    @Test
    fun release_noErrorStream_disconnect() {
        val httpConnection = mock<HttpURLConnection>()
        whenever(httpConnection.getInputStream()).thenThrow(IOException("404"))
        whenever(httpConnection.errorStream).thenReturn(null)

        DownloadUrlConnection(httpConnection).release()

        verify(httpConnection).disconnect()
    }

    @Test
    fun release_errorStreamCloseFailed_disconnect() {
        val httpConnection = mock<HttpURLConnection>()
        val errorStream = mock<InputStream>()
        whenever(httpConnection.getInputStream()).thenThrow(IOException("404"))
        whenever(httpConnection.errorStream).thenReturn(errorStream)
        whenever(errorStream.close()).thenThrow(IOException("close"))

        DownloadUrlConnection(httpConnection).release()

        verify(httpConnection).disconnect()
    }

    @Test
    fun getRequestProperties() {
        whenever(urlConnection.requestProperties).thenReturn(headerFields)
        assertThat(downloadUrlConnection.requestProperties).isEqualTo(headerFields)
    }

    @Test
    fun getRequestProperty() {
        whenever(urlConnection.getRequestProperty("key1")).thenReturn("value1")
        assertThat(downloadUrlConnection.getRequestProperty("key1")).isEqualTo("value1")
    }

    @Test
    fun setRequestMethod() {
        val httpURLConnection: HttpURLConnection = mock()
        val connection = DownloadUrlConnection(httpURLConnection)
        assertThat(connection.setRequestMethod("HEAD")).isTrue()
        verify(httpURLConnection).requestMethod = eq("HEAD")

        assertThat(downloadUrlConnection.setRequestMethod("GET")).isFalse()
    }

    @Test
    fun getRedirectLocation() {
        val redirectLocation = "http://13.png"
        redirectHandler.redirectLocation = redirectLocation
        assertThat(downloadUrlConnection.redirectLocation).isEqualTo(redirectLocation)
    }
}
