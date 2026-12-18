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

package com.liulishuo.okdownload.core.connection

import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import org.assertj.core.api.Assertions.assertThat
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.IOException
import java.io.InputStream
import java.net.Proxy

class DownloadOkHttp3ConnectionTest {

    private lateinit var connection: DownloadOkHttp3Connection

    @Mock
    private lateinit var client: OkHttpClient

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        connection = DownloadOkHttp3Connection(client, URL)
    }

    @Test
    fun release() {
        val call = mock<Call>()
        whenever(client.newCall(any())).thenReturn(call)

        val body = mock<ResponseBody>()
        connection.response = createResponseBuilder()
            .body(body).build()

        connection.release()

        verify(body).close()
        assertThat(connection.response).isNull()
    }

    @Test
    fun createCreator_withBuilder_Assigned() {
        val builder = OkHttpClient.Builder()
        val proxy = mock<Proxy>()
        builder.proxy(proxy)
        val factory = DownloadOkHttp3Connection.Factory()
            .setBuilder(builder)

        assertThat(factory.builder()).isEqualTo(builder)

        val connection = factory.create(URL) as DownloadOkHttp3Connection

        assertThat(connection.client.proxy).isEqualTo(proxy)
    }

    @Test
    fun createCreator_customizeWithoutBuilder_newOne() {
        val creator = DownloadOkHttp3Connection.Factory()

        assertThat(creator.builder()).isNotNull()
    }

    @Test
    fun createCreator_withoutBuilder_newOne() {
        val factory = DownloadOkHttp3Connection.Factory()
        val connection = factory.create(URL) as DownloadOkHttp3Connection

        assertThat(connection.client).isNotNull()
    }

    @Test
    fun getInputStream_responseIsNull_throwException() {
        assertThrows(IOException::class.java) { connection.getInputStream() }
    }

    @Test
    fun getInputStream_executed_getRightInputStream() {
        val call = mock<Call>()
        whenever(client.newCall(any())).thenReturn(call)

        val body = mock<ResponseBody>()
        val response = createResponseBuilder()
            .body(body).build()
        whenever(call.execute()).thenReturn(response)

        val expectedInputStream = mock<InputStream>()
        whenever(body.byteStream()).thenReturn(expectedInputStream)

        connection.execute()

        val resultInputStream = connection.getInputStream()

        assertThat(resultInputStream).isEqualTo(expectedInputStream)
    }

    @Test
    fun addHeader_getRequestHeaderFiles_meet() {
        assertThat(connection.getRequestProperty("no-exist-key")).isNull()

        val creator = DownloadOkHttp3Connection.Factory()
        val connection = creator.create(URL) as DownloadOkHttp3Connection

        connection.addHeader("mock", "mock")
        connection.addHeader("mock1", "mock2")
        connection.addHeader("mock1", "mock3")

        assertThat(connection.getRequestProperty("mock")).isEqualTo("mock")

        val headers = connection.requestProperties

        assertThat(headers.keys).hasSize(2).contains("mock", "mock1")

        val allValues = headers.values.flatten()
        assertThat(allValues).hasSize(3).contains("mock", "mock2", "mock3")
    }

    @Test
    fun getResponseHeaderFields_noResponse_null() {
        val nullFields = connection.responseHeaderFields
        assertThat(nullFields).isNull()

        val nullField = connection.getResponseHeaderField("no-exist-key")
        assertThat(nullField).isNull()
    }

    @Test
    fun getResponseHeaderFields_responseNotNull_getHeaders() {
        val call = mock<Call>()
        whenever(client.newCall(any())).thenReturn(call)

        val response = createResponseBuilder()
            .addHeader("test-key", "test-value")
            .build()
        whenever(call.execute()).thenReturn(response)

        connection.execute()

        val fieldsResult = connection.responseHeaderFields
        assertThat(fieldsResult!!["test-key"]).contains("test-value")
        assertThat(connection.getResponseHeaderField("test-key")).contains("test-value")
    }

    @Test
    fun execute() {
        val call = mock<Call>()
        whenever(client.newCall(any())).thenReturn(call)

        val request = Request.Builder()
            .url("http://jacksgong.com")
            .build()

        val response = createResponseBuilder().build()
        whenever(call.execute()).thenReturn(response)

        val builder = mock<Request.Builder>()
        whenever(builder.build()).thenReturn(request)

        val connection = DownloadOkHttp3Connection(client, builder)
        connection.execute()

        verify(client).newCall(eq(request))
        verify(call).execute()
    }

    @Test
    fun getResponseCode_responseIsNull_throwException() {
        assertThrows(IOException::class.java) { connection.getResponseCode() }
    }

    @Test
    fun getResponseCode_responseNotNull_getCode() {
        val call = mock<Call>()
        whenever(client.newCall(any())).thenReturn(call)

        val expectedCode = 201

        val response = createResponseBuilder()
            .code(expectedCode)
            .build()

        whenever(call.execute()).thenReturn(response)

        connection.execute()

        val result = connection.getResponseCode()
        assertThat(result).isEqualTo(expectedCode)
    }

    @Test
    fun setRequestMethod() {
        val builder = mock<Request.Builder>()
        val connection = DownloadOkHttp3Connection(client, builder)
        assertThat(connection.setRequestMethod("HEAD")).isTrue()
        verify(builder).method(eq("HEAD"), anyOrNull())
    }

    private fun createResponseBuilder(): Response.Builder {
        val request = Request.Builder()
            .url("http://jacksgong.com")
            .build()

        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("message")
    }

    @Test
    fun getRedirectLocation() {
        val responseBuilder = createResponseBuilder()
        connection.response = responseBuilder.build()
        assertThat(connection.redirectLocation).isEqualTo(null)

        val priorRes = Response.Builder()
            .protocol(Protocol.HTTP_1_1)
            .code(302)
            .request(Request.Builder().url("http://fake.com").build())
            .message("message")
            .build()
        connection.response = responseBuilder
            .priorResponse(priorRes)
            .build()
        assertThat(connection.redirectLocation).isEqualTo("http://jacksgong.com/")
    }

    private companion object {
        const val URL = "https://jacksgong.com"
    }
}
