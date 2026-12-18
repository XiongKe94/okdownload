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

package com.liulishuo.okdownload.core.download

import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.core.Util.RANGE_NOT_SATISFIABLE
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import com.liulishuo.okdownload.core.exception.FileBusyAfterRunException
import com.liulishuo.okdownload.core.exception.ServerCanceledException
import java.io.IOException
import java.net.HttpURLConnection

class BreakpointRemoteCheck(
    private val task: DownloadTask,
    private val info: BreakpointInfo
) {

    var isAcceptRange = false
        private set

    var isResumable = false
        private set

    /**
     * The remote check failed cause.
     *
     * `null` only if the result of [isResumable] is `false`.
     */
    @VisibleForTesting
    var cause: ResumeFailedCause? = null

    var instanceLength = 0L
        private set

    override fun toString(): String =
        "acceptRange[" + isAcceptRange + "] " +
            "resumable[" + isResumable + "] " +
            "failedCause[" + cause + "] " +
            "instanceLength[" + instanceLength + "] " +
            super.toString()

    /**
     * Get the remote check failed cause, and if the cause can't be found will thrown the
     * [IllegalStateException].
     *
     * @return the failed cause.
     */
    fun getCauseOrThrow(): ResumeFailedCause =
        cause ?: throw IllegalStateException("No cause find with resumable: $isResumable")

    @Throws(IOException::class)
    fun check() {
        // local etag
        val downloadStrategy = OkDownload.with().downloadStrategy

        // execute trial
        val connectTrial = createConnectTrial()
        connectTrial.executeTrial()

        // single/multi
        val isAcceptRange = connectTrial.isAcceptRange
        val isChunked = connectTrial.isChunked
        // data
        val instanceLength = connectTrial.instanceLength
        val responseEtag = connectTrial.responseEtag
        val responseFilename = connectTrial.responseFilename
        val responseCode = connectTrial.responseCode

        // 1. assemble basic data.
        downloadStrategy.validFilenameFromResponse(responseFilename, task, info)
        info.isChunked = isChunked
        info.etag = responseEtag

        if (OkDownload.with().downloadDispatcher.isFileConflictAfterRun(task)) {
            throw FileBusyAfterRunException.SIGNAL
        }

        // 2. collect result
        val resumeFailedCause = downloadStrategy
            .getPreconditionFailedCause(responseCode, info.totalOffset != 0L, info, responseEtag)

        this.isResumable = resumeFailedCause == null
        this.cause = resumeFailedCause
        this.instanceLength = instanceLength
        this.isAcceptRange = isAcceptRange

        // 3. check whether server cancelled.
        if (!isTrialSpecialPass(responseCode, instanceLength, isResumable) &&
            !isRestartFromBeginningPass(responseCode, resumeFailedCause) &&
            downloadStrategy.isServerCanceled(responseCode, info.totalOffset != 0L)
        ) {
            throw ServerCanceledException(responseCode, info.totalOffset)
        }
    }

    @VisibleForTesting
    fun isTrialSpecialPass(responseCode: Int, instanceLength: Long, isResumable: Boolean): Boolean {
        if (responseCode == RANGE_NOT_SATISFIABLE && instanceLength >= 0 && isResumable) {
            // provide valid instance-length & resumable but backend response wrong code 416
            // for the range:0-0, because of values on response header is valid we pass it.
            return true
        }

        return false
    }

    /**
     * upstream #287 #175 #259 #422: a 200 (Range ignored) or 412 (If-Match failed) trial response
     * with a breakpoint only means the breakpoint can't be resumed, the resource itself is
     * available, so let the caller discard the breakpoint and download from the beginning instead
     * of throwing [ServerCanceledException] on every retry.
     */
    @VisibleForTesting
    fun isRestartFromBeginningPass(responseCode: Int, cause: ResumeFailedCause?): Boolean =
        cause != null && (responseCode == HttpURLConnection.HTTP_OK ||
            responseCode == HttpURLConnection.HTTP_PRECON_FAILED)

    // convenient for unit-test.
    @VisibleForTesting
    fun createConnectTrial(): ConnectTrial = ConnectTrial(task, info)
}
