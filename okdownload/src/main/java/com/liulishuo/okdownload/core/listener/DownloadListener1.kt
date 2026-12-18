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
import com.liulishuo.okdownload.core.listener.assist.Listener1Assist
import com.liulishuo.okdownload.core.listener.assist.ListenerAssist

/**
 * taskStart->(retry)->connect->progress<-->progress(currentOffset)->taskEnd
 */
abstract class DownloadListener1 internal constructor(
    @get:VisibleForTesting
    val assist: Listener1Assist
) : DownloadListener, Listener1Assist.Listener1Callback, ListenerAssist {

    init {
        @Suppress("LeakingThis")
        assist.setCallback(this)
    }

    constructor() : this(Listener1Assist())

    override var isAlwaysRecoverAssistModel: Boolean
        get() = assist.isAlwaysRecoverAssistModel
        set(value) {
            assist.isAlwaysRecoverAssistModel = value
        }

    override fun setAlwaysRecoverAssistModelIfNotSet(isAlwaysRecoverAssistModel: Boolean) {
        assist.setAlwaysRecoverAssistModelIfNotSet(isAlwaysRecoverAssistModel)
    }

    final override fun taskStart(task: DownloadTask) {
        assist.taskStart(task)
    }

    override fun connectTrialStart(
        task: DownloadTask,
        requestHeaderFields: Map<String, List<String>>
    ) {
    }

    override fun connectTrialEnd(
        task: DownloadTask, responseCode: Int,
        responseHeaderFields: Map<String, List<String>>
    ) {
    }

    override fun downloadFromBeginning(
        task: DownloadTask, info: BreakpointInfo,
        cause: ResumeFailedCause
    ) {
        assist.downloadFromBeginning(task, info, cause)
    }

    override fun downloadFromBreakpoint(task: DownloadTask, info: BreakpointInfo) {
        assist.downloadFromBreakpoint(task, info)
    }

    override fun connectStart(
        task: DownloadTask, blockIndex: Int,
        requestHeaderFields: Map<String, List<String>>
    ) {
    }

    override fun connectEnd(
        task: DownloadTask, blockIndex: Int, responseCode: Int,
        responseHeaderFields: Map<String, List<String>>
    ) {
        assist.connectEnd(task)
    }

    override fun fetchStart(task: DownloadTask, blockIndex: Int, contentLength: Long) {}

    override fun fetchProgress(task: DownloadTask, blockIndex: Int, increaseBytes: Long) {
        assist.fetchProgress(task, increaseBytes)
    }

    override fun fetchEnd(task: DownloadTask, blockIndex: Int, contentLength: Long) {}

    final override fun taskEnd(task: DownloadTask, cause: EndCause, realCause: Exception?) {
        assist.taskEnd(task, cause, realCause)
    }
}
