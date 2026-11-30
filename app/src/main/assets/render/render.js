'use strict'

// Draws a formula, a Mermaid diagram or an SVG picture into #stage for the app to take a
// snapshot of. Nothing here reaches the network: the page's CSP allows only its own files.

// Mermaid leaves what it measures, and what it fails on, in the page; only the stage may be drawn.
function stage(kind) {
  if (document.body.children.length > 1) {
    for (const child of [...document.body.children]) if (child.id !== 'stage') child.remove()
  }
  const element = document.getElementById('stage')
  element.className = kind
  element.removeAttribute('style')
  element.textContent = ''
  return element
}

function size(element) {
  const box = element.getBoundingClientRect()
  return { width: Math.ceil(box.width), height: Math.ceil(box.height) }
}

// KaTeX's fonts load only once a formula uses them, after it was measured with a fallback's
// narrower glyphs; all of them load first, from the app's own files.
let fontsLoaded = null

function loadFonts() {
  fontsLoaded ??= Promise.all([...document.fonts].map((face) => face.load().catch(() => null)))
  return fontsLoaded
}

window.kettuPrewarmFonts = function () {
  return loadFonts().then(() => ({ ok: true }))
}

// Commands that reach outside the formula stay off, and nothing can grow without bound.
const TEX = { throwOnError: true, trust: false, strict: 'ignore', output: 'html', maxSize: 20, maxExpand: 1000 }

window.kettuMath = async function (tex, display, color, fontSize) {
  await loadFonts()
  const element = stage(display ? 'display' : 'math')
  element.style.color = color
  element.style.fontSize = fontSize + 'px'
  try {
    katex.render(tex, element, { ...TEX, displayMode: display })
  } catch (error) {
    element.textContent = ''
    if (error instanceof katex.ParseError) {
      const start = Number.isInteger(error.position) ? error.position : tex.length
      return { ok: false, message: error.rawMessage || error.message, start }
    }
    return { ok: false, message: String(error), start: 0 }
  }
  if (display) return { ok: true, ...size(element) }
  // A blank box on the baseline says where the text around an inline formula sits.
  const mark = document.createElement('span')
  mark.style.cssText = 'display:inline-block;width:0;height:0;vertical-align:baseline'
  element.appendChild(mark)
  const baseline = mark.getBoundingClientRect().top - element.getBoundingClientRect().top
  return { ok: true, ...size(element), baseline }
}

let mermaidLoaded = null

function loadMermaid() {
  if (!mermaidLoaded) {
    mermaidLoaded = new Promise((resolve, reject) => {
      const script = document.createElement('script')
      script.src = 'mermaid.min.js'
      script.onload = resolve
      script.onerror = () => reject(new Error('Mermaid did not load'))
      document.head.appendChild(script)
    })
  }
  return mermaidLoaded
}

let drawn = 0
let lastMermaidThemeKey = null

window.kettuMermaid = async function (code, variables, dpr, maxBitmapSide) {
  await loadMermaid()
  const themeKey = JSON.stringify(variables || {})
  if (themeKey !== lastMermaidThemeKey) {
    lastMermaidThemeKey = themeKey
    mermaid.initialize({
      startOnLoad: false,
      securityLevel: 'strict',
      suppressErrorRendering: true,
      theme: 'base',
      themeVariables: variables,
      themeCSS: '.node rect, .node polygon { rx: 8px; ry: 8px; } .cluster rect { rx: 10px; ry: 10px; stroke-dasharray: 4 3; }',
      flowchart: { htmlLabels: false, padding: 14 },
    })
  }
  let svg
  try {
    svg = (await mermaid.render('kettu-mermaid-' + ++drawn, code)).svg
  } catch (error) {
    stage('picture')
    return { ok: false, message: error && error.message ? error.message : String(error) }
  }
  // Mermaid sizes its SVG to its container, so the picture takes the size its view box gives it.
  const root = new DOMParser().parseFromString(svg, 'image/svg+xml').documentElement
  if (root.nodeName !== 'svg') return { ok: false, message: '' }
  const [, , width, height] = (root.getAttribute('viewBox') || '').split(/[\s,]+/).map(Number)
  if (!width || !height) return { ok: false, message: '' }
  root.setAttribute('width', String(width))
  root.setAttribute('height', String(height))
  root.removeAttribute('style')
  return picture(root, width, height, dpr, maxBitmapSide)
}

