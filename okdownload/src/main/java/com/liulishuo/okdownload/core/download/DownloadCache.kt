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

package com.liulishuo.okdownload.core.download

import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import com.liulishuo.okdownload.core.exception.FileBusyAfterRunException
import com.liulishuo.okdownload.core.exception.InterruptException
import com.liulishuo.okdownload.core.exception.PreAllocateException
import com.liulishuo.okdownload.core.exception.ResumeFailedException
import com.liulishuo.okdownload.core.exception.ServerCanceledException
import com.liulishuo.okdownload.core.file.MultiPointOutputStream
import java.io.IOException
import java.net.SocketException

open class DownloadCache internal constructor(
    private val outputStreamOrNull: MultiPointOutputStream?
) {
    var redirectLocation: String? = null
        get() = field

    @Volatile
    var isPreconditionFailed = false
        get() = field
        private set

    @Volatile
    var isUserCanceled = false
        get() = field
        private set

    @Volatile
    var isServerCanceled = false
        get() = field
        private set

    @Volatile
    var isUnknownError = false
        get() = field
        private set

    @Volatile
    var isFileBusyAfterRun = false
        get() = field
        private set

    @Volatile
    var isPreAllocateFailed = false
        get() = field
        private set

    @Volatile
    var realCause: IOException? = null
        get() = field
        private set

    val outputStream: MultiPointOutputStream
        get() = outputStreamOrNull ?: throw IllegalArgumentException()

    val resumeFailedCause: ResumeFailedCause
        get() = (realCause as ResumeFailedException).resumeFailedCause

    val isInterrupt: Boolean
        get() = isPreconditionFailed || isUserCanceled || isServerCanceled || isUnknownError ||
            isFileBusyAfterRun || isPreAllocateFailed

    fun setPreconditionFailed(realCause: IOException) {
        isPreconditionFailed = true
        this.realCause = realCause
    }

    fun setUserCanceled() {
        isUserCanceled = true
    }

    fun setFileBusyAfterRun() {
        isFileBusyAfterRun = true
    }

    fun setServerCanceled(realCause: IOException) {
        isServerCanceled = true
        this.realCause = realCause
    }

    fun setUnknownError(realCause: IOException) {
        isUnknownError = true
        this.realCause = realCause
    }

    fun setPreAllocateFailed(realCause: IOException) {
        isPreAllocateFailed = true
        this.realCause = realCause
    }

    fun catchException(e: IOException) {
        if (isUserCanceled) return // ignored

        if (e is ResumeFailedException) {
            setPreconditionFailed(e)
        } else if (e is ServerCanceledException) {
            setServerCanceled(e)
        } else if (e === FileBusyAfterRunException.SIGNAL) {
            setFileBusyAfterRun()
        } else if (e is PreAllocateException) {
            setPreAllocateFailed(e)
        } else if (e !== InterruptException.SIGNAL) {
            setUnknownError(e)
            if (e !is SocketException) {
                // we know socket exception, so ignore it,  otherwise print stack trace.
                Util.d("DownloadCache", "catch unknown error $e")
            }
        }
    }

    internal class PreError(realCause: IOException) : DownloadCache(null) {
        init {
            setUnknownError(realCause)
        }
    }
}
