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


package com.liulishuo.okdownload

import android.content.Context
import android.net.Uri
import org.robolectric.RuntimeEnvironment
import com.liulishuo.okdownload.core.breakpoint.BlockInfo
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.breakpoint.BreakpointStore
import com.liulishuo.okdownload.core.connection.DownloadConnection
import com.liulishuo.okdownload.core.dispatcher.CallbackDispatcher
import com.liulishuo.okdownload.core.dispatcher.DownloadDispatcher
import com.liulishuo.okdownload.core.download.DownloadCache
import com.liulishuo.okdownload.core.download.DownloadChain
import com.liulishuo.okdownload.core.download.DownloadStrategy
import com.liulishuo.okdownload.core.file.DownloadOutputStream
import com.liulishuo.okdownload.core.file.ProcessFileStrategy
import org.assertj.core.api.Assertions.assertThat
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.whenever
import java.io.File
import java.io.IOException

object TestUtils {
    @JvmStatic
    @Throws(IOException::class)
    fun mockOkDownload() {
        val mockOkDownload: OkDownload = mock()
        OkDownload.singleton = mockOkDownload

        val store: BreakpointStore = mock()
        whenever(store.update(any())).thenReturn(true)
        whenever(mockOkDownload.breakpointStore).thenReturn(store)

        val strategy: DownloadStrategy = mock()
        whenever(mockOkDownload.downloadStrategy).thenReturn(strategy)
        whenever(strategy.resumeAvailableResponseCheck(any(), any(), any()))
            .thenReturn(mock())

        whenever(mockOkDownload.downloadDispatcher).thenReturn(mock())

        val callbackDispatcher: CallbackDispatcher = mock()
        doReturn(mock<DownloadListener>()).whenever(callbackDispatcher).dispatch()
        whenever(mockOkDownload.callbackDispatcher).thenReturn(callbackDispatcher)

        val connectionFactory: DownloadConnection.Factory = mock()
        doReturn(mock<DownloadConnection>()).whenever(connectionFactory).create(any())
        whenever(mockOkDownload.connectionFactory).thenReturn(connectionFactory)

        val fileStrategy = spy(ProcessFileStrategy())
        whenever(mockOkDownload.processFileStrategy).thenReturn(fileStrategy)
        doNothing().whenever(fileStrategy).discardProcess(any())

        val outputStreamFactory: DownloadOutputStream.Factory = mock()
        whenever(mockOkDownload.outputStreamFactory).thenReturn(outputStreamFactory)
        doReturn(mock<DownloadOutputStream>()).whenever(outputStreamFactory)
            .create(any<Context>(), any<Uri>(), any())
    }

    @JvmStatic
    fun initProvider() {
        OkDownloadProvider.context = RuntimeEnvironment.getApplication()
    }

    @JvmStatic
    @Throws(IOException::class)
    fun mockDownloadChain(): DownloadChain {
        val mockChain: DownloadChain = mock()
        doReturn(mock<DownloadConnection.Connected>()).whenever(mockChain).processConnect()

        val mockCache: DownloadCache = mock()
        whenever(mockCache.isInterrupt).thenReturn(false)
        whenever(mockChain.cache).thenReturn(mockCache)
        val info: BreakpointInfo = mock()
        whenever(info.getBlock(0)).thenReturn(mock<BlockInfo>())
        whenever(mockChain.info).thenReturn(info)
        whenever(mockChain.task).thenReturn(mock<DownloadTask>())
        whenever(mockChain.getConnectionOrCreate()).thenReturn(mock<DownloadConnection>())

        return mockChain
    }

    @JvmStatic
    fun assertFile(actual: File?): AssertFile = AssertFile(actual)

    class AssertFile(val actual: File?) {
        fun isEqualTo(expected: File?) {
            assertThat(actual!!.absolutePath).isEqualTo(expected!!.absolutePath)
        }
    }
}
