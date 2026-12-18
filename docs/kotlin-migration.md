# Kotlin 化总结（2.0）

这份文档总结了 2.0 在「升级构建 + Room + Compose 示例」之后，把全部 Java 代码改写成 Kotlin 的这一轮改动：改了什么、API 怎么变、怎么用、顺手发现并修了哪些问题。

> 其他文档保持不变：
> - [下载流程与使用说明（图解）](download-flow.html)
> - [发布与引用指南](publishing.md)
>
> 其中如有 Java 写法与本文不一致，以本文为准。

---

## 1. 分支说明

| 分支 | 内容 |
|---|---|
| `master` | 原 1.x 代码 |
| `upgrade/2.0-java` | 2.0 第一步：Gradle 9 / AGP 9 / Kotlin 2.3、Room、Compose 示例，库代码仍是 Java |
| `upgrade/2.0-kotlin` | 2.0 第二步：在上一步基础上，库代码和测试全部改为 Kotlin（本文内容） |

---

## 2. 改动范围

| 模块 | 主代码 | 测试 | 测试数（前 → 后） |
|---|---|---|---|
| `okdownload`（核心） | 65 个文件 → Kotlin | 51 个文件 → Kotlin | 481 → 481 |
| `sqlite`（Room 断点存储） | 6 个文件 → Kotlin | 5 个文件 → Kotlin | 59 → 60 |
| `okhttp`（OkHttp 5 连接） | 1 个文件 → Kotlin | 1 个文件 → Kotlin | 14 → 14 |
| `filedownloader`（兼容层） | 48 个文件 → Kotlin | 9 个文件 → Kotlin | 54 → 55 |
| `ktx`（Kotlin 扩展） | 原本就是 Kotlin，适配新 API | 原本就是 Kotlin | 47 → 47 |
| `sample`（Compose 示例） | 原本就是 Kotlin，适配新 API | — | — |

仓库里已经没有 `.java` 文件。

改写原则：

- **运行逻辑不变**：只改写法，不改下载流程、断点判断、分块、回调顺序。确实有问题的地方单独修复，列在第 5 节。
- **按 Kotlin 习惯设计 API**：getter/setter 改为属性；静态成员放进 `companion object` 或 `object`；可空性写清楚；单方法接口改成 `fun interface`；多个重载合并成默认参数。
- **Builder 仍然是链式调用**，`DownloadTask.Builder`、`DownloadContext.QueueSet`、`OkDownload.Builder` 的写法基本不变。
- **不加** `@JvmStatic` / `@JvmField` / `@JvmOverloads`。Java 调用方需要多写一层 `.Companion` 或 `.INSTANCE`（第 4 节）。

---

## 3. API 对照表（旧 Java → 新 Kotlin）

### 3.1 通用规则

| 旧（Java） | 新（Kotlin） |
|---|---|
| `task.getUrl()` / `task.isWifiRequired()` | `task.url` / `task.isWifiRequired` |
| `Xxx.getImpl()` | `Xxx.impl` |
| `Util.d(...)`、`StatusUtil.xxx(...)` 等工具类静态方法 | 写法不变（`Util`、`StatusUtil`、`RedirectUtil` 是 `object`） |
| `Util.setLogger(logger)` | `Util.logger = logger` |
| 多个重载方法 | 一个方法 + 默认参数 |
| `@Nullable` / `@NonNull` 注解 | 类型本身：`String?` / `String` |
| 只有一个方法的接口 | `fun interface`，可直接写 lambda |

### 3.2 核心模块 `okdownload`

| 旧（Java） | 新（Kotlin） | 说明 |
|---|---|---|
| `OkDownload.with().downloadDispatcher()` | `OkDownload.with().downloadDispatcher` | `callbackDispatcher`、`breakpointStore`、`connectionFactory`、`outputStreamFactory`、`processFileStrategy`、`downloadStrategy`、`context` 同理 |
| `task.getListener()`（未启动时返回 `null`） | `task.listenerOrNull` | `task.listener` 在任务启动前读取会抛 `UninitializedPropertyAccessException`；需要判空时用 `listenerOrNull` |
| `task.getFile()` / `getInfo()` / `getId()` | `task.file` / `task.info` / `task.id` | `file`、`info` 可空 |
| `task.getTag()` / `setTag()` | `task.tag` | 可读写属性 |
| `new BlockInfo(start, length)` | `BlockInfo(start, length)` | `currentOffset` 默认 0 |
| `BreakpointStore.isOnlyMemoryCache()` | `val isOnlyMemoryCache` | 自定义实现要改成 `override val` |
| `DownloadConnection.Factory` 匿名类 | `DownloadConnection.Factory { url -> ... }` | 已是 `fun interface` |
| `DownloadListener3.error(task, e)`，`e` 可能为 null | `error(task, e: Exception)` | 非空 |
| `InterruptException.SIGNAL` | `InterruptException.SIGNAL` | 写法不变，位于 companion |
| `DownloadCall.finished()`（protected） | `public`，标了 `@VisibleForTesting` | 仅测试调用，业务代码不要用 |

