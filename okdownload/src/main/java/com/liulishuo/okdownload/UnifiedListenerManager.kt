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

package com.liulishuo.okdownload

import android.util.SparseArray
import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import com.liulishuo.okdownload.core.listener.assist.ListenerAssist

class UnifiedListenerManager {

    @VisibleForTesting
    val realListenerMap: SparseArray<ArrayList<DownloadListener>> = SparseArray()

    @VisibleForTesting
    val autoRemoveListenerIdList: MutableList<Int> = ArrayList()

    @Synchronized
    fun detachListener(id: Int) {
        realListenerMap.remove(id)
    }

    @Synchronized
    fun addAutoRemoveListenersWhenTaskEnd(id: Int) {
        if (autoRemoveListenerIdList.contains(id)) return
        autoRemoveListenerIdList.add(id)
    }

    @Synchronized
    fun removeAutoRemoveListenersWhenTaskEnd(id: Int) {
        autoRemoveListenerIdList.remove(id)
    }

    @Synchronized
    fun detachListener(listener: DownloadListener) {
        val count = realListenerMap.size()

        val needRemoveKeyList: MutableList<Int> = ArrayList()
        for (i in 0 until count) {
            val listenerList: MutableList<DownloadListener> = realListenerMap.valueAt(i) ?: continue
            listenerList.remove(listener)

            if (listenerList.isEmpty()) needRemoveKeyList.add(realListenerMap.keyAt(i))
        }

        for (key in needRemoveKeyList) {
            realListenerMap.remove(key)
        }
    }

    @Synchronized
    fun detachListener(task: DownloadTask, listener: DownloadListener): Boolean {
        val id = task.id
        val listenerList: MutableList<DownloadListener> = realListenerMap.get(id) ?: return false

        val result = listenerList.remove(listener)
        if (listenerList.isEmpty()) realListenerMap.remove(id)

        return result
    }

    @Synchronized
    fun attachListener(task: DownloadTask, listener: DownloadListener) {
        val id = task.id
        var listenerList = realListenerMap.get(id)
        if (listenerList == null) {
            listenerList = ArrayList()
            realListenerMap.put(id, listenerList)
        }

        if (!listenerList.contains(listener)) {
            listenerList.add(listener)
            if (listener is ListenerAssist) {
                listener.setAlwaysRecoverAssistModelIfNotSet(true)
            }
        }
    }

    /**
     * Attach the `listener` to this manager and enqueue the task if it isn't pending or
     * running.
     *
     * @param task     the task will be enqueue if it isn't running.
     * @param listener the listener will be attach to this manager.
     */
    @Synchronized
    fun attachAndEnqueueIfNotRun(task: DownloadTask, listener: DownloadListener) {
        attachListener(task, listener)

        if (!isTaskPendingOrRunning(task)) {
            task.enqueue(hostListener)
        }
    }

    @Synchronized
    fun enqueueTaskWithUnifiedListener(task: DownloadTask, listener: DownloadListener) {
        attachListener(task, listener)

        task.enqueue(hostListener)
    }

    /**
     * Attach the `listener` to this manager and execute the `task`.
     *
     * @param task     the task will be execute.
     * @param listener the listener will be attached to this manager.
     */
    @Synchronized
    fun executeTaskWithUnifiedListener(task: DownloadTask, listener: DownloadListener) {
        attachListener(task, listener)

        task.execute(hostListener)
    }

    // convenient for unit-test.
    @VisibleForTesting
    fun isTaskPendingOrRunning(task: DownloadTask): Boolean =
        StatusUtil.isSameTaskPendingOrRunning(task)

