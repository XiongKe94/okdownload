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

import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.IRedirectHandler
import com.liulishuo.okdownload.RedirectUtil
import com.liulishuo.okdownload.core.Util
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.ProtocolException
import java.net.Proxy
import java.net.URL
import java.net.URLConnection

open class DownloadUrlConnection : DownloadConnection, DownloadConnection.Connected {

    protected lateinit var connection: URLConnection
    private var configuration: Configuration? = null
    private var url: URL?
    private var redirectHandler: IRedirectHandler

    @VisibleForTesting
    constructor(connection: URLConnection) : this(connection, RedirectHandler())

    @VisibleForTesting
    constructor(connection: URLConnection, redirectHandler: IRedirectHandler) {
        this.connection = connection
        this.url = connection.url
        this.redirectHandler = redirectHandler
    }

    @Throws(IOException::class)
    constructor(originUrl: String, configuration: Configuration? = null) :
        this(URL(originUrl), configuration)

    @Throws(IOException::class)
    constructor(
        url: URL,
        configuration: Configuration?,
        redirectHandler: IRedirectHandler = RedirectHandler()
    ) {
        this.configuration = configuration
        this.url = url
        this.redirectHandler = redirectHandler
        configUrlConnection()
    }

    @VisibleForTesting
    @Throws(IOException::class)
    fun configUrlConnection() {
        Util.d(TAG, "config connection for $url")
        val configuration = configuration
        val proxy = configuration?.proxy
        val url = url!!
        connection = if (proxy != null) {
            url.openConnection(proxy)
        } else {
            url.openConnection()
        }
        (connection as? HttpURLConnection)?.instanceFollowRedirects = false

        if (configuration != null) {
            configuration.readTimeout?.let { connection.readTimeout = it }
            configuration.connectTimeout?.let { connection.connectTimeout = it }
        }
    }

    override fun addHeader(name: String, value: String) {
        connection.addRequestProperty(name, value)
    }

    @Throws(IOException::class)
    override fun execute(): DownloadConnection.Connected {
        val headerProperties = requestProperties
        connection.connect()
        redirectHandler.handleRedirect(this, this, headerProperties)
        return this
    }

    @Throws(IOException::class)
    override fun getResponseCode(): Int {
        val connection = connection
        if (connection is HttpURLConnection) {
            return connection.responseCode
        }

        return DownloadConnection.NO_RESPONSE_CODE
    }

    @Throws(IOException::class)
    override fun getInputStream(): InputStream = connection.getInputStream()

    @Throws(ProtocolException::class)
    override fun setRequestMethod(method: String): Boolean {
        val connection = connection
        if (connection is HttpURLConnection) {
            connection.requestMethod = method
            return true
        }

        return false
    }

    override val responseHeaderFields: Map<String, List<String>>?
        get() = connection.headerFields

    override fun getResponseHeaderField(name: String): String? = connection.getHeaderField(name)

    override val redirectLocation: String?
        get() = redirectHandler.redirectLocation

    override fun release() {
        // the same to response#close on okhttp
        // real execute RealBufferedSource.InputStream#close
        try {
            val inputStream: InputStream? = connection.getInputStream()
            inputStream?.close()
        } catch (ignored: Exception) {
            // upstream #474 #221 #223: getInputStream throws for error responses (IOException)
            // and on some platforms unchecked exceptions; release() must never throw. The body of
            // an error response is on the error stream, close it so the connection is released,
            // otherwise drop the connection.
            releaseErrorStream()
        }
    }

    private fun releaseErrorStream() {
        val httpConnection = connection as? HttpURLConnection ?: return
        try {
            val errorStream = httpConnection.errorStream
            if (errorStream != null) {
                errorStream.close()
                return
            }
        } catch (ignored: Exception) {
        }

        try {
            httpConnection.disconnect()
        } catch (ignored: Exception) {
        }
    }

    override val requestProperties: Map<String, List<String>>
        get() = connection.requestProperties

    override fun getRequestProperty(key: String): String? = connection.getRequestProperty(key)

    open class Factory(private val configuration: Configuration? = null) : DownloadConnection.Factory {

        @VisibleForTesting
        @Throws(IOException::class)
        fun create(url: URL): DownloadConnection = DownloadUrlConnection(url, configuration)

        @Throws(IOException::class)
        override fun create(url: String): DownloadConnection =
            DownloadUrlConnection(url, configuration)
    }

    /**
     * The sample configuration for the [DownloadUrlConnection]
     */
    class Configuration {
        internal var proxy: Proxy? = null
            private set
        internal var readTimeout: Int? = null
            private set
        internal var connectTimeout: Int? = null
            private set

        /**
         * The connection will be made through the specified proxy.
         *
         * This `proxy` will be used when invoke [URL.openConnection]
         *
         * @param proxy the proxy will be applied to the [DownloadUrlConnection]
         */
        fun proxy(proxy: Proxy?): Configuration {
            this.proxy = proxy
            return this
        }

        /**
         * Sets the read timeout to a specified timeout, in milliseconds. A non-zero value specifies
         * the timeout when reading from Input stream when a connection is established to a
         * resource.
         * If the timeout expires before there is data available for read, a
         * java.net.SocketTimeoutException is raised. A timeout of zero is interpreted as an
         * infinite timeout.
         *
         * This `readTimeout` will be applied through
         * [URLConnection.setReadTimeout]
         *
         * @param readTimeout an `int` that specifies the timeout value to be used in
         *                    milliseconds
         */
        fun readTimeout(readTimeout: Int): Configuration {
            this.readTimeout = readTimeout
            return this
        }

        /**
         * Sets a specified timeout value, in milliseconds, to be used when opening a communications
         * link to the resource referenced by this URLConnection.  If the timeout expires before the
         * connection can be established, a java.net.SocketTimeoutException is raised. A timeout of
         * zero is interpreted as an infinite timeout.
         *
         * This `connectionTimeout` will be applied through
         * [URLConnection.setConnectTimeout]
         *
         * @param connectTimeout an `int` that specifies the connect timeout value in
         *                       milliseconds
         */
        fun connectTimeout(connectTimeout: Int): Configuration {
            this.connectTimeout = connectTimeout
            return this
        }
    }

    internal class RedirectHandler : IRedirectHandler {

        override var redirectLocation: String? = null

        @Throws(IOException::class)
        override fun handleRedirect(
            originalConnection: DownloadConnection,
            originalConnected: DownloadConnection.Connected,
            headerProperties: Map<String, List<String>>
        ) {
            var responseCode = originalConnected.getResponseCode()
            var redirectCount = 0
            val downloadUrlConnection = originalConnection as DownloadUrlConnection
            while (RedirectUtil.isRedirect(responseCode)) {
                // the last connect is useless, so release it
                downloadUrlConnection.release()

                if (++redirectCount > RedirectUtil.MAX_REDIRECT_TIMES) {
                    throw ProtocolException("Too many redirect requests: $redirectCount")
                }

                val location = RedirectUtil.getRedirectedUrl(originalConnected, responseCode)
                redirectLocation = location
                downloadUrlConnection.url = URL(location)
                downloadUrlConnection.configUrlConnection()
                Util.addRequestHeaderFields(headerProperties, downloadUrlConnection)
                downloadUrlConnection.connection.connect()
                responseCode = downloadUrlConnection.getResponseCode()
            }
        }
    }

    companion object {
        private const val TAG = "DownloadUrlConnection"
    }
}
