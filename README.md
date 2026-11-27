<p align="center">
  <img src="docs/images/nyaterm.svg" alt="NyaTerm" width="112" height="112">
</p>

<h1 align="center">NyaTerm Android</h1>

<p align="center">
  <strong>把远程终端工作流，带到 Android。</strong>
</p>

<p align="center">
  SSH 终端 · SFTP 文件管理 · 远程文本编辑 · AI Agent<br>
  Kotlin + Jetpack Compose 构建，提供 Miuix 与 Material 3 两种原生界面。
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-12%2B-3DDC84?style=flat-square&amp;logo=android&amp;logoColor=white" alt="Android 12 及以上">
  <img src="https://img.shields.io/badge/Status-Alpha-0EA5E9?style=flat-square" alt="Alpha">
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&amp;logo=kotlin&amp;logoColor=white" alt="Kotlin / Jetpack Compose">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache%202.0-0EA5E9?style=flat-square" alt="Apache License 2.0"></a>
</p>

<p align="center">
  <a href="#功能">功能</a> ·
  <a href="#开始使用">开始使用</a> ·
  <a href="#从源码构建">从源码构建</a> ·
  <a href="https://nyaterm.app">NyaTerm 官网</a> ·
  <a href="https://github.com/nyakang/nyaterm">桌面版</a>
</p>

---