### 3.3 兼容层 `filedownloader`

| 旧（Java） | 新（Kotlin） |
|---|---|
| `FileDownloader.getImpl()` | `FileDownloader.impl` |
| `FileDownloader.setup(ctx)` / `setupOnApplicationOnCreate(app)` | 写法不变（在 companion） |
| `FileDownloader.init(ctx)` / `init(ctx, maker)` / `init(ctx, maker, n)` | `init(context, maker = null, maxNetworkThreadCount = 0)` |
| `FileDownloadList.getImpl()` | `FileDownloadList.impl` |
| `FileDownloadUtils.getDefaultSaveRootPath()` / `setDefaultSaveRootPath()` | `FileDownloadUtils.defaultSaveRootPath`（可读写） |
| `FileDownloadHelper.getAppContext()` | `FileDownloadHelper.appContext` |
| `FileDownloadMonitor.getMonitor()` | `FileDownloadMonitor.monitor` |
| `FileDownloadStatus.isOver(status)` | 写法不变（`FileDownloadStatus` 是 `object`） |
| `task.getSpeed()` / `getStatus()` / `getEtag()` | `task.speed` / `task.status` / `task.etag` |
| `ConnectionCreator`、`OkHttpClientCustomMaker`、`DatabaseCustomMaker`、`ConnectionCountAdapter`、`FinishListener`、`InQueueTask` | 都是 `fun interface`，可写 lambda |
| `new ProgressAssist(n)` | `ProgressAssist(n)`，第二个参数 `speedCalculator` 有默认值 |
| `new FileDownloadUrlConnection(url)` / `(url, config)` | `FileDownloadUrlConnection(url, configuration = null)` |
| 原 Javadoc 里写了「已废弃」的方法 | 加了 `@Deprecated`，编译器会提示 |

### 3.4 断点存储 `sqlite` 与连接 `okhttp`

| 旧（Java） | 新（Kotlin） |
|---|---|
| `RemitStoreOnSQLite.setRemitToDBDelayMillis(ms)` | 写法不变（在 companion）；负数按 0 处理 |
| `BreakpointSQLiteKey.ID` 等常量 | `BreakpointSQLiteKey.ID`（`object` + `const val`） |
| `new DownloadOkHttp3Connection.Factory()` | `DownloadOkHttp3Connection.Factory()`，可用 `.setBuilder(OkHttpClient.Builder())` 自定义 |
| `connection.getRedirectLocation()` 在执行请求前调用会空指针 | 执行请求前返回 `null` |

核心库通过反射创建 `BreakpointStoreOnSQLite` 和 `DownloadOkHttp3Connection.Factory`。转成 Kotlin 后这两个入口的构造函数签名没有变，混淆规则也保留着，所以只要引入对应模块就会自动启用，和以前一样。

---

## 4. 怎么用

### 4.1 Kotlin

```kotlin
// 创建任务
val task = DownloadTask.Builder(url, parentDir)
    .setFilename("app.apk")
    .setMinIntervalMillisCallbackProcess(300)
    .setPassIfAlreadyCompleted(false)
    .build()

// 方式一：只写关心的回调（ktx 模块）
task.enqueue1(
    progress = { _, current, total -> updateProgress(current, total) }
) { _, cause, realCause, _ -> onEnd(cause, realCause) }

// 方式二：协程，挂起直到结束，协程取消时自动取消下载
val result = task.await()

// 方式三：Compose / ViewModel 中收集进度（必须在 enqueue 之后收集）
task.enqueue2 { _, cause, _ -> /* 结束 */ }
viewModelScope.launch {
    task.progressFlow().collect { progress = it.progress() }
}

// 取消（保留断点，下次可续传）
task.cancel()

// 读取任务信息：全部是属性
val file: File? = task.file
val total = task.info?.totalLength
val listener = task.listenerOrNull   // 任务没启动过时为 null

// 全局配置
DownloadDispatcher.setMaxParallelRunningCount(3)
RemitStoreOnSQLite.setRemitToDBDelayMillis(3000)
Util.enableConsoleLog()
```

### 4.2 队列

```kotlin
val builder = DownloadContext.QueueSet()
    .setParentPathFile(parentDir)
    .commit()
listOf(url1, url2, url3).forEach { builder.bind(it) }   // bind() 返回的是 DownloadTask，不能连着写
val context = builder.build()
context.startOnSerial(listener)     // 串行；startOnParallel(listener) 为并行
```

### 4.3 自定义 OkHttp

```kotlin
OkDownload.setSingletonInstance(
    OkDownload.Builder(context)
        .connectionFactory(
            DownloadOkHttp3Connection.Factory()
                .setBuilder(OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS))
        )
        .build()
)
```

### 4.4 仍然用 Java 调用怎么写

库是纯 Kotlin，没有加 `@JvmStatic`，Java 照样能调，只是要写全路径：

