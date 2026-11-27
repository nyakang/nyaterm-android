# NyaTerm Android

NyaTerm Android 是 NyaTerm 的原生 Android 客户端，使用 Kotlin + Jetpack Compose 构建，面向 Android / HyperOS 的远程终端工作流。

> 当前版本处于 **0.1.0 Alpha** 阶段。核心 SSH、终端、主机管理、SFTP 文件管理与基础 AI Agent 已可用，但 API、数据结构和交互仍可能继续调整。

## 功能

- 原生 SSH 终端
  - 基于 mwiede/JSch 建立 SSH 连接
  - 基于 Termux Terminal Emulator 渲染终端
  - PTY resize、scrollback、复制/粘贴与扩展键
  - 前台会话服务，支持切换到后台后继续保持活动会话
- 主机与认证管理
  - 主机分类、搜索与图标
  - 密码、SSH Key、OTP
  - Android Keystore + AES-GCM 保护敏感数据
  - Known Hosts / TOFU 主机密钥校验
- SFTP 文件管理
  - 会话与文件页联动
  - 浏览、创建、重命名、删除
  - 上传/下载与前台传输通知
- NyaTerm `.nya` 数据导入
  - 支持 GPUI 的 Argon2id 加密备份及旧版 Tauri / Dragonfly 备份
  - 恢复 SSH 主机、分组、账户密码、SSH 密钥和 OTP，并保留认证来源设置
  - 不支持的连接类型会安全跳过
- AI Agent
  - OpenAI-compatible API
  - 流式 Markdown
  - 终端上下文
  - 命令通过独立 SSH 执行通道运行，按退出码判断结果；Unix 主机跟随已知工作目录，不继承交互终端的临时环境
  - 工具调用与命令风险分级
  - 可配置自动执行策略
- Android / HyperOS UI
  - Material 3 与 Miuix 两套界面风格
  - Monet、深色模式、AMOLED
  - Blur / Liquid Glass
  - Floating Bottom Bar
  - Predictive Back
- 可选 HyperOS Bridge
  - 通过 LSPosed 将 NyaTerm 文件传输通知增强为 HyperOS 3 焦点通知 / 超级岛效果

## 截图

项目仍在快速迭代，截图会随 UI 稳定后补充。

## 系统要求

- Android 12 / API 31 或更高
- 构建 JDK：Java 21
- Compile SDK：37.2（主应用）、37（HyperOS Bridge）

实际依赖版本以 `gradle/libs.versions.toml` 为准。

## 技术栈

- Kotlin
- Jetpack Compose / Material 3
- Miuix
- Material Kolor
- Kotlin Coroutines
- ViewModel / StateFlow
- mwiede/JSch
- Termux Terminal Emulator / Terminal View
- Android Storage Access Framework
- Android Keystore
- libxposed / HyperIsland ToolKit（仅可选 HyperOS Bridge）

## 项目结构

```text
app/
  src/main/java/com/nyakang/nyaterm/
    core/
      agent/
      auth/
      backup/
      files/
      host/
      ssh/
      terminal/
    service/
    ui/

hyperos-bridge/
  可选 LSPosed 模块，仅用于受支持的 HyperOS 版本
```

主应用包名：

```text
com.nyakang.nyaterm
```

HyperOS Bridge 包名：

```text
com.nyakang.nyaterm.hyperosbridge
```

## 构建

Clone 后直接使用 Gradle Wrapper：

```bash
./gradlew :app:assembleDebug
```

运行单元测试：

```bash
./gradlew :app:testDebugUnitTest :hyperos-bridge:testDebugUnitTest
```

运行 Android Lint：

```bash
./gradlew :app:lintDebug :hyperos-bridge:lintDebug
```

完整的开源 CI 校验：

```bash
./gradlew \
  :app:testDebugUnitTest \
  :hyperos-bridge:testDebugUnitTest \
  :app:lintDebug \
  :hyperos-bridge:lintDebug \
  :app:assembleDebug \
  :hyperos-bridge:assembleDebug
```

### Release 签名

本地 release 签名可通过仓库根目录的 `sign.properties` 配置。该文件以及 keystore 已被 `.gitignore` 排除，不应提交到仓库。

示例：

```properties
KEYSTORE_FILE=key.jks
KEYSTORE_PASSWORD=...
KEY_ALIAS=...
KEY_PASSWORD=...
```

没有本地签名配置时仍可执行 release 构建检查，但正式分发前应使用自己的签名密钥。

## 安全设计

NyaTerm 是远程终端工具，因此默认不以“方便连接”为理由降低 SSH 安全边界。

