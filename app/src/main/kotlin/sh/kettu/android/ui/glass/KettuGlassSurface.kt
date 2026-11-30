package sh.kettu.android.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.launch
import sh.kettu.android.app.KettuStrings
import sh.kettu.android.theme.KettuIcon
import sh.kettu.android.theme.KettuIconView
import sh.kettu.android.theme.Palette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Optical tuning profiles for different floating chrome roles in Kettu Android.
 */
enum class GlassSurfaceRole(
    val refractionHeightDp: Float,
    val refractionAmountDp: Float,
    val liquidBlurDp: Float,
    val frostedBlurDp: Float,
    val chromaticAberration: Boolean,
    val lightLiquidTintAlpha: Float,
    val darkLiquidTintAlpha: Float,
    val lightBlurTintAlpha: Float,
    val darkBlurTintAlpha: Float,
    val lightTranslucentAlpha: Float,
    val darkTranslucentAlpha: Float,
    val shadowRadiusDp: Float,
    val shadowElevationDp: Float,
    val innerShadowRadiusDp: Float,
) {
    /** Floating bottom navigation dock capsule and `+` new-session circular button. */
    FloatingBar(
        refractionHeightDp = 18f,
        refractionAmountDp = 26f,
        liquidBlurDp = 5.5f,
        frostedBlurDp = 18f,
        chromaticAberration = true,
        lightLiquidTintAlpha = 0.38f,
        darkLiquidTintAlpha = 0.36f,
        lightBlurTintAlpha = 0.64f,
        darkBlurTintAlpha = 0.62f,
        lightTranslucentAlpha = 0.80f,
        darkTranslucentAlpha = 0.80f,
        shadowRadiusDp = 20f,
        shadowElevationDp = 10f,
        innerShadowRadiusDp = 10f,
    ),

    /** Compact floating pills (jump-to-bottom button, toast bar, crash banner). */
    FloatingPill(
        refractionHeightDp = 12f,
        refractionAmountDp = 20f,
        liquidBlurDp = 4f,
        frostedBlurDp = 15f,
        chromaticAberration = true,
        lightLiquidTintAlpha = 0.44f,
        darkLiquidTintAlpha = 0.42f,
        lightBlurTintAlpha = 0.68f,
        darkBlurTintAlpha = 0.66f,
        lightTranslucentAlpha = 0.82f,
        darkTranslucentAlpha = 0.82f,
        shadowRadiusDp = 14f,
        shadowElevationDp = 6f,
        innerShadowRadiusDp = 8f,
    ),

    /** Larger floating popovers (computer switcher menu) requiring higher text contrast. */
    OverlayCard(
        refractionHeightDp = 18f,
        refractionAmountDp = 24f,
        liquidBlurDp = 14f,
        frostedBlurDp = 24f,
        chromaticAberration = false,
        lightLiquidTintAlpha = 0.64f,
        darkLiquidTintAlpha = 0.62f,
        lightBlurTintAlpha = 0.76f,
        darkBlurTintAlpha = 0.74f,
        lightTranslucentAlpha = 0.88f,
        darkTranslucentAlpha = 0.88f,
        shadowRadiusDp = 26f,
        shadowElevationDp = 18f,
        innerShadowRadiusDp = 12f,
    ),

    /** Floating chat composer card: deeper blur and balanced tint so typed text stays razor-sharp. */
    ComposerCard(
        refractionHeightDp = 16f,
        refractionAmountDp = 22f,
        liquidBlurDp = 11f,
        frostedBlurDp = 22f,
        chromaticAberration = false,
        lightLiquidTintAlpha = 0.60f,
        darkLiquidTintAlpha = 0.56f,
        lightBlurTintAlpha = 0.75f,
        darkBlurTintAlpha = 0.72f,
        lightTranslucentAlpha = 0.86f,
        darkTranslucentAlpha = 0.84f,
        shadowRadiusDp = 22f,
        shadowElevationDp = 12f,
        innerShadowRadiusDp = 10f,
    ),

    /** Top bar pills that sit over app background without a scrolling backdrop layer behind them. */
    TopBarPill(
        refractionHeightDp = 10f,
        refractionAmountDp = 16f,
        liquidBlurDp = 3f,
        frostedBlurDp = 12f,
        chromaticAberration = false,
        lightLiquidTintAlpha = 0.78f,
        darkLiquidTintAlpha = 0.74f,
        lightBlurTintAlpha = 0.82f,
        darkBlurTintAlpha = 0.78f,
        lightTranslucentAlpha = 0.86f,
        darkTranslucentAlpha = 0.84f,
        shadowRadiusDp = 8f,
        shadowElevationDp = 3f,
        innerShadowRadiusDp = 6f,
    ),
}

