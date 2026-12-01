/*
 * Adapted from Kyant0/AndroidLiquidGlass (v1.0.6), Copyright 2025 Kyant.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package sh.kettu.android.ui.glass

import android.graphics.BlurMaskFilter
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.FloatRange
import androidx.annotation.RequiresApi
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.DefaultCameraDistance
import androidx.compose.ui.graphics.DefaultShadowColor
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawTransform
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toAndroidTileMode
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtLeast
import androidx.compose.ui.util.fastCoerceAtMost
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

// ============================================================================
// Backdrop capture (source layer)
// ============================================================================

interface GlassBackdrop {
    val isCoordinatesDependent: Boolean

    fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    )
}

private val DefaultLayerOnDraw: ContentDrawScope.() -> Unit = { drawContent() }

@Composable
fun rememberGlassBackdrop(
    graphicsLayer: GraphicsLayer = rememberGraphicsLayer(),
    onDraw: ContentDrawScope.() -> Unit = DefaultLayerOnDraw,
): LayerGlassBackdrop = remember(graphicsLayer, onDraw) {
    graphicsLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
    LayerGlassBackdrop(graphicsLayer, onDraw)
}

@Composable
fun rememberCombinedGlassBackdrop(vararg backdrops: GlassBackdrop): CombinedGlassBackdrop =
    remember(*backdrops) { CombinedGlassBackdrop(backdrops.toList()) }

@Stable
class CombinedGlassBackdrop internal constructor(
    private val backdrops: List<GlassBackdrop>,
) : GlassBackdrop {
    override val isCoordinatesDependent: Boolean = backdrops.any { it.isCoordinatesDependent }

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        backdrops.forEach { child ->
            with(child) { drawBackdrop(density, coordinates, layerBlock) }
        }
    }
}

@Stable
class LayerGlassBackdrop internal constructor(
    val graphicsLayer: GraphicsLayer,
    internal val onDraw: ContentDrawScope.() -> Unit,
) : GlassBackdrop {

    override val isCoordinatesDependent: Boolean = true

    internal var layerCoordinates: LayoutCoordinates? by mutableStateOf(null)

    private var inverseLayerScope: InverseLayerScope? = null

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        val targetCoords = coordinates ?: return
        val sourceCoords = layerCoordinates ?: return
        if (!targetCoords.isAttached || !sourceCoords.isAttached) return

        withTransform({
            if (layerBlock != null) {
                with(obtainInverseLayerScope()) { inverseTransform(density, layerBlock) }
            }
            val offset = try {
                sourceCoords.localPositionOf(targetCoords)
            } catch (_: Exception) {
                targetCoords.positionInWindow() - sourceCoords.positionInWindow()
            }
            translate(-offset.x, -offset.y)
        }) {
            drawLayer(graphicsLayer)
        }
    }

    private fun obtainInverseLayerScope(): InverseLayerScope =
        inverseLayerScope?.apply { reset() } ?: InverseLayerScope().also { inverseLayerScope = it }
}

/**
 * Records this subtree into [backdrop] so overlapping floating chrome can sample, blur, and refract
 * the live pixels underneath. When [enabled] is false (e.g. during route transitions), detaching
 * skips both offscreen recording and per-pill AGSL blur/refraction shaders, saving ~2–5ms/frame on
 * RenderThread so route springs stay locked at 120 Hz.
 */
fun Modifier.glassBackdropSource(
    backdrop: LayerGlassBackdrop?,
    enabled: Boolean = true,
): Modifier = if (enabled && backdrop != null) {
    this then LayerGlassBackdropElement(backdrop)
} else {
    this
}

private class LayerGlassBackdropElement(
    val backdrop: LayerGlassBackdrop,
) : ModifierNodeElement<LayerGlassBackdropNode>() {

    override fun create(): LayerGlassBackdropNode = LayerGlassBackdropNode(backdrop)

    override fun update(node: LayerGlassBackdropNode) {
        node.backdrop = backdrop
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "glassBackdropSource"
        properties["backdrop"] = backdrop
    }

    override fun equals(other: Any?): Boolean =
        this === other || (other is LayerGlassBackdropElement && backdrop == other.backdrop)

    override fun hashCode(): Int = backdrop.hashCode()
}

private class LayerGlassBackdropNode(
    var backdrop: LayerGlassBackdrop,
) : DrawModifierNode, GlobalPositionAwareModifierNode, Modifier.Node() {

    override fun ContentDrawScope.draw() {
        val width = size.width.toInt()
        val height = size.height.toInt()
        if (width > 0 && height > 0) {
            // Record the subtree ONCE into the offscreen GraphicsLayer and blit it to screen via
            // drawLayer() — avoids walking & recording the entire LazyColumn twice every frame.
            recordLayer(
                density = requireDensity(),
                layer = backdrop.graphicsLayer,
                size = IntSize(width, height),
            ) {
                backdrop.onDraw(this@draw)
            }
            drawLayer(backdrop.graphicsLayer)
        } else {
            drawContent()
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            backdrop.layerCoordinates = coordinates
        }
    }

    override fun onDetach() {
        backdrop.layerCoordinates = null
    }
}

// ============================================================================
// RuntimeShader cache & BackdropEffectScope
// ============================================================================

sealed interface RuntimeShaderCache {
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun obtainRuntimeShader(key: String, source: String): RuntimeShader
}

