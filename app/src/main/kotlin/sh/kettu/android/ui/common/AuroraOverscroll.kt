package sh.kettu.android.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/**
 * Pure physics helpers for ColorOS/Aurora-style rubber-band overscroll.
 * Kept framework-free so edge bounds, symmetry, and fling impact are unit-tested on JVM.
 */
object AuroraOverscrollPhysics {
    const val DEFAULT_MAX_PULL_DP: Float = 132f
    const val DEFAULT_RESISTANCE: Float = 0.56f
    const val MIN_FLING_IMPACT_VELOCITY_PX: Float = 260f

    /**
     * Hyperbolic rubber-band displacement matching ColorOS / iOS springy edge physics:
     * near-linear response for tiny pulls, asymptotically capped below [maxPullPx].
     */
    fun rubberBand(
        rawPullPx: Float,
        maxPullPx: Float,
        resistance: Float = DEFAULT_RESISTANCE,
    ): Float {
        if (rawPullPx == 0f || maxPullPx <= 0f || resistance <= 0f) return 0f
        val distance = abs(rawPullPx)
        val damped = maxPullPx * (1f - 1f / (1f + (distance * resistance) / maxPullPx))
        return sign(rawPullPx) * damped
    }

    /**
     * Inverse of [rubberBand] so dragging back toward rest unwinds 1:1 without any dead zone.
     */
    fun inverseRubberBand(
        visualOffsetPx: Float,
        maxPullPx: Float,
        resistance: Float = DEFAULT_RESISTANCE,
    ): Float {
        if (visualOffsetPx == 0f || maxPullPx <= 0f || resistance <= 0f) return 0f
        val clamped = abs(visualOffsetPx).coerceAtMost(maxPullPx * 0.99f)
        val ratio = clamped / maxPullPx
        val raw = (maxPullPx / resistance) * (ratio / (1f - ratio))
        return sign(visualOffsetPx) * raw
    }

    /**
     * Converts residual edge-impact fling velocity (px/s) into a subtle rubber-band bump.
     */
    fun flingImpactOffset(
        remainingVelocityPxPerSec: Float,
        maxPullPx: Float,
    ): Float {
        if (abs(remainingVelocityPxPerSec) < MIN_FLING_IMPACT_VELOCITY_PX || maxPullPx <= 0f) {
            return 0f
        }
        val rawImpulse = remainingVelocityPxPerSec * 0.022f
        return rubberBand(rawImpulse, maxPullPx * 0.42f, resistance = 0.72f)
    }
}

/**
 * Compose 1.8 [OverscrollFactory] that replaces Android's Stretch effect with ColorOS-style
 * Draw-phase rubber-band displacement and springy fling edge rebound.
 */
class AuroraOverscrollFactory(
    private val scope: CoroutineScope,
    private val density: Density,
) : OverscrollFactory {
    private val maxPullPx: Float = with(density) { AuroraOverscrollPhysics.DEFAULT_MAX_PULL_DP.dp.toPx() }

    override fun createOverscrollEffect(): OverscrollEffect =
        AuroraBouncyOverscrollEffect(scope = scope, maxPullPx = maxPullPx)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AuroraOverscrollFactory) return false
        return scope === other.scope && maxPullPx == other.maxPullPx
    }

    override fun hashCode(): Int = 31 * scope.hashCode() + maxPullPx.hashCode()
}

/**
 * Draw-phase rubber-band [OverscrollEffect].
 *
 * Applies [translationX] / [translationY] inside [LayoutModifierNode.measure]'s `placeWithLayer`
 * block so overscroll drags and spring rebounds incur zero recomposition and zero child relayout.
 */