/**
 * Applies Kettu's unified surface material (Liquid Glass, Backdrop Blur, Translucent, or Classic Solid)
 * to any floating chrome container.
 *
 * - In [SurfaceMaterial.LiquidGlass], uses AGSL rounded-rect SDF refraction + chromatic dispersion +
 *   vibrancy + blur + 45° directional specular rim + subtle inner shadow (no flat wireframe border).
 * - Optional [interactiveHighlight] adds fingertip-tracking AGSL radial specular bloom in the Draw phase.
 * - Optional [exportedBackdrop] exports the rendered glass surface for nested liquid lens controls.
 */
@Composable
fun Modifier.kettuGlassSurface(
    shape: Shape,
    role: GlassSurfaceRole = GlassSurfaceRole.FloatingBar,
    backdrop: GlassBackdrop? = null,
    material: SurfaceMaterial = LocalEffectiveSurfaceMaterial.current,
    solidColor: Color = Palette.colors.card,
    accentTint: Color? = null,
    interactiveHighlight: InteractiveGlassHighlight? = null,
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    exportedBackdrop: LayerGlassBackdrop? = null,
): Modifier {
    val colors = Palette.colors
    val isDark = colors.isDark
    val effective = material
    val baseTint = accentTint ?: colors.card

    if (backdrop != null && effective == SurfaceMaterial.LiquidGlass) {
        val tintAlpha = if (accentTint != null) {
            0.74f
        } else if (isDark) {
            role.darkLiquidTintAlpha
        } else {
            role.lightLiquidTintAlpha
        }
        val surfaceTint = baseTint.copy(alpha = tintAlpha)
        val topLusterColor = if (isDark) {
            Color.White.copy(alpha = 0.055f)
        } else {
            Color.White.copy(alpha = 0.22f)
        }
        val highlight = remember(isDark, role) {
            GlassHighlight(
                width = if (role == GlassSurfaceRole.OverlayCard) 1.0.dp else 1.15.dp,
                blurRadius = 0.45.dp,
                alpha = if (isDark) 0.90f else 0.96f,
                style = GlassHighlightStyle.Directional(
                    color = if (isDark) Color.White.copy(alpha = 0.50f) else Color.White.copy(alpha = 0.88f),
                    blendMode = if (isDark) BlendMode.Plus else BlendMode.SrcOver,
                    angle = 45f,
                    falloff = 1.25f,
                ),
            )
        }
        val shadow = remember(isDark, role) {
            GlassShadow(
                radius = role.shadowRadiusDp.dp,
                offset = DpOffset(0.dp, (role.shadowRadiusDp * 0.22f).dp),
                color = Color.Black.copy(alpha = if (isDark) 0.38f else 0.13f),
            )
        }
        val innerShadow = remember(isDark, role) {
            GlassInnerShadow(
                radius = role.innerShadowRadiusDp.dp,
                offset = DpOffset(0.dp, 2.dp),
                color = if (isDark) Color.Black.copy(alpha = 0.26f) else Color.Black.copy(alpha = 0.07f),
                alpha = 0.9f,
            )
        }
        val shapeProvider = remember(shape) { { shape } }
        val highlightProvider = remember(highlight) { { highlight } }
        val shadowProvider = remember(shadow) { { shadow } }
        val innerShadowProvider = remember(innerShadow) { { innerShadow } }
        val effectsBlock: GlassEffectScope.() -> Unit = remember(role, isDark) {
            {
                vibrancy()
                blur(role.liquidBlurDp.dp.toPx())
                lens(
                    refractionHeight = role.refractionHeightDp.dp.toPx(),
                    refractionAmount = role.refractionAmountDp.dp.toPx(),
                    depthEffect = true,
                    chromaticAberration = role.chromaticAberration,
                    chromaticStrength = if (isDark) 0.78f else 0.95f,
                )
            }
        }
        val surfaceBlock: DrawScope.() -> Unit = remember(surfaceTint, topLusterColor) {
            {
                drawRect(surfaceTint)
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(topLusterColor, Color.Transparent),
                    ),
                )
            }
        }

        val withGlass = this.drawGlassBackdrop(
            backdrop = backdrop,
            shape = shapeProvider,
            effects = effectsBlock,
            highlight = highlightProvider,
            shadow = shadowProvider,
            innerShadow = innerShadowProvider,
            layerBlock = layerBlock,
            exportedBackdrop = exportedBackdrop,
            onDrawSurface = surfaceBlock,
        )
        return if (interactiveHighlight != null) {
            withGlass
                .then(interactiveHighlight.drawOverlayModifier(isDark))
                .then(interactiveHighlight.pointerObserverModifier)
        } else {
            withGlass
        }
    }

    if (backdrop != null && effective == SurfaceMaterial.BackdropBlur) {
        val tintAlpha = if (accentTint != null) {
            0.78f
        } else if (isDark) {
            role.darkBlurTintAlpha
        } else {
            role.lightBlurTintAlpha
        }
        val surfaceTint = baseTint.copy(alpha = tintAlpha)
        val highlight = remember(isDark) {
            GlassHighlight(
                width = 0.75.dp,
                blurRadius = 0.2.dp,
                alpha = if (isDark) 0.55f else 0.78f,
                style = GlassHighlightStyle.Plain(
                    color = if (isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.72f),
                    blendMode = BlendMode.SrcOver,
                ),
            )
        }
        val shadow = remember(isDark, role) {
            GlassShadow(
                radius = role.shadowRadiusDp.dp,
                offset = DpOffset(0.dp, (role.shadowRadiusDp * 0.22f).dp),
                color = Color.Black.copy(alpha = if (isDark) 0.32f else 0.11f),
            )
        }
        val shapeProvider = remember(shape) { { shape } }
        val highlightProvider = remember(highlight) { { highlight } }
        val shadowProvider = remember(shadow) { { shadow } }
        val effectsBlock: GlassEffectScope.() -> Unit = remember(role) {
            {
                vibrancy()
                blur(role.frostedBlurDp.dp.toPx())
            }
        }
        val surfaceBlock: DrawScope.() -> Unit = remember(surfaceTint) {
            { drawRect(surfaceTint) }
        }

        val withBlur = this.drawGlassBackdrop(
            backdrop = backdrop,
            shape = shapeProvider,
            effects = effectsBlock,
            highlight = highlightProvider,
            shadow = shadowProvider,
            layerBlock = layerBlock,
            exportedBackdrop = exportedBackdrop,
            onDrawSurface = surfaceBlock,
        )
        return if (interactiveHighlight != null) {
            withBlur
                .then(interactiveHighlight.drawOverlayModifier(isDark))
                .then(interactiveHighlight.pointerObserverModifier)
        } else {
            withBlur
        }
    }

    if (effective != SurfaceMaterial.Solid) {
        // Lightweight Translucent tier OR TopBarPill (with real AGSL directional specular rim in LiquidGlass).
        val alpha = if (accentTint != null) {
            0.88f
        } else if (isDark) {
            role.darkTranslucentAlpha
        } else {
            role.lightTranslucentAlpha
        }
        val useDirectionalRim = effective == SurfaceMaterial.LiquidGlass
        val directionalHighlight = remember(isDark) {
            GlassHighlight(
                width = 0.95.dp,
                blurRadius = 0.35.dp,
                alpha = if (isDark) 0.82f else 0.92f,
                style = GlassHighlightStyle.Directional(
                    color = if (isDark) Color.White.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.85f),
                    blendMode = if (isDark) BlendMode.Plus else BlendMode.SrcOver,
                    angle = 45f,
                    falloff = 1.25f,
                ),
            )
        }
        val rimBrush = Brush.linearGradient(
            colors = if (isDark) {
                listOf(
                    Color.White.copy(alpha = 0.24f),
                    Color.White.copy(alpha = 0.08f),
                    Color.White.copy(alpha = 0.16f),
                )
            } else {
                listOf(
                    Color.White.copy(alpha = 0.88f),
                    colors.line.copy(alpha = 0.72f),
                    Color.White.copy(alpha = 0.55f),
                )
            },
        )
        val base = this
            .then(if (layerBlock != null) Modifier.graphicsLayer(layerBlock) else Modifier)
            .shadow(
                elevation = role.shadowElevationDp.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.34f else 0.12f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.40f else 0.14f),
            )
            .then(
                if (useDirectionalRim) {
                    Modifier
                        .drawGlassSpecularRim(
                            shape = remember(shape) { { shape } },
                            highlight = remember(directionalHighlight) { { directionalHighlight } },
                        )
                        .clip(shape)
                        .background(baseTint.copy(alpha = alpha))
                } else {
                    Modifier
                        .clip(shape)
                        .background(baseTint.copy(alpha = alpha))
                        .border(0.75.dp, rimBrush, shape)
                },
            )
        return if (interactiveHighlight != null) {
            base
                .then(interactiveHighlight.drawOverlayModifier(isDark))
                .then(interactiveHighlight.pointerObserverModifier)
        } else {
            base
        }
    }

    // Classic Solid tier — matches original Kettu styling with zero backdrop layer overhead.
    val solidAlpha = if (accentTint != null) 1f else if (role == GlassSurfaceRole.OverlayCard) 1f else 0.96f
    return this
        .then(if (layerBlock != null) Modifier.graphicsLayer(layerBlock) else Modifier)
        .shadow(
            elevation = role.shadowElevationDp.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.12f),
        )
        .clip(shape)
        .background((accentTint ?: solidColor).copy(alpha = solidAlpha))
        .border(0.5.dp, if (accentTint != null) Color.Transparent else colors.line, shape)
}

