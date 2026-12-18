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

abstract class FileDownloadListener() {

    @Suppress("UNUSED_PARAMETER")
    constructor(priority: Int) : this()

    protected open val isInvalid: Boolean get() = false

    protected abstract fun pending(task: BaseDownloadTask, soFarBytes: Int, totalBytes: Int)

    protected open fun started(task: BaseDownloadTask) {}

    protected open fun connected(
        task: BaseDownloadTask,
        etag: String?,
        isContinue: Boolean,
        soFarBytes: Int,
        totalBytes: Int
    ) {
    }

    protected abstract fun progress(task: BaseDownloadTask, soFarBytes: Int, totalBytes: Int)

    @Throws(Throwable::class)
    protected open fun blockComplete(task: BaseDownloadTask) {}

    protected open fun retry(
        task: BaseDownloadTask,
        ex: Throwable?,
        retryingTimes: Int,
        soFarBytes: Int
    ) {
    }

    protected abstract fun completed(task: BaseDownloadTask)

    protected abstract fun paused(task: BaseDownloadTask, soFarBytes: Int, totalBytes: Int)

    protected abstract fun error(task: BaseDownloadTask, e: Throwable)

    protected abstract fun warn(task: BaseDownloadTask)

    // Bridges for the in-module dispatcher (CompatListenerAdaptee): the callbacks above are
    // protected, which in Java also meant package visibility.

    internal fun dispatchPending(task: BaseDownloadTask, soFarBytes: Int, totalBytes: Int) =
        pending(task, soFarBytes, totalBytes)

    internal fun dispatchStarted(task: BaseDownloadTask) = started(task)

    internal fun dispatchConnected(
        task: BaseDownloadTask,
        etag: String?,
        isContinue: Boolean,
        soFarBytes: Int,
        totalBytes: Int
    ) = connected(task, etag, isContinue, soFarBytes, totalBytes)

    internal fun dispatchProgress(task: BaseDownloadTask, soFarBytes: Int, totalBytes: Int) =
        progress(task, soFarBytes, totalBytes)

    @Throws(Throwable::class)
    internal fun dispatchBlockComplete(task: BaseDownloadTask) = blockComplete(task)

    internal fun dispatchRetry(
        task: BaseDownloadTask,
        ex: Throwable?,
        retryingTimes: Int,
        soFarBytes: Int
    ) = retry(task, ex, retryingTimes, soFarBytes)

    internal fun dispatchCompleted(task: BaseDownloadTask) = completed(task)

    internal fun dispatchPaused(task: BaseDownloadTask, soFarBytes: Int, totalBytes: Int) =
        paused(task, soFarBytes, totalBytes)

    internal fun dispatchError(task: BaseDownloadTask, e: Throwable) = error(task, e)

    internal fun dispatchWarn(task: BaseDownloadTask) = warn(task)
}