| 场景 | Java 写法 |
|---|---|
| companion 里的方法 | `OkDownload.Companion.with()`、`DownloadDispatcher.Companion.setMaxParallelRunningCount(3)`、`RemitStoreOnSQLite.Companion.setRemitToDBDelayMillis(3000)`、`FileDownloader.Companion.getImpl()` |
| `object` 里的方法 | `Util.INSTANCE.enableConsoleLog()`、`StatusUtil.INSTANCE.getStatus(task)`、`FileDownloadUtils.INSTANCE.getDefaultSaveRootPath()` |
| 属性 | 仍是 `getXxx()` / `isXxx()` / `setXxx()`，如 `task.getFile()`、`task.getListenerOrNull()` |
| `const val` 常量 | 直接用：`InterruptException.SIGNAL`、`DownloadTask.Builder.DEFAULT_...` |
| 默认参数 | Java 需要把参数全部传齐，如 `new BlockInfo(start, length, 0)` |

**注意**：以前 Java 里允许传 `null` 的参数，如果 Kotlin 里声明成了非空，传 `null` 会在调用处直接抛 `NullPointerException`，以前可能是 `IllegalArgumentException` 或者在更深处才出错。例如 `FileDownloadQueueSet(null)`、`FileDownloadNotificationListener(null)`、`FileDownloadUtils.setDefaultSaveRootPath(null)`。

---

## 5. 这一轮发现并修复的问题

| # | 位置 | 问题 | 处理 |
|---|---|---|---|
| 1 | filedownloader：重定向处理 | 多级重定向（A → B → C）时，每一跳都读取**第一次响应**的 `Location`，结果一直请求第一个跳转地址，最终报 “Too many redirect requests”。旧代码就有这个问题 | 每一跳读取上一跳的响应，并在关闭连接前读取；新增 2 级重定向单元测试 |
| 2 | 核心：`Listener1Assist.connectEnd` | 断点模型的 `isFromResumed` / `isFirstConnect` 为空时空指针。原作者上游仓库 1.0.8 修过这个问题，本 fork 没有合入 | 改为 `== true` 判断 |
| 3 | 核心：`FileLock` | Kotlin 化后路径改为非空，用 `content://` Uri 下载时路径为空，取消下载会崩溃 | 锁的 key 允许为空，保持原行为 |
| 4 | 核心：`DownloadTask.listener` | Kotlin 化后变成 `lateinit`，原来「未启动时为 null」的判断会直接抛异常，影响 `progressFlow()` 等 | 新增 `listenerOrNull`，判空的地方都改用它 |
| 5 | 核心：`DownloadContext` | 没有 `DownloadContextListener` 也没传 `DownloadListener` 时，报的是看不出原因的空指针 | 改为带说明的 `IllegalArgumentException` |
| 6 | 测试：`RemitStoreOnSQLiteTest.setRemitToDBDelayMillis` | 抛异常那行之后的断言从来没执行过；如果执行，因为用的是 mock，会失败 | 拆成两个测试，用真实对象验证负数会被改为 0 |
| 7 | 测试：核心模块多个测试 | 同样有「预期抛异常后的代码从未执行」的问题，其中 `DownloadDispatcherTest` 还有一处 mock 写错了对象 | 改成每个断言单独执行，现在全部真正运行并通过；删掉一条本来就不成立的 `verify` |

### 已知但未改动的旧问题

下面这些是原有行为，改了可能影响已有使用方，这次没有动。第一条在代码里加了 `NOTE` 注释：

- `FileDownloadHttpException` 的「响应头」实际是请求头的拷贝。
- `FileDownloader` 兼容层每建一个连接都会新建一个 `OkHttpClient`，没有复用连接池。
- `FileDownloadList.remove()` 修改列表时没有加锁，其他方法都加了。
- `DownloadTaskAdapter` 组装下载任务时只对判空加了锁，组装本身没有加锁。

---

## 6. 分支清理

- 本 fork 的旧分支（`fix/143`、`fix/304`、`fix/318`、`fix/345`、`fix/proguard`、`fix/kotlin_doc`、`feat/kotlin`、`feat/filedownloader_base_on_1.7.7`、`chore/upgrade`、`chore/upgrade_configuration`、`branch`）早已全部合入 `master`。`feature/travis-codecov` 只有 Travis 配置，已经不用。这些分支都已从远程删除。
- 原作者上游仓库 `master` 比本 fork 多两个提交：
  - 空指针修复：已移植，即第 5 节第 2 条。
  - SQLite 查询语句改成常量：不需要，数据库已经换成 Room，查询用的是参数绑定。

---

## 7. 验证

以下命令全部通过：

```bash
./gradlew test assembleDebug :sample:assembleRelease publishToMavenLocal
```

- 单元测试：核心 481、sqlite 60、okhttp 14、filedownloader 55、ktx 47，全部通过。
- `sample` 的 release 包开启了 R8 混淆，可以正常打包，反射入口也被保留。
- `publishToMavenLocal` 只发布到本机的 `~/.m2`，没有上传到远程仓库。

测试改写说明：

- 测试也全部改为 Kotlin，Mock 库换成 `mockito-kotlin`。
- 原来的断言全部保留。
- 例外：一条原本永远不会执行、而且本身不成立的 `verify` 删掉了（第 5 节第 7 条）。
