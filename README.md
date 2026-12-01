<div align="center">

<h1>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="./assets/lockup-horizontal-dark.svg">
    <img src="./assets/lockup-horizontal.svg" alt="Kettu" width="280">
  </picture>
  <br>
  Android 客户端 · Fluid 社区增强版
</h1>

<p>
  <a href="https://github.com/gaoao-3/android/releases/latest"><img src="https://img.shields.io/github/v/release/gaoao-3/android?include_prereleases&label=%E7%89%88%E6%9C%AC&style=flat-square&labelColor=3f3f46&color=fa5615" alt="最新版本"></a>
  <a href="https://github.com/gaoao-3/android/releases"><img src="https://img.shields.io/github/downloads/gaoao-3/android/total?label=%E4%B8%8B%E8%BD%BD%E9%87%8F&style=flat-square&labelColor=3f3f46&color=15803d" alt="总下载量"></a>
  <a href="https://github.com/KettuAI/android"><img src="https://img.shields.io/badge/%E4%B8%8A%E6%B8%B8-KettuAI%2Fandroid-6366f1?style=flat-square&labelColor=3f3f46" alt="上游 KettuAI/android"></a>
  <a href="#安装"><img src="https://img.shields.io/badge/%E5%B9%B3%E5%8F%B0-Android%208.0%2B-2563eb?style=flat-square&labelColor=3f3f46" alt="Android 8.0+"></a>
  <a href="./docs/development.md"><img src="https://img.shields.io/badge/%E6%8A%80%E6%9C%AF%E6%A0%88-Kotlin%20%7C%20Compose-0f766e?style=flat-square&labelColor=3f3f46" alt="Kotlin 与 Jetpack Compose"></a>
  <a href="./LICENSE"><img src="https://img.shields.io/badge/%E8%AE%B8%E5%8F%AF%E8%AF%81-AGPL--3.0-71717a?style=flat-square&labelColor=3f3f46" alt="AGPL-3.0 开源许可证"></a>
</p>

<h3>颜值也是生产力 —— 专为 120Hz 满帧流畅体验持续打磨。</h3>

<p>
  基于 <a href="https://github.com/KettuAI/android"><b>KettuAI/android</b></a> 持续跟进上游维护的社区增强 Fork —— 保留全部官方特性并定期同步上游更新，额外自研 <b>极光 120Hz 非线性动效引擎与帧预算调度器</b>、<b>Android 16 实况胶囊 / ColorOS 流体云</b>、<b>端到端加密 FCM 离线推送</b> 与 <b>Fork 通道应用内在线更新</b>。
</p>

<p>
  <a href="#安装"><b>下载 APK</b></a> ·
  <a href="https://github.com/KettuAI/Kettu">桌面端</a> ·
  <a href="https://github.com/KettuAI/ios">iOS 版</a> ·
  <a href="https://github.com/KettuAI/harmonyos">鸿蒙版</a> ·
  <a href="https://www.kettu.sh/zh-CN/">官网</a> ·
  <a href="https://www.kettu.sh/zh-CN/docs/">文档</a> ·
  <a href="https://github.com/KettuAI/relay">自建中继</a> ·
  <a href="https://kettu.sh/discord">Discord</a> ·
  <a href="https://t.me/KettuAI">Telegram 群</a> ·
  <a href="https://www.kettu.sh/zh-CN/community/">交流群</a> ·
  <a href="./README.en.md">English</a>
</p>

</div>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="./assets/mobile-dark.webp">
    <img src="./assets/mobile-light.webp" width="100%" alt="原生运行在 iOS 与 Android 上的 Kettu：多电脑聚合会话收件箱、会话内代码 Diff 审批与移动端提问卡片">
  </picture>
</p>

<a id="安装"></a>

## 下载与安装

Kettu Android 版开源免费，内置应用内在线更新。局域网或 VPN 内的全部功能**无需注册账号**即可直接使用。

