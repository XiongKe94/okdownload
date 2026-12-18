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
import com.liulishuo.okdownload.core.breakpoint.BreakpointStoreOnCache
import com.liulishuo.okdownload.core.breakpoint.DownloadStore
import com.liulishuo.okdownload.core.connection.DownloadConnection
import com.liulishuo.okdownload.core.connection.DownloadUrlConnection
import com.liulishuo.okdownload.core.dispatcher.CallbackDispatcher
import com.liulishuo.okdownload.core.dispatcher.DownloadDispatcher
import com.liulishuo.okdownload.core.download.DownloadStrategy
import com.liulishuo.okdownload.core.file.DownloadOutputStream
import com.liulishuo.okdownload.core.file.ProcessFileStrategy
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.same
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class OkDownloadTest {

    @Test(expected = IllegalArgumentException::class)
    fun setSingleInstance_onlyOnceValid() {
        val okDownload: OkDownload = mock()
        OkDownload.setSingletonInstance(okDownload)

        assertThat(OkDownload.with()).isEqualTo(okDownload)

        // second time
        OkDownload.setSingletonInstance(mock())
    }

    @Test
    fun create_NoParam() {
        val builder = OkDownload.Builder(RuntimeEnvironment.getApplication())
        val okDownload = builder.build()

        assertThat(okDownload.downloadDispatcher).isInstanceOf(DownloadDispatcher::class.java)
        assertThat(okDownload.callbackDispatcher).isInstanceOf(CallbackDispatcher::class.java)
        assertThat(okDownload.breakpointStore).isInstanceOf(BreakpointStoreOnCache::class.java)
        assertThat(okDownload.connectionFactory)
            .isInstanceOf(DownloadUrlConnection.Factory::class.java)
        assertThat(okDownload.outputStreamFactory)
            .isInstanceOf(DownloadOutputStream.Factory::class.java)
        assertThat(okDownload.processFileStrategy).isInstanceOf(ProcessFileStrategy::class.java)
        assertThat(okDownload.downloadStrategy).isInstanceOf(DownloadStrategy::class.java)
    }

    @Test
    fun create_WithParam() {
        val mockDownloadDispatcher: DownloadDispatcher = mock()
        val mockCallbackDispatcher: CallbackDispatcher = mock()
        val mockDownloadStore: DownloadStore = mock()
        val mockConnectionFactory: DownloadConnection.Factory = mock()
        val mockOutputFactory: DownloadOutputStream.Factory = mock()
        val mockProcessFileStrategy: ProcessFileStrategy = mock()
        val mockDownloadStrategy: DownloadStrategy = mock()
        val mockMonitor: DownloadMonitor = mock()

        val builder = OkDownload.Builder(RuntimeEnvironment.getApplication())
            .downloadDispatcher(mockDownloadDispatcher)
            .callbackDispatcher(mockCallbackDispatcher)
            .downloadStore(mockDownloadStore)
            .connectionFactory(mockConnectionFactory)
            .outputStreamFactory(mockOutputFactory)
            .processFileStrategy(mockProcessFileStrategy)
            .downloadStrategy(mockDownloadStrategy)
            .monitor(mockMonitor)

        val okDownload = builder.build()

        assertThat(okDownload.downloadDispatcher).isEqualTo(mockDownloadDispatcher)
        assertThat(okDownload.callbackDispatcher).isEqualTo(mockCallbackDispatcher)
        assertThat(okDownload.breakpointStore).isEqualTo(mockDownloadStore)
        assertThat(okDownload.connectionFactory).isEqualTo(mockConnectionFactory)
        assertThat(okDownload.outputStreamFactory).isEqualTo(mockOutputFactory)
        assertThat(okDownload.processFileStrategy).isEqualTo(mockProcessFileStrategy)
        assertThat(okDownload.downloadStrategy).isEqualTo(mockDownloadStrategy)
        assertThat(okDownload.monitor).isEqualTo(mockMonitor)
    }

    @Test(expected = IllegalStateException::class)
    fun with_noValidContext() {
        OkDownloadProvider.context = null
        OkDownload.singleton = null

        OkDownload.with()
    }

    @Test
    fun with_valid() {
        val context: Context = mock()
        whenever(context.applicationContext).thenReturn(context)
        OkDownloadProvider.context = context
        OkDownload.singleton = null

        assertThat(OkDownload.with()).isNotNull()
    }

    @Test
    fun create_remitStore_sharedByBreakpointStoreAndDispatcher() {
        // upstream #500: breakpointStore used to be the raw store, while only the dispatcher got
        // the remit wrapper.
        val remitStore = BreakpointStoreOnCache()
        val dispatcher: DownloadDispatcher = mock()

        val okDownload = OkDownload.Builder(RuntimeEnvironment.getApplication())
            .downloadDispatcher(dispatcher)
            .downloadStore(RemitCapableStore(remitStore))
            .build()

        assertThat(okDownload.breakpointStore).isSameAs(remitStore)
        verify(dispatcher).setDownloadStore(same(remitStore))
    }

    class RemitCapableStore(private val remit: DownloadStore) :
        DownloadStore by BreakpointStoreOnCache() {
        @Suppress("unused") // found reflectively by Util.createRemitDatabase
        fun createRemitSelf(): DownloadStore = remit
    }
}
