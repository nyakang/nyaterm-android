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

- **SSH 终端**：多会话、扩展按键、快捷命令，支持密码/密钥/OTP 认证、跳板主机、端口转发与 tmux 接入。
- **隧道** 可从会话页右上角或主机页的更多菜单打开，宽屏下也可从侧栏进入。支持跨主机管理本地和远程转发，可保存为登录时自动启动的规则，也可仅在当前 SSH 会话中使用。手动停止不会改变下次登录的启动设置。
- **SFTP 与远程编辑**：浏览和传输文件，编辑不超过 2 MiB 的 UTF-8 文本，支持语法高亮、本地草稿与冲突检测。
- **AI Agent**：接入 OpenAI 兼容模型，解释终端输出、执行命令，可配置命令确认策略。
- **备份迁移**：导入桌面版 `.nya` 备份，导入和导出 Android 加密 `.nyaa` 备份。`.nyaa` 不保证桌面版兼容。
- **个性化**：Miuix / Material 3、深浅主题、动态颜色与自定义终端字体，提供英文、简体中文和繁体中文界面。


## 开始使用

需要 **Android 12 及以上**，主应用无需 root。

1. 从 [Releases](https://github.com/nyakang/nyaterm-android/releases) 下载主应用 APK，或按下方说明自行构建。
2. 在 **「主机」** 页添加 SSH 主机或导入 `.nya` 备份，首次连接时核对主机密钥。
3. 在 **「文件」** 页管理和编辑远程文件。如需 AI 协助，在 **「Agent → 设置」** 配置模型服务，然后选择已连接的会话。

长时间连接或传输文件时，请允许通知，并按需调整应用的电池限制。

## 数据与权限

- 保存的凭据与 Agent API Key 加密存储，由 Android Keystore 提供密钥保护。
- Agent 支持 HTTP 和 HTTPS。建议使用 HTTPS，防止网络中的第三方读取 API Key 和终端上下文或篡改模型响应。
- Agent 会将选定的终端上下文与对话发送给你配置的模型服务。命令通过独立 SSH 通道执行，不继承终端中的临时环境变量或虚拟环境。
- 编辑器草稿以明文保存在应用私有目录。凭据、主机数据、Known Hosts、Agent Provider 数据与编辑器草稿不参与 Android 系统备份。

安全问题请参阅 [SECURITY.md](SECURITY.md)。

## 从源码构建

准备 **JDK 21** 和 Android SDK **37.0 / 37.2**，设置 `ANDROID_HOME`，或在 `local.properties` 中配置 `sdk.dir`。

```bash
git clone https://github.com/nyakang/nyaterm-android.git
cd nyaterm-android
./gradlew :app:assembleDebug
```

## 可选：HyperOS Bridge

实验性通知增强模块，在受支持的 HyperOS 3 上提供焦点通知 / 超级岛效果。需要 **root + LSPosed / libxposed**，兼容性取决于 ROM。未安装时，主应用使用标准传输通知。模块现由独立仓库 [nyaterm-hyperos-bridge](https://github.com/nyakang/nyaterm-hyperos-bridge) 维护和发布，安装、构建及兼容性问题请前往该仓库。

## 许可与致谢

采用 [Apache License 2.0](LICENSE)。基于 Kotlin 与 Jetpack Compose 构建，使用 [Termux](https://github.com/termux/termux-app)、[mwiede/JSch](https://github.com/mwiede/jsch)、[Miuix](https://github.com/miuix-kotlin-multiplatform/miuix) 和 [Sora Editor](https://github.com/Rosemoe/sora-editor)。第三方组件适用[各自许可证](app/src/main/assets/licenses)。

[更新记录](CHANGELOG.md) · [问题反馈](https://github.com/nyakang/nyaterm-android/issues) · [参与贡献](CONTRIBUTING.md)
