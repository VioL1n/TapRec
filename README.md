# TapRec

锁屏后，快速按两次**音量下键**开始录音，再按两次停止并保存。也可以直接点首页的红色按钮。录音过程中有持续通知，可随时停止。

**[下载 Android 安装包](https://github.com/VioL1n/TapRec/releases/download/v1.0.1/TapRec-1.0.1.apk)**　·　[图文使用手册](docs/USER_GUIDE.md)　·　[离线 PDF](https://github.com/VioL1n/TapRec/releases/download/v1.0.1/TapRec-1.0.1-Guide.pdf)　·　[发布说明与校验文件](https://github.com/VioL1n/TapRec/releases/tag/v1.0.1)

<p>
  <img src="docs/images/home.png" width="285" alt="浅色首页，普通模式、录音列表与开始录音按钮">
  &nbsp;
  <img src="docs/images/recording.png" width="285" alt="深色首页，增强模式已连接、计时器、波形与停止按钮">
</p>

<sub>界面由 TapRec 1.0.1 的 Android 视图渲染，列表和波形使用模拟数据。</sub>

## 安装前先看

**从 1.0 升级**　先停止并保存正在进行的录音，直接安装 `TapRec-1.0.1.apk`。包名和签名保持不变，无需卸载。更新后，原有录音和设置会保留。若增强连接中断，请打开无线调试，在「设置 → 增强模式」里点「重新激活」。

**从 0.4 或测试版迁移**　这些应用与 TapRec 的数据相互独立。请先在旧版中导出重要录音，停用旧版的增强模式、双击快捷键和无障碍服务，再为 TapRec 授权。需要增强模式时请重新配对。

## 选择录音方式

| 使用场景 | 需要设置什么 | 怎么判断已就绪 |
| --- | --- | --- |
| 首页手动录音 | Android 10 及以上，允许麦克风和录音通知 | 首页显示「开始录音」 |
| 普通模式，默认 | 启用双击快捷键和系统无障碍服务，**打开息屏常显并设为始终显示** | 锁屏后常显时钟仍在，按键能由系统转发 |
| 增强模式，完全熄屏 | 在兼容的 Android 11 及以上设备上，额外开启**开发者选项 → 无线调试**，在本机配对 | 首页显示「增强模式 · 已连接」，可关闭无线调试 |

增强模式内置在应用中，无需电脑、Root 或单独安装 Shizuku。首次配对及重启后重新激活需要无线调试。若增强未连接，双击会退回依赖常显的普通模式。**只在自己信任的 Wi-Fi 上配对，不要分享配对码。**

## 第一次使用

1. 允许麦克风和通知。手动录几秒，点方块停止，播放试听。
2. 点右上角齿轮，开启「启用双击快捷键」，再点「系统无障碍服务」，允许「TapRec」。
3. 普通模式请设置息屏常显。若希望时钟消失后仍能双击，按[增强模式配对步骤](docs/USER_GUIDE.md#enhanced)完成本机激活。
4. 锁屏后快速短按两次音量下键，说几句话，约 5 秒后再双击。若没有停止反馈，请立即查看录音通知，点「停止并保存」。解锁后试听新文件。

普通模式受系统按键分发影响。增强模式仅支持可由系统调试服务读取独立音量下键的兼容 64 位设备。1.0 曾在一台 Redmi K100 Pro 上验证过完全熄屏双击，关闭无线调试后能启停录音并试听有声。1.0.1 沿用相同的按键和录音逻辑。兼容性请以当前手机实测为准。

## 文件与隐私

录音以 M4A（AAC）保存在应用私有目录。点击录音右侧「… → 导出录音」可分享单个文件。删除、清除数据或卸载前请先导出。应用没有云同步或录音上传功能。无障碍服务只申请按键过滤，不读取屏幕内容。增强模式涉及较高的 ADB 权限，使用前请阅读[权限、依赖及撤销方法](docs/USER_GUIDE.md#privacy)。请只录制有权录制的内容。

## 开发与验证

推荐使用 JDK 21、Gradle 8.13、Android SDK 36 和 Build Tools 36.0.0，配置 `JAVA_HOME` 和 `ANDROID_HOME`。应用以 Java 17 编译，Android 16 的 Robolectric 测试需要 JDK 21 或更高版本。首次构建需访问 Google Maven、Maven Central 和 JitPack。

```sh
gradle :app:assembleRelease :app:lintRelease :app:testReleaseUnitTest
```

未签名的 APK 位于 `app/build/outputs/apk/release/app-release-unsigned.apk`，请用自己的密钥和 `apksigner` 签名。正式版的签名私钥不随仓库分发。没有 Gradle 时，可用 JDK 17、Python 3 和上述 SDK 运行 `python tools/build_local.py` 构建独立的本地开发包。脚本校验依赖的 SHA-256，开发包使用独立包名和本地测试签名。

- [构建与回归检查](docs/BUILD.md)介绍本地测试、签名验证和真机验收步骤。
- [第三方许可](third_party/README.md)列出本机无线调试依赖。许可文本也随 APK 分发。
