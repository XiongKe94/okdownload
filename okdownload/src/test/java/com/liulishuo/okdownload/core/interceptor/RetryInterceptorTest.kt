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
import com.liulishuo.okdownload.core.download.DownloadCache
import com.liulishuo.okdownload.core.download.DownloadChain
import com.liulishuo.okdownload.core.exception.InterruptException
import com.liulishuo.okdownload.core.exception.RetryException
import com.liulishuo.okdownload.core.file.MultiPointOutputStream
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.IOException

class RetryInterceptorTest {

    private lateinit var interceptor: RetryInterceptor

    @Mock
    private lateinit var chain: DownloadChain

    @Mock
    private lateinit var cache: DownloadCache

    @Mock
    private lateinit var connected: DownloadConnection.Connected

    @Mock
    private lateinit var outputStream: MultiPointOutputStream

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        interceptor = spy(RetryInterceptor())

        whenever(chain.cache).thenReturn(cache)
        whenever(chain.outputStream).thenReturn(outputStream)
    }

    @Test
    fun interceptConnect_interrupt() {
        whenever(cache.isInterrupt).thenReturn(true)

        assertThrows(InterruptException::class.java) { interceptor.interceptConnect(chain) }
        // The following verifications never ran with the former ExpectedException rule.
        verify(chain, never()).processConnect()
        val blockIndex = chain.blockIndex
        verify(outputStream).catchBlockConnectException(blockIndex)
    }

    @Test
    fun interceptConnect_retry() {
        doThrow(RetryException::class).doReturn(connected).whenever(chain).processConnect()

        interceptor.interceptConnect(chain)

        verify(chain, times(2)).processConnect()
        verify(chain).resetConnectForRetry()
        verify(cache, never()).catchException(any())
        val blockIndex = chain.blockIndex
        verify(outputStream, never()).catchBlockConnectException(blockIndex)
    }

    @Test
    fun interceptConnect_userCanceled() {
        doThrow(InterruptException::class).whenever(chain).processConnect()
        whenever(cache.isUserCanceled).thenReturn(true)

        assertThrows(InterruptException::class.java) { interceptor.interceptConnect(chain) }
        // The following verifications never ran with the former ExpectedException rule.
        verify(cache).catchException(any())
        val blockIndex = chain.blockIndex
        verify(outputStream).catchBlockConnectException(blockIndex)
    }

    @Test
    fun interceptConnect_failedReleaseConnection() {
        val connection: DownloadConnection = mock()
        whenever(chain.connection).thenReturn(connection)
        doThrow(IOException::class).doReturn(connected).whenever(chain).processConnect()

        assertThrows(IOException::class.java) { interceptor.interceptConnect(chain) }

        // The following verifications never ran with the former ExpectedException rule.
        verify(cache).catchException(any())
        verify(outputStream).catchBlockConnectException(any())
    }

    @Test
    fun interceptFetch_failedRelease() {
        val outputStream: MultiPointOutputStream = mock()
        whenever(chain.outputStream).thenReturn(outputStream)
        doThrow(IOException::class).whenever(chain).processFetch()

        assertThrows(IOException::class.java) { interceptor.interceptFetch(chain) }

        // The following verification never ran with the former ExpectedException rule.
        verify(cache).catchException(any())
        // The former (never executed) `verify(outputStream).catchBlockConnectException(anyInt())`
        // is not kept: RetryInterceptor#interceptFetch only reports the exception to the cache
        // (same as the original Java implementation), it never touches the output stream.
    }
}
