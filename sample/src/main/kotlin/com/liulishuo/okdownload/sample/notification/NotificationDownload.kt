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

package com.liulishuo.okdownload.sample.notification

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.SpeedCalculator
import com.liulishuo.okdownload.StatusUtil
import com.liulishuo.okdownload.UnifiedListenerManager
import com.liulishuo.okdownload.core.breakpoint.BlockInfo
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.listener.DownloadListener4WithSpeed
import com.liulishuo.okdownload.core.listener.assist.Listener4SpeedAssistExtend
import com.liulishuo.okdownload.sample.util.DemoUtil
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-wide holder of the notification demo: the download keeps running (and showing its
 * progress on the notification) after the user leaves the demo page, and listeners are managed
 * through a [UnifiedListenerManager] so the page can re-attach any time.
 */
object NotificationDownload {
    private val listenerManager = UnifiedListenerManager()
    private val _running = MutableStateFlow(false)

    @Volatile private var task: DownloadTask? = null
    @Volatile private var listener: NotificationSampleListener? = null

    /** Whether the task is pending or running. */
    val running: StateFlow<Boolean> = _running.asStateFlow()

    @Synchronized
    private fun taskOf(context: Context): DownloadTask = task ?: DownloadTask
        .Builder(DemoUtil.URL, DemoUtil.parentFile(context))
        .setFilename("notification-file.apk")
        // if there is the same task has been completed download, just delete it and
        // re-download automatically.
        .setPassIfAlreadyCompleted(false)
        .setMinIntervalMillisCallbackProcess(80)
        // because for the notification we don't need make sure invoke on the ui thread, so
        // just let callback no need callback to the ui thread.
        .setAutoCallbackToUIThread(false)
        .build()
        .also { task = it }

    @Synchronized
    private fun listenerOf(context: Context): NotificationSampleListener = listener
        ?: NotificationSampleListener(context.applicationContext) { _running.value = false }
            .also { listener = it }

    /** Sync [running] with the real status of the task, e.g. when the demo page is opened. */
    fun refresh(context: Context) {
        val task = taskOf(context)
        _running.value = StatusUtil.isSameTaskPendingOrRunning(task)
        if (_running.value) {
            listenerManager.attachListener(task, listenerOf(context))
            listenerManager.addAutoRemoveListenersWhenTaskEnd(task.id)
        } else {
            // e.g. the process was killed while downloading: the "ongoing" notification is stale.
            NotificationManagerCompat.from(context).cancel(task.id)
        }
    }

    fun start(context: Context) {
        val task = taskOf(context)
        _running.value = true
        listenerManager.addAutoRemoveListenersWhenTaskEnd(task.id)
        listenerManager.enqueueTaskWithUnifiedListener(task, listenerOf(context))
    }

    /**
     * Cancel the task and clear its notification. The task is (re)built through [taskOf] so the
     * notification id is known even in a fresh process where nothing has been started yet.
     */
    fun cancel(context: Context) {
        val task = taskOf(context)
        task.cancel()
        NotificationManagerCompat.from(context).cancel(task.id)
    }
}

/** Handles the "Cancel" action of the download notification. */
class NotificationCancelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        NotificationDownload.cancel(context)
    }
}

