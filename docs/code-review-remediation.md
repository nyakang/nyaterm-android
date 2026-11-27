# 全局代码审查与修复记录

审查基线：`a3e01cd`。范围为应用生产 Kotlin/Java 代码、持久化、SSH 会话、Agent、文件工作区及现有测试。本文记录本轮发现和修复，不表示已穷尽所有缺陷。

## 结构判断

原有 `core`、`ui`、`service` 分层可以继续使用，没有必要仅为缩短文件就增加 Gradle 模块。主要问题是生命周期和业务职责聚集：工作区 ViewModel 同时管理存储和凭据，Agent 客户端同时处理 HTTP、协议和提示词，终端 View 同时处理绘制、选择和输入。

本轮把这些职责提取为可单独测试或维护的对象：

- `core/workspace/WorkspaceRepository` 持有应用生命周期内的写入队列；ViewModel 委托操作并暴露状态。凭据和备份分别由 `WorkspaceCredentials`、`WorkspaceBackup` 管理。
- Agent 拆为传输、原生工具协议、旧协议、提示词及历史补全；UI 侧由 `AgentRunController` 管理执行流程、`AgentHistoryController` 管理历史持久化。
- 终端 View 保留布局、绘制和手势协调，输入及选择分别由 `TerminalInputController`、`TerminalSelectionController` 管理。远端系统探测从 SSH 会话中提取。
- 文件工作区把传输发起、SAF 权限、暂存和重试交给 `RemoteTransferCoordinator`，由 Application 注入服务启动回调。
- 自适应 UI、Agent 页面、文件浏览、主题预览、浮动栏光效、旧备份解析按职责分文件。导航不再承担连接成功后的业务写入。

生产源码统计口径为 `app/src/main` 下的 `.kt`、`.java`，包括注释与空行：

| 指标 | 修改前 | 修改后 |
| --- | ---: | ---: |
| 文件数 | 119 | 157 |
| 总行数 | 25,064 | 27,166 |
| 超过 500 行的文件 | 12 | 4 |
| 超过 1,000 行的文件 | 3 | 0 |
| 超过 200 字符的代码行 | 14 | 0 |

格式化和职责提取会增加总行数，不能把总行数下降作为质量目标。剩余较大的文件为 `TerminalSession.kt`（552）、`TermuxTerminalView.kt`（542）、`RemoteFilesWorkspace.kt`（511）、`FilesScreen.kt`（502）；这些文件仍需随功能演进持续关注。

## 已修复的逻辑问题

| 问题与影响 | 修复 | 主要回归验证 |
| --- | --- | --- |
| 凭据更新先删除旧 secret，新写入失败会丢失可用凭据 | 新 secret 写入成功后提交引用，最后清理旧 secret；提交失败保留两份可能被引用的 secret | `SecretReplacementTest` 的创建失败、提交失败、操作顺序和清理失败用例 |
| 多处异步保存整个主机列表，旧快照可能覆盖新操作 | 应用持有 FIFO 队列；基于最新状态写入，并将屏幕快照变更合并为字段差异 | `RepositoryQueueTest`、`HostMutationsTest` |
| BALANCED 自动执行 `ps eww -p 1`，可能把环境密钥发送给模型 | 环境输出形式需要确认；适用于 BALANCED 和 PERMISSIVE | `AgentCommandClassifierTest` |
| 删除被引用的跳板机后仍可导出，生成的备份无法导入 | 拒绝产生悬空跳板引用的删除；编码与解码采用相同引用校验 | `HostMutationsTest`、`AndroidBackupCodecTest` |
| 运行中的终端打开文件时采用已编辑的主机地址，却复用旧会话凭据 | 文件连接采用会话启动时的地址、端口、用户等连接参数 | `TerminalLaunchSpecTest` |
| 原生工具待审批时继续发送，产生缺失工具结果的对话序列 | UI 和执行控制器同时阻止发送；恢复的已结束工具调用补全结果 | `AgentRunControllerTest`、`AgentToolHistoryTest`、`AgentConversationStateTest` |
| HTTP 阻塞读取时取消协程不能及时结束请求 | OkHttp 请求与协程取消绑定，关闭连接并保留取消语义 | `AgentHttpTransportTest` 的响应头阻塞及流式正文阻塞场景 |
| 加载开始即设置完成标记，页面取消后无法重新加载 | 加载任务属于应用仓库，等待者取消不影响加载；失败允许重试 | `RepositoryQueueTest` |

## 边界与后续维护

- 写入队列保障本进程内工作区操作的顺序，不等同于跨 SharedPreferences 文件的数据库事务。磁盘提交失败时保留可能被引用的加密 secret，可能留下待清理的孤立记录。
- Agent 命令分类是保守的自动执行策略，不是通用 shell 安全沙箱；不支持的语法和敏感读取应由用户确认。
- 会话文件入口固定目标连接参数；跳板机仍由已有连接工厂根据 ID 解析，尚未为整条跳板链创建不可变快照。
- 现有 Android/Compose 弃用警告和其他 lint 警告不属于本轮全部清零范围。
- 下一轮结构调整应优先依据变更耦合和生命周期问题，而不是继续按文件行数机械拆分。

## 验证结果

- 应用单测：135 项，134 通过、1 跳过、0 失败。通过临时 OpenSSH 服务运行，6 项 SFTP 集成测试实际执行；跳过项依赖外部真实备份样本及密码。
- HyperOS bridge 单测：3 项通过。
- 真机隔离包：工作区 7 项、编辑器 3 项、进程终止草稿恢复 2 项、文件传输 6 项，全部通过。使用独立的 `com.nyakang.nyaterm.transferaudit` 包，测试后已卸载。
- 发布脚本单测 5 项通过，`scripts/release.py check` 通过，`git diff --check` 通过。
- 应用与 bridge 的 debug/release lint 和 APK 构建全部通过；应用 debug/release 原生库检查通过，release 已完成 R8 收缩。
- Lint 无 Error/Fatal；应用 debug 有 143 个 Warning、4 个 Hint，release 有 147 个 Warning、4 个 Hint；bridge 两个变体各有 14 个 Warning。检查通过不代表警告已经清零。

复现主要检查：

```bash
python3 scripts/test-file-transfers.py --all-unit --device "$DEVICE_SERIAL" --workspace
python3 scripts/test-file-transfers.py --device "$DEVICE_SERIAL" --editor --skip-unit
python3 scripts/test-file-transfers.py --device "$DEVICE_SERIAL" --skip-unit
./gradlew -PunsignedRelease=true \
  :app:lintDebug :app:lintRelease \
  :hyperos-bridge:lintDebug :hyperos-bridge:lintRelease \
  :app:verifyDebugApkNativeLibs :app:verifyReleaseApkNativeLibs \
  :hyperos-bridge:testDebugUnitTest \
  :hyperos-bridge:assembleDebug :hyperos-bridge:assembleRelease
python3 -m unittest discover -s scripts -p test_release.py
python3 scripts/release.py check
```

`test-file-transfers.py` 现在显式重新运行单测任务，避免临时 SSH 地址和凭据变化时 Gradle 误用上次的测试结果。
