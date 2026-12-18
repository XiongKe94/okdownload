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

package com.liulishuo.filedownloader.connection

import com.liulishuo.filedownloader.util.FileDownloadHelper
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.ProtocolException
import java.net.Proxy
import java.net.URL
import java.net.URLConnection

/**
 * The FileDownloadConnection implemented using [URLConnection].
 */
open class FileDownloadUrlConnection @Throws(IOException::class) constructor(
    url: URL,
    configuration: Configuration?
) : FileDownloadConnection {

    protected var connection: URLConnection

    init {
        val proxy = configuration?.proxy
        val connection = if (proxy != null) url.openConnection(proxy) else url.openConnection()
        if (connection is HttpURLConnection) {
            connection.instanceFollowRedirects = false
        }

        if (configuration != null) {
            configuration.readTimeout?.let { connection.readTimeout = it }
            configuration.connectTimeout?.let { connection.connectTimeout = it }
        }
        this.connection = connection
    }

    @Throws(IOException::class)
    constructor(originUrl: String, configuration: Configuration? = null) :
        this(URL(originUrl), configuration)

    override fun addHeader(name: String, value: String) {
        connection.addRequestProperty(name, value)
    }

    override fun dispatchAddResumeOffset(etag: String?, offset: Long): Boolean = false

    @Throws(IOException::class)
    override fun getInputStream(): InputStream = connection.getInputStream()

    override val requestHeaderFields: Map<String, List<String>>
        get() = connection.requestProperties

    override val responseHeaderFields: Map<String, List<String>>?
        get() = connection.headerFields

    override fun getResponseHeaderField(name: String): String? = connection.getHeaderField(name)

    @Throws(ProtocolException::class)
    override fun setRequestMethod(method: String): Boolean {
        val connection = connection
        if (connection is HttpURLConnection) {
            connection.requestMethod = method
            return true
        }

        return false
    }

    @Throws(IOException::class)
    override fun execute() {
        connection.connect()
    }

    @Throws(IOException::class)
    override fun getResponseCode(): Int {
        val connection = connection
        if (connection is HttpURLConnection) {
            return connection.responseCode
        }

        return FileDownloadConnection.NO_RESPONSE_CODE
    }

    override fun ending() {
        try {
            connection.getInputStream().close()
        } catch (ignored: IOException) {
        }
    }

    open class Creator(
        private val configuration: Configuration? = null
    ) : FileDownloadHelper.ConnectionCreator {

        @Throws(IOException::class)
        internal fun create(url: URL): FileDownloadConnection =
            FileDownloadUrlConnection(url, configuration)

        @Throws(IOException::class)
        override fun create(url: String): FileDownloadConnection =
            FileDownloadUrlConnection(url, configuration)
    }

    /**
     * The sample configuration for the [FileDownloadUrlConnection]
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
         * @param proxy the proxy will be applied to the [FileDownloadUrlConnection]
         */
        fun proxy(proxy: Proxy?): Configuration {
            this.proxy = proxy
            return this
        }

        /**
         * Sets the read timeout to a specified timeout, in milliseconds. A non-zero value specifies
         * the timeout when reading from Input stream when a connection is established to a resource
         *
         * If the timeout expires before there is data available for read, a
         * java.net.SocketTimeoutException is raised. A timeout of zero is interpreted as an
         * infinite timeout.
         *
         * This `readTimeout` will be applied through [URLConnection.setReadTimeout]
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
}
