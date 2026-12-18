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

package com.liulishuo.okdownload.core.interceptor

import androidx.annotation.IntRange
import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.Util.CHUNKED_CONTENT_LENGTH
import com.liulishuo.okdownload.core.Util.CONTENT_LENGTH
import com.liulishuo.okdownload.core.Util.CONTENT_RANGE
import com.liulishuo.okdownload.core.breakpoint.BlockInfo
import com.liulishuo.okdownload.core.cause.ResumeFailedCause.CONTENT_LENGTH_CHANGED
import com.liulishuo.okdownload.core.connection.DownloadConnection
import com.liulishuo.okdownload.core.download.DownloadChain
import com.liulishuo.okdownload.core.exception.InterruptException
import com.liulishuo.okdownload.core.exception.RetryException
import java.io.IOException
import java.util.regex.Pattern

class BreakpointInterceptor : Interceptor.Connect, Interceptor.Fetch {

    @Throws(IOException::class)
    override fun interceptConnect(chain: DownloadChain): DownloadConnection.Connected {
        val connected = chain.processConnect()
        val info = chain.info

        if (chain.cache.isInterrupt) {
            throw InterruptException.SIGNAL
        }

        if (info.blockCount == 1 && !info.isChunked) {
            // only one block to download this resource
            // use this block response header instead of trial result if they are different.
            val blockInstanceLength = getExactContentLengthRangeFrom0(connected)
            val infoInstanceLength = info.totalLength
            if (blockInstanceLength > 0 && blockInstanceLength != infoInstanceLength) {
                Util.d(
                    TAG, "SingleBlock special check: the response instance-length[" +
                        blockInstanceLength + "] isn't equal to the instance length from trial-" +
                        "connection[" + infoInstanceLength + "]"
                )
                val blockInfo = info.getBlock(0)
                val isFromBreakpoint = blockInfo.rangeLeft != 0L

                val newBlockInfo = BlockInfo(0, blockInstanceLength)
                info.resetBlockInfos()
                info.addBlock(newBlockInfo)

                if (isFromBreakpoint) {
                    val msg = "Discard breakpoint because of on this special case, we have" +
                        " to download from beginning"
                    Util.w(TAG, msg)
                    throw RetryException(msg)
                }
                OkDownload.with().callbackDispatcher.dispatch()
                    .downloadFromBeginning(chain.task, info, CONTENT_LENGTH_CHANGED)
            }
        }

        // update for connected.
        val store = chain.downloadStore
        try {
            if (!store.update(info)) {
                throw IOException("Update store failed!")
            }
        } catch (e: Exception) {
            throw IOException("Update store failed!", e)
        }

        return connected
    }

    @Throws(IOException::class)
    override fun interceptFetch(chain: DownloadChain): Long {
        val contentLength = chain.responseContentLength
        val blockIndex = chain.blockIndex
        val isNotChunked = contentLength != CHUNKED_CONTENT_LENGTH

        var fetchLength = 0L
        var processFetchLength: Long

        val outputStream = chain.outputStream

        try {
            while (true) {
                processFetchLength = chain.loopFetch()
                if (processFetchLength == -1L) {
                    break
                }

                fetchLength += processFetchLength
            }
        } finally {
            // finish
            chain.flushNoCallbackIncreaseBytes()
            if (!chain.cache.isUserCanceled) outputStream.done(blockIndex)
        }

        if (isNotChunked) {
            // local persist data check.
            outputStream.inspectComplete(blockIndex)

            // response content length check.
            if (fetchLength != contentLength) {
                throw IOException(
                    "Fetch-length isn't equal to the response content-length, " +
                        fetchLength + "!= " + contentLength
                )
            }
        }

        return fetchLength
    }

    /**
     * Get the exactly content-length, on this method we assume the range is from 0.
     */
    @VisibleForTesting
    @IntRange(from = -1)
    fun getExactContentLengthRangeFrom0(connected: DownloadConnection.Connected): Long {
        val contentRangeField = connected.getResponseHeaderField(CONTENT_RANGE)
        var contentLength = -1L
        if (!contentRangeField.isNullOrEmpty()) {
            val rightRange = getRangeRightFromContentRange(contentRangeField)
            // for the range from 0, the contentLength is just right-range +1.
            if (rightRange > 0) contentLength = rightRange + 1
        }

        if (contentLength < 0) {
            // content-length
            val contentLengthField = connected.getResponseHeaderField(CONTENT_LENGTH)
            if (!contentLengthField.isNullOrEmpty()) {
                contentLength = contentLengthField.toLong()
            }
        }

        return contentLength
    }

    companion object {
        private const val TAG = "BreakpointInterceptor"

        private val CONTENT_RANGE_RIGHT_VALUE = Pattern.compile(".*\\d+ *- *(\\d+) */ *\\d+")

        @VisibleForTesting
        @IntRange(from = -1)
        fun getRangeRightFromContentRange(contentRange: String): Long {
            val m = CONTENT_RANGE_RIGHT_VALUE.matcher(contentRange)
            if (m.find()) {
                return m.group(1)!!.toLong()
            }

            return -1
        }
    }
}
