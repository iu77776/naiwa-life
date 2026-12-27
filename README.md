# ivtiz（奶娃生活）

面向哈尔滨商业大学的 Android 校园助手：课表、成绩、学习与校园生活服务集中在同一个 App。

- 项目品牌：**ivtiz**
- 手机桌面显示的应用名：**奶娃生活**（2.0.25 安装包原件的应用名，未修改签名 APK）
- 当前版本：**2.0.25**（`versionCode` 225）
- 应用包名：`com.huc.campuslife`
- 系统要求：Android 8.0+，arm64-v8a

## 下载与更新

请到 [GitHub Releases](https://github.com/iu77776/naiwa-life/releases) 下载 APK。

2.0.25 安装包内置的更新检查地址是：

```
https://api.github.com/repos/iu77776/naiwa-life/releases/latest
```

2.0.24 及更早版本被固定为不检查更新，因此旧版用户需要先手动安装一次 2.0.25。之后发布新版本时，把新 APK 上传到 GitHub Release，App 即可从 Releases 检查更新。

> [!IMPORTANT]
> 本次收到的源码 ZIP 上传时已被截断，目前仓库收录的是能通过 CRC 校验的 87 个文件，**不是可独立构建的完整工程**。详见 [SOURCE_STATUS.md](SOURCE_STATUS.md)。

## 维护者发版

1. 在 `gradle.properties` 中提高 `appVersionCode` 并修改 `appVersionName`。
2. 使用正式的 release 签名构建 APK；签名密钥和密码不进入仓库。
3. 在 GitHub 仓库新建 Release：
   - Tag：`v2.0.25`（后续版本用 `vX.Y.Z`）
   - 标题：`奶娃生活 2.0.25`
   - 附件：新的 APK 文件（文件名以 `.apk` 结尾）
   - 直接发布，不要保存为草稿或预发布，否则 `/releases/latest` 不会把它当作最新正式版。

## 文档

- [开发与改造说明](README-HRBCU.md)
- [源码与交付件校验状态](SOURCE_STATUS.md)
- [构建说明](BUILD.md)
- [隐私政策](PRIVACY.md)
- [安全策略](SECURITY.md)
- [贡献指南](CONTRIBUTING.md)
- [第三方开源许可](THIRD_PARTY_NOTICES.md) · [LICENSE](LICENSE)

## 开源许可

本项目基于 [SchedR](https://github.com/Alansmaolt/SchedR)（MIT）及其包含的 Youwu 开源代码（MIT）改造。原始版权、许可文本与第三方声明保留在 `LICENSE`、`THIRD_PARTY_NOTICES.md` 和应用资源说明中。原上游项目的文档副本放在 [docs/upstream](docs/upstream/README.md)，仅供溯源，不是当前 ivtiz 版本的使用说明。
