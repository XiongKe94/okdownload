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

import androidx.annotation.VisibleForTesting

class FileDownloadQueueSet(
    /**
     * The download listener will be set to all tasks in this queue set.
     */
    private val target: FileDownloadListener
) {

    @get:VisibleForTesting
    var isSerial: Boolean = false
        private set

    @get:VisibleForTesting
    var tasks: Array<out BaseDownloadTask>? = null
        private set

    private var taskFinishListenerList: MutableList<BaseDownloadTask.FinishListener>? = null
    private var autoRetryTimes: Int? = null
    private var syncCallback: Boolean? = null
    private var isForceReDownload: Boolean? = null
    private var isWifiRequired: Boolean? = null
    private var callbackProgressTimes: Int? = null
    private var callbackProgressMinIntervalMillis: Int? = null
    private var tag: Any? = null
    private var directory: String? = null

    /**
     * Form a queue with same [target] and will [start] in parallel.
     */
    fun downloadTogether(vararg tasks: BaseDownloadTask): FileDownloadQueueSet {
        this.isSerial = false
        this.tasks = tasks

        return this
    }

    /**
     * Form a queue with same [target] and will [start] in parallel.
     */
    fun downloadTogether(tasks: List<BaseDownloadTask>): FileDownloadQueueSet {
        this.isSerial = false
        this.tasks = tasks.toTypedArray()

        return this
    }

    /**
     * Form a queue with same [target] and will [start] linearly.
     */
    fun downloadSequentially(vararg tasks: BaseDownloadTask): FileDownloadQueueSet {
        this.isSerial = true
        this.tasks = tasks

        return this
    }

    /**
     * Form a queue with same [target] and will [start] linearly.
     */
    fun downloadSequentially(tasks: List<BaseDownloadTask>): FileDownloadQueueSet {
        this.isSerial = true
        this.tasks = tasks.toTypedArray()

        return this
    }

    /**
     * Before starting downloading tasks in this queue-set, we will try to
     * [BaseDownloadTask.reuse] tasks first.
     */
    fun reuseAndStart() {
        for (task in tasks!!) {
            task.reuse()
        }
        start()
    }

    /**
     * Start tasks in a queue.
     *
     * @see downloadSequentially
     * @see downloadTogether
     */
    fun start() {
        for (task in tasks!!) {
            task.setListener(target)

            autoRetryTimes?.let { task.setAutoRetryTimes(it) }

            syncCallback?.let { task.setSyncCallback(it) }

            isForceReDownload?.let { task.setForceReDownload(it) }

            callbackProgressTimes?.let { task.setCallbackProgressTimes(it) }

            callbackProgressMinIntervalMillis?.let { task.setCallbackProgressMinInterval(it) }

            tag?.let { task.setTag(it) }

            taskFinishListenerList?.let { list ->
                for (finishListener in list) {
                    task.addFinishListener(finishListener)
                }
            }

            directory?.let { task.setPath(it, true) }

            isWifiRequired?.let { task.setWifiRequired(it) }

            task.asInQueueTask().enqueue()
        }
        realStart()
    }

    internal fun realStart() {
        FileDownloader.impl.start(target, isSerial)
    }

    /**
     * @param directory Set the `directory` to store files in this queue.
     *                  All tasks in this queue will be invoked
     *                  [BaseDownloadTask.setPath] with params:
     *                  (`directory`, `true`).
     */
    fun setDirectory(directory: String?): FileDownloadQueueSet {
        this.directory = directory
        return this
    }

    /**
     * @see BaseDownloadTask.setAutoRetryTimes
     */
    fun setAutoRetryTimes(autoRetryTimes: Int): FileDownloadQueueSet {
        this.autoRetryTimes = autoRetryTimes
        return this
    }

    /**
     * @see BaseDownloadTask.setSyncCallback
     */
    fun setSyncCallback(syncCallback: Boolean): FileDownloadQueueSet {
        this.syncCallback = syncCallback
        return this
    }

    /**
     * @see BaseDownloadTask.setForceReDownload
     */
    fun setForceReDownload(isForceReDownload: Boolean): FileDownloadQueueSet {
        this.isForceReDownload = isForceReDownload
        return this
    }

    /**
     * @see BaseDownloadTask.setCallbackProgressTimes
     */
    fun setCallbackProgressTimes(callbackProgressTimes: Int): FileDownloadQueueSet {
        this.callbackProgressTimes = callbackProgressTimes
        return this
    }

    /**
     * @see BaseDownloadTask.setCallbackProgressMinInterval
     */
    fun setCallbackProgressMinInterval(minIntervalMillis: Int): FileDownloadQueueSet {
        this.callbackProgressMinIntervalMillis = minIntervalMillis
        return this
    }

    /**
     * @see BaseDownloadTask.setCallbackProgressIgnored
     */
    fun ignoreEachTaskInternalProgress(): FileDownloadQueueSet {
        setCallbackProgressTimes(-1)
        return this
    }

    /**
     * @see BaseDownloadTask.setCallbackProgressTimes
     */
    fun disableCallbackProgressTimes(): FileDownloadQueueSet = setCallbackProgressTimes(0)

    /**
     * @see BaseDownloadTask.setTag
     */
    fun setTag(tag: Any?): FileDownloadQueueSet {
        this.tag = tag
        return this
    }

    /**
     * @see BaseDownloadTask.addFinishListener
     */
    fun addTaskFinishListener(
        finishListener: BaseDownloadTask.FinishListener
    ): FileDownloadQueueSet {
        val list = taskFinishListenerList ?: ArrayList<BaseDownloadTask.FinishListener>()
            .also { taskFinishListenerList = it }

        list.add(finishListener)
        return this
    }

    /**
     * @see BaseDownloadTask.setWifiRequired
     */
    fun setWifiRequired(isWifiRequired: Boolean): FileDownloadQueueSet {
        this.isWifiRequired = isWifiRequired
        return this
    }
}
