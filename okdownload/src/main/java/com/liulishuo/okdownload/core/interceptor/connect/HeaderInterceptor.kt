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

package com.liulishuo.okdownload.core.interceptor.connect

import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.Util.CONTENT_LENGTH
import com.liulishuo.okdownload.core.Util.CONTENT_RANGE
import com.liulishuo.okdownload.core.Util.IF_MATCH
import com.liulishuo.okdownload.core.Util.RANGE
import com.liulishuo.okdownload.core.Util.USER_AGENT
import com.liulishuo.okdownload.core.breakpoint.BlockInfo
import com.liulishuo.okdownload.core.connection.DownloadConnection
import com.liulishuo.okdownload.core.download.DownloadChain
import com.liulishuo.okdownload.core.exception.InterruptException
import com.liulishuo.okdownload.core.interceptor.Interceptor
import java.io.IOException

class HeaderInterceptor : Interceptor.Connect {

    @Throws(IOException::class)
    override fun interceptConnect(chain: DownloadChain): DownloadConnection.Connected {
        val info = chain.info
        val connection = chain.getConnectionOrCreate()
        val task = chain.task

        // add user customize header
        val userHeader = task.headerMapFields
        if (userHeader != null) Util.addUserRequestHeaderField(userHeader, connection)
        if (userHeader == null || !userHeader.containsKey(USER_AGENT)) {
            Util.addDefaultUserAgent(connection)
        }

        // add range header
        val blockIndex = chain.blockIndex
        val blockInfo: BlockInfo = info.getBlock(blockIndex)

        var range = "bytes=" + blockInfo.rangeLeft + "-"
        // upstream #339 #345: chunked resource has no known end, send open-ended "bytes=x-".
        if (!info.isChunked) {
            range += blockInfo.rangeRight
        }

        connection.addHeader(RANGE, range)
        Util.d(
            TAG, "AssembleHeaderRange (" + task.id + ") block(" + blockIndex + ") " +
                "downloadFrom(" + blockInfo.rangeLeft + ") currentOffset(" +
                blockInfo.currentOffset + ")"
        )

        // add etag if exist, only when actually resuming this block (upstream #258): at offset 0
        // there is nothing to protect, and a changed ETag would wrongly fail a fresh download.
        val etag = info.etag
        if (!etag.isNullOrEmpty() && blockInfo.currentOffset > 0) {
            connection.addHeader(IF_MATCH, etag)
        }

        if (chain.cache.isInterrupt) {
            throw InterruptException.SIGNAL
        }

        OkDownload.with().callbackDispatcher.dispatch()
            .connectStart(task, blockIndex, connection.requestProperties)

        val connected = chain.processConnect()

        if (chain.cache.isInterrupt) {
            throw InterruptException.SIGNAL
        }

        val responseHeaderFields = connected.responseHeaderFields ?: HashMap()

        OkDownload.with().callbackDispatcher.dispatch().connectEnd(
            task, blockIndex,
            connected.getResponseCode(), responseHeaderFields
        )

        // if precondition failed.
        val strategy = OkDownload.with().downloadStrategy
        val responseCheck = strategy.resumeAvailableResponseCheck(connected, blockIndex, info)
        responseCheck.inspect()

        val contentLength: Long
        val contentLengthField = connected.getResponseHeaderField(CONTENT_LENGTH)
        contentLength = if (contentLengthField.isNullOrEmpty()) {
            val contentRangeField = connected.getResponseHeaderField(CONTENT_RANGE)
            Util.parseContentLengthFromContentRange(contentRangeField)
        } else {
            Util.parseContentLength(contentLengthField)
        }

        chain.responseContentLength = contentLength
        return connected
    }

    private companion object {
        private const val TAG = "HeaderInterceptor"
    }
}
