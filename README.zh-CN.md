<p align="center">
  <img src="docs/images/nyaterm.svg" alt="NyaTerm" width="128" height="128">
</p>

<h1 align="center">NyaTerm Android</h1>

<p align="center">
  <em>/ˈnjaː tɜːrm/</em>
</p>

<p align="center">
  <strong>把远程终端工作流，带到 Android。</strong><br>
  <a href="https://nyaterm.app"><strong>nyaterm.app</strong></a> ·
  <a href="https://github.com/nyakang/nyaterm"><strong>桌面版</strong></a>
</p>

<p align="center">
  SSH 终端 · SFTP 文件管理 · 远程文本编辑 · AI Agent<br>
  Kotlin + Jetpack Compose 构建，提供 Miuix 与 Material 3 两种原生界面。
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-12%2B-3DDC84?style=flat-square&amp;logo=android&amp;logoColor=white" alt="Android 12 及以上">
  <img src="https://img.shields.io/badge/Status-Stable-22C55E?style=flat-square" alt="Stable">
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&amp;logo=kotlin&amp;logoColor=white" alt="Kotlin / Jetpack Compose">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache%202.0-0EA5E9?style=flat-square" alt="Apache License 2.0"></a>
</p>

<p align="center">
  <a href="README.md">English</a> · <strong>简体中文</strong>
</p>

<p align="center">
  <a href="#功能">功能</a> ·
  <a href="#开始使用">开始使用</a> ·
  <a href="#从源码构建">从源码构建</a> ·
  <a href="https://github.com/nyakang/nyaterm-android/issues">问题反馈</a>
</p>

---

## 什么是 NyaTerm Android

