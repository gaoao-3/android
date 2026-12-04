package sh.kettu.android.theme

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser as ComposePathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.PathParser
import androidx.core.graphics.createBitmap
import sh.kettu.android.R
import sh.kettu.android.system.KettuAppIcon
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** 缓存构建好的 Compose ImageVector，避免列表滚动重复解析 SVG 路径。 */
private val iconVectorCache = ConcurrentHashMap<KettuIcon, ImageVector>()

/** 将 KettuIcon 转换为 24dp 视口的 Compose ImageVector（线宽 1.8，与桌面端 Hugeicons 保持一致）。 */
fun KettuIcon.toImageVector(): ImageVector = iconVectorCache.getOrPut(this) {
    ImageVector.Builder(
        name = key,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        for (p in paths) {
            val nodes = try {
                ComposePathParser().parsePathString(p.d).toNodes()
            } catch (_: Throwable) {
                continue
            }
            addPath(
                pathData = nodes,
                fill = if (p.filled) SolidColor(Color.Black) else null,
                stroke = if (p.filled) null else SolidColor(Color.Black),
                strokeLineWidth = p.strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
}

/** 绘制 Kettu 套件线条图标（Hugeicons）。 */
@Composable
fun KettuIconView(
    icon: KettuIcon,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = null,
) {
    Icon(
        imageVector = remember(icon) { icon.toImageVector() },
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        tint = tint,
    )
}

/** Drawable preview resource for each selectable [KettuAppIcon] variant. */
fun KettuAppIcon.previewDrawableRes(): Int = when (this) {
    KettuAppIcon.Default -> R.drawable.app_icon_preview_kettu
    KettuAppIcon.Ink -> R.drawable.app_icon_preview_ink
    KettuAppIcon.Paper -> R.drawable.app_icon_preview_paper
    KettuAppIcon.OrangeFlat -> R.drawable.app_icon_preview_orange_flat
    KettuAppIcon.InkSheets -> R.drawable.app_icon_preview_ink_sheets
    KettuAppIcon.PaperSheets -> R.drawable.app_icon_preview_paper_sheets
}

/**
 * Official rounded-square Kettu app icon. Follows the user's selected app icon via
 * [LocalKettuAppIcon] unless [appIcon] pins a specific variant.
 */
@Composable
fun KettuBrandIcon(
    size: Dp,
    modifier: Modifier = Modifier,
    appIcon: KettuAppIcon = LocalKettuAppIcon.current,
    elevated: Boolean = size >= 48.dp,
    contentDescription: String? = null,
) {
    val colors = Palette.colors
    val shape = RoundedCornerShape(size * 0.225f)
    val borderColor = if (colors.isDark) {
        Color.White.copy(alpha = 0.16f)
    } else {
        Color.Black.copy(alpha = 0.10f)
    }
    val shadowElevation = when {
        !elevated -> 0.dp
        size >= 72.dp -> 10.dp
        else -> 6.dp
    }
    val shadowColor = if (colors.isDark) {
        Color.Black.copy(alpha = 0.45f)
    } else {
        Color(0x331E325A)
    }
    Image(
        painter = painterResource(id = appIcon.previewDrawableRes()),
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .then(
                if (shadowElevation > 0.dp) {
                    Modifier.shadow(
                        elevation = shadowElevation,
                        shape = shape,
                        ambientColor = shadowColor,
                        spotColor = shadowColor,
                    )
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .border(0.5.dp, borderColor, shape),
    )
}

// HostSystemIcon is implemented in HostSystemIcons.kt (same package) with full OS & Linux distro branding.

/**
 * 规范化 SVG 路径中 `a`/`A` 椭圆弧命令的紧凑标志位（如 `00`、`01`、`10`、`11` 后紧贴坐标），
 * 解决 AndroidX `PathParser` 不支持无分隔弧线标志导致越界或解析失败的问题。
 */
internal fun normalizeSvgArcFlags(d: String): String {
    if (!d.contains('a') && !d.contains('A')) return d
    val out = StringBuilder(d.length + 24)
    val n = d.length
    var i = 0

    fun skipSep() {
        while (i < n && (d[i] == ' ' || d[i] == ',' || d[i] == '\t' || d[i] == '\n' || d[i] == '\r')) i++
    }

    fun readNumber(): String? {
        skipSep()
        if (i >= n) return null
        val start = i
        if (d[i] == '+' || d[i] == '-') i++
        var hasDigit = false
        while (i < n && d[i] in '0'..'9') {
            hasDigit = true
            i++
        }
        if (i < n && d[i] == '.') {
            i++
            while (i < n && d[i] in '0'..'9') {
                hasDigit = true
                i++
            }
        }
        if (!hasDigit) {
            i = start
            return null
        }
        if (i < n && (d[i] == 'e' || d[i] == 'E')) {
            val expStart = i
            i++
            if (i < n && (d[i] == '+' || d[i] == '-')) i++
            var expDigits = false
            while (i < n && d[i] in '0'..'9') {
                expDigits = true
                i++
            }
            if (!expDigits) i = expStart
        }
        return d.substring(start, i)
    }

    fun readFlag(): Char? {
        skipSep()
        if (i >= n) return null
        val ch = d[i]
        return if (ch == '0' || ch == '1') {
            i++
            ch
        } else {
            null
        }
    }

    while (i < n) {
        val ch = d[i]
        if (ch == 'a' || ch == 'A') {
            out.append(ch)
            i++
            var firstTuple = true
            while (true) {
                val save = i
                val rx = readNumber()
                val ry = if (rx != null) readNumber() else null
                val rot = if (ry != null) readNumber() else null
                val large = if (rot != null) readFlag() else null
                val sweep = if (large != null) readFlag() else null
                val x = if (sweep != null) readNumber() else null
                val y = if (x != null) readNumber() else null
                if (rx == null || ry == null || rot == null || large == null || sweep == null || x == null || y == null) {
                    i = save
                    break
                }
                if (!firstTuple) out.append(' ')
                out.append(rx).append(' ')
                    .append(ry).append(' ')
                    .append(rot).append(' ')
                    .append(large).append(' ')
                    .append(sweep).append(' ')
                    .append(x).append(' ')
                    .append(y)
                firstTuple = false
            }
        } else {
            out.append(ch)
            i++
        }
    }
    return out.toString()
}

// MARK: Agent 矢量标志数据结构与离屏光栅化缓存（列表滚动零开销）

data class MarkColor(val light: Long, val dark: Long, val opacity: Float = 1f) {
    fun resolveArgb(isDark: Boolean, layerOpacity: Float): Int {
        val base = if (isDark) dark else light
        val a = (((base ushr 24) and 0xFF) * opacity * layerOpacity).toInt().coerceIn(0, 255)
        return (a shl 24) or (base.toInt() and 0x00FFFFFF)
    }
}

data class MarkStop(val color: MarkColor, val offset: Float)

data class MarkGradient(
    val stops: List<MarkStop>,
    val radial: Boolean,
    val points: FloatArray,
    val objectBox: Boolean = true,
    val transform: FloatArray? = null,
)

sealed interface MarkPaint {
    data object Ink : MarkPaint
    data class Solid(val color: MarkColor) : MarkPaint
    data class Grad(val gradient: MarkGradient) : MarkPaint
}

data class MarkStroke(
    val width: Float,
    val cap: String = "butt",
    val join: String = "miter",
    val dash: FloatArray? = null,
)

data class MarkLayer(
    val d: String,
    val paint: MarkPaint,
    val transform: FloatArray? = null,
    val evenOdd: Boolean = false,
    val stroke: MarkStroke? = null,
    val opacity: Float = 1f,
    val blur: Float = 0f,
    val clip: String? = null,
    val clipTransform: FloatArray? = null,
)

data class MarkArt(
    val vbX: Float,
    val vbY: Float,
    val vbW: Float,
    val vbH: Float,
    val color: List<MarkLayer>,
    val mono: List<MarkLayer>,
)

private class CachedAgentMark(val bitmap: Bitmap) {
    val imageBitmap: ImageBitmap by lazy(LazyThreadSafetyMode.PUBLICATION) { bitmap.asImageBitmap() }
}

private val agentMarkCache = ConcurrentHashMap<String, CachedAgentMark>()

/** Normalizes an agent id to its AgentMarkArt harness key (handling aliases and `harness~profile` suffixes). */
fun normalizeHarnessMarkId(agentId: String?): String {
    val base = agentId.orEmpty().substringBefore("~").trim().lowercase(java.util.Locale.US)
    return when (base) {
        "claude" -> "claude-code"
        "gemini-cli" -> "gemini"
        "deepseek-harness" -> "deepseek"
        "kimi-code" -> "kimi"
        else -> base
    }
}

/** Offscreen-rasterizes and returns an Android Bitmap for an official harness mark (for live notifications/widgets). */
fun renderAgentMarkBitmap(
    agentId: String?,
    pxSize: Int,
    isDark: Boolean,
    mono: Boolean = false,
    inkArgb: Int = if (isDark) 0xFFFFFFFF.toInt() else 0xFF111827.toInt(),
): Bitmap? {
    val harness = normalizeHarnessMarkId(agentId)
    if (harness.isEmpty()) return null
    val art = AgentMarkArt.of(harness) ?: return null
    if (mono && art.mono.isEmpty()) return null
    if (!mono && art.color.isEmpty()) return null
    return rasterizeAgentMarkCached(harness, art, pxSize, isDark, mono, inkArgb).bitmap
}

/** Converts an SVG [a,b,c,d,e,f] affine matrix into an Android [Matrix]. */
private fun svgMatrix(m: FloatArray?): Matrix {
    val matrix = Matrix()
    if (m != null && m.size == 6) {
        matrix.setValues(floatArrayOf(m[0], m[2], m[4], m[1], m[3], m[5], 0f, 0f, 1f))
    }
    return matrix
}

/**
 * Offscreen-rasterizes and caches an official bundled harness vector mark from [AgentMarkArt].
 * Returns null if the harness has no bundled vector mark.
 */
fun rasterizeAgentMarkBitmap(
    agentId: String,
    pxSize: Int,
    isDark: Boolean,
    mono: Boolean,
    inkArgb: Int,
): Bitmap? {
    val harness = agentId.substringBefore("~")
    val art = AgentMarkArt.of(harness) ?: return null
    return rasterizeAgentMarkCached(harness, art, pxSize, isDark, mono, inkArgb).bitmap
}

/** Offscreen-rasterizes and caches an agent mark in a single shared cache for Compose and notifications. */
private fun rasterizeAgentMarkCached(
    harness: String,
    art: MarkArt,
    pxSize: Int,
    isDark: Boolean,
    mono: Boolean,
    inkArgb: Int,
): CachedAgentMark {
    val key = "$harness|$pxSize|$isDark|$mono|${if (mono) inkArgb else 0}"
    return agentMarkCache.getOrPut(key) {
        val safePx = max(8, pxSize)
        val bitmap = createBitmap(safePx, safePx)
        val canvas = AndroidCanvas(bitmap)
        val scale = min(safePx / max(1f, art.vbW), safePx / max(1f, art.vbH))
        val tx = (safePx - art.vbW * scale) / 2f - art.vbX * scale
        val ty = (safePx - art.vbH * scale) / 2f - art.vbY * scale
        val rootMatrix = Matrix().apply {
            postScale(scale, scale)
            postTranslate(tx, ty)
        }
        canvas.concat(rootMatrix)

        val layers = if (mono) art.mono else art.color
        for (layer in layers) {
            val rawPath = try {
                PathParser.createPathFromPathData(normalizeSvgArcFlags(layer.d))
            } catch (_: Throwable) {
                null
            } ?: continue
            val path = Path(rawPath).apply {
                fillType = if (layer.evenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
                if (layer.transform != null) transform(svgMatrix(layer.transform))
            }
            val bounds = RectF()
            path.computeBounds(bounds, true)

            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            if (layer.stroke != null) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = layer.stroke.width
                paint.strokeCap = when (layer.stroke.cap) {
                    "round" -> Paint.Cap.ROUND
                    "square" -> Paint.Cap.SQUARE
                    else -> Paint.Cap.BUTT
                }
                paint.strokeJoin = when (layer.stroke.join) {
                    "round" -> Paint.Join.ROUND
                    "bevel" -> Paint.Join.BEVEL
                    else -> Paint.Join.MITER
                }
            } else {
                paint.style = Paint.Style.FILL
            }

            if (layer.blur > 0.05f) {
                paint.maskFilter = BlurMaskFilter(layer.blur, BlurMaskFilter.Blur.NORMAL)
            }

            when (val p = layer.paint) {
                is MarkPaint.Ink -> {
                    val a = (((inkArgb ushr 24) and 0xFF) * layer.opacity).toInt().coerceIn(0, 255)
                    paint.color = (a shl 24) or (inkArgb and 0x00FFFFFF)
                }
                is MarkPaint.Solid -> {
                    paint.color = p.color.resolveArgb(isDark, layer.opacity)
                }
                is MarkPaint.Grad -> {
                    val g = p.gradient
                    if (g.stops.isNotEmpty()) {
                        val stopColors = IntArray(g.stops.size) { i ->
                            g.stops[i].color.resolveArgb(isDark, layer.opacity)
                        }
                        val stopPos = FloatArray(g.stops.size) { i -> g.stops[i].offset.coerceIn(0f, 1f) }
                        val shader: Shader = if (g.radial && g.points.size >= 3) {
                            val cx = if (g.objectBox) bounds.left + g.points[0] * bounds.width() else g.points[0]
                            val cy = if (g.objectBox) bounds.top + g.points[1] * bounds.height() else g.points[1]
                            val r = max(0.01f, if (g.objectBox) g.points[2] * max(bounds.width(), bounds.height()) else g.points[2])
                            RadialGradient(cx, cy, r, stopColors, stopPos, Shader.TileMode.CLAMP)
                        } else if (g.points.size >= 4) {
                            val x1 = if (g.objectBox) bounds.left + g.points[0] * bounds.width() else g.points[0]
                            val y1 = if (g.objectBox) bounds.top + g.points[1] * bounds.height() else g.points[1]
                            val x2 = if (g.objectBox) bounds.left + g.points[2] * bounds.width() else g.points[2]
                            val y2 = if (g.objectBox) bounds.top + g.points[3] * bounds.height() else g.points[3]
                            LinearGradient(x1, y1, x2, y2, stopColors, stopPos, Shader.TileMode.CLAMP)
                        } else {
                            paint.color = stopColors.first()
                            LinearGradient(0f, 0f, 1f, 0f, stopColors, stopPos, Shader.TileMode.CLAMP)
                        }
                        if (g.transform != null) shader.setLocalMatrix(svgMatrix(g.transform))
                        paint.shader = shader
                    }
                }
            }

            canvas.save()
            if (layer.clip != null) {
                val clipPath = try {
                    PathParser.createPathFromPathData(normalizeSvgArcFlags(layer.clip))
                } catch (_: Throwable) {
                    null
                }
                if (clipPath != null) {
                    if (layer.clipTransform != null) clipPath.transform(svgMatrix(layer.clipTransform))
                    canvas.clipPath(clipPath)
                }
            }
            canvas.drawPath(path, paint)
            canvas.restore()
        }
        CachedAgentMark(bitmap)
    }
}

/** Offscreen-rasterizes and caches multi-layer vector art (shared by agent marks and host OS marks). */
internal fun rasterizeMarkArt(
    cacheKey: String,
    art: MarkArt,
    pxSize: Int,
    isDark: Boolean,
    mono: Boolean,
    inkArgb: Int,
): ImageBitmap = rasterizeAgentMarkCached(cacheKey, art, pxSize, isDark, mono, inkArgb).imageBitmap
private fun rasterizeAgentMark(
    harness: String,
    art: MarkArt,
    pxSize: Int,
    isDark: Boolean,
    mono: Boolean,
    inkArgb: Int,
): ImageBitmap = rasterizeMarkArt(harness, art, pxSize, isDark, mono, inkArgb)

/** 绘制 Agent 品牌标志（全量 40+ harness 1:1 复刻桌面端与 iOS 端，缺失时回退首字母方块）。 */
@Composable
fun AgentMark(
    agentId: String,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    mono: Boolean = false,
) {
    val harness = remember(agentId) { agentId.substringBefore("~") }
    val art = remember(harness) { AgentMarkArt.of(harness) }
    val colors = Palette.colors
    val tint = if (mono) LocalContentColor.current else colors.ink
    if (art != null) {
        val density = LocalDensity.current
        val pxSize = ceil(with(density) { size.toPx() }).toInt().coerceAtLeast(16)
        val bmp = remember(harness, pxSize, colors.isDark, mono, tint) {
            rasterizeAgentMark(harness, art, pxSize, colors.isDark, mono, tint.toArgb())
        }
        Image(
            bitmap = bmp,
            contentDescription = null,
            modifier = modifier.size(size),
        )
    } else {
        val initial = (agentId.firstOrNull()?.uppercaseChar() ?: 'A').toString()
        Box(
            modifier = modifier
                .size(size)
                .background(
                    if (mono) Color.Transparent else colors.subtle,
                    RoundedCornerShape(size * 0.25f),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initial,
                fontSize = (size.value * 0.58f).sp,
                fontWeight = FontWeight.SemiBold,
                color = if (mono) tint else colors.ink2,
            )
        }
    }
}
