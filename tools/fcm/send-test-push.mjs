#!/usr/bin/env node
/**
 * Zero-dependency CLI utility to send real end-to-end encrypted Kettu v1 push notifications
 * over Google FCM HTTP v1 API, or run vector self-tests against push-vectors.json.
 *
 * Usage:
 *   node tools/fcm/send-test-push.mjs --self-test
 *
 *   node tools/fcm/send-test-push.mjs \
 *     --service-account ./firebase-adminsdk.json \
 *     --token "<FCM token from You -> Notifications>" \
 *     --device-key "<Device push key from You -> Notifications>" \
 *     --relay-key ~/.local/share/kettu/remote/relay-key.json \
 *     --kind permission \
 *     --title "Approve test command" \
 *     --body "Claude Code wants to run ./gradlew test" \
 *     --session-id "test-session-1"
 */
import crypto from 'node:crypto'
import fs from 'node:fs'
import http from 'node:http'
import https from 'node:https'
import os from 'node:os'
import path from 'node:path'
import tls from 'node:tls'
import { fileURLToPath } from 'node:url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const REPO_ROOT = path.resolve(__dirname, '../..')

const SEAL_VERSION = 0x01
const SEAL_CONTEXT = 'kettu-push-seal/1'
const CONTENT_CONTEXT = 'kettu-push-content/1'
const TAG_CONTEXT = 'kettu-push-tag/1'
const BASE32_ALPHABET = 'abcdefghijklmnopqrstuvwxyz234567'

// PKCS#8 / SPKI ASN.1 DER prefixes for raw 32-byte Ed25519 and X25519 keys.
const ED25519_PKCS8_PREFIX = Buffer.from('302e020100300506032b657004220420', 'hex')
const X25519_PKCS8_PREFIX = Buffer.from('302e020100300506032b656e04220420', 'hex')
const X25519_SPKI_PREFIX = Buffer.from('302a300506032b656e032100', 'hex')

function b64uEncode(buf) {
  return Buffer.from(buf).toString('base64url')
}

function b64uDecode(text) {
  return Buffer.from(text, 'base64url')
}

function base32Lower(bytes) {
  let out = ''
  let bits = 0
  let value = 0
  for (const b of bytes) {
    value = ((value << 8) | (b & 0xff)) & 0xffff
    bits += 8
    while (bits >= 5) {
      out += BASE32_ALPHABET[(value >>> (bits - 5)) & 31]
      bits -= 5
    }
  }
  if (bits > 0) {
    out += BASE32_ALPHABET[(value << (5 - bits)) & 31]
  }
  return out
}

function relayHostId(ed25519PublicKey) {
  const hash = crypto.createHash('sha256').update(ed25519PublicKey).digest()
  return base32Lower(hash.subarray(0, 16))
}

function pushTag(devicePublicKey, hostId, subject) {
  const data = Buffer.concat([
    Buffer.from(`${TAG_CONTEXT}\n`, 'utf8'),
    devicePublicKey,
    Buffer.from(`${hostId}\n${subject}`, 'utf8'),
  ])
  return b64uEncode(crypto.createHash('sha256').update(data).digest().subarray(0, 16))
}

function ed25519FromSeed(seed32) {
  if (seed32.length !== 32) throw new Error(`Ed25519 seed must be 32 bytes, got ${seed32.length}`)
  const privateKey = crypto.createPrivateKey({
    key: Buffer.concat([ED25519_PKCS8_PREFIX, seed32]),
    format: 'der',
    type: 'pkcs8',
  })
  const publicKeyObj = crypto.createPublicKey(privateKey)
  const spki = publicKeyObj.export({ format: 'der', type: 'spki' })
  const publicKey = spki.subarray(spki.length - 32)
  return { privateKey, publicKey }
}

function x25519FromRawPrivate(rawPriv32) {
  if (rawPriv32.length !== 32) throw new Error(`X25519 private key must be 32 bytes, got ${rawPriv32.length}`)
  const privateKey = crypto.createPrivateKey({
    key: Buffer.concat([X25519_PKCS8_PREFIX, rawPriv32]),
    format: 'der',
    type: 'pkcs8',
  })
  const publicKeyObj = crypto.createPublicKey(privateKey)
  const spki = publicKeyObj.export({ format: 'der', type: 'spki' })
  const publicKey = spki.subarray(spki.length - 32)
  return { privateKey, publicKey }
}

