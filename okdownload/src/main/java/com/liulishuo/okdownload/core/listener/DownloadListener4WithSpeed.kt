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

import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.breakpoint.BlockInfo
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.listener.assist.Listener4Assist
import com.liulishuo.okdownload.core.listener.assist.Listener4SpeedAssistExtend
import com.liulishuo.okdownload.core.listener.assist.ListenerModelHandler

abstract class DownloadListener4WithSpeed private constructor(
    assistExtend: Listener4SpeedAssistExtend
) : DownloadListener4(Listener4Assist(Listener4WithSpeedModelCreator())),
    Listener4SpeedAssistExtend.Listener4SpeedCallback {

    init {
        @Suppress("LeakingThis")
        assistExtend.callback = this
        setAssistExtend(assistExtend)
    }

    constructor() : this(Listener4SpeedAssistExtend())

    final override fun infoReady(
        task: DownloadTask, info: BreakpointInfo,
        fromBreakpoint: Boolean,
        model: Listener4Assist.Listener4Model
    ) {
    }

    final override fun progressBlock(task: DownloadTask, blockIndex: Int, currentBlockOffset: Long) {}

    final override fun progress(task: DownloadTask, currentOffset: Long) {}

    final override fun blockEnd(task: DownloadTask, blockIndex: Int, info: BlockInfo) {}

    final override fun taskEnd(
        task: DownloadTask, cause: EndCause, realCause: Exception?,
        model: Listener4Assist.Listener4Model
    ) {
    }

    private class Listener4WithSpeedModelCreator :
        ListenerModelHandler.ModelCreator<Listener4SpeedAssistExtend.Listener4SpeedModel> {
        override fun create(id: Int): Listener4SpeedAssistExtend.Listener4SpeedModel =
            Listener4SpeedAssistExtend.Listener4SpeedModel(id)
    }
}