internal class RuntimeShaderCacheImpl : RuntimeShaderCache {
    private val runtimeShaders = mutableMapOf<String, RuntimeShader>()

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun obtainRuntimeShader(key: String, source: String): RuntimeShader =
        runtimeShaders.getOrPut(key) { RuntimeShader(source) }

    fun clear() {
        runtimeShaders.clear()
    }
}

sealed interface GlassEffectScope : Density {
    val size: Size
    val layoutDirection: LayoutDirection
    val shape: Shape
    var padding: Float
    var renderEffect: RenderEffect?

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun obtainRuntimeShader(key: String, source: String): RuntimeShader
}

internal abstract class GlassEffectScopeImpl : GlassEffectScope {
    override var density: Float = 1f
    override var fontScale: Float = 1f
    override var size: Size = Size.Unspecified
    override var layoutDirection: LayoutDirection = LayoutDirection.Ltr
    override var padding: Float = 0f
    override var renderEffect: RenderEffect? = null

    private val shaderCache = RuntimeShaderCacheImpl()

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun obtainRuntimeShader(key: String, source: String): RuntimeShader =
        shaderCache.obtainRuntimeShader(key, source)

    fun update(scope: DrawScope): Boolean {
        val newDensity = scope.density
        val newFontScale = scope.fontScale
        val newSize = scope.size
        val newLayoutDirection = scope.layoutDirection

        val changed = newDensity != density ||
            newFontScale != fontScale ||
            newSize != size ||
            newLayoutDirection != layoutDirection

        if (changed) {
            density = newDensity
            fontScale = newFontScale
            size = newSize
            layoutDirection = newLayoutDirection
        }
        return changed
    }

    fun apply(effects: GlassEffectScope.() -> Unit) {
        padding = 0f
        renderEffect = null
        effects()
    }

    fun reset() {
        density = 1f
        fontScale = 1f
        size = Size.Unspecified
        layoutDirection = LayoutDirection.Ltr
        padding = 0f
        renderEffect = null
        shaderCache.clear()
    }
}

// ============================================================================
// Effects: RenderEffect chaining, Blur, Color controls / Vibrancy, AGSL Lens
// ============================================================================

fun GlassEffectScope.chainEffect(effect: RenderEffect) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val current = renderEffect
    renderEffect = if (current != null) {
        RenderEffect.createChainEffect(effect, current)
    } else {
        effect
    }
}

fun GlassEffectScope.blur(
    @FloatRange(from = 0.0) radius: Float,
    edgeTreatment: TileMode = TileMode.Clamp,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    if (radius <= 0f) return

    if (edgeTreatment != TileMode.Clamp || renderEffect != null) {
        if (radius > padding) {
            padding = radius
        }
    }

    val current = renderEffect
    renderEffect = if (current != null) {
        RenderEffect.createBlurEffect(radius, radius, current, edgeTreatment.toAndroidTileMode())
    } else {
        RenderEffect.createBlurEffect(radius, radius, edgeTreatment.toAndroidTileMode())
    }
}

fun GlassEffectScope.colorFilter(colorFilter: ColorFilter) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val current = renderEffect
    renderEffect = if (current != null) {
        RenderEffect.createColorFilterEffect(colorFilter, current)
    } else {
        RenderEffect.createColorFilterEffect(colorFilter)
    }
}

fun GlassEffectScope.colorControls(
    brightness: Float = 0f,
    contrast: Float = 1f,
    saturation: Float = 1f,
) {
    if (brightness == 0f && contrast == 1f && saturation == 1f) return
    colorFilter(colorControlsColorFilter(brightness, contrast, saturation))
}

fun GlassEffectScope.vibrancy() {
    colorFilter(VibrantColorFilter)
}

private val VibrantColorFilter = colorControlsColorFilter(saturation = 1.45f)

