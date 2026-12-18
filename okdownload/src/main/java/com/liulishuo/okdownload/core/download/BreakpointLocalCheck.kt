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
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.ResumeFailedCause

/**
 * Check whether the breakpoint is valid to reuse through the local data.
 *
 * @param responseInstanceLength if the value is larger than `0`, this value will used to
 *                               compare with the old instance-length save on the `info`.
 */
class BreakpointLocalCheck(
    private val task: DownloadTask,
    private val info: BreakpointInfo,
    private val responseInstanceLength: Long
) {

    /**
     * Whether the local data is dirty. only if one of the `fileExist` or
     * `infoRight` or `outputStreamSupport` is `false`, the result will be
     * `false`.
     */
    var isDirty = false
        private set

    @VisibleForTesting
    var fileExist = false

    @VisibleForTesting
    var infoRight = false

    @VisibleForTesting
    var outputStreamSupport = false

    /**
     * Get cause and if the cause isn't exist  throw the [IllegalStateException].
     *
     * @return the cause of resume failed.
     */
    fun getCauseOrThrow(): ResumeFailedCause {
        if (!infoRight) {
            return ResumeFailedCause.INFO_DIRTY
        } else if (!fileExist) {
            return ResumeFailedCause.FILE_NOT_EXIST
        } else if (!outputStreamSupport) {
            return ResumeFailedCause.OUTPUT_STREAM_NOT_SUPPORT
        }

        throw IllegalStateException("No cause find with dirty: $isDirty")
    }

    fun isInfoRightToResume(): Boolean {
        val blockCount = info.blockCount

        if (blockCount <= 0) return false
        if (info.isChunked) return false
        val infoFile = info.file ?: return false
        val fileOnTask = task.file
        if (infoFile != fileOnTask) return false
        if (infoFile.length() > info.totalLength) return false

        if (responseInstanceLength > 0 && info.totalLength != responseInstanceLength) {
            return false
        }

        for (i in 0 until blockCount) {
            val blockInfo = info.getBlock(i)
            if (blockInfo.contentLength <= 0) return false
        }

        return true
    }

    fun isOutputStreamSupportResume(): Boolean {
        val supportSeek = OkDownload.with().outputStreamFactory.supportSeek()
        if (supportSeek) return true

        if (info.blockCount != 1) return false
        if (OkDownload.with().processFileStrategy.isPreAllocateLength(task)) return false

        return true
    }

    fun isFileExistToResume(): Boolean {
        val uri = task.uri
        return if (Util.isUriContentScheme(uri)) {
            Util.getSizeFromContentUri(uri) > 0
        } else {
            val file = task.file
            file != null && file.exists()
        }
    }

    fun check() {
        fileExist = isFileExistToResume()
        infoRight = isInfoRightToResume()
        outputStreamSupport = isOutputStreamSupportResume()
        isDirty = !infoRight || !fileExist || !outputStreamSupport
    }

    override fun toString(): String =
        "fileExist[" + fileExist + "] " +
            "infoRight[" + infoRight + "] " +
            "outputStreamSupport[" + outputStreamSupport + "] " +
            super.toString()
}