function x25519PublicFromRaw(rawPub32) {
  if (rawPub32.length !== 32) throw new Error(`X25519 public key must be 32 bytes, got ${rawPub32.length}`)
  return crypto.createPublicKey({
    key: Buffer.concat([X25519_SPKI_PREFIX, rawPub32]),
    format: 'der',
    type: 'spki',
  })
}

function sealEnvelope(bodyBytes, devicePublicKeyRaw, hostSeed32, ephemeralPrivateRaw = null) {
  const { privateKey: hostPriv } = ed25519FromSeed(hostSeed32)
  const eph = ephemeralPrivateRaw
    ? x25519FromRawPrivate(ephemeralPrivateRaw)
    : (() => {
        const pair = crypto.generateKeyPairSync('x25519')
        const spki = pair.publicKey.export({ format: 'der', type: 'spki' })
        return { privateKey: pair.privateKey, publicKey: spki.subarray(spki.length - 32) }
      })()

  const signedText = Buffer.concat([
    Buffer.from(`${CONTENT_CONTEXT}\n`, 'utf8'),
    devicePublicKeyRaw,
    eph.publicKey,
    bodyBytes,
  ])
  const signature = crypto.sign(null, signedText, hostPriv)

  const shared = crypto.diffieHellman({
    privateKey: eph.privateKey,
    publicKey: x25519PublicFromRaw(devicePublicKeyRaw),
  })
  const okm = Buffer.from(
    crypto.hkdfSync(
      'sha256',
      shared,
      Buffer.concat([eph.publicKey, devicePublicKeyRaw]),
      Buffer.from(SEAL_CONTEXT, 'utf8'),
      44,
    ),
  )
  const key = okm.subarray(0, 32)
  const nonce = okm.subarray(32, 44)
  const header = Buffer.concat([Buffer.from([SEAL_VERSION]), eph.publicKey])

  const cipher = crypto.createCipheriv('aes-256-gcm', key, nonce)
  cipher.setAAD(header)
  const ct = Buffer.concat([cipher.update(Buffer.concat([signature, bodyBytes])), cipher.final()])
  const authTag = cipher.getAuthTag()
  return Buffer.concat([header, ct, authTag])
}

/** Performs an HTTPS POST request, honoring HTTPS_PROXY / https_proxy when configured. */
async function postJsonOrForm(targetUrl, headers, bodyStr) {
  const url = new URL(targetUrl)
  const proxyEnv = process.env.HTTPS_PROXY || process.env.https_proxy || process.env.ALL_PROXY || process.env.all_proxy
  if (!proxyEnv) {
    const res = await fetch(targetUrl, { method: 'POST', headers, body: bodyStr })
    const text = await res.text()
    return { status: res.status, text }
  }

  const proxyUrl = new URL(proxyEnv)
  const targetPort = Number(url.port) || 443
  return new Promise((resolve, reject) => {
    const connectReq = http.request({
      host: proxyUrl.hostname,
      port: Number(proxyUrl.port) || 80,
      method: 'CONNECT',
      path: `${url.hostname}:${targetPort}`,
    })
    connectReq.on('connect', (res, socket) => {
      if (res.statusCode !== 200) {
        socket.destroy()
        reject(new Error(`Proxy CONNECT failed with HTTP ${res.statusCode}`))
        return
      }
      const tlsSocket = tls.connect({ socket, servername: url.hostname })
      const req = https.request(
        {
          host: url.hostname,
          port: targetPort,
          path: url.pathname + url.search,
          method: 'POST',
          headers: {
            ...headers,
            'Content-Length': Buffer.byteLength(bodyStr),
          },
          createConnection: () => tlsSocket,
        },
        (resp) => {
          const chunks = []
          resp.on('data', (c) => chunks.push(c))
          resp.on('end', () => resolve({ status: resp.statusCode || 0, text: Buffer.concat(chunks).toString('utf8') }))
        },
      )
      req.on('error', reject)
      req.write(bodyStr)
      req.end()
    })
    connectReq.on('error', reject)
    connectReq.end()
  })
}

