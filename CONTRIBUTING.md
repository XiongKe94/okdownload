# 贡献指南

欢迎提交 Pull Request，请注意：

- 代码使用 Kotlin，按 Kotlin 习惯编写：属性、`object` / `companion object`、明确的可空类型。
- 关键逻辑尽量写清楚注释。修复原项目 issue 时，在代码里注明编号，例如 `// upstream #339`。
- 提交信息遵循 [Conventional Commits](https://www.conventionalcommits.org/zh-hans/) 格式。
- 改动需要附带对应的单元测试，提交前在本地跑通 `./gradlew test`。测试用 Kotlin 编写，使用 JUnit 4、Robolectric、mockito-kotlin、AssertJ。新增测试后，记得在 [单元测试说明](https://htmlpreview.github.io/?https://github.com/XiongKe94/okdownload/blob/upgrade/2.0-kotlin/docs/tests.html) 中补上说明。
- 修改 Room 实体（`okdownload-breakpoint-sqlite`）时，必须同时升级数据库版本并编写 Migration，再把新生成的 `schemas/` 文件一起提交。

## 提交信息格式

| 前缀 | 用途 |
| --- | --- |
| `feat:` | 新功能 |
| `fix:` | 修复问题 |
| `chore:` | 构建脚本、依赖等，不影响代码逻辑 |
| `demo:` | 只改动示例 App |
| `perf:` | 性能优化 |
| `test:` | 只改动测试 |
| `docs:` | 文档 |

## 相关文档

- [下载流程与使用说明（图解）](https://htmlpreview.github.io/?https://github.com/XiongKe94/okdownload/blob/upgrade/2.0-kotlin/docs/download-flow.html)：下载主流程、断点续传判断和拦截器链。
- [Kotlin 化总结](docs/kotlin-migration.md)：API 对照和已修复问题的记录，改动前先看一下，避免把修过的问题改回去。
- [单元测试说明](https://htmlpreview.github.io/?https://github.com/XiongKe94/okdownload/blob/upgrade/2.0-kotlin/docs/tests.html)：现有每个测试测的是什么。
- [发布与引用指南](docs/publishing.md)：如何发布新版本。


![下载前检查与拦截器链](art/check_before_chain.png)