- SSH Host Key 使用 Known Hosts + TOFU 流程。
- JSch 配置保持 `StrictHostKeyChecking=ask`。
- 保存的密码、私钥、OTP Secret 与 Agent API Key 使用随机应用主密钥加密。
- 应用主密钥由 Android Keystore 中的 AES-GCM wrapping key 保护。
- 敏感认证数据、主机数据、Known Hosts 与 Agent Provider 数据被排除在 Android Cloud Backup / Device Transfer 之外。
- AI Provider 默认要求 HTTPS；仅 localhost 允许 HTTP。
- Agent 自动命令执行包含只读、修改型、危险命令和敏感读取的分级。

如果发现安全问题，请参阅 [SECURITY.md](SECURITY.md)。

## 16 KB page size

Termux `terminal-emulator` 依赖中附带的 `libtermux.so` 用于 Termux 自己的本地子进程 / PTY `TerminalSession`。

NyaTerm 不使用这条 JNI 链路：SSH 与 PTY 由 JSch 远程 shell 管理，应用只使用 `TerminalEmulator` 与终端渲染能力。因此构建会按照 Termux 官方第三方集成建议从 APK 中排除未使用的 `libtermux.so`。这样不会把上游未满足 16 KB ELF 对齐要求的 native library 带入 NyaTerm APK。

如果未来引入 Termux 本地 `TerminalSession`，必须重新引入并以 16 KB page-size 兼容方式构建该 native library。

## HyperOS Bridge

`hyperos-bridge` 是**可选、实验性**模块，不是 NyaTerm 主应用运行所必需。

它：

- 仅面向特定 HyperOS / SystemUI 行为；
- 需要 root + LSPosed / libxposed 环境；
- 会 Hook `com.android.systemui` 的厂商私有实现；
- 不受 Android SDK 兼容性保证；
- 可能在 HyperOS 更新后失效；
- Hook 不可用时设计为 fail-open，主应用仍保留标准 Android 文件传输通知。

请不要把 Bridge 当作通用 Android 功能或稳定公开 API。

## 当前限制 / Roadmap

当前 Alpha 版本仍有一些明确的后续工作：

- SSH Agent authentication 尚未实现。
- 文件管理、Agent 与桌面版 NyaTerm 的能力仍在持续对齐。
- HyperOS Bridge 仍需要更多真实 ROM 覆盖验证。
- UI 自动化与设备级集成测试覆盖仍有限。
- 部分 Android Lint warning 仍会逐步整理。

这些限制不会影响仓库作为 Alpha 项目公开，但稳定版发布前会继续收敛。

## CI

仓库同时提供：

- `.github/workflows/ci.yml`：GitHub Actions
- `.gitea/workflows/ci.yml`：Gitea Actions

两者执行同一组核心测试、Lint 与 Debug 构建任务。

## 贡献

欢迎提交 Issue 和 Pull Request。开始前请阅读 [CONTRIBUTING.md](CONTRIBUTING.md)。

涉及 SSH、安全认证、备份格式、`.nya` 兼容性、Terminal 输入/IME 或 HyperOS 私有 API 的修改，请在 PR 中说明兼容性和安全影响。

## 第三方项目与许可

NyaTerm Android 本身采用 Apache License 2.0。

项目使用或改编了多个开源项目。详细版本、来源与许可证说明见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。应用内随包字体许可位于 `app/src/main/assets/licenses/`。

项目中出现的 Android、Linux 发行版、云服务或厂商品牌名称与图标仅用于识别目标系统；相关商标属于各自权利人，不代表其对 NyaTerm 的认可或关联。

## License

```text
Copyright 2026 NyaTerm contributors

Licensed under the Apache License, Version 2.0.
```

完整条款见 [LICENSE](LICENSE)。

### 远程文本编辑

在文件菜单选择“编辑文本”，可在独立页面编辑不超过 2 MiB 的 UTF-8 文件（含 BOM）。编辑器支持 Shell、JSON、YAML、XML、JavaScript 高亮，以及行号、查找替换、撤销重做、缩进和自动换行。其他扩展名使用普通文本模式；符号链接只读。

未保存内容会在输入停止 500ms 后写入应用私有草稿目录；文件页面的“编辑器草稿”入口可离线恢复，草稿不参与系统备份。异常退出只能恢复最近成功落盘的内容。保存需连接原主机和用户，远端文件发生变化时必须选择重新加载、另存为或确认覆盖。

编辑保存优先使用同目录临时文件和原子替换，并保留 POSIX 权限及 UID/GID；服务器不支持或属性无法保留时，可单次确认后直接覆盖。直接覆盖断线可能留下不完整文件；保存结果不确定时保留草稿，重新连接后核对。SFTP 不提供跨客户端比较交换，原子替换也不保证保留 ACL、扩展属性或硬链接关系。普通文件上传仍拒绝覆盖已有文件。
