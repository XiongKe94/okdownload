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

import com.liulishuo.okdownload.DownloadListener
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.ResumeFailedCause

/**
 * taskStart->taskEnd
 */
abstract class DownloadListener2 : DownloadListener {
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
    }

    override fun downloadFromBreakpoint(task: DownloadTask, info: BreakpointInfo) {}

    override fun connectStart(
        task: DownloadTask, blockIndex: Int,
        requestHeaderFields: Map<String, List<String>>
    ) {
    }

    override fun connectEnd(
        task: DownloadTask, blockIndex: Int, responseCode: Int,
        responseHeaderFields: Map<String, List<String>>
    ) {
    }

    override fun fetchStart(task: DownloadTask, blockIndex: Int, contentLength: Long) {}

    override fun fetchProgress(task: DownloadTask, blockIndex: Int, increaseBytes: Long) {}

    override fun fetchEnd(task: DownloadTask, blockIndex: Int, contentLength: Long) {}
}
