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

import com.liulishuo.filedownloader.message.MessageSnapshot

/**
 * The downloading task hunter.
 */
interface ITaskHunter : IDownloadSpeed.Lookup {
    /**
     * Enter into the launch pool.
     */
    fun intoLaunchPool()

    /**
     * @return Whether pause the task successfully.
     */
    fun pause(): Boolean

    /**
     * The status.
     *
     * @see com.liulishuo.filedownloader.model.FileDownloadStatus
     */
    val status: Byte

    /**
     * Reset the hunter.
     */
    fun reset()

    /**
     * The so far downloaded bytes.
     */
    val sofarBytes: Long

    /**
     * The total bytes.
     */
    val totalBytes: Long

    /**
     * `null` if has didn't occurred any error yet.
     */
    val errorCause: Throwable?

    /**
     * The currently retrying times.
     */
    val retryingTimes: Int

    /**
     * `true` if didn't real start downloading but the old-file with target-path is
     * exist, and just reuse it. `false` otherwise.
     */
    val isReusedOldFile: Boolean

    /**
     * `true` if the currently downloading is the downloading resuming from the
     * breakpoint. `false` downloading from the beginning.
     */
    val isResuming: Boolean

    /**
     * The Etag from the response's header.
     */
    val etag: String?

    /**
     * `true` if the file length is large than 1.99G, `false` otherwise.
     */
    val isLargeFile: Boolean

    /**
     * Free the current hunter.
     */
    fun free()

    /**
     * The starter for the downloading task.
     */
    interface IStarter {
        /**
         * Start the task in the launcher thread.
         */
        fun start()

        /**
         * @param listener The downloading listener.
         * @return `true` if `listener` equal to the listener of the current task.
         */
        fun equalListener(listener: FileDownloadListener?): Boolean
    }

    /**
     * The message handler for a task.
     */
    interface IMessageHandler {

        /**
         * Try to dispatch the `snapshot` with the keep ahead policy.
         *
         * @param snapshot the received message snapshot.
         * @return `true` the message has been dispatched successfully.
         */
        fun updateKeepAhead(snapshot: MessageSnapshot): Boolean

        /**
         * Try to dispatch the `snapshot` with the keep right flow policy.
         *
         * @param snapshot the received message snapshot.
         * @return `true` the message has been dispatched successfully.
         */
        fun updateKeepFlow(snapshot: MessageSnapshot): Boolean

        /**
         * Try to dispatch the `snapshot` with the more likely completed policy.
         *
         * The more likely completed policy: in some case the snapshot more likely to a waiting to
         * complete task.
         *
         * @param snapshot the received message snapshot.
         * @return `true` the message has been dispatched successfully.
         */
        fun updateMoreLikelyCompleted(snapshot: MessageSnapshot): Boolean

        /**
         * Try to dispatch the `snapshot` with the same file path policy.
         *
         * The same file path policy: when the path provided by the user is a directory, we find the
         * filename until the response from the service has been received, in this case when we find
         * the target file path maybe can equal to another running task, so in this case, this task
         * need callback a warn message.
         *
         * @param snapshot the received message snapshot.
         * @return `true` the message has been dispatched successfully.
         */
        fun updateSameFilePathTaskRunning(snapshot: MessageSnapshot): Boolean

        /**
         * The messenger for the message handler.
         */
        val messenger: IFileDownloadMessenger

        /**
         * @param cause The cause of occurred exception.
         * @return This message snapshot capture from the `cause`.
         */
        fun prepareErrorMessage(cause: Throwable): MessageSnapshot
    }
}
