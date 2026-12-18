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

import androidx.annotation.RestrictTo
import androidx.annotation.VisibleForTesting
import com.liulishuo.filedownloader.message.MessageSnapshot
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.core.Util

/**
 * Storing all tasks in processing in the Main-Process.
 */
class FileDownloadList internal constructor() {

    @VisibleForTesting
    val list: ArrayList<DownloadTaskAdapter> = ArrayList()

    operator fun get(id: Int): BaseDownloadTask.IRunningTask? {
        synchronized(list) {
            for (task in list) {
                if (task.`is`(id)) {
                    val downloadTaskAdapter = task.origin as DownloadTaskAdapter
                    if (OkDownload.with().downloadDispatcher
                            .isRunning(downloadTaskAdapter.downloadTask)
                    ) {
                        return task
                    }
                }
            }
        }
        return null
    }

    @RestrictTo(RestrictTo.Scope.LIBRARY)
    fun getByFileDownloadListener(
        fileDownloadListener: FileDownloadListener?
    ): List<DownloadTaskAdapter> {
        val tasks: MutableList<DownloadTaskAdapter> = ArrayList()
        synchronized(list) {
            for (downloadTaskAdapter in list) {
                if (downloadTaskAdapter.listener != null
                    && downloadTaskAdapter.listener === fileDownloadListener
                ) {
                    tasks.add(downloadTaskAdapter)
                }
            }
        }
        return tasks
    }

    /**
     * @param willRemoveDownload will be remove
     */
    @Deprecated("Use remove(DownloadTaskAdapter) instead.")
    @Suppress("UNUSED_PARAMETER")
    fun remove(
        willRemoveDownload: BaseDownloadTask.IRunningTask?,
        snapshot: MessageSnapshot?
    ): Boolean {
        if (willRemoveDownload == null) return false
        val downloadTaskAdapter = willRemoveDownload.origin as DownloadTaskAdapter
        return remove(downloadTaskAdapter)
    }

    fun remove(downloadTaskAdapter: DownloadTaskAdapter): Boolean {
        Util.d(TAG, "remove task: " + downloadTaskAdapter.id)
        // guarded like every other access of list (upstream PR #493)
        synchronized(list) {
            return list.remove(downloadTaskAdapter)
        }
    }

    /**
     * This method generally used for enqueuing the task which will be assembled by a queue.
     *
     * @see BaseDownloadTask.InQueueTask.enqueue
     */
    @RestrictTo(RestrictTo.Scope.LIBRARY)
    fun addQueueTask(task: DownloadTaskAdapter) {
        if (task.isMarkedAdded2List) {
            Util.w(TAG, "queue task: $task has been marked")
            return
        }

        synchronized(list) {
            task.markAdded2List()
            task.insureAssembleDownloadTask()
            list.add(task)
            Util.d(TAG, "add list in all " + task + " " + list.size)
        }
    }

    fun addIndependentTask(task: DownloadTaskAdapter) {
        if (task.isMarkedAdded2List) {
            Util.w(TAG, "independent task: " + task.id + " has been added to queue")
            return
        }

        synchronized(list) {
            task.setAttachKeyDefault()
            task.markAdded2List()
            list.add(task)
            Util.d(TAG, "add independent task: " + task.id)
        }
    }

    @RestrictTo(RestrictTo.Scope.LIBRARY)
    fun assembleTasksToStart(listener: FileDownloadListener): List<DownloadTaskAdapter> {
        val targetList: MutableList<DownloadTaskAdapter> = ArrayList()
        synchronized(list) {
            // Prevent size changing
            for (task in list) {
                if (task.listener === listener && !task.isAttached) {
                    task.setAttachKeyByQueue(listener.hashCode())
                    targetList.add(task)
                }
            }
            return targetList
        }
    }

    companion object {
        private const val TAG = "FileDownloadList"

        @Volatile
        private var singleton: FileDownloadList? = null

        val impl: FileDownloadList
            get() {
                singleton?.let { return it }
                synchronized(FileDownloadList::class.java) {
                    return singleton ?: FileDownloadList().also { singleton = it }
                }
            }

        fun setSingleton(singleton: FileDownloadList?) {
            this.singleton = singleton
        }
    }
}
