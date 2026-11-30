package sh.kettu.android.ui.common

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.ContextWrapper
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import sh.kettu.android.app.KettuStrings
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Kind of offline-rendered content produced by `assets/render/render.html`. */
internal enum class RichRenderKind {
    INLINE_MATH,
    DISPLAY_MATH,
    MERMAID,
    SVG,
}

/** Cache key identifying one rendered formula, Mermaid diagram, or SVG graphic. */
internal data class RichRenderKey(
    val kind: RichRenderKind,
    val source: String,
    val dark: Boolean,
    val colorHex: String = "",
    val fontSizeCss: Int = 16,
    val densityBucket: Int = 200,
)

/** Outcome of rendering a [RichRenderKey] in the shared off-screen WebView. */
internal sealed interface RichRenderResult {
    data class Drawn(
        val bitmap: ImageBitmap,
        val widthDp: Float,
        val heightDp: Float,
        val baselineDp: Float,
        val title: String? = null,
        /** Clean XML `<svg>...</svg>` output (for SVG & Mermaid) enabling 0ms vector full-screen zoom. */
        val svgXml: String? = null,
    ) : RichRenderResult

    data class Failed(
        val message: String,
        val errorStart: Int = 0,
    ) : RichRenderResult
}

/** Pixel dimensions and draw scale computed for an off-screen bitmap snapshot. */
internal data class RenderBitmapGeometry(
    val widthDp: Float,
    val heightDp: Float,
    val layoutWidthPx: Int,
    val layoutHeightPx: Int,
    val bitmapWidthPx: Int,
    val bitmapHeightPx: Int,
    val canvasScale: Float,
)

internal const val MAX_RENDER_CSS_SIDE = 2048f
internal const val MAX_RENDER_BITMAP_SIDE_PX = 2400

/**
 * Computes bounded layout and bitmap dimensions for a rendered `#stage` bounding box so very wide
 * formulas or diagrams stay crisp without risking OOM allocations.
 */
internal fun computeRenderBitmapGeometry(
    cssWidth: Float,
    cssHeight: Float,
    pixelRatio: Float,
    maxCssSide: Float = MAX_RENDER_CSS_SIDE,
    maxBitmapSidePx: Int = MAX_RENDER_BITMAP_SIDE_PX,
): RenderBitmapGeometry? {
    if (!cssWidth.isFinite() || !cssHeight.isFinite() || cssWidth <= 0f || cssHeight <= 0f) {
        return null
    }
    val safeRatio = pixelRatio.takeIf { it.isFinite() && it > 0f } ?: 2f
    val clampedCssW = min(cssWidth, maxCssSide)
    val clampedCssH = min(cssHeight, maxCssSide)
    val layoutW = ceil(clampedCssW * safeRatio).toInt().coerceAtLeast(1)
    val layoutH = ceil(clampedCssH * safeRatio).toInt().coerceAtLeast(1)
    val maxSide = max(layoutW, layoutH)
    val canvasScale = if (maxSide > maxBitmapSidePx) {
        maxBitmapSidePx.toFloat() / maxSide.toFloat()
    } else {
        1f
    }
    val bmpW = (layoutW * canvasScale).roundToInt().coerceIn(1, maxBitmapSidePx)
    val bmpH = (layoutH * canvasScale).roundToInt().coerceIn(1, maxBitmapSidePx)
    return RenderBitmapGeometry(
        widthDp = clampedCssW,
        heightDp = clampedCssH,
        layoutWidthPx = layoutW,
        layoutHeightPx = layoutH,
        bitmapWidthPx = bmpW,
        bitmapHeightPx = bmpH,
        canvasScale = canvasScale,
    )
}

/** Escapes a Kotlin string into a valid double-quoted JavaScript string literal. */
internal fun toJsStringLiteral(value: String): String = buildString(value.length + 2) {
    append('"')
    for (ch in value) {
        when (ch) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            '\b' -> append("\\b")
            '\u000C' -> append("\\f")
            '\u2028' -> append("\\u2028")
            '\u2029' -> append("\\u2029")
            else -> if (ch.code < 0x20) {
                append(String.format(Locale.US, "\\u%04x", ch.code))
            } else {
                append(ch)
            }
        }
    }
    append('"')
}

