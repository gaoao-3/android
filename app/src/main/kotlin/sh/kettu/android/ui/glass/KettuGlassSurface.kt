package sh.kettu.android.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import sh.kettu.android.app.KettuStrings
import sh.kettu.android.theme.KettuIcon
import sh.kettu.android.theme.KettuIconView
import sh.kettu.android.theme.KettuType
import sh.kettu.android.theme.Palette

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
) {
    /** Floating bottom navigation dock capsule and `+` new-session circular button. */
    FloatingBar(
        refractionHeightDp = 13f,
        refractionAmountDp = 24f,
        liquidBlurDp = 3.5f,
        frostedBlurDp = 16f,
        chromaticAberration = true,
        lightLiquidTintAlpha = 0.44f,
        darkLiquidTintAlpha = 0.42f,
        lightBlurTintAlpha = 0.66f,
        darkBlurTintAlpha = 0.64f,
        lightTranslucentAlpha = 0.80f,
        darkTranslucentAlpha = 0.80f,
        shadowRadiusDp = 18f,
        shadowElevationDp = 10f,
    ),

    /** Compact floating pills (jump-to-bottom button, toast bar). */
    FloatingPill(
        refractionHeightDp = 10f,
        refractionAmountDp = 18f,
        liquidBlurDp = 3f,
        frostedBlurDp = 14f,
        chromaticAberration = true,
        lightLiquidTintAlpha = 0.48f,
        darkLiquidTintAlpha = 0.46f,
        lightBlurTintAlpha = 0.68f,
        darkBlurTintAlpha = 0.66f,
        lightTranslucentAlpha = 0.82f,
        darkTranslucentAlpha = 0.82f,
        shadowRadiusDp = 14f,
        shadowElevationDp = 6f,
    ),

    /** Larger floating popovers (computer switcher menu) requiring higher text contrast. */
    OverlayCard(
        refractionHeightDp = 15f,
        refractionAmountDp = 20f,
        liquidBlurDp = 12f,
        frostedBlurDp = 22f,
        chromaticAberration = false,
        lightLiquidTintAlpha = 0.68f,
        darkLiquidTintAlpha = 0.66f,
        lightBlurTintAlpha = 0.76f,
        darkBlurTintAlpha = 0.74f,
        lightTranslucentAlpha = 0.88f,
        darkTranslucentAlpha = 0.88f,
        shadowRadiusDp = 24f,
        shadowElevationDp = 18f,
    ),

    /** Top bar pills that sit over app background without a scrolling backdrop layer behind them. */
    TopBarPill(
        refractionHeightDp = 10f,
        refractionAmountDp = 16f,
        liquidBlurDp = 3f,
        frostedBlurDp = 12f,
        chromaticAberration = false,
        lightLiquidTintAlpha = 0.72f,
        darkLiquidTintAlpha = 0.68f,
        lightBlurTintAlpha = 0.78f,
        darkBlurTintAlpha = 0.74f,
        lightTranslucentAlpha = 0.84f,
        darkTranslucentAlpha = 0.82f,
        shadowRadiusDp = 8f,
        shadowElevationDp = 3f,
    ),
}

/**
 * Applies Kettu's unified surface material (Liquid Glass, Backdrop Blur, Translucent, or Classic Solid)
 * to any floating chrome container.
 *
 * When [backdrop] is provided and [material] is [SurfaceMaterial.LiquidGlass] or
 * [SurfaceMaterial.BackdropBlur], live pixels behind the container are sampled in the Draw phase
 * with zero per-frame recomposition.
 */
