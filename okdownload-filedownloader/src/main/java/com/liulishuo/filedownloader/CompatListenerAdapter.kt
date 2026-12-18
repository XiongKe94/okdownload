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

import com.liulishuo.okdownload.DownloadListener
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause

class CompatListenerAdapter(val listenerAssist: CompatListenerAssist) : DownloadListener {

    override fun taskStart(task: DownloadTask) {
        listenerAssist.taskStart(task)
    }

    override fun connectTrialStart(
        task: DownloadTask,
        requestHeaderFields: Map<String, List<String>>
    ) {
    }

    override fun connectTrialEnd(
        task: DownloadTask,
        responseCode: Int,
        responseHeaderFields: Map<String, List<String>>
    ) {
    }

    override fun downloadFromBeginning(
        task: DownloadTask,
        info: BreakpointInfo,
        cause: ResumeFailedCause
    ) {
        listenerAssist.isResumable = false
    }

    override fun downloadFromBreakpoint(task: DownloadTask, info: BreakpointInfo) {
        listenerAssist.isResumable = true
        listenerAssist.etag = info.etag
    }

    override fun connectStart(
        task: DownloadTask,
        blockIndex: Int,
        requestHeaderFields: Map<String, List<String>>
    ) {
        listenerAssist.connectStart(task)
    }

    override fun connectEnd(
        task: DownloadTask,
        blockIndex: Int,
        responseCode: Int,
        responseHeaderFields: Map<String, List<String>>
    ) {
    }

    override fun fetchStart(task: DownloadTask, blockIndex: Int, contentLength: Long) {}

    override fun fetchProgress(task: DownloadTask, blockIndex: Int, increaseBytes: Long) {
        listenerAssist.fetchProgress(task, increaseBytes)
    }

    override fun fetchEnd(task: DownloadTask, blockIndex: Int, contentLength: Long) {}

    override fun taskEnd(task: DownloadTask, cause: EndCause, realCause: Exception?) {
        listenerAssist.taskEnd(task, cause, realCause)
    }

    companion object {
        fun create(fileDownloadListener: FileDownloadListener?): CompatListenerAdapter {
            val callback: CompatListenerAssist.CompatListenerAssistCallback =
                CompatListenerAdaptee(fileDownloadListener)
            val compatListenerAssist = CompatListenerAssist(callback)
            return CompatListenerAdapter(compatListenerAssist)
        }
    }
}