/** Converts a Compose [Color] into an opaque `#RRGGBB` hex string blended over the card ground. */
internal fun colorToRgbHex(color: Color, dark: Boolean): String {
    val argb = color.toArgb()
    val alpha = ((argb ushr 24) and 0xFF) / 255f
    val ground = if (dark) 0x21 / 255f else 1f
    fun blend(channel: Int): Int {
        val c = (channel and 0xFF) / 255f
        return ((c * alpha + ground * (1f - alpha)) * 255f).roundToInt().coerceIn(0, 255)
    }
    return String.format(Locale.US, "#%02X%02X%02X", blend(argb ushr 16), blend(argb ushr 8), blend(argb))
}

/** Soft semantic Mermaid theme variables aligned with desktop and iOS in light and dark appearance. */
internal fun diagramThemeVariables(dark: Boolean): Map<String, String> {
    val surface = if (dark) "#141416" else "#FFFFFF"
    val text = if (dark) "#E9E9EA" else "#1F1F1F"
    val nodeBg = if (dark) "#202026" else "#FFFFFF"
    val nodeBorder = if (dark) "#34363F" else "#D5DAE3"
    val primaryBg = if (dark) "#1B2538" else "#EEF4FE"
    val primaryBorder = if (dark) "#324D78" else "#ADC9F7"
    val primaryInk = if (dark) "#9BC0FB" else "#164999"
    val clusterBg = if (dark) "#1A1B20" else "#F7F8FA"
    val edge = if (dark) "#626977" else "#9CA5B4"
    return linkedMapOf(
        "background" to surface,
        "mainBkg" to nodeBg,
        "primaryColor" to primaryBg,
        "secondaryColor" to nodeBg,
        "tertiaryColor" to clusterBg,
        "primaryBorderColor" to primaryBorder,
        "secondaryBorderColor" to nodeBorder,
        "tertiaryBorderColor" to nodeBorder,
        "nodeBorder" to nodeBorder,
        "clusterBkg" to clusterBg,
        "clusterBorder" to nodeBorder,
        "primaryTextColor" to primaryInk,
        "secondaryTextColor" to text,
        "tertiaryTextColor" to text,
        "textColor" to text,
        "titleColor" to text,
        "edgeLabelBackground" to surface,
        "lineColor" to edge,
        "fontFamily" to "Roboto, system-ui, sans-serif",
        "fontSize" to "13px",
    )
}

/** Bounded LRU cache with entry-count and optional byte-budget eviction (unit-testable on JVM). */
internal class RichRenderLruCache<K, V>(
    private val maxEntries: Int,
    private val maxBytes: Long = Long.MAX_VALUE,
    private val sizeOf: (V) -> Long = { 0L },
) {
    private val map = LinkedHashMap<K, V>(maxEntries.coerceAtLeast(1), 0.75f, true)
    private var currentBytes: Long = 0L

    fun get(key: K): V? = map[key]

    fun contains(key: K): Boolean = map.containsKey(key)

    /** Inserts [key] -> [value] and returns any keys evicted to stay within entry & byte budgets. */
    fun put(key: K, value: V): List<K> {
        val previous = map.put(key, value)
        if (previous != null) {
            currentBytes = (currentBytes - sizeOf(previous).coerceAtLeast(0L)).coerceAtLeast(0L)
        }
        currentBytes += sizeOf(value).coerceAtLeast(0L)
        if (map.size <= maxEntries && currentBytes <= maxBytes) return emptyList()
        val evicted = ArrayList<K>()
        val iter = map.entries.iterator()
        while ((map.size > maxEntries || (currentBytes > maxBytes && map.size > 1)) && iter.hasNext()) {
            val entry = iter.next()
            iter.remove()
            currentBytes = (currentBytes - sizeOf(entry.value).coerceAtLeast(0L)).coerceAtLeast(0L)
            evicted.add(entry.key)
        }
        return evicted
    }

    /** Evicts least-recently-used entries until [totalBytes] <= [targetBytes], returning evicted keys. */
    fun trimToBytes(targetBytes: Long): List<K> {
        val cap = targetBytes.coerceAtLeast(0L)
        if (currentBytes <= cap) return emptyList()
        val evicted = ArrayList<K>()
        val iter = map.entries.iterator()
        while (currentBytes > cap && iter.hasNext()) {
            val entry = iter.next()
            iter.remove()
            currentBytes = (currentBytes - sizeOf(entry.value).coerceAtLeast(0L)).coerceAtLeast(0L)
            evicted.add(entry.key)
        }
        return evicted
    }

    /** Clears all entries and returns every evicted key. */
    fun clear(): List<K> {
        if (map.isEmpty()) return emptyList()
        val evicted = ArrayList(map.keys)
        map.clear()
        currentBytes = 0L
        return evicted
    }

    val size: Int get() = map.size
    val totalBytes: Long get() = currentBytes
}

