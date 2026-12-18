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

import android.util.SparseArray
import androidx.annotation.RestrictTo
import androidx.annotation.VisibleForTesting
import com.liulishuo.filedownloader.progress.ProgressAssist
import com.liulishuo.filedownloader.retry.RetryAssist
import com.liulishuo.filedownloader.status.StatusAssist
import com.liulishuo.filedownloader.util.FileDownloadUtils
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.core.Util
import java.io.File
import java.util.regex.Pattern

class DownloadTaskAdapter(url: String) : BaseDownloadTask, BaseDownloadTask.IRunningTask {

    @get:VisibleForTesting
    val builder: Builder = Builder(url)

    /**
     * The assembled OkDownload task, `null` until [insureAssembleDownloadTask] runs.
     */
    @set:VisibleForTesting
    var downloadTaskOrNull: DownloadTask? = null

    private val finishListenerList: MutableList<BaseDownloadTask.FinishListener> = ArrayList()
    private var fileDownloadListener: FileDownloadListener? = null

    var compatListener: CompatListenerAdapter? = null
        private set

    private var autoRetryTimesValue = 0
    private var callbackProgressCount = DEFAULT_CALLBACK_PROGRESS_COUNT

    @get:VisibleForTesting
    val statusAssist: StatusAssist = StatusAssist()

    var progressAssist: ProgressAssist? = null
        private set

    var retryAssist: RetryAssist? = null
        private set

    @Volatile
    private var attachKeyValue = 0

    @Volatile
    private var isAddedToList = false

    private val insureDownloadTaskAssembledLock = Any()
    private var tagValue: Any? = null
    private var tagWithKey: SparseArray<Any?>? = null

    val downloadTask: DownloadTask
        get() {
            insureAssembleDownloadTask()
            return downloadTaskOrNull!!
        }

    val finishListeners: List<BaseDownloadTask.FinishListener>
        get() = finishListenerList

    override fun setMinIntervalUpdateSpeed(minIntervalUpdateSpeedMs: Int): BaseDownloadTask = this

    override fun setPath(path: String): BaseDownloadTask {
        builder.path = path
        return this
    }

    override fun setPath(path: String, pathAsDirectory: Boolean): BaseDownloadTask {
        builder.path = path
        builder.pathAsDirectory = pathAsDirectory
        return this
    }

    override fun setListener(listener: FileDownloadListener?): BaseDownloadTask {
        this.fileDownloadListener = listener
        return this
    }

    override fun setCallbackProgressTimes(callbackProgressCount: Int): BaseDownloadTask {
        this.callbackProgressCount = callbackProgressCount
        progressAssist = ProgressAssist(callbackProgressCount)
        return this
    }

    override fun setCallbackProgressMinInterval(minIntervalMillis: Int): BaseDownloadTask {
        builder.minIntervalMillisCallbackProgress = minIntervalMillis
        return this
    }

    override fun setCallbackProgressIgnored(): BaseDownloadTask {
        setCallbackProgressTimes(-1)
        return this
    }

    override fun setTag(tag: Any?): BaseDownloadTask {
        this.tagValue = tag
        return this
    }

    override fun setTag(key: Int, tag: Any?): BaseDownloadTask {
        val tagWithKey = tagWithKey ?: SparseArray<Any?>().also { tagWithKey = it }
        tagWithKey.put(key, tag)
        return this
    }

    override fun setForceReDownload(isForceReDownload: Boolean): BaseDownloadTask {
        builder.forceReDownload = isForceReDownload
        return this
    }

    @Deprecated("Replace with addFinishListener", ReplaceWith("addFinishListener(finishListener)"))
    override fun setFinishListener(finishListener: BaseDownloadTask.FinishListener?): BaseDownloadTask {
        addFinishListener(finishListener)
        return this
    }

    override fun addFinishListener(finishListener: BaseDownloadTask.FinishListener?): BaseDownloadTask {
        if (finishListener == null) return this
        if (finishListenerList.contains(finishListener)) return this
        finishListenerList.add(finishListener)
        return this
    }

    override fun removeFinishListener(finishListener: BaseDownloadTask.FinishListener?): Boolean =
        finishListener != null && finishListenerList.remove(finishListener)

    override fun setAutoRetryTimes(autoRetryTimes: Int): BaseDownloadTask {
        this.autoRetryTimesValue = autoRetryTimes
        if (autoRetryTimes > 0) {
            retryAssist = RetryAssist(autoRetryTimes)
        }
        return this
    }

    override fun addHeader(name: String, value: String): BaseDownloadTask {
        builder.headerMap[name] = value
        return this
    }

    override fun addHeader(line: String): BaseDownloadTask {
        // java.lang.String#split/#trim semantics, as in the Java original.
        val parsed = HEADER_SEPARATOR.split(line)
        val name = parsed[0].trim { it <= ' ' }
        val value = parsed[1].trim { it <= ' ' }
        addHeader(name, value)
        return this
    }

    override fun removeAllHeaders(name: String): BaseDownloadTask {
        builder.headerMap.remove(name)
        return this
    }

