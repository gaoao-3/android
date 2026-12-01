package sh.kettu.android.ui.common

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import sh.kettu.android.app.AppRoute
import kotlin.math.PI
import kotlin.math.sin

/**
 * Global motion personality preset selectable in Gestures & Motion settings:
 * - [Aurora]: ColorOS 15–17 inspired parallel interruptible springs, dynamic screen corner morphing,
 *   rubber-band overscroll rebound, anchor-pivot menus, and shared container transforms.
 * - [Standard]: Critically-damped minimalist transitions with zero overshoot and system overscroll.
 */
enum class MotionStyle(val key: String) {
    Aurora("aurora"),
    Standard("standard"),
    ;

    companion object {
        fun fromKey(raw: String?): MotionStyle = when (raw) {
            Standard.key -> Standard
            else -> Aurora
        }
    }
}

/** Active [MotionStyle] propagated through Composition (read on style switch, never per frame). */
val LocalMotionStyle = staticCompositionLocalOf { MotionStyle.Aurora }

/**
 * Mutable-state lifecycle holder for a route slot provided via [LocalRouteLifecycle].
 *
 * Providing a single stable instance (instead of toggling primitive `staticCompositionLocalOf`
 * booleans) ensures flipping [visible] or [settled] during 120 Hz hot-standby open/close triggers
 * ZERO subtree recomposition inside pre-composed screens. Consumers observe [visible]/[settled]
 * inside `LaunchedEffect` via `snapshotFlow`.
 */
@Stable
class RouteLifecycleState(
    initialVisible: Boolean = true,
    initialSettled: Boolean = true,
) {
    var visible by mutableStateOf(initialVisible)
    var settled by mutableStateOf(initialSettled)
}

/** Route slot lifecycle holder; reference stays constant for the lifetime of the slot. */
val LocalRouteLifecycle = staticCompositionLocalOf { RouteLifecycleState() }

/**
 * Signal propagated from [sh.kettu.android.app.MainActivity] so programmatic transitions and
 * gestures can hint [sh.kettu.android.system.DisplayFrameRateController] in Auto frame-rate mode.
 */
val LocalMotionBoost = staticCompositionLocalOf<() -> Unit> { {} }

/** Root [SharedTransitionScope] provided by [sh.kettu.android.ui.main.KettuAppRoot] for shared container transforms. */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalKettuSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** Active [AnimatedVisibilityScope] for the current route/sheet container transition. */
val LocalKettuAnimatedVisibilityScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** Shared bounds spring adapting to the active [MotionStyle] (supple Aurora vs critically-damped Standard). */
@OptIn(ExperimentalSharedTransitionApi::class)
val KettuSharedBoundsTransform = BoundsTransform { _, _ ->
    if (KettuMotion.isAurora) {
        spring<Rect>(dampingRatio = 0.86f, stiffness = 390f)
    } else {
        spring<Rect>(dampingRatio = 0.94f, stiffness = 430f)
    }
}

/**
 * Opts this composable into a Compose [SharedTransitionScope.sharedBounds] container transform
 * when rendered inside a [SharedTransitionLayout] + [AnimatedVisibilityScope]; safely no-ops otherwise.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.kettuSharedBounds(
    key: Any,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    val sharedScope = LocalKettuSharedTransitionScope.current ?: return this
    val visibilityScope = LocalKettuAnimatedVisibilityScope.current ?: return this
    return with(sharedScope) {
        this@kettuSharedBounds.sharedBounds(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = visibilityScope,
            boundsTransform = KettuSharedBoundsTransform,
        )
    }
}

/**
 * Opts this composable into a Compose [SharedTransitionScope.sharedElement] transition when rendered
 * inside a [SharedTransitionLayout] + [AnimatedVisibilityScope]; safely no-ops otherwise.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.kettuSharedElement(
    key: Any,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    val sharedScope = LocalKettuSharedTransitionScope.current ?: return this
    val visibilityScope = LocalKettuAnimatedVisibilityScope.current ?: return this
    return with(sharedScope) {
        this@kettuSharedElement.sharedElement(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = visibilityScope,
            boundsTransform = KettuSharedBoundsTransform,
        )
    }
}

/**
 * Centralized physics & easing tokens for Kettu Android.
 *
 * All springs are velocity-continuous and refresh-rate independent, so they automatically adapt
 * cleanly across 60 Hz, 90 Hz, 120 Hz, and 144 Hz LTPO displays without frame-rate hardcoding.
 */
