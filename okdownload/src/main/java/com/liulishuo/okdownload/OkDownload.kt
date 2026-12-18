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

import android.annotation.SuppressLint
import android.content.Context
import androidx.annotation.RestrictTo
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.breakpoint.BreakpointStore
import com.liulishuo.okdownload.core.breakpoint.DownloadStore
import com.liulishuo.okdownload.core.connection.DownloadConnection
import com.liulishuo.okdownload.core.dispatcher.CallbackDispatcher
import com.liulishuo.okdownload.core.dispatcher.DownloadDispatcher
import com.liulishuo.okdownload.core.download.DownloadStrategy
import com.liulishuo.okdownload.core.file.DownloadOutputStream
import com.liulishuo.okdownload.core.file.DownloadUriOutputStream
import com.liulishuo.okdownload.core.file.ProcessFileStrategy

class OkDownload internal constructor(
    val context: Context,
    val downloadDispatcher: DownloadDispatcher,
    val callbackDispatcher: CallbackDispatcher,
    store: DownloadStore,
    val connectionFactory: DownloadConnection.Factory,
    val outputStreamFactory: DownloadOutputStream.Factory,
    val processFileStrategy: ProcessFileStrategy,
    val downloadStrategy: DownloadStrategy
) {

    // The dispatcher and the public breakpointStore must share the same (remit-wrapped) store,
    // otherwise RemitStoreOnSQLite.setRemitToDBDelayMillis can never find it (upstream #500).
    private val downloadStore: DownloadStore = Util.createRemitDatabase(store)

    val breakpointStore: BreakpointStore = downloadStore

    var monitor: DownloadMonitor? = null

    init {
        downloadDispatcher.setDownloadStore(downloadStore)
    }

    class Builder(context: Context) {
        private var downloadDispatcher: DownloadDispatcher? = null
        private var callbackDispatcher: CallbackDispatcher? = null
        private var downloadStore: DownloadStore? = null
        private var connectionFactory: DownloadConnection.Factory? = null
        private var processFileStrategy: ProcessFileStrategy? = null
        private var downloadStrategy: DownloadStrategy? = null
        private var outputStreamFactory: DownloadOutputStream.Factory? = null
        private var monitor: DownloadMonitor? = null
        private val context: Context = context.applicationContext

        fun downloadDispatcher(downloadDispatcher: DownloadDispatcher?): Builder {
            this.downloadDispatcher = downloadDispatcher
            return this
        }

        fun callbackDispatcher(callbackDispatcher: CallbackDispatcher?): Builder {
            this.callbackDispatcher = callbackDispatcher
            return this
        }

        fun downloadStore(downloadStore: DownloadStore?): Builder {
            this.downloadStore = downloadStore
            return this
        }

        fun connectionFactory(connectionFactory: DownloadConnection.Factory?): Builder {
            this.connectionFactory = connectionFactory
            return this
        }

        fun outputStreamFactory(outputStreamFactory: DownloadOutputStream.Factory?): Builder {
            this.outputStreamFactory = outputStreamFactory
            return this
        }

        fun processFileStrategy(processFileStrategy: ProcessFileStrategy?): Builder {
            this.processFileStrategy = processFileStrategy
            return this
        }

        fun downloadStrategy(downloadStrategy: DownloadStrategy?): Builder {
            this.downloadStrategy = downloadStrategy
            return this
        }

        fun monitor(monitor: DownloadMonitor?): Builder {
            this.monitor = monitor
            return this
        }

        fun build(): OkDownload {
            val downloadDispatcher = downloadDispatcher ?: DownloadDispatcher()
            this.downloadDispatcher = downloadDispatcher

            val callbackDispatcher = callbackDispatcher ?: CallbackDispatcher()
            this.callbackDispatcher = callbackDispatcher

            val downloadStore = downloadStore ?: Util.createDefaultDatabase(context)
            this.downloadStore = downloadStore

            val connectionFactory = connectionFactory ?: Util.createDefaultConnectionFactory()
            this.connectionFactory = connectionFactory

            val outputStreamFactory = outputStreamFactory ?: DownloadUriOutputStream.Factory()
            this.outputStreamFactory = outputStreamFactory

            val processFileStrategy = processFileStrategy ?: ProcessFileStrategy()
            this.processFileStrategy = processFileStrategy

            val downloadStrategy = downloadStrategy ?: DownloadStrategy()
            this.downloadStrategy = downloadStrategy

            val okDownload = OkDownload(
                context, downloadDispatcher, callbackDispatcher,
                downloadStore, connectionFactory, outputStreamFactory, processFileStrategy,
                downloadStrategy
            )

            okDownload.monitor = monitor

            Util.d(
                "OkDownload", "downloadStore[" + downloadStore + "] connectionFactory[" +
                    connectionFactory
            )
            return okDownload
        }
    }

    companion object {
        @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        @set:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        @SuppressLint("StaticFieldLeak")
        @Volatile
        var singleton: OkDownload? = null

        fun with(): OkDownload {
            if (singleton == null) {
                synchronized(OkDownload::class.java) {
                    if (singleton == null) {
                        val context = OkDownloadProvider.context
                            ?: throw IllegalStateException("context == null")
                        singleton = Builder(context).build()
                    }
                }
            }
            return singleton!!
        }

        fun setSingletonInstance(okDownload: OkDownload) {
            if (singleton != null) {
                throw IllegalArgumentException("OkDownload must be null.")
            }

            synchronized(OkDownload::class.java) {
                if (singleton != null) {
                    throw IllegalArgumentException("OkDownload must be null.")
                }
                singleton = okDownload
            }
        }
    }
}
