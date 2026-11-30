package sh.kettu.android.ui.common

import android.content.Context
import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.PopupProperties
import sh.kettu.android.theme.Palette
import sh.kettu.android.ui.glass.LocalEffectiveSurfaceMaterial
import sh.kettu.android.ui.glass.SurfaceMaterial
import java.util.function.Consumer

// Sheets, dialogs and menus are windows of their own, above the lock cover drawn in the content,
// so the app uses these instead of Material's: each closes once Kettu locks, as a tap outside would.
// In translucent / Liquid Glass surface modes they also apply unified frosted glass styling and
// Android 12+ hardware cross-window blur behind modal dialogs and bottom sheets.

/** Whether Kettu is locked. */
val LocalAppLocked = compositionLocalOf { false }

private val GlassSheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val GlassDialogShape = RoundedCornerShape(26.dp)
private val GlassMenuShape = RoundedCornerShape(18.dp)

@Composable
private fun DismissWhenLocked(onDismissRequest: () -> Unit) {
    val dismiss by rememberUpdatedState(onDismissRequest)
    LaunchedEffect(Unit) { dismiss() }
}

@Composable
private fun rememberCrossWindowBlurAvailable(wantsBlur: Boolean): Boolean {
    if (!wantsBlur || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    val view = LocalView.current
    val wm = remember(view) {
        view.context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    }
    var enabled by remember(wm) { mutableStateOf(wm?.isCrossWindowBlurEnabled == true) }
    DisposableEffect(wm) {
        if (wm == null) return@DisposableEffect onDispose {}
        val listener = Consumer<Boolean> { enabled = it }
        runCatching { wm.addCrossWindowBlurEnabledListener(listener) }
        onDispose {
            runCatching { wm.removeCrossWindowBlurEnabledListener(listener) }
        }
    }
    return enabled
}

@Composable
private fun ApplyDialogWindowBlur(
    enabled: Boolean,
    blurRadiusDp: Dp,
) {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val view = LocalView.current
    val density = LocalDensity.current
    val radiusPx = with(density) { blurRadiusDp.roundToPx() }.coerceAtLeast(1)
    DisposableEffect(view, radiusPx) {
        val window = (view.parent as? DialogWindowProvider)?.window
        val wm = view.context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val applied = if (window != null && wm != null && wm.isCrossWindowBlurEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply {
                blurBehindRadius = radiusPx
            }
            true
        } else {
            false
        }
        onDispose {
            if (applied && window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply {
                    blurBehindRadius = 0
                }
            }
        }
    }
}

private fun Modifier.glassWindowRim(
    shape: Shape,
    isDark: Boolean,
    topOnly: Boolean,
): Modifier = drawWithContent {
    drawContent()
    val outline = shape.createOutline(size, layoutDirection, this)
    val rimBrush = if (topOnly) {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (isDark) 0.24f else 0.92f),
            0.16f to Color.White.copy(alpha = if (isDark) 0.08f else 0.30f),
            0.40f to Color.Transparent,
            1f to Color.Transparent,
        )
    } else {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (isDark) 0.24f else 0.88f),
            0.45f to Color.White.copy(alpha = if (isDark) 0.08f else 0.24f),
            1f to if (isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.06f),
        )
    }
    drawOutline(
        outline = outline,
        brush = rimBrush,
        style = Stroke(width = 1.dp.toPx()),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DefaultSheetDragHandle() {
    val material = LocalEffectiveSurfaceMaterial.current
    if (material == SurfaceMaterial.Solid) {
        BottomSheetDefaults.DragHandle()
    } else {
        val colors = Palette.colors
        Box(
            modifier = Modifier
                .padding(top = 10.dp, bottom = 6.dp)
                .size(width = 38.dp, height = 4.dp)
                .clip(CircleShape)
                .background(colors.ink.copy(alpha = if (colors.isDark) 0.28f else 0.18f)),
        )
    }
}

/** Material's [androidx.compose.material3.ModalBottomSheet], closed while Kettu is locked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    sheetMaxWidth: Dp = BottomSheetDefaults.SheetMaxWidth,
    shape: Shape = BottomSheetDefaults.ExpandedShape,
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    contentColor: Color = contentColorFor(containerColor),
    tonalElevation: Dp = 0.dp,
    scrimColor: Color = BottomSheetDefaults.ScrimColor,
    dragHandle: @Composable (() -> Unit)? = { DefaultSheetDragHandle() },
    contentWindowInsets: @Composable () -> WindowInsets = { BottomSheetDefaults.windowInsets },
    properties: ModalBottomSheetProperties = ModalBottomSheetDefaults.properties,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalAppLocked.current) {
        DismissWhenLocked(onDismissRequest)
        return
    }
    val colors = Palette.colors
    val material = LocalEffectiveSurfaceMaterial.current
    val useGlass = material != SurfaceMaterial.Solid
    val wantsBlur = material.requiresBackdropCapture
    val crossWindowBlur = rememberCrossWindowBlurAvailable(wantsBlur)

    val effectiveShape = if (useGlass && shape is RoundedCornerShape) GlassSheetShape else shape
    val effectiveContainerColor = if (useGlass && containerColor.alpha > 0.95f) {
        val alpha = when {
            crossWindowBlur -> if (colors.isDark) 0.80f else 0.84f
            else -> if (colors.isDark) 0.92f else 0.94f
        }
        containerColor.copy(alpha = alpha)
    } else {
        containerColor
    }
    val effectiveScrimColor = if (useGlass && scrimColor == BottomSheetDefaults.ScrimColor) {
        Color.Black.copy(alpha = if (colors.isDark) 0.42f else 0.18f)
    } else {
        scrimColor
    }
    val effectiveModifier = if (useGlass) {
        modifier.glassWindowRim(shape = effectiveShape, isDark = colors.isDark, topOnly = true)
    } else {
        modifier
    }

    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = effectiveModifier,
        sheetState = sheetState,
        sheetMaxWidth = sheetMaxWidth,
        shape = effectiveShape,
        containerColor = effectiveContainerColor,
        contentColor = contentColor,
        tonalElevation = if (useGlass) 0.dp else tonalElevation,
        scrimColor = effectiveScrimColor,
        dragHandle = dragHandle,
        contentWindowInsets = contentWindowInsets,
        properties = properties,
        content = {
            if (wantsBlur) {
                ApplyDialogWindowBlur(enabled = true, blurRadiusDp = 18.dp)
            }
            content()
        },
    )
}

/** Material's [androidx.compose.material3.AlertDialog], closed while Kettu is locked. */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    shape: Shape = AlertDialogDefaults.shape,
    containerColor: Color = AlertDialogDefaults.containerColor,
    iconContentColor: Color = AlertDialogDefaults.iconContentColor,
    titleContentColor: Color = AlertDialogDefaults.titleContentColor,
    textContentColor: Color = AlertDialogDefaults.textContentColor,
    tonalElevation: Dp = AlertDialogDefaults.TonalElevation,
    properties: DialogProperties = DialogProperties(),
) {
    if (LocalAppLocked.current) {
        DismissWhenLocked(onDismissRequest)
        return
    }
    val colors = Palette.colors
    val material = LocalEffectiveSurfaceMaterial.current
    val useGlass = material != SurfaceMaterial.Solid
    val wantsBlur = material.requiresBackdropCapture
    val crossWindowBlur = rememberCrossWindowBlurAvailable(wantsBlur)

    val effectiveShape = if (useGlass && shape == AlertDialogDefaults.shape) GlassDialogShape else shape
    val effectiveContainerColor = if (useGlass && containerColor.alpha > 0.95f) {
        val alpha = when {
            crossWindowBlur -> if (colors.isDark) 0.84f else 0.88f
            else -> if (colors.isDark) 0.94f else 0.95f
        }
        containerColor.copy(alpha = alpha)
    } else {
        containerColor
    }
    val effectiveModifier = if (useGlass) {
        modifier.glassWindowRim(shape = effectiveShape, isDark = colors.isDark, topOnly = false)
    } else {
        modifier
    }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            if (wantsBlur) {
                ApplyDialogWindowBlur(enabled = true, blurRadiusDp = 16.dp)
            }
            confirmButton()
        },
        modifier = effectiveModifier,
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
        shape = effectiveShape,
        containerColor = effectiveContainerColor,
        iconContentColor = iconContentColor,
        titleContentColor = titleContentColor,
        textContentColor = textContentColor,
        tonalElevation = if (useGlass) 0.dp else tonalElevation,
        properties = properties,
    )
}