async function fetchGoogleAccessToken(serviceAccount) {
  const nowSec = Math.floor(Date.now() / 1000)
  const header = b64uEncode(JSON.stringify({ alg: 'RS256', typ: 'JWT' }))
  const claim = b64uEncode(
    JSON.stringify({
      iss: serviceAccount.client_email,
      scope: 'https://www.googleapis.com/auth/firebase.messaging',
      aud: serviceAccount.token_uri || 'https://oauth2.googleapis.com/token',
      iat: nowSec,
      exp: nowSec + 3600,
    }),
  )
  const signingInput = `${header}.${claim}`
  const sig = crypto.sign('RSA-SHA256', Buffer.from(signingInput, 'utf8'), serviceAccount.private_key)
  const assertion = `${signingInput}.${b64uEncode(sig)}`
  const formBody = new URLSearchParams({
    grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
    assertion,
  }).toString()

  const { status, text } = await postJsonOrForm(
    serviceAccount.token_uri || 'https://oauth2.googleapis.com/token',
    { 'Content-Type': 'application/x-www-form-urlencoded' },
    formBody,
  )
  if (status < 200 || status >= 300) {
    throw new Error(`OAuth2 token request failed (${status}): ${text}`)
  }
  const parsed = JSON.parse(text)
  if (!parsed.access_token) throw new Error(`OAuth2 response missing access_token: ${text}`)
  return parsed.access_token
}

function runSelfTest() {
  const vecPath = path.join(REPO_ROOT, 'kettu-kit/src/test/resources/push-vectors.json')
  const vec = JSON.parse(fs.readFileSync(vecPath, 'utf8'))
  const hostSeed = b64uDecode(vec.keys.hostSeed)
  const expectedPub = b64uDecode(vec.keys.hostPublicKey)
  const devicePub = b64uDecode(vec.keys.devicePublicKey)
  const ephPriv = b64uDecode(vec.keys.ephemeralPrivateKey)

  const { publicKey: hostPub } = ed25519FromSeed(hostSeed)
  if (!hostPub.equals(expectedPub)) throw new Error('Ed25519 public key mismatch')
  const hostId = relayHostId(hostPub)
  if (hostId !== vec.keys.hostId) throw new Error(`hostId mismatch: ${hostId} != ${vec.keys.hostId}`)

  for (const [subject, expectedTag] of Object.entries(vec.tags)) {
    const actual = pushTag(devicePub, hostId, subject)
    if (actual !== expectedTag) throw new Error(`pushTag mismatch for ${subject}: ${actual} != ${expectedTag}`)
  }

  for (const item of vec.sealed) {
    const env = sealEnvelope(Buffer.from(item.body, 'utf8'), devicePub, hostSeed, ephPriv)
    const encoded = b64uEncode(env)
    if (encoded !== item.envelope) {
      throw new Error(`sealed envelope mismatch for ${item.name}`)
    }
  }
  console.log(`PASS: verified hostId, ${Object.keys(vec.tags).length} tags, and ${vec.sealed.length} sealed envelopes against push-vectors.json`)
}

function parseArgs(argv) {
  const args = {}
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i]
    if (a === '--self-test' || a === '--dry-run' || a === '--help' || a === '-h') {
      args[a.replace(/^-+/, '')] = true
    } else if (a.startsWith('--')) {
      const key = a.slice(2)
      const val = argv[++i]
      if (val === undefined) throw new Error(`Missing value for --${key}`)
      args[key] = val
    }
  }
  return args
}

function loadHostSeed(args) {
  if (args['host-seed']) {
    const seed = b64uDecode(args['host-seed'])
    if (seed.length !== 32) throw new Error('--host-seed must decode to 32 bytes (base64url)')
    return seed
  }
  const defaultRelayKey = path.join(os.homedir(), '.local/share/kettu/remote/relay-key.json')
  const relayKeyPath = args['relay-key'] || (fs.existsSync(defaultRelayKey) ? defaultRelayKey : null)
  if (!relayKeyPath) {
    throw new Error('Provide --relay-key <path to relay-key.json> or --host-seed <base64url 32B>')
  }
  const parsed = JSON.parse(fs.readFileSync(relayKeyPath, 'utf8'))
  if (parsed.encrypted) {
    throw new Error(`${relayKeyPath} is encrypted by desktop keychain; pass --host-seed <base64url> instead`)
  }
  const seed = Buffer.from(parsed.privateKey, 'base64')
  if (seed.length !== 32) throw new Error(`Invalid privateKey length in ${relayKeyPath}`)
  return seed
}

function buildPushContent(args, hostId, devicePub) {
  const kind = args.kind || 'permission'
  const sessionId = args['session-id'] || 'fcm-test-session'
  const tag = args.tag || pushTag(devicePub, hostId, `session:${sessionId}`)
  const payload = {
    v: 1,
    host: hostId,
    hostName: args['host-name'] || os.hostname(),
    at: Date.now(),
    tag,
    kind,
  }
  if (kind !== 'withdraw') {
    payload.title = args.title || (kind === 'permission' ? 'FCM Approval Test' : 'FCM Turn Finished')
    payload.body = args.body || 'End-to-end encrypted push verified on Android.'
  }
  if (kind === 'permission') {
    payload.sessionId = sessionId
    payload.requestId = args['request-id'] || `req-${Date.now()}`
    payload.actions = {
      allow: { optionId: 'allow_once', label: 'Allow once' },
      deny: { optionId: 'reject_once', label: 'Deny' },
    }
  } else if (kind === 'turn-ended' || kind === 'error' || kind === 'routine-ended' || kind === 'withdraw') {
    payload.sessionId = sessionId
  }
  return payload
}

