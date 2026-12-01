# Kettu FCM Push Gateway

Zero-dependency, zero-knowledge FCM push gateway for Kettu Android.
Runs identically on an **overseas Linux VPS** (`server.mjs`, ~25 MB RAM) or **Cloudflare Workers** (`worker.mjs`).

## Security Properties

- **End-to-end encrypted**: Only relays opaque Kettu v1 `sealed` envelopes (`X25519 + AES-256-GCM + Ed25519`). The gateway never sees session titles, prompts, or commands.
- **Ed25519 signed requests**: Verifies `Kettu-Host-Key` and `Kettu-Signature` over `kettu-push-request/1\n<origin>\n<hostId>\n<body>` plus ±5 min replay protection.
- **Quota safety**: Per-IP (120/min), per-host (60/min), and per-token (20/min) rate limits, optional `ALLOWED_HOST_IDS` comma-separated host allowlist, 8 KiB body cap, and `410 unregistered` feedback (`UNREGISTERED` / `SENDER_ID_MISMATCH`) so desktop hosts drop stale devices automatically.

## Deploy on Overseas VPS (Recommended)

1. Copy `core.mjs` and `server.mjs` to `/opt/kettu-fcm-gateway/` on your VPS (Node.js 20+ required, zero `npm install`).
2. Copy your Firebase Service Account JSON to `/etc/kettu-fcm-gateway/firebase-adminsdk.json` (`chmod 600`).
3. Install the systemd unit:
   ```bash
   sudo useradd -r -s /usr/sbin/nologin kettu-push
   sudo chown -R kettu-push:kettu-push /etc/kettu-fcm-gateway
   sudo cp deploy/kettu-fcm-gateway.service /etc/systemd/system/
   # Edit PUBLIC_ORIGIN in /etc/systemd/system/kettu-fcm-gateway.service to your domain
   sudo systemctl daemon-reload
   sudo systemctl enable --now kettu-fcm-gateway
   ```
4. Add `deploy/Caddyfile.example` to `/etc/caddy/Caddyfile` and reload Caddy for automatic HTTPS.
5. Verify:
   ```bash
   curl https://push.yourdomain.com/healthz
   # {"ok":true}
   ```

## Deploy on Cloudflare Workers (Optional Alternative)

```bash
cp wrangler.toml.example wrangler.toml
wrangler secret put FIREBASE_SERVICE_ACCOUNT_JSON < /path/to/firebase-adminsdk.json
wrangler deploy
```

## Run Unit Tests Locally

```bash
node --test tools/fcm-gateway/gateway.test.mjs
```