object KettuMotion {
    /** Global motion style synchronized with [sh.kettu.android.app.AppUiState.motionStyle]. */
    @Volatile
    var style: MotionStyle = MotionStyle.Aurora

    val isAurora: Boolean
        get() = style == MotionStyle.Aurora

    /** Emphatic decelerate curve matching Material 3 / fluid sheet settle. */
    val StandardEasing = FastOutSlowInEasing
    val DecelerateEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val AccelerateEasing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

    /** Pre-allocated shapes reused inside Draw-phase predictive back and dynamic corner layers. */
    val PredictiveBackCardShape = RoundedCornerShape(28.dp)
    val PredictiveTabBackShape = RoundedCornerShape(20.dp)
    val AuroraSheetCornerShape = RoundedCornerShape(28.dp)
    val AuroraUnderlayCornerShape = RoundedCornerShape(22.dp)

    const val EFFECT_FAST_MS: Int = 140
    const val EFFECT_STANDARD_MS: Int = 180
    const val EFFECT_EXIT_MS: Int = 150

    /** Fluid page push spring: supple Aurora curve with crisp 120Hz responsiveness vs critically-damped Standard. */
    fun pagePushSpringFloat(): SpringSpec<Float> =
        if (isAurora) spring(dampingRatio = 0.88f, stiffness = 410f, visibilityThreshold = 0.004f)
        else spring(dampingRatio = 0.96f, stiffness = 360f, visibilityThreshold = 0.004f)

    fun pagePushSpringIntOffset(): SpringSpec<IntOffset> =
        if (isAurora) spring(dampingRatio = 0.88f, stiffness = 410f, visibilityThreshold = IntOffset(2, 2))
        else spring(dampingRatio = 0.96f, stiffness = 360f, visibilityThreshold = IntOffset(2, 2))

    /** Brisker pop spring so returning feels immediate yet unhurried. */
    fun pagePopSpringFloat(): SpringSpec<Float> =
        if (isAurora) spring(dampingRatio = 0.91f, stiffness = 470f, visibilityThreshold = 0.004f)
        else spring(dampingRatio = 0.98f, stiffness = 410f, visibilityThreshold = 0.004f)

    fun pagePopSpringIntOffset(): SpringSpec<IntOffset> =
        if (isAurora) spring(dampingRatio = 0.91f, stiffness = 470f, visibilityThreshold = IntOffset(2, 2))
        else spring(dampingRatio = 0.98f, stiffness = 410f, visibilityThreshold = IntOffset(2, 2))

    /** GPU origin-morph spring for FAB (+ -> NewSession) and Search pill container expansion. */
    fun containerMorphEnterSpring(): SpringSpec<Float> =
        if (isAurora) spring(dampingRatio = 0.86f, stiffness = 460f, visibilityThreshold = 0.005f)
        else spring(dampingRatio = 0.96f, stiffness = 420f, visibilityThreshold = 0.005f)

    fun containerMorphExitSpring(): SpringSpec<Float> =
        if (isAurora) spring(dampingRatio = 0.94f, stiffness = 560f, visibilityThreshold = 0.01f)
        else spring(dampingRatio = 0.98f, stiffness = 500f, visibilityThreshold = 0.01f)

    /** Parallel velocity-continuous glide for bottom-dock primary tab switches. */
    fun tabSpringFloat(): SpringSpec<Float> =
        if (isAurora) spring(dampingRatio = 0.84f, stiffness = 410f, visibilityThreshold = 0.004f)
        else spring(dampingRatio = 0.94f, stiffness = 420f, visibilityThreshold = 0.004f)