/**
 * Interactive live preview stage in Appearance settings:
 * users can tap or drag across the 4 preview tabs (and press the `+` pill) to test-drive live
 * Liquid Glass refraction, chromatic edge dispersion, fingertip specular bloom, and Backdrop Blur.
 */
@Composable
fun SurfaceMaterialPreviewStage(
    effectiveMaterial: SurfaceMaterial,
    modifier: Modifier = Modifier,
) {
    val colors = Palette.colors
    val isDark = colors.isDark
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val previewBackdrop = rememberGlassBackdrop()
    val exportedDockBackdrop = rememberGlassBackdrop()
    val lensBackdrop = rememberCombinedGlassBackdrop(previewBackdrop, exportedDockBackdrop)
    val captureEnabled = effectiveMaterial.requiresBackdropCapture

    var selectedIndex by remember { mutableIntStateOf(0) }
    val tabIndexAnim = remember { Animatable(0f) }
    val dragLiftAnim = remember { Animatable(0f) }
    val dockHighlight = rememberInteractiveGlassHighlight()
    val fabHighlight = rememberInteractiveGlassHighlight()

    LaunchedEffect(selectedIndex) {
        tabIndexAnim.animateTo(
            targetValue = selectedIndex.toFloat(),
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
        )
    }

    val stageShape = RoundedCornerShape(16.dp)
    val blobA = if (isDark) Color(0xFFDF5C26).copy(alpha = 0.70f) else Color(0xFFFF7B3D).copy(alpha = 0.76f)
    val blobB = if (isDark) Color(0xFF3E6BE8).copy(alpha = 0.64f) else Color(0xFF4C8DFF).copy(alpha = 0.66f)
    val blobC = if (isDark) Color(0xFF2CB587).copy(alpha = 0.56f) else Color(0xFF2ECC95).copy(alpha = 0.58f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(126.dp)
            .clip(stageShape)
            .border(0.5.dp, colors.lineSubtle, stageShape),
    ) {
        // Rich colourful background layer captured by `previewBackdrop`.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassBackdropSource(previewBackdrop, enabled = captureEnabled)
                .background(colors.app)
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(blobA, Color.Transparent),
                            center = Offset(size.width * 0.20f, size.height * 0.36f),
                            radius = size.height * 0.88f,
                        ),
                        radius = size.height * 0.88f,
                        center = Offset(size.width * 0.20f, size.height * 0.36f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(blobB, Color.Transparent),
                            center = Offset(size.width * 0.78f, size.height * 0.54f),
                            radius = size.height * 0.92f,
                        ),
                        radius = size.height * 0.92f,
                        center = Offset(size.width * 0.78f, size.height * 0.54f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(blobC, Color.Transparent),
                            center = Offset(size.width * 0.48f, size.height * 0.88f),
                            radius = size.height * 0.74f,
                        ),
                        radius = size.height * 0.74f,
                        center = Offset(size.width * 0.48f, size.height * 0.88f),
                    )
                }
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PreviewMockSessionRow(accent = colors.fox, widthFraction = 0.68f)
                PreviewMockSessionRow(accent = colors.control, widthFraction = 0.84f)
                PreviewMockSessionRow(accent = colors.success, widthFraction = 0.54f)
            }
        }

        // Interactive floating glass dock + `+` button rendered over the preview backdrop.
        val previewIcons = remember {
            listOf(KettuIcon.Sessions, KettuIcon.Bot, KettuIcon.Artifacts, KettuIcon.Usage)
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .kettuGlassSurface(
                        shape = CircleShape,
                        role = GlassSurfaceRole.FloatingBar,
                        backdrop = previewBackdrop,
                        material = effectiveMaterial,
                        interactiveHighlight = dockHighlight,
                        exportedBackdrop = if (effectiveMaterial == SurfaceMaterial.LiquidGlass) exportedDockBackdrop else null,
                    )
                    .pointerInput(previewIcons.size) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                scope.launch { dragLiftAnim.animateTo(1f, spring(0.62f, 440f)) }
                                val innerW = (size.width - with(density) { 10.dp.toPx() }).coerceAtLeast(1f)
                                val padStart = with(density) { 5.dp.toPx() }
                                val raw = ((offset.x - padStart) / (innerW / previewIcons.size) - 0.5f)
                                    .fastCoerceIn(0f, (previewIcons.size - 1).toFloat())
                                scope.launch { tabIndexAnim.snapTo(raw) }
                            },
                            onDragEnd = {
                                val target = tabIndexAnim.value.roundToInt().fastCoerceIn(0, previewIcons.lastIndex)
                                if (target != selectedIndex) {
                                    selectedIndex = target
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                scope.launch {
                                    launch { dragLiftAnim.animateTo(0f, spring(0.70f, 420f)) }
                                    launch { tabIndexAnim.animateTo(target.toFloat(), spring(0.78f, 460f)) }
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    launch { dragLiftAnim.animateTo(0f, spring(0.70f, 420f)) }
                                    launch { tabIndexAnim.animateTo(selectedIndex.toFloat(), spring(0.78f, 460f)) }
                                }
                            },
                        ) { change, _ ->
                            val innerW = (size.width - with(density) { 10.dp.toPx() }).coerceAtLeast(1f)
                            val padStart = with(density) { 5.dp.toPx() }
                            val raw = ((change.position.x - padStart) / (innerW / previewIcons.size) - 0.5f)
                                .fastCoerceIn(0f, (previewIcons.size - 1).toFloat())
                            val hovered = raw.roundToInt().fastCoerceIn(0, previewIcons.lastIndex)
                            if (hovered != selectedIndex) {
                                selectedIndex = hovered
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            scope.launch { tabIndexAnim.snapTo(raw) }
                        }
                    },
            ) {
                val padPx = with(density) { 5.dp.toPx() }
                val innerW = (constraints.maxWidth.toFloat() - padPx * 2f).coerceAtLeast(1f)
                val slotW = innerW / previewIcons.size.toFloat()

                // Sliding active indicator (becomes a refracting liquid glass lens droplet when dragging!).
                val restPillColor = when (effectiveMaterial) {
                    SurfaceMaterial.LiquidGlass, SurfaceMaterial.BackdropBlur ->
                        if (isDark) Color.White.copy(alpha = 0.17f) else Color.Black.copy(alpha = 0.08f)
                    else -> colors.subtle
                }
                val lensHighlight = remember(isDark) {
                    GlassHighlight(
                        width = 0.9.dp,
                        blurRadius = 0.3.dp,
                        alpha = if (isDark) 0.85f else 0.92f,
                        style = GlassHighlightStyle.Directional(
                            color = if (isDark) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.92f),
                            blendMode = if (isDark) BlendMode.Plus else BlendMode.SrcOver,
                        ),
                    )
                }
                val lensModifier = if (effectiveMaterial == SurfaceMaterial.LiquidGlass) {
                    Modifier.drawGlassBackdrop(
                        backdrop = lensBackdrop,
                        shape = remember { { CircleShape } },
                        effects = remember {
                            {
                                val lift = dragLiftAnim.value
                                if (lift > 0.02f) {
                                    lens(
                                        refractionHeight = 8.dp.toPx() * lift,
                                        refractionAmount = 14.dp.toPx() * lift,
                                        depthEffect = true,
                                        chromaticAberration = true,
                                    )
                                }
                            }
                        },
                        highlight = remember(lensHighlight) {
                            {
                                val lift = dragLiftAnim.value
                                if (lift > 0.05f) lensHighlight.copy(alpha = lensHighlight.alpha * lift) else null
                            }
                        },
                        onDrawSurface = remember(restPillColor) {
                            {
                                val lift = dragLiftAnim.value
                                drawRect(restPillColor, alpha = 1f - 0.65f * lift)
                            }
                        },
                    )
                } else {
                    Modifier
                        .clip(CircleShape)
                        .background(restPillColor)
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(horizontal = 5.dp, vertical = 4.dp)
                        .fillMaxWidth(1f / previewIcons.size.toFloat())
                        .fillMaxHeight()
                        .graphicsLayer {
                            val idx = tabIndexAnim.value.coerceIn(0f, (previewIcons.size - 1).toFloat())
                            val lift = dragLiftAnim.value
                            val travel = abs(idx - selectedIndex.toFloat()).coerceIn(0f, 1f)
                            val stretch = 1f + 0.08f * sin(travel * PI).toFloat()
                            translationX = idx * slotW
                            scaleX = lerp(1f, 1.14f, lift) * stretch
                            scaleY = lerp(1f, 1.16f, lift)
                        }
                        .then(lensModifier),
                )

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 5.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    previewIcons.forEachIndexed { idx, icon ->
                        val active = idx == selectedIndex
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember(idx) { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    if (selectedIndex != idx) {
                                        selectedIndex = idx
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            KettuIconView(
                                icon = icon,
                                size = 17.dp,
                                tint = if (active) colors.ink else colors.ink3,
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(46.dp)
                    .kettuGlassSurface(
                        shape = CircleShape,
                        role = GlassSurfaceRole.FloatingBar,
                        backdrop = previewBackdrop,
                        material = effectiveMaterial,
                        interactiveHighlight = fabHighlight,
                        layerBlock = fabHighlight.jellyLayerBlock(maxLiftDp = 3f),
                    )
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = LocalIndication.current,
                    ) {
                        selectedIndex = (selectedIndex + 1) % previewIcons.size
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                contentAlignment = Alignment.Center,
            ) {
                KettuIconView(icon = KettuIcon.Plus, size = 19.dp, tint = colors.ink)
            }
        }
    }
}

