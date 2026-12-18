# 发布与引用指南

本项目已配置好发布能力，其他项目可以直接用 `implementation(...)` 引用。**目前只是配置，还没有真正上传。** 下面按你以后的实际操作顺序来写。

发布使用 [vanniktech/gradle-maven-publish-plugin](https://github.com/vanniktech/gradle-maven-publish-plugin)（版本在 `gradle/libs.versions.toml` 的 `mavenPublish`）。坐标和 POM 信息全部来自 `gradle.properties`，没有密钥写在仓库里。

## 一、可发布的模块

| 模块目录 | artifactId | 说明 |
| --- | --- | --- |
| `okdownload/` | `okdownload` | 核心库（必需） |
| `okdownload-breakpoint-sqlite/` | `sqlite` | Room 断点持久化 |
| `okdownload-connection-okhttp/` | `okhttp` | OkHttp 连接 |
| `okdownload-kotlin-enhance/` | `ktx` | Kotlin / 协程 / Flow 扩展 |
| `okdownload-filedownloader/` | `filedownloader` | FileDownloader 兼容层 |

`okdownload-process` 和 `sample` 不发布。

每个模块自己的 `gradle.properties` 里定义了 `POM_ARTIFACT_ID`、`POM_NAME`、`POM_DESCRIPTION`。根目录 `gradle.properties` 定义了公共部分：

```properties
GROUP=io.github.xiongke94.okdownload
VERSION_NAME=2.0.0
POM_URL=https://github.com/XiongKe94/okdownload/
POM_DEVELOPER_ID=XiongKe94
...
```

## 二、日常怎么改

| 想改什么 | 改哪里 |
| --- | --- |
| 版本号 | 根目录 `gradle.properties` → `VERSION_NAME`（快照版以 `-SNAPSHOT` 结尾） |
| groupId | 根目录 `gradle.properties` → `GROUP` |
| 某个模块的 artifactId / 名称 / 描述 | 该模块目录下的 `gradle.properties` |
| 开发者 / 仓库地址 / 许可证 | 根目录 `gradle.properties` 中的 `POM_*` |
| 依赖库版本 | `gradle/libs.versions.toml` |
| 发布逻辑（签名、JitPack 坐标、javadoc） | 根目录 `build.gradle.kts` 中的 `subprojects { plugins.withId("com.vanniktech.maven.publish") { ... } }` |
| 新增一个要发布的库模块 | 在它的 `build.gradle.kts` 的 `plugins {}` 中加 `alias(libs.plugins.vanniktech.maven.publish)`，再在它的 `gradle.properties` 中写 `POM_ARTIFACT_ID` / `POM_NAME` / `POM_DESCRIPTION` |

每次发布前建议更新 `CHANGELOG.md`。

## 三、方式 A：本地 Maven（自己电脑上的其他项目）

不需要任何账号，适合自测。

```bash
./gradlew publishToMavenLocal
```

产物在 `~/.m2/repository/io/github/xiongke94/okdownload/`。其他项目这样引用：

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        mavenLocal()
        google()
        mavenCentral()
    }
}

// app/build.gradle.kts
dependencies {
    implementation("io.github.xiongke94.okdownload:okdownload:2.0.0")
    implementation("io.github.xiongke94.okdownload:sqlite:2.0.0")
    implementation("io.github.xiongke94.okdownload:okhttp:2.0.0")
    implementation("io.github.xiongke94.okdownload:ktx:2.0.0")
}
```

## 四、方式 B：JitPack（推荐先用，最省事）

不用注册、不用签名，推一个 tag 就能用。仓库根目录的 `jitpack.yml` 已经配好（JDK 21，执行 `publishToMavenLocal`）。在 JitPack 上构建时，坐标会自动切换成 `com.github.XiongKe94.okdownload`，见根目录 `build.gradle.kts` 中 `JITPACK` 的处理。

**发布步骤：**

1. 修改 `VERSION_NAME`，提交并推送到 GitHub。
2. 打 tag 并推送：
   ```bash
   git tag 2.0.0
   git push origin 2.0.0
   ```
3. 打开 <https://jitpack.io/#XiongKe94/okdownload>，点击该 tag 的 **Get it** 触发构建，看日志确认成功。也可以等第一次被引用时自动构建。

**其他项目引用：**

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
    implementation("com.github.XiongKe94.okdownload:okdownload:2.0.0")
    implementation("com.github.XiongKe94.okdownload:sqlite:2.0.0")
    implementation("com.github.XiongKe94.okdownload:okhttp:2.0.0")
    implementation("com.github.XiongKe94.okdownload:ktx:2.0.0")
}
```

> 仓库如果是私有的，JitPack 需要付费，或者改用方式 C / D。

本地模拟 JitPack 构建（只验证，不上传）：

```bash
JITPACK=true GROUP=com.github.XiongKe94.okdownload VERSION=test-SNAPSHOT \
  ./gradlew publishToMavenLocal -x test --no-configuration-cache
```

## 五、方式 C：Maven Central（正式发布）

引用方不需要加任何仓库，只要有 `mavenCentral()` 就行。需要一次性准备账号和签名。

### 1. 一次性准备

1. **注册并验证命名空间**：登录 <https://central.sonatype.com>（可以直接用 GitHub 登录），在 *Namespaces* 中添加 `io.github.xiongke94`。用 GitHub 登录的话通常会自动验证；否则按提示在 GitHub 上建一个指定名字的公开仓库来证明所有权。
   - `GROUP` 必须是你已验证命名空间之下的，所以这里用的是 `io.github.xiongke94.okdownload`，不能再用原来的 `com.liulishuo.okdownload`。代码里的包名不受影响。