private fun colorControlsColorFilter(
    brightness: Float = 0f,
    contrast: Float = 1f,
    saturation: Float = 1f,
): ColorFilter {
    val invSat = 1f - saturation
    val r = 0.213f * invSat
    val g = 0.715f * invSat
    val b = 0.072f * invSat

    val c = contrast
    val t = (0.5f - c * 0.5f + brightness) * 255f
    val s = saturation

    val cr = c * r
    val cg = c * g
    val cb = c * b
    val cs = c * s

    val colorMatrix = ColorMatrix(
        floatArrayOf(
            cr + cs, cg, cb, 0f, t,
            cr, cg + cs, cb, 0f, t,
            cr, cg, cb + cs, 0f, t,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    return ColorMatrixColorFilter(colorMatrix)
}

fun GlassEffectScope.lens(
    @FloatRange(from = 0.0) refractionHeight: Float,
    @FloatRange(from = 0.0) refractionAmount: Float,
    depthEffect: Boolean = false,
    chromaticAberration: Boolean = false,
    chromaticStrength: Float = 0.85f,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    if (refractionHeight <= 0f || refractionAmount <= 0f) return
    if (!size.isSpecified || size.width <= 1f || size.height <= 1f) return

    if (padding > 0f) {
        padding = (padding - refractionHeight).fastCoerceAtLeast(0f)
    }

    val radii = extractCornerRadii(shape, size, layoutDirection, this) ?: return
    val shader = if (!chromaticAberration) {
        obtainRuntimeShader("Refraction", RoundedRectRefractionShaderString)
    } else {
        obtainRuntimeShader("RefractionWithDispersion", RoundedRectRefractionWithDispersionShaderString)
    }
    shader.apply {
        setFloatUniform("size", size.width, size.height)
        setFloatUniform("offset", -padding, -padding)
        setFloatUniform("cornerRadii", radii)
        setFloatUniform("refractionHeight", refractionHeight)
        setFloatUniform("refractionAmount", -refractionAmount)
        setFloatUniform("depthEffect", if (depthEffect) 1f else 0f)
        if (chromaticAberration) {
            setFloatUniform("chromaticAberration", chromaticStrength)
        }
    }
    chainEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"))
}

private fun extractCornerRadii(
    shape: Shape,
    size: Size,
    layoutDirection: LayoutDirection,
    density: Density,
): FloatArray? {
    val maxRadius = size.minDimension / 2f
    return when (shape) {
        is AbsoluteRoundedCornerShape -> floatArrayOf(
            shape.topStart.toPx(size, density).fastCoerceAtMost(maxRadius),
            shape.topEnd.toPx(size, density).fastCoerceAtMost(maxRadius),
            shape.bottomEnd.toPx(size, density).fastCoerceAtMost(maxRadius),
            shape.bottomStart.toPx(size, density).fastCoerceAtMost(maxRadius),
        )
        is CornerBasedShape -> {
            val isLtr = layoutDirection == LayoutDirection.Ltr
            val topLeft = if (isLtr) shape.topStart.toPx(size, density) else shape.topEnd.toPx(size, density)
            val topRight = if (isLtr) shape.topEnd.toPx(size, density) else shape.topStart.toPx(size, density)
            val bottomRight = if (isLtr) shape.bottomEnd.toPx(size, density) else shape.bottomStart.toPx(size, density)
            val bottomLeft = if (isLtr) shape.bottomStart.toPx(size, density) else shape.bottomEnd.toPx(size, density)
            floatArrayOf(
                topLeft.fastCoerceAtMost(maxRadius),
                topRight.fastCoerceAtMost(maxRadius),
                bottomRight.fastCoerceAtMost(maxRadius),
                bottomLeft.fastCoerceAtMost(maxRadius),
            )
        }
        else -> null
    }
}

// ============================================================================
// Specular rim highlight & soft floating shadow
// ============================================================================

@Immutable
sealed interface GlassHighlightStyle {
    val color: Color
    val blendMode: BlendMode

    @RequiresApi(Build.VERSION_CODES.S)
    fun DrawScope.createShader(shape: Shape, runtimeShaderCache: RuntimeShaderCache): Shader?

    @Immutable
    data class Plain(
        override val color: Color = Color.White.copy(alpha = 0.34f),
        override val blendMode: BlendMode = BlendMode.Plus,
    ) : GlassHighlightStyle {
        @RequiresApi(Build.VERSION_CODES.S)
        override fun DrawScope.createShader(shape: Shape, runtimeShaderCache: RuntimeShaderCache): Shader? = null
    }

    @Immutable
    data class Directional(
        override val color: Color = Color.White.copy(alpha = 0.55f),
        override val blendMode: BlendMode = BlendMode.Plus,
        val angle: Float = 45f,
        @FloatRange(from = 0.0) val falloff: Float = 1.15f,
    ) : GlassHighlightStyle {
        @RequiresApi(Build.VERSION_CODES.S)
        override fun DrawScope.createShader(shape: Shape, runtimeShaderCache: RuntimeShaderCache): Shader? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
            if (!size.isSpecified || size.width <= 1f || size.height <= 1f) return null
            val radii = extractCornerRadii(shape, size, layoutDirection, this)
                ?: FloatArray(4) { size.minDimension / 2f }
            return runtimeShaderCache.obtainRuntimeShader("DefaultHighlight", DefaultHighlightShaderString).apply {
                setFloatUniform("size", size.width, size.height)
                setFloatUniform("cornerRadii", radii)
                setColorUniform("color", color.copy(alpha = 1f).toArgb())
                setFloatUniform("angle", angle * (PI / 180.0).toFloat())
                setFloatUniform("falloff", falloff)
            }
        }
    }

    @Immutable
    data class Ambient(
        @FloatRange(from = 0.0, to = 1.0) val intensity: Float = 0.38f,
    ) : GlassHighlightStyle {
        override val color: Color = Color.White.copy(alpha = intensity)
        override val blendMode: BlendMode = DrawScope.DefaultBlendMode

        @RequiresApi(Build.VERSION_CODES.S)
        override fun DrawScope.createShader(shape: Shape, runtimeShaderCache: RuntimeShaderCache): Shader? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
            if (!size.isSpecified || size.width <= 1f || size.height <= 1f) return null
            val radii = extractCornerRadii(shape, size, layoutDirection, this)
                ?: FloatArray(4) { size.minDimension / 2f }
            return runtimeShaderCache.obtainRuntimeShader("AmbientHighlight", AmbientHighlightShaderString).apply {
                setFloatUniform("size", size.width, size.height)
                setFloatUniform("cornerRadii", radii)
                setFloatUniform("angle", 45f * (PI / 180.0).toFloat())
                setFloatUniform("falloff", 1f)
            }
        }
    }
}

@Immutable
data class GlassHighlight(
    val width: Dp = 0.75.dp,
    val blurRadius: Dp = 0.35.dp,
    @FloatRange(from = 0.0, to = 1.0) val alpha: Float = 1f,
    val style: GlassHighlightStyle = GlassHighlightStyle.Directional(),
)

@Immutable
data class GlassShadow(
    val radius: Dp = 18.dp,
    val offset: DpOffset = DpOffset(0.dp, 4.dp),
    val color: Color = Color.Black.copy(alpha = 0.12f),
    @FloatRange(from = 0.0, to = 1.0) val alpha: Float = 1f,
    val blendMode: BlendMode = DrawScope.DefaultBlendMode,
)