// The block's first <svg>: the HTML parser takes what agents write for a web page, which an
// image's strict XML parser rejects, and serializing gives it back as XML.
window.kettuSvg = async function (code, dpr, maxBitmapSide) {
  const svg = new DOMParser().parseFromString(code, 'text/html').querySelector('svg')
  if (!svg) return { ok: false, message: '' }
  const vb = (svg.getAttribute('viewBox') || '').trim().split(/[\s,]+/).map(Number)
  const attrW = parseFloat(svg.getAttribute('width') || '')
  const attrH = parseFloat(svg.getAttribute('height') || '')
  const w = (Number.isFinite(attrW) && attrW > 0) ? attrW : (vb.length >= 4 && vb[2] > 0 ? vb[2] : 0)
  const h = (Number.isFinite(attrH) && attrH > 0) ? attrH : (vb.length >= 4 && vb[3] > 0 ? vb[3] : 0)
  if (w > 0 && !svg.getAttribute('width')) svg.setAttribute('width', String(w))
  if (h > 0 && !svg.getAttribute('height')) svg.setAttribute('height', String(h))
  return picture(svg, w, h, dpr, maxBitmapSide)
}

// As an image, none of the SVG's scripts run and nothing it references loads.
// Rasterize directly onto an off-screen <canvas> at exact target pixel dimensions so SVG & Mermaid
// are 100% immune to Android WebView viewport zoom, clipping, or software-layer blank frames.
async function picture(svg, intrinsicW, intrinsicH, dpr, maxBitmapSide) {
  const xml = new XMLSerializer().serializeToString(svg)
  const image = new Image()
  image.src = 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(xml)
  try {
    await image.decode()
  } catch {
    return { ok: false, message: '' }
  }
  const cssW = Math.ceil(intrinsicW > 0 ? intrinsicW : (image.naturalWidth || 0))
  const cssH = Math.ceil(intrinsicH > 0 ? intrinsicH : (image.naturalHeight || 0))
  if (!cssW || !cssH) return { ok: false, message: '' }

  const clampedCssW = Math.min(cssW, 2048)
  const clampedCssH = Math.min(cssH, 2048)
  const safeDpr = (typeof dpr === 'number' && Number.isFinite(dpr) && dpr > 0) ? dpr : (window.devicePixelRatio || 2)
  const capPx = (typeof maxBitmapSide === 'number' && maxBitmapSide > 0) ? maxBitmapSide : 2400
  const rawW = Math.max(1, Math.ceil(clampedCssW * safeDpr))
  const rawH = Math.max(1, Math.ceil(clampedCssH * safeDpr))
  const maxSide = Math.max(rawW, rawH)
  const scale = maxSide > capPx ? capPx / maxSide : 1
  const bmpW = Math.max(1, Math.round(rawW * scale))
  const bmpH = Math.max(1, Math.round(rawH * scale))

  let pngBase64 = null
  try {
    const canvas = document.createElement('canvas')
    canvas.width = bmpW
    canvas.height = bmpH
    const ctx = canvas.getContext('2d')
    ctx.clearRect(0, 0, bmpW, bmpH)
    ctx.drawImage(image, 0, 0, bmpW, bmpH)
    const dataUrl = canvas.toDataURL('image/png')
    if (dataUrl && dataUrl.startsWith('data:image/png;base64,')) {
      pngBase64 = dataUrl.slice('data:image/png;base64,'.length)
    }
  } catch {
    pngBase64 = null
  }

  if (!pngBase64) {
    const element = stage('picture')
    element.appendChild(image)
  }
  const title = svg.querySelector('title')
  return {
    ok: true,
    width: clampedCssW,
    height: clampedCssH,
    title: title ? title.textContent.trim() : null,
    svgXml: xml,
    pngBase64,
  }
}