    val hostListener: DownloadListener = object : DownloadListener {
        override fun taskStart(task: DownloadTask) {
            val listeners = getThreadSafeArray(task, realListenerMap) ?: return

            for (realOne in listeners) {
                if (realOne == null) continue
                realOne.taskStart(task)
            }
        }

        override fun connectTrialStart(
            task: DownloadTask,
            requestHeaderFields: Map<String, List<String>>
        ) {
            val listeners = getThreadSafeArray(task, realListenerMap) ?: return

            for (realOne in listeners) {
                if (realOne == null) continue
                realOne.connectTrialStart(task, requestHeaderFields)
            }
        }

        override fun connectTrialEnd(
            task: DownloadTask, responseCode: Int,
            responseHeaderFields: Map<String, List<String>>
        ) {
            val listeners = getThreadSafeArray(task, realListenerMap) ?: return

            for (realOne in listeners) {
                if (realOne == null) continue
                realOne.connectTrialEnd(task, responseCode, responseHeaderFields)
            }
        }

        override fun downloadFromBeginning(
            task: DownloadTask, info: BreakpointInfo,
            cause: ResumeFailedCause
        ) {
            val listeners = getThreadSafeArray(task, realListenerMap) ?: return

            for (realOne in listeners) {
                if (realOne == null) continue
                realOne.downloadFromBeginning(task, info, cause)
            }
        }

        override fun downloadFromBreakpoint(task: DownloadTask, info: BreakpointInfo) {
            val listeners = getThreadSafeArray(task, realListenerMap) ?: return

            for (realOne in listeners) {
                if (realOne == null) continue
                realOne.downloadFromBreakpoint(task, info)
            }
        }

        override fun connectStart(
            task: DownloadTask, blockIndex: Int,
            requestHeaderFields: Map<String, List<String>>
        ) {
            val listeners = getThreadSafeArray(task, realListenerMap) ?: return

            for (realOne in listeners) {
                if (realOne == null) continue
                realOne.connectStart(task, blockIndex, requestHeaderFields)
            }
        }

        override fun connectEnd(
            task: DownloadTask, blockIndex: Int, responseCode: Int,
            responseHeaderFields: Map<String, List<String>>
        ) {
            val listeners = getThreadSafeArray(task, realListenerMap) ?: return

            for (realOne in listeners) {
                if (realOne == null) continue
                realOne.connectEnd(task, blockIndex, responseCode, responseHeaderFields)
            }
        }

        override fun fetchStart(task: DownloadTask, blockIndex: Int, contentLength: Long) {
            val listeners = getThreadSafeArray(task, realListenerMap) ?: return

            for (realOne in listeners) {
                if (realOne == null) continue
                realOne.fetchStart(task, blockIndex, contentLength)
            }
        }

        override fun fetchProgress(task: DownloadTask, blockIndex: Int, increaseBytes: Long) {
            val listeners = getThreadSafeArray(task, realListenerMap) ?: return

            for (realOne in listeners) {
                if (realOne == null) continue
                realOne.fetchProgress(task, blockIndex, increaseBytes)
            }
        }

        override fun fetchEnd(task: DownloadTask, blockIndex: Int, contentLength: Long) {
            val listeners = getThreadSafeArray(task, realListenerMap) ?: return

            for (realOne in listeners) {
                if (realOne == null) continue
                realOne.fetchEnd(task, blockIndex, contentLength)
            }
        }

        override fun taskEnd(task: DownloadTask, cause: EndCause, realCause: Exception?) {
            val listeners = getThreadSafeArray(task, realListenerMap) ?: return

            for (realOne in listeners) {
                if (realOne == null) continue
                realOne.taskEnd(task, cause, realCause)
            }

            if (autoRemoveListenerIdList.contains(task.id)) {
                detachListener(task.id)
            }
        }
    }

    private companion object {
        private fun getThreadSafeArray(
            task: DownloadTask,
            realListenerMap: SparseArray<ArrayList<DownloadListener>>
        ): Array<DownloadListener?>? {
            val listenerList = realListenerMap.get(task.id)
            if (listenerList == null || listenerList.size <= 0) return null

            val copyList = arrayOfNulls<DownloadListener>(listenerList.size)
            listenerList.toArray(copyList)
            return copyList
        }
    }
}
