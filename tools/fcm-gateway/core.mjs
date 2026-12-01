/**
 * Dual-runtime (Node.js 20+ & Cloudflare Workers) zero-dependency core for the Kettu FCM Push Gateway.
 *
 * Security & Privacy guarantees:
 * - Zero-knowledge: only forwards opaque Kettu v1 `sealed` base64url envelopes (`data: { sealed }`).
 * - Strict authentication: verifies every request's Ed25519 `Kettu-Host-Key` + `Kettu-Signature`
 *   over `kettu-push-request/1\n<origin>\n<hostId>\n<body>` and rejects requests outside ±5 minutes.
 * - Abuse protection: bounded body size (8 KiB) + per-host and per-token sliding-window rate limits.
 * - Automatic stale-token cleanup: maps FCM UNREGISTERED / invalid-token errors to HTTP 410.
 */

export const PUSH_PATH = '/v1/push'
export const HEALTH_PATH = '/healthz'
export const HOST_KEY_HEADER = 'kettu-host-key'
export const SIGNATURE_HEADER = 'kettu-signature'
export const REQUEST_CONTEXT = 'kettu-push-request/1'

export const MAX_PUSH_BODY = 8192
export const MAX_SEALED = 3000
export const MAX_CLOCK_SKEW_MS = 5 * 60_000
export const MIN_ALERT_TTL_S = 60
export const MAX_ALERT_TTL_S = 24 * 60 * 60

const BASE32_ALPHABET = 'abcdefghijklmnopqrstuvwxyz234567'
const BASE64URL_RE = /^[A-Za-z0-9_-]+$/
const COLLAPSE_RE = /^[A-Za-z0-9_-]{1,64}$/
const FCM_TOKEN_RE = /^[\x21-\x7e]{1,4096}$/

const encoder = new TextEncoder()

/** Encodes bytes as unpadded base64url (runtime-agnostic). */
export function b64uEncode(bytes) {
  let bin = ''
  const arr = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes)
  for (let i = 0; i < arr.length; i++) bin += String.fromCharCode(arr[i])
  return btoa(bin).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}

/** Decodes unpadded base64url to Uint8Array, or returns null on invalid input. */
export function b64uDecode(text) {
  if (typeof text !== 'string' || text.length === 0 || !BASE64URL_RE.test(text)) return null
  const pad = (4 - (text.length % 4)) % 4
  const b64 = text.replace(/-/g, '+').replace(/_/g, '/') + '='.repeat(pad)
  try {
    const bin = atob(b64)
    const out = new Uint8Array(bin.length)
    for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i)
    return out
  } catch {
    return null
  }
}

