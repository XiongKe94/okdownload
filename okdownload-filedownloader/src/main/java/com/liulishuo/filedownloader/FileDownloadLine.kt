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

package com.liulishuo.filedownloader

import android.app.Notification

/**
 * The FileDownload synchronous line.
 *
 * @see FileDownloader.insureServiceBind
 */
class FileDownloadLine {

    @Deprecated("There is no service in OkDownload.")
    @Suppress("UNUSED_PARAMETER")
    fun startForeground(id: Int, notification: Notification) {
        // do nothing
    }

    /**
     * The [FileDownloader.getSoFar] request.
     */
    fun getSoFar(id: Int): Long = FileDownloader.impl.getSoFar(id)

    /**
     * The [FileDownloader.getTotal] request.
     */
    fun getTotal(id: Int): Long = FileDownloader.impl.getTotal(id)

    /**
     * The [FileDownloader.getStatus] request.
     */
    @Suppress("DEPRECATION")
    fun getStatus(id: Int, path: String?): Byte = FileDownloader.impl.getStatus(id, path)
}
