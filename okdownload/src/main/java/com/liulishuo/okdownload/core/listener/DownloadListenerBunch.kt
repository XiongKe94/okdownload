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

package com.liulishuo.okdownload.core.listener

import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.DownloadListener
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause

class DownloadListenerBunch internal constructor(
    @get:VisibleForTesting
    val listenerList: Array<DownloadListener>
) : DownloadListener {

    override fun taskStart(task: DownloadTask) {
        for (listener in listenerList) {
            listener.taskStart(task)
        }
    }

    override fun connectTrialStart(
        task: DownloadTask,
        requestHeaderFields: Map<String, List<String>>
    ) {
        for (listener in listenerList) {
            listener.connectTrialStart(task, requestHeaderFields)
        }
    }

    override fun connectTrialEnd(
        task: DownloadTask, responseCode: Int,
        responseHeaderFields: Map<String, List<String>>
    ) {
        for (listener in listenerList) {
            listener.connectTrialEnd(task, responseCode, responseHeaderFields)
        }
    }

    override fun downloadFromBeginning(
        task: DownloadTask, info: BreakpointInfo,
        cause: ResumeFailedCause
    ) {
        for (listener in listenerList) {
            listener.downloadFromBeginning(task, info, cause)
        }
    }

    override fun downloadFromBreakpoint(task: DownloadTask, info: BreakpointInfo) {
        for (listener in listenerList) {
            listener.downloadFromBreakpoint(task, info)
        }
    }

    override fun connectStart(
        task: DownloadTask, blockIndex: Int,
        requestHeaderFields: Map<String, List<String>>
    ) {
        for (listener in listenerList) {
            listener.connectStart(task, blockIndex, requestHeaderFields)
        }
    }

    override fun connectEnd(
        task: DownloadTask, blockIndex: Int, responseCode: Int,
        responseHeaderFields: Map<String, List<String>>
    ) {
        for (listener in listenerList) {
            listener.connectEnd(task, blockIndex, responseCode, responseHeaderFields)
        }
    }

    override fun fetchStart(task: DownloadTask, blockIndex: Int, contentLength: Long) {
        for (listener in listenerList) {
            listener.fetchStart(task, blockIndex, contentLength)
        }
    }

    override fun fetchProgress(task: DownloadTask, blockIndex: Int, increaseBytes: Long) {
        for (listener in listenerList) {
            listener.fetchProgress(task, blockIndex, increaseBytes)
        }
    }

    override fun fetchEnd(task: DownloadTask, blockIndex: Int, contentLength: Long) {
        for (listener in listenerList) {
            listener.fetchEnd(task, blockIndex, contentLength)
        }
    }

    override fun taskEnd(task: DownloadTask, cause: EndCause, realCause: Exception?) {
        for (listener in listenerList) {
            listener.taskEnd(task, cause, realCause)
        }
    }

    fun contain(targetListener: DownloadListener?): Boolean {
        for (listener in listenerList) {
            if (listener === targetListener) return true
        }

        return false
    }

    /**
     * Get the index of `targetListener`, smaller index, earlier to receive callback.
     *
     * @param targetListener used for compare and get it's index on the bunch.
     * @return `-1` if can't find `targetListener` on the bunch, otherwise the index of
     * the `targetListener` on the bunch.
     */
    fun indexOf(targetListener: DownloadListener?): Int {
        for (index in listenerList.indices) {
            val listener = listenerList[index]
            if (listener === targetListener) return index
        }

        return -1
    }

    class Builder {

        private val listenerList: MutableList<DownloadListener> = ArrayList()

        fun build(): DownloadListenerBunch = DownloadListenerBunch(listenerList.toTypedArray())

        /**
         * Append `listener` to the end of bunch listener list. Then the `listener` will
         * listener the callbacks of the host bunch listener attached.
         *
         * @param listener will be appended to the end of bunch listener list. if it's `null`,
         *                 it will not be appended.
         */
        fun append(listener: DownloadListener?): Builder {
            if (listener != null && !listenerList.contains(listener)) {
                listenerList.add(listener)
            }

            return this
        }

        fun remove(listener: DownloadListener?): Boolean = listener != null && listenerList.remove(listener)
    }
}