NyaTerm Android 是 [NyaTerm](https://nyaterm.app) 的原生 Android 客户端。连接服务器、查看终端输出、传输文件、修改远程配置，或让 Agent 协助排查问题，都可以在手机上完成。

> 当前版本为 **0.1.0-alpha.1**，要求 **Android 12 / API 31 及以上**。功能与数据格式仍在迭代，桌面版与 Android 版的能力尚未完全对齐。

## 界面预览

<table>
  <tr>
    <th width="33%">Miuix · 主机管理</th>
    <th width="33%">Material 3 · 深色模式</th>
    <th width="33%">Agent · 模型与执行策略</th>
  </tr>
  <tr>
    <td><img src="docs/screenshots/hosts-miuix-light.png" alt="Miuix 浅色界面：主机搜索、分类和连接列表" width="300"></td>
    <td><img src="docs/screenshots/hosts-material-dark.png" alt="Material 3 深色界面：主机列表与悬浮底栏" width="300"></td>
    <td><img src="docs/screenshots/agent-settings.png" alt="Agent 设置：模型接入、上下文长度与命令确认策略" width="300"></td>
  </tr>
</table>

截图来自 Xiaomi 13（2211133C）实机；主机名称与 `192.0.2.x` 地址为演示数据。

## 功能

### SSH 终端与主机管理

- **原生终端**：基于 JSch 和 Termux Terminal Emulator，支持终端尺寸同步、历史回滚、文本选择与复制粘贴。
- **移动端输入**：提供 Esc、Tab、Ctrl-C 和方向键等扩展按键，可调整字体、字号、终端配色和按键触感。
- **多会话切换**：集中查看活动会话，通过前台服务维持后台连接。
- **主机管理**：保存 SSH 连接，按分类浏览、搜索，并配置系统或发行版图标。
- **认证管理**：支持密码、SSH 私钥与 OTP，集中管理登录账户、密钥和已信任的主机身份。

### SFTP 文件与远程编辑

在文件页选择 SSH 会话，即可浏览远程目录、创建文件或文件夹、重命名、删除，以及上传和下载。传输任务提供进度、取消、失败重试和前台通知。

文件菜单中的 **「编辑文本」** 可直接打开远程配置文件：

- 支持不超过 **2 MiB** 的 UTF-8 文本（含 BOM）。
- Shell、JSON、YAML、XML、JavaScript 语法高亮，其他文件使用纯文本模式。
- 行号、查找替换、撤销重做、缩进和自动换行。
- 自动保存本地草稿，可从文件页的 **「编辑器草稿」** 离线恢复。
- 保存前检测远端变化，出现冲突时可重新加载、另存为或确认覆盖；符号链接只读。

编辑器优先使用同目录临时文件和原子替换，无法使用时需确认直接覆盖。草稿恢复和文件属性保留的具体边界见 [远程编辑器说明](docs/remote-editor.md)。普通文件上传仍拒绝覆盖已有文件。

### AI Agent

Agent 结合当前 SSH 会话的终端上下文，协助解释输出、分析错误、生成命令并执行多步任务。

- **自定义模型**：接入 OpenAI-compatible Chat Completions API，配置 Base URL、模型与 API Key。
- **流式回复**：支持 Markdown 展示、原生工具调用与兼容 JSON 协议。
- **命令确认**：区分只读、修改型与危险命令，并对敏感读取单独处理。
- **执行策略**：可选严格、平衡或宽松策略，配置自动执行步数、终端上下文与对话长度。

命令通过独立 SSH 执行通道运行，以退出码判断结果；Unix 主机跟随已知工作目录，不继承交互终端中的临时环境变量或虚拟环境。使用 Agent 时，选定的终端上下文与对话会发送给你配置的模型服务。

### 从桌面版迁移

支持导入 NyaTerm **`.nya` 备份**，包括 GPUI 版的 Argon2id 加密备份，以及旧版 Tauri / Dragonfly 备份。

可恢复 SSH 主机、分组、账户密码、SSH 密钥与 OTP，并保留认证来源设置。不支持的连接类型会跳过；当前 Android 版提供的是备份导入能力。

### 按你的习惯调整外观

- **Miuix / Material 3** 两套界面风格。
- 浅色、深色、跟随系统，以及 Material 风格下的 AMOLED 深色模式。
- Monet 动态颜色、自定义主题色与调色板。
- 可选悬浮底栏、模糊、液态玻璃与预测性返回手势。
- 界面缩放，以及独立的终端字体与配色设置。
- 英文、简体中文与繁体中文界面。

## 开始使用

1. 安装 APK；自行编译的方法见 [从源码构建](#从源码构建)。
2. 在 **「主机」** 页添加 SSH 主机，填写地址、端口、用户名与认证方式，也可以从菜单导入 `.nya` 备份。
3. 首次连接时核对并确认主机密钥，进入终端后即可执行命令。
4. 在 **「文件」** 页选择会话以浏览、传输或编辑远程文件。
5. 如需 AI 协助，在 **「Agent」→ 设置** 中配置模型服务、测试连接并保存，再选择已连接的会话开始对话。

主应用不需要 root。Android 的后台限制仍可能影响长时间连接；如需持续会话或文件传输，请允许通知，并按需调整系统对 NyaTerm 的电池限制。

## 安全与数据

- **主机校验**：使用 Known Hosts / TOFU 流程，保持 `StrictHostKeyChecking=ask`。
- **凭据保护**：保存的密码、私钥、OTP Secret 与 Agent API Key 使用应用主密钥加密；主密钥由 Android Keystore 中的 AES-GCM 密钥保护。
- **备份边界**：认证数据、主机数据、Known Hosts 与 Agent Provider 数据不参与 Android 云备份或设备迁移；编辑器草稿也不参与系统备份。
- **模型连接**：AI Provider 要求 HTTPS，仅 localhost 允许 HTTP。

安全问题请参阅 [SECURITY.md](SECURITY.md)。

## 从源码构建

### 环境要求

| 组件 | 要求 |
| --- | --- |
| JDK | Java 21 |
| Android SDK | 主应用使用 API 37.2；HyperOS Bridge 使用 API 37 |
| Gradle | 使用仓库自带的 `./gradlew` |
| 开发工具 | 支持当前 Android Gradle Plugin 的 Android Studio 或命令行工具 |

依赖版本见 [gradle/libs.versions.toml](gradle/libs.versions.toml)。配置好 Android SDK 路径后执行：

```bash
git clone https://git.coderkang.top/Android/nyaterm.git
cd nyaterm
./gradlew :app:assembleDebug
```

APK 输出位置：`app/build/outputs/apk/debug/app-debug.apk`。连接 Android 设备后，也可直接安装：

```bash
./gradlew :app:installDebug
```

### 测试与检查

以下任务与 [GitHub Actions CI](.github/workflows/ci.yml) 一致：

```bash
./gradlew \
  :app:testDebugUnitTest \
  :hyperos-bridge:testDebugUnitTest \
  :app:lintDebug \
  :hyperos-bridge:lintDebug \
  :app:assembleDebug \
  :app:verifyDebugApkNativeLibs \
  :hyperos-bridge:assembleDebug
```

真实 SFTP 与编辑器设备测试的运行方式见 [远程编辑器说明](docs/remote-editor.md#verification)。

### Release 签名

在仓库根目录创建 `sign.properties`，配置自己的签名密钥：

```properties
KEYSTORE_FILE=key.jks
KEYSTORE_PASSWORD=your-store-password
KEY_ALIAS=your-key-alias
KEY_PASSWORD=your-key-password
```

```bash
./gradlew :app:assembleRelease
```

`sign.properties` 和根目录的 `key.jks` 已加入 `.gitignore`；使用其他密钥文件名时也应将其排除。正式分发的 APK 需要有效签名。

### 技术与目录

核心技术包括 Kotlin、Jetpack Compose、Miuix、Material 3、Coroutines / StateFlow、mwiede/JSch、Termux Terminal Emulator / View，以及 Sora Editor / TextMate。

```text
app/src/main/
  java/com/nyakang/nyaterm/
    core/       # SSH、终端、主机、认证、备份、文件与 Agent
    service/    # 终端会话与文件传输前台服务
    ui/         # Compose 页面、主题与编辑器集成
  assets/       # 编辑器语法与第三方许可
hyperos-bridge/ # 可选的 HyperOS 通知增强模块
docs/           # 功能说明与实机截图
scripts/        # SFTP 与设备测试工具
```

主应用包名为 `com.nyakang.nyaterm`。应用只使用 Termux 的终端模拟与渲染能力，SSH / PTY 由 JSch 管理；构建会排除未使用的 `libtermux.so`，并通过 `verifyDebugApkNativeLibs` 检查，避免引入该库的 16 KB page-size 兼容问题。

## 可选：HyperOS Bridge

`hyperos-bridge` 是实验性的 LSPosed 模块，用于将文件传输通知增强为受支持 HyperOS 3 上的焦点通知 / 超级岛效果。

- 需要 **root + LSPosed / libxposed** 环境，包名为 `com.nyakang.nyaterm.hyperosbridge`。
- 依赖 HyperOS 的 SystemUI 私有实现，兼容性取决于具体 ROM，系统更新后可能失效。
- 未安装模块或 Hook 不可用时，主应用仍提供标准 Android 文件传输通知。

单独构建模块：

```bash
./gradlew :hyperos-bridge:assembleDebug
```

## 当前范围与后续方向

Android 版目前专注于 **SSH 远程终端工作流**。桌面版的本地 Shell、Telnet、Serial、RDP、VNC、隧道与云同步等能力尚未在此提供，SSH Agent authentication 也尚未实现。

后续将继续完善文件管理与 Agent、扩展真实设备和 HyperOS ROM 验证，并改进 UI 自动化与设备集成测试覆盖。

## 参与贡献

欢迎反馈问题、改进交互、补充翻译与测试。提交修改前请阅读 [CONTRIBUTING.md](CONTRIBUTING.md)；涉及 SSH、认证、`.nya` 兼容性、终端输入或 HyperOS 私有 API 时，请说明兼容性与安全影响。

## 开源许可与致谢

NyaTerm Android 采用 [Apache License 2.0](LICENSE)。感谢 [Termux](https://github.com/termux/termux-app)、[mwiede/JSch](https://github.com/mwiede/jsch)、[Miuix](https://github.com/miuix-kotlin-multiplatform/miuix)、[Sora Editor](https://github.com/Rosemoe/sora-editor) 等开源项目。

第三方组件适用各自许可证；随包字体、编辑器与语法资源的许可见 [app/src/main/assets/licenses](app/src/main/assets/licenses)。项目中出现的系统、发行版和厂商品牌名称或图标仅用于识别，相关商标属于各自权利人。
