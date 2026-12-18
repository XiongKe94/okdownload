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
import com.liulishuo.okdownload.core.listener.assist.Listener4Assist
import com.liulishuo.okdownload.core.listener.assist.ListenerAssist
import com.liulishuo.okdownload.core.listener.assist.ListenerModelHandler

/**
 * When download from resume:
 * taskStart->infoReady->connectStart->connectEnd->
 * (progressBlock(blockIndex,currentOffset)->progress(currentOffset))
 * <-->
 * (progressBlock(blockIndex,currentOffset)->progress(currentOffset))
 * ->blockEnd->taskEnd
 *
 * When download from beginning:
 * taskStart->connectStart->connectEnd->infoReady->
 * (progress(currentOffset)->progressBlock(blockIndex,currentOffset))
 * <-->
 * (progress(currentOffset)->progressBlock(blockIndex,currentOffset))
 * ->blockEnd->taskEnd
 */
abstract class DownloadListener4 internal constructor(
    @get:VisibleForTesting
    val assist: Listener4Assist<*>
) : DownloadListener, Listener4Assist.Listener4Callback, ListenerAssist {

    init {
        @Suppress("LeakingThis")
        assist.callback = this
    }

    constructor() : this(Listener4Assist(Listener4ModelCreator()))

    fun setAssistExtend(assistExtend: Listener4Assist.AssistExtend) {
        assist.assistExtend = assistExtend
    }

    override var isAlwaysRecoverAssistModel: Boolean
        get() = assist.isAlwaysRecoverAssistModel
        set(value) {
            assist.isAlwaysRecoverAssistModel = value
        }

    override fun setAlwaysRecoverAssistModelIfNotSet(isAlwaysRecoverAssistModel: Boolean) {
        assist.setAlwaysRecoverAssistModelIfNotSet(isAlwaysRecoverAssistModel)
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

    final override fun downloadFromBeginning(
        task: DownloadTask,
        info: BreakpointInfo,
        cause: ResumeFailedCause
    ) {
        assist.infoReady(task, info, false)
    }

    final override fun downloadFromBreakpoint(task: DownloadTask, info: BreakpointInfo) {
        assist.infoReady(task, info, true)
    }

    override fun fetchStart(task: DownloadTask, blockIndex: Int, contentLength: Long) {}

    final override fun fetchProgress(task: DownloadTask, blockIndex: Int, increaseBytes: Long) {
        assist.fetchProgress(task, blockIndex, increaseBytes)
    }

    override fun fetchEnd(task: DownloadTask, blockIndex: Int, contentLength: Long) {
        assist.fetchEnd(task, blockIndex)
    }

    final override fun taskEnd(task: DownloadTask, cause: EndCause, realCause: Exception?) {
        assist.taskEnd(task, cause, realCause)
    }

    internal class Listener4ModelCreator :
        ListenerModelHandler.ModelCreator<Listener4Assist.Listener4Model> {
        override fun create(id: Int): Listener4Assist.Listener4Model =
            Listener4Assist.Listener4Model(id)
    }
}
