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

import com.liulishuo.filedownloader.util.FileDownloadUtils
import com.liulishuo.okdownload.DownloadMonitor
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause

/**
 * The FileDownloader global monitor, monitor the begin、over for all tasks.
 *
 * @see BaseDownloadTask.LifeCycleCallback.onBegin
 * @see BaseDownloadTask.LifeCycleCallback.onOver
 * @see BaseDownloadTask.start
 * @see FileDownloader.start
 */
object FileDownloadMonitor {

    private var monitorAdapter: DownloadMonitorAdapter? = null

    fun setGlobalMonitor(monitor: IMonitor) {
        monitorAdapter = DownloadMonitorAdapter(monitor)
    }

    fun releaseGlobalMonitor() {
        monitorAdapter = null
    }

    /**
     * The global monitor, `null` if none is set (as in FileDownloader 1.7.7). It used to throw
     * [NullPointerException] in that case, which also raced with [releaseGlobalMonitor] between
     * an [isValid] check and the read (upstream #468).
     */
    val monitor: IMonitor? get() = monitorAdapter?.callbackMonitor

    internal val downloadMonitor: DownloadMonitor? get() = monitorAdapter

    // The callback monitor of a set adapter is never null.
    val isValid: Boolean get() = downloadMonitor != null

    internal class DownloadMonitorAdapter(val callbackMonitor: IMonitor) : DownloadMonitor, IMonitor {

        override fun taskStart(task: DownloadTask) {
            val downloadTaskAdapter = FileDownloadUtils.findDownloadTaskAdapter(task)
            if (downloadTaskAdapter != null) {
                onTaskBegin(downloadTaskAdapter)
            }
        }

        override fun taskDownloadFromBreakpoint(task: DownloadTask, info: BreakpointInfo) {
            taskDownloadFromBeginning(task, info, null)
        }

        override fun taskDownloadFromBeginning(
            task: DownloadTask,
            info: BreakpointInfo,
            cause: ResumeFailedCause?
        ) {
            val downloadTaskAdapter = FileDownloadUtils.findDownloadTaskAdapter(task)
            if (downloadTaskAdapter != null) {
                onRequestStart(downloadTaskAdapter)
                onTaskStarted(downloadTaskAdapter)
            }
        }

        override fun taskEnd(task: DownloadTask, cause: EndCause, realCause: Exception?) {
            val downloadTaskAdapter = FileDownloadUtils.findDownloadTaskAdapter(task)
            if (downloadTaskAdapter != null) {
                onTaskOver(downloadTaskAdapter)
            }
        }

        // FileDownloadMonitor
        override fun onRequestStart(count: Int, serial: Boolean, lis: FileDownloadListener?) {
            callbackMonitor.onRequestStart(count, serial, lis)
        }

        override fun onRequestStart(task: BaseDownloadTask) {
            callbackMonitor.onRequestStart(task)
        }

        override fun onTaskBegin(task: BaseDownloadTask) {
            callbackMonitor.onTaskBegin(task)
        }

        override fun onTaskStarted(task: BaseDownloadTask) {
            callbackMonitor.onTaskStarted(task)
        }

        override fun onTaskOver(task: BaseDownloadTask) {
            callbackMonitor.onTaskOver(task)
        }
    }

    /**
     * The interface used to monitor all tasks's status change in the FileDownloader.
     *
     * All method in this interface will be invoked synchronous, recommend don't to hold the thread
     * of invoking the method.
     *
     * @see FileDownloadMonitor.setGlobalMonitor
     */
    interface IMonitor {
        /**
         * Request to start multi-tasks manually.
         *
         * @param count  The count of tasks will start.
         * @param serial Tasks will be started in serial or parallel.
         * @param lis    The listener.
         */
        fun onRequestStart(count: Int, serial: Boolean, lis: FileDownloadListener?)

        /**
         * Request to start a task.
         *
         * @param task The task will start.
         */
        fun onRequestStart(task: BaseDownloadTask)

        /**
         * The method will be invoked when the task in the internal is beginning.
         *
         * @param task The task is received to start internally.
         */
        fun onTaskBegin(task: BaseDownloadTask)

        /**
         * The method will be invoked when the download runnable of the task has started running.
         *
         * @param task The task finish pending and start download runnable.
         */
        fun onTaskStarted(task: BaseDownloadTask)

        /**
         * The method will be invoked when the task in the internal is over.
         *
         * @param task The task is over.
         */
        fun onTaskOver(task: BaseDownloadTask)
    }
}
