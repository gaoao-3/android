package sh.kettu.android.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import sh.kettu.android.app.AppModel
import sh.kettu.android.app.KettuStrings
import sh.kettu.android.system.KettuHaptic
import sh.kettu.android.system.LocalKettuHaptics
import sh.kettu.android.theme.CuratedPaletteSwatches
import sh.kettu.android.theme.CustomFontStorage
import sh.kettu.android.theme.KettuColorTheme
import sh.kettu.android.theme.KettuFontConfig
import sh.kettu.android.theme.KettuFontPreset
import sh.kettu.android.theme.KettuIcon
import sh.kettu.android.theme.KettuIconView
import sh.kettu.android.theme.KettuMonoFont
import sh.kettu.android.theme.KettuSerifFont
import sh.kettu.android.theme.KettuThemeOptions
import sh.kettu.android.theme.KettuType
import sh.kettu.android.theme.Palette
import sh.kettu.android.theme.bestOnColor
import sh.kettu.android.theme.buildCustomThemeColors
import sh.kettu.android.theme.colorToArgbLong
import sh.kettu.android.theme.colorToHsv
import sh.kettu.android.theme.formatHexColor
import sh.kettu.android.theme.hsvToColor
import sh.kettu.android.theme.parseHexColor
import sh.kettu.android.ui.common.KettuMotion
import sh.kettu.android.ui.common.KettuSegmentedControl
import sh.kettu.android.ui.common.KettuSwitch
import kotlin.math.roundToInt

/**
 * Custom color palette card shown inside Appearance -> Color theme.
 * Tapping activates [KettuColorTheme.Custom] and reveals the inline interactive HSV palette picker.
 */
@Composable
internal fun CustomColorThemeCard(
    previewDark: Boolean,
    selected: Boolean,
    themeOptions: KettuThemeOptions,
    isZh: Boolean,
    onSelect: () -> Unit,
    onPickColor: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeColors = Palette.colors
    val preview = remember(themeOptions, previewDark) {
        buildCustomThemeColors(options = themeOptions, isDark = previewDark)
    }
    val outerShape = RoundedCornerShape(13.dp)
    val swatchShape = RoundedCornerShape(10.dp)
    val hexLabel = remember(themeOptions.customAccentArgb) {
        formatHexColor(themeOptions.customAccentArgb)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(outerShape)
            .background(if (selected) activeColors.controlTint else activeColors.subtle.copy(alpha = 0.55f))
            .border(
                width = if (selected) 1.5.dp else 0.5.dp,
                color = if (selected) activeColors.control else activeColors.line,
                shape = outerShape,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onSelect)
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 2x2 custom tonal palette badge
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(swatchShape)
                    .background(preview.desk)
                    .border(0.5.dp, preview.lineStrong, swatchShape)
                    .padding(5.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(preview.control),
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(preview.primaryBg),
                        )
                    }
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(preview.merged),
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(preview.info),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = KettuColorTheme.Custom.localizedName(isZh),
                    style = KettuType.rowTitle.copy(
                        fontSize = 15.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = if (selected) activeColors.ink else activeColors.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isZh) "自由选色 · 色板 $hexLabel" else "Custom seed · $hexLabel",
                    style = KettuType.facts.copy(fontSize = 12.sp),
                    color = activeColors.ink3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (selected) {
                KettuIconView(icon = KettuIcon.Check, size = 16.dp, tint = activeColors.control)
            } else {
                Text(
                    text = if (isZh) "调色盘" else "Picker",
                    style = KettuType.tag,
                    color = activeColors.ink3,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(activeColors.subtle)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = selected,
            enter = KettuMotion.expandEnter(),
            exit = KettuMotion.shrinkExit(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HorizontalDivider(color = activeColors.lineSubtle, thickness = 0.5.dp)
                InteractiveColorPalettePicker(
                    selectedArgb = themeOptions.customAccentArgb,
                    isZh = isZh,
                    onColorChange = onPickColor,
                )
            }
        }
    }
}

/**
 * Interactive HSV color picker:
 * - 2D Saturation/Value color field with smooth drag & tap
 * - Rainbow Hue bar with live knob
 * - Curated quick color swatches
 * - Validated `#RRGGBB` HEX code input
 */
