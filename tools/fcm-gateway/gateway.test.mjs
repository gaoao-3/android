import assert from 'node:assert/strict'
import crypto from 'node:crypto'
import test from 'node:test'
import {
  b64uEncode,
  createGatewayHandler,
  GoogleFcmClient,
  HOST_KEY_HEADER,
  PUSH_PATH,
  relayHostId,
  REQUEST_CONTEXT,
  SIGNATURE_HEADER,
} from './core.mjs'

const ORIGIN = 'https://push.example.com'

function makeTestHost() {
  const { publicKey, privateKey } = crypto.generateKeyPairSync('ed25519')
  const spki = publicKey.export({ format: 'der', type: 'spki' })
  const rawPub = spki.subarray(spki.length - 32)
  return { rawPub, privateKey }
}

function makeTestServiceAccount() {
  const { privateKey } = crypto.generateKeyPairSync('rsa', { modulusLength: 2048 })
  return {
    project_id: 'test-proj-123',
    client_email: 'fcm@test-proj-123.iam.gserviceaccount.com',
    private_key: privateKey.export({ type: 'pkcs8', format: 'pem' }),
    token_uri: 'https://oauth2.googleapis.com/token',
  }
}

async function signRequest(host, origin, rawBody) {
  const hostId = await relayHostId(host.rawPub)
  const text = Buffer.from([REQUEST_CONTEXT, origin, hostId, rawBody].join('\n'), 'utf8')
  const sig = crypto.sign(null, text, host.privateKey)
  return {
    hostId,
    headers: {
      'Content-Type': 'application/json',
      [HOST_KEY_HEADER]: b64uEncode(host.rawPub),
      [SIGNATURE_HEADER]: b64uEncode(sig),
    },
  }
}

test('healthz returns ok and project id without secrets', async () => {
  const sa = makeTestServiceAccount()
  const fcmClient = new GoogleFcmClient(sa, { fetchImpl: async () => new Response('{}') })
  const handler = createGatewayHandler({ fcmClient, publicOrigin: ORIGIN })

  const res = await handler(new Request(`${ORIGIN}/healthz`))
  assert.equal(res.status, 200)
  assert.deepEqual(await res.json(), { ok: true, project: 'test-proj-123' })
})

test('verifies Ed25519 signature, caches OAuth2 token, and forwards alert & background pushes', async () => {
  const sa = makeTestServiceAccount()
  const host = makeTestHost()
  let oauthCalls = 0
  const sentMessages = []

  const mockFetch = async (url, init) => {
    if (url === sa.token_uri) {
      oauthCalls += 1
      return new Response(JSON.stringify({ access_token: 'tok-xyz', expires_in: 3600 }), { status: 200 })
    }
    sentMessages.push({ url, auth: init.headers.Authorization, body: JSON.parse(init.body) })
    return new Response(JSON.stringify({ name: 'projects/test-proj-123/messages/msg-1' }), { status: 200 })
  }

  const nowMs = 1_762_560_000_000
  const fcmClient = new GoogleFcmClient(sa, { fetchImpl: mockFetch, now: () => nowMs })
  const handler = createGatewayHandler({ fcmClient, publicOrigin: ORIGIN, now: () => nowMs })

  // 1. Alert push
  const alertBody = JSON.stringify({
    time: nowMs,
    platform: 'fcm',
    token: 'fcmToken_abc123:APA91bExample',
    push: { type: 'alert', sealed: 'AYUg8AmJMKdUdIt93LQ', collapse: 'tag_1', ttl: 3600 },
  })
  const signedAlert = await signRequest(host, ORIGIN, alertBody)
  const res1 = await handler(new Request(`${ORIGIN}${PUSH_PATH}`, { method: 'POST', headers: signedAlert.headers, body: alertBody }))
  assert.equal(res1.status, 200)
  assert.equal(oauthCalls, 1)
  assert.equal(sentMessages.length, 1)
  assert.equal(sentMessages[0].auth, 'Bearer tok-xyz')
  assert.deepEqual(sentMessages[0].body, {
    message: {
      token: 'fcmToken_abc123:APA91bExample',
      android: { priority: 'HIGH', collapse_key: 'tag_1', ttl: '3600s' },
      data: { sealed: 'AYUg8AmJMKdUdIt93LQ' },
    },
  })

  // 2. Background withdraw push reuses cached OAuth2 token
  const bgBody = JSON.stringify({
    time: nowMs,
    platform: 'fcm',
    token: 'fcmToken_abc123:APA91bExample',
    push: { type: 'background', sealed: 'BYUg8AmJMKdUdIt93LQ' },
  })
  const signedBg = await signRequest(host, ORIGIN, bgBody)
  const res2 = await handler(new Request(`${ORIGIN}${PUSH_PATH}`, { method: 'POST', headers: signedBg.headers, body: bgBody }))
  assert.equal(res2.status, 200)
  assert.equal(oauthCalls, 1)
  assert.deepEqual(sentMessages[1].body, {
    message: {
      token: 'fcmToken_abc123:APA91bExample',
      android: { priority: 'HIGH' },
      data: { sealed: 'BYUg8AmJMKdUdIt93LQ' },
    },
  })
})

