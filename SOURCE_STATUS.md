# 源码与交付件校验状态

本文件记录 2026-12-27 发布时收到的文件及仓库处理方式，避免把不完整源码或过期配置误当成 2.0.25 的完整工程。

## 1. 已校验的安装包

| 项目 | 值 |
| --- | --- |
| 文件名 | `奶娃生活-2.0.25.apk` |
| 大小 | 34,551,131 bytes |
| SHA-256 | `29AD9C70FE5248BEBA0CD7149932FCDC62608902A8FD3E618D11A396199201CB` |
| 包名 | `com.huc.campuslife` |
| versionName / versionCode | `2.0.25` / `225` |
| compileSdkVersion | 36 |
| 应用名资源 | 奶娃生活 |

APK 是收到的原件（发送时文件名带微信的 `.1` 后缀，已去掉后缀作为 Release 附件），**没有修改二进制或重新签名**，SHA-256 保持不变。

从 `classes.dex` 中可读到更新地址 `https://api.github.com/repos/iu77776/naiwa-life/releases/latest`，以及 `browser_download_url`、`assets`、`body` 等字段名，和 App 指向 GitHub Releases 的说明一致。

## 2. 源码 ZIP 被截断

收到的源码压缩包大小 536,175 bytes，SHA-256：

```
FF4C140B19487659A1292A4C5F0DB505D76AD6B782202D87D9692F8399B89D76
```

用 ZIP 解析器检查时发现中央目录（End of Central Directory）缺失，但有 87 个完整可解码的本地文件记录；逐文件 CRC-32 校验全部通过。该 ZIP 不能作为完整的 Android Studio / Gradle 工程使用，仓库中的快照是这 87 个已恢复且校验通过的文件，未补造缺失内容。

已知缺失或未包含的内容包括：

- `app/src/main/res/` 整个资源目录（布局资源、字符串、图标、主题等）；
- Gradle Wrapper JAR（`gradle/wrapper/gradle-wrapper.jar` 及相关配置）；
- `app/src/main` 下没有进入这个压缩包的大量原生/Kotlin/Python 代码、依赖清单的其余部分、测试和资源；
- 签名密钥、`keystore.properties`、`local.properties`（按项目约定本就不应上传）。

因此当前仓库**不能仅凭这些文件重新构建 APK**。要获得可构建、可改名重新发版的源码，需要重新发送完整的 ZIP（建议通过 GitHub 网页直接上传、网盘或 Git 推送，避免再次经 IM 传输截断）或提供完整 Git 仓库。

## 3. 源码快照与 2.0.25 安装包的差异

- 快照里的 `app/src/main/java/com/aggapp/app/update/AppUpdate.kt` 仍是旧的 `https://msq.l2.ink/api/check.php` 更新接口，读取 `versionCode`、`versionName`、`apkUrl`、`changelog`；而 2.0.25 APK 的 `classes.dex` 已包含上面的 GitHub Releases 地址和 `browser_download_url` 等解析字段。说明这份不完整源码不是 2.0.25 更新逻辑的同步版本。
- 根目录原 `update.json` 是上游 Gitee `SchedR 2.1.65` 的过期信息，未被快照源码引用，容易误导，因此没有放入仓库。
- 根目录原上游说明 `README.md` 和 `PROMO.md` 已归档到 `docs/upstream/`，内容只反映上游/早期版本，不代表当前 2.0.25 全部功能。

## 4. 本次改名范围

- 仓库首页说明、项目工程名 `rootProject.name`、隐私政策、构建说明、哈商大开发说明中的项目名称统一为 **ivtiz**。
- MIT 许可要求保留的上游 SchedR / Youwu 版权声明、历史说明、链接和 `THIRD_PARTY_NOTICES` 中的归属没有删除或篡改；这些是对上游贡献的署名，不是当前应用品牌。
- 包名 `com.huc.campuslife`、Kotlin 包名、类名以及课表分享格式标识 `SCHEDR1` 等兼容性/技术标识没有改动，以免破坏安装升级、数据读取或分享交换。
- 已签名的 2.0.25 APK 未修改：直接改二进制会破坏签名，而且现有密钥与完整工程不在手边。安装包内应用显示名仍是「奶娃生活」。若要 APK 显示名或内嵌关于页也改为 ivtiz，需要完整源码、原签名密钥和重新构建后的新版本。
