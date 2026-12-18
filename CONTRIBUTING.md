# 贡献指南

欢迎提交 Pull Request，请注意：

- 关键逻辑尽量写清楚注释。
- 提交信息遵循 [Conventional Commits](https://www.conventionalcommits.org/zh-hans/) 格式。
- 改动需要附带对应的单元测试，提交前在本地跑通 `./gradlew test`。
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

## 流程图解

下载主流程、断点续传判断和拦截器链的图解见 [docs/download-flow.html](docs/download-flow.html)。

![下载前检查与拦截器链](art/check_before_chain.png)