@Immutable
data class GlassInnerShadow(
    val radius: Dp = 10.dp,
    val offset: DpOffset = DpOffset(0.dp, 2.dp),
    val color: Color = Color.Black.copy(alpha = 0.14f),
    @FloatRange(from = 0.0, to = 1.0) val alpha: Float = 1f,
    val blendMode: BlendMode = DrawScope.DefaultBlendMode,
)

// ============================================================================
// Modifier.drawGlassBackdrop
// ============================================================================

private val DefaultOnDrawBackdrop: DrawScope.(DrawScope.() -> Unit) -> Unit = { it() }

fun Modifier.drawGlassBackdrop(
    backdrop: GlassBackdrop,
    shape: () -> Shape,
    effects: GlassEffectScope.() -> Unit,
    highlight: (() -> GlassHighlight?)? = null,
    shadow: (() -> GlassShadow?)? = null,
    innerShadow: (() -> GlassInnerShadow?)? = null,
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    exportedBackdrop: LayerGlassBackdrop? = null,
    onDrawBehind: (DrawScope.() -> Unit)? = null,
    onDrawBackdrop: DrawScope.(drawBackdrop: DrawScope.() -> Unit) -> Unit = DefaultOnDrawBackdrop,
    onDrawSurface: (DrawScope.() -> Unit)? = null,
    onDrawFront: (DrawScope.() -> Unit)? = null,
): Modifier {
    val shapeProvider = ShapeProvider(shape)
    return this
        .then(if (layerBlock != null) Modifier.graphicsLayer(layerBlock) else Modifier)
        .then(if (innerShadow != null) GlassInnerShadowElement(shapeProvider, innerShadow) else Modifier)
        .then(if (shadow != null) GlassShadowElement(shapeProvider, shadow) else Modifier)
        .then(if (highlight != null) GlassHighlightElement(shapeProvider, highlight) else Modifier)
        .then(
            DrawGlassBackdropElement(
                backdrop = backdrop,
                shapeProvider = shapeProvider,
                effects = effects,
                layerBlock = layerBlock,
                exportedBackdrop = exportedBackdrop,
                onDrawBehind = onDrawBehind,
                onDrawBackdrop = onDrawBackdrop,
                onDrawSurface = onDrawSurface,
                onDrawFront = onDrawFront,
            ),
        )
}

/**
 * Draws only the directional AGSL specular rim highlight (and optional soft shadow) on chrome that
 * does not sit over a scrolling backdrop layer (such as top bar pills).
 */
fun Modifier.drawGlassSpecularRim(
    shape: () -> Shape,
    highlight: () -> GlassHighlight?,
    innerShadow: (() -> GlassInnerShadow?)? = null,
): Modifier {
    val shapeProvider = ShapeProvider(shape)
    return this
        .then(if (innerShadow != null) GlassInnerShadowElement(shapeProvider, innerShadow) else Modifier)
        .then(GlassHighlightElement(shapeProvider, highlight))
}

private class DrawGlassBackdropElement(
    val backdrop: GlassBackdrop,
    val shapeProvider: ShapeProvider,
    val effects: GlassEffectScope.() -> Unit,
    val layerBlock: (GraphicsLayerScope.() -> Unit)?,
    val exportedBackdrop: LayerGlassBackdrop?,
    val onDrawBehind: (DrawScope.() -> Unit)?,
    val onDrawBackdrop: DrawScope.(drawBackdrop: DrawScope.() -> Unit) -> Unit,
    val onDrawSurface: (DrawScope.() -> Unit)?,
    val onDrawFront: (DrawScope.() -> Unit)?,
) : ModifierNodeElement<DrawGlassBackdropNode>() {

    override fun create(): DrawGlassBackdropNode = DrawGlassBackdropNode(
        backdrop = backdrop,
        shapeProvider = shapeProvider,
        effects = effects,
        layerBlock = layerBlock,
        exportedBackdrop = exportedBackdrop,
        onDrawBehind = onDrawBehind,
        onDrawBackdrop = onDrawBackdrop,
        onDrawSurface = onDrawSurface,
        onDrawFront = onDrawFront,
    )

    override fun update(node: DrawGlassBackdropNode) {
        node.backdrop = backdrop
        node.shapeProvider = shapeProvider
        node.effects = effects
        node.layerBlock = layerBlock
        node.exportedBackdrop = exportedBackdrop
        node.onDrawBehind = onDrawBehind
        node.onDrawBackdrop = onDrawBackdrop
        node.onDrawSurface = onDrawSurface
        node.onDrawFront = onDrawFront
        node.invalidateDrawCache()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "drawGlassBackdrop"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DrawGlassBackdropElement) return false
        return backdrop == other.backdrop &&
            shapeProvider == other.shapeProvider &&
            effects == other.effects &&
            layerBlock == other.layerBlock &&
            exportedBackdrop == other.exportedBackdrop &&
            onDrawBehind == other.onDrawBehind &&
            onDrawBackdrop == other.onDrawBackdrop &&
            onDrawSurface == other.onDrawSurface &&
            onDrawFront == other.onDrawFront
    }

    override fun hashCode(): Int {
        var result = backdrop.hashCode()
        result = 31 * result + shapeProvider.hashCode()
        result = 31 * result + effects.hashCode()
        result = 31 * result + (layerBlock?.hashCode() ?: 0)
        result = 31 * result + (exportedBackdrop?.hashCode() ?: 0)
        result = 31 * result + (onDrawBehind?.hashCode() ?: 0)
        result = 31 * result + onDrawBackdrop.hashCode()
        result = 31 * result + (onDrawSurface?.hashCode() ?: 0)
        result = 31 * result + (onDrawFront?.hashCode() ?: 0)
        return result
    }
}

