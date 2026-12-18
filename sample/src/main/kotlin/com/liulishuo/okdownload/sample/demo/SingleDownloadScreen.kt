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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.SpeedCalculator
import com.liulishuo.okdownload.StatusUtil
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.kotlin.enqueue4WithSpeed
import com.liulishuo.okdownload.kotlin.progressFlow
import com.liulishuo.okdownload.sample.R
import com.liulishuo.okdownload.sample.ui.DemoScaffold
import com.liulishuo.okdownload.sample.ui.DemoTheme
import com.liulishuo.okdownload.sample.util.DemoUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** On this demo you can see the simplest way to download a task. */
class SingleDownloadViewModel(private val app: Application) : ViewModel() {

    private val task: DownloadTask = DownloadTask.Builder(URL, DemoUtil.parentFile(app))
        .setFilename("single-test")
        // the minimal interval millisecond for callback progress
        .setMinIntervalMillisCallbackProcess(16)
        // ignore the same task has already completed in the past.
        .setPassIfAlreadyCompleted(false)
        .build()

    var status by mutableStateOf("")
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var running by mutableStateOf(false)
        private set

    /**
     * Speed of the current run, fed by the [progressFlow] collector: the flow takes over the
     * fetch-progress callbacks, so the speed calculator of the enqueue listener never sees them.
     */
    private val speedCalculator = SpeedCalculator()

    /** Offset of the last progress fed to [speedCalculator], `-1` until known for this run. */
    private var lastOffset = -1L

    init {
        val storeStatus = StatusUtil.getStatus(task)
        status = storeStatus.toString()
        if (storeStatus == StatusUtil.Status.COMPLETED) progress = 1f
        StatusUtil.getCurrentInfo(task)?.let { info ->
            Log.d(TAG, "init status with: $info")
            progress = DemoUtil.progress(info.totalOffset, info.totalLength)
        }
    }

    fun startOrCancel() {
        if (running) task.cancel() else start()
    }

    private fun start() {
        running = true
        speedCalculator.reset()
        lastOffset = -1L
        var totalLength = 0L
        var readableTotalLength = ""
        task.enqueue4WithSpeed(
            onTaskStart = { status = app.getString(R.string.task_start) },
            onInfoReadyWithSpeed = { _, info, _, _ ->
                status = app.getString(R.string.info_ready)
                totalLength = info.totalLength
                readableTotalLength = Util.humanReadableBytes(totalLength, true)
                progress = DemoUtil.progress(info.totalOffset, totalLength)
                // resumed bytes were not downloaded by this run
                lastOffset = info.totalOffset
            },
            onConnectStart = { _, blockIndex, _ -> status = "${app.getString(R.string.connect_start)} $blockIndex" },
        ) { task, cause, realCause, _ ->
            speedCalculator.endTask()
            status = "$cause ${speedCalculator.averageSpeed()}"
            running = false
            realCause?.let { Log.e(TAG, "download error", it) }
            if (cause == EndCause.COMPLETED) {
                progress = 1f
                val file = task.file ?: return@enqueue4WithSpeed
                viewModelScope.launch {
                    val md5 = withContext(Dispatchers.IO) { DemoUtil.fileToMd5(file) }
                    if (!md5.equals(EXPECTED_MD5, ignoreCase = true)) {
                        Log.e(TAG, "file is wrong because of md5 is wrong $md5")
                    }
                }
            }
        }

        // Observe progress through the coroutine Flow extension (must be called after enqueue).
        viewModelScope.launch {
            task.progressFlow().collect { dp ->
                val increase = if (lastOffset < 0L) 0L else dp.currentOffset - lastOffset
                lastOffset = dp.currentOffset
                speedCalculator.downloading(increase)
                val readableOffset = Util.humanReadableBytes(dp.currentOffset, true)
                status = "$readableOffset/$readableTotalLength(${speedCalculator.speed()})"
                progress = DemoUtil.progress(dp.currentOffset, totalLength)
            }
        }
    }

    override fun onCleared() {
        task.cancel()
    }

    private companion object {
        const val TAG = "SingleDownload"
        const val URL = "https://cdn.llscdn.com/yy/files/xs8qmxn8-lls-LLS-5.8-800-20171207-111607.apk"
        const val EXPECTED_MD5 = "f836a37a5eee5dec0611ce15a76e8fd5"
    }
}

@Composable
fun SingleDownloadScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as Application
    val vm = viewModel { SingleDownloadViewModel(app) }
    SingleDownloadContent(
        status = vm.status,
        progress = vm.progress,
        running = vm.running,
        onStartOrCancel = vm::startOrCancel,
        onBack = onBack,
    )
}

/** Stateless UI of [SingleDownloadScreen], shared by the real page and the previews. */
@Composable
private fun SingleDownloadContent(
    status: String,
    progress: Float,
    running: Boolean,
    onStartOrCancel: () -> Unit,
    onBack: () -> Unit,
) {
    DemoScaffold(title = stringResource(R.string.single_download_title), onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(status, style = MaterialTheme.typography.bodyLarge)
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Button(onClick = onStartOrCancel, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (running) R.string.cancel else R.string.start))
            }
        }
    }
}

@Preview(name = "Idle", showBackground = true)
@Composable
private fun SingleDownloadIdlePreview() {
    DemoTheme {
        SingleDownloadContent(status = "IDLE", progress = 0f, running = false, onStartOrCancel = {}, onBack = {})
    }
}

@Preview(name = "Downloading", showBackground = true)
@Composable
private fun SingleDownloadRunningPreview() {
    DemoTheme {
        SingleDownloadContent(
            status = "12.3 MB/45.6 MB(1.2 MB/s)",
            progress = 0.27f,
            running = true,
            onStartOrCancel = {},
            onBack = {},
        )
    }
}