| 获取渠道        | 系统要求                                                  | 下载地址                                                                                                                                         |
| :-------------- | :-------------------------------------------------------- | :----------------------------------------------------------------------------------------------------------------------------------------------- |
| **本 Fork 最新版 APK** | Android 8.0（API 26）及以上 · 独立签名，支持应用内一键更新 | [**直接下载 `Kettu.apk`**](https://github.com/gaoao-3/android/releases/latest/download/Kettu.apk) · [GitHub Releases](https://github.com/gaoao-3/android/releases/latest) |
| **上游官方原版** | 官方 `KettuAI/android` 签名版本                           | [上游 Releases](https://github.com/KettuAI/android/releases/latest) |

> **从官方版切换到本 Fork**：因签名证书不同，首次安装前需卸载官方原版；之后每次本 Fork 发版均可直接在 App 内 **你 › 关于 › 软件更新** 校验 SHA-256 并覆盖安装。

### 本 Fork 增强特性（持续同步上游 `KettuAI/android`）

- **极光 120Hz 非线性动效引擎 & 帧预算调度器（`KettuMotionScheduler`）**：ColorOS 17 风格并行可打断弹簧、双曲橡皮筋越界回弹（`AuroraOverscroll`）、三层热待机动画缓冲（`+` 新建会话 / 搜索 / `你` 设置页，含空闲 1 帧 RenderNode 预烘焙）、空闲健康 VSync 切片预热底栏标签页，以及动效/滚动期间自适应合并 AI 流式吐字。
- **Android 16+ 实况更新 & ColorOS 流体云胶囊**：统一多 Agent 进度胶囊、状态聚合，支持通知栏冷启动快捷审批（**允许一次 / 拒绝**）。
- **零知识端到端加密 FCM 离线推送**：杀后台/关闭 App 仍可唤醒提醒，支持跨设备 `withdraw` 自动撤回、一加 ColorOS / 澎湃 OS / OriginOS 后台保活权限一键直达，以及零依赖自建推送网关（[`tools/fcm-gateway/`](./tools/fcm-gateway/README.md)）。
- **Fork 通道应用内更新 & 每日自动同步上游**：内置指向 [`gaoao-3/android` Releases](https://github.com/gaoao-3/android/releases) 的 SHA-256 严格验签更新通道，并通过 GitHub Actions 每日追踪 `KettuAI/android:main`（自动维护 `upstream-main` 镜像并提交同步 PR）。

需配合电脑端 [Kettu 桌面应用](https://github.com/KettuAI/Kettu/releases/latest)（macOS、Windows、Linux）或服务器无头 Daemon 使用。在电脑端打开 **设置 › 远程访问 › 添加设备**，手机扫码即可快速配对。

### 配套无头 Daemon 增强版与离线 FCM 推送

本 Fork 的远程 Daemon 检查更新与一键升级已直接对接 [`gaoao-3/Kettu`](https://github.com/gaoao-3/Kettu/releases/latest)（全量无头 Daemon 包，含端到端加密 Android FCM 离线推送，每日自动同步上游）：

```sh
# Linux / macOS（推荐）— 安装全量 Fork 无头 Daemon（自动校验 SHA-256、备份原版并保留 node-pty）
curl -fsSL https://github.com/gaoao-3/Kettu/releases/latest/download/install-fork-daemon.sh | bash

# 或仅热补丁 remote-host.cjs（不中断当前运行中的 Agent 会话，并安装升级监听）
curl -fsSL https://github.com/gaoao-3/Kettu/releases/download/fcm-daemon-latest/install-fcm-daemon.sh | bash -s -- --install-watcher
```

```powershell
# Windows (PowerShell)
irm https://github.com/gaoao-3/Kettu/releases/download/fcm-daemon-latest/install-fcm-daemon.ps1 | iex
```

> 首次部署会自动备份原版并支持 `--restore` 一键回滚。一加 ColorOS / 澎湃 OS / OriginOS 用户请在 App 内 **你 › 通知 › 后台唤醒与耗电权限** 中开启允许自启动、关联启动与完全后台行为。

## 核心体验

### 所有电脑聚合收件箱，随时拍板不卡壳

- **待你处理自动置顶**：聚合名下所有电脑与开发机的会话，等待权限审批、结构化提问和正在运行的会话自动置顶。
- **实时流式会话与内联审批**：回复、工具执行步骤、18 种语言语法高亮代码 Diff 与原生 Compose GenUI 交互卡片实时呈现；允许/拒绝命令、回答多步提问、批准计划一键完成。
- **与桌面端一致的输入托盘**：切换模型、推理强度与权限模式，查看剩余上下文，附加照片与文件，支持运行中消息排队、即时插话或从任意回复分叉（Fork）。

### Bots、工作流与完整移动端工作台

- **Bots 独立标签页**：集中管理你的 Kettu Bots，查看自动派发的工作会话，配置 Telegram、飞书 / Lark、GitHub 等外部渠道。
- **多阶段可视化工作流**：以时间线或交互式流程图实时追踪 Workflows 推进状态，在人工把关节点随时审阅放行。
- **会话旁完整面板**：无需离开对话即可浏览项目文件、查阅 Git 变更、打开交互式 VT100 终端、查看远程设备实时画面、子会话与后台任务面板。
- **Artifacts、例程与额度洞察**：手机上直接预览沙箱隔离的 Artifacts 页面与画布，管理定时运行的 **例程（Routines）**，在 **用量（Usage）** 页查看 Token 消耗、热力图与实时套餐额度圆环。

### 原生 Android 精雕体验

- **Jetpack Compose & Material 3**：支持预测性返回手势、内置 Baseline Profile 加速冷启动，提供 6 款应用图标、7 档字号调节、深浅色主题、生物识别锁及中英文即时切换。
- **系统级深度集成**：支持带通知栏快捷审批（含冷启动 **允许一次 / 拒绝**）与实时进度更新（Live Updates / ColorOS 流体云）、Jetpack Glance 桌面小组件（会话与套餐余量），以及系统分享菜单直达会话草稿。
- **端到端加密离线推送（FCM）**：后台或关闭应用时仍可通过 FCM 接收审批、任务完成与报错提醒，支持跨设备 `withdraw` 自动撤回，并内置 ColorOS / 澎湃 OS / OriginOS 后台唤醒与耗电权限快捷入口。

## 隐私与端到端加密

- **本地优先、零遥测**：你的会话、代码、文件与 Agent 凭据始终留在你自己的电脑上。
- **全程端到端加密**：纯 Kotlin 核心库 `:kettu-kit` 实现 Noise_IK / IKpsk1 认证加密，支持局域网/VPN 直连 TCP 与中继 WebSocket，中继节点只转发无法解密的密文。
- **零知识离线推送（FCM）**：推送仅透传 Kettu v1 密文信封，由手机本地 X25519 私钥解密并用配对主机的 Ed25519 公钥验签；本地模式下无需登录 Kettu 账号即可使用，支持一键部署零依赖推送网关（[`tools/fcm-gateway/`](./tools/fcm-gateway/README.md)）。
- **免账号直连与自建中继**：局域网 / Tailscale 下无需账号即可扫码直连；登录后可通过官方多区域中继跨网连接，也可接入支持证书固定的开源自建中继 [`KettuAI/relay`](https://github.com/KettuAI/relay)。

## 源码构建与开发

构建需要 **JDK 17**（`JAVA_HOME`）与 **Android SDK**（`ANDROID_HOME`）。模块架构、离线演示模式、共享资源生成与签名指纹校验见 [docs/development.md](./docs/development.md)，可选 Firebase（`google-services.json`）编译与零知识 [FCM 推送网关](./tools/fcm-gateway/README.md) 配置见 [docs/fcm-setup.md](./docs/fcm-setup.md)，性能基准与 Baseline Profile 见 [docs/performance.md](./docs/performance.md)。

```sh
# 运行单元测试、构建 Debug APK 与 Lint 检查
./gradlew :kettu-kit:test :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

## 开源生态

| 仓库                                                            | 说明                                                                 |
| :-------------------------------------------------------------- | :------------------------------------------------------------------- |
| [**KettuAI/Kettu**](https://github.com/KettuAI/Kettu)           | 桌面工作台（macOS、Windows、Linux）、服务端无头 Daemon 与 Web 客户端 |
| [**KettuAI/ios**](https://github.com/KettuAI/ios)               | 原生 SwiftUI iPhone & iPad 应用（iOS 18+）                           |
| [**gaoao-3/android**](https://github.com/gaoao-3/android)       | Kettu Android 社区增强 Fork（120Hz 极光动效调度器、实况胶囊、FCM 推送）—— _本仓库_ |
| [**KettuAI/android**](https://github.com/KettuAI/android)       | 官方上游原生 Kotlin & Jetpack Compose Android 应用（Android 8.0+）    |
| [**KettuAI/harmonyos**](https://github.com/KettuAI/harmonyos)   | 社区共建纯血鸿蒙原生 ArkTS & ArkUI 应用（HarmonyOS NEXT）            |
| [**KettuAI/relay**](https://github.com/KettuAI/relay)           | 轻量级 Go 自建中继服务（`kettu-relay`），用于端到端加密远程连接      |
| [**KettuAI/plugins**](https://github.com/KettuAI/plugins)       | 发布于 Kettu Marketplace（`@kettu-labs`）的官方沙箱插件源码          |
| [**KettuAI/workflows**](https://github.com/KettuAI/workflows)   | 发布于 Kettu Marketplace 的官方多 Agent 工作流模板                   |
| [**KettuAI/themes**](https://github.com/KettuAI/themes)         | 官方与社区配色主题库                                                 |

## 社区与参与贡献

- **问题反馈**：Fork 增强功能或 Bug 欢迎直接提交 [Issue（`gaoao-3/android`）](https://github.com/gaoao-3/android/issues/new)，或在 App 内通过「设置 › 报告问题…」发送诊断报告。
- **用户交流群**：加入 [Discord（`kettu.sh/discord`）](https://kettu.sh/discord)、[Telegram 群（`@KettuAI`）](https://t.me/KettuAI)，或访问 [kettu.sh/zh-CN/community](https://www.kettu.sh/zh-CN/community/) 获取最新微信交流群二维码。
- **安全漏洞**：请按 [SECURITY.md](./SECURITY.md) 私密上报。

## 许可证

采用 [AGPL-3.0](./LICENSE) 开源许可（含 [LICENSE-EXCEPTION](./LICENSE-EXCEPTION) 中的应用商店分发与 Android 平台 SDK 附加许可）。
