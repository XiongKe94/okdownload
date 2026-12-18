### 2.0.0

_2026-12-18_

#### 破坏性变更

- 迁移到 AndroidX（`androidx.annotation`），minSdk 24，compileSdk/targetSdk 37，Java 17。
- 构建升级到 Gradle 9.3.1 + AGP 9.1（内置 Kotlin 2.3），改用 Kotlin DSL 和版本目录（`gradle/libs.versions.toml`）。
- `okdownload-breakpoint-sqlite` 改为基于 Room 实现（仍使用同一个 `okdownload-breakpoint.db` 文件）。已有的断点数据会自动从旧版数据库结构（版本 1..3）迁移到 Room 版本 4。移除了 `BlockInfoRow` / `BreakpointInfoRow`。
- 已有断点但服务器不支持续传（返回 200 或 412）时，以前直接报错，现在会丢弃断点、从头重新下载；新增结束原因 `ResumeFailedCause.RESPONSE_RANGE_NOT_SUPPORTED`。
- `FileDownloadMonitor.getMonitor()` 未设置监控时返回 `null`；`DownloadStore.markFileDirty` 声明 `throws IOException`。
- 发布改用 `maven-publish`（`./gradlew publishToMavenLocal`），移除了 bintray / `uploadArchives` 脚本。
- Maven 坐标变更为 `io.github.xiongke94.okdownload:<module>`（Maven Central）/ `com.github.XiongKe94.okdownload:<module>`（JitPack），详见 [发布与引用指南](docs/publishing.md)。

#### 新特性

- kotlin enhance 库新增 `DownloadTask.progressFlow()`（Kotlin `Flow`），便于在 Jetpack Compose 中使用。
- `sqlite` 和 `okhttp` 构件现在自带 consumer ProGuard 规则。
- 分块偏移量改为以 `long` 存储（此前超过 2 GiB 的偏移量在读回时会被截断）。
- 示例应用使用 Jetpack Compose 和 Material 3 重写。

#### 问题修复

- `progressFlow()` 现在只“旁听”任务：原有监听器仍能收到进度回调；支持多个收集者同时收集；停止收集后会恢复原有监听器；任务未在运行时会立即结束。
- sqlite 中 `syncCacheToDB(id)` 的删除 + 插入操作现在在同一个事务中执行。
- 旧版数据库从版本 1 升级到 3 时遗漏了响应文件名表，现在由 Room 迁移负责创建。
- 迁移过程中会丢弃孤立的和重复的分块记录。
- 修复原项目 issue 中仍然存在的问题，主要包括：
  - chunked 资源下载失败（#339 #345 #396 #482）；
  - 非 IO 异常被吞掉、误报完成或任务卡住（#238 #340 #216 #204 #290 #415）；
  - 服务器不支持续传时任务永远失败，现在改为从头下载，新增 `ResumeFailedCause.RESPONSE_RANGE_NOT_SUPPORTED`（#287 #175 #259 #422）；
  - 断点没存进数据库（#408 #395 #499）；
  - `setRemitToDBDelayMillis` 必抛异常（#500）；
  - 并发崩溃和死锁（PR #493，#435 #374 #350 #143）；
  - 文件句柄泄漏、进程被杀后断点与文件不一致（#349 #82）；
  - 取消后仍回调进度（#125）；新下载因 ETag 变化而失败（#258）；`StatusUtil` 不支持 content://（#90）；`DownloadUrlConnection.release` 抛出异常（#474，PR #455）；
  - `FileDownloadMonitor.getMonitor()` 未设置监控时改为返回 `null`，不再抛 NPE（#468）；
  - filedownloader 多次重定向无法跳转到最终地址；`Listener1Assist.connectEnd` 因 `Boolean` 自动拆箱抛出 NPE。

  另外，`DownloadStore.markFileDirty` 现在声明 `throws IOException`，数据库写入失败时任务以错误结束。

### 1.0.7

_2019-11-24_

#### 新特性

- 适配 `FileDownloader` 1.7.7
- 公开 `OkDownloadProvider#context`，因为它在非主进程中为 `null`

### 1.0.6

_2019-10-30_

#### 新特性

- 新增 kotlin enhance 库，让 OkDownload 的使用更简洁。

#### 问题修复

- 修复响应码为 200 且 range 为 0-0 时无法读取实例长度（instance length）的问题。
- 修复 `DownloadCall` 中的 `ConcurrentModificationException`。

### 1.0.5

