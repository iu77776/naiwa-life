# 源码与交付件校验状态

本文件记录 2026-12-27 收到的 2.0.26 源码、安装包及上传时的校验结果。

## 1. 安装包

| 项目 | 值 |
| --- | --- |
| Release 附件名 | `naiwa-life-2.0.26.apk` |
| 大小 | 34,551,131 bytes |
| SHA-256 | `3760CC01DF790E13D57F8F5642BC8FE9947C1B26E5E7440708C3B050B58FC14E` |
| 原始接收文件名 | `奶娃生活-2.0.26.apk.1`（末尾 `.1` 是本地接收副本的文件名后缀，不是版本号） |
| 包名 | `com.huc.campuslife` |
| versionName / versionCode | `2.0.26` / `226` |
| compileSdkVersion | 36 |
| 应用名资源 | 奶娃生活 |

- APK 是收到的原件，**没有修改二进制或重新签名**。Release 附件只将下载名称整理为 ASCII 的 `naiwa-life-2.0.26.apk`；其字节和 SHA-256 与收到的原件完全一致。应用解析附件名时只要求以 `.apk` 结尾。
- ZIP 的 605 个文件条目全部通过 CRC 检查；二进制清单的包名与版本号和源码中的版本配置一致。
- APK 的 v2 签名证书（DER SHA-256）为 `D056BFA4F5244D0FE556B677149099FFA43B659AC749A0A74D93E0BA6F3F97DA`，与 2.0.25 安装包相同；按 v2 规则重算的 APK 内容摘要与签名块中记录的摘要一致。未在手机上实际覆盖安装。

## 2. 2.0.26 源码包

| 项目 | 值 |
| --- | --- |
| ZIP 文件名 | `naiwa-life-source-2.0.26.zip` |
| ZIP 大小 | 7,566,727 bytes |
| ZIP SHA-256 | `990A9501D4D48D669F6A27C72EB0E42575346EFFA560873A06719B3403359037` |
| ZIP 内文件数 | 575 个普通文件 |
| ZIP 内容校验 | `zipfile.testzip()` 无错误（全部 CRC 通过） |
| 其他 ZIP 检查 | 无重复路径、无加密条目、无绝对路径或 `..` 路径穿越 |

与收到的 2.0.25 源码 ZIP 逐文件比较，2.0.26 没有新增或删除文件，575 个文件中有 572 个字节完全相同，只有 3 个文件有变更：

- `gradle.properties`：`appVersionCode` 从 `225` 升至 `226`，`appVersionName` 从 `2.0.25` 升至 `2.0.26`。
- `app/src/main/java/com/schedule/rachelding/ui/homework/HomeworkHost.kt`：作业页保留智慧树来源入口，但暂时关闭接入并显示「暂不支持智慧树」及切换学习通的提示；学习通分支不受影响。
- `README-HRBCU.md`：新增一行说明上述智慧树作业入口的调整。

完整 ZIP 包含 Gradle Wrapper 与脚本、`app/src/main/res` 下的全部应用资源、Kotlin/Python 源码、测试和依赖文件。`gradle.properties` 中的 `2.0.26` / `226` 与 APK 的二进制清单一致，安装包的 DEX 中也包含本次新增的智慧树提示文字。本次没有在本机重新编译 APK 或对真机复测。

仓库 `main` 分支保存收到的完整工程及下述品牌与文档整理，不是重新构造的示例工程。Git 核验以文件内容与模式为准，仓库文件数与原始 ZIP 的统计口径不同（归档上游文档、排除旧的 `update.json` 及新增说明文件）。

## 3. 更新逻辑核对

- 当前课表主流程的默认更新地址位于 `app/src/main/java/com/schedule/rachelding/data/local/SettingsStore.kt`：`DEFAULT_UPDATE_MANIFEST = "https://api.github.com/repos/iu77776/naiwa-life/releases/latest"`。2.0.26 未改动这一入口。
- `app/src/main/java/com/schedule/rachelding/data/update/UpdateChecker.kt` 从最新 GitHub Release 读取 `tag_name`（去掉 `v` 前缀）、`name`、`body`、`html_url` 和 `assets[].browser_download_url`，选取第一个名称以 `.apk` 结尾的附件，并与当前 `BuildConfig.VERSION_NAME` 比较版本。`tag_name=v2.0.26` 会被识别为高于 `2.0.25`；手动或自动检查的实际触发时机由应用原有逻辑决定。
- `2.0.25` 安装包已指向本仓库的 GitHub 更新源，正式发布 2.0.26 后可在更新检查中看到新版本。`2.0.24` 及更早版本不自动检查更新，需要先手动安装 `2.0.25` 或更新的正式版。
- 本次 Release 只保留一个以 `.apk` 结尾的附件 `naiwa-life-2.0.26.apk`，并标记为正式版（非草稿、非预发布）。后续发版同样需要递增版本号并发布正式 Release，否则 `/releases/latest` 不会返回预发布版本。
- 源码的快递独立模块仍保留另一套旧更新检查：`app/src/main/java/com/aggapp/app/update/AppUpdate.kt` 指向原来的 `msq.l2.ink` 接口，`app/src/main/java/com/aggapp/app/ui/MainActivity.kt` 仍调用它。它不是主课表界面的 GitHub 更新路径，本次未修改这部分功能代码；后续发版前建议确认或统一，以免误触旧接口。
- 根目录原来的 `update.json` 是上游 Gitee 的旧版本信息，未被当前更新代码引用，沿用 2.0.25 的仓库整理方式排除（原始 ZIP 中仍保留该文件）。

## 4. 仓库中的品牌与文档整理

功能代码采用收到的 2.0.26 内容，仅沿用 2.0.25 已做的非功能品牌与文档整理并更新本次记录：

- `settings.gradle.kts` 的 `rootProject.name`、构建说明、隐私政策及构建产物注释中的旧项目名统一为 `ivtiz` / 奶娃生活；根目录 `README.md` 为当前项目说明与历史开发笔记，本次更新当前版本/更新说明并追加 2.0.26 的智慧树入口说明。
- 根目录 `README.md` 以 2.0.26 源码包中的说明为底稿，同时保留用户在 GitHub 上于本次发布前亲自提交的措辞与隐私整理（3 个 README 提交）；本次源码提交以该最新提交为父提交，不覆盖这些修改。
- 收到的上游 `README.md`、`PROMO.md` 与上游网站文件分别归档为 `docs/upstream/SchedR-README.md`、`docs/upstream/SchedR-PROMO.md` 与 `docs/upstream/site/`。原站点的 `CNAME` 一并留在归档目录内，不作为本站当前 GitHub Pages 配置；旧网页链接只作历史资料。
- 保留 `LICENSE`、`THIRD_PARTY_NOTICES.md`、源码上游版权声明及 MIT 归属；保留包名、Kotlin 包/类名及 `SCHEDR1:` 课表分享格式、`schedr://` 深链、User-Agent 等技术兼容标识。
- 源码包没有发现实际签名密钥文件或真实外部服务密钥；`local.properties`、`keystore.properties`、签名密钥、GitHub 登录凭据均未上传或提交。

## 5. 发布地址

2.0.26 正式 Release：<https://github.com/iu77776/naiwa-life/releases/tag/v2.0.26>  
应用查询的接口：<https://api.github.com/repos/iu77776/naiwa-life/releases/latest>

发布后应保持：正式 Release（非草稿、非预发布）、`v` 前缀的数值版本标签、可公开读取且以 `.apk` 结尾的附件。
