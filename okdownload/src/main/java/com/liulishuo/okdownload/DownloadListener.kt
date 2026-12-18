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

import androidx.annotation.IntRange
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause

/**
 * @see com.liulishuo.okdownload.core.listener.DownloadListener1
 * @see com.liulishuo.okdownload.core.listener.DownloadListener2
 * @see com.liulishuo.okdownload.core.listener.DownloadListener3
 * @see com.liulishuo.okdownload.core.listener.DownloadListener4
 * @see com.liulishuo.okdownload.core.listener.DownloadListener4WithSpeed
 */
interface DownloadListener {
    fun taskStart(task: DownloadTask)

    /**
     * On start trial connect state.
     *
     * The trial connection is used for:
     * 1. check whether the local info is valid to resume downloading
     * 2. get the instance length of this resource.
     * 3. check whether the resource support accept range.
     *
     * @param task                the host task.
     * @param requestHeaderFields the request header fields for this connection.
     */
    fun connectTrialStart(task: DownloadTask, requestHeaderFields: Map<String, List<String>>)

    /**
     * On end trial connect state.
     *
     * The trial connection is used for:
     * 1. check whether the local info is valid to resume downloading
     * 2. get the instance length of this resource.
     * 3. check whether the resource support accept range.
     *
     * @param task                 the host task.
     * @param responseCode         the response code of this trial connection.
     * @param responseHeaderFields the response header fields for this trial connection.
     */
    fun connectTrialEnd(
        task: DownloadTask,
        responseCode: Int,
        responseHeaderFields: Map<String, List<String>>
    )

    fun downloadFromBeginning(task: DownloadTask, info: BreakpointInfo, cause: ResumeFailedCause)

    fun downloadFromBreakpoint(task: DownloadTask, info: BreakpointInfo)

    fun connectStart(
        task: DownloadTask, @IntRange(from = 0) blockIndex: Int,
        requestHeaderFields: Map<String, List<String>>
    )

    fun connectEnd(
        task: DownloadTask, @IntRange(from = 0) blockIndex: Int,
        responseCode: Int,
        responseHeaderFields: Map<String, List<String>>
    )

    fun fetchStart(
        task: DownloadTask, @IntRange(from = 0) blockIndex: Int,
        @IntRange(from = 0) contentLength: Long
    )

    fun fetchProgress(
        task: DownloadTask, @IntRange(from = 0) blockIndex: Int,
        @IntRange(from = 0) increaseBytes: Long
    )

    fun fetchEnd(
        task: DownloadTask, @IntRange(from = 0) blockIndex: Int,
        @IntRange(from = 0) contentLength: Long
    )

    fun taskEnd(task: DownloadTask, cause: EndCause, realCause: Exception?)
}
