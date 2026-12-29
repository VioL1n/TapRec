# TapRec 构建与回归检查

[返回项目](../README.md) · [使用手册](USER_GUIDE.md)

## 生产构建

从仓库根目录运行。使用 JDK 21、Gradle 8.13、Android Gradle Plugin 8.13.0、Android SDK Platform 36 和 Build Tools 36.0.0。配置 `JAVA_HOME`、`ANDROID_HOME`，并把 Gradle 的 `bin` 目录加入 `PATH`。本仓库不包含 Gradle Wrapper。

```sh
gradle :app:clean :app:assembleRelease :app:lintRelease :app:testReleaseUnitTest
```

- 产物为 `app/build/outputs/apk/release/app-release-unsigned.apk`。此文件尚未签名。
- 正式版包名为 `cn.local.quickrecorder.release`，名称为「TapRec」，版本 1.0.1，版本号 11。Android 最低 API 29，目标 API 36。普通与增强共用一个应用。
- 单元测试报告在 `app/build/reports/tests/testReleaseUnitTest/index.html`，静态检查报告在 `app/build/reports/lint-results-release.html`。首次测试会下载 Robolectric 所需的 Android 运行库。
- `gradle :app:assembleDebug` 构建开发包。若已安装其他人签名的同包名开发包，先导出其录音，避免在安装时丢失数据。

### 本地开发包

另提供 Python 3 脚本，可用 JDK 17 或更高版本与相同的 SDK 构建开发包。运行前需要设置 `JAVA_HOME` 和 `ANDROID_HOME`。脚本首次下载依赖并核对 SHA-256，之后复用本机缓存。

```sh
python tools/build_local.py
```

输出为 `build-local/test/TapRec-1.0.1-local.apk`，包名 `cn.local.quickrecorder.release.dev`，默认使用本地生成的测试密钥。与 Gradle 调试包共用开发包名，但默认签名可能不同。不要分发开发包或把本地签名材料提交到仓库。

## 自动化回归

```sh
python tests/check.py
```

快速检查需要 JDK 17 或更高版本及 Python 3，使用标准库。覆盖短按时序、缺失抬起、取消、冷却、时钟转换、设备筛选、端口与配对码解析、本机连接、私有导出、Manifest、图标和浅深色文字对比度。

Gradle 的 Robolectric 测试覆盖 Android 10、11、15、16 的关键界面，以及 Android 15、16 上的录音服务、按键分发、权限、诊断过期、录音导出、模式切换及断线回退。模拟环境无法验证厂商休眠行为、真实麦克风输入和无线调试授权。

## 核验签名与安装包

从 [1.0.1 发布页](https://github.com/VioL1n/TapRec/releases/tag/v1.0.1)下载 APK、PDF 和 `SHA256SUMS.txt`，置于同一目录。在支持 `sha256sum` 的系统上运行 `sha256sum -c SHA256SUMS.txt`。Windows PowerShell 可用 `Get-FileHash -Algorithm SHA256 .\TapRec-1.0.1.apk` 对照清单中的 APK 摘要。

使用 Android Build Tools 检查签名和最终权限。以下命令假设 Build Tools 目录已在 `PATH` 中。

```sh
apksigner verify --verbose --print-certs TapRec-1.0.1.apk
zipalign -c -P 16 4 TapRec-1.0.1.apk
aapt2 dump badging TapRec-1.0.1.apk
aapt2 dump permissions TapRec-1.0.1.apk
```

正式版**签名证书**的 SHA-256 指纹为

```text
e749ffd0992ce6ac26049fb8dc14f499960f99c16f69a6e9b0cd6287b20f7cc4
```

证书指纹用于识别发布者签名，文件摘要用于核对当前文件的内容。自行编译时请使用自己的密钥。仓库不含正式版签名材料。

最终安装包只申请 `RECORD_AUDIO`、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MICROPHONE`、`VIBRATE`、`INTERNET` 和 `ACCESS_NETWORK_STATE`。源 Manifest 中的 `tools:node="remove"` 用于排除旧依赖可能引入的存储及电话权限。检查权限时以构建后的 APK 为准。

## 真机验收建议

| 场景 | 操作 | 预期 |
| --- | --- | --- |
| 从 1.0 升级 | 先保存一条测试录音，停止录音，直接安装新版本 | 桌面和首页为 TapRec，原录音可播放。无障碍服务状态可查看，增强断开时可重新激活 |
| 首次安装 | 不启用双击，允许麦克风和通知，手动录 5 秒 | 计时、波形、前台录音通知可见，停止后生成一个能播放的 M4A 文件 |
| 普通模式 | 关闭增强，允许系统无障碍，开启双击，息屏常显设为始终显示 | 锁屏、时钟可见时双击开始和停止。记录按键来源与屏幕状态 |
| 增强模式 | 按手册在本机配对，确认连接后关闭无线调试，断开 USB，等到完全黑屏 | 两次双击分别启动和停止，只生成一条录音，解锁试听有声 |
| 防误触 | 解锁时双击、锁屏时长按或慢按、音量上键连按 | 不应启动录音，正常音量操作可用 |
| 回退 | 在不录音时关闭增强，再次双击测试 | 普通模式恢复，完全黑屏时可能收不到键，常显时重新验证 |
| 停止与恢复 | 录音中通过通知停止，手机重启后检查激活状态 | 文件保存成功。未恢复时重新打开无线调试并点「重新激活」 |
| 数据 | 主动导出一条测试录音，再删除应用内该条记录 | 导出副本仍能播放，其他录音保持不变 |

只用自有测试设备和有权录制的测试音频。请勿把配对码、个人录音、原始系统日志或签名材料上传到问题区。
