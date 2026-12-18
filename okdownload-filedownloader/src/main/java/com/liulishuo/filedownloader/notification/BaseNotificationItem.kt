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

package com.liulishuo.filedownloader.notification

import android.app.NotificationManager
import android.content.Context
import com.liulishuo.filedownloader.model.FileDownloadStatus
import com.liulishuo.filedownloader.util.FileDownloadHelper

/**
 * An atom notification item which identify with a downloading task, they have the same downloading
 * Id.
 *
 * @see FileDownloadNotificationHelper
 * @see FileDownloadNotificationListener
 */
abstract class BaseNotificationItem(
    var id: Int,
    var title: String?,
    var desc: String?
) {

    var sofar: Int = 0

    var total: Int = 0

    private var currentStatus: Int = FileDownloadStatus.INVALID_STATUS.toInt()

    /**
     * The status of this notification item, reading it records it as [lastStatus].
     */
    var status: Int
        get() {
            lastStatus = currentStatus
            return currentStatus
        }
        set(value) {
            currentStatus = value
        }

    var lastStatus: Int = FileDownloadStatus.INVALID_STATUS.toInt()
        private set

    val isChanged: Boolean get() = lastStatus != currentStatus

    private var notificationManager: NotificationManager? = null

    fun show(isShowProgress: Boolean) {
        show(isChanged, status, isShowProgress)
    }

    /**
     * @param isShowProgress Whether there is a need to show the progress schedule changes
     */
    abstract fun show(statusChanged: Boolean, status: Int, isShowProgress: Boolean)

    fun update(sofar: Int, total: Int) {
        this.sofar = sofar
        this.total = total
        show(true)
    }

    fun updateStatus(status: Int) {
        this.currentStatus = status
    }

    fun cancel() {
        manager.cancel(id)
    }

    protected open val manager: NotificationManager
        get() = notificationManager
            ?: (FileDownloadHelper.appContext!!.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager).also { notificationManager = it }
}
