# OkDownload

可靠、灵活、高性能的 Android 下载引擎。

[![Build](https://github.com/XiongKe94/okdownload/actions/workflows/build.yml/badge.svg)](https://github.com/XiongKe94/okdownload/actions/workflows/build.yml)
[![JitPack](https://jitpack.io/v/XiongKe94/okdownload.svg)](https://jitpack.io/#XiongKe94/okdownload)
![minSdk](https://img.shields.io/badge/minSdk-24-green.svg)
![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)

2.0 版本完成了现代化升级：

- 构建升级到 Gradle 9 + AGP 9 + Kotlin 2.3，迁移到 AndroidX。
- 全部代码改为 **Kotlin**。
- 断点数据库改用 **Room**。
- Kotlin 扩展新增 **Flow** 支持。
- 示例 App 用 **Jetpack Compose** 重写。
- 修复了原项目 issue 中仍然存在的 14 个问题，包括 chunked 资源下载失败、断点丢失、无法续传时任务一直失败、并发崩溃等。

相关文档见文末[「九、文档」](#九文档)。

## 一、特性

- **断点续传**：进度保存在 Room 数据库中，App 被杀后重新启动仍可续传；进度只在数据确认落盘后才写入数据库。
- **分块下载**：内置按文件大小分块、多连接下载的策略（当前版本默认使用单连接，原因和恢复方法见文档 4.1 节）。
- **队列与批量**：支持串行和并行队列、任务优先级、全局最大并行数。
- **完整的回调**：从连接、续传判断、分块进度到结束原因都有回调，并提供 `DownloadListener1~4` 等简化版本。
- **可插拔组件**：连接（OkHttp / HttpURLConnection）、断点存储、输出流、下载策略都可以替换。
- **Kotlin 友好**：DSL 风格监听器、挂起函数 `await()`、`progressFlow()`，可以直接配合 Compose 使用。
- **Content Uri**：可以下载到 SAF 选中的文件。

## 二、引入

要求 **minSdk 24**、**Java 17**。

### JitPack

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}

// app/build.gradle.kts
dependencies {
    implementation("com.github.XiongKe94.okdownload:okdownload:2.0.0")  // 核心（必需）
    implementation("com.github.XiongKe94.okdownload:sqlite:2.0.0")      // Room 断点持久化（推荐）
    implementation("com.github.XiongKe94.okdownload:okhttp:2.0.0")      // OkHttp 连接（推荐）
    implementation("com.github.XiongKe94.okdownload:ktx:2.0.0")         // Kotlin / 协程 / Flow 扩展
}
```

### Maven Central 或本地 Maven

坐标为 `io.github.xiongke94.okdownload:<模块>:2.0.0`，模块名同上。如何发布到这两种仓库，见 [发布与引用指南](docs/publishing.md)。

> `sqlite` 和 `okhttp` 模块只要引入就会自动生效（核心库通过反射加载），并且自带混淆规则，不需要额外配置。

## 三、快速上手

### 创建与启动任务

```kotlin
val task = DownloadTask.Builder(url, parentDir)
    .setFilename("app.apk")
    .setMinIntervalMillisCallbackProcess(300)   // 进度回调最小间隔
    .setPassIfAlreadyCompleted(false)           // 已下载过也重新下载
    .build()

task.enqueue(listener)   // 异步下载，回调默认在主线程
task.cancel()            // 取消，保留断点，下次可续传
```

任务信息都是属性：`task.file`、`task.info?.totalLength`；任务还没启动过时，`task.listenerOrNull` 为 `null`。

### Kotlin 扩展（`ktx` 模块）

```kotlin
// 只写关心的回调
task.enqueue1(
    progress = { _, current, total -> updateProgress(current, total) }
) { _, cause, realCause, _ -> onEnd(cause, realCause) }

// 协程：挂起直到下载结束；协程取消时自动取消下载
val result = task.await()
```

### Jetpack Compose

```kotlin
task.enqueue2 { _, cause, _ -> /* 结束 */ }
viewModelScope.launch {
    task.progressFlow().collect { progress = it.progress() }   // 必须在 enqueue 之后收集
}
```

### 队列

```kotlin
val builder = DownloadContext.QueueSet()
    .setParentPathFile(parentDir)
    .commit()
listOf(url1, url2, url3).forEach { builder.bind(it) }   // bind() 返回 DownloadTask，不能连着写
val context = builder.build()
context.startOnSerial(listener)   // 串行；startOnParallel(listener) 为并行
```

### 全局配置（可选）

```kotlin
DownloadDispatcher.setMaxParallelRunningCount(3)   // 最大并行任务数，默认 5；调大后排队任务立即开始
RemitStoreOnSQLite.setRemitToDBDelayMillis(3000)   // 断点延迟入库时间，默认 1500 ms
Util.enableConsoleLog()                            // 打开调试日志
```

### 从 Java 调用

库是纯 Kotlin，Java 也能调用，只是静态方法要写全路径，例如：

- `OkDownload.Companion.with()`
- `DownloadDispatcher.Companion.setMaxParallelRunningCount(3)`
- `Util.INSTANCE.enableConsoleLog()`

属性仍然用 `getXxx()` / `setXxx()` 访问。完整的写法对照，以及从 1.x 升级时的 API 变化，见 [Kotlin 化总结](docs/kotlin-migration.md)。

完整的下载流程图、断点续传判断、分块与拦截器、Room 表结构、回调顺序和结束原因，见 [下载流程与使用说明](https://htmlpreview.github.io/?https://github.com/XiongKe94/okdownload/blob/upgrade/2.0-kotlin/docs/download-flow.html)。

## 四、模块

| 模块 | artifactId | 说明 |
| --- | --- | --- |
| `okdownload` | `okdownload` | 核心：任务、调度、分块下载、回调 |
| `okdownload-breakpoint-sqlite` | `sqlite` | 基于 Room 的断点存储，自动迁移 1.x 的旧数据库 |
| `okdownload-connection-okhttp` | `okhttp` | 基于 OkHttp 的连接 |
| `okdownload-kotlin-enhance` | `ktx` | Kotlin DSL、协程、Flow 扩展 |
| `okdownload-filedownloader` | `filedownloader` | 兼容旧版 FileDownloader API |
| `sample` | — | Compose 示例 App |

## 五、示例 App

`sample` 是一个单 Activity 的 Compose + Material 3 应用，包含以下演示：单任务下载、分块进度、队列下载（串行/并行、优先级）、批量下载上百个任务、Content Uri、通知栏下载。

```bash
./gradlew :sample:installDebug
```

下面是功能演示（录制于旧版界面，下载行为相同）：

<img src="art/single-download.gif" width="240"> <img src="art/each-block-progress.gif" width="240"> <img src="art/queue-download.gif" width="240">
<img src="art/bunch-download.gif" width="240"> <img src="art/content-uri.gif" width="240"> <img src="art/notification.gif" width="240">

## 六、构建与测试

```bash
./gradlew test                                  # 全部单元测试
./gradlew :okdownload:testDebugUnitTest         # 只跑核心模块
./gradlew :sample:assembleDebug                 # 构建示例 App
./gradlew publishToMavenLocal                   # 发布到本地 Maven
```

共 703 个单元测试，全部用 Kotlin 编写：

| 模块 | 测试数 |
| --- | --- |
| 核心 | 518 |
| sqlite | 66 |
| okhttp | 14 |
| filedownloader | 58 |
| ktx | 47 |

每个测试测的是什么，见 [单元测试说明](https://htmlpreview.github.io/?https://github.com/XiongKe94/okdownload/blob/upgrade/2.0-kotlin/docs/tests.html)。

| 组件 | 版本 |
| --- | --- |
| Gradle / AGP / Kotlin | 9.3.1 / 9.1.0 / 2.3.21 |
| compileSdk / targetSdk / minSdk | 37 / 37 / 24 |
| Room / OkHttp / Coroutines | 2.8.5 / 5.5.1 / 1.11.0 |
| Compose BOM | 2026.12.00 |

所有依赖版本统一在 `gradle/libs.versions.toml` 中管理。

## 七、调试

调用 `Util.enableConsoleLog()` 后，Logcat 中会输出带任务 id 的详细日志，可以按 tag `OkDownload` 及各组件类名过滤。

## 八、许可证

本项目基于 [Apache License 2.0](LICENSE.txt) 开源。

## 九、文档

| 文档 | 内容 |
| --- | --- |
| 📘 [下载流程与使用说明（图解）](https://htmlpreview.github.io/?https://github.com/XiongKe94/okdownload/blob/upgrade/2.0-kotlin/docs/download-flow.html) | 下载主流程、断点续传判断、分块与拦截器、Room 表结构、回调顺序、结束原因、使用方法 |
| 🔁 [Kotlin 化总结](docs/kotlin-migration.md) | 旧 Java → 新 Kotlin 的 API 对照、Kotlin / Java 用法、原项目 issue 修复记录、升级时的行为变化 |
| 🧪 [单元测试说明](https://htmlpreview.github.io/?https://github.com/XiongKe94/okdownload/blob/upgrade/2.0-kotlin/docs/tests.html) | 每个单元测试验证什么，可按测试名或说明搜索 |
| 🚀 [发布与引用指南](docs/publishing.md) | 发布到 JitPack、Maven Central、本地 Maven，以及其他项目如何引用 |
| 📝 [更新日志](CHANGELOG.md) | 各版本的改动 |
| 🤝 [贡献指南](CONTRIBUTING.md) | 提交规范、测试要求 |

> 两个图解 / 说明页通过 htmlpreview 直接以网页打开；如果打不开，也可以克隆仓库后用浏览器打开 `docs/` 下的同名文件。