@Composable
internal fun InteractiveColorPalettePicker(
    selectedArgb: Long,
    isZh: Boolean,
    onColorChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Palette.colors
    val haptics = LocalKettuHaptics.current
    val focusManager = LocalFocusManager.current
    val initialHsv = remember(selectedArgb) { colorToHsv(Color(selectedArgb or 0xFF000000L)) }

    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2]) }
    var hexInput by remember { mutableStateOf(formatHexColor(selectedArgb)) }
    var hexInvalid by remember { mutableStateOf(false) }

    // Sync external swatch/reset changes back into HSV sliders & HEX field.
    LaunchedEffect(selectedArgb) {
        val currentPacked = colorToArgbLong(hsvToColor(hue, sat, value))
        if (currentPacked != (selectedArgb or 0xFF000000L)) {
            val nextHsv = colorToHsv(Color(selectedArgb or 0xFF000000L))
            hue = nextHsv[0]
            sat = nextHsv[1]
            value = nextHsv[2]
        }
        hexInput = formatHexColor(selectedArgb)
        hexInvalid = false
    }

    fun emitHsv(nextH: Float, nextS: Float, nextV: Float) {
        hue = nextH.coerceIn(0f, 360f)
        sat = nextS.coerceIn(0f, 1f)
        value = nextV.coerceIn(0f, 1f)
        val packed = colorToArgbLong(hsvToColor(hue, sat, value))
        hexInput = formatHexColor(packed)
        hexInvalid = false
        onColorChange(packed)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 1. 2D Saturation × Value gradient pad
        val padShape = RoundedCornerShape(11.dp)
        val huePureColor = hsvToColor(hue, 1f, 1f)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(144.dp)
                .clip(padShape)
                .border(0.75.dp, colors.lineStrong, padShape)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val s = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val v = (1f - offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        haptics.perform(KettuHaptic.Tick)
                        emitHsv(hue, s, v)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val s = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val v = (1f - change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        emitHsv(hue, s, v)
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.White, huePureColor),
                    ),
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black),
                    ),
                )
                val padInset = 10.dp.toPx()
                val cx = (sat * size.width).coerceIn(padInset, (size.width - padInset).coerceAtLeast(padInset))
                val cy = ((1f - value) * size.height).coerceIn(padInset, (size.height - padInset).coerceAtLeast(padInset))
                val picked = hsvToColor(hue, sat, value)
                drawCircle(
                    color = Color.Black.copy(alpha = 0.35f),
                    radius = 10.dp.toPx(),
                    center = Offset(cx, cy),
                )
                drawCircle(
                    color = picked,
                    radius = 8.dp.toPx(),
                    center = Offset(cx, cy),
                )
                drawCircle(
                    color = Color.White,
                    radius = 8.5.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }

        // 2. Rainbow Hue spectrum slider
        val hueBarShape = RoundedCornerShape(999.dp)
        val rainbow = remember {
            listOf(
                Color(0xFFFF0000),
                Color(0xFFFFFF00),
                Color(0xFF00FF00),
                Color(0xFF00FFFF),
                Color(0xFF0000FF),
                Color(0xFFFF00FF),
                Color(0xFFFF0000),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .clip(hueBarShape)
                .border(0.75.dp, colors.lineStrong, hueBarShape)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val nextH = ((offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) * 360f
                        haptics.perform(KettuHaptic.Tick)
                        emitHsv(nextH, sat, value)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val nextH = ((change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) * 360f
                        emitHsv(nextH, sat, value)
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(rainbow),
                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                )
                val thumbX = ((hue / 360f).coerceIn(0f, 1f) * size.width)
                    .coerceIn(size.height / 2f, size.width - size.height / 2f)
                val thumbY = size.height / 2f
                drawCircle(
                    color = Color.Black.copy(alpha = 0.25f),
                    radius = 10.dp.toPx(),
                    center = Offset(thumbX, thumbY),
                )
                drawCircle(
                    color = huePureColor,
                    radius = 8.dp.toPx(),
                    center = Offset(thumbX, thumbY),
                )
                drawCircle(
                    color = Color.White,
                    radius = 8.5.dp.toPx(),
                    center = Offset(thumbX, thumbY),
                    style = Stroke(width = 2.2.dp.toPx()),
                )
            }
        }

        // 3. Curated quick color swatches
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CuratedPaletteSwatches.forEach { swatch ->
                val isCurrent = (selectedArgb or 0xFF000000L) == swatch.argb
                val swatchColor = Color(swatch.argb)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(
                            width = if (isCurrent) 2.dp else 0.75.dp,
                            color = if (isCurrent) colors.ink else colors.lineStrong,
                            shape = CircleShape,
                        )
                        .clickable {
                            haptics.perform(KettuHaptic.Tick)
                            onColorChange(swatch.argb)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isCurrent) {
                        KettuIconView(
                            icon = KettuIcon.Check,
                            size = 13.dp,
                            tint = bestOnColor(swatchColor),
                        )
                    }
                }
            }
        }

        // 4. HEX color input + active preview pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val pickedColor = Color(selectedArgb or 0xFF000000L)
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(pickedColor)
                    .border(0.75.dp, colors.lineStrong, RoundedCornerShape(8.dp)),
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(colors.card)
                    .border(
                        width = 0.75.dp,
                        color = if (hexInvalid) colors.dangerStrong else colors.line,
                        shape = RoundedCornerShape(9.dp),
                    )
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
                BasicTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        val cleaned = raw.take(7)
                        hexInput = cleaned
                        val parsed = parseHexColor(cleaned)
                        if (parsed != null) {
                            hexInvalid = false
                            onColorChange(parsed)
                        } else {
                            hexInvalid = cleaned.removePrefix("#").length >= 6
                        }
                    },
                    singleLine = true,
                    textStyle = KettuType.mono.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.ink,
                    ),
                    cursorBrush = SolidColor(colors.control),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { focusManager.clearFocus() },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                text = if (isZh) "HEX 色值" else "HEX",
                style = KettuType.facts.copy(fontSize = 12.sp),
                color = if (hexInvalid) colors.dangerStrong else colors.ink3,
            )
        }
    }
}

