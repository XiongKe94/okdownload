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

package com.liulishuo.okdownload.core.download

import androidx.annotation.IntRange
import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.core.Util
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
import java.io.IOException
import java.net.HttpURLConnection
import java.util.regex.Pattern

class ConnectTrial(
    private val task: DownloadTask,
    private val info: BreakpointInfo
) {

    /**
     * Whether the task is accept range request.
     */
    var isAcceptRange = false
        private set

    /**
     * The instance length of the task.
     */
    @IntRange(from = CHUNKED_CONTENT_LENGTH)
    var instanceLength = 0L
        private set

    /**
     * The Etag from the response header.
     */
    var responseEtag: String? = null
        private set

    /**
     * The filename from the 'Content-Disposition' field on the response header.
     */
    var responseFilename: String? = null
        private set

    /**
     * The response code from the trial connect.
     */
    var responseCode = 0
        private set

    @Throws(IOException::class)
    fun executeTrial() {
        OkDownload.with().downloadStrategy.inspectNetworkOnWifi(task)
        OkDownload.with().downloadStrategy.inspectNetworkAvailable()

        val connection = OkDownload.with().connectionFactory.create(task.url)
        val isNeedTrialHeadMethod: Boolean
        try {
            val etag = info.etag
            if (!Util.isEmpty(etag)) {
                connection.addHeader(IF_MATCH, etag!!)
            }
            connection.addHeader(RANGE, "bytes=0-0")
            val userHeader = task.headerMapFields
            if (userHeader != null) Util.addUserRequestHeaderField(userHeader, connection)

            val listener = OkDownload.with().callbackDispatcher.dispatch()
            val requestProperties = connection.requestProperties
            listener.connectTrialStart(task, requestProperties)

            val connected = connection.execute()
            task.redirectLocation = connected.redirectLocation
            Util.d(TAG, "task[" + task.id + "] redirect location: " + task.redirectLocation)

            responseCode = connected.getResponseCode()
            isAcceptRange = isAcceptRange(connected)
            instanceLength = findInstanceLength(connected)
            if (instanceLength == CHUNKED_CONTENT_LENGTH && responseCode == HttpURLConnection.HTTP_OK) {
                // The server ignored `Range: bytes=0-0` and answered the whole resource, so its
                // Content-Length is the instance length; no need for the HEAD fallback, which
                // may be unsupported and otherwise wrongly turn this into a chunked task.
                instanceLength = findInstanceLengthFromFullResponse(connected)
            }
            responseEtag = findEtag(connected)
            responseFilename = findFilename(connected)
            val responseHeader = connected.responseHeaderFields ?: HashMap()
            listener.connectTrialEnd(task, responseCode, responseHeader)

            isNeedTrialHeadMethod =
                isNeedTrialHeadMethodForInstanceLength(instanceLength, connected)
        } finally {
            connection.release()
        }

        if (isNeedTrialHeadMethod) {
            trialHeadMethodForInstanceLength()
        }
    }

    /**
     * Whether the response indicate the resource transfer encoding is chunked.
     *
     * `true` only if the response transfer encoding is chunked.
     */
    val isChunked: Boolean
        get() = instanceLength == CHUNKED_CONTENT_LENGTH

    /**
     * Whether the response Etag is the same to the local Etag if the local Etag is provided
     * on connect, which means whether the local Etag is overdue.
     */
    val isEtagOverdue: Boolean
        get() = info.etag != null && info.etag != responseEtag

    @VisibleForTesting
    fun isNeedTrialHeadMethodForInstanceLength(
        oldInstanceLength: Long,
        connected: DownloadConnection.Connected
    ): Boolean {
        if (oldInstanceLength != CHUNKED_CONTENT_LENGTH) {
            // the instance length already has certain value.
            return false
        }

        val contentRange = connected.getResponseHeaderField(CONTENT_RANGE)
        if (!contentRange.isNullOrEmpty()) {
            // because of the Content-Range can certain the result is right, so pass.
            return false
        }

        val isChunked = parseTransferEncoding(connected.getResponseHeaderField(TRANSFER_ENCODING))
        if (isChunked) {
            // because of the Transfer-Encoding can certain the result is right, so pass.
            return false
        }

        val contentLengthField = connected.getResponseHeaderField(CONTENT_LENGTH)
        if (contentLengthField.isNullOrEmpty()) {
            // because of the response header isn't contain the Content-Length so the HEAD method
            // request is useless, because we plan to get the right instance-length on the
            // Content-Length field through the response header of non 0-0 Range HEAD method request
            return false
        }

        // because of the response header contain Content-Length, but because of we using Range: 0-0
        // so we the Content-Length is always 1 now, we can't use it, so we try to use HEAD method
        // request just for get the certain instance-length.
        return true
    }

    // if instance length is can't certain through transfer-encoding and content-range but the
    // content-length is exist but can't be used, we will request HEAD method request to find out
    // right one.
    @VisibleForTesting
    @Throws(IOException::class)
    fun trialHeadMethodForInstanceLength() {
        val connection = OkDownload.with().connectionFactory.create(task.url)
        val listener = OkDownload.with().callbackDispatcher.dispatch()
        try {
            connection.setRequestMethod(METHOD_HEAD)
            val userHeader = task.headerMapFields
            if (userHeader != null) Util.addUserRequestHeaderField(userHeader, connection)

            listener.connectTrialStart(task, connection.requestProperties)
            val connectedForContentLength = connection.execute()
            listener.connectTrialEnd(
                task, connectedForContentLength.getResponseCode(),
                connectedForContentLength.responseHeaderFields ?: HashMap()
            )

            val headResponseCode = connectedForContentLength.getResponseCode()
            if (headResponseCode in 200..299) {
                instanceLength = Util.parseContentLength(
                    connectedForContentLength.getResponseHeaderField(CONTENT_LENGTH)
                )
            } else {
                // the Content-Length of an error response (e.g. 405 for HEAD) describes the
                // error body, not the resource.
                Util.w(
                    TAG, "task[" + task.id + "] HEAD trial responded " + headResponseCode +
                        ", ignore its Content-Length"
                )
            }
        } finally {
            connection.release()
        }
    }

    private companion object {
        private const val TAG = "ConnectTrial"

        private val CONTENT_DISPOSITION_QUOTED_PATTERN =
            Pattern.compile("attachment;\\s*filename\\s*=\\s*\"([^\"]*)\"")

        // no note
        private val CONTENT_DISPOSITION_NON_QUOTED_PATTERN =
            Pattern.compile("attachment;\\s*filename\\s*=\\s*(.*)")

        @Throws(IOException::class)
        private fun isAcceptRange(connected: DownloadConnection.Connected): Boolean {
            if (connected.getResponseCode() == HttpURLConnection.HTTP_PARTIAL) return true

            val acceptRanges = connected.getResponseHeaderField(ACCEPT_RANGES)
            return "bytes" == acceptRanges
        }

        @Throws(IOException::class)
        private fun findFilename(connected: DownloadConnection.Connected): String? =
            parseContentDisposition(connected.getResponseHeaderField(CONTENT_DISPOSITION))

        /**
         * The same to com.android.providers.downloads.Helpers#parseContentDisposition.
         *
         * Parse the Content-Disposition HTTP Header. The format of the header
         * is defined here: http://www.w3.org/Protocols/rfc2616/rfc2616-sec19.html
         * This header provides a filename for content that is going to be
         * downloaded to the file system. We only support the attachment type.
         */
        @Throws(IOException::class)
        private fun parseContentDisposition(contentDisposition: String?): String? {
            if (contentDisposition == null) {
                return null
            }

            try {
                var fileName: String? = null
                var m = CONTENT_DISPOSITION_QUOTED_PATTERN.matcher(contentDisposition)
                if (m.find()) {
                    fileName = m.group(1)
                } else {
                    m = CONTENT_DISPOSITION_NON_QUOTED_PATTERN.matcher(contentDisposition)
                    if (m.find()) {
                        fileName = m.group(1)
                    }
                }

                if (fileName != null && fileName.contains("../")) {
                    throw DownloadSecurityException(
                        "The filename [" + fileName + "] from" +
                            " the response is not allowable, because it contains '../', which " +
                            "can raise the directory traversal vulnerability"
                    )
                }

                return fileName
            } catch (ex: IllegalStateException) {
                // This function is defined as returning null when it can't parse the header
            }
            return null
        }

        private fun findEtag(connected: DownloadConnection.Connected): String? =
            connected.getResponseHeaderField(ETAG)

        private fun findInstanceLength(connected: DownloadConnection.Connected): Long {
            // Content-Range
            val instanceLength = parseContentRangeFoInstanceLength(
                connected.getResponseHeaderField(CONTENT_RANGE)
            )
            if (instanceLength != CHUNKED_CONTENT_LENGTH) return instanceLength

            // chunked on here
            val isChunked = parseTransferEncoding(connected.getResponseHeaderField(TRANSFER_ENCODING))
            if (!isChunked) {
                Util.w(
                    TAG, "Transfer-Encoding isn't chunked but there is no " +
                        "valid instance length found either!"
                )
            }

            return CHUNKED_CONTENT_LENGTH
        }

        // Only for a 200 response without Content-Range: the Content-Length is the full length.
        private fun findInstanceLengthFromFullResponse(connected: DownloadConnection.Connected): Long {
            if (!connected.getResponseHeaderField(CONTENT_RANGE).isNullOrEmpty()) {
                return CHUNKED_CONTENT_LENGTH
            }
            if (parseTransferEncoding(connected.getResponseHeaderField(TRANSFER_ENCODING))) {
                return CHUNKED_CONTENT_LENGTH
            }
            val contentLength = Util.parseContentLength(
                connected.getResponseHeaderField(CONTENT_LENGTH)
            )
            return if (contentLength > 0) contentLength else CHUNKED_CONTENT_LENGTH
        }

        private fun parseTransferEncoding(transferEncoding: String?): Boolean =
            transferEncoding != null && transferEncoding == VALUE_CHUNKED

        private fun parseContentRangeFoInstanceLength(contentRange: String?): Long {
            if (contentRange == null) return CHUNKED_CONTENT_LENGTH

            val session = contentRange.split("/").dropLastWhile { it.isEmpty() }
            if (session.size >= 2) {
                try {
                    return session[1].toLong()
                } catch (e: NumberFormatException) {
                    Util.w(TAG, "parse instance length failed with $contentRange")
                }
            }

            return -1
        }
    }
}
