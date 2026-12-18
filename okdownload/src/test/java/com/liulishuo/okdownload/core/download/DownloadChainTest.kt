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


package com.liulishuo.okdownload.core.download

import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.TestUtils.mockOkDownload
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.breakpoint.DownloadStore
import com.liulishuo.okdownload.core.connection.DownloadConnection
import com.liulishuo.okdownload.core.exception.InterruptException
import com.liulishuo.okdownload.core.file.MultiPointOutputStream
import com.liulishuo.okdownload.core.interceptor.BreakpointInterceptor
import com.liulishuo.okdownload.core.interceptor.FetchDataInterceptor
import com.liulishuo.okdownload.core.interceptor.Interceptor
import com.liulishuo.okdownload.core.interceptor.RetryInterceptor
import com.liulishuo.okdownload.core.interceptor.connect.CallServerInterceptor
import com.liulishuo.okdownload.core.interceptor.connect.HeaderInterceptor
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.IOException
import java.io.InputStream

class DownloadChainTest {

    private lateinit var chain: DownloadChain

    @Mock
    private lateinit var store: DownloadStore

    @Mock
    private lateinit var info: BreakpointInfo

    @Mock
    private lateinit var cache: DownloadCache

    companion object {
        @BeforeClass
        @JvmStatic
        fun setupClass() {
            mockOkDownload()
        }
    }

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        this.chain = spy(
            DownloadChain.createChain(
                0,
                mock(), info,
                cache,
                store
            )
        )
    }

    @Test
    fun getConnectionOrCreate() {
        val infoUrl = "infoUrl"
        val connectionFactory = OkDownload.with().connectionFactory
        val info: BreakpointInfo = mock()
        whenever(info.url).thenReturn(infoUrl)

        var chain = DownloadChain.createChain(
            0,
            mock(), info,
            mock(),
            store
        )

        // using info url
        val connection = chain.getConnectionOrCreate()
        verify(connectionFactory).create(infoUrl)

        // using created one.
        assertThat(chain.getConnectionOrCreate()).isEqualTo(connection)

        val redirectLocation = "redirectLocation"
        val cache: DownloadCache = mock()
        whenever(cache.redirectLocation).thenReturn(redirectLocation)
        chain = DownloadChain.createChain(
            0,
            mock(), info,
            cache, store
        )

        // using redirect location instead of info url.
        chain.getConnectionOrCreate()
        verify(connectionFactory).create(redirectLocation)
    }

    @Test(expected = InterruptException::class)
    fun start_interrupt() {
        whenever(cache.isInterrupt).thenReturn(true)
        doReturn(mock<DownloadConnection.Connected>()).whenever(chain).processConnect()

        chain.start()
    }

    @Test
    fun start() {
        val connected: DownloadConnection.Connected = mock()
        whenever(connected.getInputStream()).thenReturn(mock<InputStream>())
        whenever(cache.outputStream).thenReturn(mock<MultiPointOutputStream>())
        doReturn(connected).whenever(chain).processConnect()
        doReturn(100L).whenever(chain).processFetch()
        chain.start()

        val connectInterceptorList = chain.connectInterceptorList
        assertThat(connectInterceptorList).hasSize(4)

        assertThat(connectInterceptorList[0]).isInstanceOf(RetryInterceptor::class.java)
        assertThat(connectInterceptorList[1]).isInstanceOf(BreakpointInterceptor::class.java)
        assertThat(connectInterceptorList[2]).isInstanceOf(HeaderInterceptor::class.java)
        assertThat(connectInterceptorList[3]).isInstanceOf(CallServerInterceptor::class.java)

        val fetchInterceptorList = chain.fetchInterceptorList
        assertThat(fetchInterceptorList).hasSize(3)

        assertThat(fetchInterceptorList[0]).isInstanceOf(RetryInterceptor::class.java)
        assertThat(fetchInterceptorList[1]).isInstanceOf(BreakpointInterceptor::class.java)
        assertThat(fetchInterceptorList[2]).isInstanceOf(FetchDataInterceptor::class.java)
    }

    @Test
    fun processConnect() {
        val connect: Interceptor.Connect = mock()
        chain.connectInterceptorList.add(connect)

        chain.connectIndex = 0
        chain.processConnect()

        assertThat(chain.connectIndex).isEqualTo(1)
        verify(connect).interceptConnect(chain)
    }

    @Test
    fun processFetch() {
        val fetch: Interceptor.Fetch = mock()
        chain.fetchInterceptorList.add(fetch)

        chain.fetchIndex = 0
        chain.processFetch()

        assertThat(chain.fetchIndex).isEqualTo(1)
        verify(fetch).interceptFetch(chain)
    }

    @Test
    fun loopFetch() {
        val fetch1: Interceptor.Fetch = mock()
        chain.fetchInterceptorList.add(fetch1)
        val fetch2: Interceptor.Fetch = mock()
        chain.fetchInterceptorList.add(fetch2)
        val fetch3: Interceptor.Fetch = mock()
        chain.fetchInterceptorList.add(fetch3)

        chain.fetchIndex = 0
        //1
        chain.loopFetch()
        //2
        chain.loopFetch()
        //3
        chain.loopFetch()
        //3
        chain.loopFetch()
        //3
        chain.loopFetch()

        assertThat(chain.fetchIndex).isEqualTo(3)
        verify(fetch1).interceptFetch(chain)
        verify(fetch2).interceptFetch(chain)
        verify(fetch3, times(3)).interceptFetch(chain)
    }

    @Test(expected = IllegalAccessError::class)
    fun run_twiceTime() {
        doNothing().whenever(chain).start()

        chain.run()
        verify(chain).releaseConnectionAsync()

        chain.run()
    }

    @Test
    fun flushNoCallbackIncreaseBytes() {
        chain.increaseCallbackBytes(10L)
        chain.increaseCallbackBytes(6L)
        assertThat(chain.noCallbackIncreaseBytes).isEqualTo(16L)
        chain.flushNoCallbackIncreaseBytes()

        val task = chain.task
        verify(OkDownload.with().callbackDispatcher.dispatch())
            .fetchProgress(eq(task), eq(0), eq(16L))
        assertThat(chain.noCallbackIncreaseBytes).isZero()
    }

    @Test
    fun flushNoCallbackIncreaseBytes_userCanceled() {
        whenever(cache.isUserCanceled).thenReturn(true)
        chain.increaseCallbackBytes(10L)

        chain.flushNoCallbackIncreaseBytes()

        verify(OkDownload.with().callbackDispatcher.dispatch(), never())
            .fetchProgress(eq(chain.task), any(), any())
        assertThat(chain.noCallbackIncreaseBytes).isZero()
    }

    @Test
    fun run_runtimeException() {
        val outputStream: MultiPointOutputStream = mock()
        whenever(cache.outputStream).thenReturn(outputStream)
        val error = IllegalStateException("unexpected")
        doThrow(error).whenever(chain).start()
        doNothing().whenever(chain).releaseConnectionAsync()

        chain.run()

        val captor = argumentCaptor<IOException>()
        verify(cache).catchException(captor.capture())
        assertThat(captor.firstValue.cause).isEqualTo(error)
        verify(outputStream).catchBlockConnectException(eq(0))
        assertThat(chain.isFinished).isTrue()
        verify(chain).releaseConnectionAsync()
    }

    @Test
    fun setResponseContentLength() {
        chain.responseContentLength = 10
        assertThat(chain.responseContentLength).isEqualTo(10L)
    }

    @Test
    fun cancel() {
        chain.currentThread = mock()
        chain.finished.set(true)
        chain.cancel()
        verify(chain.currentThread!!, never()).interrupt()

        chain.finished.set(false)
        chain.currentThread = null
        chain.cancel()

        chain.currentThread = mock()
        chain.cancel()
        verify(chain.currentThread!!).interrupt()
    }

    @Test
    fun getInfo() {
        assertThat(chain.info).isEqualTo(info)
    }

    @Test
    fun connection() {
        val connection: DownloadConnection = mock()
        chain.connection = connection
        assertThat(chain.connection).isEqualTo(connection)
    }

    @Test
    fun getCache() {
        assertThat(chain.cache).isEqualTo(cache)
    }

    @Test
    fun releaseConnection() {
        val connection: DownloadConnection = mock()
        chain.connection = connection

        chain.releaseConnection()

        verify(connection).release()
        assertThat(chain.connection).isNull()
    }

    @Test
    fun resetConnectForRetry() {
        chain.connectIndex = 2
        doNothing().whenever(chain).releaseConnection()

        chain.resetConnectForRetry()

        assertThat(chain.connectIndex).isEqualTo(1)
        verify(chain).releaseConnection()
    }

    @Test
    fun getDownloadStore() {
        assertThat(chain.downloadStore).isEqualTo(store)
    }
}
