# CI 与发版

## 日常验证

[Android CI](../.github/workflows/ci.yml) 在创建或更新 pull request，以及手动触发时运行。普通分支 push 不触发 CI，需要测试包时可在 Actions 页面选择任意分支手动运行。pull request 如果仅修改根目录的 Markdown 文件或 `docs/` 下的文件，则跳过 CI；文档与代码一起修改时仍运行完整检查。手动触发和 Release 调用不受文档过滤影响。

同一个分支或 PR 的旧任务会被新提交取消。标签交由独立的 Release 工作流处理。

Release 通过 `workflow_call` 复用 [ci.yml](../.github/workflows/ci.yml) 和统一的 Android 环境：JDK 21、Gradle Wrapper、Android API 37.0 / 37.2、Build Tools 37.0.0。Gradle 缓存和 Wrapper 校验由 `gradle/actions/setup-gradle` 管理，PR 仅读缓存。

检查内容：

- 发版脚本测试和版本格式校验。
- 主应用、HyperOS Bridge 的 Debug 单元测试。
- 两个模块的 Debug / Release lint 和 APK 构建，包括主应用的 R8 / 资源压缩。
- 主应用 Debug / Release APK 均不得包含未使用的 `libtermux.so`。

本地运行等价检查：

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

`-PunsignedRelease=true` 会忽略本地和环境变量中的 Release 签名信息，因此 fork PR 不需要任何签名 Secret。Release APK 只用于构建验证；可下载的 `debug-apks-<commit>` 包含两个 Debug APK，保存 7 天。测试 / lint 报告无论任务成功与否都会尝试上传，保存 14 天。CI runner 使用临时 Debug 密钥，不同运行的 Debug APK 可能无法相互覆盖安装，也不能覆盖 Release 安装。

CI 不运行需要真实 SFTP 服务、设备或 HyperOS 环境的测试；相关改动仍需按 [远程编辑器说明](remote-editor.md#verification) 和实际设备环境验证。

## 一次性配置签名

在 GitHub 仓库的 **Settings → Environments** 创建 `release` 环境；在其 Secrets 中配置下表，也可使用同名 Repository Secrets。可按团队需要给环境设置允许的标签和审核规则。

| Secret | 内容 |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | 用于正式分发的 JKS / keystore 文件的 Base64 全文 |
| `ANDROID_KEYSTORE_PASSWORD` | keystore 密码 |
| `ANDROID_KEY_ALIAS` | 签名条目 alias |
| `ANDROID_KEY_PASSWORD` | 签名条目密码 |

可使用 `base64 -w 0 key.jks`（GNU/Linux）或 `base64 < key.jks | tr -d '\n'`（macOS）生成 Base64，在 GitHub 设置页保存。不要把结果提交到仓库或构建日志。已有用户安装的版本必须继续使用原签名密钥才能正常升级；主应用和 Bridge 都使用此密钥。备份原始密钥与密码。

工作流仅在构建步骤通过环境变量读取密码，keystore 写入 runner 的临时目录并在步骤结束时删除。验证任务不接收 Secrets；只有最后的发布任务拥有 `contents: write` 权限。仓库需允许该工作流使用 `GITHUB_TOKEN` 创建 Release，无需额外 PAT。

本地仍支持根目录 `sign.properties`：

```properties
KEYSTORE_FILE=key.jks
KEYSTORE_PASSWORD=your-store-password
KEY_ALIAS=your-key-alias
KEY_PASSWORD=your-key-password
```

同名环境变量优先于文件配置。配置不完整会直接失败；完全不配置时可以构建未签名 Release。正式构建应要求签名：

```bash
./gradlew -PrequireReleaseSigning=true \
  :app:verifyReleaseApkNativeLibs :hyperos-bridge:assembleRelease
```

## 发布新版本

1. 在根目录 [gradle.properties](../gradle.properties) 更新 `nyaterm.versionName` 和 `nyaterm.versionCode`。两个模块共用版本；每次发布都必须增加 versionCode，且大于所有已分发版本。versionName 支持 `0.1.0`、`0.1.0-alpha.2`、`0.1.0-rc.1` 等格式。
2. 在 [CHANGELOG.md](../CHANGELOG.md) 添加 `## [版本号] - YYYY-MM-DD` 段落并填写内容。该段正文直接用作 Release notes。同步中英文 README 中的当前版本说明。
3. 提交并推送这些修改，在 Actions 页面为该提交所在分支手动运行 Android CI，等待通过。在同一提交上创建标签，标签必须是 `v` 加完整 versionName，例如：

   ```bash
   python3 scripts/release.py check --tag v0.1.0-alpha.2
   git tag -a v0.1.0-alpha.2 -m "NyaTerm 0.1.0-alpha.2"
   git push origin v0.1.0-alpha.2
   ```

4. [Android Release](../.github/workflows/release.yml) 会检查标签和 CHANGELOG、重跑完整验证、构建两个签名 APK，并用 `apksigner verify` 验证签名。随后按 AGP 产物元数据再次检查包名和版本，生成 SHA-256 校验和。
5. 工作流先创建草稿、上传全部附件，最后公开 Release。版本号带 `-` 时自动标记为 prerelease；稳定版本发布为正式 Release。

发布附件：

- `nyaterm-<version>.apk`
- `nyaterm-hyperos-bridge-<version>.apk`（可选安装的 LSPosed 模块）
- `SHA256SUMS`

下载到同一目录后运行 `sha256sum --check SHA256SUMS` 即可检查文件完整性。签名资产及 notes 同时保存为 Actions 的 `release-assets`，保存 30 天；主应用 R8 `mapping.txt` 单独保存为 `release-mapping-<version>`，保存 90 天。维护者应在到期前归档 mapping，以便分析该版本的混淆崩溃栈。

## 失败与重试

- 标签与版本不符、CHANGELOG 缺失、测试失败或签名 Secret 缺失时不会公开 Release。不要移动已分发版本的标签。
- 修复临时网络、权限或 Secrets 配置问题后，可以在 Actions 中重新运行失败任务。也可以针对已有标签调用 `gh workflow run release.yml --ref v0.1.0-alpha.2`；针对分支运行会被拒绝。
- 发布过程中失败可能留下草稿。重试会补传附件并继续发布草稿。已公开的 Release 会被拒绝覆盖；代码或产物需要改变时，请增加版本号和 versionCode，使用新标签。
- 所有验证及构建针对标签指向的提交运行。请只给已经审核的提交打版本标签，并保护仓库的发布标签及环境。

发布标签必须指向包含这些工作流的提交；仅合并工作流不会为旧标签自动发版。
