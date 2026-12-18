/*
 * Copyright (c) 2017 LingoChamp Inc.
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

package com.liulishuo.okdownload.core.dispatcher

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.DownloadListener
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause

// Dispatch callback to listeners
open class CallbackDispatcher {

    // Just transmit to the main looper.
    private val transmit: DownloadListener

    private val uiHandler: Handler

    internal constructor(handler: Handler, transmit: DownloadListener) {
        this.uiHandler = handler
        this.transmit = transmit
    }

    constructor() {
        this.uiHandler = Handler(Looper.getMainLooper())
        this.transmit = DefaultTransmitListener(uiHandler)
    }

    open fun isFetchProcessMoment(task: DownloadTask): Boolean {
        val minInterval = task.minIntervalMillisCallbackProcess.toLong()
        val now = SystemClock.uptimeMillis()
        return minInterval <= 0 ||
            now - DownloadTask.TaskHideWrapper.getLastCallbackProcessTs(task) >= minInterval
    }

    open fun endTasksWithError(
        errorCollection: MutableCollection<DownloadTask>,
        realCause: Exception
    ) {
        if (errorCollection.size <= 0) return

        Util.d(TAG, "endTasksWithError error[" + errorCollection.size + "] realCause: " + realCause)

        val iterator = errorCollection.iterator()
        while (iterator.hasNext()) {
            val task = iterator.next()
            if (!task.isAutoCallbackToUIThread) {
                task.listener.taskEnd(task, EndCause.ERROR, realCause)
                iterator.remove()
            }
        }

        uiHandler.post {
            for (task in errorCollection) {
                task.listener.taskEnd(task, EndCause.ERROR, realCause)
            }
        }
    }

    open fun endTasks(
        completedTaskCollection: MutableCollection<DownloadTask>,
        sameTaskConflictCollection: MutableCollection<DownloadTask>,
        fileBusyCollection: MutableCollection<DownloadTask>
    ) {
        if (completedTaskCollection.size == 0 && sameTaskConflictCollection.size == 0 &&
            fileBusyCollection.size == 0
        ) {
            return
        }

        Util.d(
            TAG, "endTasks completed[" + completedTaskCollection.size +
                "] sameTask[" + sameTaskConflictCollection.size +
                "] fileBusy[" + fileBusyCollection.size + "]"
        )

        if (completedTaskCollection.size > 0) {
            val iterator = completedTaskCollection.iterator()
            while (iterator.hasNext()) {
                val task = iterator.next()
                if (!task.isAutoCallbackToUIThread) {
                    task.listener.taskEnd(task, EndCause.COMPLETED, null)
                    iterator.remove()
                }
            }
        }

        if (sameTaskConflictCollection.size > 0) {
            val iterator = sameTaskConflictCollection.iterator()
            while (iterator.hasNext()) {
                val task = iterator.next()
                if (!task.isAutoCallbackToUIThread) {
                    task.listener.taskEnd(task, EndCause.SAME_TASK_BUSY, null)
                    iterator.remove()
                }
            }
        }

        if (fileBusyCollection.size > 0) {
            val iterator = fileBusyCollection.iterator()
            while (iterator.hasNext()) {
                val task = iterator.next()
                if (!task.isAutoCallbackToUIThread) {
                    task.listener.taskEnd(task, EndCause.FILE_BUSY, null)
                    iterator.remove()
                }
            }
        }

        if (completedTaskCollection.size == 0 && sameTaskConflictCollection.size == 0 &&
            fileBusyCollection.size == 0
        ) {
            return
        }

        uiHandler.post {
            for (task in completedTaskCollection) {
                task.listener.taskEnd(task, EndCause.COMPLETED, null)
            }
            for (task in sameTaskConflictCollection) {
                task.listener.taskEnd(task, EndCause.SAME_TASK_BUSY, null)
            }
            for (task in fileBusyCollection) {
                task.listener.taskEnd(task, EndCause.FILE_BUSY, null)
            }
        }
    }

    open fun endTasksWithCanceled(canceledCollection: MutableCollection<DownloadTask>) {
        if (canceledCollection.size <= 0) return

        Util.d(TAG, "endTasksWithCanceled canceled[" + canceledCollection.size + "]")

        val iterator = canceledCollection.iterator()
        while (iterator.hasNext()) {
            val task = iterator.next()
            if (!task.isAutoCallbackToUIThread) {
                task.listener.taskEnd(task, EndCause.CANCELED, null)
                iterator.remove()
            }
        }

        uiHandler.post {
            for (task in canceledCollection) {
                task.listener.taskEnd(task, EndCause.CANCELED, null)
            }
        }
    }

    open fun dispatch(): DownloadListener = transmit

    @VisibleForTesting
    internal class DefaultTransmitListener(private val uiHandler: Handler) : DownloadListener {

        override fun taskStart(task: DownloadTask) {
            Util.d(TAG, "taskStart: " + task.id)
            inspectTaskStart(task)
            if (task.isAutoCallbackToUIThread) {
                uiHandler.post { task.listener.taskStart(task) }
            } else {
                task.listener.taskStart(task)
            }
        }

        override fun connectTrialStart(
            task: DownloadTask,
            requestHeaderFields: Map<String, List<String>>
        ) {
            Util.d(TAG, "-----> start trial task(" + task.id + ") " + requestHeaderFields)
            if (task.isAutoCallbackToUIThread) {
                uiHandler.post { task.listener.connectTrialStart(task, requestHeaderFields) }
            } else {
                task.listener.connectTrialStart(task, requestHeaderFields)
            }
        }

        override fun connectTrialEnd(
            task: DownloadTask, responseCode: Int,
            responseHeaderFields: Map<String, List<String>>
        ) {
            Util.d(
                TAG, "<----- finish trial task(" + task.id +
                    ") code[" + responseCode + "]" + responseHeaderFields
            )
            if (task.isAutoCallbackToUIThread) {
                uiHandler.post {
                    task.listener.connectTrialEnd(task, responseCode, responseHeaderFields)
                }
            } else {
                task.listener.connectTrialEnd(task, responseCode, responseHeaderFields)
            }
        }

        override fun downloadFromBeginning(
            task: DownloadTask,
            info: BreakpointInfo,
            cause: ResumeFailedCause
        ) {
            Util.d(TAG, "downloadFromBeginning: " + task.id)
            inspectDownloadFromBeginning(task, info, cause)
            if (task.isAutoCallbackToUIThread) {
                uiHandler.post { task.listener.downloadFromBeginning(task, info, cause) }
            } else {
                task.listener.downloadFromBeginning(task, info, cause)
            }
        }

        override fun downloadFromBreakpoint(task: DownloadTask, info: BreakpointInfo) {
            Util.d(TAG, "downloadFromBreakpoint: " + task.id)
            inspectDownloadFromBreakpoint(task, info)
            if (task.isAutoCallbackToUIThread) {
                uiHandler.post { task.listener.downloadFromBreakpoint(task, info) }
            } else {
                task.listener.downloadFromBreakpoint(task, info)
            }
        }

        override fun connectStart(
            task: DownloadTask, blockIndex: Int,
            requestHeaderFields: Map<String, List<String>>
        ) {
            Util.d(
                TAG, "-----> start connection task(" + task.id +
                    ") block(" + blockIndex + ") " + requestHeaderFields
            )
            if (task.isAutoCallbackToUIThread) {
                uiHandler.post { task.listener.connectStart(task, blockIndex, requestHeaderFields) }
            } else {
                task.listener.connectStart(task, blockIndex, requestHeaderFields)
            }
        }

        override fun connectEnd(
            task: DownloadTask, blockIndex: Int,
            responseCode: Int,
            responseHeaderFields: Map<String, List<String>>
        ) {
            Util.d(
                TAG, "<----- finish connection task(" + task.id + ") block(" +
                    blockIndex + ") code[" + responseCode + "]" + responseHeaderFields
            )
            if (task.isAutoCallbackToUIThread) {
                uiHandler.post {
                    task.listener.connectEnd(task, blockIndex, responseCode, responseHeaderFields)
                }
            } else {
                task.listener.connectEnd(task, blockIndex, responseCode, responseHeaderFields)
            }
        }

        override fun fetchStart(task: DownloadTask, blockIndex: Int, contentLength: Long) {
            Util.d(TAG, "fetchStart: " + task.id)
            if (task.isAutoCallbackToUIThread) {
                uiHandler.post { task.listener.fetchStart(task, blockIndex, contentLength) }
            } else {
                task.listener.fetchStart(task, blockIndex, contentLength)
            }
        }

        override fun fetchProgress(task: DownloadTask, blockIndex: Int, increaseBytes: Long) {
            if (task.minIntervalMillisCallbackProcess > 0) {
                DownloadTask.TaskHideWrapper
                    .setLastCallbackProcessTs(task, SystemClock.uptimeMillis())
            }

            if (task.isAutoCallbackToUIThread) {
                uiHandler.post { task.listener.fetchProgress(task, blockIndex, increaseBytes) }
            } else {
                task.listener.fetchProgress(task, blockIndex, increaseBytes)
            }
        }

        override fun fetchEnd(task: DownloadTask, blockIndex: Int, contentLength: Long) {
            Util.d(TAG, "fetchEnd: " + task.id)
            if (task.isAutoCallbackToUIThread) {
                uiHandler.post { task.listener.fetchEnd(task, blockIndex, contentLength) }
            } else {
                task.listener.fetchEnd(task, blockIndex, contentLength)
            }
        }

        override fun taskEnd(task: DownloadTask, cause: EndCause, realCause: Exception?) {
            if (cause == EndCause.ERROR) {
                // only care about error.
                Util.d(TAG, "taskEnd: " + task.id + " " + cause + " " + realCause)
            }
            inspectTaskEnd(task, cause, realCause)
            if (task.isAutoCallbackToUIThread) {
                uiHandler.post { task.listener.taskEnd(task, cause, realCause) }
            } else {
                task.listener.taskEnd(task, cause, realCause)
            }
        }

        fun inspectDownloadFromBreakpoint(task: DownloadTask, info: BreakpointInfo) {
            val monitor = OkDownload.with().monitor
            monitor?.taskDownloadFromBreakpoint(task, info)
        }

        fun inspectDownloadFromBeginning(
            task: DownloadTask,
            info: BreakpointInfo,
            cause: ResumeFailedCause
        ) {
            val monitor = OkDownload.with().monitor
            monitor?.taskDownloadFromBeginning(task, info, cause)
        }

        fun inspectTaskStart(task: DownloadTask) {
            val monitor = OkDownload.with().monitor
            monitor?.taskStart(task)
        }

        fun inspectTaskEnd(task: DownloadTask, cause: EndCause, realCause: Exception?) {
            val monitor = OkDownload.with().monitor
            monitor?.taskEnd(task, cause, realCause)
        }
    }

    private companion object {
        private const val TAG = "CallbackDispatcher"
    }
}
