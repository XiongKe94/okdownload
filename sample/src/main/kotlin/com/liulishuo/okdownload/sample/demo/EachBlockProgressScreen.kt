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

package com.liulishuo.okdownload.sample.demo

import android.app.Application
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liulishuo.okdownload.DownloadListener
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.StatusUtil
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.kotlin.listener.createListener
import com.liulishuo.okdownload.kotlin.listener.createListener4WithSpeed
import com.liulishuo.okdownload.sample.R
import com.liulishuo.okdownload.sample.ui.DemoScaffold
import com.liulishuo.okdownload.sample.ui.DemoTheme
import com.liulishuo.okdownload.sample.ui.LabeledProgress
import com.liulishuo.okdownload.sample.util.DemoUtil

/** Progress state of the whole task or of one of its blocks. */
class ProgressRowState(title: String) {
    var title by mutableStateOf(title)
    var progress by mutableFloatStateOf(0f)
    var speed by mutableStateOf("")

    /** Length used to turn offsets into a progress ratio. */
    var total: Long = 0L

    fun update(offset: Long) {
        progress = DemoUtil.progress(offset, total)
    }
}

/** On this demo we will download a task and display each block progress for it. */
class EachBlockProgressViewModel(private val app: Application) : ViewModel() {

    private val task = createTask(URL)

    /** Side tasks started by [startSameTask] / [startSameFileTask], cancelled in [onCleared]. */
    private val sideTasks = mutableListOf<DownloadTask>()

    var status by mutableStateOf("")
        private set
    var extInfo by mutableStateOf("")
        private set
    var running by mutableStateOf(false)
        private set
    val taskRow = ProgressRowState("Task")
    val blockRows = mutableStateListOf<ProgressRowState>()

    init {
        val storeStatus = StatusUtil.getStatus(task)
        status = storeStatus.toString()
        if (storeStatus == StatusUtil.Status.COMPLETED) taskRow.progress = 1f
        StatusUtil.getCurrentInfo(task)?.let { info ->
            Log.d(TAG, "init status with: $info")
            bindInfo(info)
        }
    }

    private fun createTask(url: String): DownloadTask =
        DownloadTask.Builder(url, DemoUtil.parentFile(app))
            .setFilename("each-block-progress-test")
            // the minimal interval millisecond for callback progress
            .setMinIntervalMillisCallbackProcess(64)
            // ignore the same task has already completed in the past.
            .setPassIfAlreadyCompleted(false)
            .build()

    private fun bindInfo(info: BreakpointInfo) {
        taskRow.title = rangeTitle("Task", 0, info.totalLength)
        taskRow.total = info.totalLength
        taskRow.update(info.totalOffset)

        blockRows.clear()
        for (index in 0 until info.blockCount) {
            val block = info.getBlock(index)
            blockRows += ProgressRowState(rangeTitle("Block$index", block.rangeLeft, block.rangeRight))
                .apply {
                    total = block.contentLength
                    update(block.currentOffset)
                }
        }
    }

    fun startOrCancel() {
        if (running) task.cancel() else start()
    }

    /** Start the same task again while it is running: it ends with `SAME_TASK_BUSY`. */
    fun startSameTask() {
        if (!running) return
        createTask(URL).also { sideTasks += it }.enqueue(createSampleListener())
    }

    /** Start another url to the same file while it is running: it ends with `FILE_BUSY`. */
    fun startSameFileTask() {
        if (!running) return
        createTask(ANOTHER_URL).also { sideTasks += it }.enqueue(createSampleListener())
    }

    private fun start() {
        running = true
        task.enqueue(createListener4WithSpeed(
            onTaskStart = { status = app.getString(R.string.task_start) },
            onInfoReadyWithSpeed = { _, info, _, _ -> bindInfo(info) },
            onConnectStart = { _, blockIndex, requestHeaders ->
                status = "connectStart $blockIndex $requestHeaders"
            },
            onConnectEnd = { _, blockIndex, responseCode, responseHeaders ->
                status = "connectEnd $blockIndex $responseCode $responseHeaders"
            },
            onProgressBlockWithSpeed = { _, blockIndex, currentBlockOffset, blockSpeed ->
                blockRows.getOrNull(blockIndex)?.apply {
                    update(currentBlockOffset)
                    speed = blockSpeed.speed()
                }
            },
            onProgressWithSpeed = { _, currentOffset, taskSpeed ->
                status = app.getString(R.string.fetch_progress)
                taskRow.update(currentOffset)
                taskRow.speed = taskSpeed.speed()
            },
            onBlockEndWithSpeed = { _, blockIndex, _, blockSpeed ->
                blockRows.getOrNull(blockIndex)?.speed = blockSpeed.averageSpeed()
            },
        ) { _, cause, realCause, taskSpeed ->
            status = cause.toString()
            taskRow.speed = taskSpeed.averageSpeed()
            running = false
            realCause?.let { Log.e(TAG, "download error", it) }
        })
    }

