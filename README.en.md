<div align="center">

<h1>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="./assets/lockup-horizontal-dark.svg">
    <img src="./assets/lockup-horizontal.svg" alt="Kettu" width="280">
  </picture>
  <br>
  for Android · Fluid Community Fork
</h1>

<p>
  <a href="https://github.com/gaoao-3/android/releases/latest"><img src="https://img.shields.io/github/v/release/gaoao-3/android?include_prereleases&label=release&style=flat-square&labelColor=3f3f46&color=fa5615" alt="Latest release"></a>
  <a href="https://github.com/gaoao-3/android/releases"><img src="https://img.shields.io/github/downloads/gaoao-3/android/total?label=downloads&style=flat-square&labelColor=3f3f46&color=15803d" alt="Downloads"></a>
  <a href="https://github.com/KettuAI/android"><img src="https://img.shields.io/badge/upstream-KettuAI%2Fandroid-6366f1?style=flat-square&labelColor=3f3f46" alt="Upstream KettuAI/android"></a>
  <a href="#install"><img src="https://img.shields.io/badge/platform-Android%208.0%2B-2563eb?style=flat-square&labelColor=3f3f46" alt="Android 8.0+"></a>
  <a href="./docs/development.md"><img src="https://img.shields.io/badge/built%20with-Kotlin%20%7C%20Compose-0f766e?style=flat-square&labelColor=3f3f46" alt="Built with Kotlin and Jetpack Compose"></a>
  <a href="./LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-71717a?style=flat-square&labelColor=3f3f46" alt="AGPL-3.0 License"></a>
</p>

<h3>Beauty is productivity — tuned for locked 120 Hz fluidity.</h3>

<p>
  Actively maintained community fork of <a href="https://github.com/KettuAI/android"><b>KettuAI/android</b></a> — continuously synced with upstream releases while adding the <b>Aurora 120 Hz Motion Engine</b>, <b>Android 16+ Live Updates</b>, <b>Zero-Knowledge FCM Offline Push</b>, and direct fork in-app updates.
</p>

<p>
  <a href="#install"><b>Download APK</b></a> ·
  <a href="https://github.com/KettuAI/Kettu">Desktop App</a> ·
  <a href="https://github.com/KettuAI/ios">iOS App</a> ·
  <a href="https://github.com/KettuAI/harmonyos">HarmonyOS App</a> ·
  <a href="https://www.kettu.sh">Website</a> ·
  <a href="https://www.kettu.sh/docs/">Docs</a> ·
  <a href="https://github.com/KettuAI/relay">Self-Hosted Relay</a> ·
  <a href="https://kettu.sh/discord">Discord</a> ·
  <a href="https://t.me/KettuAI">Telegram</a> ·
  <a href="https://www.kettu.sh/community/">Community</a> ·
  <a href="./README.md">简体中文</a>
</p>

</div>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="./assets/mobile-dark.webp">
    <img src="./assets/mobile-light.webp" width="100%" alt="Kettu running natively on iOS and Android: multi-computer session inbox, inline code diff approval, and structured agent questions on mobile">
  </picture>
</p>

<a id="install"></a>

## Download & Install

Kettu for Android is free and open source, with built-in in-app updates. Everything on your local network or VPN works **without an account**.

