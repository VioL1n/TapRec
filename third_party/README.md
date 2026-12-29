# TapRec 的第三方组件

TapRec 将以下组件用于增强模式的本机无线调试，未修改其源码。许可文件随安装包和源码一同提供。

| 组件及源代码 | 版本 | 随附说明 |
| --- | --- | --- |
| [LibADB Android](https://github.com/MuntashirAkon/libadb-android/tree/3.1.1) | 3.1.1 | 选择 Apache-2.0。含 Cameron Gutman 的 BSD-3-Clause 代码。见 Apache-2.0.txt、libadb-BSD-3-Clause.txt |
| [Conscrypt](https://github.com/google/conscrypt/tree/2.5.3) | 2.5.3 | Apache-2.0.txt、Conscrypt-NOTICE.txt。内含的 Netty 和 Apache Harmony 部分同为 Apache-2.0 |
| [Bouncy Castle Java](https://github.com/bcgit/bc-java/tree/r1rv81) | 1.81 | BouncyCastle.txt |
| [SPAKE2 Android](https://github.com/MuntashirAkon/spake2-java/tree/2.2.1) | 2.2.1 | Copyright 2021 Muntashir Al-Islam。LGPL-3.0.txt 和 GPL-3.0.txt |

项目随附完整应用源码和构建脚本。可在 app/build.gradle 中替换依赖，或在本地使用兼容的修改版库重新链接、构建和签名。对于 LGPL 组件，允许为调试修改而进行逆向工程。签名私钥不包含在项目中。
