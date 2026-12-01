/**
 * Cloudflare Workers entry for the Kettu FCM Push Gateway.
 *
 * Configure secret via:
 *   wrangler secret put FIREBASE_SERVICE_ACCOUNT_JSON < firebase-adminsdk.json
 * Optional env var in wrangler.toml:
 *   PUBLIC_ORIGIN = "https://push.example.com"
 */
import { createGatewayHandler, GoogleFcmClient } from './core.mjs'

let cachedHandler = null
let cachedProjectId = null

function getHandler(env) {
  if (!env.FIREBASE_SERVICE_ACCOUNT_JSON) {
    throw new Error('Missing FIREBASE_SERVICE_ACCOUNT_JSON secret')
  }
  const sa = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT_JSON)
  if (!cachedHandler || cachedProjectId !== sa.project_id) {
    cachedProjectId = sa.project_id
    const fcmClient = new GoogleFcmClient(sa)
    cachedHandler = createGatewayHandler({
      fcmClient,
      publicOrigin: env.PUBLIC_ORIGIN || null,
      allowedHostIds: env.ALLOWED_HOST_IDS || null,
      log: (level, msg) => console.log(`[${level}] ${msg}`),
    })
  }
  return cachedHandler
}

export default {
  async fetch(request, env) {
    try {
      return await getHandler(env)(request)
    } catch (err) {
      console.error('Worker gateway error:', err)
      return new Response(JSON.stringify({ error: 'unavailable' }), {
        status: 503,
        headers: { 'Content-Type': 'application/json; charset=utf-8' },
      })
    }
  },
}