    private fun createSampleListener(): DownloadListener = createListener(
        onTaskStart = { extInfo = app.getString(R.string.task_start) },
        onConnectTrialStart = { _, _ -> extInfo = app.getString(R.string.connect_trial_start) },
        onConnectTrialEnd = { _, _, _ -> extInfo = app.getString(R.string.connect_trial_end) },
        onDownloadFromBeginning = { _, _, _ ->
            extInfo = app.getString(R.string.download_from_beginning)
        },
        onDownloadFromBreakpoint = { _, _ ->
            extInfo = app.getString(R.string.download_from_breakpoint)
        },
        onConnectStart = { _, _, _ -> extInfo = app.getString(R.string.connect_start) },
        onConnectEnd = { _, _, _, _ -> extInfo = app.getString(R.string.connect_end) },
        onFetchStart = { _, _, _ -> extInfo = app.getString(R.string.fetch_start) },
        onFetchProgress = { _, _, _ -> extInfo = app.getString(R.string.fetch_progress) },
        onFetchEnd = { _, _, _ -> extInfo = app.getString(R.string.fetch_end) },
    ) { task, cause, _ -> extInfo = "Task${task.id} End with: $cause" }

    override fun onCleared() {
        task.cancel()
        sideTasks.forEach(DownloadTask::cancel)
    }

    private companion object {
        const val TAG = "EachBlockProgress"
        const val URL = "https://cdn.llscdn.com/yy/files/xs8qmxn8-lls-LLS-5.8-800-20171207-111607.apk"
        const val ANOTHER_URL = "http://dldir1.qq.com/weixin/android/seixin6516android1120.apk"

        fun rangeTitle(prefix: String, left: Long, right: Long): String =
            "$prefix(${Util.humanReadableBytes(left, true)}~${Util.humanReadableBytes(right, true)})"
    }
}

@Composable
fun EachBlockProgressScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as Application
    val vm = viewModel { EachBlockProgressViewModel(app) }
    EachBlockProgressContent(
        status = vm.status,
        taskRow = vm.taskRow,
        blockRows = vm.blockRows,
        running = vm.running,
        extInfo = vm.extInfo,
        onStartOrCancel = vm::startOrCancel,
        onStartSameTask = vm::startSameTask,
        onStartSameFileTask = vm::startSameFileTask,
        onBack = onBack,
    )
}

/** Stateless UI of [EachBlockProgressScreen], shared by the real page and the previews. */
@Composable
private fun EachBlockProgressContent(
    status: String,
    taskRow: ProgressRowState,
    blockRows: List<ProgressRowState>,
    running: Boolean,
    extInfo: String,
    onStartOrCancel: () -> Unit,
    onStartSameTask: () -> Unit,
    onStartSameFileTask: () -> Unit,
    onBack: () -> Unit,
) {
    DemoScaffold(title = stringResource(R.string.each_block_progress_title), onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(status, style = MaterialTheme.typography.bodyLarge, maxLines = 4)
            LabeledProgress(taskRow.title, taskRow.progress, trailing = taskRow.speed)
            blockRows.forEach { row ->
                LabeledProgress(row.title, row.progress, trailing = row.speed)
            }
            Button(onClick = onStartOrCancel, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (running) R.string.cancel else R.string.start))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onStartSameTask,
                    enabled = running,
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.start_same_task)) }
                OutlinedButton(
                    onClick = onStartSameFileTask,
                    enabled = running,
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.start_same_file_task)) }
            }
            Text(extInfo, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Preview(showBackground = true, heightDp = 720)
@Composable
private fun EachBlockProgressPreview() {
    fun row(title: String, progress: Float, speed: String) =
        ProgressRowState(title).apply {
            this.progress = progress
            this.speed = speed
        }
    DemoTheme {
        EachBlockProgressContent(
            status = "fetchProgress",
            taskRow = row("Task(0B~45.6 MB)", 0.42f, "2.4 MB/s"),
            blockRows = listOf(
                row("Block 0(0B~11.4 MB)", 0.8f, "640 kB/s"),
                row("Block 1(11.4 MB~22.8 MB)", 0.55f, "600 kB/s"),
                row("Block 2(22.8 MB~34.2 MB)", 0.3f, "580 kB/s"),
                row("Block 3(34.2 MB~45.6 MB)", 0.05f, "560 kB/s"),
            ),
            running = true,
            extInfo = "",
            onStartOrCancel = {},
            onStartSameTask = {},
            onStartSameFileTask = {},
            onBack = {},
        )
    }
}
