# UI 依赖升级方案（2026-11）

## 目标与版本

升级 Compose、Lifecycle 和 Miuix，保留 Material 3 / Miuix 两套界面、浮动底栏交互、玻璃折射和重力高光。

| 依赖 | 升级前 | 目标 |
| --- | --- | --- |
| Compose BOM | 2026.09.00 | 2026.11.01 |
| Compose UI / Foundation / Runtime（BOM 管理） | 1.12.1 | 1.13.0 |
| Material 3（BOM 管理） | 1.4.0 | 1.5.0 |
| Lifecycle | 2.11.0 | 2.11.1 |
| Miuix UI / Preference / Navigation / Blur | 0.9.4 | 0.9.5-rc01 |
| Miuix Material | 未直接声明 | 0.9.5-rc01 |
| Material 动态取色 | MaterialKolor 5.0.1 Compose 封装 | Material Color Utilities 6.0.0 + 应用内 ColorScheme 适配 |
| 主应用 Compile SDK | 37 | 37.2 |

Activity Compose 1.13.0、NavigationEvent 1.2.0 和 SplashScreen 1.2.0 保持现有声明。

Miuix 引入 Material Color Utilities 6.0.0，其中 `DynamicScheme` 已从 `scheme` 包移到 `dynamiccolor` 包。MaterialKolor 5.0.1 的预编译 Compose 封装仍依赖旧包，会在启动时触发 `NoClassDefFoundError`。因此移除旧封装，直接使用 Utilities 6.0.0 生成颜色并映射到 Material 3 `ColorScheme`，保留原有 9 种调色板名称、SPEC_2021 / SPEC_2025 设置和 AMOLED 黑底白字。

Compose 的 AAR 要求 Compile SDK 至少 37.1，Miuix 要求 37.2，因此主应用及 CI 安装配置同步到 37.2。minSdk 31、targetSdk 37 保持不变；HyperOS Bridge 继续使用 Compile SDK 37。

Miuix 目标是候选版。其 Compose Multiplatform 1.13.0 API 要求与本次 AndroidX Compose 1.13.0 升级配套处理。

## 实施步骤

1. 更新版本目录，显式添加使用到的 `miuix-material-android` 依赖。
2. 将底栏 `Highlight` / `BloomStroke` 迁移到 `EdgeStroke`，在 `onDrawFront` 中绘制；参照上游示例，以两个方向相反的轴向光源保持原有重力高光效果。
3. 迁移传感器和 RuntimeShader 包引用；将组合背景与折射效果的采样倍率适配为 `Float`，保留小数倍率。
4. 以 RuntimeShader 支持情况控制模糊背景；仅在模糊启用时创建交互高光的 RuntimeShader。Android 12 / 12L 使用实色回退，Android 13 及以上启用新版模糊管线。
5. 将动态取色迁移到 Utilities 6.0.0；以实际取色入口覆盖全部调色板 × 两种规范 × 明暗主题，检查对比度、种子色变化和 AMOLED 行为。更新第三方依赖说明。
6. 为 Material 主题设置页补齐不透明背景，避免新版导航保留的上一页透出。
7. 执行单元测试、lint、Debug APK 构建及原生库打包检查；在已连接设备上检查两种 UI 风格、浮动底栏、模糊开关、弹窗和导航。

## 验收与回退

- 自动检查：`:app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:verifyDebugApkNativeLibs`。
- 设备检查：启动无崩溃；Material 3 / Miuix 页面和主题切换正常；浮动底栏可点击、拖动；模糊关闭时实色表面仍可见；弹窗可打开和关闭。
- Android 12 / 12L 降级与重力高光的实际观感，需要对应设备实测；构建通过不等于视觉回归全部通过。
- 如候选版出现问题，回退 Miuix 版本、material 依赖和对应 API 迁移代码；Compose / Lifecycle 可单独评估保留。不要仅降 Miuix 版本而保留新版 API 调用。

## 上游依据

- [Compose BOM 2026.11.01](https://dl.google.com/dl/android/maven2/androidx/compose/compose-bom/2026.11.01/compose-bom-2026.11.01.pom)
- [Miuix 0.9.5-beta01 迁移说明](https://github.com/compose-miuix-ui/miuix/releases/tag/v0.9.5-beta01)
- [Miuix 0.9.5-beta02 Compose 要求](https://github.com/compose-miuix-ui/miuix/releases/tag/v0.9.5-beta02)
- [Miuix 0.9.5-rc01](https://github.com/compose-miuix-ui/miuix/releases/tag/v0.9.5-rc01)
- [新版液态玻璃底栏示例](https://github.com/compose-miuix-ui/miuix/blob/v0.9.5-rc01/example/shared/src/commonMain/kotlin/component/liquid/LiquidGlassNavigationBar.kt)

## 验证记录

2026-11-27 完成：

- 主应用：56 项单元测试，55 项通过，1 项可选本地备份测试因未提供环境变量跳过；无失败。
- HyperOS Bridge：3 项单元测试通过。
- 新增 `DynamicColorsTest`：覆盖 36 种调色板 / 规范 / 明暗组合的实际取色调用及文字对比度，另验证种子色变化与 AMOLED 黑底白字。
- 主应用及 Bridge 的 `lintDebug`、`assembleDebug` 通过，lint 无 error，仍有弃用、资源及 KTX 建议等 warning；主应用 `verifyDebugApkNativeLibs` 通过。
- 最终运行时依赖解析为 Compose UI 1.13.0、Material 3 1.5.0、Lifecycle 2.11.1、Miuix 0.9.5-rc01、Material Color Utilities 6.0.0；旧 `material-kolor` Compose 封装与 `miuix-shader` 不再进入依赖图。
- Android 15 / API 35 设备验证：应用启动、Miuix / Material 切换、明暗主题、Monet、AMOLED、玻璃底栏点击和拖动、关闭模糊后的实色底栏、风格选择弹窗和返回操作正常。Material 主题页背景修复已安装复测。
- 修复取色兼容问题后的设备回归期间，AndroidRuntime 日志未出现新的 fatal exception。验证结束恢复 Miuix、跟随系统、Monet / 模糊 / 悬浮底栏 / 液态玻璃关闭的原始设置。
- 产物：`app/build/outputs/apk/debug/app-debug.apk`，已安装到测试设备。

验证边界：未在 Android 12 / 12L 实机验证降级，也未进行实体倾斜时的重力高光观感或帧率测试。Miuix 仍为候选版，后续正式版应按同样检查流程升级。