/**
 * Shared off-screen renderer for inline maths, display maths, Mermaid diagrams, and SVG blocks.
 *
 * Uses the bundled offline `assets/render/render.html` (KaTeX + Mermaid) in a single hidden
 * software-backed WebView, serializes render requests, and publishes crisp cached [ImageBitmap]
 * results to Compose via per-key [MutableState] slots so completing one block never recomposes
 * unrelated sibling formulas or diagrams.
 */
// Process-wide off-screen WebView uses a MutableContextWrapper that resets to applicationContext on
// detach, so no Activity instance is ever retained across its lifecycle.
@SuppressLint("StaticFieldLeak")
internal object RichBlockRenderer {
    private const val MAX_CACHED_RESULTS = 128
    private const val MAX_CACHED_BYTES = 32L * 1024L * 1024L
    private const val RENDER_ASSET_URL = "file:///android_asset/render/render.html"
    private const val BRIDGE_NAME = "KettuRenderHost"
    private const val JS_TIMEOUT_MS = 10_000L
    private const val VISUAL_STATE_TIMEOUT_MS = 220L
    private const val MIN_STAGE_LAYOUT_PX = 960
    private const val DEFAULT_STAGE_HEIGHT_PX = 480

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true }
    private val nextRequestId = AtomicInteger(1)

    // Per-key observable slots isolate recomposition strictly to the block whose render completed.
    private val slots = HashMap<RichRenderKey, MutableState<RichRenderResult?>>()
    private val lru = RichRenderLruCache<RichRenderKey, RichRenderResult>(
        maxEntries = MAX_CACHED_RESULTS,
        maxBytes = MAX_CACHED_BYTES,
        sizeOf = { result ->
            when (result) {
                is RichRenderResult.Drawn -> {
                    val bmpBytes = result.bitmap.width.toLong() * result.bitmap.height.toLong() * 4L
                    val xmlBytes = (result.svgXml?.length?.toLong() ?: 0L) * 2L
                    bmpBytes + xmlBytes
                }
                is RichRenderResult.Failed -> 128L
            }
        },
    )
    private val queue = ArrayDeque<Pair<RichRenderKey, WeakReference<Context>>>()
    private val queuedKeys = HashSet<RichRenderKey>()
    private var working = false
    private var prewarming = false
    private var hasCapturedNonBlankFrame = false

    private var webView: WebView? = null
    private var contextWrapper: MutableContextWrapper? = null
    private var attachedHost: WeakReference<ViewGroup>? = null
    private var pageReady = false
    private var pageLoadDeferred: CompletableDeferred<Boolean>? = null
    private var activeJsRequestId = -1
    private var activeJsDeferred: CompletableDeferred<String?>? = null

    /** Returns a cached result without creating a Compose subscription. */
    fun peekCached(key: RichRenderKey): RichRenderResult? = lru.get(key)

    /**
     * Observes ONLY the render state for [key], returning its cached result or null while pending.
     * Because each key has an isolated [MutableState], completing other keys never recomposes this caller.
     */
    fun peek(key: RichRenderKey): RichRenderResult? {
        val cached = lru.get(key)
        val slot = slots.getOrPut(key) { mutableStateOf(cached) }
        if (cached != null && slot.value == null) {
            slot.value = cached
        }
        return slot.value
    }

    /**
     * Warms Chromium, `render.html`, and KaTeX font faces during idle time so the first SVG,
     * Mermaid diagram, or math formula renders without cold-start WebView initialization stalls.
     */
    fun prewarm(context: Context) {
        if (pageReady || prewarming || working) return
        prewarming = true
        val ctxRef = WeakReference(context)
        scope.launch {
            try {
                val ctx = ctxRef.get() ?: return@launch
                val view = ensurePreparedWebView(ctx) ?: return@launch
                view.evaluateJavascript("window.kettuPrewarmFonts && window.kettuPrewarmFonts();", null)
            } finally {
                prewarming = false
            }
        }
    }

    /**
     * Releases the idle off-screen Chromium WebView and trims cached bitmaps when the app moves
     * to the background or Android signals memory pressure (`onTrimMemory` / `onLowMemory`).
     */
    fun trimMemory(level: Int) {
        scope.launch {
            if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
                releaseIdleWebView()
            }
            val evicted = when {
                level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> lru.clear()
                level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> lru.trimToBytes(8L * 1024L * 1024L)
                level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> lru.trimToBytes(4L * 1024L * 1024L)
                else -> emptyList()
            }
            evicted.forEach { oldKey ->
                slots.remove(oldKey)?.value = null
            }
        }
    }

    /** Tears down the off-screen WebView if no render is actively in flight. */
    private fun releaseIdleWebView() {
        if (working || queue.isNotEmpty()) return
        val existing = webView ?: return
        webView = null
        pageReady = false
        hasCapturedNonBlankFrame = false
        pageLoadDeferred?.cancel()
        pageLoadDeferred = null
        attachedHost = null
        runCatching {
            (existing.parent as? ViewGroup)?.removeView(existing)
            existing.stopLoading()
            existing.loadUrl("about:blank")
            existing.removeJavascriptInterface(BRIDGE_NAME)
            existing.destroy()
        }
        contextWrapper?.let { wrapper ->
            wrapper.baseContext = wrapper.applicationContext
        }
    }

    /** Schedules off-screen rendering for [key] if not already cached or queued. */
    fun request(context: Context, key: RichRenderKey) {
        if (lru.contains(key) || !queuedKeys.add(key)) return
        queue.addLast(key to WeakReference(context))
        if (working) return
        working = true
        scope.launch {
            try {
                while (queue.isNotEmpty()) {
                    val (nextKey, ctxRef) = queue.removeFirst()
                    queuedKeys.remove(nextKey)
                    if (lru.contains(nextKey)) continue
                    val ctx = ctxRef.get() ?: contextWrapper?.baseContext ?: continue
                    val rendered = renderOne(ctx, nextKey)
                    if (rendered != null) {
                        val evicted = lru.put(nextKey, rendered)
                        val slot = slots.getOrPut(nextKey) { mutableStateOf(rendered) }
                        slot.value = rendered
                        evicted.forEach { oldKey ->
                            slots.remove(oldKey)?.value = null
                        }
                    }
                }
            } finally {
                working = false
            }
        }
    }

    private suspend fun renderOne(context: Context, key: RichRenderKey): RichRenderResult? {
        val view = ensurePreparedWebView(context) ?: return null
        val density = context.resources.displayMetrics.density.takeIf { it > 0f } ?: 2f

        // Reset oversized software backing store back to compact bounds so tiny formulas never pay
        // for a lingering 2400x2400 surface from an earlier large diagram.
        val measureH = if (key.kind == RichRenderKind.INLINE_MATH) DEFAULT_STAGE_HEIGHT_PX else MIN_STAGE_LAYOUT_PX
        if (view.width != MIN_STAGE_LAYOUT_PX || view.height != measureH) {
            layoutWebView(view, MIN_STAGE_LAYOUT_PX, measureH)
        }

        val jsInvocation = buildRenderInvocation(key, density)
        val rawResponse = evaluateRenderAsync(view, jsInvocation)
            ?: return RichRenderResult.Failed(message = KettuStrings.t("Render timed out"))

        val parsed = runCatching { json.parseToJsonElement(rawResponse) as? JsonObject }.getOrNull()
            ?: return RichRenderResult.Failed(message = "")

        val ok = parsed["ok"]?.jsonPrimitive?.booleanOrNull == true
        if (!ok) {
            val message = parsed["message"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val start = parsed["start"]?.jsonPrimitive?.intOrNull ?: 0
            return RichRenderResult.Failed(message = message, errorStart = start)
        }

        val cssWidth = parsed["width"]?.jsonPrimitive?.doubleOrNull?.toFloat() ?: 0f
        val cssHeight = parsed["height"]?.jsonPrimitive?.doubleOrNull?.toFloat() ?: 0f
        val baseline = parsed["baseline"]?.jsonPrimitive?.doubleOrNull?.toFloat() ?: cssHeight
        val title = parsed["title"]?.jsonPrimitive?.contentOrNull
        val svgXml = parsed["svgXml"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val pngBase64 = parsed["pngBase64"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val dpr = parsed["dpr"]?.jsonPrimitive?.doubleOrNull?.toFloat()?.takeIf { it > 0f } ?: density

        // Fast path for SVG & Mermaid: decode exact <canvas>-rasterized PNG off the main thread.
        // Completely avoids WebView resizing, viewport stretch, clipping, and software-layer blank frames.
        if (pngBase64 != null && cssWidth > 0f && cssHeight > 0f) {
            val decoded = withContext(Dispatchers.Default) {
                runCatching {
                    val bytes = Base64.decode(pngBase64, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }.getOrNull()
            }
            if (decoded != null) {
                decoded.prepareToDraw()
                return RichRenderResult.Drawn(
                    bitmap = decoded.asImageBitmap(),
                    widthDp = cssWidth,
                    heightDp = cssHeight,
                    baselineDp = baseline.coerceIn(0f, cssHeight),
                    title = title,
                    svgXml = svgXml,
                )
            }
        }

        val geometry = computeRenderBitmapGeometry(
            cssWidth = cssWidth,
            cssHeight = cssHeight,
            pixelRatio = dpr,
        ) ?: return RichRenderResult.Failed(message = "")

        val targetLayoutW = max(geometry.layoutWidthPx, MIN_STAGE_LAYOUT_PX)
        val targetLayoutH = max(geometry.layoutHeightPx, DEFAULT_STAGE_HEIGHT_PX)
        val resized = view.width < targetLayoutW || view.height < targetLayoutH
        if (resized) {
            layoutWebView(view, targetLayoutW, targetLayoutH)
            delay(24L)
        }
        view.scrollTo(0, 0)
        awaitVisualState(view)

        var bitmap = captureStageBitmap(view, geometry)
        // Cold-start or post-resize software rasterization can occasionally flush one frame late;
        // verify non-blank pixels whenever this is the first frame or the WebView just resized.
        if (bitmap != null && (!hasCapturedNonBlankFrame || resized)) {
            if (hasVisiblePixels(bitmap)) {
                hasCapturedNonBlankFrame = true
            } else {
                delay(64L)
                awaitVisualState(view)
                val retry = captureStageBitmap(view, geometry)
                if (retry != null && hasVisiblePixels(retry)) {
                    hasCapturedNonBlankFrame = true
                    bitmap.recycle()
                    bitmap = retry
                } else {
                    retry?.recycle()
                }
            }
        }
        val finalBitmap = bitmap ?: return RichRenderResult.Failed(message = "")
        // Pre-warm GPU texture upload ahead of the first Compose draw frame.
        finalBitmap.prepareToDraw()

        return RichRenderResult.Drawn(
            bitmap = finalBitmap.asImageBitmap(),
            widthDp = geometry.widthDp,
            heightDp = geometry.heightDp,
            baselineDp = baseline.coerceIn(0f, geometry.heightDp),
            title = title,
            svgXml = svgXml,
        )
    }

    private fun buildRenderInvocation(key: RichRenderKey, density: Float): String = when (key.kind) {
        RichRenderKind.INLINE_MATH ->
            "window.kettuMath(${toJsStringLiteral(key.source)}, false, ${toJsStringLiteral(key.colorHex)}, ${key.fontSizeCss})"
        RichRenderKind.DISPLAY_MATH ->
            "window.kettuMath(${toJsStringLiteral(key.source)}, true, ${toJsStringLiteral(key.colorHex)}, ${key.fontSizeCss})"
        RichRenderKind.MERMAID -> {
            val varsJson = diagramThemeVariables(key.dark).entries.joinToString(
                prefix = "{",
                postfix = "}",
            ) { (k, v) -> "${toJsStringLiteral(k)}:${toJsStringLiteral(v)}" }
            "window.kettuMermaid(${toJsStringLiteral(key.source)}, $varsJson, $density, $MAX_RENDER_BITMAP_SIDE_PX)"
        }
        RichRenderKind.SVG ->
            "window.kettuSvg(${toJsStringLiteral(key.source)}, $density, $MAX_RENDER_BITMAP_SIDE_PX)"
    }

    private suspend fun evaluateRenderAsync(view: WebView, callExpression: String): String? {
        val reqId = nextRequestId.getAndIncrement()
        val deferred = CompletableDeferred<String?>()
        activeJsRequestId = reqId
        activeJsDeferred = deferred

        val script = """
            (async () => {
              try {
                const res = await $callExpression;
                await new Promise((resolve) => {
                  let done = false;
                  const finish = () => { if (!done) { done = true; resolve(); } };
                  setTimeout(finish, 40);
                  requestAnimationFrame(finish);
                });
                const payload = (res && typeof res === 'object')
                  ? Object.assign({}, res, { dpr: window.devicePixelRatio || 1 })
                  : { ok: false, message: 'Invalid render result', start: 0 };
                window.$BRIDGE_NAME.onRenderDone($reqId, JSON.stringify(payload));
              } catch (e) {
                window.$BRIDGE_NAME.onRenderDone($reqId, JSON.stringify({
                  ok: false,
                  message: e && e.message ? String(e.message) : String(e),
                  start: 0
                }));
              }
            })();
        """.trimIndent()

        view.evaluateJavascript(script, null)
        val result = withTimeoutOrNull(JS_TIMEOUT_MS) { deferred.await() }
        if (activeJsRequestId == reqId) {
            activeJsDeferred = null
            activeJsRequestId = -1
        }
        return result
    }

    private suspend fun awaitVisualState(view: WebView) {
        val ready = CompletableDeferred<Unit>()
        val reqId = nextRequestId.getAndIncrement().toLong()
        view.postVisualStateCallback(
            reqId,
            object : WebView.VisualStateCallback() {
                override fun onComplete(requestId: Long) {
                    if (requestId == reqId) {
                        ready.complete(Unit)
                    }
                }
            },
        )
        withTimeoutOrNull(VISUAL_STATE_TIMEOUT_MS) { ready.await() }
    }

    private fun captureStageBitmap(view: WebView, geometry: RenderBitmapGeometry): Bitmap? {
        return runCatching {
            if (view.width < geometry.layoutWidthPx || view.height < geometry.layoutHeightPx) {
                layoutWebView(
                    view,
                    max(view.width, geometry.layoutWidthPx),
                    max(view.height, geometry.layoutHeightPx),
                )
            }
            val bitmap = createBitmap(
                width = geometry.bitmapWidthPx,
                height = geometry.bitmapHeightPx,
                config = Bitmap.Config.ARGB_8888,
            )
            val canvas = Canvas(bitmap)
            if (geometry.canvasScale != 1f) {
                canvas.scale(geometry.canvasScale, geometry.canvasScale)
            }
            view.draw(canvas)
            bitmap
        }.getOrNull()
    }

    private fun hasVisiblePixels(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return false
        val stepX = max(1, w / 20)
        val stepY = max(1, h / 20)
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                if ((bitmap.getPixel(x, y) ushr 24) != 0) return true
                x += stepX
            }
            y += stepY
        }
        return false
    }

    private fun layoutWebView(view: WebView, widthPx: Int, heightPx: Int) {
        val lp = view.layoutParams
        if (lp != null && (lp.width != widthPx || lp.height != heightPx)) {
            lp.width = widthPx
            lp.height = heightPx
            view.layoutParams = lp
        }
        val wSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        view.measure(wSpec, hSpec)
        view.layout(0, 0, widthPx, heightPx)
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private suspend fun ensurePreparedWebView(context: Context): WebView? {
        val activity = context.findActivity()
        val existing = webView
        if (existing != null) {
            attachOffscreenIfPossible(existing, activity)
            if (pageReady) return existing
            val pending = pageLoadDeferred
            if (pending != null) {
                val loaded = withTimeoutOrNull(JS_TIMEOUT_MS) { pending.await() } == true
                return if (loaded && pageReady) existing else null
            }
        }

        val appCtx = context.applicationContext
        val wrapper = MutableContextWrapper(activity ?: appCtx)
        contextWrapper = wrapper

        val created = runCatching {
            WebView(wrapper).apply {
                // Software layer guarantees `draw(Canvas)` rasterizes off-screen content reliably
                // across Android API levels without depending on an on-screen hardware surface.
                setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                setBackgroundColor(AndroidColor.TRANSPARENT)
                isClickable = false
                isFocusable = false
                isFocusableInTouchMode = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                translationX = -10_000f
                settings.apply {
                    javaScriptEnabled = true
                    allowFileAccess = true
                    @Suppress("DEPRECATION")
                    allowFileAccessFromFileURLs = true
                    @Suppress("DEPRECATION")
                    allowUniversalAccessFromFileURLs = false
                    allowContentAccess = false
                    domStorageEnabled = false
                    blockNetworkLoads = true
                    textZoom = 100
                    useWideViewPort = true
                    loadWithOverviewMode = false
                    setSupportZoom(false)
                    builtInZoomControls = false
                    displayZoomControls = false
                }
                addJavascriptInterface(RenderBridge(), BRIDGE_NAME)
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val url = request?.url?.toString()
                        return pageReady || url != RENDER_ASSET_URL
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (url == RENDER_ASSET_URL) {
                            pageReady = true
                            pageLoadDeferred?.complete(true)
                        }
                    }
                }
            }
        }.getOrNull() ?: return null

        webView = created
        attachOffscreenIfPossible(created, activity)
        layoutWebView(created, MIN_STAGE_LAYOUT_PX, MIN_STAGE_LAYOUT_PX)

        val deferred = CompletableDeferred<Boolean>()
        pageLoadDeferred = deferred
        pageReady = false
        created.loadUrl(RENDER_ASSET_URL)

        val loaded = withTimeoutOrNull(JS_TIMEOUT_MS) { deferred.await() } == true
        return if (loaded && pageReady) created else null
    }

    private fun attachOffscreenIfPossible(view: WebView, activity: Activity?) {
        if (activity == null || activity.isFinishing || activity.isDestroyed) return
        val contentRoot = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        if (attachedHost?.get() === contentRoot && view.parent === contentRoot) return

        (view.parent as? ViewGroup)?.removeView(view)
        contextWrapper?.baseContext = activity
        val params = FrameLayout.LayoutParams(MIN_STAGE_LAYOUT_PX, MIN_STAGE_LAYOUT_PX)
        contentRoot.addView(view, 0, params)
        attachedHost = WeakReference(contentRoot)
        view.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit
                override fun onViewDetachedFromWindow(v: View) {
                    v.removeOnAttachStateChangeListener(this)
                    if (attachedHost?.get() === contentRoot) {
                        attachedHost = null
                    }
                    contextWrapper?.baseContext = activity.applicationContext
                }
            },
        )
    }

    private class RenderBridge {
        @JavascriptInterface
        fun onRenderDone(requestId: Int, payloadJson: String) {
            scope.launch {
                if (activeJsRequestId == requestId) {
                    activeJsDeferred?.complete(payloadJson)
                }
            }
        }
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
