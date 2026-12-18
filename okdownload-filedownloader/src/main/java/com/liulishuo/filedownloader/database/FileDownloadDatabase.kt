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

package com.liulishuo.filedownloader.database

import com.liulishuo.filedownloader.model.ConnectionModel
import com.liulishuo.filedownloader.model.FileDownloadModel
import com.liulishuo.filedownloader.model.FileDownloadStatus

/**
 * The filedownloader database, what is used for storing the [FileDownloadModel].
 *
 * The data stored in the database is only used for task resumes from the breakpoint.
 *
 * The task of the data stored in the database must be a task that has not finished downloading yet,
 * and if the task has finished downloading, its data will be [remove] from the
 * database, since that data is no longer available for resumption of its task pass.
 */
interface FileDownloadDatabase {

    /**
     * Invoked when task is started.
     *
     * @param id the download id.
     */
    fun onTaskStart(id: Int)

    /**
     * Find the model which identify is `id`.
     *
     * @param id the download id.
     */
    fun find(id: Int): FileDownloadModel?

    /**
     * Find the connection model which download identify is `id`
     *
     * @param id the download id.
     */
    fun findConnectionModel(id: Int): List<ConnectionModel>

    /**
     * Delete all connection model store on database through the download id.
     *
     * @param id the download id.
     */
    fun removeConnections(id: Int)

    /**
     * Insert the `model` to connection table.
     *
     * @param model the connection model.
     */
    fun insertConnectionModel(model: ConnectionModel)

    /**
     * Update the currentOffset with `currentOffset` which id is `id`, index is
     * `index`
     *
     * @param id            the download id.
     * @param index         the connection index.
     * @param currentOffset the current offset.
     */
    fun updateConnectionModel(id: Int, index: Int, currentOffset: Long)

    /**
     * Update the count of connection.
     *
     * @param count the connection count.
     */
    fun updateConnectionCount(id: Int, count: Int)

    /**
     * Insert the model to the database.
     *
     * @param downloadModel the download model.
     */
    fun insert(downloadModel: FileDownloadModel)

    /**
     * Update the data compare to the `downloadModel`
     *
     * @param downloadModel the download model.
     */
    fun update(downloadModel: FileDownloadModel)

    /**
     * Remove the model which identify is `id`.
     *
     * @param id the download id.
     * @return `true` if succeed to remove model from the database.
     */
    fun remove(id: Int): Boolean

    /**
     * Clear all models in this database.
     */
    fun clear()

    /**
     * Update when the old one is overdue.
     */
    fun updateOldEtagOverdue(
        id: Int,
        newEtag: String?,
        sofar: Long,
        total: Long,
        connectionCount: Int
    )

    /**
     * Update the data because of the download status alternative to
     * [FileDownloadStatus.connected].
     *
     * @param id       the download id.
     * @param total    the new total bytes.
     * @param etag     the new etag. this value will be `null` when we can't find it on
     *                 response header.
     * @param filename the new file name. this value will be `null` when its no need to store.
     */
    fun updateConnected(id: Int, total: Long, etag: String?, filename: String?)

    /**
     * Update the sofar bytes with the status `progress`, so don't forget to store the
     * [FileDownloadStatus.progress] too.
     *
     * @param sofarBytes the current sofar bytes.
     */
    fun updateProgress(id: Int, sofarBytes: Long)

    /**
     * Update the data because of the download status alternative to
     * [FileDownloadStatus.error].
     *
     * @param id        the download id.
     * @param throwable the new exception.
     * @param sofar     the new so far bytes.
     */
    fun updateError(id: Int, throwable: Throwable?, sofar: Long)

    /**
     * Update the data because of the download status alternative to
     * [FileDownloadStatus.retry].
     *
     * @param id        the download id.
     * @param throwable the new exception.
     */
    fun updateRetry(id: Int, throwable: Throwable?)

    /**
     * Update the data because of the download status alternative to
     * [FileDownloadStatus.completed].
     * The latest version will remove model from DB.
     *
     * @param id    the download id.
     * @param total the new total bytes.
     */
    fun updateCompleted(id: Int, total: Long)

    /**
     * Update the data because of the download status alternative to
     * [FileDownloadStatus.paused].
     *
     * @param id    the download id.
     * @param sofar the new so far bytes.
     */
    fun updatePause(id: Int, sofar: Long)

    /**
     * Update the data because of the download status alternative to
     * [FileDownloadStatus.pending].
     *
     * @param id the download id.
     */
    fun updatePending(id: Int)

    /**
     * Get the maintainer for the database, this maintainer will be used when the database is
     * initializing.
     *
     * The maintainer will return all data on the database.
     *
     * @return the maintainer for maintain the database.
     */
    fun maintainer(): Maintainer

    /**
     * the maintainer for the database, this maintainer will be used when the database is
     * initializing.
     */
    interface Maintainer : Iterable<FileDownloadModel> {
        /**
         * invoke this method when the operation for maintain is finished.
         */
        fun onFinishMaintain()

        /**
         * invoke this method when the `model` is invalid and has been removed.
         *
         * @param model the removed invalid model.
         */
        fun onRemovedInvalidData(model: FileDownloadModel)

        /**
         * invoke this method when the `model` is valid to save and has been refreshed.
         *
         * @param model the refreshed valid model.
         */
        fun onRefreshedValidData(model: FileDownloadModel)

        fun changeFileDownloadModelId(oldId: Int, modelWithNewId: FileDownloadModel)
    }
}
