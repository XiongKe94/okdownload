/*
 * Copyright (c) 2018 LingoChamp Inc.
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

package com.liulishuo.filedownloader.services

import android.content.Context
import com.liulishuo.filedownloader.FileDownloader
import com.liulishuo.filedownloader.connection.DownloadConnectionAdapter
import com.liulishuo.filedownloader.stream.DownloadOutputStreamAdapter
import com.liulishuo.filedownloader.stream.FileDownloadOutputStream
import com.liulishuo.filedownloader.util.FileDownloadHelper
import com.liulishuo.okdownload.OkDownload

/**
 * Params in this class is used in the downloading manager, and would be used for initialize the
 * download manager in the process the downloader service settled on.
 */
class DownloadMgrInitialParams {

    @Suppress("UNUSED_PARAMETER", "DEPRECATION")
    class InitCustomMaker(private val context: Context) {

        private var outputStreamCreator: FileDownloadHelper.OutputStreamCreator? = null
        private var connectionCreator: FileDownloadHelper.ConnectionCreator? = null

        fun idGenerator(idGenerator: FileDownloadHelper.IdGenerator?): InitCustomMaker = this

        fun connectionCountAdapter(
            adapter: FileDownloadHelper.ConnectionCountAdapter?
        ): InitCustomMaker = this

        fun database(maker: FileDownloadHelper.DatabaseCustomMaker?): InitCustomMaker = this

        /**
         * The max thread count in OkDownload thread pool is Integer.MAX,
         * this configuration is useless.
         */
        fun maxNetworkThreadCount(maxNetworkThreadCount: Int): InitCustomMaker = this

        /**
         * Customize the output stream component.
         *
         * If you don't customize the output stream component, we use the result of
         * [com.liulishuo.okdownload.core.file.DownloadUriOutputStream] as the default one.
         *
         * @param creator The output stream creator is used for creating
         *                [FileDownloadOutputStream] which is used to write the input stream
         *                to the file for downloading.
         */
        fun outputStreamCreator(creator: FileDownloadHelper.OutputStreamCreator?): InitCustomMaker {
            this.outputStreamCreator = creator
            return this
        }

        /**
         * Customize the connection component.
         *
         * If you don't customize the connection component, we use
         * [com.liulishuo.okdownload.core.connection.DownloadUrlConnection]
         *
         * @param creator the connection creator will used for create the connection when start
         *                downloading any task in the FileDownloader.
         */
        fun connectionCreator(creator: FileDownloadHelper.ConnectionCreator?): InitCustomMaker {
            this.connectionCreator = creator
            return this
        }

        fun foregroundServiceConfig(config: ForegroundServiceConfig?): InitCustomMaker = this

        fun commit() {
            FileDownloader.setup(context)
            var builder = FileDownloader.okDownloadBuilder(context, null)
            val outputStreamCreator = outputStreamCreator
            if (outputStreamCreator != null) {
                if (builder == null) builder = OkDownload.Builder(context)
                builder.outputStreamFactory(DownloadOutputStreamAdapter.Factory(outputStreamCreator))
            }
            val connectionCreator = connectionCreator
            if (connectionCreator != null) {
                if (builder == null) builder = OkDownload.Builder(context)
                builder.connectionFactory(DownloadConnectionAdapter.Factory(connectionCreator))
            }
            if (builder != null) OkDownload.setSingletonInstance(builder.build())
        }
    }
}
