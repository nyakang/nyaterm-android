# Third-Party Notices

NyaTerm Android is licensed under the Apache License 2.0. It also depends on, bundles, or adapts code and assets from third-party projects with their own licenses.

This file is intended as an attribution summary. The upstream license text and upstream repository remain authoritative for each dependency.

## Runtime and build dependencies

| Project | Usage | Version in this repository | License | Source |
| --- | --- | --- | --- | --- |
| AndroidX / Jetpack Compose / Material 3 | Android UI, lifecycle and platform integration | See `gradle/libs.versions.toml` | Apache-2.0 | https://github.com/androidx/androidx |
| Kotlin | Language / compiler | 2.4.20 | Apache-2.0 | https://github.com/JetBrains/kotlin |
| kotlinx.coroutines | Coroutines | 1.11.0 | Apache-2.0 | https://github.com/Kotlin/kotlinx.coroutines |
| Miuix | HyperOS / MIUI-style Compose UI and blur | 0.9.4 | Apache-2.0 | https://github.com/compose-miuix-ui/miuix |
| MaterialKolor | Material dynamic color generation | 5.0.1 | MIT | https://github.com/jordond/MaterialKolor |
| mwiede/JSch | SSH transport | 2.28.7 | Revised BSD; bundled components also carry Revised BSD / ISC notices upstream | https://github.com/mwiede/jsch |
| Termux Terminal View / Terminal Emulator | Terminal emulator APIs and rendering foundation | 0.118.0 | Apache-2.0 exception for `terminal-view` and `terminal-emulator` | https://github.com/termux/termux-app |
| AndroidHiddenApiBypass | Optional predictive-back compatibility path | 6.1 | Apache-2.0 | https://github.com/LSPosed/AndroidHiddenApiBypass |
| HyperIsland ToolKit | HyperOS focus / island notification payloads in the optional bridge | 0.4.4 | Apache-2.0 | https://github.com/D4vidDf/HyperIsland-ToolKit |
| libxposed API | Optional HyperOS Bridge module API | 102.0.0 | Apache-2.0 | https://github.com/libxposed/api |

## Adapted source

The following NyaTerm source files contain adaptations of Apache-2.0 licensed upstream examples or implementations. The source files retain an attribution comment.

### AndroidLiquidGlass

Source: https://github.com/Kyant0/AndroidLiquidGlass  
License: Apache-2.0

Adapted files:

- `app/src/main/java/com/nyakang/nyaterm/ui/liquid/CombinedBackdrop.kt`
- `app/src/main/java/com/nyakang/nyaterm/ui/liquid/InnerShadow.kt`
- `app/src/main/java/com/nyakang/nyaterm/ui/liquid/Lens.kt`
- `app/src/main/java/com/nyakang/nyaterm/ui/liquid/Vibrancy.kt`

### compose-miuix-ui example code

Source: https://github.com/compose-miuix-ui/miuix  
License: Apache-2.0

Adapted file:

- `app/src/main/java/com/nyakang/nyaterm/ui/floating/FloatingBottomBar.kt`

The implementation was adapted from the project's iOS-style liquid glass navigation-bar example and then integrated into NyaTerm's navigation/state model.

## Bundled fonts

Font license texts are distributed with the application assets:

- `app/src/main/assets/licenses/jetbrains_mono_ofl.txt`
- `app/src/main/assets/licenses/nerd_fonts_license.txt`

These font files and derivative font assets remain subject to their respective SIL Open Font License and upstream notices.

## Termux native library note

The Termux `terminal-emulator` artifact includes `libtermux.so`, which implements local subprocess / PTY support for Termux's own `TerminalSession`.

NyaTerm creates remote SSH shells through JSch and directly uses the Java/Kotlin terminal-emulation APIs. It does not call the Termux JNI subprocess path. Following the Termux third-party integration guidance, NyaTerm excludes `libtermux.so` from its APK packaging.

This exclusion also avoids distributing an unused upstream native library that is not currently aligned for Android 16 KB page-size devices.

## Trademarks and brand icons

Names and logos for Android, Linux distributions, cloud providers, hardware vendors, and other third parties are used only to identify compatible or detected remote systems.

All trademarks and brand assets remain the property of their respective owners. Their presence does not imply sponsorship, endorsement, or affiliation with NyaTerm.