    fun tabSpringIntOffset(): SpringSpec<IntOffset> =
        if (isAurora) spring(dampingRatio = 0.84f, stiffness = 390f)
        else spring(dampingRatio = 0.94f, stiffness = 420f)

    fun spatialSpringFloat(): SpringSpec<Float> =
        if (isAurora) spring(dampingRatio = 0.83f, stiffness = 430f)
        else spring(dampingRatio = 0.90f, stiffness = 460f)

    fun spatialSpringIntOffset(): SpringSpec<IntOffset> =
        if (isAurora) spring(dampingRatio = 0.83f, stiffness = 430f)
        else spring(dampingRatio = 0.90f, stiffness = 460f)

    fun spatialSpringIntSize(): SpringSpec<IntSize> =
        if (isAurora) spring(dampingRatio = 0.83f, stiffness = 430f)
        else spring(dampingRatio = 0.90f, stiffness = 460f)

    /** Spring for anchor-pivoted menus & dropdown sheets growing from their trigger control. */
    fun anchorPopupSpringFloat(): SpringSpec<Float> =
        if (isAurora) spring(dampingRatio = 0.80f, stiffness = 480f)
        else spring(dampingRatio = 0.92f, stiffness = 500f)

    /** ColorOS-style spring-back for rubber-band list overscroll release. */
    fun overscrollSpringFloat(): SpringSpec<Float> =
        spring(dampingRatio = 0.78f, stiffness = 360f)

    /** Quick momentum impulse spring when a fast fling hits a list edge. */
    fun overscrollImpactSpringFloat(): SpringSpec<Float> =
        spring(dampingRatio = 0.92f, stiffness = 780f)

    fun expandEnter(): EnterTransition =
        expandVertically(animationSpec = spatialSpringIntSize()) + fadeIn(effectStandard())

    fun shrinkExit(): ExitTransition =
        if (isAurora) {
            shrinkVertically(animationSpec = spatialSpringIntSize()) + fadeOut(effectExit())
        } else {
            shrinkVertically(animationSpec = tween(190, easing = StandardEasing)) + fadeOut(effectExit())
        }

    fun floatingPillEnter(): EnterTransition =
        slideInVertically(animationSpec = spatialSpringIntOffset()) { it / 2 } +
            scaleIn(animationSpec = snappySpringFloat(), initialScale = 0.88f) +
            fadeIn(effectFast())

    fun floatingPillExit(): ExitTransition =
        if (isAurora) {
            slideOutVertically(animationSpec = spatialSpringIntOffset()) { it / 2 } +
                scaleOut(animationSpec = snappySpringFloat(), targetScale = 0.88f) +
                fadeOut(effectExit())
        } else {
            slideOutVertically(animationSpec = tween(170, easing = StandardEasing)) { it / 2 } +
                scaleOut(animationSpec = tween(150, easing = StandardEasing), targetScale = 0.88f) +
                fadeOut(effectExit())
        }

    fun snappySpringFloat(): SpringSpec<Float> =
        if (isAurora) spring(dampingRatio = 0.78f, stiffness = 520f)
        else spring(dampingRatio = 0.85f, stiffness = 560f)

    fun microSpringFloat(): SpringSpec<Float> =
        if (isAurora) spring(dampingRatio = 0.68f, stiffness = 580f)
        else spring(dampingRatio = 0.76f, stiffness = 620f)

    /** Smooth spring-back when the user cancels a predictive-back swipe. */
    fun predictiveCancelSpring(): SpringSpec<Float> =
        if (isAurora) spring(dampingRatio = 0.80f, stiffness = 460f)
        else spring(dampingRatio = 0.88f, stiffness = 520f)

    /** Smooth exit continuation when the user commits a predictive-back swipe. */
    fun predictiveCommitSpring(): SpringSpec<Float> =
        if (isAurora) spring(dampingRatio = 0.88f, stiffness = 390f)
        else spring(dampingRatio = 0.96f, stiffness = 420f)

