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

import android.app.Application
import android.app.Notification
import android.content.Context
import com.liulishuo.filedownloader.model.FileDownloadStatus
import com.liulishuo.filedownloader.services.DownloadMgrInitialParams
import com.liulishuo.filedownloader.util.FileDownloadHelper
import com.liulishuo.filedownloader.util.FileDownloadUtils
import com.liulishuo.okdownload.DownloadContext
import com.liulishuo.okdownload.DownloadContextListener
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.StatusUtil
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.connection.DownloadConnection
import com.liulishuo.okdownload.core.connection.DownloadOkHttp3Connection
import java.io.File

class FileDownloader private constructor() {

    fun create(url: String): DownloadTaskAdapter {
        val taskAdapter = DownloadTaskAdapter(url)
        if (globalPost2UIInterval > 0) {
            taskAdapter.setCallbackProgressMinInterval(globalPost2UIInterval)
        }
        return taskAdapter
    }

    /**
     * Start the download queue by the same listener.
     *
     * @param listener Used to assemble tasks which is bound by the same `listener`
     * @param isSerial Whether start tasks one by one rather than parallel.
     * @return `true` if start tasks successfully.
     */
    fun start(listener: FileDownloadListener?, isSerial: Boolean): Boolean {
        if (listener == null) {
            Util.w(
                TAG, "Tasks with the listener can't start, because the listener "
                    + "provided is null: [null, " + isSerial + "]"
            )
            return false
        }

        val originalTasks = FileDownloadList.impl.assembleTasksToStart(listener)
        if (originalTasks.isEmpty()) {
            Util.w(TAG, "no task for listener: $listener to start")
            return false
        }

        val downloadTasks = ArrayList<DownloadTask>()
        for (task in originalTasks) {
            downloadTasks.add(task.downloadTask)
        }
        val downloadContext =
            DownloadContext.Builder(DownloadContext.QueueSet(), downloadTasks)
                .setListener(object : DownloadContextListener {
                    override fun taskEnd(
                        context: DownloadContext,
                        task: DownloadTask,
                        cause: EndCause,
                        realCause: Exception?,
                        remainCount: Int
                    ) {
                        Util.d(TAG, "task " + task.id + "end")
                        val downloadTaskAdapter = FileDownloadUtils.findDownloadTaskAdapter(task)
                        if (downloadTaskAdapter != null) {
                            FileDownloadList.impl.remove(downloadTaskAdapter)
                        }
                    }

                    override fun queueEnd(context: DownloadContext) {
                        Util.d(TAG, "queue end")
                    }
                })
                .build()

        val compatListenerAdapter = CompatListenerAdapter.create(listener)
        downloadContext.start(compatListenerAdapter, isSerial)
        return true
    }

    @Deprecated("No need to bind any service.")
    fun bindService() {
        // do nothing
    }

    @Deprecated("No need to bind any service.")
    fun unbindService() {
        // do nothing
    }

    @Deprecated("No need to bind any service.")
    fun unBindServiceIfIdle() {
        // do nothing
    }

    @Deprecated("No need to bind any service.")
    val isServiceConnected: Boolean
        get() = true

    @Deprecated("No need to bind any service.")
    @Suppress("UNUSED_PARAMETER", "DEPRECATION")
    fun addServiceConnectListener(connectListener: FileDownloadConnectListener?) {
        // do nothing
    }

    @Deprecated("No need to bind any service.")
    @Suppress("UNUSED_PARAMETER", "DEPRECATION")
    fun removeServiceConnectListener(connectListener: FileDownloadConnectListener?) {
        // do nothing
    }

    @Deprecated("There is no service in OkDownload.")
    @Suppress("UNUSED_PARAMETER")
    fun startForeground(id: Int, notification: Notification?) {
        // do nothing
    }

    @Deprecated("There is no service in OkDownload.")
    @Suppress("UNUSED_PARAMETER")
    fun stopForeground(removeNotification: Boolean) {
        // do nothing
    }

    @Deprecated("The max thread count in OkDownload thread pool is Integer.MAX.")
    @Suppress("UNUSED_PARAMETER")
    fun setMaxNetworkThreadCount(count: Int): Boolean {
        // do nothing
        return false
    }

    /**
     * No need to bind any service.
     */
    @Deprecated("No need to bind any service.")
    fun bindService(runnable: Runnable) {
        runnable.run()
    }

    fun pause(listener: FileDownloadListener?) {
        val taskAdapters = FileDownloadList.impl.getByFileDownloadListener(listener)
        val downloadTasks = Array(taskAdapters.size) { i -> taskAdapters[i].downloadTask }
        OkDownload.with().downloadDispatcher.cancel(downloadTasks)
    }

    fun pauseAll() {
        OkDownload.with().downloadDispatcher.cancelAll()
    }

