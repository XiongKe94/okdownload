# 基础

本库基于 Kotlin 提供了一些简洁的方法，让 OkDownload 用起来更方便，同时结合了 Kotlin 协程。

## 下载监听器

可以更方便地创建各类监听器。

### DownloadListener

最简洁的写法：
```kotlin
val listener = createListener { task, cause, realCause ->
}
```
只有 `taskEnd` 回调是必需的。如果关心 `downloadFromBeginning` 回调，加一个参数即可：
```kotlin
val listener = createListener(
    onDownloadFromBeginning = {task, info, cause -> }
) { task, cause, realCause ->
}
```
### DownloadListener3

最简洁的写法：
```kotlin
val listener3 = createListener3 {}
```
只需要一个终止代码块，类型为 `() -> Unit`。只要发生 `warn`、`error`、`completed` 或 `canceled` 中的任意一种，这个终止操作就会被调用。

如果关心进度回调，加一个参数即可：
```kotlin
val listener3 = createListener3(
    onProgress = { task, currentOffset, totalLength -> }
) {}
```
### 其他

其余监听器包括：

- DownloadListener2
- DownloadListener4
- DownloadListener4WithSpeed
- DownloadContextListener

它们的简洁创建方式与创建 `DownloadListener` 相同。

## 启动任务

### 基于 Kotlin 扩展函数

提供了与创建监听器一一对应的简洁启动方法。

| 启动任务 | 创建监听器 |
| ---------- | --------------- |
| enqueue/execute | createListener  |
| enqueue1/execute1 | createListener1 |
| enqueue2/execute2 | createListener2 |
| enqueue3/execute3 | createListener3 |
| enqueue4/execute4 | createListener4 |
| enqueue4WithSpeed/execute4WithSpeed | createListener4WithSpeed |

这些方法都是 DownloadTask 的 Kotlin 扩展方法，无需关心监听器的创建。例如：

```kotlin
lateinit var task: DownloadTask
// initial task
// start task
task.enqueue { task, cause, realCause ->
}
```

### 基于 Kotlin 协程

```kotlin
lateinit var task: DownloadTask
// initial task
// start task
lifecycleScope.launch {
    val downloadResult = task.await()
}
```

## 显示进度

新增了以下几种显示下载进度的方式。

### 基于监听器

```kotlin
lateinit var task: DownloadTask
// initial task
// start task
task.enqueue3(
    onProgress = { task, currentOffset, totalLength -> 
        // show progress
    }
) { task, cause, realCause ->
}
```

### 基于 Kotlin Channel

```kotlin
lateinit var task: DownloadTask
// initial task
// start task
task.enqueue3 { task, cause, realCause ->
}
// must after starting task
val pb = task.spChannel()
lifecycleScope.launch {
    for (progress in pb) {
        // show progress
    }
}
```

## Flow（适合 Jetpack Compose）

`DownloadTask.progressFlow(): Flow<DownloadProgress>` 以冷 `Flow` 的形式提供正在运行任务的进度，便于在 Jetpack Compose 中通过 `collectAsState()` / `collectAsStateWithLifecycle()` 使用。

- **必须在任务 enqueue 之后再收集**；如果任务还没有监听器（尚未 enqueue），Flow 会直接结束。
- 它只是“旁听”任务：通过包装监听器的方式工作，任务 enqueue 时传入的原有监听器仍会收到全部回调（包括进度回调）。这一点与 `spChannel()` 不同。
- 多个收集者可以同时观察同一个任务。
- 停止收集（例如协程被取消）时会恢复原有监听器。
- 任务结束（`taskEnd`）时 Flow 结束；如果开始收集时任务既不在等待也不在运行，Flow 会立即结束。
- Flow 已做 `conflate()` 处理，收集较慢时只保留最新进度。

```kotlin
class DownloadViewModel : ViewModel() {
    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    fun start(task: DownloadTask) {
        task.enqueue2 { task, cause, realCause -> }
        // must after enqueue
        viewModelScope.launch {
            task.progressFlow().collect { _progress.value = it.progress() }
        }
    }
}

@Composable
fun DownloadScreen(viewModel: DownloadViewModel) {
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    LinearProgressIndicator(progress = { progress })
}
```
