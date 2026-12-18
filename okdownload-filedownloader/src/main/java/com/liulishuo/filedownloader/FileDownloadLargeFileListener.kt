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

/**
 * The listener for listening the downloading status changing.
 *
 * This listener will be used when the file size of the task is greater than 1.99G.
 */
abstract class FileDownloadLargeFileListener : FileDownloadListener {

    constructor() : super()

    /**
     * @see FileDownloadLargeFileListener
     */
    @Deprecated("not handle priority any more", ReplaceWith("FileDownloadLargeFileListener()"))
    constructor(priority: Int) : super(priority)

    /**
     * Entry queue, and pending
     *
     * @param task       Current task
     * @param soFarBytes Already downloaded bytes stored in the db
     * @param totalBytes Total bytes stored in the db
     */
    protected abstract fun pending(task: BaseDownloadTask, soFarBytes: Long, totalBytes: Long)

    /**
     * @param task       The task
     * @param soFarBytes Already downloaded bytes stored in the db
     * @param totalBytes Total bytes stored in the db
     */
    @Deprecated("replaced with pending(BaseDownloadTask, Long, Long)")
    override fun pending(task: BaseDownloadTask, soFarBytes: Int, totalBytes: Int) {}

    /**
     * Connected
     *
     * @param task       Current task
     * @param etag       ETag
     * @param isContinue Is resume from breakpoint
     * @param soFarBytes Number of bytes download so far
     * @param totalBytes Total size of the download in bytes
     */
    protected open fun connected(
        task: BaseDownloadTask,
        etag: String?,
        isContinue: Boolean,
        soFarBytes: Long,
        totalBytes: Long
    ) {
    }

    /**
     * @param task       The task
     * @param etag       ETag
     * @param isContinue Is resume from breakpoint
     * @param soFarBytes Number of bytes download so far
     * @param totalBytes Total size of the download in bytes
     */
    @Deprecated("replaced with connected(BaseDownloadTask, String?, Boolean, Long, Long)")
    override fun connected(
        task: BaseDownloadTask,
        etag: String?,
        isContinue: Boolean,
        soFarBytes: Int,
        totalBytes: Int
    ) {
    }

    /**
     * @param task       Current task
     * @param soFarBytes Number of bytes download so far
     * @param totalBytes Total size of the download in bytes
     */
    protected abstract fun progress(task: BaseDownloadTask, soFarBytes: Long, totalBytes: Long)

    /**
     * @param task       The task
     * @param soFarBytes Number of bytes download so far
     * @param totalBytes Total size of the download in bytes
     */
    @Deprecated("replaced with progress(BaseDownloadTask, Long, Long)")
    override fun progress(task: BaseDownloadTask, soFarBytes: Int, totalBytes: Int) {}

    /**
     * Start Retry
     *
     * @param task          Current task
     * @param ex            why retry
     * @param retryingTimes How many times will retry
     * @param soFarBytes    Number of bytes download so far
     */
    protected open fun retry(
        task: BaseDownloadTask,
        ex: Throwable?,
        retryingTimes: Int,
        soFarBytes: Long
    ) {
    }

    /**
     * @param task          The task
     * @param ex            Why retry
     * @param retryingTimes How many times will retry
     * @param soFarBytes    Number of bytes download so far
     */
    @Deprecated("replaced with retry(BaseDownloadTask, Throwable?, Int, Long)")
    override fun retry(task: BaseDownloadTask, ex: Throwable?, retryingTimes: Int, soFarBytes: Int) {
    }

    /**
     * Download paused
     *
     * @param task       Current task
     * @param soFarBytes Number of bytes download so far
     * @param totalBytes Total size of the download in bytes
     */
    protected abstract fun paused(task: BaseDownloadTask, soFarBytes: Long, totalBytes: Long)

    /**
     * @param task       The task
     * @param soFarBytes Number of bytes download so far
     * @param totalBytes Total size of the download in bytes
     */
    @Deprecated("replaced with paused(BaseDownloadTask, Long, Long)")
    override fun paused(task: BaseDownloadTask, soFarBytes: Int, totalBytes: Int) {}

    // Bridges for the in-module dispatcher (CompatListenerAdaptee).

    internal fun dispatchPending(task: BaseDownloadTask, soFarBytes: Long, totalBytes: Long) =
        pending(task, soFarBytes, totalBytes)

    internal fun dispatchConnected(
        task: BaseDownloadTask,
        etag: String?,
        isContinue: Boolean,
        soFarBytes: Long,
        totalBytes: Long
    ) = connected(task, etag, isContinue, soFarBytes, totalBytes)

    internal fun dispatchProgress(task: BaseDownloadTask, soFarBytes: Long, totalBytes: Long) =
        progress(task, soFarBytes, totalBytes)

    internal fun dispatchRetry(
        task: BaseDownloadTask,
        ex: Throwable?,
        retryingTimes: Int,
        soFarBytes: Long
    ) = retry(task, ex, retryingTimes, soFarBytes)

    internal fun dispatchPaused(task: BaseDownloadTask, soFarBytes: Long, totalBytes: Long) =
        paused(task, soFarBytes, totalBytes)
}