| Channel             | Target & Requirements                                         | Download                                                                                                                                    |
| :------------------ | :------------------------------------------------------------ | :------------------------------------------------------------------------------------------------------------------------------------------ |
| **Fork APK (Latest)** | Android 8.0 (API 26)+ · Signed `Kettu.apk` with fork in-app updates | [**Download `Kettu.apk`**](https://github.com/gaoao-3/android/releases/latest/download/Kettu.apk) · [GitHub Releases](https://github.com/gaoao-3/android/releases/latest) |
| **Upstream Official** | Official `KettuAI/android` signed build                     | [Upstream Releases](https://github.com/KettuAI/android/releases/latest) |

> **Switching between upstream and this fork**: Because this fork uses its own signing certificate, uninstall the official `KettuAI/android` build once before installing the fork APK; subsequent fork updates upgrade seamlessly in place via **You › About › Software Update**.

### Fork Enhancements (on top of `KettuAI/android`)

- **Aurora 120 Hz Motion Engine & Frame-Budget Scheduler (`KettuMotionScheduler`)**: ColorOS 17-inspired parallel interruptible springs, hyperbolic rubber-band overscroll (`AuroraOverscroll`), 3-layer hot-standby animation buffer (`+`, Search, You) with 1-frame RenderNode pre-bake, idle VSync slice pre-warming for bottom tabs, and adaptive AI streaming patch coalescing during active scrolls and transitions.
- **Android 16+ Promoted Live Updates & ColorOS Fluid Cloud**: Unified live progress capsules, multi-agent status aggregation, and cold-start notification approval actions (**Allow once / Deny**).
- **Zero-Knowledge End-to-End Encrypted FCM Offline Push**: Sealed Kettu v1 envelope wake-up when the app is closed, cross-device `withdraw` dismissal, one-tap OEM background-wake settings (ColorOS / HyperOS / OriginOS), and self-hosted zero-dependency gateway ([`tools/fcm-gateway/`](./tools/fcm-gateway/README.md)).
- **Direct Fork Auto-Updates & Automated Upstream Sync**: SHA-256 verified in-app updates from [`gaoao-3/android` Releases](https://github.com/gaoao-3/android/releases) plus daily automated upstream sync against `KettuAI/android:main` (`upstream-main` mirror + sync PR workflow).

Requires [Kettu on your computer](https://github.com/KettuAI/Kettu/releases/latest) (macOS, Windows, Linux desktop app, or headless daemon on a server). Open **Settings › Remote access › Add device** on your computer and scan the QR code to pair.

### Companion Fork Headless Daemon & Offline FCM Push

Remote daemon update checks and one-tap upgrades in this fork point directly to [`gaoao-3/Kettu`](https://github.com/gaoao-3/Kettu/releases/latest) (full upstream-synced headless daemon bundles with zero-knowledge Android FCM push):

```sh
# Linux / macOS (Recommended) — install full fork headless daemon bundle (SHA-256 verified, preserves node-pty)
curl -fsSL https://github.com/gaoao-3/Kettu/releases/latest/download/install-fork-daemon.sh | bash

# Or lightweight remote-host.cjs hot-patch only (zero session interruption + auto-watcher)
curl -fsSL https://github.com/gaoao-3/Kettu/releases/download/fcm-daemon-latest/install-fcm-daemon.sh | bash -s -- --install-watcher
```

```powershell
# Windows (PowerShell)
irm https://github.com/gaoao-3/Kettu/releases/download/fcm-daemon-latest/install-fcm-daemon.ps1 | iex
```

> Original daemon files are backed up on first install and can be restored anytime with `--restore`. On ColorOS / HyperOS / OriginOS phones, open **You › Notifications › Background wake & battery** to allow auto-start and associated launch.

## Highlights

### Every Computer, One Inbox — Built for Quick Decisions

- **Needs-you first**: Sessions across all your computers and dev servers land in one list, with permission approvals, structured agent questions, and active runs surfaced at the top.
- **Live streaming & inline approvals**: Watch replies, tool steps, syntax-highlighted code diffs (18 languages), and native Compose GenUI cards stream in real time. Approve or deny commands, answer multi-step questions, or approve plans with one tap.
- **Desktop-grade composer**: Pick models, reasoning effort, and permission modes, track remaining context, attach photos and files, queue follow-ups, steer a running turn, or fork from any reply.

### Bots, Workflows & Full Session Workbench

- **Bots workbench**: Dedicated **Bots** tab to coordinate autonomous bots, inspect dispatched work sessions, and configure external channels such as Telegram, Feishu / Lark, and GitHub.
- **Visual workflows**: Follow multi-stage agent pipelines on a timeline or interactive flowchart canvas and step in at human review gates.
- **Panels beside the thread**: Browse project files, inspect Git diffs, open an interactive VT100 terminal, view live remote device screens, and check sub-sessions or background tasks without leaving the thread.
- **Artifacts, Routines & Usage**: Preview sandboxed interactive artifacts, manage scheduled **Routines**, and track token usage, daily costs, heatmaps, and subscription rate-limit rings on the **Usage** tab.

### Native Android Craft

- **Jetpack Compose & Material 3**: Smooth predictive back navigation, Baseline Profiles for fast cold starts, 6 selectable app icons, 7 text sizes, light and dark themes, biometric lock, and instant English / Simplified Chinese switching.
- **System integration**: Rich notifications with inline actions (including cold-start **Allow once / Deny**), Live Updates / ColorOS Fluid Cloud capsules, Jetpack Glance Home Screen widgets for sessions and plan limits, and Android Share Sheet target to send text, links, images, and files straight into a session draft.
- **Offline push (FCM)**: End-to-end encrypted Firebase Cloud Messaging wake-up when Kettu is closed, with automatic `withdraw` dismissal and one-tap OEM background-wake settings for ColorOS / HyperOS / OriginOS.

## Privacy & End-to-End Encryption

- **Local-first, zero telemetry**: Your code, sessions, files, and agent credentials stay on your own computers.
- **End-to-end encrypted transport**: Pure-Kotlin `:kettu-kit` implements Noise_IK / IKpsk1 authenticated encryption over direct TCP (LAN / VPN / Tailscale) and relay WebSockets — relays only forward ciphertext they cannot decrypt.
- **Zero-knowledge FCM push**: Push alerts travel as opaque Kettu v1 sealed envelopes decrypted locally with your device X25519 key and verified against paired hosts' Ed25519 keys — works even in Local mode without a Kettu account, and supports self-hosting the zero-dependency push gateway ([`tools/fcm-gateway/`](./tools/fcm-gateway/README.md)).
- **Optional account & self-hosted relay**: Pair directly over your own network without a Kettu account, sign in to reach your machines anywhere via Kettu's multi-region relays, or point to your own self-hosted [`KettuAI/relay`](https://github.com/KettuAI/relay) with certificate pinning.

## Development

Requires **JDK 17** (`JAVA_HOME`) and the **Android SDK** (`ANDROID_HOME`). See [docs/development.md](./docs/development.md) for module architecture, offline demo mode, shared asset generators, and release signing verification, [docs/fcm-setup.md](./docs/fcm-setup.md) for optional Firebase (`google-services.json`) builds and the [FCM push gateway](./tools/fcm-gateway/README.md), and [docs/performance.md](./docs/performance.md) for macrobenchmarks and Baseline Profiles.

```sh
# Run unit tests, debug APK build, and lint
./gradlew :kettu-kit:test :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

## Open-Source Ecosystem

| Repository                                                      | Description                                                                                    |
| :-------------------------------------------------------------- | :--------------------------------------------------------------------------------------------- |
| [**KettuAI/Kettu**](https://github.com/KettuAI/Kettu)           | Desktop workbench (macOS, Windows, Linux), headless daemon, and web client                     |
| [**KettuAI/ios**](https://github.com/KettuAI/ios)               | Native SwiftUI app for iPhone and iPad (iOS 18+)                                               |
| [**gaoao-3/android**](https://github.com/gaoao-3/android)       | Community-maintained Fluid fork of Kettu for Android (120 Hz Aurora motion, Live Updates, FCM push) — _this repository_ |
| [**KettuAI/android**](https://github.com/KettuAI/android)       | Official upstream Kotlin & Jetpack Compose app for Android (Android 8.0+)                      |
| [**KettuAI/harmonyos**](https://github.com/KettuAI/harmonyos)   | Community-driven native ArkTS & ArkUI app for HarmonyOS NEXT (API 12+)                         |
| [**KettuAI/relay**](https://github.com/KettuAI/relay)           | Lightweight Go self-hosted relay server (`kettu-relay`) for end-to-end encrypted remote access |
| [**KettuAI/plugins**](https://github.com/KettuAI/plugins)       | Official sandboxed plugins published to the Kettu Marketplace (`@kettu-labs`)                  |
| [**KettuAI/workflows**](https://github.com/KettuAI/workflows)   | Official multi-agent workflow definitions for the Kettu Marketplace                            |
| [**KettuAI/themes**](https://github.com/KettuAI/themes)         | Community and official color themes catalog                                                    |

## Community & Contributing

- **Issues & feedback**: Open an [issue on `gaoao-3/android`](https://github.com/gaoao-3/android/issues/new) for fork features or bugs, or use **Settings › Report a Problem…** inside the app.
- **Community**: Join [Discord (`kettu.sh/discord`)](https://kettu.sh/discord), the [Telegram group (`@KettuAI`)](https://t.me/KettuAI), or get the latest WeChat group QR code at [kettu.sh/community](https://www.kettu.sh/community/).
- **Security**: Report vulnerabilities privately as described in [SECURITY.md](./SECURITY.md).

## License

[AGPL-3.0](./LICENSE) (with the app store distribution and Android platform SDK exception in [LICENSE-EXCEPTION](./LICENSE-EXCEPTION)).
