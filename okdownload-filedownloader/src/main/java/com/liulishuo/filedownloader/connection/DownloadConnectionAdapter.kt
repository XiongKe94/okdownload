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
import com.liulishuo.okdownload.IRedirectHandler
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.RedirectUtil
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.connection.DownloadConnection
import java.io.IOException
import java.io.InputStream
import java.io.InvalidClassException
import java.net.ProtocolException

class DownloadConnectionAdapter(
    private val fileDownloadConnection: FileDownloadConnection,
    private val redirectHandler: IRedirectHandler
) : DownloadConnection, DownloadConnection.Connected {

    private var redirectConnectAdapter: DownloadConnectionAdapter? = null

    private var requestMethod: String = "GET"

    override fun addHeader(name: String, value: String) {
        fileDownloadConnection.addHeader(name, value)
    }

    @Throws(ProtocolException::class)
    override fun setRequestMethod(method: String): Boolean {
        requestMethod = method
        return fileDownloadConnection.setRequestMethod(method)
    }

    @Throws(IOException::class)
    override fun execute(): DownloadConnection.Connected {
        val headerProperties = requestProperties
        fileDownloadConnection.execute()
        redirectHandler.handleRedirect(this, this, headerProperties)
        return this
    }

    override fun release() {
        val redirectConnectAdapter = redirectConnectAdapter
        if (redirectConnectAdapter != null) {
            redirectConnectAdapter.release()
        } else {
            fileDownloadConnection.ending()
        }
    }

    override val requestProperties: Map<String, List<String>>
        get() = fileDownloadConnection.requestHeaderFields

    /**
     * [FileDownloadConnection] don't support this method.
     *
     * @param key property key
     */
    override fun getRequestProperty(key: String): String? = "unknown"

    @Throws(IOException::class)
    override fun getResponseCode(): Int {
        val redirectConnectAdapter = redirectConnectAdapter
        if (redirectConnectAdapter != null) {
            return redirectConnectAdapter.getResponseCode()
        }
        return fileDownloadConnection.getResponseCode()
    }

    @Throws(IOException::class)
    override fun getInputStream(): InputStream {
        val redirectConnectAdapter = redirectConnectAdapter
        if (redirectConnectAdapter != null) {
            return redirectConnectAdapter.getInputStream()
        }
        return fileDownloadConnection.getInputStream()
    }

    override val responseHeaderFields: Map<String, List<String>>?
        get() {
            val redirectConnectAdapter = redirectConnectAdapter
            if (redirectConnectAdapter != null) {
                return redirectConnectAdapter.responseHeaderFields
            }
            return fileDownloadConnection.responseHeaderFields
        }

    override fun getResponseHeaderField(name: String): String? {
        val redirectConnectAdapter = redirectConnectAdapter
        if (redirectConnectAdapter != null) {
            return redirectConnectAdapter.getResponseHeaderField(name)
        }
        return fileDownloadConnection.getResponseHeaderField(name)
    }

    override val redirectLocation: String?
        get() = redirectHandler.redirectLocation

    internal class RedirectHandler : IRedirectHandler {

        override var redirectLocation: String? = null
            private set

        @Throws(IOException::class)
        override fun handleRedirect(
            originalConnection: DownloadConnection,
            originalConnected: DownloadConnection.Connected,
            headerProperties: Map<String, List<String>>
        ) {
            if (originalConnection !is DownloadConnectionAdapter) return
            val requestMethod = originalConnection.requestMethod
            var responseCode = originalConnected.getResponseCode()
            var redirectCount = 0
            var redirectConnectAdapter: DownloadConnectionAdapter? = null
            var checkingDownloadConnection: DownloadConnection = originalConnection
            // Location of each hop must come from the latest response, not the first one.
            var checkingConnected: DownloadConnection.Connected = originalConnected
            while (RedirectUtil.isRedirect(responseCode)) {
                if (++redirectCount > RedirectUtil.MAX_REDIRECT_TIMES) {
                    checkingDownloadConnection.release()
                    throw ProtocolException("Too many redirect requests: $redirectCount")
                }

                val location = RedirectUtil.getRedirectedUrl(checkingConnected, responseCode)
                checkingDownloadConnection.release()
                redirectLocation = location
                val redirectConnection = OkDownload.with().connectionFactory.create(location)
                if (redirectConnection is DownloadConnectionAdapter) {
                    Util.addRequestHeaderFields(headerProperties, redirectConnection)
                    redirectConnection.setRequestMethod(requestMethod)
                    redirectConnectAdapter = redirectConnection
                    Util.d(TAG, "connect redirect location with method: $requestMethod")
                    redirectConnection.fileDownloadConnection.execute()
                    responseCode = redirectConnection.getResponseCode()
                    checkingDownloadConnection = redirectConnection
                    checkingConnected = redirectConnection
                } else {
                    redirectLocation = null
                    throw InvalidClassException(
                        "The connection factory is customized, but now the factory creates a "
                            + "inconsistent connection: "
                            + redirectConnection.javaClass.canonicalName
                    )
                }
            }
            if (redirectConnectAdapter != null && redirectLocation != null) {
                originalConnection.redirectConnectAdapter = redirectConnectAdapter
            }
        }
    }

    class Factory(
        private val creator: FileDownloadHelper.ConnectionCreator
    ) : DownloadConnection.Factory {

        @Throws(IOException::class)
        override fun create(url: String): DownloadConnection {
            val fileDownloadConnection = creator.create(url)
            return DownloadConnectionAdapter(fileDownloadConnection, RedirectHandler())
        }
    }

    private companion object {
        const val TAG = "DownloadConnectionAdapter"
    }
}
