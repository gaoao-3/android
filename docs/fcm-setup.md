# Firebase Cloud Messaging (FCM) Setup Guide

Kettu for Android supports end-to-end encrypted offline push notifications over Firebase Cloud Messaging (FCM).
FCM acts strictly as a blind transport for Kettu v1 `sealed` data envelopes (`X25519 + HKDF-SHA256 + AES-256-GCM + Ed25519`), decrypted and verified locally inside `KettuFirebaseMessagingService` using the device Noise private key and paired hosts' cached Ed25519 signing keys (`push_hosts.json`).

## Optional Build Design (Zero Secrets in Git)

- The Gradle build applies `com.google.gms.google-services` **only when `app/google-services.json` exists locally**.
- `google-services.json`, `app/google-services.json`, and `*firebase-adminsdk*.json` are gitignored and must **never** be committed.
- Builds without `app/google-services.json` compile cleanly with `BuildConfig.FCM_CONFIGURED = false` and fall back gracefully to live WebSocket + optional keep-alive notifications.

## Step 1: Create a Firebase Project & Download `google-services.json`

1. Open [Firebase Console](https://console.firebase.google.com/) and create (or select) a project.
2. Click **Add app → Android**.
3. Enter the exact Android package name:
   - **Package name**: `sh.kettu.android`
   - (Optional) App nickname: `Kettu Android`
4. Download **`google-services.json`** and place it at:
   ```text
   app/google-services.json
   ```
5. Rebuild and install the APK:
   ```bash
   ./tools/gradlew-reclaim.sh :app:assembleDebug
   # or release:
   ./tools/gradlew-reclaim.sh :app:assembleRelease
   ```
   Gradle will automatically detect `app/google-services.json`, apply the `google-services` plugin, and set `BuildConfig.FCM_CONFIGURED = true`.

## Step 2: Verify FCM Token & Host Key Cache on Device

1. Open Kettu Android and go to **You → Notifications → Remote push (FCM)**.
2. Confirm **FCM push channel** shows **Ready** (green dot) and your paired computer shows **Ed25519 signing key cached** (connect to the computer once so `notifications.get` caches its Ed25519 signing key in `push_hosts.json`).
3. Tap **Copy FCM token** and **Copy device push key** (X25519 base64url public key).

## Step 3: Generate a Firebase Service Account Key (for CLI Testing / Sender)

1. In Firebase Console, open **Project Settings → Service accounts**.
2. Click **Generate new private key** to download `<project>-firebase-adminsdk-*.json`.
3. Keep this file **outside** the repository (or anywhere matching `*firebase-adminsdk*.json`, which is gitignored).

## Step 4: Send a Real End-to-End Encrypted Push from CLI

First verify cryptographic compatibility with `:kettu-kit` vectors:
```bash
node tools/fcm/send-test-push.mjs --self-test
```

Then force-stop / swipe away Kettu Android on your phone and send a real high-priority encrypted push signed by your local Kettu host (`~/.local/share/kettu/remote/relay-key.json`):
```bash
https_proxy=http://127.0.0.1:7890 \
node tools/fcm/send-test-push.mjs \
  --service-account /path/to/firebase-adminsdk.json \
  --token "<FCM token>" \
  --device-key "<Device push key>" \
  --kind permission \
  --title "Approve test command" \
  --body "Claude Code wants to run ./gradlew test" \
  --session-id "test-session-1"
```

To verify remote `withdraw` cancellation of that exact notification:
```bash
https_proxy=http://127.0.0.1:7890 \
node tools/fcm/send-test-push.mjs \
  --service-account /path/to/firebase-adminsdk.json \
  --token "<FCM token>" \
  --device-key "<Device push key>" \
  --kind withdraw \
  --session-id "test-session-1"
```

## Headless Daemon Integration (Auto-Synced)

- When Kettu Android connects to a computer, `FcmPushController` registers `PushTarget.fcm(token)` via `notifications.set`.
- If the computer runs an official Kettu host that only parses `apns` targets today, Android gracefully falls back to read-only `notifications.get` so the host's Ed25519 signing key is still cached in `push_hosts.json`, and displays **Host update needed** in Settings diagnostics.
- For **headless Kettu daemon** hosts (`versions/<ver>/daemon/remote-host.cjs`), you can install the auto-synced FCM-enabled standalone `remote-host.cjs` in one command (with automatic backup and zero interruption to running agent sessions):
  ```bash
  # Linux / macOS (with automatic re-patch watcher on Kettu upgrades)
  curl -fsSL https://github.com/gaoao-3/Kettu/releases/download/fcm-daemon-latest/install-fcm-daemon.sh | bash -s -- --install-watcher
  ```
  ```powershell
  # Windows (PowerShell)
  irm https://github.com/gaoao-3/Kettu/releases/download/fcm-daemon-latest/install-fcm-daemon.ps1 | iex
  ```
- To host your own zero-knowledge FCM push gateway, see [`tools/fcm-gateway/README.md`](../tools/fcm-gateway/README.md) and point your daemon to it via `KETTU_FCM_PUSH_URL`.