async function main() {
  const args = parseArgs(process.argv.slice(2))
  if (args.help || args.h) {
    console.log(`Kettu Android E2E Encrypted FCM Push Test Tool

Options:
  --self-test                 Verify crypto byte-for-byte against push-vectors.json
  --dry-run                   Encrypt and print payload without calling Google FCM
  --service-account <path>    Firebase Service Account JSON (or GOOGLE_APPLICATION_CREDENTIALS)
  --token <fcm-token>         Android FCM token (copy from You -> Notifications -> Remote push)
  --device-key <b64url>       Device X25519 public key (copy from You -> Notifications -> Remote push)
  --relay-key <path>          Kettu host relay-key.json (default: ~/.local/share/kettu/remote/relay-key.json)
  --host-seed <b64url>        Raw 32-byte Ed25519 host seed (alternative to --relay-key)
  --kind <kind>               permission | turn-ended | error | withdraw (default: permission)
  --host-name <name>          Display host name (default: local hostname)
  --session-id <id>           Target session ID (default: fcm-test-session)
  --title <text>              Notification title
  --body <text>               Notification body
  --tag <tag>                 Collapse/withdraw tag (default: deterministic Kettu pushTag)
`)
    return
  }

  if (args['self-test']) {
    runSelfTest()
    return
  }

  if (!args['device-key']) {
    throw new Error('Missing --device-key (copy from You -> Notifications -> Remote push -> Copy device push key)')
  }
  const devicePub = b64uDecode(args['device-key'])
  if (devicePub.length !== 32) {
    throw new Error(`--device-key must decode to 32 bytes, got ${devicePub.length}`)
  }

  const hostSeed = loadHostSeed(args)
  const { publicKey: hostPub } = ed25519FromSeed(hostSeed)
  const hostId = relayHostId(hostPub)
  const content = buildPushContent(args, hostId, devicePub)
  const bodyBytes = Buffer.from(JSON.stringify(content), 'utf8')
  const sealed = b64uEncode(sealEnvelope(bodyBytes, devicePub, hostSeed))

  console.log(`Host Relay ID : ${hostId}`)
  console.log(`Push Kind     : ${content.kind}`)
  console.log(`Push Tag      : ${content.tag}`)
  console.log(`Sealed Bytes  : ${sealed.length} chars (base64url)`)

  if (args['dry-run']) {
    console.log('\n[dry-run] FCM data payload:')
    console.log(JSON.stringify({ data: { sealed } }, null, 2))
    return
  }

  const token = args.token
  if (!token) throw new Error('Missing --token (copy from You -> Notifications -> Remote push -> Copy FCM token)')
  const saPath = args['service-account'] || process.env.GOOGLE_APPLICATION_CREDENTIALS
  if (!saPath) throw new Error('Missing --service-account <path> (or set GOOGLE_APPLICATION_CREDENTIALS)')
  const sa = JSON.parse(fs.readFileSync(saPath, 'utf8'))
  if (!sa.project_id || !sa.client_email || !sa.private_key) {
    throw new Error(`Invalid Firebase service account JSON: ${saPath}`)
  }

  const accessToken = await fetchGoogleAccessToken(sa)
  const fcmUrl = `https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`
  const fcmBody = JSON.stringify({
    message: {
      token,
      android: {
        priority: 'HIGH',
        collapse_key: content.tag.slice(0, 64),
      },
      data: {
        sealed,
      },
    },
  })

  const { status, text } = await postJsonOrForm(
    fcmUrl,
    {
      Authorization: `Bearer ${accessToken}`,
      'Content-Type': 'application/json; charset=utf-8',
    },
    fcmBody,
  )
  if (status < 200 || status >= 300) {
    throw new Error(`FCM HTTP v1 send failed (${status}): ${text}`)
  }
  console.log(`\nSent via FCM HTTP v1 (${status}): ${text}`)
}

main().catch((err) => {
  console.error(`Error: ${err.message}`)
  process.exit(1)
})
