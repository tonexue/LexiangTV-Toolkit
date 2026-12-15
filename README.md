# 乐享电视管家（Lexiang TV Toolkit）

面向 Android TV / 电视盒子的电脑端管理工具。通过 Wi-Fi ADB 连接电视，完成应用安装卸载、桌面守护、默认桌面设置、开机直达、无障碍设置入口和系统诊断。

当前版本：**1.4.9**（`lexiang-tool/app/build.gradle.kts`）。

## 界面说明书

[图文界面说明书](docs/界面说明书.md)：含首页、在线桌面库、清理、推送、应用管理、使用指南、GitHub 应用搜索等真实界面截图与操作说明。

## 功能

- Wi-Fi ADB 连接与握手恢复，兼容老电视的 `connect() must be called first` 问题。
- 推送并安装 APK：3500 字节分片、base64 / busybox / toybox / printf 多级回退、MD5 校验，适配 Android 4.4 等老固件。
- 读取电视已安装应用的真实名称和图标，支持按包名管理。
- 桌面守护：可任选第三方桌面作为守护目标；低版本系统只重申默认桌面，不抢前台。
- 无障碍设置入口：标准 Action → TV Settings → 小米组件 → 普通设置页多级回退。
- 开机直达：写入 TCL / 海信等品牌私有开机属性，并提供诊断与一键还原。
- 系统诊断：内存、存储、桌面、候选活动与开机项检测，兼容旧系统命令输出。
- 在线更新：首页自动检查本仓库最新 Release，下载 APK 后直接安装升级。
- 在线桌面库：二级页面收录 GenTV、Quiet TV、Free My TV、Clean Your TV，带缩略图、简介与安装入口。
- 中文遥控输入：支持中文关键词，可一键同步到电视搜索框；兼容电视剪贴板粘贴。
- GitHub 应用搜索：搜索电视桌面与工具仓库，检查结果是否带 APK 并直接推送安装。

## 目录

- `lexiang-tool/`：主工程，Kotlin + Jetpack Compose，Gradle 8.13 / JDK 17 / minSdk 24。
- `aerial-tv/`：内置的上游电视壁纸项目源码，保留其原始 MIT 许可证（`aerial-tv/LICENSE`）。
- `tools/`：图标处理等辅助脚本。
- `0-pack-to-zip.bat` ~ `5-build-desktop.bat`：Windows 一键环境检查、编译、连接电视、安装到手机、打包。
- `迁移说明.html`：旧版使用说明。

## 本地构建

仓库不包含 `.toolchain/`（约 7 GB 的 JDK、Android SDK、Gradle 缓存和调试签名），也不包含 `output/` 下的 APK、视频和软著材料。请自行准备：

1. JDK 17
2. Android SDK（compileSdk 36，platform-tools）
3. Gradle 8.13
4. 在 `lexiang-tool/local.properties` 中写 `sdk.dir=<你的 SDK 路径>`

如果你保留了原来的 `.toolchain/` 目录，直接在 Windows 上双击 `2-build-tool.bat` 即可编译，产物输出到 `output/LexiangTV-Tool-debug.apk`。

调试签名用于覆盖安装历史版本；正式分发建议替换为自己的发布签名。

## 使用提示

- 电视需要开启 ADB / 无线调试，并与电脑处于同一局域网。
- 首次连接需要在电视上确认 ADB 调试授权。
- 设置默认桌面或开机直达可能因厂商固件策略不同而失败；这时可使用“无障碍设置入口”手动完成，或用“还原”按钮恢复。

## 许可

`aerial-tv/` 目录沿用原项目 MIT 许可证；其余代码的许可由项目所有者另行指定。
