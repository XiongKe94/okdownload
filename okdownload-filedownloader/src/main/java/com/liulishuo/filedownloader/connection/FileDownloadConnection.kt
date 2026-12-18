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

import java.io.IOException
import java.io.InputStream
import java.net.ProtocolException

/**
 * The connection used for connecting to the network.
 */
interface FileDownloadConnection {

    /**
     * Sets the header named `name` to `value`.
     *
     * The capacity of this method is similar to the
     * [java.net.URLConnection.addRequestProperty]
     */
    fun addHeader(name: String, value: String)

    /**
     * If we find the file has been downloaded several bytes, we will try to resume from the
     * breakpoint from `offset` length.
     *
     * @param etag   the etag is stored by the past downloaded.
     * @param offset the offset length has already been downloaded.
     * @return `true` if adding resume offset was dispatched, so we can't handle that by
     * internal.
     */
    fun dispatchAddResumeOffset(etag: String?, offset: Long): Boolean

    /**
     * Returns an input stream that reads from this open connection.
     *
     * The capacity of this method is similar to the [java.net.URLConnection.getInputStream]
     *
     * @return an input stream that reads from this open connection.
     */
    @Throws(IOException::class)
    fun getInputStream(): InputStream

    /**
     * An unmodifiable Map of general request header fields for this connection. The Map
     * keys are Strings that represent the request-header field names. Each Map value is a
     * unmodifiable List of Strings that represents the corresponding field values.
     *
     * The capacity of this property is similar to the
     * [java.net.URLConnection.getRequestProperties]
     */
    val requestHeaderFields: Map<String, List<String>>

    /**
     * An unmodifiable Map of the header fields. The Map keys are Strings that represent
     * the response-header field names. Each Map value is an unmodifiable List of Strings that
     * represents the corresponding field values.
     *
     * The capacity of this property is similar to the [java.net.URLConnection.getHeaderFields]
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
     * Set the method for the request, one of:
     * GET, POST, HEAD, OPTIONS, PUT, DELETE, TRACE
     * are legal, subject to protocol restrictions.  The default
     * method is GET.
     *
     * @param method the HTTP method
     * @throws ProtocolException if the method cannot be reset or if
     *              the requested method isn't valid for HTTP.
     * @throws SecurityException if a security manager is set and the
     *              method is "TRACE", but the "allowHttpTrace"
     *              NetPermission is not granted.
     *
     * @return `true` if set effect, otherwise `false`.
     */
    @Throws(ProtocolException::class)
    fun setRequestMethod(method: String): Boolean

    /**
     * Invokes the request immediately, and blocks until the response can be processed or is in
     * error.
     */
    @Throws(IOException::class)
    fun execute()

    /**
     * Gets the status code from an HTTP response message.
     *
     * **If this is not http/https protocol connection**:
     * 1. If you make sure this connection is resume from the offset breakpoint(which you can check
     * out this through [dispatchAddResumeOffset]), please return
     * [RESPONSE_CODE_FROM_OFFSET]
     * 2. otherwise, return [NO_RESPONSE_CODE].
     *
     * @return the HTTP Status-Code, or -1
     */
    @Throws(IOException::class)
    fun getResponseCode(): Int

    /**
     * To Be Reused or Close this connection, since this connection is ending in this session.
     */
    fun ending()

    companion object {
        const val NO_RESPONSE_CODE = 0
        const val RESPONSE_CODE_FROM_OFFSET = 1
    }
}