private class DrawGlassBackdropNode(
    var backdrop: GlassBackdrop,
    var shapeProvider: ShapeProvider,
    var effects: GlassEffectScope.() -> Unit,
    var layerBlock: (GraphicsLayerScope.() -> Unit)?,
    var exportedBackdrop: LayerGlassBackdrop?,
    var onDrawBehind: (DrawScope.() -> Unit)?,
    var onDrawBackdrop: DrawScope.(drawBackdrop: DrawScope.() -> Unit) -> Unit,
    var onDrawSurface: (DrawScope.() -> Unit)?,
    var onDrawFront: (DrawScope.() -> Unit)?,
) : LayoutModifierNode, DrawModifierNode, GlobalPositionAwareModifierNode, ObserverModifierNode, Modifier.Node() {

    private val effectScope = object : GlassEffectScopeImpl() {
        override val shape: Shape get() = shapeProvider.innerShape
    }

    private var graphicsLayer: GraphicsLayer? = null

    private val layoutLayerBlock: GraphicsLayerScope.() -> Unit = {
        clip = true
        shape = shapeProvider.shape
        compositingStrategy = CompositingStrategy.Offscreen
    }

    private var layoutCoordinates: LayoutCoordinates? by mutableStateOf(null, neverEqualPolicy())
    private var padding by mutableFloatStateOf(0f)

    private val recordBackdropBlock: (DrawScope.() -> Unit) = {
        val canvas = drawContext.canvas
        val pad = padding
        if (pad != 0f) canvas.translate(pad, pad)
        onDrawBackdrop {
            with(backdrop) {
                drawBackdrop(
                    density = effectScope,
                    coordinates = layoutCoordinates,
                    layerBlock = layerBlock,
                )
            }
        }
        if (pad != 0f) canvas.translate(-pad, -pad)
    }

    private val drawBackdropLayer: DrawScope.() -> Unit = {
        val layer = graphicsLayer
        if (layer != null) {
            val padInt = padding.toInt().coerceAtLeast(0)
            val width = size.width.toInt() + padInt * 2
            val height = size.height.toInt() + padInt * 2
            if (width > 0 && height > 0) {
                recordLayer(
                    density = requireDensity(),
                    layer = layer,
                    size = IntSize(width, height),
                    block = recordBackdropBlock,
                )
                layer.topLeft = if (padInt != 0) IntOffset(-padInt, -padInt) else IntOffset.Zero
                drawLayer(layer)
            }
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(IntOffset.Zero, layerBlock = layoutLayerBlock)
        }
    }

    override fun ContentDrawScope.draw() {
        if (effectScope.update(this)) {
            updateEffects()
        }
        onDrawBehind?.invoke(this)
        drawBackdropLayer()
        onDrawSurface?.invoke(this)
        drawContent()
        onDrawFront?.invoke(this)

        exportedBackdrop?.graphicsLayer?.let { exported ->
            val w = size.width.toInt()
            val h = size.height.toInt()
            if (w > 0 && h > 0) {
                recordLayer(
                    density = requireDensity(),
                    layer = exported,
                    size = IntSize(w, h),
                ) {
                    onDrawBehind?.invoke(this)
                    drawBackdropLayer()
                    onDrawSurface?.invoke(this)
                    onDrawFront?.invoke(this)
                }
            }
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            if (backdrop.isCoordinatesDependent) {
                layoutCoordinates = coordinates
            } else if (layoutCoordinates != null) {
                layoutCoordinates = null
            }
            exportedBackdrop?.layerCoordinates = coordinates
        }
    }

    override fun onObservedReadsChanged() {
        invalidateDrawCache()
    }

    fun invalidateDrawCache() {
        observeReads { updateEffects() }
    }

    private fun updateEffects() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            effectScope.apply(effects)
            graphicsLayer?.renderEffect = effectScope.renderEffect?.asComposeRenderEffect()
            padding = effectScope.padding
        }
    }

    override fun onAttach() {
        graphicsLayer = requireGraphicsContext().createGraphicsLayer()
        invalidateDrawCache()
    }

    override fun onDetach() {
        graphicsLayer?.let { layer ->
            requireGraphicsContext().releaseGraphicsLayer(layer)
            graphicsLayer = null
        }
        effectScope.reset()
        layoutCoordinates = null
        exportedBackdrop?.layerCoordinates = null
    }
}

// ============================================================================
// Highlight & Shadow Modifier.Nodes
// ============================================================================

private class GlassHighlightElement(
    val shapeProvider: ShapeProvider,
    val highlight: () -> GlassHighlight?,
) : ModifierNodeElement<GlassHighlightNode>() {

    override fun create(): GlassHighlightNode = GlassHighlightNode(shapeProvider, highlight)

    override fun update(node: GlassHighlightNode) {
        node.shapeProvider = shapeProvider
        node.highlight = highlight
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "glassHighlight"
    }

    override fun equals(other: Any?): Boolean =
        this === other ||
            (other is GlassHighlightElement && shapeProvider == other.shapeProvider && highlight == other.highlight)

    override fun hashCode(): Int = 31 * shapeProvider.hashCode() + highlight.hashCode()
}