@Composable
fun Modifier.kettuGlassSurface(
    shape: Shape,
    role: GlassSurfaceRole = GlassSurfaceRole.FloatingBar,
    backdrop: GlassBackdrop? = null,
    material: SurfaceMaterial = LocalEffectiveSurfaceMaterial.current,
    solidColor: Color = Palette.colors.card,
    accentTint: Color? = null,
): Modifier {
    val colors = Palette.colors
    val isDark = colors.isDark
    val effective = material

    val baseTint = accentTint ?: colors.card

    if (backdrop != null && effective == SurfaceMaterial.LiquidGlass) {
        val tintAlpha = if (accentTint != null) {
            0.76f
        } else if (isDark) {
            role.darkLiquidTintAlpha
        } else {
            role.lightLiquidTintAlpha
        }
        val surfaceTint = baseTint.copy(alpha = tintAlpha)
        val highlight = remember(isDark, role) {
            GlassHighlight(
                width = if (role == GlassSurfaceRole.OverlayCard) 0.9.dp else 1.0.dp,
                blurRadius = 0.4.dp,
                alpha = if (isDark) 0.85f else 0.95f,
                style = GlassHighlightStyle.Directional(
                    color = if (isDark) Color.White.copy(alpha = 0.44f) else Color.White.copy(alpha = 0.82f),
                    blendMode = if (isDark) androidx.compose.ui.graphics.BlendMode.Plus else androidx.compose.ui.graphics.BlendMode.SrcOver,
                    angle = 45f,
                    falloff = 1.1f,
                ),
            )
        }
        val shadow = remember(isDark, role) {
            GlassShadow(
                radius = role.shadowRadiusDp.dp,
                offset = DpOffset(0.dp, (role.shadowRadiusDp * 0.22f).dp),
                color = Color.Black.copy(alpha = if (isDark) 0.34f else 0.12f),
            )
        }
        val subtleOutlineColor = if (isDark) {
            Color.White.copy(alpha = 0.14f)
        } else {
            Color.Black.copy(alpha = 0.08f)
        }

        val shapeProvider = remember(shape) { { shape } }
        val highlightProvider = remember(highlight) { { highlight } }
        val shadowProvider = remember(shadow) { { shadow } }
        val effectsBlock: GlassEffectScope.() -> Unit = remember(role, isDark) {
            {
                vibrancy()
                blur(role.liquidBlurDp.dp.toPx())
                lens(
                    refractionHeight = role.refractionHeightDp.dp.toPx(),
                    refractionAmount = role.refractionAmountDp.dp.toPx(),
                    depthEffect = true,
                    chromaticAberration = role.chromaticAberration,
                    chromaticStrength = if (isDark) 0.72f else 0.90f,
                )
            }
        }
        val surfaceBlock: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = remember(surfaceTint) {
            { drawRect(surfaceTint) }
        }

        return this
            .drawGlassBackdrop(
                backdrop = backdrop,
                shape = shapeProvider,
                effects = effectsBlock,
                highlight = highlightProvider,
                shadow = shadowProvider,
                onDrawSurface = surfaceBlock,
            )
            .border(0.5.dp, subtleOutlineColor, shape)
    }

    if (backdrop != null && effective == SurfaceMaterial.BackdropBlur) {
        val tintAlpha = if (accentTint != null) {
            0.80f
        } else if (isDark) {
            role.darkBlurTintAlpha
        } else {
            role.lightBlurTintAlpha
        }
        val surfaceTint = baseTint.copy(alpha = tintAlpha)
        val highlight = remember(isDark) {
            GlassHighlight(
                width = 0.65.dp,
                blurRadius = 0.dp,
                alpha = if (isDark) 0.55f else 0.75f,
                style = GlassHighlightStyle.Plain(
                    color = if (isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.68f),
                    blendMode = androidx.compose.ui.graphics.BlendMode.SrcOver,
                ),
            )
        }
        val shadow = remember(isDark, role) {
            GlassShadow(
                radius = role.shadowRadiusDp.dp,
                offset = DpOffset(0.dp, (role.shadowRadiusDp * 0.22f).dp),
                color = Color.Black.copy(alpha = if (isDark) 0.30f else 0.11f),
            )
        }
        val borderColor = if (isDark) Color.White.copy(alpha = 0.12f) else colors.line
        val shapeProvider = remember(shape) { { shape } }
        val highlightProvider = remember(highlight) { { highlight } }
        val shadowProvider = remember(shadow) { { shadow } }
        val effectsBlock: GlassEffectScope.() -> Unit = remember(role) {
            {
                vibrancy()
                blur(role.frostedBlurDp.dp.toPx())
            }
        }
        val surfaceBlock: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = remember(surfaceTint) {
            { drawRect(surfaceTint) }
        }

        return this
            .drawGlassBackdrop(
                backdrop = backdrop,
                shape = shapeProvider,
                effects = effectsBlock,
                highlight = highlightProvider,
                shadow = shadowProvider,
                onDrawSurface = surfaceBlock,
            )
            .border(0.5.dp, borderColor, shape)
    }

    if (effective != SurfaceMaterial.Solid) {
        // Lightweight Translucent tier (also used as specular styling for TopBarPill without scrolling backdrop).
        val alpha = if (accentTint != null) {
            0.88f
        } else if (isDark) {
            role.darkTranslucentAlpha
        } else {
            role.lightTranslucentAlpha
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
                    colors.line.copy(alpha = 0.75f),
                    Color.White.copy(alpha = 0.55f),
                )
            },
        )
        return this
            .shadow(
                elevation = role.shadowElevationDp.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.32f else 0.12f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.38f else 0.14f),
            )
            .clip(shape)
            .background(baseTint.copy(alpha = alpha))
            .border(0.75.dp, rimBrush, shape)
    }

    // Classic Solid tier — matches original Kettu styling with zero backdrop layer overhead.
    val solidAlpha = if (accentTint != null) 1f else if (role == GlassSurfaceRole.OverlayCard) 1f else 0.96f
    return this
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
 * Interactive live preview stage used in Appearance settings so the user immediately sees
 * Liquid Glass refraction, Backdrop Blur, Translucent, and Classic Solid over rich content.
 */