    override fun setSyncCallback(syncCallback: Boolean): BaseDownloadTask {
        builder.autoCallbackToUIThread = !syncCallback
        return this
    }

    override fun setWifiRequired(isWifiRequired: Boolean): BaseDownloadTask {
        builder.isWifiRequired = isWifiRequired
        return this
    }

    @Deprecated(
        "please use asInQueueTask first and when you need to enqueue this task to the global "
            + "queue to make this task is ready to be assembled by the queue which makes up of "
            + "the same listener task, just invoke InQueueTask.enqueue.",
        ReplaceWith("asInQueueTask().enqueue()")
    )
    override fun ready(): Int = asInQueueTask().enqueue()

    override fun asInQueueTask(): BaseDownloadTask.InQueueTask = InQueueTaskImpl(this)

    override fun reuse(): Boolean {
        if (isRunning) {
            Util.w(
                TAG, "This task[" + id + "] is running, if you want start the same task,"
                    + " please create a new one by FileDownloader#create"
            )
            return false
        }
        attachKeyValue = 0
        isAddedToList = false
        return true
    }

    override val isUsing: Boolean
        get() = statusAssist.isUsing

    override val isRunning: Boolean
        get() {
            val downloadTask = downloadTaskOrNull ?: return false
            return OkDownload.with().downloadDispatcher.isRunning(downloadTask)
        }

    override val isAttached: Boolean
        get() = attachKeyValue != 0

    override fun start(): Int {
        insureAssembleDownloadTask()
        FileDownloadList.impl.addIndependentTask(this)
        downloadTaskOrNull!!.enqueue(compatListener!!)
        return downloadTaskOrNull!!.id
    }

    fun insureAssembleDownloadTask() {
        synchronized(insureDownloadTaskAssembledLock) {
            if (downloadTaskOrNull != null) return
        }
        val downloadTask = builder.build()
        downloadTaskOrNull = downloadTask
        compatListener = CompatListenerAdapter.create(fileDownloadListener)
        if (progressAssist == null) {
            progressAssist = ProgressAssist(callbackProgressCount)
        }
        statusAssist.downloadTask = downloadTask
        downloadTask.addTag(KEY_TASK_ADAPTER, this)
    }

    override fun pause(): Boolean {
        @Suppress("DEPRECATION")
        return cancel()
    }

    @Deprecated("replace with pause", ReplaceWith("pause()"))
    override fun cancel(): Boolean {
        val downloadTask = downloadTaskOrNull ?: return true
        return OkDownload.with().downloadDispatcher.cancel(downloadTask)
    }

    override val id: Int
        get() {
            insureAssembleDownloadTask()
            return downloadTaskOrNull!!.id
        }

    @Deprecated("Used id instead.", ReplaceWith("id"))
    override val downloadId: Int
        get() = id

    override val url: String
        get() = builder.url

    override val callbackProgressTimes: Int
        get() = callbackProgressCount

    override val callbackProgressMinInterval: Int
        get() = builder.minIntervalMillisCallbackProgress

    override val path: String?
        get() = builder.path

    override val isPathAsDirectory: Boolean
        get() = builder.pathAsDirectory

    override val filename: String?
        get() {
            if (builder.pathAsDirectory) {
                return null
            }
            // Like `new File(path)` in Java, this throws a NullPointerException without a path.
            return File(builder.path!!).name
        }

    override val targetFilePath: String?
        get() = FileDownloadUtils.getTargetFilePath(builder.path, builder.pathAsDirectory, filename)

    override val listener: FileDownloadListener?
        get() = fileDownloadListener

    @Deprecated("replace with smallFileSoFarBytes", ReplaceWith("smallFileSoFarBytes"))
    override val soFarBytes: Int
        get() = soFarBytesInLong.toInt()

    val soFarBytesInLong: Long
        get() {
            val downloadTask = downloadTaskOrNull ?: return 0L
            val info = downloadTask.info
            if (info != null) {
                return info.totalOffset
            }
            return 0L
        }

    override val smallFileSoFarBytes: Int
        get() = largeFileSoFarBytes.toInt()

    override val largeFileSoFarBytes: Long
        get() = progressAssist?.sofarBytes ?: 0

    @Deprecated("replace with smallFileTotalBytes", ReplaceWith("smallFileTotalBytes"))
    override val totalBytes: Int
        get() = totalBytesInLong.toInt()

    val totalBytesInLong: Long
        get() {
            val downloadTask = downloadTaskOrNull ?: return 0L
            val info = downloadTask.info
            if (info != null) {
                return info.totalLength
            }
            return 0L
        }

    override val smallFileTotalBytes: Int
        get() = largeFileTotalBytes.toInt()

    override val largeFileTotalBytes: Long
        get() {
            val downloadTask = downloadTaskOrNull ?: return 0L
            val info = downloadTask.info
            if (info != null) {
                return info.totalLength
            }
            return 0
        }

    // The progress assist is only created on setCallbackProgressTimes or assembling, reading the
    // speed before that throws a NullPointerException as in the Java original.
    override val speed: Int
        get() = progressAssist!!.speed.toInt()

