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

import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.RedirectUtil
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.io.InputStream
import java.net.ProtocolException

class DownloadOkHttp3Connection internal constructor(
    @get:VisibleForTesting val client: OkHttpClient,
    private val requestBuilder: Request.Builder,
) : DownloadConnection, DownloadConnection.Connected {

    private var request: Request? = null

    @VisibleForTesting
    var response: Response? = null

    internal constructor(client: OkHttpClient, url: String) :
        this(client, Request.Builder().url(url))

    override fun addHeader(name: String, value: String) {
        requestBuilder.addHeader(name, value)
    }

    @Throws(IOException::class)
    override fun execute(): DownloadConnection.Connected {
        val request = requestBuilder.build()
        this.request = request
        response = client.newCall(request).execute()
        return this
    }

    override fun release() {
        request = null
        response?.close()
        response = null
    }

    override val requestProperties: Map<String, List<String>>
        get() = (request ?: requestBuilder.build()).headers.toMultimap()

    override fun getRequestProperty(key: String): String? =
        (request ?: requestBuilder.build()).header(key)

    @Throws(IOException::class)
    override fun getResponseCode(): Int = executedResponse().code

    @Throws(IOException::class)
    override fun getInputStream(): InputStream = executedResponse().body.byteStream()

    @Throws(ProtocolException::class)
    override fun setRequestMethod(method: String): Boolean {
        requestBuilder.method(method, null)
        return true
    }

    override val responseHeaderFields: Map<String, List<String>>?
        get() = response?.headers?.toMultimap()

    override fun getResponseHeaderField(name: String): String? = response?.header(name)

    override val redirectLocation: String?
        get() {
            val response = response ?: return null
            val priorRes = response.priorResponse
            if (priorRes != null && response.isSuccessful && RedirectUtil.isRedirect(priorRes.code)) {
                // prior response is a redirect response, so current response
                // has redirect location
                return response.request.url.toString()
            }
            return null
        }

    @Throws(IOException::class)
    private fun executedResponse(): Response =
        response ?: throw IOException("Please invoke execute first!")

    class Factory : DownloadConnection.Factory {

        private var clientBuilder: OkHttpClient.Builder? = null

        @Volatile
        private var client: OkHttpClient? = null

        fun setBuilder(builder: OkHttpClient.Builder): Factory {
            clientBuilder = builder
            return this
        }

        fun builder(): OkHttpClient.Builder =
            clientBuilder ?: OkHttpClient.Builder().also { clientBuilder = it }

        @Throws(IOException::class)
        override fun create(url: String): DownloadConnection {
            val client = client ?: synchronized(Factory::class.java) {
                client ?: (clientBuilder?.build() ?: OkHttpClient()).also {
                    client = it
                    clientBuilder = null
                }
            }

            return DownloadOkHttp3Connection(client, url)
        }
    }
}
