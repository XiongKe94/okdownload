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

import com.liulishuo.okdownload.core.connection.DownloadConnection
import com.liulishuo.okdownload.core.download.DownloadChain
import com.liulishuo.okdownload.core.exception.InterruptException
import com.liulishuo.okdownload.core.exception.RetryException
import java.io.IOException

class RetryInterceptor : Interceptor.Connect, Interceptor.Fetch {

    @Throws(IOException::class)
    override fun interceptConnect(chain: DownloadChain): DownloadConnection.Connected {
        val cache = chain.cache

        while (true) {
            try {
                if (cache.isInterrupt) {
                    throw InterruptException.SIGNAL
                }
                return chain.processConnect()
            } catch (e: IOException) {
                if (e is RetryException) {
                    chain.resetConnectForRetry()
                    continue
                }

                chain.cache.catchException(e)
                chain.outputStream.catchBlockConnectException(chain.blockIndex)
                throw e
            }
        }
    }

    @Throws(IOException::class)
    override fun interceptFetch(chain: DownloadChain): Long {
        try {
            return chain.processFetch()
        } catch (e: IOException) {
            chain.cache.catchException(e)
            throw e
        }
    }
}