    /** Smooth corner-radius envelope (0 -> maxDp -> 0) for mid-flight route transitions. */
    fun dynamicCornerRadiusDp(progress: Float, maxDp: Float = 28f): Float {
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0.002f || p >= 0.998f) return 0f
        return maxDp * sin(p * PI).toFloat()
    }

    fun <T> effectFast(): TweenSpec<T> =
        tween(durationMillis = EFFECT_FAST_MS, easing = StandardEasing)

    fun <T> effectStandard(): TweenSpec<T> =
        tween(durationMillis = EFFECT_STANDARD_MS, easing = StandardEasing)

    fun <T> effectExit(): TweenSpec<T> =
        tween(durationMillis = EFFECT_EXIT_MS, easing = StandardEasing)

    /** Decelerated predictive-back response curve (matches Android 15/16 system motion). */
    fun predictiveBackEase(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        return 1f - (1f - p) * (1f - p)
    }

    /** Routes that behave like modal overlays (lift vertically with subtle scale). */
    fun isModalRoute(route: AppRoute?): Boolean = when (route) {
        is AppRoute.NewSession,
        is AppRoute.NewSubSession,
        is AppRoute.NewRoutine,
        is AppRoute.Search,
        is AppRoute.AddComputer,
        is AppRoute.Pairing,
        is AppRoute.PhoneReport -> true
        else -> false
    }
}

/**
 * Tactile spring press-scale feedback built with [Modifier.Node] + [LayoutModifierNode].
 *
 * Keeps a persistent [Animatable] on the node and applies scaling in `placeWithLayer` (Draw phase),
 * achieving zero recomposition and zero subcomposition overhead on every touch/release.
 */
fun Modifier.kettuPressScale(
    interactionSource: InteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
): Modifier = this then PressScaleElement(
    interactionSource = interactionSource,
    enabled = enabled,
    pressedScale = pressedScale,
)

private data class PressScaleElement(
    val interactionSource: InteractionSource,
    val enabled: Boolean,
    val pressedScale: Float,
) : ModifierNodeElement<PressScaleNode>() {
    override fun create(): PressScaleNode = PressScaleNode(
        interactionSource = interactionSource,
        enabled = enabled,
        pressedScale = pressedScale,
    )

    override fun update(node: PressScaleNode) {
        node.update(interactionSource, enabled, pressedScale)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "kettuPressScale"
        properties["enabled"] = enabled
        properties["pressedScale"] = pressedScale
    }
}

private class PressScaleNode(
    private var interactionSource: InteractionSource,
    private var enabled: Boolean,
    private var pressedScale: Float,
) : Modifier.Node(), LayoutModifierNode {
    private val scaleAnim = Animatable(1f)
    private var collectJob: Job? = null
    private var animJob: Job? = null

    override fun onAttach() {
        restartCollection()
    }

    override fun onDetach() {
        collectJob?.cancel()
        collectJob = null
        animJob?.cancel()
        animJob = null
    }

    fun update(
        interactionSource: InteractionSource,
        enabled: Boolean,
        pressedScale: Float,
    ) {
        val sourceChanged = this.interactionSource != interactionSource
        val enabledChanged = this.enabled != enabled
        this.interactionSource = interactionSource
        this.enabled = enabled
        this.pressedScale = pressedScale
        if (sourceChanged || enabledChanged) {
            restartCollection()
        }
    }

    private fun restartCollection() {
        collectJob?.cancel()
        collectJob = null
        if (!isAttached) return
        if (!enabled) {
            animateScaleTo(1f)
            return
        }
        val source = interactionSource
        collectJob = coroutineScope.launch {
            var pressCount = 0
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        pressCount += 1
                        animateScaleTo(pressedScale)
                    }
                    is PressInteraction.Release,
                    is PressInteraction.Cancel -> {
                        pressCount = (pressCount - 1).coerceAtLeast(0)
                        if (pressCount == 0) {
                            animateScaleTo(1f)
                        }
                    }
                }
            }
        }
    }

    private fun animateScaleTo(target: Float) {
        if (!isAttached) return
        animJob?.cancel()
        animJob = coroutineScope.launch {
            scaleAnim.animateTo(target, KettuMotion.microSpringFloat())
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                val s = scaleAnim.value
                scaleX = s
                scaleY = s
            }
        }
    }
}
