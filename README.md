# ApkSyncer · APK 同步器

对比两台 Android 设备上安装的应用，找出差异，再把需要的应用打包发给另一台装。

基于 [Miuix](https://github.com/compose-miuix-ui/miuix) `0.9.5-rc05` 的 Compose UI，界面走 OS4 玻璃风格。

---

## 它解决什么问题

换机、双机并用、给家人装应用的时候，最麻烦的不是"装应用"，而是搞清楚：

- 这台有、那台没有的是哪些
- 两边都有但版本不一样的又是哪些

ApkSyncer 的做法是让一台设备导出一份应用清单（JSON），传给另一台，然后在另一台上做对比。
不需要网络、不需要同一 Wi-Fi、不依赖任何服务端 —— 一份文件就够了。

## 工作流程

```
设备 A                      设备 B
  │                           │
  ├─ 导出快照 → snapshot.json ─┼─ 用互传/蓝牙发过去
  │                           │
  │                       扫描快照
  │                           │
  │                       自动对比
  │                           │
  │                    按分类筛选差异
  │                    （全部 / 本机更新 / 对方更新 / 本机独有 / 对方独有 / 忽略）
  │                           │
  │                    勾选要同步的应用
  │                           │
  │ ← 接收 APK/APKS ──── 打包并分享 ─┘
  │
安装
```

## 功能

**差异对比**
- 六个分类：全部、本机更新、对方更新、本体独有、对方独有、忽略
- 排序：应用名 / 包名 / 安装时间 / 更新时间，支持倒序，选择会记住
- 忽略规则：可按机型忽略，也可全局忽略

**导出**
- 单个应用导出为 `显示名_版本名.apk`
- 拆分应用（App Bundle 安装的）导出为 `显示名_版本名.apks`，内含 `base.apk` + 真实 split 分片
- 多个应用一起导出时，外层打成一个 zip 容器，每个应用一个文件
- 采用 STORED 不压缩：APK 本身已是压缩格式，再压收益极低却很耗时

**其他**
- 设备名优先读取 `ro.product.marketname`（如「Xiaomi 15 Pro」），而不是 `Build.MODEL` 的内部代号
- 玻璃材质的顶栏、筛选栏、悬浮按钮
- root 环境下可静默安装

## 环境要求

| 项 | 要求 |
|---|---|
| Android | 16（API 36）及以上 |
| 权限 | 「所有应用列表」访问权限（`QUERY_ALL_PACKAGES`） |
| root | 可选。有 root 才能读 MiShare 目录里的清单、以及静默安装 |

## 安装

从 [Releases](../../releases) 下载最新的 `ApkSyncer_x.y.apk` 直接安装。

发布包使用固定的发布密钥签名（v2 + v3），可直接覆盖升级同签名的旧版本。

## 构建

本仓库的 CI 负责所有构建，本地不需要装 Android SDK。

```bash
# 调试包（可直接装，带 .debug 后缀）
./gradlew assembleDebug

# 发布包（需要签名配置，见下）
./gradlew assembleRelease
```

### 签名

密钥文件**不在仓库里**。CI 通过 GitHub Secrets 注入：

| Secret | 内容 |
|---|---|
| `SIGNING_KEY_STORE_BASE64` | 密钥库文件的 base64 |
| `SIGNING_KEY_STORE_PASSWORD` | 密钥库口令 |
| `SIGNING_KEY_ALIAS` | 密钥别名 |
| `SIGNING_KEY_PASSWORD` | 密钥口令 |

构建时脚本把 base64 解码到 `build/signing/release.jks`，只存在于当次构建的工作区。

本地构建 release 时，在仓库根目录放一个 `keystore.properties`（不会提交）：

```properties
storeFile=/绝对路径/your.jks
storePassword=xxx
keyAlias=xxx
keyPassword=xxx
```

没有这两者时，`assembleRelease` 仍能跑通，但产物未签名、装不上。

### 发布

打 tag 即触发发布流程：

```bash
git tag v4.0
git push origin v4.0
```

`.github/workflows/release.yml` 会构建签名 APK、用 `apksigner` 校验签名、创建 GitHub Release 并附上产物。

## 目录结构

```
app/src/main/kotlin/com/apk/syncer/
├── MainActivity.kt          入口与主界面
├── SyncViewModel.kt         状态与业务编排
├── data/
│   ├── AppScanner.kt        扫描本机应用（含 split 分片真实名）
│   ├── AppManifest.kt       清单结构与序列化
│   ├── ManifestDiff.kt      差异计算、过滤、排序
│   ├── ManifestFile.kt      清单文件读写与分享
│   └── IgnoreStore.kt       忽略规则持久化
├── sync/
│   ├── ApkPacker.kt         打包 APK / APKS
│   └── RootFileOps.kt       root 文件操作与静默安装
├── ui/                      卡片与筛选栏组件
└── util/                    模糊效果、图标缓存、Toast
```

## 已知问题

- 应用列表页中，头部（快照卡 + 筛选栏）完全滑出屏幕后，顶栏渐进模糊带的下边缘没有内容可采样，会出现「模糊还在但图像消失」。正在修。

## 许可证

[Apache License 2.0](LICENSE) © 2026 BaSO4X

第三方依赖的版权与许可证声明见 [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md)。
本项目全部依赖（Miuix、AndroidX、Kotlin、Coroutines、Compose）均为 Apache-2.0。