    override val status: Byte
        get() = statusAssist.status

    override val isForceReDownload: Boolean
        get() = builder.forceReDownload

    // The compat listener only exists once the task is assembled; reading these before that throws
    // a NullPointerException as in the Java original.

    @Deprecated("Replaced with errorCause", ReplaceWith("errorCause"))
    override val ex: Throwable?
        get() = compatListener!!.listenerAssist.exception

    override val errorCause: Throwable?
        @Suppress("DEPRECATION")
        get() = ex

    override val isReusedOldFile: Boolean
        get() = compatListener!!.listenerAssist.isReuseOldFile

    override val tag: Any?
        get() = tagValue

    override fun getTag(key: Int): Any? = tagWithKey?.get(key)

    @Deprecated("Use isResuming instead.", ReplaceWith("isResuming"))
    override val isContinue: Boolean
        get() = isResuming

    override val isResuming: Boolean
        get() = compatListener!!.listenerAssist.isResumable

    override val etag: String?
        get() = compatListener!!.listenerAssist.etag

    override val autoRetryTimes: Int
        get() = autoRetryTimesValue

    override val retryingTimes: Int
        get() {
            val retryAssist = retryAssist
            if (retryAssist != null) return retryAssist.retriedTimes + 1
            return 0
        }

    override val isSyncCallback: Boolean
        get() = !builder.autoCallbackToUIThread

    override val isLargeFile: Boolean
        get() = fileDownloadListener is FileDownloadLargeFileListener

    override val isWifiRequired: Boolean
        get() = builder.isWifiRequired

    // implement BaseDownload.IRunningTask

    override val origin: BaseDownloadTask
        get() = this

    override val messageHandler: ITaskHunter.IMessageHandler?
        get() = null

    override fun `is`(id: Int): Boolean = this.id == id

    override fun `is`(listener: FileDownloadListener?): Boolean = fileDownloadListener === listener

    override val isOver: Boolean
        get() = statusAssist.isOver

    override val attachKey: Int
        get() = attachKeyValue

    override fun setAttachKeyByQueue(key: Int) {
        this.attachKeyValue = key
    }

    override fun setAttachKeyDefault() {
        val listener = listener
        val key: Int = listener?.hashCode() ?: hashCode()
        this.attachKeyValue = key
    }

    override val isMarkedAdded2List: Boolean
        get() = isAddedToList

    override fun markAdded2List() {
        isAddedToList = true
    }

    override fun free() {}

    override fun startTaskByQueue() {}

    override fun startTaskByRescue() {}

    override val pauseLock: Any?
        get() = null

    override val isContainFinishListener: Boolean
        get() = finishListenerList.isNotEmpty()

    fun replaceListener(fileDownloadListener: FileDownloadListener?) {
        setListener(fileDownloadListener)
        val downloadTask = downloadTaskOrNull ?: return

        val compatListener = CompatListenerAdapter.create(this.fileDownloadListener)
        this.compatListener = compatListener
        downloadTask.replaceListener(compatListener)
    }

    @RestrictTo(RestrictTo.Scope.LIBRARY)
    class Builder internal constructor(internal val url: String) {
        internal var path: String? = null
        internal var pathAsDirectory = false
        internal var minIntervalMillisCallbackProgress = DEFAULT_CALLBACK_PROGRESS_MIN_INTERVAL_MILLIS
        internal var forceReDownload = false
        val headerMap: MutableMap<String, String> = HashMap()
        internal var isWifiRequired = false
        internal var autoCallbackToUIThread = true

        internal fun build(): DownloadTask {
            val path = path ?: FileDownloadUtils.getDefaultSaveFilePath(url).also { path = it }
            val builder: DownloadTask.Builder = if (pathAsDirectory) {
                DownloadTask.Builder(url, path, null)
            } else {
                DownloadTask.Builder(url, File(path))
            }
            builder.setMinIntervalMillisCallbackProcess(minIntervalMillisCallbackProgress)
            builder.setPassIfAlreadyCompleted(!forceReDownload)
            builder.setWifiRequired(isWifiRequired)
            for ((key, value) in headerMap) {
                builder.addHeader(key, value)
            }
            builder.setAutoCallbackToUIThread(autoCallbackToUIThread)
            return builder.build()
        }
    }

    internal class InQueueTaskImpl(
        val downloadTaskAdapter: DownloadTaskAdapter
    ) : BaseDownloadTask.InQueueTask {

        override fun enqueue(): Int {
            FileDownloadList.impl.addQueueTask(downloadTaskAdapter)
            return downloadTaskAdapter.id
        }
    }

    companion object {
        private const val DEFAULT_CALLBACK_PROGRESS_COUNT = 100
        internal const val DEFAULT_CALLBACK_PROGRESS_MIN_INTERVAL_MILLIS = 10
        private const val TAG = "DownloadTaskAdapter"
        const val KEY_TASK_ADAPTER = Int.MIN_VALUE
        private val HEADER_SEPARATOR: Pattern = Pattern.compile(":")
    }
}
