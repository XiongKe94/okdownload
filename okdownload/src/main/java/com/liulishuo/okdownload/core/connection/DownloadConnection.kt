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

import java.io.IOException
import java.io.InputStream
import java.net.ProtocolException

interface DownloadConnection {

    fun addHeader(name: String, value: String)

    /**
     * Set the method for the request, one of:
     * - GET
     * - POST
     * - HEAD
     * - OPTIONS
     * - PUT
     * - DELETE
     * - TRACE
     *
     * are legal, subject to protocol restrictions.  The default
     * method is GET.
     *
     * @param method the HTTP method
     * @return `true` if set effect, otherwise `false`.
     * @throws ProtocolException if the method cannot be reset or if
     *                           the requested method isn't valid for HTTP.
     * @throws SecurityException if a security manager is set and the
     *                           method is "TRACE", but the "allowHttpTrace"
     *                           NetPermission is not granted.
     */
    @Throws(ProtocolException::class)
    fun setRequestMethod(method: String): Boolean

    /**
     * Invokes the request immediately, and blocks until the response can be processed or is in
     * error.
     */
    @Throws(IOException::class)
    fun execute(): Connected

    fun release()

    val requestProperties: Map<String, List<String>>

    fun getRequestProperty(key: String): String?

    interface Connected {
        @Throws(IOException::class)
        fun getResponseCode(): Int

        @Throws(IOException::class)
        fun getInputStream(): InputStream

        /**
         * Returns an unmodifiable Map of the header fields. The Map keys are Strings that represent
         * the response-header field names. Each Map value is an unmodifiable List of Strings that
         * represents the corresponding field values.
         *
         * The capacity of this method is similar to the [java.net.URLConnection.getHeaderFields]
         *
         * @return a Map of header fields
         */
        val responseHeaderFields: Map<String, List<String>>?

        /**
         * Returns the value of the named header field, which would be the response-header field.
         *
         * If called on a connection that sets the same header multiple times
         * with possibly different values, only the last value is returned.
         *
         * @param name the name of a header field.
         * @return the value of the named header field, or `null`
         * if there is no such field in the header.
         */
        fun getResponseHeaderField(name: String): String?

        /**
         * Returns redirect location so that the upper layer to download target file directly and
         * there is no need to handle redirect again
         * @return redirect location
         */
        val redirectLocation: String?
    }

    fun interface Factory {
        @Throws(IOException::class)
        fun create(url: String): DownloadConnection
    }

    companion object {
        const val NO_RESPONSE_CODE = 0
    }
}
