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

import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.TestUtils.mockOkDownload
import com.liulishuo.okdownload.core.connection.DownloadConnection
import com.liulishuo.okdownload.core.download.DownloadChain
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.eq
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class CallServerInterceptorTest {

    private lateinit var serverInterceptor: CallServerInterceptor

    @Mock
    private lateinit var chain: DownloadChain

    @Mock
    private lateinit var connection: DownloadConnection

    @Mock
    private lateinit var task: DownloadTask

    companion object {
        @BeforeClass
        @JvmStatic
        fun setupClass() {
            mockOkDownload()
        }
    }

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        serverInterceptor = CallServerInterceptor()
        whenever(chain.getConnectionOrCreate()).thenReturn(connection)
        whenever(chain.task).thenReturn(task)
    }

    @Test
    fun interceptConnect() {
        serverInterceptor.interceptConnect(chain)

        val downloadStrategy = OkDownload.with().downloadStrategy
        verify(downloadStrategy).inspectNetworkOnWifi(eq(task))
        verify(downloadStrategy).inspectNetworkAvailable()
    }
}
