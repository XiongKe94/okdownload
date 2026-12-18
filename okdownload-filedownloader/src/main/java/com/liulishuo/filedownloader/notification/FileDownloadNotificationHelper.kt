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

import android.util.SparseArray
import com.liulishuo.filedownloader.model.FileDownloadStatus

/**
 * The helper for notifications with downloading tasks. You also can think this is the notifications
 * manager.
 *
 * @see BaseNotificationItem
 * @see FileDownloadNotificationListener
 */
class FileDownloadNotificationHelper<T : BaseNotificationItem> {

    private val notificationArray = SparseArray<T>()

    /**
     * Get [BaseNotificationItem] by the download id.
     *
     * @param id The download id.
     */
    operator fun get(id: Int): T? = notificationArray.get(id)

    operator fun contains(id: Int): Boolean = get(id) != null

    /**
     * Remove the [BaseNotificationItem] by the download id.
     *
     * @param id The download id.
     * @return The removed [BaseNotificationItem].
     */
    fun remove(id: Int): T? {
        val n = get(id)
        if (n != null) {
            notificationArray.remove(id)
            return n
        }

        return null
    }

    /**
     * Input a [BaseNotificationItem].
     */
    fun add(notification: T) {
        notificationArray.remove(notification.id)
        notificationArray.put(notification.id, notification)
    }

    /**
     * Show the notification with the exact progress.
     *
     * @param id    The download id.
     * @param sofar The downloaded bytes so far.
     * @param total The total bytes of this task.
     */
    fun showProgress(id: Int, sofar: Int, total: Int) {
        val notification = get(id) ?: return

        notification.updateStatus(FileDownloadStatus.progress.toInt())
        notification.update(sofar, total)
    }

    /**
     * Show the notification with indeterminate progress.
     *
     * @param id     The download id.
     * @param status [FileDownloadStatus]
     */
    fun showIndeterminate(id: Int, status: Int) {
        val notification: BaseNotificationItem = get(id) ?: return

        notification.updateStatus(status)
        notification.show(false)
    }

    /**
     * Cancel the notification by notification id.
     *
     * @param id The download id.
     */
    fun cancel(id: Int) {
        val notification: BaseNotificationItem = remove(id) ?: return

        notification.cancel()
    }

    /**
     * Clear and cancel all notifications which inside this helper [notificationArray].
     */
    fun clear() {
        val cloneArray: SparseArray<T> = notificationArray.clone()
        notificationArray.clear()

        for (i in 0 until cloneArray.size()) {
            val n: BaseNotificationItem = cloneArray.get(cloneArray.keyAt(i))
            n.cancel()
        }
    }
}