    fun pause(id: Int): Int {
        OkDownload.with().downloadDispatcher.cancel(id)
        return 0
    }

    /**
     * Get downloaded bytes so far by the downloadId.
     */
    fun getSoFar(downloadId: Int): Long {
        val info = OkDownload.with().breakpointStore[downloadId] ?: return 0
        return info.totalOffset
    }

    /**
     * Get the total bytes of the target file for the task with the `id`.
     */
    fun getTotal(id: Int): Long {
        val info = OkDownload.with().breakpointStore[id] ?: return 0
        return info.totalLength
    }

    /**
     * Clear all data in the filedownloader database.
     * [com.liulishuo.okdownload.core.breakpoint.BreakpointStore] doesn't provide clear all
     * data api, and it's no need to clear database manually in fact.
     */
    @Deprecated("It's no need to clear database manually.")
    fun clearAllTaskData() {
        pauseAll()
    }

    /**
     * Clear the data with the provided `id`.
     * Normally used to deleting the data in OkDownload database, when it is paused or in
     * downloading status. If you want to re-download it clearly.
     *
     * **Note:** YOU NO NEED to clear the data when it is already completed downloading
     * because the data would be deleted when it completed downloading automatically by
     * OkDownload.
     */
    fun clear(id: Int, targetFilePath: String): Boolean {
        pause(id)
        OkDownload.with().breakpointStore.remove(id)
        val targetFile = File(targetFilePath)
        if (targetFile.exists()) {
            return targetFile.delete()
        }
        return true
    }

    /**
     * Task id will change in OkDownload, so cannot use id to get status.
     * Please use [getStatus] with url and path.
     *
     * @return The downloading status without cover the completed status (if completed you will
     * receive [FileDownloadStatus.INVALID_STATUS] ).
     */
    @Deprecated("Task id will change in OkDownload, use getStatus(String, String) instead.")
    fun getStatusIgnoreCompleted(id: Int): Byte {
        @Suppress("DEPRECATION")
        var status = getStatus(id, null)
        if (status == FileDownloadStatus.completed) status = FileDownloadStatus.INVALID_STATUS
        return status
    }

    /**
     * @param url  The downloading URL.
     * @param path The downloading file's path.
     * @return The downloading status.
     */
    fun getStatus(url: String, path: String): Byte {
        val file = File(path)
        val okDownloadStatus = StatusUtil.getStatus(url, file.parent, file.name)
        return FileDownloadUtils.convertDownloadStatus(okDownloadStatus)
    }

    /**
     * Task id will change in OkDownload, so cannot use id to get status.
     * Please use [getStatus] with url and path.
     */
    @Deprecated("Task id will change in OkDownload, use getStatus(String, String) instead.")
    @Suppress("UNUSED_PARAMETER")
    fun getStatus(id: Int, path: String?): Byte {
        val task = FileDownloadList.impl[id] ?: return FileDownloadStatus.INVALID_STATUS
        return task.origin.status
    }

    /**
     * Find the running task by `url` and default path, and replace its listener with
     * the new one `listener`.
     *
     * @return The target task's DownloadId, if not exist target task, and replace failed, will be 0
     */
    fun replaceListener(url: String, listener: FileDownloadListener?): Int =
        replaceListener(url, FileDownloadUtils.getDefaultSaveFilePath(url), listener)

    /**
     * Find the running task by `url` and `path`, and replace its listener with
     * the new one `listener`.
     *
     * @return The target task's DownloadId, if not exist target task, and replace failed, will be 0
     */
    fun replaceListener(url: String, path: String, listener: FileDownloadListener?): Int {
        val file = File(path)
        val downloadTask = DownloadTask.Builder(url, file).build()
        return replaceListener(downloadTask.id, listener)
    }

    /**
     * Find the running task by `id`, and replace its listener width the new one
     * `listener`.
     *
     * @return The target task's DownloadId, if not exist target task, and replace failed, will be 0
     */
    fun replaceListener(id: Int, listener: FileDownloadListener?): Int {
        val task = FileDownloadList.impl[id]
        if (task == null) {
            OkDownload.with().breakpointStore.remove(id)
            return 0
        }

        val downloadTask = task.origin as DownloadTaskAdapter
        downloadTask.replaceListener(listener)
        return downloadTask.id
    }

    /**
     * Because there is no any service, the FileDownloadLine will not do any wait action.
     *
     * @see FileDownloadLine
     * @see bindService
     */
    fun insureServiceBind(): FileDownloadLine = FileDownloadLine()

    @Deprecated("There is no service in OkDownload, use insureServiceBind instead.")
    @Suppress("DEPRECATION")
    fun insureServiceBindAsync(): FileDownloadLineAsync = FileDownloadLineAsync()

