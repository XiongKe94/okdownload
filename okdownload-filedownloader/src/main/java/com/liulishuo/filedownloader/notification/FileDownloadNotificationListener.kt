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

import com.liulishuo.filedownloader.BaseDownloadTask
import com.liulishuo.filedownloader.FileDownloadList
import com.liulishuo.filedownloader.FileDownloadListener

/**
 * The listener of the notification with the task.
 *
 * @see FileDownloadNotificationHelper
 * @see BaseNotificationItem
 */
abstract class FileDownloadNotificationListener(
    val helper: FileDownloadNotificationHelper<*>
) : FileDownloadListener() {

    fun addNotificationItem(downloadId: Int) {
        if (downloadId == 0) {
            return
        }

        val task = FileDownloadList.impl[downloadId]
        if (task != null) {
            addNotificationItem(task.origin)
        }
    }

    fun addNotificationItem(task: BaseDownloadTask) {
        if (disableNotification(task)) {
            return
        }

        val n = create(task)
        if (n != null) {
            // The helper is held with an erased item type, as the raw type was in Java.
            @Suppress("UNCHECKED_CAST")
            (helper as FileDownloadNotificationHelper<BaseNotificationItem>).add(n)
        }
    }

    /**
     * The notification item with the `task` is told to destroy.
     *
     * @param task The task used to identify the will be destroyed notification item.
     */
    fun destroyNotification(task: BaseDownloadTask) {
        if (disableNotification(task)) {
            return
        }

        helper.showIndeterminate(task.id, task.status.toInt())

        val n = helper.remove(task.id)
        if (!interceptCancel(task, n) && n != null) {
            n.cancel()
        }
    }

    fun showIndeterminate(task: BaseDownloadTask) {
        if (disableNotification(task)) {
            return
        }

        helper.showIndeterminate(task.id, task.status.toInt())
    }

    @Suppress("UNUSED_PARAMETER")
    fun showProgress(task: BaseDownloadTask, soFarBytes: Int, totalBytes: Int) {
        if (disableNotification(task)) {
            return
        }

        helper.showProgress(task.id, task.smallFileSoFarBytes, task.smallFileTotalBytes)
    }

    /**
     * @param task The task used to bind with the will be created notification item.
     * @return The notification item is related with the `task`.
     */
    protected abstract fun create(task: BaseDownloadTask): BaseNotificationItem?

    /**
     * @param task             The task.
     * @param notificationItem The notification item.
     * @return `true` if you want to survive the notification item, and we will don't  cancel
     * the relate notification from the notification panel when the relate task is finished,
     * `false` otherwise.
     *
     * **Default:** `false`
     * @see destroyNotification
     */
    protected open fun interceptCancel(
        task: BaseDownloadTask,
        notificationItem: BaseNotificationItem?
    ): Boolean = false

    /**
     * @param task The task.
     * @return `true` if you want to disable the internal notification lifecycle, and in this
     * case all method about the notification will be invalid, `false` otherwise.
     *
     * **Default:** `false`
     */
    protected open fun disableNotification(task: BaseDownloadTask): Boolean = false

    override fun pending(task: BaseDownloadTask, soFarBytes: Int, totalBytes: Int) {
        addNotificationItem(task)
        showIndeterminate(task)
    }

    override fun started(task: BaseDownloadTask) {
        super.started(task)
        showIndeterminate(task)
    }

    override fun progress(task: BaseDownloadTask, soFarBytes: Int, totalBytes: Int) {
        showProgress(task, soFarBytes, totalBytes)
    }

    override fun retry(task: BaseDownloadTask, ex: Throwable?, retryingTimes: Int, soFarBytes: Int) {
        super.retry(task, ex, retryingTimes, soFarBytes)
        showIndeterminate(task)
    }

    override fun blockComplete(task: BaseDownloadTask) {}

    override fun completed(task: BaseDownloadTask) {
        destroyNotification(task)
    }

    override fun paused(task: BaseDownloadTask, soFarBytes: Int, totalBytes: Int) {
        destroyNotification(task)
    }

    override fun error(task: BaseDownloadTask, e: Throwable) {
        destroyNotification(task)
    }

    override fun warn(task: BaseDownloadTask) {}
}