private class GlassHighlightNode(
    var shapeProvider: ShapeProvider,
    var highlight: () -> GlassHighlight?,
) : DrawModifierNode, Modifier.Node() {

    override val shouldAutoInvalidate: Boolean = false

    private var highlightLayer: GraphicsLayer? = null
    private val paint = Paint().apply { style = PaintingStyle.Stroke }
    private var clipPath: Path? = null
    private val shaderCache = RuntimeShaderCacheImpl()

    private var cachedWidth: Float = Float.NaN
    private var cachedHeight: Float = Float.NaN
    private var cachedDensity: Float = Float.NaN
    private var cachedDirection: LayoutDirection? = null
    private var cachedShape: Shape? = null
    private var cachedHighlight: GlassHighlight? = null

    override fun ContentDrawScope.draw() {
        val hl = highlight()
        if (hl == null || hl.width.value <= 0f || hl.alpha <= 0.002f) {
            drawContent()
            return
        }

        drawContent()

        val layer = highlightLayer ?: return
        if (!size.isSpecified || size.width <= 1f || size.height <= 1f) return

        val currentShape = shapeProvider.innerShape
        val needsRecord =
            cachedWidth != size.width ||
                cachedHeight != size.height ||
                cachedDensity != density ||
                cachedDirection != layoutDirection ||
                cachedShape != currentShape ||
                cachedHighlight != hl

        if (needsRecord) {
            val safeSize = IntSize(ceil(size.width).toInt() + 2, ceil(size.height).toInt() + 2)
            val outline = shapeProvider.shape.createOutline(size, layoutDirection, this)
            val path = if (outline is Outline.Rounded) {
                clipPath ?: Path().also { clipPath = it }
            } else {
                null
            }

            configurePaint(hl)
            layer.alpha = hl.alpha
            layer.blendMode = hl.style.blendMode
            layer.record(safeSize) {
                translate(1f, 1f) {
                    val canvas = drawContext.canvas
                    canvas.save()
                    canvas.clipOutline(outline, path)
                    canvas.drawOutline(outline, paint)
                    canvas.restore()
                }
            }
            cachedWidth = size.width
            cachedHeight = size.height
            cachedDensity = density
            cachedDirection = layoutDirection
            cachedShape = currentShape
            cachedHighlight = hl
        }
        translate(-1f, -1f) {
            drawLayer(layer)
        }
    }

    override fun onAttach() {
        highlightLayer = requireGraphicsContext().createGraphicsLayer()
    }

    override fun onDetach() {
        highlightLayer?.let {
            requireGraphicsContext().releaseGraphicsLayer(it)
            highlightLayer = null
        }
        clipPath = null
        shaderCache.clear()
        cachedWidth = Float.NaN
        cachedHighlight = null
    }

    private fun DrawScope.configurePaint(hl: GlassHighlight) {
        paint.color = hl.style.color
        paint.strokeWidth = ceil(hl.width.toPx().fastCoerceAtMost(size.minDimension / 2f)) * 2f
        val blurPx = hl.blurRadius.toPx()
        paint.asFrameworkPaint().maskFilter =
            if (blurPx > 0f) BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL) else null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            paint.shader = with(hl.style) { createShader(shapeProvider.shape, shaderCache) }
        }
    }
}

private class GlassShadowElement(
    val shapeProvider: ShapeProvider,
    val shadow: () -> GlassShadow?,
) : ModifierNodeElement<GlassShadowNode>() {

    override fun create(): GlassShadowNode = GlassShadowNode(shapeProvider, shadow)

    override fun update(node: GlassShadowNode) {
        node.shapeProvider = shapeProvider
        node.shadow = shadow
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "glassShadow"
    }

    override fun equals(other: Any?): Boolean =
        this === other ||
            (other is GlassShadowElement && shapeProvider == other.shapeProvider && shadow == other.shadow)

    override fun hashCode(): Int = 31 * shapeProvider.hashCode() + shadow.hashCode()
}