    /**
     * Because the FileDownloader database cannot be compatible with OkDownload database,
     * provide this method to discard the database of FileDownloader. It's better to invoke this
     * method at work thread.
     */
    fun discardFileDownloadDatabase(context: Context) {
        context.deleteDatabase(FILEDOWNLOADER_DATABASE_NAME)
    }

    companion object {
        private const val TAG = "FileDownloader"
        private const val FILEDOWNLOADER_DATABASE_NAME = "filedownloader.db"
        private const val DEFAULT_INTERVAL = 10
        private var globalPost2UIInterval = -1

        val impl: FileDownloader by lazy { FileDownloader() }

        /**
         * Initial a OkDownload instance.
         * This method and [setupOnApplicationOnCreate]
         * cannot be invoked int the same time.
         *
         * @param context                 Android context.
         * @param okHttpClientCustomMaker a maker to build a OkHttpClient.
         * @param maxNetworkThreadCount   the max thread count of thread pool for downloading.
         *                                This parameter is deprecated in OkDownload.
         */
        @Suppress("UNUSED_PARAMETER")
        fun init(
            context: Context,
            okHttpClientCustomMaker: FileDownloadHelper.OkHttpClientCustomMaker? = null,
            maxNetworkThreadCount: Int = 0
        ) {
            setup(context)
            val builder = okDownloadBuilder(context, okHttpClientCustomMaker)
            if (builder != null) OkDownload.setSingletonInstance(builder.build())
        }

        fun okDownloadBuilder(
            context: Context,
            okHttpClientCustomMaker: FileDownloadHelper.OkHttpClientCustomMaker?
        ): OkDownload.Builder? {
            var builder: OkDownload.Builder? = null
            val okHttpClient = okHttpClientCustomMaker?.customMake()
            if (okHttpClient != null) {
                builder = OkDownload.Builder(context)
                builder.connectionFactory(DownloadConnection.Factory { url ->
                    DownloadOkHttp3Connection.Factory()
                        .setBuilder(okHttpClient.newBuilder())
                        .create(url)
                })
            }
            val downloadMonitor = FileDownloadMonitor.downloadMonitor
            if (downloadMonitor != null) {
                if (builder == null) builder = OkDownload.Builder(context)
                builder.monitor(downloadMonitor)
            }
            return builder
        }

        /**
         * You can invoke this method anytime before you using the FileDownloader.
         *
         * @param context the context of Application or Activity etc..
         */
        fun setup(context: Context) {
            FileDownloadHelper.appContext = context.applicationContext
        }

        /**
         * Using this method to setup the FileDownloader only you want to register your own customize
         * components for Filedownloader, otherwise just using [setup] instead.
         *
         * Please invoke this method on the [Application.onCreate] because of the customize
         * components must be assigned before FileDownloader is running.
         *
         * Such as:
         * ```
         * class MyApplication : Application() {
         *     override fun onCreate() {
         *         FileDownloader.setupOnApplicationOnCreate(this)
         *             .idGenerator(MyIdGenerator())
         *             .database(MyDatabase())
         *             ...
         *             .commit()
         *     }
         * }
         * ```
         *
         * @param application the application.
         * @return the customize components maker.
         */
        fun setupOnApplicationOnCreate(
            application: Application
        ): DownloadMgrInitialParams.InitCustomMaker {
            val context = application.applicationContext

            return DownloadMgrInitialParams.InitCustomMaker(context)
        }

        /**
         * For avoiding missing screen frames.
         *
         * This mechanism is used for avoid methods in [FileDownloadListener] is invoked too
         * frequent in result the system missing screen frames in the main thread.
         */
        fun setGlobalPost2UIInterval(intervalMillisecond: Int) {
            globalPost2UIInterval = intervalMillisecond
        }

        /**
         * Only use [BaseDownloadTask.setCallbackProgressMinInterval] in OkDownload.
         */
        @Deprecated("Only use BaseDownloadTask.setCallbackProgressMinInterval in OkDownload.")
        @Suppress("UNUSED_PARAMETER")
        fun setGlobalHandleSubPackageSize(packageSize: Int) {
        }

        /**
         * Avoid missing screen frames, this leads to all callbacks in [FileDownloadListener] do
         * not be invoked at once when it has already achieved to ensure callbacks don't be too
         * frequent
         */
        fun enableAvoidDropFrame() {
            setGlobalPost2UIInterval(DEFAULT_INTERVAL)
        }

        /**
         * Disable avoiding missing screen frames, let all callbacks in [FileDownloadListener]
         * can be invoked at once when it achieve.
         */
        fun disableAvoidDropFrame() {
            setGlobalPost2UIInterval(-1)
        }

        /**
         * `true` if enabled the function of avoiding missing screen frames.
         */
        val isEnabledAvoidDropFrame: Boolean
            get() = globalPost2UIInterval > 0
    }
}
