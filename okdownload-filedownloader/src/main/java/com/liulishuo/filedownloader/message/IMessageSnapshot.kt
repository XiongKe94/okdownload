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

package com.liulishuo.filedownloader.message

/**
 * The snapshot interface.
 */
interface IMessageSnapshot {
    /**
     * The download identify.
     */
    val id: Int

    /**
     * The current downloading status.
     *
     * @see com.liulishuo.filedownloader.model.FileDownloadStatus
     */
    val status: Byte

    /**
     * The error cause.
     */
    val throwable: Throwable?

    /**
     * The currently retrying times.
     */
    val retryingTimes: Int

    /**
     * `true` if the downloading is resuming from the breakpoint, otherwise the
     * downloading is from the beginning.
     */
    val isResuming: Boolean

    /**
     * The Etag from the response's header.
     */
    val etag: String?

    /**
     * This value will be used when the downloading file is a large file.
     *
     * The so far downloaded bytes.
     *
     * @see isLargeFile
     */
    val largeSofarBytes: Long

    /**
     * This value will be used when the downloading file is a large file.
     *
     * The total bytes of the downloading file.
     *
     * @see isLargeFile
     */
    val largeTotalBytes: Long

    /**
     * This value will be used when the downloading file isn't a large file.
     *
     * The so far downloaded bytes.
     *
     * @see isLargeFile
     */
    val smallSofarBytes: Int

    /**
     * This value will be used when the downloading file isn't a large file.
     *
     * The total bytes of the downloading file.
     *
     * @see isLargeFile
     */
    val smallTotalBytes: Int

    /**
     * `true` if the task isn't real started, and we find the target file is already
     * exist, so the task will receive the completed callback directly, `false` otherwise.
     */
    val isReusedDownloadedFile: Boolean

    /**
     * `true` if the length of the file is more than 1.99G, `false` otherwise.
     */
    val isLargeFile: Boolean

    /**
     * The filename.
     */
    val fileName: String?
}