test('rejects forged signatures, clock skew, malformed payloads, and maps UNREGISTERED to 410', async () => {
  const sa = makeTestServiceAccount()
  const host = makeTestHost()
  const otherHost = makeTestHost()
  const nowMs = 1_762_560_000_000

  const mockFetch = async (url) => {
    if (url === sa.token_uri) {
      return new Response(JSON.stringify({ access_token: 'tok-xyz', expires_in: 3600 }), { status: 200 })
    }
    return new Response(
      JSON.stringify({
        error: {
          code: 404,
          message: 'Requested entity was not found.',
          status: 'NOT_FOUND',
          details: [{ '@type': 'type.googleapis.com/google.firebase.fcm.v1.FcmError', errorCode: 'UNREGISTERED' }],
        },
      }),
      { status: 404 },
    )
  }

  const fcmClient = new GoogleFcmClient(sa, { fetchImpl: mockFetch, now: () => nowMs })
  const handler = createGatewayHandler({ fcmClient, publicOrigin: ORIGIN, now: () => nowMs, hostRateLimitPerMin: 10 })

  const body = JSON.stringify({
    time: nowMs,
    platform: 'fcm',
    token: 'deadToken:APA91bGone',
    push: { type: 'alert', sealed: 'AYUg8AmJ', collapse: 'tag1' },
  })

  // Forged signature (signed by otherHost while claiming host's key)
  const forgedSig = await signRequest(otherHost, ORIGIN, body)
  const resForged = await handler(
    new Request(`${ORIGIN}${PUSH_PATH}`, {
      method: 'POST',
      headers: { ...forgedSig.headers, [HOST_KEY_HEADER]: b64uEncode(host.rawPub) },
      body,
    }),
  )
  assert.equal(resForged.status, 401)

  // Expired timestamp (> 5 min skew)
  const staleBody = JSON.stringify({
    time: nowMs - 10 * 60_000,
    platform: 'fcm',
    token: 'deadToken:APA91bGone',
    push: { type: 'alert', sealed: 'AYUg8AmJ', collapse: 'tag1' },
  })
  const signedStale = await signRequest(host, ORIGIN, staleBody)
  const resStale = await handler(new Request(`${ORIGIN}${PUSH_PATH}`, { method: 'POST', headers: signedStale.headers, body: staleBody }))
  assert.equal(resStale.status, 401)

  // Malformed payload
  const resBad = await handler(new Request(`${ORIGIN}${PUSH_PATH}`, { method: 'POST', body: '{"bad":true}' }))
  assert.equal(resBad.status, 400)

  // Valid signature + FCM UNREGISTERED -> 410 unregistered
  const signedValid = await signRequest(host, ORIGIN, body)
  const resGone = await handler(new Request(`${ORIGIN}${PUSH_PATH}`, { method: 'POST', headers: signedValid.headers, body }))
  assert.equal(resGone.status, 410)
  assert.deepEqual(await resGone.json(), { error: 'unregistered' })
})