private class AuroraBouncyOverscrollEffect(
    private val scope: CoroutineScope,
    private val maxPullPx: Float,
) : OverscrollEffect {
    private val offsetX = Animatable(0f)
    private val offsetY = Animatable(0f)

    private var rawPullX: Float = 0f
    private var rawPullY: Float = 0f
    private var settleJobX: Job? = null
    private var settleJobY: Job? = null

    override val isInProgress: Boolean
        get() = abs(offsetX.value) > 0.5f || abs(offsetY.value) > 0.5f ||
            offsetX.isRunning || offsetY.isRunning

    override val node: DelegatableNode = object : Modifier.Node(), LayoutModifierNode {
        override fun MeasureScope.measure(
            measurable: Measurable,
            constraints: Constraints,
        ): MeasureResult {
            val placeable = measurable.measure(constraints)
            return layout(placeable.width, placeable.height) {
                placeable.placeWithLayer(0, 0) {
                    val tx = offsetX.value
                    val ty = offsetY.value
                    if (abs(tx) > 0.1f) translationX = tx
                    if (abs(ty) > 0.1f) translationY = ty
                }
            }
        }
    }

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset,
    ): Offset {
        // 1. Unwind existing overscroll first when the user pulls back toward rest.
        var consumedPreX = 0f
        var consumedPreY = 0f

        if (source == NestedScrollSource.UserInput) {
            if (delta.x != 0f && abs(offsetX.value) > 0.25f && sign(delta.x) != sign(offsetX.value)) {
                settleJobX?.cancel()
                val currentRaw = AuroraOverscrollPhysics.inverseRubberBand(offsetX.value, maxPullPx)
                val nextRaw = currentRaw + delta.x
                if (sign(nextRaw) != sign(currentRaw) || abs(nextRaw) < 0.5f) {
                    consumedPreX = -currentRaw
                    rawPullX = 0f
                    snapAxis(offsetX, 0f)
                } else {
                    consumedPreX = delta.x
                    rawPullX = nextRaw
                    snapAxis(offsetX, AuroraOverscrollPhysics.rubberBand(nextRaw, maxPullPx))
                }
            }
            if (delta.y != 0f && abs(offsetY.value) > 0.25f && sign(delta.y) != sign(offsetY.value)) {
                settleJobY?.cancel()
                val currentRaw = AuroraOverscrollPhysics.inverseRubberBand(offsetY.value, maxPullPx)
                val nextRaw = currentRaw + delta.y
                if (sign(nextRaw) != sign(currentRaw) || abs(nextRaw) < 0.5f) {
                    consumedPreY = -currentRaw
                    rawPullY = 0f
                    snapAxis(offsetY, 0f)
                } else {
                    consumedPreY = delta.y
                    rawPullY = nextRaw
                    snapAxis(offsetY, AuroraOverscrollPhysics.rubberBand(nextRaw, maxPullPx))
                }
            }
        }

        val preConsumed = Offset(consumedPreX, consumedPreY)
        val remainingForScroll = delta - preConsumed
        val consumedByScroll = performScroll(remainingForScroll)
        val leftover = remainingForScroll - consumedByScroll

        // 2. Accumulate unconsumed user drag into rubber-band displacement.
        var consumedPostX = 0f
        var consumedPostY = 0f
        if (source == NestedScrollSource.UserInput) {
            if (abs(leftover.x) > 0.05f) {
                settleJobX?.cancel()
                if (rawPullX == 0f && abs(offsetX.value) > 0.25f) {
                    rawPullX = AuroraOverscrollPhysics.inverseRubberBand(offsetX.value, maxPullPx)
                }
                rawPullX += leftover.x
                consumedPostX = leftover.x
                snapAxis(offsetX, AuroraOverscrollPhysics.rubberBand(rawPullX, maxPullPx))
            }
            if (abs(leftover.y) > 0.05f) {
                settleJobY?.cancel()
                if (rawPullY == 0f && abs(offsetY.value) > 0.25f) {
                    rawPullY = AuroraOverscrollPhysics.inverseRubberBand(offsetY.value, maxPullPx)
                }
                rawPullY += leftover.y
                consumedPostY = leftover.y
                snapAxis(offsetY, AuroraOverscrollPhysics.rubberBand(rawPullY, maxPullPx))
            }
        }

        return preConsumed + consumedByScroll + Offset(consumedPostX, consumedPostY)
    }

    override suspend fun applyToFling(
        velocity: Velocity,
        performFling: suspend (Velocity) -> Velocity,
    ) {
        val hadOverscrollX = abs(offsetX.value) > 0.5f
        val hadOverscrollY = abs(offsetY.value) > 0.5f

        if (hadOverscrollX || hadOverscrollY) {
            rawPullX = 0f
            rawPullY = 0f
            // Pass through zero velocity on already-overscrolled axes while springing back smoothly.
            val forwarded = Velocity(
                x = if (hadOverscrollX) 0f else velocity.x,
                y = if (hadOverscrollY) 0f else velocity.y,
            )
            if (hadOverscrollX) springBackX(initialVelocity = velocity.x * 0.25f)
            if (hadOverscrollY) springBackY(initialVelocity = velocity.y * 0.25f)
            if (forwarded != Velocity.Zero) {
                performFling(forwarded)
            }
            return
        }

        val consumed = performFling(velocity)
        val leftover = velocity - consumed
        val bumpX = AuroraOverscrollPhysics.flingImpactOffset(leftover.x, maxPullPx)
        val bumpY = AuroraOverscrollPhysics.flingImpactOffset(leftover.y, maxPullPx)
        if (abs(bumpX) > 1f) {
            triggerFlingBounceX(bumpX)
        }
        if (abs(bumpY) > 1f) {
            triggerFlingBounceY(bumpY)
        }
    }

    private fun snapAxis(anim: Animatable<Float, *>, value: Float) {
        scope.launch {
            anim.snapTo(value)
        }
    }

    private fun springBackX(initialVelocity: Float = 0f) {
        settleJobX?.cancel()
        settleJobX = scope.launch {
            offsetX.animateTo(
                targetValue = 0f,
                animationSpec = KettuMotion.overscrollSpringFloat(),
                initialVelocity = initialVelocity,
            )
        }
    }

    private fun springBackY(initialVelocity: Float = 0f) {
        settleJobY?.cancel()
        settleJobY = scope.launch {
            offsetY.animateTo(
                targetValue = 0f,
                animationSpec = KettuMotion.overscrollSpringFloat(),
                initialVelocity = initialVelocity,
            )
        }
    }

    private fun triggerFlingBounceX(peakPx: Float) {
        settleJobX?.cancel()
        settleJobX = scope.launch {
            offsetX.animateTo(
                targetValue = peakPx,
                animationSpec = KettuMotion.overscrollImpactSpringFloat(),
            )
            offsetX.animateTo(
                targetValue = 0f,
                animationSpec = KettuMotion.overscrollSpringFloat(),
            )
        }
    }

    private fun triggerFlingBounceY(peakPx: Float) {
        settleJobY?.cancel()
        settleJobY = scope.launch {
            offsetY.animateTo(
                targetValue = peakPx,
                animationSpec = KettuMotion.overscrollImpactSpringFloat(),
            )
            offsetY.animateTo(
                targetValue = 0f,
                animationSpec = KettuMotion.overscrollSpringFloat(),
            )
        }
    }
}