2. **生成发布 Token**：Central 网站 → 右上角账户 → *View Account* → *Generate User Token*，得到用户名和密码（不是登录密码）。
3. **生成 GPG 签名密钥**：
   ```bash
   brew install gnupg
   gpg --full-generate-key                 # 选 RSA 4096，记住密码
   gpg --list-secret-keys --keyid-format=short   # 记下 KEY_ID（如 ABCD1234）
   gpg --keyserver keyserver.ubuntu.com --send-keys ABCD1234   # 公钥上传到公钥服务器
   gpg --export-secret-keys --armor ABCD1234 > /tmp/signing-key.asc   # 导出私钥，下一步用
   ```
4. **把密钥写进本机的 `~/.gradle/gradle.properties`**（是用户目录下的，**不是**项目里的，千万不要提交到 git）：
   ```properties
   mavenCentralUsername=<第 2 步的 token 用户名>
   mavenCentralPassword=<第 2 步的 token 密码>

   signingInMemoryKeyId=ABCD1234
   signingInMemoryKeyPassword=<GPG 密码>
   # 私钥内容，多行需要用 \n 连成一行，可以用下面的命令生成这一行：
   #   awk 'NR>1{printf "\\n"} {printf "%s", $0}' /tmp/signing-key.asc
   signingInMemoryKey=-----BEGIN PGP PRIVATE KEY BLOCK-----\n...\n-----END PGP PRIVATE KEY BLOCK-----
   ```
   完成后删除 `/tmp/signing-key.asc`。只要 `signingInMemoryKey` 存在，构建就会自动签名；不存在则不签名（本地发布和 JitPack 不受影响）。

### 2. 每次发布

```bash
# 1) 改好 VERSION_NAME（正式版不要带 -SNAPSHOT），跑一遍测试
./gradlew test

# 2) 上传到 Central，此时还没有正式公开
./gradlew publishToMavenCentral --no-configuration-cache
```

然后到 <https://central.sonatype.com/publishing/deployments> 检查这次部署，确认无误后点 **Publish**。通常 10～30 分钟后就能在 Maven Central 搜到。

- 当前配置为 `automaticRelease = false`，所以每次都需要手动点 Publish，可以防止误发。想上传后自动公开，把根目录 `build.gradle.kts` 中的这个参数改成 `true`，或者改用 `./gradlew publishAndReleaseToMavenCentral`。
- 已经公开的版本**不能删除、不能覆盖**，有问题只能升版本号重新发。

**其他项目引用：**

```kotlin
dependencies {
    implementation("io.github.xiongke94.okdownload:okdownload:2.0.0")
    implementation("io.github.xiongke94.okdownload:sqlite:2.0.0")
    implementation("io.github.xiongke94.okdownload:okhttp:2.0.0")
    implementation("io.github.xiongke94.okdownload:ktx:2.0.0")
}
```

## 六、方式 D：GitHub Actions 自动发布（可选，以后再加）

想打 tag 就自动发布到 Maven Central 的话，把第五节的 5 个值存进 GitHub 仓库的 *Settings → Secrets and variables → Actions*，变量名分别加前缀 `ORG_GRADLE_PROJECT_`（例如 `ORG_GRADLE_PROJECT_mavenCentralUsername`），然后新增一个工作流：

```yaml
# .github/workflows/publish.yml
name: Publish
on:
  push:
    tags: ['*']
jobs:
  publish:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: 21 }
      - uses: gradle/actions/setup-gradle@v4
      - run: ./gradlew publishToMavenCentral --no-configuration-cache
        env:
          ORG_GRADLE_PROJECT_mavenCentralUsername: ${{ secrets.ORG_GRADLE_PROJECT_mavenCentralUsername }}
          ORG_GRADLE_PROJECT_mavenCentralPassword: ${{ secrets.ORG_GRADLE_PROJECT_mavenCentralPassword }}
          ORG_GRADLE_PROJECT_signingInMemoryKey: ${{ secrets.ORG_GRADLE_PROJECT_signingInMemoryKey }}
          ORG_GRADLE_PROJECT_signingInMemoryKeyId: ${{ secrets.ORG_GRADLE_PROJECT_signingInMemoryKeyId }}
          ORG_GRADLE_PROJECT_signingInMemoryKeyPassword: ${{ secrets.ORG_GRADLE_PROJECT_signingInMemoryKeyPassword }}
```

这个文件目前**没有**加进仓库，需要时再创建。

## 七、发布前检查清单

- [ ] `VERSION_NAME` 已更新，`CHANGELOG.md` 已写
- [ ] `./gradlew test` 全部通过
- [ ] `./gradlew publishToMavenLocal` 成功，并在一个测试项目里用 `mavenLocal()` 引用跑通
- [ ] 修改过 Room 实体时：`BreakpointDatabase.VERSION` 已加 1，并写了 Migration，`okdownload-breakpoint-sqlite/schemas/` 中新生成的 json 已提交
- [ ] 已打 tag（JitPack），或者已在 Central 网站点了 Publish

## 八、常见问题

- **`javaDocReleaseGeneration` 失败**：AGP 自带的 Dokka 在新版 JDK 上会报错，所以配置里用了空的 javadoc jar（`JavadocJar.Empty()`），Maven Central 接受这种做法。如需真正的 API 文档，可以引入 Dokka 插件后改成 `JavadocJar.Dokka(...)`。
- **签名报错 `no configured signatory`**：检查 `~/.gradle/gradle.properties` 中的 `signingInMemoryKey` 是否完整，换行是否都转成了 `\n`。
- **Central 校验失败，提示缺少 name/description/url/license/developer/scm**：这些都来自 `gradle.properties` 的 `POM_*`，检查对应模块是否写了 `POM_NAME` / `POM_DESCRIPTION`。
- **配置缓存报错**：发布任务请加 `--no-configuration-cache`。
