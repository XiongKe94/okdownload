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

import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause

/**
 * If you set monitor to okdownload, the lifecycle of every task on okdownload will be caught and
 * callback to this monitor.
 *
 * @see OkDownload.monitor
 * @see OkDownload.Builder.monitor
 */
interface DownloadMonitor {
    fun taskStart(task: DownloadTask)

    /**
     * Call this monitor function when the `task` just end trial connection, and its
     * `info` is ready and also certain this task will resume from the past breakpoint.
     *
     * @param task the target task.
     * @param info has certainly total-length and offset-length now.
     */
    fun taskDownloadFromBreakpoint(task: DownloadTask, info: BreakpointInfo)

    /**
     * Call this monitor function when the `task` just end trial connection, and its
     * `info` is ready and also certain this task will download from the very beginning.
     *
     * @param task  the target task.
     * @param info  has certainly total-length and offset-length now.
     * @param cause the cause of why download from the very beginning instead of from the past
     *              breakpoint.
     */
    fun taskDownloadFromBeginning(task: DownloadTask, info: BreakpointInfo, cause: ResumeFailedCause?)

    fun taskEnd(task: DownloadTask, cause: EndCause, realCause: Exception?)
}