private class GlassShadowNode(
    var shapeProvider: ShapeProvider,
    var shadow: () -> GlassShadow?,
) : DrawModifierNode, Modifier.Node() {

    override val shouldAutoInvalidate: Boolean = false

    private var shadowLayer: GraphicsLayer? = null
    private val paint = Paint()

    private var cachedWidth: Float = Float.NaN
    private var cachedHeight: Float = Float.NaN
    private var cachedDensity: Float = Float.NaN
    private var cachedDirection: LayoutDirection? = null
    private var cachedShape: Shape? = null
    private var cachedShadow: GlassShadow? = null

    override fun ContentDrawScope.draw() {
        val sh = shadow()
        if (sh == null || sh.alpha <= 0.002f || !size.isSpecified || size.width <= 1f || size.height <= 1f) {
            drawContent()
            return
        }

        val layer = shadowLayer
        if (layer != null) {
            val radius = sh.radius.toPx()
            val currentShape = shapeProvider.innerShape
            val needsRecord =
                cachedWidth != size.width ||
                    cachedHeight != size.height ||
                    cachedDensity != density ||
                    cachedDirection != layoutDirection ||
                    cachedShape != currentShape ||
                    cachedShadow != sh

            if (needsRecord) {
                val offsetX = sh.offset.x.toPx()
                val offsetY = sh.offset.y.toPx()
                val shadowW = ceil(size.width + radius * 4f + kotlin.math.abs(offsetX)).toInt().coerceAtLeast(1)
                val shadowH = ceil(size.height + radius * 4f + kotlin.math.abs(offsetY)).toInt().coerceAtLeast(1)
                val outline = shapeProvider.shape.createOutline(size, layoutDirection, this)

                paint.color = sh.color
                paint.asFrameworkPaint().maskFilter =
                    if (radius > 0f) BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL) else null

                layer.alpha = sh.alpha
                layer.blendMode = sh.blendMode
                layer.record(IntSize(shadowW, shadowH)) {
                    translate(radius * 2f + offsetX, radius * 2f + offsetY) {
                        val canvas = drawContext.canvas
                        canvas.drawOutline(outline, paint)
                        canvas.translate(-offsetX, -offsetY)
                        canvas.drawOutline(outline, ShadowMaskPaint)
                        canvas.translate(offsetX, offsetY)
                    }
                }
                cachedWidth = size.width
                cachedHeight = size.height
                cachedDensity = density
                cachedDirection = layoutDirection
                cachedShape = currentShape
                cachedShadow = sh
            }
            translate(-radius * 2f, -radius * 2f) {
                drawLayer(layer)
            }
        }
        drawContent()
    }

    override fun onAttach() {
        shadowLayer = requireGraphicsContext().createGraphicsLayer().apply {
            compositingStrategy = LayerCompositingStrategy.Offscreen
        }
    }

    override fun onDetach() {
        shadowLayer?.let {
            requireGraphicsContext().releaseGraphicsLayer(it)
            shadowLayer = null
        }
        cachedWidth = Float.NaN
        cachedShadow = null
    }
}

private val ShadowMaskPaint = Paint().apply {
    blendMode = BlendMode.Clear
}

private class GlassInnerShadowElement(
    val shapeProvider: ShapeProvider,
    val shadow: () -> GlassInnerShadow?,
) : ModifierNodeElement<GlassInnerShadowNode>() {

    override fun create(): GlassInnerShadowNode = GlassInnerShadowNode(shapeProvider, shadow)

    override fun update(node: GlassInnerShadowNode) {
        node.shapeProvider = shapeProvider
        node.shadow = shadow
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "glassInnerShadow"
    }

    override fun equals(other: Any?): Boolean =
        this === other ||
            (other is GlassInnerShadowElement && shapeProvider == other.shapeProvider && shadow == other.shadow)

    override fun hashCode(): Int = 31 * shapeProvider.hashCode() + shadow.hashCode()
}

private class GlassInnerShadowNode(
    var shapeProvider: ShapeProvider,
    var shadow: () -> GlassInnerShadow?,
) : DrawModifierNode, Modifier.Node() {

    override val shouldAutoInvalidate: Boolean = false

    private var shadowLayer: GraphicsLayer? = null
    private val paint = Paint()
    private var clipPath: Path? = null
    private var prevRadius: Float = Float.NaN

    private var cachedWidth: Float = Float.NaN
    private var cachedHeight: Float = Float.NaN
    private var cachedDensity: Float = Float.NaN
    private var cachedDirection: LayoutDirection? = null
    private var cachedShape: Shape? = null
    private var cachedShadow: GlassInnerShadow? = null
    private var cachedOutline: Outline? = null

    override fun ContentDrawScope.draw() {
        drawContent()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val sh = shadow() ?: return
        if (sh.alpha <= 0.002f || !size.isSpecified || size.width <= 1f || size.height <= 1f) return

        val layer = shadowLayer ?: return
        val currentShape = shapeProvider.innerShape
        val needsRecord =
            cachedWidth != size.width ||
                cachedHeight != size.height ||
                cachedDensity != density ||
                cachedDirection != layoutDirection ||
                cachedShape != currentShape ||
                cachedShadow != sh

        val outline: Outline
        if (needsRecord) {
            val radius = sh.radius.toPx()
            val offsetX = sh.offset.x.toPx()
            val offsetY = sh.offset.y.toPx()
            outline = shapeProvider.shape.createOutline(size, layoutDirection, this)
            val path = if (outline is Outline.Rounded) {
                clipPath ?: Path().also { clipPath = it }
            } else {
                null
            }

            paint.color = sh.color
            layer.alpha = sh.alpha
            layer.blendMode = sh.blendMode
            if (prevRadius != radius) {
                layer.renderEffect = if (radius > 0f) BlurEffect(radius, radius, TileMode.Decal) else null
                prevRadius = radius
            }

            val w = ceil(size.width).toInt().coerceAtLeast(1)
            val h = ceil(size.height).toInt().coerceAtLeast(1)
            layer.record(IntSize(w, h)) {
                val canvas = drawContext.canvas
                canvas.save()
                canvas.clipOutline(outline, path)
                canvas.drawOutline(outline, paint)
                canvas.translate(offsetX, offsetY)
                canvas.drawOutline(outline, ShadowMaskPaint)
                canvas.translate(-offsetX, -offsetY)
                canvas.restore()
            }
            cachedWidth = size.width
            cachedHeight = size.height
            cachedDensity = density
            cachedDirection = layoutDirection
            cachedShape = currentShape
            cachedShadow = sh
            cachedOutline = outline
        } else {
            outline = cachedOutline ?: shapeProvider.shape.createOutline(size, layoutDirection, this)
        }

        val path = if (outline is Outline.Rounded) {
            clipPath ?: Path().also { clipPath = it }
        } else {
            null
        }
        val canvas = drawContext.canvas
        canvas.save()
        canvas.clipOutline(outline, path)
        drawLayer(layer)
        canvas.restore()
    }

    override fun onAttach() {
        shadowLayer = requireGraphicsContext().createGraphicsLayer().apply {
            compositingStrategy = LayerCompositingStrategy.Offscreen
        }
    }

    override fun onDetach() {
        shadowLayer?.let {
            requireGraphicsContext().releaseGraphicsLayer(it)
            shadowLayer = null
        }
        clipPath = null
        prevRadius = Float.NaN
        cachedWidth = Float.NaN
        cachedShadow = null
        cachedOutline = null
    }
}

