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
    <th width="33%">SSH 主机</th>
    <th width="33%">远程文件</th>
    <th width="33%">Agent 与终端会话</th>
  </tr>
  <tr>
    <td><img src="docs/screenshots/hosts-miuix-light.png" alt="Miuix 主机列表，支持搜索和按分类筛选" width="300"></td>
    <td><img src="docs/screenshots/remote-files.png" alt="SFTP 目录列表及搜索、路径书签和排序入口" width="300"></td>
    <td><img src="docs/screenshots/agent-welcome.png" alt="Agent 为当前 SSH 会话提供的操作建议" width="300"></td>
  </tr>
  <tr>
    <th>扩展按键</th>
    <th>Material 3 外观</th>
    <th>Agent 设置</th>
  </tr>
  <tr>
    <td><img src="docs/screenshots/key-layout.png" alt="终端按键布局编辑器，显示两行扩展按键" width="300"></td>
    <td><img src="docs/screenshots/appearance-material.png" alt="Material 3 主题预览、动态颜色和界面缩放设置" width="300"></td>
    <td><img src="docs/screenshots/agent-settings.png" alt="模型服务、上下文长度与命令确认策略" width="300"></td>
  </tr>
</table>

## 功能

- **SSH 终端** 支持多会话、密码、密钥与 OTP 认证、跳板主机和 tmux。可在「设置 → 键盘与输入 → 按键布局」中拖动扩展按键调整顺序。
- **快捷命令** 在「设置 → 快捷命令」中点右上角的 **＋** 新建命令，按分类整理或置顶。使用时可先追加到终端检查，也可直接发送并执行。
- **隧道** 从「会话」页右上角或「主机」页的更多菜单进入，宽屏下也可从侧栏进入。支持本地和远程端口转发，可设为登录时自动启动，也可仅在当前会话中使用。手动停止不会改变下次登录的启动设置。
- **远程文件** 通过 SFTP 浏览目录、上传和下载文件。可收藏常用路径，按名称、修改时间或大小排序，长按文件或目录进入多选模式。
- **远程编辑** 支持编辑不超过 2 MiB 的 UTF-8 文本，提供语法高亮、查找替换、本地草稿和冲突检测。
- **AI Agent** 接入 OpenAI 兼容模型，解释终端输出、执行命令，可配置命令确认策略。
- **备份迁移** 支持导入桌面版 `.nya` 备份，以及导入和导出 Android 加密 `.nyaa` 备份。桌面版不保证能读取 `.nyaa`。
- **个性化** 可选 Miuix 或 Material 3，支持深浅主题、动态颜色、界面缩放和终端字体设置。提供英文、简体中文和繁体中文界面。

## 开始使用

需要 **Android 12 及以上**，主应用无需 root。

1. 从 [Releases](https://github.com/nyakang/nyaterm-android/releases) 下载主应用 APK，或按下方说明自行构建。
2. 在「主机」页添加 SSH 主机或导入 `.nya` 备份。首次连接时，请通过可信渠道核对主机密钥指纹。
3. 在「会话」页找到运行中的会话，点击「文件」，或从终端右上角选择「⋮ → 浏览文件」。也可以直接在「文件」页选择已保存的主机。
4. 如需 AI 协助，在「Agent → 设置」中配置模型服务。发送消息前，确认页面显示的是目标会话。

长时间连接或传输文件时，请允许通知，并按需调整应用的电池限制。

### 应用更新

默认情况下，NyaTerm 在进入前台时向 GitHub Releases 查询最新正式版，每 24 小时最多自动检查一次。发现新版本后，**设置**图标旁会显示一个小圆点。打开 **设置 → 应用更新** 即可消除圆点、查看更新内容、手动检查或关闭自动检查。点击下载后，浏览器会打开官方 APK 链接。如果该版本没有可用的安装包，可以前往发布页面查看。

### 浏览和编辑远程文件

文件页顶部显示当前协议和连接地址。如果服务器不提供 SFTP，NyaTerm 会尝试通过 SSH Exec 访问文件。若无法获取完整的文件元数据，编辑和修改权限功能将不可用。

| 操作 | 入口 |
| --- | --- |
| 跳转或收藏目录 | 点路径栏输入路径，点右侧书签图标收藏或打开常用目录。 |
| 排序 | 点路径栏最右侧的排序图标，选择名称升序、修改时间降序或大小降序。目录始终排在文件前面。 |
| 筛选和多选 | 点顶部搜索图标按文件名筛选当前目录。长按一项开始多选，或点「⋮ → 选择可见项」选中全部筛选结果。按返回键退出多选。 |
| 上传或新建 | 点顶部 **＋**，选择上传文件、新建文件或新建文件夹。 |
| 编辑文本 | 点文件，选择「编辑文本」。编辑器工具栏提供撤销、重做、缩进、自动换行和查找替换。「另存为」和「重新加载」在工具栏的更多菜单中。 |
| 查看传输或草稿 | 点文件页右上角的 **⋮**，选择「传输任务」或「编辑器草稿」。从会话进入时，还可以选择「打开关联终端」。 |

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
