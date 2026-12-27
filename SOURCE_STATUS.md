# 源码与交付件校验状态

本文件记录 2026-12-27 发布时收到的文件、所做的整理及校验结果。

## 1. 安装包

| 项目 | 值 |
| --- | --- |
| Release 附件名 | `naiwa-life-2.0.25.apk` |
| 大小 | 34,551,131 bytes |
| SHA-256 | `29AD9C70FE5248BEBA0CD7149932FCDC62608902A8FD3E618D11A396199201CB` |
| 原始文件名 | `奶娃生活-2.0.25.apk`（发送时的本地副本名） |
| 包名 | `com.huc.campuslife` |
| versionName / versionCode | `2.0.25` / `225` |
| compileSdkVersion | 36 |
| 应用名资源 | 奶娃生活 |

APK 是收到的原件，**没有修改二进制或重新签名**。GitHub Releases 上的附件是原始字节；资产名改为 ASCII 以便稳定下载，应用解析附件名时只要求以 `.apk` 结尾。

## 2. 完整源码包

补发的完整 ZIP：`naiwa-life-source-2.0.25.zip`

| 项目 | 值 |
| --- | --- |
| ZIP 大小 | 7,566,581 bytes |
| ZIP SHA-256 | `619100CA27C914D76F31E77957BFE12C55C34BE81F866ECEE873CBA9DA853348` |
| ZIP 内文件数 | 575 个普通文件 |
| ZIP 内容校验 | `zipfile.testzip()` 无错误（全部 CRC 通过） |
| 其他 ZIP 检查 | 无重复路径、无加密条目、无绝对路径或 `..` 路径穿越 |

与先前收到的 536,175 bytes 截断包相比：截断包中可解码的 87 个文件均存在于完整包中，且逐个 SHA-256 一致；完整包另有 488 个文件。完整包包含 Gradle Wrapper JAR 与脚本、`app/src/main/res` 全部资源、原生/Kotlin/Python 源码、测试与依赖声明。先前仓库只有 87 个文件的快照已被完整工程取代。

仓库 `main` 分支是在收到的完整源码上加以下文说明的品牌与文档整理，不是重新构造的示例工程。Git 中以文件内容逐项验证，不应把仓库工作树文件数或字节数直接与 ZIP 的原始统计等同。

## 3. 更新逻辑核对

- 当前课表主流程的默认更新地址位于 `app/src/main/java/com/schedule/rachelding/data/local/SettingsStore.kt`：`DEFAULT_UPDATE_MANIFEST = "https://api.github.com/repos/iu77776/naiwa-life/releases/latest"`。
- `app/src/main/java/com/schedule/rachelding/data/update/UpdateChecker.kt` 读取 GitHub Release 的 `tag_name`、`name`、`body`、`html_url` 与 `assets[].browser_download_url`，选择附件名以 `.apk` 结尾的安装包；版本号比较与手动/自动检查入口位于 `app/src/main/java/com/schedule/rachelding/ui/MainViewModel.kt`。
- `gradle.properties` 中 `appVersionCode=225`、`appVersionName=2.0.25` 与 2.0.25 安装包一致。源码其余部分完整度已做文件校验；本次没有在本机重新编译或对真机复测。
- 源码的快递独立模块仍保留另一套旧更新检查：`app/src/main/java/com/aggapp/app/update/AppUpdate.kt` 指向原来的 `msq.l2.ink` 接口，`app/src/main/java/com/aggapp/app/ui/MainActivity.kt` 仍调用它。它不是主课表界面的 GitHub 更新路径，本次未修改这部分功能代码；后续发版前建议确认或统一，以免误触旧接口。
- 根目录原来的 `update.json` 是上游 Gitee 的旧版本信息，未被当前更新代码引用，已从仓库排除（原始 ZIP 中仍保留该文件）。
- 安装包是已签名成品，显示名仍为「奶娃生活」。源码和文档中的项目别名改为 `ivtiz`，不影响已签名的 APK。

## 4. 对收到的源码所作的整理

功能代码不改，仅做下列命名、文档和归档：

- `settings.gradle.kts` 的 `rootProject.name`、构建说明、隐私政策及构建产物注释中的旧项目名统一为 `ivtiz` / 奶娃生活；根目录 `README.md` 更新为当前项目说明与历史开发笔记。
- 收到的上游 `README.md`、`PROMO.md` 与上游网站文件分别归档为 `docs/upstream/SchedR-README.md`、`docs/upstream/SchedR-PROMO.md` 与 `docs/upstream/site/`。原站点的 `CNAME` 一并留在归档目录内，不作为本站当前 GitHub Pages 配置；网页中的旧链接只作历史资料。
- 保留 `LICENSE`、`THIRD_PARTY_NOTICES.md`、源码上游版权声明及 MIT 归属；保留包名、Kotlin 包/类名及 `SCHEDR1:` 课表分享格式、`schedr://` 深链、User-Agent 等技术兼容标识。
- 源码包没有发现实际签名密钥文件或真实外部服务密钥；`local.properties`、`keystore.properties`、签名密钥、GitHub 登录凭据均未上传或提交。

## 5. 发布与后续核验

2.0.25 正式 Release：<https://github.com/iu77776/naiwa-life/releases/tag/v2.0.25>  
应用查询的接口：<https://api.github.com/repos/iu77776/naiwa-life/releases/latest>

发布后应保持：正式 Release（非草稿、非预发布）、`v` 前缀的数值版本标签、可公开读取且以 `.apk` 结尾的附件。2.0.24 及更早版本不自动检查更新，需要用户手动安装 2.0.25 一次。
