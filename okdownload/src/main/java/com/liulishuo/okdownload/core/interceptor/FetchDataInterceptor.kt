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

import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.core.dispatcher.CallbackDispatcher
import com.liulishuo.okdownload.core.download.DownloadChain
import com.liulishuo.okdownload.core.exception.InterruptException
import com.liulishuo.okdownload.core.file.MultiPointOutputStream
import java.io.IOException
import java.io.InputStream

class FetchDataInterceptor(
    private val blockIndex: Int,
    private val inputStream: InputStream,
    private val outputStream: MultiPointOutputStream,
    private val task: DownloadTask
) : Interceptor.Fetch {

    private val readBuffer: ByteArray = ByteArray(task.readBufferSize)
    private val dispatcher: CallbackDispatcher = OkDownload.with().callbackDispatcher

    @Throws(IOException::class)
    override fun interceptFetch(chain: DownloadChain): Long {
        if (chain.cache.isInterrupt) {
            throw InterruptException.SIGNAL
        }

        OkDownload.with().downloadStrategy.inspectNetworkOnWifi(chain.task)
        // fetch
        val fetchLength = inputStream.read(readBuffer)
        if (fetchLength == -1) {
            return fetchLength.toLong()
        }

        // write to file
        outputStream.write(blockIndex, readBuffer, fetchLength)

        chain.increaseCallbackBytes(fetchLength.toLong())
        if (dispatcher.isFetchProcessMoment(task)) {
            chain.flushNoCallbackIncreaseBytes()
        }

        return fetchLength.toLong()
    }
}
