/*
 * Copyright (c) 2015 LingoChamp Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.liulishuo.okdownload

import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.breakpoint.BreakpointStoreOnCache
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.listener.DownloadListener2
import com.liulishuo.okdownload.core.listener.DownloadListenerBunch
import java.util.concurrent.Executor
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * The serial queue, what used to dynamically increase tasks, and tasks in the queue will
 * automatically start download one by one.
 */
class DownloadSerialQueue internal constructor(
    listener: DownloadListener?,
    private val taskList: ArrayList<DownloadTask>
) : DownloadListener2(), Runnable {

    @VisibleForTesting
    @Volatile
    var shutedDown = false

    @VisibleForTesting
    @Volatile
    var looping = false

    @VisibleForTesting
    @Volatile
    var paused = false

    @VisibleForTesting
    @Volatile
    var runningTask: DownloadTask? = null

    @VisibleForTesting
    var listenerBunch: DownloadListenerBunch = DownloadListenerBunch.Builder()
        .append(this)
        .append(listener).build()

    constructor() : this(null)

    constructor(listener: DownloadListener?) : this(listener, ArrayList<DownloadTask>())

    fun setListener(listener: DownloadListener?) {
        listenerBunch = DownloadListenerBunch.Builder()
            .append(this)
            .append(listener).build()
    }

    /**
     * Enqueues the given task sometime in the serial queue. If the `task` is in the head of
     * the serial queue, the `task` will be started automatically.
     */
    @Synchronized
    fun enqueue(task: DownloadTask) {
        taskList.add(task)
        taskList.sort()

        if (!paused && !looping) {
            looping = true
            startNewLooper()
        }
    }

    /**
     * Pause the queue.
     *
     * @see resume
     */
    @Synchronized
    fun pause() {
        if (paused) {
            Util.w(
                TAG, "require pause this queue(remain " + taskList.size + "), but" +
                    "it has already been paused"
            )
            return
        }
        paused = true

        val runningTask = runningTask
        if (runningTask != null) {
            runningTask.cancel()
            taskList.add(0, runningTask)
            this.runningTask = null
        }
    }

    /**
     * Resume the queue if the queue is paused.
     *
     * @see pause
     */
    @Synchronized
    fun resume() {
        if (!paused) {
            Util.w(
                TAG, "require resume this queue(remain " + taskList.size + "), but it is" +
                    " still running"
            )
            return
        }
        paused = false

        if (taskList.isNotEmpty() && !looping) {
            looping = true
            startNewLooper()
        }
    }

    /**
     * The identify of the working task, if there is task is working, you will receive
     * [ID_INVALID].
     */
    val workingTaskId: Int
        get() = runningTask?.id ?: ID_INVALID

    /**
     * The count of tasks which is waiting on this queue.
     */
    val waitingTaskCount: Int
        get() = taskList.size

    /**
     * Attempts to stop the working task, halts the processing of waiting tasks, and returns a list
     * of the tasks that were awaiting execution. These tasks are drained (removed) from the task
     * queue upon return from this method.
     */
    @Synchronized
    fun shutdown(): Array<DownloadTask> {
        shutedDown = true

        runningTask?.cancel()

        val tasks = taskList.toTypedArray()
        taskList.clear()

        return tasks
    }

    override fun run() {
        while (!shutedDown) {
            var nextTask: DownloadTask
            synchronized(this) {
                if (taskList.isEmpty() || paused) {
                    runningTask = null
                    looping = false
                    return
                }

                nextTask = taskList.removeAt(0)
            }

            nextTask.execute(listenerBunch)
        }
    }

    @VisibleForTesting
    fun startNewLooper() {
        SERIAL_EXECUTOR.execute(this)
    }

    override fun taskStart(task: DownloadTask) {
        runningTask = task
    }

    @Synchronized
    override fun taskEnd(task: DownloadTask, cause: EndCause, realCause: Exception?) {
        if (cause != EndCause.CANCELED && task === runningTask) runningTask = null
    }

    companion object {
        private val SERIAL_EXECUTOR: Executor = ThreadPoolExecutor(
            0,
            Int.MAX_VALUE, 30, TimeUnit.SECONDS, SynchronousQueue(),
            Util.threadFactory("OkDownload DynamicSerial", false)
        )

        const val ID_INVALID = BreakpointStoreOnCache.FIRST_ID - 1
        private const val TAG = "DownloadSerialQueue"
    }
}