/** RFC 4648 lowercase unpadded base32 encoding (matches Relay.hostId). */
function base32Lower(bytes) {
  let out = ''
  let bits = 0
  let value = 0
  for (let i = 0; i < bytes.length; i++) {
    value = ((value << 8) | (bytes[i] & 0xff)) & 0xffff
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

/** Computes Kettu Relay hostId = base32(SHA-256(ed25519PublicKey)[0..16]). */
export async function relayHostId(ed25519PublicKey) {
  const hash = new Uint8Array(await crypto.subtle.digest('SHA-256', ed25519PublicKey))
  return base32Lower(hash.subarray(0, 16))
}

/** Parses and validates an incoming FCM push request JSON body. */
export function parseFcmPushRequest(rawBody) {
  if (typeof rawBody !== 'string' || rawBody.length === 0 || rawBody.length > MAX_PUSH_BODY) {
    return null
  }
  let obj
  try {
    obj = JSON.parse(rawBody)
  } catch {
    return null
  }
  if (!obj || typeof obj !== 'object' || Array.isArray(obj)) return null
  const { time, platform, token, push } = obj
  if (typeof time !== 'number' || !Number.isSafeInteger(time) || time < 0) return null
  if (platform !== 'fcm') return null
  if (typeof token !== 'string' || !FCM_TOKEN_RE.test(token)) return null
  if (!push || typeof push !== 'object' || Array.isArray(push)) return null

  const { type, sealed, collapse, ttl } = push
  if (typeof sealed !== 'string' || sealed.length === 0 || sealed.length > MAX_SEALED || !BASE64URL_RE.test(sealed)) {
    return null
  }
  if (type === 'alert') {
    if (typeof collapse !== 'string' || !COLLAPSE_RE.test(collapse)) return null
    if (ttl !== undefined) {
      if (typeof ttl !== 'number' || !Number.isSafeInteger(ttl) || ttl < MIN_ALERT_TTL_S || ttl > MAX_ALERT_TTL_S) {
        return null
      }
    }
    return {
      time,
      token,
      push: { type: 'alert', sealed, collapse, ...(ttl !== undefined ? { ttl } : {}) },
    }
  }
  if (type === 'background') {
    return { time, token, push: { type: 'background', sealed } }
  }
  return null
}

/** Verifies Ed25519 signature over `kettu-push-request/1\n<origin>\n<hostId>\n<body>`. */
export async function verifyPushRequestSignature({ origin, hostKeyB64, signatureB64, rawBody }) {
  const hostKeyBytes = b64uDecode(hostKeyB64)
  const sigBytes = b64uDecode(signatureB64)
  if (!hostKeyBytes || hostKeyBytes.length !== 32) return null
  if (!sigBytes || sigBytes.length !== 64) return null

  const hostId = await relayHostId(hostKeyBytes)
  const signedText = encoder.encode([REQUEST_CONTEXT, origin, hostId, rawBody].join('\n'))
  try {
    const publicKey = await crypto.subtle.importKey('raw', hostKeyBytes, { name: 'Ed25519' }, false, ['verify'])
    const ok = await crypto.subtle.verify('Ed25519', publicKey, sigBytes, signedText)
    return ok ? hostId : null
  } catch {
    return null
  }
}

/** Converts a PEM PKCS#8 RSA private key to DER bytes for Web Crypto import. */
function pemToDer(pem) {
  const body = pem
    .replace(/-----BEGIN [A-Z0-9 ]+-----/g, '')
    .replace(/-----END [A-Z0-9 ]+-----/g, '')
    .replace(/\s+/g, '')
  const bin = atob(body)
  const bytes = new Uint8Array(bin.length)
  for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i)
  return bytes
}

/** Simple in-memory fixed-window rate limiter with bounded map size and expiry sweep. */
export class RateLimiter {
  constructor({ limit, windowMs, maxKeys = 10_000 }) {
    this.limit = limit
    this.windowMs = windowMs
    this.maxKeys = maxKeys
    this.buckets = new Map()
  }

  allow(key, nowMs = Date.now()) {
    const existing = this.buckets.get(key)
    if (!existing || nowMs >= existing.resetAt) {
      if (this.buckets.size >= this.maxKeys && !existing) {
        // Sweep expired buckets first so active rate-limited keys cannot be evicted by key flooding.
        for (const [k, bucket] of this.buckets) {
          if (nowMs >= bucket.resetAt) this.buckets.delete(k)
          if (this.buckets.size < this.maxKeys) break
        }
        if (this.buckets.size >= this.maxKeys) {
          return { ok: false, retryAfterSec: Math.max(1, Math.ceil(this.windowMs / 1000)) }
        }
      }
      this.buckets.set(key, { count: 1, resetAt: nowMs + this.windowMs })
      return { ok: true, retryAfterSec: 0 }
    }
    if (existing.count >= this.limit) {
      return { ok: false, retryAfterSec: Math.max(1, Math.ceil((existing.resetAt - nowMs) / 1000)) }
    }
    existing.count += 1
    return { ok: true, retryAfterSec: 0 }
  }
}

/** Caches Google OAuth2 access tokens minted from a Firebase Service Account JSON. */
export class GoogleFcmClient {
  constructor(serviceAccount, { fetchImpl = fetch, now = Date.now } = {}) {
    if (!serviceAccount?.project_id || !serviceAccount?.client_email || !serviceAccount?.private_key) {
      throw new Error('Firebase service account must include project_id, client_email, and private_key')
    }
    this.projectId = serviceAccount.project_id
    this.clientEmail = serviceAccount.client_email
    this.privateKeyPem = serviceAccount.private_key
    this.tokenUri = serviceAccount.token_uri || 'https://oauth2.googleapis.com/token'
    this.fetchImpl = fetchImpl
    this.now = now
    this.cryptoKeyPromise = null
    this.cachedToken = null
    this.cachedExpiresAtMs = 0
    this.inflightToken = null
  }

  async getCryptoKey() {
    if (!this.cryptoKeyPromise) {
      const der = pemToDer(this.privateKeyPem)
      this.cryptoKeyPromise = crypto.subtle.importKey(
        'pkcs8',
        der,
        { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' },
        false,
        ['sign'],
      )
    }
    return this.cryptoKeyPromise
  }

  async getAccessToken() {
    const nowMs = this.now()
    if (this.cachedToken && nowMs < this.cachedExpiresAtMs - 5 * 60_000) {
      return this.cachedToken
    }
    if (this.inflightToken) return this.inflightToken

    this.inflightToken = (async () => {
      const nowSec = Math.floor(this.now() / 1000)
      const header = b64uEncode(encoder.encode(JSON.stringify({ alg: 'RS256', typ: 'JWT' })))
      const claim = b64uEncode(
        encoder.encode(
          JSON.stringify({
            iss: this.clientEmail,
            scope: 'https://www.googleapis.com/auth/firebase.messaging',
            aud: this.tokenUri,
            iat: nowSec,
            exp: nowSec + 3600,
          }),
        ),
      )
      const signingInput = `${header}.${claim}`
      const key = await this.getCryptoKey()
      const sig = new Uint8Array(
        await crypto.subtle.sign('RSASSA-PKCS1-v1_5', key, encoder.encode(signingInput)),
      )
      const assertion = `${signingInput}.${b64uEncode(sig)}`
      const form = new URLSearchParams({
        grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
        assertion,
      }).toString()

      const res = await this.fetchImpl(this.tokenUri, {
        method: 'POST',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
        body: form,
      })
      if (!res.ok) {
        const text = await res.text().catch(() => '')
        throw new Error(`OAuth2 token request failed (${res.status}): ${text.slice(0, 200)}`)
      }
      const parsed = await res.json()
      if (!parsed?.access_token) throw new Error('OAuth2 response missing access_token')
      const expiresIn = typeof parsed.expires_in === 'number' ? parsed.expires_in : 3600
      this.cachedToken = parsed.access_token
      this.cachedExpiresAtMs = this.now() + expiresIn * 1000
      return this.cachedToken
    })()

    try {
      return await this.inflightToken
    } finally {
      this.inflightToken = null
    }
  }

  /** Sends a high-priority data-only sealed message via Google FCM HTTP v1. */
  async send({ token, push }) {
    const accessToken = await this.getAccessToken()
    const android = {
      priority: 'HIGH',
      ...(push.type === 'alert' ? { collapse_key: push.collapse } : {}),
      ...(push.type === 'alert' && push.ttl !== undefined ? { ttl: `${push.ttl}s` } : {}),
    }
    const payload = {
      message: {
        token,
        android,
        data: { sealed: push.sealed },
      },
    }
    const url = `https://fcm.googleapis.com/v1/projects/${this.projectId}/messages:send`
    const res = await this.fetchImpl(url, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${accessToken}`,
        'Content-Type': 'application/json; charset=utf-8',
      },
      body: JSON.stringify(payload),
    })
    const text = await res.text().catch(() => '')
    let json = null
    try {
      json = JSON.parse(text)
    } catch {
      json = null
    }
    if (res.ok) {
      return { ok: true, id: json?.name ?? null }
    }
    const fcmCode = extractFcmErrorCode(json)
    return { ok: false, status: res.status, fcmCode, detail: json?.error?.message ?? text.slice(0, 200) }
  }
}

function extractFcmErrorCode(json) {
  const details = json?.error?.details
  if (Array.isArray(details)) {
    for (const d of details) {
      if (typeof d?.errorCode === 'string') return d.errorCode
    }
  }
  return typeof json?.error?.status === 'string' ? json.error.status : null
}

function jsonResponse(status, body, extraHeaders = {}) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      'Content-Type': 'application/json; charset=utf-8',
      'Cache-Control': 'no-store',
      ...extraHeaders,
    },
  })
}

/** Parses a comma-separated hostId allowlist env string into a normalized Set (null when open). */
export function parseAllowedHostIds(raw) {
  if (!raw) return null
  const list = Array.isArray(raw) ? raw : String(raw).split(',')
  const set = new Set(
    list
      .map((item) => String(item).trim().toLowerCase())
      .filter((item) => item.length > 0),
  )
  return set.size > 0 ? set : null
}

function resolveClientIp(request, explicitIp) {
  if (typeof explicitIp === 'string' && explicitIp.trim()) return explicitIp.trim()
  const cfIp = request.headers.get('cf-connecting-ip')
  if (cfIp && cfIp.trim()) return cfIp.trim()
  const xff = request.headers.get('x-forwarded-for')
  if (xff) {
    const first = xff.split(',')[0]?.trim()
    if (first) return first
  }
  return null
}

/**
 * Creates a standard Web Fetch request handler `(Request, { clientIp }?) => Promise<Response>`
 * usable on both Node.js (`server.mjs`) and Cloudflare Workers (`worker.mjs`).
 */
export function createGatewayHandler({
  fcmClient,
  publicOrigin = null,
  allowedHostIds = null,
  ipRateLimitPerMin = 120,
  hostRateLimitPerMin = 60,
  tokenRateLimitPerMin = 20,
  now = Date.now,
  log = () => {},
}) {
  const allowlist = parseAllowedHostIds(allowedHostIds)
  const ipLimiter = new RateLimiter({ limit: ipRateLimitPerMin, windowMs: 60_000 })
  const hostLimiter = new RateLimiter({ limit: hostRateLimitPerMin, windowMs: 60_000 })
  const tokenLimiter = new RateLimiter({ limit: tokenRateLimitPerMin, windowMs: 60_000 })

  return async function handleRequest(request, meta = {}) {
    const url = new URL(request.url)

    if (request.method === 'GET' && url.pathname === HEALTH_PATH) {
      return jsonResponse(200, { ok: true })
    }

    if (url.pathname !== PUSH_PATH) {
      return jsonResponse(404, { error: 'not_found' })
    }
    if (request.method !== 'POST') {
      return jsonResponse(405, { error: 'method_not_allowed' }, { Allow: 'POST' })
    }

    const nowMs = now()
    const clientIp = resolveClientIp(request, meta?.clientIp)
    if (clientIp) {
      const ipQuota = ipLimiter.allow(clientIp, nowMs)
      if (!ipQuota.ok) {
        return jsonResponse(429, { error: 'too_many' }, { 'Retry-After': String(ipQuota.retryAfterSec) })
      }
    }

    const contentLength = Number(request.headers.get('content-length'))
    if (Number.isFinite(contentLength) && contentLength > MAX_PUSH_BODY) {
      return jsonResponse(413, { error: 'too_big' })
    }

    const rawBody = await request.text()
    if (rawBody.length > MAX_PUSH_BODY) {
      return jsonResponse(413, { error: 'too_big' })
    }

    const parsed = parseFcmPushRequest(rawBody)
    if (!parsed) {
      return jsonResponse(400, { error: 'malformed' })
    }

    if (Math.abs(nowMs - parsed.time) > MAX_CLOCK_SKEW_MS) {
      return jsonResponse(401, { error: 'unauthorized' })
    }

    const hostKeyB64 = request.headers.get(HOST_KEY_HEADER)
    const signatureB64 = request.headers.get(SIGNATURE_HEADER)
    const verifyOrigin = publicOrigin ? new URL(publicOrigin).origin : url.origin

    const hostId = await verifyPushRequestSignature({
      origin: verifyOrigin,
      hostKeyB64,
      signatureB64,
      rawBody,
    })
    if (!hostId) {
      return jsonResponse(401, { error: 'unauthorized' })
    }
    if (allowlist && !allowlist.has(hostId)) {
      log('warn', `fcm rejected unlisted host=${hostId.slice(0, 8)}`)
      return jsonResponse(403, { error: 'forbidden' })
    }

    const hostQuota = hostLimiter.allow(hostId, nowMs)
    if (!hostQuota.ok) {
      return jsonResponse(429, { error: 'too_many' }, { 'Retry-After': String(hostQuota.retryAfterSec) })
    }
    const tokenQuota = tokenLimiter.allow(parsed.token, nowMs)
    if (!tokenQuota.ok) {
      return jsonResponse(429, { error: 'too_many' }, { 'Retry-After': String(tokenQuota.retryAfterSec) })
    }

    try {
      const result = await fcmClient.send({ token: parsed.token, push: parsed.push })
      if (result.ok) {
        log('info', `fcm delivered host=${hostId.slice(0, 8)} type=${parsed.push.type}`)
        return jsonResponse(200, { ok: true, id: result.id })
      }
      if (
        result.fcmCode === 'UNREGISTERED' ||
        result.fcmCode === 'SENDER_ID_MISMATCH' ||
        (result.fcmCode === 'INVALID_ARGUMENT' && result.detail?.toLowerCase().includes('registration token'))
      ) {
        log('info', `fcm unregistered host=${hostId.slice(0, 8)} code=${result.fcmCode}`)
        return jsonResponse(410, { error: 'unregistered' })
      }
      if (result.status === 429 || result.fcmCode === 'QUOTA_EXCEEDED') {
        log('warn', `fcm quota host=${hostId.slice(0, 8)}`)
        return jsonResponse(429, { error: 'too_many' }, { 'Retry-After': '30' })
      }
      log('warn', `fcm upstream error host=${hostId.slice(0, 8)} status=${result.status} code=${result.fcmCode}`)
      return jsonResponse(502, { error: 'unavailable' })
    } catch (err) {
      log('error', `fcm exception host=${hostId.slice(0, 8)}: ${err?.message || err}`)
      return jsonResponse(503, { error: 'unavailable' })
    }
  }
}