/**
 * Expandable Advanced Theme Settings section inside Appearance:
 * - Accent override (optional custom accent on top of ANY built-in / Dynamic theme)
 * - Surface tint strength slider (0% neutral ↔ 100% rich tinted)
 * - Contrast boost (Standard / Medium / High)
 * - Pure OLED black dark mode toggle
 * - Reset to defaults
 */
@Composable
internal fun AdvancedThemeSettingsSection(
    colorTheme: KettuColorTheme,
    themeOptions: KettuThemeOptions,
    isZh: Boolean,
    app: AppModel,
) {
    val colors = Palette.colors
    val haptics = LocalKettuHaptics.current
    var expanded by remember { mutableStateOf(themeOptions.hasAdvancedOverrides) }
    var showAccentOverridePicker by remember { mutableStateOf(false) }

    val contrastStep = remember(themeOptions.contrastBoost) {
        when {
            themeOptions.contrastBoost >= 0.75f -> 2
            themeOptions.contrastBoost >= 0.25f -> 1
            else -> 0
        }
    }

    SettingsGroupSection(
        header = if (isZh) "高级主题设置" else "Advanced theme settings",
        headerTrailing = {
            if (themeOptions.hasAdvancedOverrides) {
                Text(
                    text = if (isZh) "恢复默认" else "Reset",
                    style = KettuType.buttonSmall.copy(fontSize = 13.sp),
                    color = colors.control,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            haptics.perform(KettuHaptic.Tick)
                            app.resetAdvancedThemeOptions()
                            showAccentOverridePicker = false
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            } else {
                Text(
                    text = if (expanded) (if (isZh) "收起" else "Hide") else (if (isZh) "展开" else "Expand"),
                    style = KettuType.facts,
                    color = colors.ink3,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            haptics.perform(KettuHaptic.Tick)
                            expanded = !expanded
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        },
        footer = if (isZh) {
            "支持叠加应用于任意配色主题：可精细调节表面着色浓度、文字与边框对比度、深色 OLED 纯黑底色以及自定义强调色覆盖。"
        } else {
            "Applies cleanly on top of any color theme: fine-tune surface tint strength, contrast boost, OLED pure black dark mode, and accent overrides."
        },
        contentPadding = PaddingValues(12.dp),
    ) {
        // Collapsible summary header row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                    haptics.perform(KettuHaptic.Tick)
                    expanded = !expanded
                }
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KettuIconView(
                icon = KettuIcon.Sliders,
                size = 18.dp,
                tint = if (themeOptions.hasAdvancedOverrides) colors.control else colors.iconInk,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = if (isZh) "色板微调与显示增强" else "Palette tuning & display polish",
                    style = KettuType.rowTitle.copy(fontSize = 15.sp),
                    color = colors.ink,
                )
                val summary = buildList {
                    if (themeOptions.oledPureBlack) add(if (isZh) "纯黑 OLED" else "OLED Black")
                    if (contrastStep > 0) add(if (isZh) "高对比度" else "Contrast+")
                    if (themeOptions.accentOverrideArgb != null && colorTheme != KettuColorTheme.Custom) {
                        add(formatHexColor(themeOptions.accentOverrideArgb))
                    }
                    val tintPct = (themeOptions.surfaceTintStrength * 100f).roundToInt()
                    if (kotlin.math.abs(themeOptions.surfaceTintStrength - KettuThemeOptions.DEFAULT_SURFACE_TINT_STRENGTH) > 0.02f) {
                        add(if (isZh) "底色着色 $tintPct%" else "Tint $tintPct%")
                    }
                }.joinToString(" · ").ifEmpty {
                    if (isZh) "默认参数 · 点击展开调节" else "Standard · Tap to customize"
                }
                Text(
                    text = summary,
                    style = KettuType.facts.copy(fontSize = 12.sp),
                    color = colors.ink3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            KettuIconView(
                icon = if (expanded) KettuIcon.ChevronUp else KettuIcon.ChevronDown,
                size = 16.dp,
                tint = colors.ink3,
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = KettuMotion.expandEnter(),
            exit = KettuMotion.shrinkExit(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                HorizontalDivider(color = colors.lineSubtle, thickness = 0.5.dp)

                // 1. Pure OLED black dark mode toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            haptics.perform(KettuHaptic.Tick)
                            app.updateThemeOptions { it.copy(oledPureBlack = !it.oledPureBlack) }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = if (isZh) "深色模式纯黑背景（OLED）" else "Pure black dark mode (OLED)",
                            style = KettuType.rowTitle.copy(fontSize = 14.5.sp),
                            color = colors.ink,
                        )
                        Text(
                            text = if (isZh) "将深色主背景压至 #000000，更省电且层次分明" else "Uses true #000000 backgrounds in dark mode",
                            style = KettuType.facts.copy(fontSize = 12.sp),
                            color = colors.ink3,
                        )
                    }
                    KettuSwitch(
                        checked = themeOptions.oledPureBlack,
                        onCheckedChange = { checked ->
                            haptics.perform(KettuHaptic.Tick)
                            app.updateThemeOptions { it.copy(oledPureBlack = checked) }
                        },
                    )
                }

                HorizontalDivider(color = colors.lineSubtle, thickness = 0.5.dp)

                // 2. Surface tint strength slider
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isZh) "背景着色浓度" else "Surface tint strength",
                            style = KettuType.rowTitle.copy(fontSize = 14.5.sp),
                            color = colors.ink,
                        )
                        Text(
                            text = "${(themeOptions.surfaceTintStrength * 100f).roundToInt()}%",
                            style = KettuType.mono.copy(fontSize = 12.5.sp),
                            color = colors.ink3,
                        )
                    }
                    Slider(
                        value = themeOptions.surfaceTintStrength,
                        onValueChange = { next ->
                            app.updateThemeOptions { it.copy(surfaceTintStrength = next.coerceIn(0f, 1f)) }
                        },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = colors.control,
                            activeTrackColor = colors.control,
                            inactiveTrackColor = colors.track,
                        ),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (isZh) "纯净中性" else "Neutral",
                            style = KettuType.tag,
                            color = colors.ink3,
                        )
                        Text(
                            text = if (isZh) "浓郁氛围" else "Expressive",
                            style = KettuType.tag,
                            color = colors.ink3,
                        )
                    }
                }

                HorizontalDivider(color = colors.lineSubtle, thickness = 0.5.dp)

                // 3. Contrast boost segmented control
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isZh) "文字与边框对比度" else "Text & border contrast",
                        style = KettuType.rowTitle.copy(fontSize = 14.5.sp),
                        color = colors.ink,
                    )
                    KettuSegmentedControl(
                        options = listOf(
                            0 to if (isZh) "标准" else "Standard",
                            1 to if (isZh) "增强" else "Medium",
                            2 to if (isZh) "高对比" else "High",
                        ),
                        selected = contrastStep,
                        onSelect = { step ->
                            haptics.perform(KettuHaptic.Tick)
                            val boost = when (step) {
                                1 -> 0.45f
                                2 -> 0.90f
                                else -> 0f
                            }
                            app.updateThemeOptions { it.copy(contrastBoost = boost) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // 4. Optional accent color override (shown for non-Custom themes)
                if (colorTheme != KettuColorTheme.Custom) {
                    HorizontalDivider(color = colors.lineSubtle, thickness = 0.5.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = if (isZh) "覆盖主题强调色" else "Override accent color",
                                    style = KettuType.rowTitle.copy(fontSize = 14.5.sp),
                                    color = colors.ink,
                                )
                                Text(
                                    text = themeOptions.accentOverrideArgb?.let {
                                        if (isZh) "当前覆盖 ${formatHexColor(it)}" else "Active override ${formatHexColor(it)}"
                                    } ?: if (isZh) "跟随当前主题原配强调色" else "Following active theme accent",
                                    style = KettuType.facts.copy(fontSize = 12.sp),
                                    color = colors.ink3,
                                )
                            }
                            KettuSwitch(
                                checked = themeOptions.accentOverrideArgb != null,
                                onCheckedChange = { enabled ->
                                    haptics.perform(KettuHaptic.Tick)
                                    if (enabled) {
                                        val seed = themeOptions.customAccentArgb
                                        app.updateThemeOptions { it.copy(accentOverrideArgb = seed) }
                                        showAccentOverridePicker = true
                                    } else {
                                        app.updateThemeOptions { it.copy(accentOverrideArgb = null) }
                                        showAccentOverridePicker = false
                                    }
                                },
                            )
                        }

                        val activeOverride = themeOptions.accentOverrideArgb
                        if (activeOverride != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (isZh) "点击下方调色盘微调覆盖色" else "Tune override color",
                                    style = KettuType.facts.copy(fontSize = 12.sp),
                                    color = colors.ink3,
                                )
                                Text(
                                    text = if (showAccentOverridePicker) (if (isZh) "收色调色盘" else "Hide picker") else (if (isZh) "展开调色盘" else "Open picker"),
                                    style = KettuType.buttonSmall.copy(fontSize = 12.5.sp),
                                    color = colors.control,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { showAccentOverridePicker = !showAccentOverridePicker }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                            }
                            if (showAccentOverridePicker) {
                                InteractiveColorPalettePicker(
                                    selectedArgb = activeOverride,
                                    isZh = isZh,
                                    onColorChange = { argb ->
                                        app.updateThemeOptions { it.copy(accentOverrideArgb = argb) }
                                    },
                                )
                            } else {
                                // Compact quick swatch row
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    CuratedPaletteSwatches.forEach { swatch ->
                                        val isCurrent = (activeOverride or 0xFF000000L) == swatch.argb
                                        val swColor = Color(swatch.argb)
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(swColor)
                                                .border(
                                                    width = if (isCurrent) 2.dp else 0.75.dp,
                                                    color = if (isCurrent) colors.ink else colors.lineStrong,
                                                    shape = CircleShape,
                                                )
                                                .clickable {
                                                    haptics.perform(KettuHaptic.Tick)
                                                    app.updateThemeOptions { it.copy(accentOverrideArgb = swatch.argb) }
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (isCurrent) {
                                                KettuIconView(
                                                    icon = KettuIcon.Check,
                                                    size = 12.dp,
                                                    tint = bestOnColor(swColor),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Global font switcher & local `.ttf` / `.otf` custom font importer inside Appearance settings.
 */
@Composable
internal fun FontSettingsSection(
    fontConfig: KettuFontConfig,
    isZh: Boolean,
    app: AppModel,
) {
    val colors = Palette.colors
    val context = LocalContext.current
    val haptics = LocalKettuHaptics.current
    val scope = rememberCoroutineScope()
    var importing by remember { mutableStateOf(false) }

    val fontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            val result = CustomFontStorage.importFromUri(context, uri)
            importing = false
            result.onSuccess { (path, displayName) ->
                haptics.perform(KettuHaptic.Confirm)
                app.setCustomFont(path, displayName)
                app.showToast(
                    if (isZh) "已应用字体：${displayName.substringBeforeLast('.')}"
                    else "Applied font: ${displayName.substringBeforeLast('.')}",
                )
            }.onFailure { err ->
                app.showToast(
                    err.message ?: if (isZh) "字体导入失败" else "Could not import font",
                )
            }
        }
    }

    SettingsGroupSection(
        header = if (isZh) "应用字体" else "App font",
        headerTrailing = {
            Text(
                text = fontConfig.displayLabel(isZh),
                style = KettuType.facts,
                color = colors.ink3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        footer = if (isZh) {
            "支持内置字体切换或从手机导入本地 .ttf / .otf 字体文件，立即作用于对话、Markdown 正文与界面文字。"
        } else {
            "Switch between built-in typefaces or import a local .ttf / .otf font file. Applies immediately across chats, Markdown prose, and UI."
        },
        contentPadding = PaddingValues(12.dp),
    ) {
        // 1. Live bilingual typography preview card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.subtle.copy(alpha = if (colors.isDark) 0.55f else 0.72f))
                .border(0.5.dp, colors.lineSubtle, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = if (isZh) "实时字体预览 · Typography" else "Live Font Preview · 实时预览",
                style = KettuType.rowTitle.copy(fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold),
                color = colors.threadInk,
            )
            Text(
                text = if (isZh) {
                    "春风拂过代码行间，0123456789 清晰自然。"
                } else {
                    "The quick brown fox jumps over 0123456789 lines of prose."
                },
                style = KettuType.body.copy(fontSize = 14.5.sp, lineHeight = 21.sp),
                color = colors.prose,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "val theme = KettuTheme()",
                    style = KettuType.code.copy(fontSize = 12.sp),
                    color = colors.codeInline,
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(colors.codeInlineBg)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // 2. Built-in font preset 2×2 grid (each rendered in its own typeface!)
        val presetRows = remember { KettuFontPreset.builtInPresets.chunked(2) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            presetRows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { preset ->
                        val isSelected = fontConfig.preset == preset
                        val sampleFamily = remember(preset) {
                            when (preset) {
                                KettuFontPreset.System -> FontFamily.Default
                                KettuFontPreset.Sans -> FontFamily.SansSerif
                                KettuFontPreset.Serif -> KettuSerifFont
                                KettuFontPreset.Mono -> KettuMonoFont
                                KettuFontPreset.Custom -> FontFamily.Default
                            }
                        }
                        val cardShape = RoundedCornerShape(11.dp)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(cardShape)
                                .background(if (isSelected) colors.controlTint else colors.subtle.copy(alpha = 0.5f))
                                .border(
                                    width = if (isSelected) 1.5.dp else 0.5.dp,
                                    color = if (isSelected) colors.control else colors.line,
                                    shape = cardShape,
                                )
                                .clickable {
                                    if (!isSelected) haptics.perform(KettuHaptic.Tick)
                                    app.setFontPreset(preset)
                                }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Aa 永",
                                    fontFamily = sampleFamily,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) colors.control else colors.ink,
                                )
                                if (isSelected) {
                                    KettuIconView(icon = KettuIcon.Check, size = 14.dp, tint = colors.control)
                                }
                            }
                            Text(
                                text = preset.localizedName(isZh),
                                style = KettuType.facts.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = if (isSelected) colors.ink else colors.ink2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = preset.localizedSubtitle(isZh),
                                style = KettuType.tag,
                                color = colors.ink3,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // 3. Imported custom font card / import trigger
        val customSelected = fontConfig.preset == KettuFontPreset.Custom && fontConfig.hasCustomFont
        val importShape = RoundedCornerShape(11.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(importShape)
                .background(if (customSelected) colors.controlTint else colors.subtle.copy(alpha = 0.45f))
                .border(
                    width = if (customSelected) 1.5.dp else 0.5.dp,
                    color = if (customSelected) colors.control else colors.line,
                    shape = importShape,
                )
                .clickable(enabled = !importing) {
                    if (fontConfig.hasCustomFont && !customSelected) {
                        haptics.perform(KettuHaptic.Tick)
                        app.setFontPreset(KettuFontPreset.Custom)
                    } else {
                        fontPickerLauncher.launch(arrayOf("font/*", "application/octet-stream", "*/*"))
                    }
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KettuIconView(
                icon = KettuIcon.File,
                size = 18.dp,
                tint = if (customSelected) colors.control else colors.iconInk,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (importing) {
                        if (isZh) "正在校验字体文件…" else "Validating font file…"
                    } else if (fontConfig.hasCustomFont) {
                        fontConfig.customFontName ?: if (isZh) "自定义字体" else "Custom font"
                    } else {
                        if (isZh) "导入本地字体（.ttf / .otf）" else "Import custom font (.ttf / .otf)"
                    },
                    style = KettuType.rowTitle.copy(fontSize = 14.5.sp),
                    color = if (customSelected) colors.ink else colors.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (fontConfig.hasCustomFont) {
                        if (customSelected) {
                            if (isZh) "已启用 · 点击右侧可更换或移除" else "Active · Replace or remove on the right"
                        } else {
                            if (isZh) "点击启用已导入的自定义字体" else "Tap to activate imported font"
                        }
                    } else {
                        if (isZh) "支持思源黑体、霞鹜文楷、苹方等本地字体" else "Supports TrueType & OpenType fonts from storage"
                    },
                    style = KettuType.facts.copy(fontSize = 12.sp),
                    color = colors.ink3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (fontConfig.hasCustomFont) {
                Text(
                    text = if (isZh) "更换" else "Replace",
                    style = KettuType.buttonSmall.copy(fontSize = 12.5.sp),
                    color = colors.control,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = !importing) {
                            fontPickerLauncher.launch(arrayOf("font/*", "application/octet-stream", "*/*"))
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptics.perform(KettuHaptic.Tick)
                            app.clearCustomFont()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    KettuIconView(
                        icon = KettuIcon.Close,
                        size = 14.dp,
                        tint = colors.ink3,
                        contentDescription = if (isZh) "移除自定义字体" else "Remove custom font",
                    )
                }
            } else {
                KettuIconView(
                    icon = KettuIcon.Plus,
                    size = 16.dp,
                    tint = colors.control,
                )
            }
        }

        // 4. Optional toggle: apply selected font to code blocks as well
        if (fontConfig.preset != KettuFontPreset.System) {
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = colors.lineSubtle, thickness = 0.5.dp)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptics.perform(KettuHaptic.Tick)
                        app.setApplyFontToCode(!fontConfig.applyToCode)
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (isZh) "代码块与行内代码同步字体" else "Apply font to code blocks",
                        style = KettuType.rowTitle.copy(fontSize = 14.sp),
                        color = colors.ink,
                    )
                    Text(
                        text = if (isZh) "关闭时代码保持 JetBrains Mono 等宽字体" else "When off, code stays in JetBrains Mono",
                        style = KettuType.facts.copy(fontSize = 12.sp),
                        color = colors.ink3,
                    )
                }
                KettuSwitch(
                    checked = fontConfig.applyToCode,
                    onCheckedChange = { checked ->
                        haptics.perform(KettuHaptic.Tick)
                        app.setApplyFontToCode(checked)
                    },
                )
            }
        }
    }
}
