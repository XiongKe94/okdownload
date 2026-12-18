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
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liulishuo.okdownload.DownloadContext
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.SpeedCalculator
import com.liulishuo.okdownload.kotlin.listener.createDownloadContextListener
import com.liulishuo.okdownload.kotlin.listener.createListener1
import com.liulishuo.okdownload.sample.R
import com.liulishuo.okdownload.sample.ui.DemoScaffold
import com.liulishuo.okdownload.sample.ui.DemoTheme
import com.liulishuo.okdownload.sample.ui.LabeledProgress
import com.liulishuo.okdownload.sample.ui.SerialParallelSelector
import com.liulishuo.okdownload.sample.util.DemoUtil
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One of the few progress slots that display the currently running tasks. */
class BunchSlotState {
    /** Id of the task displayed on this slot, `0` when the slot is free. */
    var taskId = 0
    var info by mutableStateOf("-")
    var progress by mutableFloatStateOf(0f)
}

/** On this demo we will download hundreds of tasks on bunch and display processes of them. */
class BunchDownloadViewModel(app: Application) : ViewModel() {

    private val bunchDir = File(DemoUtil.parentFile(app), "bunch")
    private var downloadContext: DownloadContext? = null
    private var speedCalculator = SpeedCalculator()
    private val lastOffsets = HashMap<Int, Long>()
    private val totalCount = BUNCH_URLS.size
    private var currentCount = 0

    val slots = List(SLOT_COUNT) { BunchSlotState() }
    var running by mutableStateOf(false)
        private set
    var isSerial by mutableStateOf(true)
    var bunchInfo by mutableStateOf("Total Progress: 0/$totalCount")
        private set
    var bunchProgress by mutableFloatStateOf(0f)
        private set

    fun startOrCancel() {
        if (running) downloadContext?.stop() else start()
    }

    private fun start() {
        val startTime = SystemClock.uptimeMillis()
        running = true
        val builder = DownloadContext.QueueSet()
            .setParentPathFile(bunchDir)
            .setMinIntervalMillisCallbackProcess(300)
            .commit()
        BUNCH_URLS.forEachIndexed { index, url -> builder.bind(url).addTag(INDEX_TAG, index) }

        currentCount = 0
        lastOffsets.clear()
        speedCalculator = SpeedCalculator()
        slots.forEach {
            it.taskId = 0
            it.info = "-"
            it.progress = 0f
        }
        updateBunchInfo()

        val context = builder.setListener(createDownloadContextListener { running = false }).build()
        downloadContext = context
        context.start(
            createListener1(
                taskStart = { task, _ -> fillSlotInfo(task, "start") },
                retry = { task, _ -> fillSlotInfo(task, "retry") },
                connected = { task, _, currentOffset, _ ->
                    // a task resuming from a breakpoint didn't download its current offset now
                    lastOffsets[task.id] = currentOffset
                    fillSlotInfo(task, "connected")
                },
                progress = { task, currentOffset, totalLength ->
                    val lastOffset = lastOffsets.put(task.id, currentOffset) ?: currentOffset
                    val increase = currentOffset - lastOffset
                    speedCalculator.downloading(increase)
                    updateBunchInfo()
                    fillSlotInfo(task, "progress")
                    slotOf(task.id)?.progress = DemoUtil.progress(currentOffset, totalLength)
                },
            ) { task, cause, _, _ ->
                fillSlotInfo(task, "end $cause")
                currentCount += 1
                updateBunchInfo()
                slots.forEach { if (it.taskId == task.id) it.taskId = 0 }
            },
            isSerial,
        )
        Log.d(TAG, "start bunch task consume ${SystemClock.uptimeMillis() - startTime} ms")
    }

    fun deleteFiles() {
        if (running) return
        viewModelScope.launch { withContext(Dispatchers.IO) { DemoUtil.deleteDir(bunchDir, TAG) } }
    }

    private fun fillSlotInfo(task: DownloadTask, info: String) {
        val slot = slotOf(task.id) ?: return
        slot.info = "Task: ${task.getTag(INDEX_TAG)} [$info]"
    }

    /** Find the slot showing [taskId], or occupy a free one. */
    private fun slotOf(taskId: Int): BunchSlotState? =
        slots.firstOrNull { it.taskId == taskId }
            ?: slots.firstOrNull { it.taskId == 0 }?.also { it.taskId = taskId }

    private fun updateBunchInfo() {
        bunchInfo = "Total Progress: $currentCount/$totalCount(${speedCalculator.speed()})"
        bunchProgress = currentCount.toFloat() / totalCount
    }

    override fun onCleared() {
        downloadContext?.stop()
    }

    private companion object {
        const val TAG = "BunchDownload"
        const val INDEX_TAG = 1
        const val SLOT_COUNT = 5
    }
}

@Composable
fun BunchDownloadScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as Application
    val vm = viewModel { BunchDownloadViewModel(app) }
    BunchDownloadContent(
        isSerial = vm.isSerial,
        running = vm.running,
        bunchInfo = vm.bunchInfo,
        bunchProgress = vm.bunchProgress,
        slots = vm.slots,
        onSerialChange = { vm.isSerial = it },
        onStartOrCancel = vm::startOrCancel,
        onDeleteFiles = vm::deleteFiles,
        onBack = onBack,
    )
}

/** Stateless UI of [BunchDownloadScreen], shared by the real page and the previews. */
@Composable
private fun BunchDownloadContent(
    isSerial: Boolean,
    running: Boolean,
    bunchInfo: String,
    bunchProgress: Float,
    slots: List<BunchSlotState>,
    onSerialChange: (Boolean) -> Unit,
    onStartOrCancel: () -> Unit,
    onDeleteFiles: () -> Unit,
    onBack: () -> Unit,
) {
    DemoScaffold(title = stringResource(R.string.bunch_download_title), onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SerialParallelSelector(isSerial, enabled = !running, onChange = onSerialChange)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onStartOrCancel, modifier = Modifier.weight(1f)) {
                    Text(stringResource(if (running) R.string.cancel else R.string.start))
                }
                OutlinedButton(
                    onClick = onDeleteFiles,
                    enabled = !running,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.delete_files)) }
            }
            LabeledProgress(bunchInfo, bunchProgress)
            HorizontalDivider()
            slots.forEach { slot -> LabeledProgress(slot.info, slot.progress) }
        }
    }
}

@Preview(showBackground = true, heightDp = 720)
@Composable
private fun BunchDownloadPreview() {
    val slots = List(5) { index ->
        BunchSlotState().apply {
            info = "task ${index + 21}: ${(index + 1) * 18}%"
            progress = (index + 1) * 0.18f
        }
    }
    DemoTheme {
        BunchDownloadContent(
            isSerial = false,
            running = true,
            bunchInfo = "Total Progress: 20/200",
            bunchProgress = 0.1f,
            slots = slots,
            onSerialChange = {},
            onStartOrCancel = {},
            onDeleteFiles = {},
            onBack = {},
        )
    }
}