_2018-11-05_

#### 问题修复

- 修复因 syncRunnable 意外结束导致的 `The current offset on block-info isn't update correct, x != y on z` 问题。
- 修复使用 `filedownloader-api` 包装层时，重新启动已暂停的任务后进度没有从断点处开始的问题。
- 修复使用 `DownloadListener1` 时小概率抛出 NPE 的问题。
- 修复目录遍历漏洞。
- 修复小概率导致输出流泄漏的问题。
- 修复预分配操作不生效的问题。
- 修复 `Listener4SpeedAssistExtend` 中小概率抛出 NPE 的问题。
- 修复默认下载连接无法处理 HTTP 重定向的问题。

### 1.0.4

_2018-08-08_

#### 新特性

- 为 okdownload 提供 filedownloader 接口包装层。

#### 问题修复

- 修复响应头字段 `content-length` 异常时抛出 `NumberFormatException` 的问题。
- 修复首次下载某资源时，在任务启动后 1.5 秒内杀死进程、再重新启动进程后出现错误的完成状态的问题。
- 修复在 `taskEnd` 回调中同步立即 enqueue 任务时，会收到 `task-busy` 状态的 `taskEnd` 回调的问题。

### 1.0.3

_2018-05-16_

#### 新特性

- 当响应的实例长度（instance-length）发生变化时丢弃断点。
- 覆盖单分块任务中资源的 content-length 在分块连接与试探连接之间发生变化的情况。
- 未提供 user-agent 时添加默认 user-agent。
- 覆盖后端在试探连接时因 range:0-0 返回 416、但响应头中的值仍然有效的特殊情况。

#### 问题修复

- 在下载链结束的所有情况下都释放连接。
- 修复手动将 DownloadListener1、DownloadListener4、DownloadListener4WithSpeed 之一重新绑定到 UnifiedListenerManager 后丢失进度回调的问题。

### 1.0.2

_2018-04-28_

#### 新特性

- 将默认的同步缓冲间隔从 3000 毫秒改为 2000 毫秒，与 download-provider 的默认值保持一致。
- 试探连接时也携带用户设置的请求头字段。
- 支持通过 `DownloadTask.Builder#setConnectionCount` 设置连接数。
- 支持通过 `DownloadTask.Builder#setPreAllocateLength` 设置预分配长度。

#### 稳定性

- 采用更稳定的设计，确保每个任务只有一个线程操作输出流，并在对该任务输出流的最后一次操作之后再关闭输出流。

#### 问题修复

- 每个任务的保存信息操作改为在输出流真正结束之后再完成，而不是在 download-dispatcher 上完成。
- 修复使用错误参数创建任务时抛出的异常并非真实异常的问题。
- 修复任务在 remit-delay-time 内被取消时，remit 优化在 remit 数据库上不生效的问题。
- 修复下载 chunked 资源时抛出非法运行时异常的问题。
- 修复 chunked 资源下载完成后 `BreakpointInfo` 上 `getTotalOffset` 和 `getTotalLength` 结果不正确的问题。
- 修复由于脏文件中的旧文件未被删除，当文件长度大于当前响应实例长度时无法续传的问题。

### 1.0.1

_2018-04-20_

#### 新特性

- 支持通过任务引用获取信息（info）引用：任务完成后，为保证生命周期健康，会从缓存中删除该信息，但使用者可能仍需要该任务的信息引用。
- 为 `DownloadMonitor` 新增 `taskDownloadFromBreakpoint` 和 `taskDownloadFromBeginning`。
- 最后一个分块也使用精确的 range，以覆盖某些资源在请求 range 到末尾时返回非预期 content range 的情况。
- `DownloadContextListener` 支持 `taskEnd`，回调中会带回此次回调后剩余的任务数。
- 支持仅通过任务 id 取消任务。

#### 稳定性

- 在 `BreakpointLocalCheck` 中覆盖本地文件长度大于信息中总长度的情况。

#### 问题修复

- 修复文件存在但用户未使用持久化数据库（如 `sqlite`）时，`StatusUtil` 意外返回已完成状态的问题。
- 修复 DownloadTask.toBuilder 在某些情况下设置重复文件名的问题。
- 修复取消任务后立即从断点存储中删除数据时抛出运行时类型异常的问题。
- 修复下载完成后未手动释放 `fd`，在连续发起大量任务时可能引发 OOM 的问题。

### 1.0.0

_2018-04-06_

- 首次发布！