NyaTerm Android 是 [NyaTerm](https://nyaterm.app) 的原生 Android 客户端。连接服务器、查看终端输出、传输文件、修改远程配置，或让 Agent 协助排查问题，都可以在手机上完成。

> 当前正式版本为 **0.1.1**，要求 **Android 12 / API 31 及以上**。桌面版与 Android 版的能力尚未完全对齐。

## 为什么选择 NyaTerm Android

- **在手机上完成远程工作**：连接主机、操作终端、传输文件和修改配置，在同一个应用中完成。
- **适合触屏的终端体验**：扩展按键、文本选择、多会话切换和可调节的终端外观。
- **贴近会话的 AI 协助**：结合终端上下文解释输出、分析错误，并按配置的策略确认和执行命令。
- **延续桌面端配置**：从 NyaTerm `.nya` 备份导入 SSH 主机与认证数据。
- **选择喜欢的原生界面**：Miuix 与 Material 3、动态颜色，以及中英文界面。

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
  <tr>
    <th>快捷命令 · 分类与置顶</th>
    <th>Agent · 首页</th>
    <th>设置 · 外观与终端控制</th>
  </tr>
  <tr>
    <td><img src="docs/screenshots/quick-commands.png" alt="快捷命令库：搜索、分类、置顶与备份导入" width="300"></td>
    <td><img src="docs/screenshots/agent-welcome.png" alt="未连接终端时的 Agent 首页，包含新建对话、历史与模型设置入口" width="300"></td>
    <td><img src="docs/screenshots/settings-miuix.png" alt="Miuix 设置首页：外观、终端、键盘、安全、快捷命令与 Agent" width="300"></td>
  </tr>
</table>

## 功能

### SSH 终端与主机管理

- **原生终端**：基于 JSch 和 Termux Terminal Emulator，支持终端尺寸同步、历史回滚、文本选择与复制粘贴。
- **移动端输入**：提供 Esc、Tab、Ctrl-C 和方向键等扩展按键，可调整字体、字号、终端配色和按键触感。
- **多会话切换**：集中查看活动会话，通过前台服务维持后台连接。
- **断线重连**：从终端或会话列表使用已保存的主机配置重新连接，必要时重新输入密码。重连建立新 Shell，保留旧会话输出。
- **主机管理**：保存 SSH 连接，按分类浏览、搜索，并配置系统或发行版图标。
- **认证管理**：支持密码、SSH 私钥与 OTP，集中管理登录账户、密钥和已信任的主机身份。

- **高频操作**：快速连接、回滚快照搜索、支持桌面备份导入的快捷命令库、参数与发送预览，以及标准/紧凑扩展键和无障碍动作。
- **高级 SSH**：保存跳板主机、当前会话的本地/远端转发、自动 tmux 接入。宽屏和分隔折叠区域可显示会话列表/终端双栏。

入口与使用边界见 [工作流使用说明](docs/workflows.md)。

### SFTP 文件与远程编辑

在文件页选择 SSH 会话，即可浏览远程目录、创建文件或文件夹、重命名、删除，以及上传和下载。支持当前目录过滤与排序、路径书签、多选确认删除。传输任务提供进度条、平均速度、预计剩余时间、取消、失败重试和前台通知。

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
- **会话连续性**：从终端直接打开对应会话的 Agent，按会话保留对话与输入草稿；断线后仍可阅读和编辑草稿。默认仅保存在内存，可开启本地加密历史以支持进程重启后恢复。恢复的旧命令提议不可执行；重新连接的新会话使用独立对话。
- **发送预览**：发送前核对终端输出与历史；终端选区菜单可将所选文本送入 Agent 草稿进行解释。
- **命令确认**：区分只读、修改型与危险命令，并对敏感读取单独处理。
- **执行策略**：可选严格、平衡或宽松策略，配置自动执行步数、终端上下文与对话长度。

命令通过独立 SSH 执行通道运行，以退出码判断结果；Unix 主机跟随已知工作目录，不继承交互终端中的临时环境变量或虚拟环境。使用 Agent 时，选定的终端上下文与对话会发送给你配置的模型服务。

### 从桌面版迁移

支持导入 NyaTerm **`.nya` 备份**，包括 GPUI 版的 Argon2id 加密备份，以及旧版 Tauri / Dragonfly 备份。

可恢复 SSH 主机、分组、账户密码、SSH 密钥与 OTP，并保留认证来源设置。快捷命令可从“设置 → 快捷命令”单独导入，不恢复主机或凭据；详见[快捷命令](docs/quick-commands.md)。不支持的连接类型会跳过。Android 可导出加密 `.nyaa` 备份，导入时先预览，并选择合并、跳过相同地址/用户或全部替换。`.nyaa` 是 Android 格式，不保证桌面版兼容。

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

编辑器草稿以明文保存在应用私有目录中，不参与系统备份。安全问题请参阅 [SECURITY.md](SECURITY.md)。

## 从源码构建

### 环境要求

| 组件 | 要求 |
| --- | --- |
| JDK | Java 21 |
| Python | 3.11+，用于 CI 与发版脚本 |
| Android SDK | 主应用使用 API 37.2；HyperOS Bridge 使用 API 37 |
| Gradle | 使用仓库自带的 `./gradlew` |
| 开发工具 | 支持当前 Android Gradle Plugin 的 Android Studio 或命令行工具 |

依赖版本见 [gradle/libs.versions.toml](gradle/libs.versions.toml)。使用 SDK Manager 安装所需平台：

```bash
sdkmanager "platforms;android-37.0" "platforms;android-37.2" "platform-tools"
```

克隆项目，将 `ANDROID_HOME` 指向 Android SDK，或在根目录的 `local.properties` 中配置 `sdk.dir=/path/to/Android/Sdk`，然后构建：

```bash
git clone https://github.com/nyakang/nyaterm-android.git
cd nyaterm-android
./gradlew :app:assembleDebug
```

APK 输出位置：`app/build/outputs/apk/debug/app-debug.apk`。连接 Android 设备后，也可直接安装：

```bash
./gradlew :app:installDebug
```

### 测试与检查

以下任务与 [GitHub Actions CI](.github/workflows/ci.yml) 一致：

```bash
python3 -m unittest discover -s scripts -p 'test_release.py'
python3 scripts/release.py check
./gradlew --no-daemon --stacktrace --continue -PunsignedRelease=true \
  :app:testDebugUnitTest :hyperos-bridge:testDebugUnitTest \
  :app:lintDebug :hyperos-bridge:lintDebug \
  :app:lintRelease :hyperos-bridge:lintRelease \
  :app:verifyDebugApkNativeLibs :app:verifyReleaseApkNativeLibs \
  :hyperos-bridge:assembleDebug :hyperos-bridge:assembleRelease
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
./gradlew -PrequireReleaseSigning=true :app:assembleRelease :hyperos-bridge:assembleRelease
```

`sign.properties`、`*.jks` 和 `*.keystore` 已加入 `.gitignore`。两个模块共用签名配置和 `gradle.properties` 中的版本号。

## 技术与目录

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
README.md       # English
README.zh-CN.md # 简体中文
```

主应用包名为 `com.nyakang.nyaterm`。应用只使用 Termux 的终端模拟与渲染能力，SSH / PTY 由 JSch 管理；构建会排除未使用的 `libtermux.so`，并通过 `verifyDebugApkNativeLibs` / `verifyReleaseApkNativeLibs` 检查，避免引入该库的 16 KB page-size 兼容问题。

## 可选：HyperOS Bridge

`hyperos-bridge` 是实验性的 LSPosed 模块，用于将文件传输通知增强为受支持 HyperOS 3 上的焦点通知 / 超级岛效果。

- 需要 **root + LSPosed / libxposed** 环境，包名为 `com.nyakang.nyaterm.hyperosbridge`。
- 依赖 HyperOS 的 SystemUI 私有实现，兼容性取决于具体 ROM，系统更新后可能失效。
- 未安装模块或 Hook 不可用时，主应用仍提供标准 Android 文件传输通知。

单独构建模块：

```bash
./gradlew :hyperos-bridge:assembleDebug
```

## 当前范围

Android 版目前专注于 **SSH 远程终端工作流**。桌面版的本地 Shell、Telnet、Serial、RDP、VNC、隧道与云同步等能力尚未在此提供，SSH Agent authentication 也尚未实现。

HyperOS Bridge 仍处于实验阶段，UI 自动化与设备集成测试覆盖有限。版本记录见 [CHANGELOG.md](CHANGELOG.md)。

## 参与贡献

欢迎反馈问题、改进交互、补充翻译与测试。提交修改前请阅读 [CONTRIBUTING.md](CONTRIBUTING.md)；涉及 SSH、认证、`.nya` 兼容性、终端输入或 HyperOS 私有 API 时，请说明兼容性与安全影响。

## 开源许可与致谢

NyaTerm Android 采用 [Apache License 2.0](LICENSE)。感谢以下开源项目：

- [NyaTerm](https://github.com/nyakang/nyaterm) — 桌面端项目与 `.nya` 备份格式。
- [Termux](https://github.com/termux/termux-app) — 终端模拟与渲染组件。
- [mwiede/JSch](https://github.com/mwiede/jsch) — SSH 与 SFTP 协议实现。
- [Miuix](https://github.com/miuix-kotlin-multiplatform/miuix) — 原生 Compose 界面组件。
- [Sora Editor](https://github.com/Rosemoe/sora-editor) — 远程文本编辑与 TextMate 语法支持。

第三方组件适用各自许可证；随包字体、编辑器与语法资源的许可见 [app/src/main/assets/licenses](app/src/main/assets/licenses)。项目中出现的系统、发行版和厂商品牌名称或图标仅用于识别，相关商标属于各自权利人。