@Composable
private fun PreviewMockSessionRow(
    accent: Color,
    widthFraction: Float,
) {
    val colors = Palette.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.card.copy(alpha = 0.72f))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(accent),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(widthFraction)
                .height(8.dp)
                .clip(CircleShape)
                .background(colors.ink.copy(alpha = 0.24f)),
        )
    }
}

/** Localized display label for a [SurfaceMaterial]. */
fun SurfaceMaterial.localizedLabel(isZh: Boolean = KettuStrings.isChinese()): String = when (this) {
    SurfaceMaterial.LiquidGlass -> if (isZh) "液态玻璃" else "Liquid Glass"
    SurfaceMaterial.BackdropBlur -> if (isZh) "背景模糊" else "Backdrop Blur"
    SurfaceMaterial.Translucent -> if (isZh) "半透明" else "Translucent"
    SurfaceMaterial.Solid -> if (isZh) "经典" else "Classic"
}

/** Compact single-line description shown under the selector in Appearance settings. */
fun SurfaceMaterial.localizedDescription(
    sdkInt: Int,
    isPowerSaveMode: Boolean,
    isZh: Boolean = KettuStrings.isChinese(),
): String {
    val effective = effectiveFor(sdkInt = sdkInt, isPowerSaveMode = isPowerSaveMode)
    if (isPowerSaveMode && (this == SurfaceMaterial.LiquidGlass || this == SurfaceMaterial.BackdropBlur)) {
        return if (isZh) {
            "当前已开启系统省电模式，实时折射与模糊已临时降级为「半透明」以节省电量。"
        } else {
            "Battery Saver is active; real-time refraction and blur are temporarily stepped down to Translucent."
        }
    }
    if (!isNativelySupported(sdkInt)) {
        val fallbackLabel = effective.localizedLabel(isZh)
        return when (this) {
            SurfaceMaterial.LiquidGlass -> if (isZh) {
                "液态玻璃需要 Android 13 及以上系统（AGSL 着色器），当前设备自动回退为「$fallbackLabel」。"
            } else {
                "Liquid Glass requires Android 13 or newer (AGSL shaders). Falling back to $fallbackLabel on this device."
            }
            SurfaceMaterial.BackdropBlur -> if (isZh) {
                "背景模糊需要 Android 12 及以上系统，当前设备自动回退为「$fallbackLabel」。"
            } else {
                "Backdrop Blur requires Android 12 or newer. Falling back to $fallbackLabel on this device."
            }
            else -> ""
        }
    }
    return when (this) {
        SurfaceMaterial.LiquidGlass -> if (isZh) {
            "悬浮底栏、浮钮与菜单启用 AGSL 实时透镜折射、边缘色散、立体内阴影与触控光晕（拖动上方预览胶囊即可体验，致谢 @Kyant0/AndroidLiquidGlass）。"
        } else {
            "Real-time AGSL lens refraction, chromatic dispersion, depth inner shadow, and fingertip bloom on floating chrome — drag the preview pill above to try it (inspired by @Kyant0/AndroidLiquidGlass, Apache-2.0)."
        }
        SurfaceMaterial.BackdropBlur -> if (isZh) {
            "仅对悬浮底栏、浮钮与菜单启用实时背景毛玻璃模糊，通透柔和且无边缘折射变形。"
        } else {
            "Smooth real-time Gaussian backdrop blur on floating chrome without edge lens refraction."
        }
        SurfaceMaterial.Translucent -> if (isZh) {
            "轻量级半透明磨砂与高光描边，全版本兼容且几乎无额外 GPU 开销。"
        } else {
            "Lightweight frosted translucent surfaces with a crisp rim highlight and minimal GPU overhead."
        }
        SurfaceMaterial.Solid -> if (isZh) {
            "恢复原版实色悬浮卡片样式，完全关闭离屏图层捕捉。"
        } else {
            "Original opaque floating cards with offscreen backdrop capture completely disabled."
        }
    }
}