/** Compose's [androidx.compose.ui.window.Dialog], closed while Kettu is locked. */
@Composable
fun Dialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit,
) {
    if (LocalAppLocked.current) {
        DismissWhenLocked(onDismissRequest)
        return
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismissRequest, properties = properties, content = content)
}

/** Material's [androidx.compose.material3.DropdownMenu], closed while Kettu is locked. */
@Composable
fun DropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    scrollState: ScrollState = rememberScrollState(),
    properties: PopupProperties = PopupProperties(focusable = true),
    shape: Shape = MenuDefaults.shape,
    containerColor: Color = MenuDefaults.containerColor,
    tonalElevation: Dp = MenuDefaults.TonalElevation,
    shadowElevation: Dp = MenuDefaults.ShadowElevation,
    border: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val locked = LocalAppLocked.current
    if (locked && expanded) DismissWhenLocked(onDismissRequest)
    val colors = Palette.colors
    val useGlass = LocalEffectiveSurfaceMaterial.current != SurfaceMaterial.Solid

    val effectiveShape = if (useGlass && shape == MenuDefaults.shape) GlassMenuShape else shape
    val effectiveContainerColor = if (useGlass && containerColor.alpha > 0.95f) {
        containerColor.copy(alpha = if (colors.isDark) 0.88f else 0.90f)
    } else {
        containerColor
    }
    val effectiveBorder = if (useGlass && border == null) {
        BorderStroke(
            width = 0.75.dp,
            brush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (colors.isDark) 0.22f else 0.88f),
                0.5f to Color.White.copy(alpha = if (colors.isDark) 0.08f else 0.26f),
                1f to if (colors.isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.08f),
            ),
        )
    } else {
        border
    }

    androidx.compose.material3.DropdownMenu(
        expanded = expanded && !locked,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        offset = offset,
        scrollState = scrollState,
        properties = properties,
        shape = effectiveShape,
        containerColor = effectiveContainerColor,
        tonalElevation = if (useGlass) 0.dp else tonalElevation,
        shadowElevation = if (useGlass) 14.dp else shadowElevation,
        border = effectiveBorder,
        content = content,
    )
}
