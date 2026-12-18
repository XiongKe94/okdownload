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

package com.liulishuo.filedownloader.model

/**
 * The downloading status.
 *
 * @see com.liulishuo.filedownloader.IFileDownloadMessenger
 */
@Suppress("ConstPropertyName")
object FileDownloadStatus {
    // [-2^7, 2^7 -1]
    // by very beginning
    /**
     * When the task on `toLaunchPool` status, it means that the task is just into the
     * LaunchPool and is scheduled for launch.
     *
     * The task is scheduled for launch and it isn't on the FileDownloadService yet.
     */
    const val toLaunchPool: Byte = 10

    /**
     * When the task on `toFileDownloadService` status, it means that the task is just post to
     * the FileDownloadService.
     *
     * The task is posting to the FileDownloadService and after this status, this task can start.
     */
    const val toFileDownloadService: Byte = 11

    // by FileDownloadService
    /**
     * When the task on `pending` status, it means that the task is in the list on the
     * FileDownloadService and just waiting for start.
     *
     * The task is waiting on the FileDownloadService.
     *
     * The count of downloading simultaneously, you can configure in filedownloader.properties.
     */
    const val pending: Byte = 1

    /**
     * When the task on `started` status, it means that the network access thread of
     * downloading this task is started.
     *
     * The task is downloading on the FileDownloadService.
     */
    const val started: Byte = 6

    /**
     * When the task on `connected` status, it means that the task is successfully connected
     * to the back-end.
     *
     * The task is downloading on the FileDownloadService.
     */
    const val connected: Byte = 2

    /**
     * When the task on `progress` status, it means that the task is fetching data from the
     * back-end.
     *
     * The task is downloading on the FileDownloadService.
     */
    const val progress: Byte = 3

    /**
     * When the task on `blockComplete` status, it means that the task has been completed
     * downloading successfully.
     *
     * The task is completed downloading successfully and the action-flow is blocked for doing
     * something before callback completed method.
     */
    const val blockComplete: Byte = 4

    /**
     * When the task on `retry` status, it means that the task must occur some error, but
     * there is a valid chance to retry, so the task is retry to download again.
     *
     * The task is restarting on the FileDownloadService.
     */
    const val retry: Byte = 5

    /**
     * When the task on `error` status, it means that the task must occur some error and there
     * isn't any valid chance to retry, so the task is finished with error.
     *
     * The task is finished with an error.
     */
    const val error: Byte = -1

    /**
     * When the task on `paused` status, it means that the task is paused manually.
     *
     * The task is finished with the pause action.
     */
    const val paused: Byte = -2

    /**
     * When the task on `completed` status, it means that the task is completed downloading
     * successfully.
     *
     * The task is finished with completed downloading successfully.
     */
    const val completed: Byte = -3

    /**
     * When the task on `warn` status, it means that there is another same task(same url,
     * same path to store content) is running.
     *
     * The task is finished with the warn status.
     */
    const val warn: Byte = -4

    /**
     * When the task on `INVALID_STATUS` status, it means that the task is IDLE.
     *
     * The task is clear and it isn't launched.
     */
    const val INVALID_STATUS: Byte = 0

    fun isOver(status: Int): Boolean = status < 0

    fun isIng(status: Int): Boolean = status >= pending && status <= started
}
