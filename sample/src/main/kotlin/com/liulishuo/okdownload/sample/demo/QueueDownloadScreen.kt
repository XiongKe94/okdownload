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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.liulishuo.okdownload.StatusUtil
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.kotlin.listener.createDownloadContextListener
import com.liulishuo.okdownload.kotlin.listener.createListener1
import com.liulishuo.okdownload.sample.R
import com.liulishuo.okdownload.sample.ui.DemoScaffold
import com.liulishuo.okdownload.sample.ui.DemoTheme
import com.liulishuo.okdownload.sample.ui.SerialParallelSelector
import com.liulishuo.okdownload.sample.util.DemoUtil
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** UI state of one task in the queue. */
class QueueItemState(val name: String) {
    var priority by mutableIntStateOf(0)
    var status by mutableStateOf("")
    var progress by mutableFloatStateOf(0f)
}

/**
 * On this demo you will see how to download batch tasks as a queue and download with different
 * priority.
 */
class QueueDownloadViewModel(private val app: Application) : ViewModel() {

    private val queueDir = File(DemoUtil.parentFile(app), "queue")
    private var context: DownloadContext
    val items: List<QueueItemState>

    var running by mutableStateOf(false)
        private set
    var isSerial by mutableStateOf(true)

    private val listener = createListener1(
        taskStart = { task, _ -> item(task)?.status = "taskStart" },
        retry = { task, _ -> item(task)?.status = "retry" },
        connected = { task, _, currentOffset, totalLength ->
            item(task)?.apply {
                status = "connected"
                progress = DemoUtil.progress(currentOffset, totalLength)
            }
        },
        progress = { task, currentOffset, totalLength ->
            item(task)?.apply {
                status = "progress"
                progress = DemoUtil.progress(currentOffset, totalLength)
            }
        },
    ) { task, cause, realCause, _ ->
        Log.w(TAG, "${task.url} end with: $cause", realCause)
        item(task)?.apply {
            status = cause.toString()
            if (cause == EndCause.COMPLETED) progress = 1f
        }
    }

    init {
        val builder = DownloadContext.QueueSet()
            .setParentPathFile(queueDir)
            .setMinIntervalMillisCallbackProcess(200)
            .commit()
        QUEUE.forEachIndexed { index, (_, url) -> builder.bind(url).addTag(KEY_INDEX, index) }
        builder.setListener(createDownloadContextListener { running = false })
        context = builder.build()
        items = QUEUE.map { (name, _) -> QueueItemState(name) }
        context.tasks.forEach(::resetItem)
    }

    private fun item(task: DownloadTask): QueueItemState? =
        (task.getTag(KEY_INDEX) as? Int)?.let(items::getOrNull)

    /** Restore the item state from the breakpoint store. */
    private fun resetItem(task: DownloadTask) {
        val item = item(task) ?: return
        val storeStatus = StatusUtil.getStatus(task)
        if (storeStatus == StatusUtil.Status.COMPLETED) {
            item.status = EndCause.COMPLETED.name
            item.progress = 1f
            return
        }
        item.status = app.getString(
            when (storeStatus) {
                StatusUtil.Status.IDLE -> R.string.state_idle
                StatusUtil.Status.PENDING -> R.string.state_pending
                StatusUtil.Status.RUNNING -> R.string.state_running
                else -> R.string.state_unknown
            }
        )
        val info = if (storeStatus == StatusUtil.Status.UNKNOWN) null else StatusUtil.getCurrentInfo(task)
        item.progress = info?.let { DemoUtil.progress(it.totalOffset, it.totalLength) } ?: 0f
    }

    fun setPriority(index: Int, priority: Int) {
        if (running || items[index].priority == priority) return
        val task = context.tasks.firstOrNull { it.getTag(KEY_INDEX) == index } ?: return
        val newTask = task.toBuilder().setPriority(priority).build()
        newTask.setTags(task)
        context = context.toBuilder().bindSetTask(newTask).build()
        items[index].priority = priority
    }

    fun startOrCancel() {
        if (running) {
            stop()
        } else {
            running = true
            context.start(listener, isSerial)
        }
    }

