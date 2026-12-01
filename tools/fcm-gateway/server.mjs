#!/usr/bin/env node
/**
 * Node.js 20+ HTTP server entry for deploying the Kettu FCM Push Gateway on a VPS
 * (typically behind Caddy or Nginx TLS termination).
 *
 * Environment variables:
 *   HOST                          Bind address (default: 127.0.0.1)
 *   PORT                          Listen port (default: 8787)
 *   PUBLIC_ORIGIN                 External HTTPS origin hosts sign for (e.g. https://push.example.com)
 *   FIREBASE_SERVICE_ACCOUNT_PATH Path to Firebase Admin SDK JSON (default: ~/.config/kettu/firebase-adminsdk.json)
 *   FIREBASE_SERVICE_ACCOUNT_JSON Raw JSON string (alternative to path)
 *   HTTPS_PROXY / https_proxy     Optional HTTP CONNECT proxy for outbound Google APIs
 */
import fs from 'node:fs'
import http from 'node:http'
import https from 'node:https'
import os from 'node:os'
import path from 'node:path'
import tls from 'node:tls'
import { createGatewayHandler, GoogleFcmClient, MAX_PUSH_BODY } from './core.mjs'

function loadServiceAccount() {
  if (process.env.FIREBASE_SERVICE_ACCOUNT_JSON) {
    return JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT_JSON)
  }
  const saPath =
    process.env.FIREBASE_SERVICE_ACCOUNT_PATH ||
    process.env.GOOGLE_APPLICATION_CREDENTIALS ||
    path.join(os.homedir(), '.config/kettu/firebase-adminsdk.json')
  if (!fs.existsSync(saPath)) {
    throw new Error(`Firebase service account not found at ${saPath}`)
  }
  return JSON.parse(fs.readFileSync(saPath, 'utf8'))
}

/** Fetch adapter honoring HTTPS_PROXY / https_proxy when running behind a proxy. */
function buildFetch() {
  const proxyEnv = process.env.HTTPS_PROXY || process.env.https_proxy || process.env.ALL_PROXY || process.env.all_proxy
  if (!proxyEnv) return fetch

  const proxyUrl = new URL(proxyEnv)
  return async function proxiedFetch(targetUrl, init = {}) {
    const url = new URL(targetUrl)
    const bodyStr = typeof init.body === 'string' ? init.body : ''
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
          reject(new Error(`Proxy CONNECT failed (${res.statusCode})`))
          return
        }
        const tlsSocket = tls.connect({ socket, servername: url.hostname })
        const req = https.request(
          {
            host: url.hostname,
            port: targetPort,
            path: url.pathname + url.search,
            method: init.method || 'GET',
            headers: {
              ...(init.headers || {}),
              ...(bodyStr ? { 'Content-Length': Buffer.byteLength(bodyStr) } : {}),
            },
            createConnection: () => tlsSocket,
          },
          (resp) => {
            const chunks = []
            resp.on('data', (c) => chunks.push(c))
            resp.on('end', () => {
              const buf = Buffer.concat(chunks)
              resolve(
                new Response(buf, {
                  status: resp.statusCode || 502,
                  headers: resp.headers,
                }),
              )
            })
          },
        )
        req.on('error', reject)
        if (bodyStr) req.write(bodyStr)
        req.end()
      })
      connectReq.on('error', reject)
      connectReq.end()
    })
  }
}

function readBodyBounded(req, limitBytes) {
  return new Promise((resolve, reject) => {
    const chunks = []
    let total = 0
    req.on('data', (chunk) => {
      total += chunk.length
      if (total > limitBytes + 1) {
        req.destroy()
        resolve(null)
        return
      }
      chunks.push(chunk)
    })
    req.on('end', () => resolve(Buffer.concat(chunks)))
    req.on('error', reject)
  })
}

const host = process.env.HOST || '127.0.0.1'
const port = Number(process.env.PORT || 8787)
const publicOrigin = process.env.PUBLIC_ORIGIN?.trim() || null
const allowedHostIds = process.env.ALLOWED_HOST_IDS?.trim() || null
const serviceAccount = loadServiceAccount()
const fcmClient = new GoogleFcmClient(serviceAccount, { fetchImpl: buildFetch() })
const handle = createGatewayHandler({
  fcmClient,
  publicOrigin,
  allowedHostIds,
  log: (level, msg) => console.log(`[${new Date().toISOString()}] [${level}] ${msg}`),
})

const server = http.createServer(async (req, res) => {
  try {
    const origin = publicOrigin || `http://${req.headers.host || `${host}:${port}`}`
    const fullUrl = new URL(req.url || '/', origin).toString()
    const headers = new Headers()
    for (const [k, v] of Object.entries(req.headers)) {
      if (typeof v === 'string') headers.set(k, v)
      else if (Array.isArray(v)) headers.set(k, v.join(', '))
    }

    let bodyBuf = undefined
    if (req.method !== 'GET' && req.method !== 'HEAD') {
      bodyBuf = await readBodyBounded(req, MAX_PUSH_BODY)
      if (bodyBuf === null) {
        res.writeHead(413, { 'Content-Type': 'application/json' })
        res.end(JSON.stringify({ error: 'too_big' }))
        return
      }
    }

    const webReq = new Request(fullUrl, {
      method: req.method,
      headers,
      ...(bodyBuf !== undefined ? { body: bodyBuf } : {}),
    })
    const webRes = await handle(webReq, { clientIp: req.socket?.remoteAddress || null })
    const outHeaders = {}
    webRes.headers.forEach((value, key) => {
      outHeaders[key] = value
    })
    res.writeHead(webRes.status, outHeaders)
    res.end(Buffer.from(await webRes.arrayBuffer()))
  } catch (err) {
    console.error('Unhandled gateway error:', err)
    if (!res.headersSent) {
      res.writeHead(500, { 'Content-Type': 'application/json' })
      res.end(JSON.stringify({ error: 'unavailable' }))
    }
  }
})

server.listen(port, host, () => {
  console.log(
    `[kettu-fcm-gateway] listening on http://${host}:${port} (project=${serviceAccount.project_id}, origin=${publicOrigin || 'request-host'})`,
  )
})

for (const sig of ['SIGINT', 'SIGTERM']) {
  process.on(sig, () => {
    server.close(() => process.exit(0))
  })
}
