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

package com.liulishuo.filedownloader.util

import androidx.annotation.VisibleForTesting
import com.liulishuo.filedownloader.BaseDownloadTask
import com.liulishuo.filedownloader.DownloadTaskAdapter
import com.liulishuo.filedownloader.FileDownloadList
import com.liulishuo.okdownload.DownloadSerialQueue
import com.liulishuo.okdownload.UnifiedListenerManager

/**
 * The serial queue, what used to dynamically increase tasks, and tasks in the queue will
 * automatically start download one by one.
 */
class FileDownloadSerialQueue(
    @get:VisibleForTesting
    val serialQueue: DownloadSerialQueue = DownloadSerialQueue(),
    @get:VisibleForTesting
    val listenerManager: UnifiedListenerManager = UnifiedListenerManager()
) {

    init {
        serialQueue.setListener(listenerManager.hostListener)
    }

    /**
     * Enqueues the given task sometime in the serial queue. If the `task` is in the head of
     * the serial queue, the `task` will be started automatically.
     */
    fun enqueue(task: BaseDownloadTask) {
        val downloadTaskAdapter = task as DownloadTaskAdapter
        downloadTaskAdapter.insureAssembleDownloadTask()
        FileDownloadList.impl.addIndependentTask(downloadTaskAdapter)
        serialQueue.enqueue(downloadTaskAdapter.downloadTask)
        listenerManager.addAutoRemoveListenersWhenTaskEnd(downloadTaskAdapter.id)
        listenerManager.attachListener(
            downloadTaskAdapter.downloadTask,
            downloadTaskAdapter.compatListener!!
        )
    }

    /**
     * Pause the queue.
     *
     * @see resume
     */
    fun pause() {
        serialQueue.pause()
    }

    /**
     * Resume the queue if the queue is paused.
     *
     * @see pause
     */
    fun resume() {
        serialQueue.resume()
    }

    /**
     * The identify of the working task, if there is task is working, you will receive
     * [DownloadSerialQueue.ID_INVALID].
     */
    val workingTaskId: Int get() = serialQueue.workingTaskId

    /**
     * The count of tasks which is waiting on this queue.
     */
    val waitingTaskCount: Int get() = serialQueue.waitingTaskCount

    /**
     * Attempts to stop the working task, halts the processing of waiting tasks, and returns a list
     * of the tasks that were awaiting execution. These tasks are drained (removed) from the task
     * queue upon return from this method.
     */
    fun shutdown(): List<BaseDownloadTask> {
        val tasks = serialQueue.shutdown()
        val notRunningTasks: MutableList<BaseDownloadTask> = ArrayList()
        for (task in tasks) {
            val notRunningTask = FileDownloadUtils.findDownloadTaskAdapter(task)
            if (notRunningTask != null) {
                notRunningTasks.add(notRunningTask)
                FileDownloadList.impl.remove(notRunningTask)
            }
        }
        return notRunningTasks
    }
}
