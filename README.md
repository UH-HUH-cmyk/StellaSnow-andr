# Stella Snow（Android / MIUI ）
#介绍
这是一个在安卓系统下的**锁屏**和**主屏**上飘落雪花或自定义图片的 LSPosed 模块
设计参照 iOS 越狱插件 Stella，但代码和雪花图形为 Android 原生重写。
没有什么实际作用，就是好看好玩，以前苹果越狱时感觉这插件很好玩，但是安卓一直没有此类模块，所以做了此项目
本项目由AI制作

## 功能

- 锁屏、主屏独立开关；主屏雪花在图标前。
- 内置雪花，或最多 8 张自定义图片（PNG/WebP/JPEG，自动缩放到 512px）。
- 可调：大小、速度、密度、风向、透明度、旋转、摆动、30/60fps。
- 设置热更新：改图片/参数后不需要重启。
- 全屏预览：不装 LSPosed 也能看效果。
- 锁屏测试层：红色半透明层，用来确认 MIUI 的注入通道。
- 安全默认：总开关默认关闭；panic 文件可让模块完全跳过。

## 适用环境

- Android,但是各大厂商的ROM经过魔改，目前仅适配了MIUI系统（开发目标）。
- Kitsune Mask（或 Magisk）+ LSPosed（经典 Xposed API 82）。
- 桌面：`com.miui.home`。
- 作用域：`com.android.systemui` + `com.miui.home`。

其他 AOSP/MIUI 版本未验证；类名不匹配时请抓 logcat。


```

安装后：

1. 打开 LSPosed，启用 **Stella Snow**。
2. 作用域勾选 **系统界面**（`com.android.systemui`）和 **MIUI 桌面**（`com.miui.home`）。
3. 重启手机（或重启 SystemUI）。
4. 打开 **Stella Snow**，先点“全屏预览”确认渲染正常。
5. 开启“锁屏测试层”，锁屏看是否出现红色测试层；确认后关闭测试层，再开启总开关和雪花。

## 构建

### Android Studio（推荐）

- JDK 17，Android SDK Platform 33、Build-Tools 33.0.2。
- 直接用 Android Studio 打开本目录，等待 Gradle 同步，运行 `assembleDebug`。
- 本项目位于含中文的路径时，`gradle.properties` 已加入 `android.overridePathCheck=true`；已在本机验证可构建。更稳妥仍建议放到纯 ASCII 路径。
- 命令行：

```bash
chmod +x gradlew   # Termux / Linux 下需要
./gradlew assembleDebug
```

输出：`app/build/outputs/apk/debug/app-debug.apk`。

`gradle/wrapper/gradle-wrapper.properties` 默认使用腾讯云 Gradle 镜像；如果打不开，可改成官方 `https://services.gradle.org/distributions/gradle-8.0.2-bin.zip`。`settings.gradle` 里优先使用阿里云 Maven 镜像，官方仓库作为回退。

### Termux（可选）

Termux 原生环境没有 x86_64 的 `aapt2`，脚本改用 Termux 的 `aapt` v1 + `d8.jar` + `apksigner.jar`。需要：

```bash
pkg install openjdk-17 aapt apksigner
```

还需要 Android SDK Platform 33 的 `android.jar`（以及 `d8.jar`/`apksigner.jar`）。设置：

```bash
export ANDROID_HOME=$HOME/android-sdk
export JAVA_HOME=$PREFIX/opt/openjdk
bash build-termux.sh
```

如果 Termux 的 `aapt` 包不可用，建议直接用 Android Studio 或预编译 APK；本项目的 Gradle 工程不依赖 Termux。Termux 下请尽量把项目放在纯 ASCII 路径（例如 `~/stella-snow`），避免中文路径引发工具链问题。

## 使用

