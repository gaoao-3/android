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

/** Shared bounds spring matching Kettu's critically-damped fluid page physics. */
@OptIn(ExperimentalSharedTransitionApi::class)
val KettuSharedBoundsTransform = BoundsTransform { _, _ ->
    spring<Rect>(dampingRatio = 0.92f, stiffness = 420f)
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
    /** Emphatic decelerate curve matching Material 3 / fluid sheet settle. */
    val StandardEasing = FastOutSlowInEasing
    val DecelerateEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val AccelerateEasing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

    /** Pre-allocated shapes reused inside Draw-phase predictive back layers (zero per-frame alloc). */
    val PredictiveBackCardShape = RoundedCornerShape(28.dp)
    val PredictiveTabBackShape = RoundedCornerShape(20.dp)

    const val EFFECT_FAST_MS: Int = 140
    const val EFFECT_STANDARD_MS: Int = 180
    const val EFFECT_EXIT_MS: Int = 150

    /** Critically-damped fluid page push spring (zero overshoot, silky deceleration across 60–144 Hz). */
    fun pagePushSpringFloat(): SpringSpec<Float> =
        spring(dampingRatio = 0.96f, stiffness = 360f)

    fun pagePushSpringIntOffset(): SpringSpec<IntOffset> =
        spring(dampingRatio = 0.96f, stiffness = 360f)

    /** Slightly brisker critically-damped pop spring so returning feels immediate yet unhurried. */
    fun pagePopSpringFloat(): SpringSpec<Float> =
        spring(dampingRatio = 0.98f, stiffness = 410f)

    fun pagePopSpringIntOffset(): SpringSpec<IntOffset> =
        spring(dampingRatio = 0.98f, stiffness = 410f)

    /** Airy directional glide for bottom-dock primary tab switches. */
    fun tabSpringFloat(): SpringSpec<Float> =
        spring(dampingRatio = 0.94f, stiffness = 420f)

    fun tabSpringIntOffset(): SpringSpec<IntOffset> =
        spring(dampingRatio = 0.94f, stiffness = 420f)

    fun spatialSpringFloat(): SpringSpec<Float> =
        spring(dampingRatio = 0.90f, stiffness = 460f)

    fun spatialSpringIntOffset(): SpringSpec<IntOffset> =
        spring(dampingRatio = 0.90f, stiffness = 460f)

    fun spatialSpringIntSize(): SpringSpec<IntSize> =
        spring(dampingRatio = 0.90f, stiffness = 460f)

    fun expandEnter(): EnterTransition =
        expandVertically(animationSpec = spatialSpringIntSize()) + fadeIn(effectStandard())

    fun shrinkExit(): ExitTransition =
        shrinkVertically(animationSpec = tween(190, easing = StandardEasing)) + fadeOut(effectExit())

    fun floatingPillEnter(): EnterTransition =
        slideInVertically(animationSpec = spatialSpringIntOffset()) { it / 2 } +
            scaleIn(animationSpec = snappySpringFloat(), initialScale = 0.88f) +
            fadeIn(effectFast())

    fun floatingPillExit(): ExitTransition =
        slideOutVertically(animationSpec = tween(170, easing = StandardEasing)) { it / 2 } +
            scaleOut(animationSpec = tween(150, easing = StandardEasing), targetScale = 0.88f) +
            fadeOut(effectExit())

    fun snappySpringFloat(): SpringSpec<Float> =
        spring(dampingRatio = 0.85f, stiffness = 560f)

    fun microSpringFloat(): SpringSpec<Float> =
        spring(dampingRatio = 0.76f, stiffness = 620f)

    /** Smooth spring-back when the user cancels a predictive-back swipe. */
    fun predictiveCancelSpring(): SpringSpec<Float> =
        spring(dampingRatio = 0.88f, stiffness = 520f)

    /** Smooth exit continuation when the user commits a predictive-back swipe. */
    fun predictiveCommitSpring(): SpringSpec<Float> =
        spring(dampingRatio = 0.96f, stiffness = 420f)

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