@Composable
fun SurfaceMaterialPreviewStage(
    effectiveMaterial: SurfaceMaterial,
    modifier: Modifier = Modifier,
) {
    val colors = Palette.colors
    val isDark = colors.isDark
    val previewBackdrop = rememberGlassBackdrop()
    val captureEnabled = effectiveMaterial.requiresBackdropCapture
    val stageShape = RoundedCornerShape(16.dp)
    val blobA = if (isDark) Color(0xFFDF5C26).copy(alpha = 0.65f) else Color(0xFFFF7B3D).copy(alpha = 0.72f)
    val blobB = if (isDark) Color(0xFF3E6BE8).copy(alpha = 0.58f) else Color(0xFF4C8DFF).copy(alpha = 0.62f)
    val blobC = if (isDark) Color(0xFF2CB587).copy(alpha = 0.48f) else Color(0xFF2ECC95).copy(alpha = 0.52f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(118.dp)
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
                            center = Offset(size.width * 0.22f, size.height * 0.38f),
                            radius = size.height * 0.85f,
                        ),
                        radius = size.height * 0.85f,
                        center = Offset(size.width * 0.22f, size.height * 0.38f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(blobB, Color.Transparent),
                            center = Offset(size.width * 0.76f, size.height * 0.54f),
                            radius = size.height * 0.90f,
                        ),
                        radius = size.height * 0.90f,
                        center = Offset(size.width * 0.76f, size.height * 0.54f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(blobC, Color.Transparent),
                            center = Offset(size.width * 0.50f, size.height * 0.86f),
                            radius = size.height * 0.70f,
                        ),
                        radius = size.height * 0.70f,
                        center = Offset(size.width * 0.50f, size.height * 0.86f),
                    )
                }
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            // Mock session list lines passing underneath the floating glass bar so refraction edges pop.
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PreviewMockSessionRow(accent = colors.fox, widthFraction = 0.68f)
                PreviewMockSessionRow(accent = colors.control, widthFraction = 0.84f)
                PreviewMockSessionRow(accent = colors.success, widthFraction = 0.54f)
            }
        }

        // Real floating glass dock + `+` button rendered over the preview backdrop.
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .kettuGlassSurface(
                        shape = CircleShape,
                        role = GlassSurfaceRole.FloatingBar,
                        backdrop = previewBackdrop,
                        material = effectiveMaterial,
                    )
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                val previewIcons = listOf(
                    KettuIcon.Sessions to true,
                    KettuIcon.Bot to false,
                    KettuIcon.Artifacts to false,
                    KettuIcon.Usage to false,
                )
                previewIcons.forEach { (icon, active) ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(
                                if (active) {
                                    if (effectiveMaterial == SurfaceMaterial.LiquidGlass ||
                                        effectiveMaterial == SurfaceMaterial.BackdropBlur
                                    ) {
                                        if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)
                                    } else {
                                        colors.subtle
                                    }
                                } else {
                                    Color.Transparent
                                },
                            ),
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

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .kettuGlassSurface(
                        shape = CircleShape,
                        role = GlassSurfaceRole.FloatingBar,
                        backdrop = previewBackdrop,
                        material = effectiveMaterial,
                    ),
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
                .background(colors.ink.copy(alpha = 0.22f)),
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
            "悬浮底栏、浮钮与菜单启用 AGSL 实时透镜折射、边缘色散与高光（基于 Apache-2.0 致谢 @Kyant0/AndroidLiquidGlass）。"
        } else {
            "Real-time AGSL lens refraction, subtle dispersion, and specular highlights on floating chrome (inspired by @Kyant0/AndroidLiquidGlass, Apache-2.0)."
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