- **总开关**：关闭时模块不创建任何 View/窗口。
- **锁屏 / 主屏**：独立控制。
- **自定义图片**：最多 8 张；不选图片时使用内置雪花。
- **测试层**：红色半透明层，一直显示到你在设置里关闭；它走和雪花相同的注入通道。
- **注入方式**：
  - `自动（推荐）`：视图注入，把 SnowView 加到 MIUI 通知面板根 View。
  - `仅视图注入`：同上，不启用悬浮窗。
  - `仅系统悬浮窗`：从 SystemUI 进程加 `TYPE_SYSTEM_ERROR` 透明窗；作为兜底，可能盖住锁屏相机/上层界面。
- 切换注入方式后建议重启 SystemUI 或重启手机。

## 恢复 / 防砖

本项目不写 boot/分区/系统 APK，**不会硬砖**；最坏情况是 SystemUI/桌面崩溃循环（软砖）。恢复顺序：

1. LSPosed 管理器停用模块 → 重启。
2. Magisk/Kitsune 安全模式：开机时按住音量下，禁用所有模块。
3. `adb`：
   ```bash
   adb shell touch /data/local/tmp/stella.disable
   adb reboot
   ```
   存在该文件时模块完全跳过。
4. `adb uninstall com.stellasnow`（不需要 root）。
5. 最后才考虑清数据。

## 调试

```bash
adb logcat -s StellaSnow
```

关键日志：

- `MIUI panel hook installed`
- `panel root via field ...`
- `lock view attached: ...`
- `overlay added: TYPE_SYSTEM_ERROR`
- `MIUI panel root not found`

如果锁屏没有效果：

1. 看 `MIUI panel hook installed` 是否出现；
2. 看 `panel root via ...` 命中了哪个字段；
3. 把“注入方式”切到“仅系统悬浮窗”，重启 SystemUI，再看测试层；
4. 仍不行就抓完整 logcat。

切换到“仅系统悬浮窗”后如果测试层可见，但雪花盖住了锁屏相机，说明该 ROM 的悬浮窗层级过高；切回“自动/视图注入”并反馈 logcat。

## 源码结构

```text
app/src/main/java/com/stellasnow/
  SettingsActivity.java        设置界面
  PreviewActivity.java         全屏预览
  config/
    SnowConfig.java            配置模型 / JSON
    ConfigStore.java           设备保护存储、图片导入
    ConfigProvider.java        只读 ContentProvider
    ConfigClient.java          被注入进程读取配置
    ConfigContract.java        authority / URI
  render/
    SnowView.java              Canvas 粒子引擎
    Particle.java              粒子数据
    BitmapLoader.java          图片解码 / 内置雪花
  xposed/
    XposedInit.java            LSPosed 入口
    HomeHook.java              com.miui.home 主屏注入
    SystemUiHook.java          SystemUI 锁屏注入 + 悬浮窗兜底
  util/Logx.java
app/src/main/assets/xposed_init
```

## 已知限制

- 仅在 MIUI 14.0.8 / Android 13 上按类名线索实现；未实机验证。`MiuiNotificationPanelViewController` 的根 View 字段可能随版本变化。
- 上滑解锁（无安全锁）依赖 View 的可见性和 `isOnShade()`；如果 MIUI 没有 `isOnShade`，锁屏下拉通知栏时雪花可能仍显示。
- 系统悬浮窗兜底可能盖住锁屏相机、电源菜单等上层界面；优先使用视图注入。
- 主屏雪花在图标前（按需求）；不做“图标后”。
- 自定义图片是静态图；GIF 只取第一帧。
- 未做锁屏通知、音乐播放器、Dock 等 Stella 扩展项。

## 许可与参考

- 本项目代码为原创实现。
- 参考了 iOS Stella 的功能设计（[yandevelop/Stella](https://github.com/yandevelop/Stella)，无 license，未复制代码/素材）。
- MIUI 14 类名线索参考了 CustoMIUIzer A13（GPL-3.0）的公开调用点，未复制其代码。
