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

package com.liulishuo.filedownloader.status

import com.liulishuo.filedownloader.model.FileDownloadStatus
import com.liulishuo.filedownloader.util.FileDownloadUtils
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.StatusUtil

class StatusAssist {

    private var lastStatus: Byte = FileDownloadStatus.INVALID_STATUS

    @get:Synchronized
    @set:Synchronized
    var downloadTask: DownloadTask? = null

    val status: Byte
        @Synchronized get() {
            val task = downloadTask ?: return lastStatus
            val okDownloadStatus = StatusUtil.getStatus(task)
            lastStatus = convert(okDownloadStatus)
            return lastStatus
        }

    @Synchronized
    private fun convert(status: StatusUtil.Status): Byte =
        FileDownloadUtils.convertDownloadStatus(status)

    val isUsing: Boolean
        @Synchronized get() = status != FileDownloadStatus.INVALID_STATUS

    val isOver: Boolean
        @Synchronized get() = FileDownloadStatus.isOver(status.toInt())
}