// ============================================================================
// Internal helpers
// ============================================================================

private fun DrawScope.recordLayer(
    density: Density,
    layer: GraphicsLayer,
    size: IntSize,
    block: DrawScope.() -> Unit,
) {
    // Must invoke DrawScope's member-extension `GraphicsLayer.record(size)` (LayoutNodeDrawScope.record)
    // so that nested `ContentDrawScope.drawContent()` redirects into `layer` instead of the screen canvas.
    layer.record(size) {
        val prevDensity = drawContext.density
        drawContext.density = density
        try {
            this.block()
        } finally {
            drawContext.density = prevDensity
        }
    }
}

private fun Canvas.clipOutline(outline: Outline, path: Path?) {
    when (outline) {
        is Outline.Rectangle -> clipRect(outline.rect)
        is Outline.Rounded -> {
            val target = path ?: Path()
            target.rewind()
            target.addRoundRect(outline.roundRect)
            clipPath(target)
        }
        is Outline.Generic -> clipPath(outline.path)
    }
}

@Immutable
internal class ShapeProvider(val shapeBlock: () -> Shape) {
    private var cachedShape: Shape? = null
    private var cachedOutline: Outline? = null
    private var cachedSize: Size = Size.Unspecified
    private var cachedDirection: LayoutDirection? = null
    private var cachedDensity: Float? = null

    val innerShape: Shape
        get() = shapeBlock()

    val shape: Shape = object : Shape {
        override fun createOutline(
            size: Size,
            layoutDirection: LayoutDirection,
            density: Density,
        ): Outline {
            val current = shapeBlock()
            if (cachedShape != current) {
                cachedShape = current
                cachedOutline = null
            }
            if (
                cachedOutline == null ||
                cachedSize != size ||
                cachedDirection != layoutDirection ||
                cachedDensity != density.density
            ) {
                cachedSize = size
                cachedDirection = layoutDirection
                cachedDensity = density.density
                cachedOutline = current.createOutline(size, layoutDirection, density)
            }
            return cachedOutline!!
        }
    }
}

private class InverseLayerScope : GraphicsLayerScope {
    override var size: Size = Size.Unspecified
    override var density: Float = 1f
    override var fontScale: Float = 1f

    override var scaleX: Float = 1f
    override var scaleY: Float = 1f
    override var alpha: Float = 1f
    override var translationX: Float = 0f
    override var translationY: Float = 0f
    override var shadowElevation: Float = 0f
    override var ambientShadowColor: Color = DefaultShadowColor
    override var spotShadowColor: Color = DefaultShadowColor
    override var rotationX: Float = 0f
    override var rotationY: Float = 0f
    override var rotationZ: Float = 0f
    override var cameraDistance: Float = DefaultCameraDistance
    override var transformOrigin: TransformOrigin = TransformOrigin.Center
    override var shape: Shape = RectangleShape
    override var clip: Boolean = false
    override var renderEffect: androidx.compose.ui.graphics.RenderEffect? = null
    override var compositingStrategy: CompositingStrategy = CompositingStrategy.Auto

    private var matrix: Matrix? = null

    fun DrawTransform.inverseTransform(
        density: Density,
        layerBlock: GraphicsLayerScope.() -> Unit,
    ) {
        this@InverseLayerScope.size = size
        this@InverseLayerScope.density = density.density
        fontScale = density.fontScale

        layerBlock()

        if (rotationZ == 0f) {
            if (scaleX != 0f && scaleY != 0f) {
                scale(1f / scaleX, 1f / scaleY, Offset.Zero)
            }
            return
        }

        val m = matrix ?: Matrix().also { matrix = it }
        if (m.values.size < 16) return
        val rz = rotationZ * (PI / 180.0)
        val rsz = sin(rz).toFloat()
        val rcz = cos(rz).toFloat()

        val a00 = rcz * scaleX
        val a01 = rsz * scaleY
        val a10 = -rsz * scaleX
        val a11 = rcz * scaleY

        val det = a00 * a11 - a01 * a10
        if (det == 0f) return
        val invDet = 1f / det
        m[0, 0] = a11 * invDet
        m[0, 1] = -a01 * invDet
        m[1, 0] = -a10 * invDet
        m[1, 1] = a00 * invDet
        transform(m)
    }

    fun reset() {
        size = Size.Unspecified
        density = 1f
        fontScale = 1f
        scaleX = 1f
        scaleY = 1f
        alpha = 1f
        translationX = 0f
        translationY = 0f
        shadowElevation = 0f
        ambientShadowColor = DefaultShadowColor
        spotShadowColor = DefaultShadowColor
        rotationX = 0f
        rotationY = 0f
        rotationZ = 0f
        cameraDistance = DefaultCameraDistance
        transformOrigin = TransformOrigin.Center
        shape = RectangleShape
        clip = false
        renderEffect = null
        compositingStrategy = CompositingStrategy.Auto
        matrix = null
    }
}