    fun deleteFiles() {
        if (running) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { DemoUtil.deleteDir(queueDir, TAG) }
            // back on the main thread
            context.tasks.forEach(::resetItem)
        }
    }

    private fun stop() {
        if (context.isStarted) context.stop()
    }

    override fun onCleared() {
        stop()
    }

    private companion object {
        const val TAG = "QueueDownload"
        const val KEY_INDEX = 0

        const val ZHIHU_APK_HOME = "https://zhstatic.zhihu.com/pkg/store/zhihu"
        val QUEUE = listOf(
            "1. WeChat" to "http://dldir1.qq.com/weixin/android/weixin6516android1120.apk",
            "2. LiuLiShuo" to
                "https://cdn.llscdn.com/yy/files/tkzpx40x-lls-LLS-5.7-785-20171108-111118.apk",
            "3. Alipay" to "https://t.alipayobjects.com/L1/71/100/and/alipay_wap_main.apk",
            "4. QQ for Mac" to "https://dldir1.qq.com/qqfile/QQforMac/QQ_V6.2.0.dmg",
            "5. ZhiHu" to "$ZHIHU_APK_HOME/futureve-mobile-zhihu-release-5.8.2(596).apk",
            "6. NetEaseMusic" to "http://d1.music.126.net/dmusic/CloudMusic_official_4.3.2.468990.apk",
            "7. NetEaseMusic for Mac" to
                "http://d1.music.126.net/dmusic/NeteaseMusic_1.5.9_622_officialsite.dmg",
            "8. WeChat for Windows" to "http://dldir1.qq.com/weixin/Windows/WeChatSetup.exe",
            "9. WeChat Work" to
                "https://dldir1.qq.com/foxmail/work_weixin/wxwork_android_2.4.5.5571_100001.apk",
            "10. WeChat Work for Mac" to
                "https://dldir1.qq.com/foxmail/work_weixin/WXWork_2.4.5.213.dmg",
        )
    }
}

@Composable
fun QueueDownloadScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as Application
    val vm = viewModel { QueueDownloadViewModel(app) }
    QueueDownloadContent(
        isSerial = vm.isSerial,
        running = vm.running,
        items = vm.items,
        onSerialChange = { vm.isSerial = it },
        onStartOrCancel = vm::startOrCancel,
        onDeleteFiles = vm::deleteFiles,
        onPriorityChange = vm::setPriority,
        onBack = onBack,
    )
}

/** Stateless UI of [QueueDownloadScreen], shared by the real page and the previews. */
@Composable
private fun QueueDownloadContent(
    isSerial: Boolean,
    running: Boolean,
    items: List<QueueItemState>,
    onSerialChange: (Boolean) -> Unit,
    onStartOrCancel: () -> Unit,
    onDeleteFiles: () -> Unit,
    onPriorityChange: (index: Int, priority: Int) -> Unit,
    onBack: () -> Unit,
) {
    DemoScaffold(title = stringResource(R.string.queue_download_title), onBack = onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SerialParallelSelector(isSerial, enabled = !running, onChange = onSerialChange)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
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
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = padding.calculateBottomPadding() + 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(items) { index, item ->
                    QueueItem(
                        item = item,
                        priorityEnabled = !running,
                        onPriorityChange = { onPriorityChange(index, it) },
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, heightDp = 720)
@Composable
private fun QueueDownloadPreview() {
    val items = listOf(
        Triple("1. WeChat", "COMPLETED", 1f),
        Triple("2. QQ", "1.2 MB/s", 0.6f),
        Triple("3. WeChat Work", "pending", 0f),
    ).mapIndexed { index, (name, status, progress) ->
        QueueItemState(name).apply {
            this.status = status
            this.progress = progress
            priority = index * 5
        }
    }
    DemoTheme {
        QueueDownloadContent(
            isSerial = true,
            running = true,
            items = items,
            onSerialChange = {},
            onStartOrCancel = {},
            onDeleteFiles = {},
            onPriorityChange = { _, _ -> },
            onBack = {},
        )
    }
}

@Composable
private fun QueueItem(
    item: QueueItemState,
    priorityEnabled: Boolean,
    onPriorityChange: (Int) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(item.name, style = MaterialTheme.typography.titleSmall)
                Text(item.status, style = MaterialTheme.typography.bodySmall)
            }
            LinearProgressIndicator(progress = { item.progress }, modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.priority, item.priority), style = MaterialTheme.typography.bodySmall)
            val sliderState = rememberSliderState(
                value = item.priority.toFloat(),
                steps = MAX_PRIORITY - 1,
                trackRange = 0f..MAX_PRIORITY.toFloat(),
            )
            sliderState.value = item.priority.toFloat()
            Slider(
                state = sliderState,
                onValueChange = { onPriorityChange(it.roundToInt()) },
                enabled = priorityEnabled,
            )
        }
    }
}

private const val MAX_PRIORITY = 20
