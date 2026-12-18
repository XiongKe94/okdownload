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
import com.liulishuo.okdownload.TestUtils.mockOkDownload
import com.liulishuo.okdownload.core.download.DownloadCache
import com.liulishuo.okdownload.core.download.DownloadChain
import com.liulishuo.okdownload.core.file.MultiPointOutputStream
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.InputStream

class FetchDataInterceptorTest {
    @Mock
    private lateinit var inputStream: InputStream

    @Mock
    private lateinit var outputStream: MultiPointOutputStream

    @Mock
    private lateinit var task: DownloadTask

    @Mock
    private lateinit var chain: DownloadChain

    private lateinit var interceptor: FetchDataInterceptor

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

        interceptor = FetchDataInterceptor(0, inputStream, outputStream, task)
        whenever(chain.cache).thenReturn(mock<DownloadCache>())
        whenever(chain.task).thenReturn(task)
    }

    @Test
    fun interceptFetch() {
        val dispatcher = OkDownload.with().callbackDispatcher

        doReturn(10).whenever(inputStream).read(any<ByteArray>())
        doReturn(true).whenever(dispatcher).isFetchProcessMoment(task)

        interceptor.interceptFetch(chain)

        val downloadStrategy = OkDownload.with().downloadStrategy
        verify(downloadStrategy).inspectNetworkOnWifi(eq(task))
        verify(chain).increaseCallbackBytes(10L)
        verify(chain).flushNoCallbackIncreaseBytes()
        verify(outputStream).write(eq(0), any(), eq(10))
    }
}
