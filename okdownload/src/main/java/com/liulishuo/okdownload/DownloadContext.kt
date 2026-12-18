/*
 * Copyright (c) 2017 LingoChamp Inc.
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

package com.liulishuo.okdownload

import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.listener.DownloadListener2
import com.liulishuo.okdownload.core.listener.DownloadListenerBunch
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class DownloadContext internal constructor(
    /**
     * The tasks of this context, user must know change this array will effect internal job.
     */
    val tasks: Array<DownloadTask>,
    @get:VisibleForTesting
    val contextListener: DownloadContextListener?,
    private val set: QueueSet
) {

    @Volatile
    var isStarted = false
        get() = field
        @VisibleForTesting set

    private var uiHandler: Handler? = null

    internal constructor(
        tasks: Array<DownloadTask>,
        contextListener: DownloadContextListener?,
        set: QueueSet,
        uiHandler: Handler
    ) : this(tasks, contextListener, set) {
        this.uiHandler = uiHandler
    }

    fun startOnSerial(listener: DownloadListener?) {
        start(listener, true)
    }

    fun startOnParallel(listener: DownloadListener?) {
        start(listener, false)
    }

    /**
     * Start queue.
     *
     * @param listener the listener for each task, if you have already provided
     *                 [contextListener], it's accept `null` for each task's listener.
     * @param isSerial whether download queue serial or parallel.
     */
    fun start(listener: DownloadListener?, isSerial: Boolean) {
        val startTime = SystemClock.uptimeMillis()
        Util.d(TAG, "start $isSerial")
        isStarted = true
        val targetListener: DownloadListener = if (contextListener != null) {
            DownloadListenerBunch.Builder()
                .append(listener)
                .append(QueueAttachListener(this, contextListener, tasks.size))
                .build()
        } else {
            requireNotNull(listener) {
                "A DownloadListener is required when the context has no DownloadContextListener"
            }
        }

        if (isSerial) {
            val scheduleTaskList: MutableList<DownloadTask> = ArrayList()
            scheduleTaskList.addAll(tasks)
            scheduleTaskList.sort()
            executeOnSerialExecutor {
                for (task in scheduleTaskList) {
                    if (!isStarted) {
                        callbackQueueEndOnSerialLoop(task.isAutoCallbackToUIThread)
                        break
                    }
                    task.execute(targetListener)
                }
            }
        } else {
            DownloadTask.enqueue(tasks, targetListener)
        }
        Util.d(TAG, "start finish " + isSerial + " " + (SystemClock.uptimeMillis() - startTime) + "ms")
    }

    fun alter(): AlterContext = AlterContext(this)

    fun stop() {
        if (isStarted) OkDownload.with().downloadDispatcher.cancel(tasks)
        isStarted = false
    }

    private fun callbackQueueEndOnSerialLoop(isAutoCallbackToUIThread: Boolean) {
        val contextListener = contextListener ?: return

        if (isAutoCallbackToUIThread) {
            var uiHandler = uiHandler
            if (uiHandler == null) {
                uiHandler = Handler(Looper.getMainLooper())
                this.uiHandler = uiHandler
            }
            uiHandler.post { contextListener.queueEnd(this@DownloadContext) }
        } else {
            contextListener.queueEnd(this)
        }
    }

    @VisibleForTesting
    fun executeOnSerialExecutor(runnable: Runnable) {
        SERIAL_EXECUTOR.execute(runnable)
    }

    fun toBuilder(): Builder = Builder(set, ArrayList(tasks.asList())).setListener(contextListener)

    class Builder(
        private val set: QueueSet,
        @get:VisibleForTesting
        val boundTaskList: ArrayList<DownloadTask>
    ) {
        private var listener: DownloadContextListener? = null

        constructor() : this(QueueSet())

        constructor(set: QueueSet) : this(set, ArrayList<DownloadTask>())

        fun setListener(listener: DownloadContextListener?): Builder {
            this.listener = listener
            return this
        }

        fun bindSetTask(task: DownloadTask): Builder {
            val index = boundTaskList.indexOf(task)
            if (index >= 0) {
                // replace
                boundTaskList[index] = task
            } else {
                boundTaskList.add(task)
            }

            return this
        }

        fun bind(url: String): DownloadTask {
            val uri = set.dirUri ?: throw IllegalArgumentException(
                "If you want to bind only with url, you have to" +
                    " provide parentPath on QueueSet!"
            )

            return bind(DownloadTask.Builder(url, uri).setFilenameFromResponse(true))
        }

        fun bind(taskBuilder: DownloadTask.Builder): DownloadTask {
            set.headerMapFields?.let { taskBuilder.setHeaderMapFields(it) }
            set.readBufferSizeOrNull?.let { taskBuilder.setReadBufferSize(it) }
            set.flushBufferSizeOrNull?.let { taskBuilder.setFlushBufferSize(it) }
            set.syncBufferSizeOrNull?.let { taskBuilder.setSyncBufferSize(it) }
            set.wifiRequiredOrNull?.let { taskBuilder.setWifiRequired(it) }
            set.syncBufferIntervalMillisOrNull?.let { taskBuilder.setSyncBufferIntervalMillis(it) }
            set.autoCallbackToUIThreadOrNull?.let { taskBuilder.setAutoCallbackToUIThread(it) }
            set.minIntervalMillisCallbackProcessOrNull?.let {
                taskBuilder.setMinIntervalMillisCallbackProcess(it)
            }
            set.passIfAlreadyCompletedOrNull?.let { taskBuilder.setPassIfAlreadyCompleted(it) }

            val task = taskBuilder.build()
            set.tag?.let { task.tag = it }

            boundTaskList.add(task)
            return task
        }

        fun unbind(task: DownloadTask) {
            boundTaskList.remove(task)
        }

        fun unbind(id: Int) {
            @Suppress("UNCHECKED_CAST")
            val list = boundTaskList.clone() as List<DownloadTask>
            for (task in list) {
                if (task.id == id) boundTaskList.remove(task)
            }
        }

        fun build(): DownloadContext =
            DownloadContext(boundTaskList.toTypedArray(), listener, set)
    }

    class QueueSet {
        var headerMapFields: Map<String, List<String>>? = null

        /**
         * The parent directory uri for the tasks bound only with url.
         */
        var dirUri: Uri? = null
            private set

        internal var readBufferSizeOrNull: Int? = null
            private set
        internal var flushBufferSizeOrNull: Int? = null
            private set
        internal var syncBufferSizeOrNull: Int? = null
            private set
        internal var syncBufferIntervalMillisOrNull: Int? = null
            private set
        internal var autoCallbackToUIThreadOrNull: Boolean? = null
            private set
        internal var minIntervalMillisCallbackProcessOrNull: Int? = null
            private set
        internal var passIfAlreadyCompletedOrNull: Boolean? = null
            private set
        internal var wifiRequiredOrNull: Boolean? = null
            private set

        var tag: Any? = null
            private set

        fun setParentPathUri(uri: Uri): QueueSet {
            dirUri = uri
            return this
        }

        fun setParentPathFile(parentPathFile: File): QueueSet {
            if (parentPathFile.isFile) {
                throw IllegalArgumentException("parent path only accept directory path")
            }

            dirUri = Uri.fromFile(parentPathFile)
            return this
        }

        fun setParentPath(parentPath: String): QueueSet = setParentPathFile(File(parentPath))

        val readBufferSize: Int
            get() = readBufferSizeOrNull ?: DownloadTask.Builder.DEFAULT_READ_BUFFER_SIZE

        fun setReadBufferSize(readBufferSize: Int): QueueSet {
            readBufferSizeOrNull = readBufferSize
            return this
        }

        fun setWifiRequired(wifiRequired: Boolean?): QueueSet {
            wifiRequiredOrNull = wifiRequired
            return this
        }

        val isWifiRequired: Boolean
            get() = wifiRequiredOrNull ?: DownloadTask.Builder.DEFAULT_IS_WIFI_REQUIRED

        val flushBufferSize: Int
            get() = flushBufferSizeOrNull ?: DownloadTask.Builder.DEFAULT_FLUSH_BUFFER_SIZE

        fun setFlushBufferSize(flushBufferSize: Int): QueueSet {
            flushBufferSizeOrNull = flushBufferSize
            return this
        }

        val syncBufferSize: Int
            get() = syncBufferSizeOrNull ?: DownloadTask.Builder.DEFAULT_SYNC_BUFFER_SIZE

        fun setSyncBufferSize(syncBufferSize: Int): QueueSet {
            syncBufferSizeOrNull = syncBufferSize
            return this
        }

        val syncBufferIntervalMillis: Int
            get() = syncBufferIntervalMillisOrNull
                ?: DownloadTask.Builder.DEFAULT_SYNC_BUFFER_INTERVAL_MILLIS

        fun setSyncBufferIntervalMillis(syncBufferIntervalMillis: Int): QueueSet {
            syncBufferIntervalMillisOrNull = syncBufferIntervalMillis
            return this
        }

        val isAutoCallbackToUIThread: Boolean
            get() = autoCallbackToUIThreadOrNull
                ?: DownloadTask.Builder.DEFAULT_AUTO_CALLBACK_TO_UI_THREAD

        fun setAutoCallbackToUIThread(autoCallbackToUIThread: Boolean?): QueueSet {
            autoCallbackToUIThreadOrNull = autoCallbackToUIThread
            return this
        }

        val minIntervalMillisCallbackProcess: Int
            get() = minIntervalMillisCallbackProcessOrNull
                ?: DownloadTask.Builder.DEFAULT_MIN_INTERVAL_MILLIS_CALLBACK_PROCESS

        fun setMinIntervalMillisCallbackProcess(minIntervalMillisCallbackProcess: Int?): QueueSet {
            minIntervalMillisCallbackProcessOrNull = minIntervalMillisCallbackProcess
            return this
        }

        fun setTag(tag: Any?): QueueSet {
            this.tag = tag
            return this
        }

        val isPassIfAlreadyCompleted: Boolean
            get() = passIfAlreadyCompletedOrNull
                ?: DownloadTask.Builder.DEFAULT_PASS_IF_ALREADY_COMPLETED

        fun setPassIfAlreadyCompleted(passIfAlreadyCompleted: Boolean): QueueSet {
            passIfAlreadyCompletedOrNull = passIfAlreadyCompleted
            return this
        }

        fun commit(): Builder = Builder(this)
    }

    internal class QueueAttachListener(
        private val hostContext: DownloadContext,
        private val contextListener: DownloadContextListener,
        taskCount: Int
    ) : DownloadListener2() {
        private val remainCount: AtomicInteger = AtomicInteger(taskCount)

        override fun taskStart(task: DownloadTask) {}

        override fun taskEnd(task: DownloadTask, cause: EndCause, realCause: Exception?) {
            val remainCount = remainCount.decrementAndGet()
            contextListener.taskEnd(hostContext, task, cause, realCause, remainCount)
            if (remainCount <= 0) {
                contextListener.queueEnd(hostContext)
                // only log the last one
                Util.d(TAG, "taskEnd and remainCount $remainCount")
            }
        }
    }

    /**
     * The Alter helper for the [DownloadContext].
     */
    class AlterContext internal constructor(private val context: DownloadContext) {

        /**
         * Replace the `oldTask` to the `newTask`
         *
         * @param oldTask the old task which has been added to the context.
         * @param newTask the new task which will be replace the `oldTask` on the
         *                `context`.
         */
        fun replaceTask(oldTask: DownloadTask, newTask: DownloadTask): AlterContext {
            val tasks = context.tasks
            for (i in tasks.indices) {
                val task = tasks[i]
                if (task === oldTask) {
                    tasks[i] = newTask
                }
            }

            return this
        }
    }

    private companion object {
        private const val TAG = "DownloadContext"
        private val SERIAL_EXECUTOR: Executor = ThreadPoolExecutor(
            0,
            Int.MAX_VALUE, 30, TimeUnit.SECONDS, SynchronousQueue(),
            Util.threadFactory("OkDownload Serial", false)
        )
    }
}
