package sh.kettu.android.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.runtime.mutableFloatStateOf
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
    private val scheduler: KettuMotionScheduler = KettuMotionScheduler.Global,
) : OverscrollFactory {
    private val maxPullPx: Float = with(density) { AuroraOverscrollPhysics.DEFAULT_MAX_PULL_DP.dp.toPx() }

    override fun createOverscrollEffect(): OverscrollEffect =
        AuroraBouncyOverscrollEffect(scope = scope, maxPullPx = maxPullPx, scheduler = scheduler)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AuroraOverscrollFactory) return false
        return scope === other.scope && maxPullPx == other.maxPullPx && scheduler === other.scheduler
    }

    override fun hashCode(): Int {
        var result = scope.hashCode()
        result = 31 * result + maxPullPx.hashCode()
        result = 31 * result + scheduler.hashCode()
        return result
    }
}

/**
 * Zero-allocation-per-drag Draw-phase rubber-band [OverscrollEffect].
 *
 * Drag updates write synchronously to primitive [mutableFloatStateOf] holders read strictly inside
 * [LayoutModifierNode.measure]'s `placeWithLayer` (Draw phase), eliminating per-touch coroutine
 * launches and avoiding composition or layout passes during 120 Hz overscroll drags.
 */
private class AuroraBouncyOverscrollEffect(
    private val scope: CoroutineScope,
    private val maxPullPx: Float,
    private val scheduler: KettuMotionScheduler,
) : OverscrollEffect {
    private val drawOffsetX = mutableFloatStateOf(0f)
    private val drawOffsetY = mutableFloatStateOf(0f)
    private val animX = Animatable(0f)
    private val animY = Animatable(0f)

    private var rawPullX: Float = 0f
    private var rawPullY: Float = 0f
    private var settleJobX: Job? = null
    private var settleJobY: Job? = null
    private var dragLease: MotionLease? = null

    private fun syncDragLease() {
        val pulled = abs(drawOffsetX.floatValue) > 0.5f || abs(drawOffsetY.floatValue) > 0.5f
        if (pulled && dragLease == null) {
            dragLease = scheduler.beginMotion(MotionPriority.INTERACTIVE)
        } else if (!pulled && dragLease != null) {
            dragLease?.close()
            dragLease = null
        }
    }

    override val isInProgress: Boolean
        get() = abs(drawOffsetX.floatValue) > 0.5f || abs(drawOffsetY.floatValue) > 0.5f ||
            settleJobX?.isActive == true || settleJobY?.isActive == true

    override val node: DelegatableNode = object : Modifier.Node(), LayoutModifierNode {
        override fun MeasureScope.measure(
            measurable: Measurable,
            constraints: Constraints,
        ): MeasureResult {
            val placeable = measurable.measure(constraints)
            return layout(placeable.width, placeable.height) {
                placeable.placeWithLayer(0, 0) {
                    val tx = drawOffsetX.floatValue
                    val ty = drawOffsetY.floatValue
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
        var consumedPreX = 0f
        var consumedPreY = 0f

        if (source == NestedScrollSource.UserInput) {
            val curX = drawOffsetX.floatValue
            if (delta.x != 0f && abs(curX) > 0.25f && sign(delta.x) != sign(curX)) {
                settleJobX?.cancel()
                val currentRaw = AuroraOverscrollPhysics.inverseRubberBand(curX, maxPullPx)
                val nextRaw = currentRaw + delta.x
                if (sign(nextRaw) != sign(currentRaw) || abs(nextRaw) < 0.5f) {
                    consumedPreX = -currentRaw
                    rawPullX = 0f
                    drawOffsetX.floatValue = 0f
                } else {
                    consumedPreX = delta.x
                    rawPullX = nextRaw
                    drawOffsetX.floatValue = AuroraOverscrollPhysics.rubberBand(nextRaw, maxPullPx)
                }
            }
            val curY = drawOffsetY.floatValue
            if (delta.y != 0f && abs(curY) > 0.25f && sign(delta.y) != sign(curY)) {
                settleJobY?.cancel()
                val currentRaw = AuroraOverscrollPhysics.inverseRubberBand(curY, maxPullPx)
                val nextRaw = currentRaw + delta.y
                if (sign(nextRaw) != sign(currentRaw) || abs(nextRaw) < 0.5f) {
                    consumedPreY = -currentRaw
                    rawPullY = 0f
                    drawOffsetY.floatValue = 0f
                } else {
                    consumedPreY = delta.y
                    rawPullY = nextRaw
                    drawOffsetY.floatValue = AuroraOverscrollPhysics.rubberBand(nextRaw, maxPullPx)
                }
            }
        }

        val preConsumed = Offset(consumedPreX, consumedPreY)
        val remainingForScroll = delta - preConsumed
        val consumedByScroll = performScroll(remainingForScroll)
        val leftover = remainingForScroll - consumedByScroll

        var consumedPostX = 0f
        var consumedPostY = 0f
        if (source == NestedScrollSource.UserInput) {
            if (abs(leftover.x) > 0.05f) {
                settleJobX?.cancel()
                if (rawPullX == 0f && abs(drawOffsetX.floatValue) > 0.25f) {
                    rawPullX = AuroraOverscrollPhysics.inverseRubberBand(drawOffsetX.floatValue, maxPullPx)
                }
                rawPullX += leftover.x
                consumedPostX = leftover.x
                drawOffsetX.floatValue = AuroraOverscrollPhysics.rubberBand(rawPullX, maxPullPx)
            }
            if (abs(leftover.y) > 0.05f) {
                settleJobY?.cancel()
                if (rawPullY == 0f && abs(drawOffsetY.floatValue) > 0.25f) {
                    rawPullY = AuroraOverscrollPhysics.inverseRubberBand(drawOffsetY.floatValue, maxPullPx)
                }
                rawPullY += leftover.y
                consumedPostY = leftover.y
                drawOffsetY.floatValue = AuroraOverscrollPhysics.rubberBand(rawPullY, maxPullPx)
            }
            syncDragLease()
        }

        return preConsumed + consumedByScroll + Offset(consumedPostX, consumedPostY)
    }

    override suspend fun applyToFling(
        velocity: Velocity,
        performFling: suspend (Velocity) -> Velocity,
    ) {
        val curX = drawOffsetX.floatValue
        val curY = drawOffsetY.floatValue
        val hadOverscrollX = abs(curX) > 0.5f
        val hadOverscrollY = abs(curY) > 0.5f

        if (hadOverscrollX || hadOverscrollY) {
            rawPullX = 0f
            rawPullY = 0f
            val forwarded = Velocity(
                x = if (hadOverscrollX) 0f else velocity.x,
                y = if (hadOverscrollY) 0f else velocity.y,
            )
            if (hadOverscrollX) springBackX(from = curX, initialVelocity = velocity.x * 0.25f)
            if (hadOverscrollY) springBackY(from = curY, initialVelocity = velocity.y * 0.25f)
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

    private fun springBackX(from: Float, initialVelocity: Float = 0f) {
        settleJobX?.cancel()
        settleJobX = scope.launch {
            scheduler.withMotion(MotionPriority.INTERACTIVE) {
                try {
                    animX.snapTo(from)
                    animX.animateTo(
                        targetValue = 0f,
                        animationSpec = KettuMotion.overscrollSpringFloat(),
                        initialVelocity = initialVelocity,
                    ) {
                        drawOffsetX.floatValue = value
                    }
                    drawOffsetX.floatValue = 0f
                } finally {
                    syncDragLease()
                }
            }
        }
    }

    private fun springBackY(from: Float, initialVelocity: Float = 0f) {
        settleJobY?.cancel()
        settleJobY = scope.launch {
            scheduler.withMotion(MotionPriority.INTERACTIVE) {
                try {
                    animY.snapTo(from)
                    animY.animateTo(
                        targetValue = 0f,
                        animationSpec = KettuMotion.overscrollSpringFloat(),
                        initialVelocity = initialVelocity,
                    ) {
                        drawOffsetY.floatValue = value
                    }
                    drawOffsetY.floatValue = 0f
                } finally {
                    syncDragLease()
                }
            }
        }
    }

    private fun triggerFlingBounceX(peakPx: Float) {
        settleJobX?.cancel()
        settleJobX = scope.launch {
            scheduler.withMotion(MotionPriority.INTERACTIVE) {
                try {
                    animX.snapTo(drawOffsetX.floatValue)
                    animX.animateTo(
                        targetValue = peakPx,
                        animationSpec = KettuMotion.overscrollImpactSpringFloat(),
                    ) {
                        drawOffsetX.floatValue = value
                    }
                    animX.animateTo(
                        targetValue = 0f,
                        animationSpec = KettuMotion.overscrollSpringFloat(),
                    ) {
                        drawOffsetX.floatValue = value
                    }
                    drawOffsetX.floatValue = 0f
                } finally {
                    syncDragLease()
                }
            }
        }
    }

    private fun triggerFlingBounceY(peakPx: Float) {
        settleJobY?.cancel()
        settleJobY = scope.launch {
            scheduler.withMotion(MotionPriority.INTERACTIVE) {
                try {
                    animY.snapTo(drawOffsetY.floatValue)
                    animY.animateTo(
                        targetValue = peakPx,
                        animationSpec = KettuMotion.overscrollImpactSpringFloat(),
                    ) {
                        drawOffsetY.floatValue = value
                    }
                    animY.animateTo(
                        targetValue = 0f,
                        animationSpec = KettuMotion.overscrollSpringFloat(),
                    ) {
                        drawOffsetY.floatValue = value
                    }
                    drawOffsetY.floatValue = 0f
                } finally {
                    syncDragLease()
                }
            }
        }
    }
}