/** Shows the progress of a task on a notification. */
class NotificationSampleListener(
    private val context: Context,
    private val onTaskEnd: () -> Unit,
) : DownloadListener4WithSpeed() {

    private var totalLength = 0L
    private val handler = Handler(Looper.getMainLooper())
    private val builder: NotificationCompat.Builder

    /**
     * Callbacks arrive on several download threads (no auto callback to the UI thread), so every
     * mutation of the shared [builder] together with its [notify] is serialized on this lock.
     */
    private val lock = Any()

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "OkDownloadSample",
                NotificationManager.IMPORTANCE_LOW,
            )
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }

        val cancelIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, NotificationCancelReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentTitle("OkDownloadSample")
            .setContentText("Download a task showing on notification sample")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .addAction(NotificationCompat.Action(0, "Cancel", cancelIntent))
    }

    @SuppressLint("MissingPermission") // checked by canNotify()
    private fun notify(task: DownloadTask) {
        if (canNotify()) NotificationManagerCompat.from(context).notify(task.id, builder.build())
    }

    /** Mutate the [builder] and post it, serialized against the other callback threads. */
    private inline fun update(task: DownloadTask, block: NotificationCompat.Builder.() -> Unit) {
        synchronized(lock) {
            builder.block()
            notify(task)
        }
    }

    /** Show [offset] on a permille scale (no Int overflow), indeterminate when length is unknown. */
    private fun NotificationCompat.Builder.setProgressOf(offset: Long): NotificationCompat.Builder {
        val total = totalLength
        return if (total <= 0) {
            setProgress(0, 0, true)
        } else {
            val permille = (offset * PROGRESS_MAX / total).coerceIn(0L, PROGRESS_MAX.toLong())
            setProgress(PROGRESS_MAX, permille.toInt(), false)
        }
    }

    private fun canNotify(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

    override fun taskStart(task: DownloadTask) {
        Log.d(TAG, "taskStart")
        update(task) {
            setTicker("taskStart")
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentText("The task is started")
                .setProgress(0, 0, true)
        }
    }

    override fun connectStart(
        task: DownloadTask,
        blockIndex: Int,
        requestHeaderFields: MutableMap<String, MutableList<String>>,
    ) {
        update(task) {
            setTicker("connectStart")
                .setContentText("The connect of $blockIndex block for this task is connecting")
                .setProgress(0, 0, true)
        }
    }

    override fun connectEnd(
        task: DownloadTask,
        blockIndex: Int,
        responseCode: Int,
        responseHeaderFields: MutableMap<String, MutableList<String>>,
    ) {
        update(task) {
            setTicker("connectEnd")
                .setContentText("The connect of $blockIndex block for this task is connected")
                .setProgress(0, 0, true)
        }
    }

    override fun infoReady(
        task: DownloadTask,
        info: BreakpointInfo,
        fromBreakpoint: Boolean,
        model: Listener4SpeedAssistExtend.Listener4SpeedModel,
    ) {
        Log.d(TAG, "infoReady $info $fromBreakpoint")
        update(task) {
            totalLength = info.totalLength
            setTicker(if (fromBreakpoint) "fromBreakpoint" else "fromBeginning")
                .setContentText("This task is download fromBreakpoint[$fromBreakpoint]")
                .setProgressOf(info.totalOffset)
        }
    }

    override fun progressBlock(
        task: DownloadTask,
        blockIndex: Int,
        currentBlockOffset: Long,
        blockSpeed: SpeedCalculator,
    ) = Unit

    override fun progress(task: DownloadTask, currentOffset: Long, taskSpeed: SpeedCalculator) {
        update(task) {
            setContentText("downloading with speed: ${taskSpeed.speed()}")
                .setProgressOf(currentOffset)
        }
    }

    override fun blockEnd(
        task: DownloadTask,
        blockIndex: Int,
        info: BlockInfo?,
        blockSpeed: SpeedCalculator,
    ) = Unit

    override fun taskEnd(
        task: DownloadTask,
        cause: EndCause,
        realCause: Exception?,
        taskSpeed: SpeedCalculator,
    ) {
        Log.d(TAG, "taskEnd $cause $realCause")
        synchronized(lock) {
            builder.setOngoing(false)
                .setAutoCancel(true)
                .setTicker("taskEnd $cause")
                .setContentText("task end $cause average speed: ${taskSpeed.averageSpeed()}")
            if (cause == EndCause.COMPLETED) {
                builder.setProgress(1, 1, false)
            } else {
                builder.setProgress(0, 0, false)
            }
        }
        // On some phones too frequent notifications for the same id would be ignored.
        handler.postDelayed({
            onTaskEnd()
            synchronized(lock) {
                // A canceled task has its notification cleared by NotificationDownload.cancel,
                // don't post it back.
                if (cause == EndCause.CANCELED) {
                    NotificationManagerCompat.from(context).cancel(task.id)
                } else {
                    notify(task)
                }
            }
        }, 100)
    }

    private companion object {
        const val TAG = "NotificationDownload"
        const val CHANNEL_ID = "okdownload"
        const val PROGRESS_MAX = 1000
    }
}
