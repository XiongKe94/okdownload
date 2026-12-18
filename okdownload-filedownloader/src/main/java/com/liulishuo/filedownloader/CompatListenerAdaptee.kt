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

class CompatListenerAdaptee(
    private val fileDownloadListener: FileDownloadListener?
) : CompatListenerAssist.CompatListenerAssistCallback {

    // As in the Java original, a task without a listener can be assembled, but dispatching any
    // callback to it fails with a NullPointerException.
    private val listener: FileDownloadListener get() = fileDownloadListener!!

    override fun pending(task: BaseDownloadTask, soFarBytes: Long, totalBytes: Long) {
        val listener = listener
        if (listener is FileDownloadLargeFileListener) {
            listener.dispatchPending(task, soFarBytes, totalBytes)
        } else {
            listener.dispatchPending(task, soFarBytes.toInt(), totalBytes.toInt())
        }
    }

    override fun started(task: BaseDownloadTask) {
        listener.dispatchStarted(task)
    }

    override fun connected(
        task: BaseDownloadTask,
        etag: String?,
        isContinue: Boolean,
        soFarBytes: Long,
        totalBytes: Long
    ) {
        val listener = listener
        if (listener is FileDownloadLargeFileListener) {
            listener.dispatchConnected(task, etag, isContinue, soFarBytes, totalBytes)
        } else {
            listener.dispatchConnected(
                task, etag, isContinue, soFarBytes.toInt(), totalBytes.toInt()
            )
        }
    }

    override fun progress(task: BaseDownloadTask, soFarBytes: Long, totalBytes: Long) {
        val listener = listener
        if (listener is FileDownloadLargeFileListener) {
            listener.dispatchProgress(task, soFarBytes, totalBytes)
        } else {
            listener.dispatchProgress(task, soFarBytes.toInt(), totalBytes.toInt())
        }
    }

    @Throws(Throwable::class)
    override fun blockComplete(task: BaseDownloadTask) {
        listener.dispatchBlockComplete(task)
    }

    override fun retry(
        task: BaseDownloadTask,
        ex: Throwable?,
        retryingTimes: Int,
        soFarBytes: Long
    ) {
        val listener = listener
        if (listener is FileDownloadLargeFileListener) {
            listener.dispatchRetry(task, ex, retryingTimes, soFarBytes)
        } else {
            listener.dispatchRetry(task, ex, retryingTimes, soFarBytes.toInt())
        }
    }

    override fun completed(task: BaseDownloadTask) {
        listener.dispatchCompleted(task)
    }

    override fun paused(task: BaseDownloadTask, soFarBytes: Long, totalBytes: Long) {
        val listener = listener
        if (listener is FileDownloadLargeFileListener) {
            listener.dispatchPaused(task, soFarBytes, totalBytes)
        } else {
            listener.dispatchPaused(task, soFarBytes.toInt(), totalBytes.toInt())
        }
    }

    override fun error(task: BaseDownloadTask, e: Throwable) {
        listener.dispatchError(task, e)
    }

    override fun warn(task: BaseDownloadTask) {
        listener.dispatchWarn(task)
    }
}
