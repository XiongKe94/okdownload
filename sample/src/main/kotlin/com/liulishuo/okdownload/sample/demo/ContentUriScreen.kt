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

import android.content.ActivityNotFoundException
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.SpeedCalculator
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import com.liulishuo.okdownload.core.listener.DownloadListener2
import com.liulishuo.okdownload.sample.R
import com.liulishuo.okdownload.sample.ui.DemoScaffold
import com.liulishuo.okdownload.sample.ui.DemoTheme
import com.liulishuo.okdownload.sample.util.DemoUtil
import kotlinx.coroutines.launch

/**
 * On this demo we will using Content Uri to store data for the task instead of using accessible
 * file path.
 */
class ContentUriViewModel : ViewModel() {

    private var task: DownloadTask? = null

    /** The document chosen through the Storage Access Framework, reused on the next start. */
    var uri by mutableStateOf<Uri?>(null)
        private set
    var filename by mutableStateOf("")
        private set
    var status by mutableStateOf("-")
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var running by mutableStateOf(false)
        private set

    fun cancel() {
        task?.cancel()
    }

    fun download(uri: Uri) {
        this.uri = uri
        val task = DownloadTask.Builder(DemoUtil.URL, uri)
            .setMinIntervalMillisCallbackProcess(300)
            .build()
        this.task = task
        filename = task.filename.orEmpty()
        running = true
        task.enqueue(SampleListener())
    }

    private inner class SampleListener : DownloadListener2() {
        private val speedCalculator = SpeedCalculator()
        private var offset = 0L
        private var total = 0L

        override fun taskStart(task: DownloadTask) {
            status = "Task Start"
        }

        override fun downloadFromBeginning(
            task: DownloadTask,
            info: BreakpointInfo,
            cause: ResumeFailedCause,
        ) {
            offset = 0L
            total = info.totalLength
            progress = 0f
        }

        override fun downloadFromBreakpoint(task: DownloadTask, info: BreakpointInfo) {
            offset = info.totalOffset
            total = info.totalLength
            progress = DemoUtil.progress(offset, total)
        }

        override fun fetchProgress(task: DownloadTask, blockIndex: Int, increaseBytes: Long) {
            speedCalculator.downloading(increaseBytes)
            status = "progress ${speedCalculator.speed()}"
            offset += increaseBytes
            progress = DemoUtil.progress(offset, total)
        }

        override fun taskEnd(task: DownloadTask, cause: EndCause, realCause: Exception?) {
            realCause?.let { Log.e(TAG, "taskEnd with realCause", it) }
            status = "taskEnd $cause ${speedCalculator.averageSpeed()}"
            if (cause == EndCause.COMPLETED) progress = 1f
            running = false
        }
    }

    override fun onCleared() {
        task?.cancel()
    }

    private companion object {
        const val TAG = "ContentUri"
    }
}

@Composable
fun ContentUriScreen(onBack: () -> Unit) {
    val vm = viewModel { ContentUriViewModel() }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val createDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(APK_MIME_TYPE),
    ) { uri ->
        if (uri != null) {
            vm.download(uri)
        } else {
            scope.launch { snackbarHostState.showSnackbar("data of activity result is not valid") }
        }
    }

    ContentUriContent(
        filename = vm.filename,
        status = vm.status,
        progress = vm.progress,
        running = vm.running,
        hasUri = vm.uri != null,
        onButtonClick = {
            val uri = vm.uri
            when {
                vm.running -> vm.cancel()
                uri == null -> try {
                    createDocument.launch("liulishuo.apk")
                } catch (e: ActivityNotFoundException) {
                    scope.launch { snackbarHostState.showSnackbar("No app found to create a document") }
                }
                else -> vm.download(uri)
            }
        },
        snackbarHostState = snackbarHostState,
        onBack = onBack,
    )
}

/** Stateless UI of [ContentUriScreen], shared by the real page and the previews. */
@Composable
private fun ContentUriContent(
    filename: String,
    status: String,
    progress: Float,
    running: Boolean,
    hasUri: Boolean,
    onButtonClick: () -> Unit,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
) {
    DemoScaffold(
        title = stringResource(R.string.title_content_uri),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(filename.ifEmpty { "-" }, style = MaterialTheme.typography.titleMedium)
            Text(status, style = MaterialTheme.typography.bodyLarge)
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Button(onClick = onButtonClick, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(
                        when {
                            running -> R.string.cancel
                            !hasUri -> R.string.choose_file
                            else -> R.string.start
                        }
                    )
                )
            }
        }
    }
}

@Preview(name = "No file chosen", showBackground = true)
@Composable
private fun ContentUriEmptyPreview() {
    DemoTheme {
        ContentUriContent(
            filename = "",
            status = "-",
            progress = 0f,
            running = false,
            hasUri = false,
            onButtonClick = {},
            snackbarHostState = remember { SnackbarHostState() },
            onBack = {},
        )
    }
}

@Preview(name = "Downloading", showBackground = true)
@Composable
private fun ContentUriRunningPreview() {
    DemoTheme {
        ContentUriContent(
            filename = "liulishuo.apk",
            status = "8.1 MB/45.6 MB",
            progress = 0.18f,
            running = true,
            hasUri = true,
            onButtonClick = {},
            snackbarHostState = remember { SnackbarHostState() },
            onBack = {},
        )
    }
}

private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
