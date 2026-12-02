package sh.kettu.android.ui.common

import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.atomic.AtomicLong

class KettuMotionSchedulerTest {

    @Test
    fun `reference-counted leases resolve CRITICAL over INTERACTIVE over IDLE and close idempotently`() {
        var boostCalls = 0
        val scheduler = KettuMotionScheduler(
            quietWindowMs = 0L,
            slotGapMs = 0L,
            framePacingProbe = { 8_000_000L },
        )
        scheduler.bindBoostCallback { boostCalls++ }

        assertEquals(MotionPriority.IDLE, scheduler.currentPriority)
        assertFalse(scheduler.isMotionActive)

        val interactiveLease = scheduler.beginMotion(MotionPriority.INTERACTIVE)
        assertEquals(MotionPriority.INTERACTIVE, scheduler.currentPriority)
        assertTrue(scheduler.isMotionActive)
        assertFalse(scheduler.isCritical)
        assertEquals(1, boostCalls)

        val criticalLeaseA = scheduler.beginMotion(MotionPriority.CRITICAL)
        val criticalLeaseB = scheduler.beginMotion(MotionPriority.CRITICAL)
        assertEquals(MotionPriority.CRITICAL, scheduler.currentPriority)
        assertTrue(scheduler.isCritical)
        assertEquals(3, boostCalls)

        // Closing one CRITICAL lease keeps CRITICAL active until both are closed.
        criticalLeaseA.close()
        criticalLeaseA.close() // idempotent second close must NOT decrement twice
        assertEquals(MotionPriority.CRITICAL, scheduler.currentPriority)

        criticalLeaseB.close()
        assertEquals(MotionPriority.INTERACTIVE, scheduler.currentPriority)

        interactiveLease.close()
        interactiveLease.close()
        assertEquals(MotionPriority.IDLE, scheduler.currentPriority)
        assertFalse(scheduler.isMotionActive)
    }

    @Test
    fun `recommendedPatchCoalesceMs stretches streaming window during interactive and critical motion`() {
        val scheduler = KettuMotionScheduler(
            quietWindowMs = 0L,
            slotGapMs = 0L,
            framePacingProbe = { 8_000_000L },
        )

        assertEquals(0L, scheduler.recommendedPatchCoalesceMs(0L))
        assertEquals(16L, scheduler.recommendedPatchCoalesceMs(16L))

        val interactive = scheduler.beginMotion(MotionPriority.INTERACTIVE)
        assertEquals(48L, scheduler.recommendedPatchCoalesceMs(16L))
        interactive.close()

        val critical = scheduler.beginMotion(MotionPriority.CRITICAL)
        assertEquals(96L, scheduler.recommendedPatchCoalesceMs(16L))
        critical.close()

        assertEquals(16L, scheduler.recommendedPatchCoalesceMs(16L))
    }

    @Test
    fun `runInIdleSlice pauses while motion is active and serializes queued slots`() = runBlocking {
        val scheduler = KettuMotionScheduler(
            quietWindowMs = 20L,
            slotGapMs = 10L,
            framePacingProbe = { 8_000_000L },
        )

        val log = mutableListOf<String>()
        val lease = scheduler.beginMotion(MotionPriority.CRITICAL)

        val job1 = launch {
            scheduler.runInIdleSlice(initialDelayMs = 0L) {
                log.add("slot1")
            }
        }
        val job2 = launch {
            scheduler.runInIdleSlice(initialDelayMs = 5L) {
                log.add("slot2")
            }
        }

        // While CRITICAL lease is held, neither idle slot should execute.
        delay(60L)
        assertTrue(log.isEmpty())

        lease.close()
        job1.join()
        job2.join()

        assertEquals(listOf("slot1", "slot2"), log)
    }

    @Test
    fun `runInIdleSlice defers when frames are slow until a healthy VSync arrives`() = runBlocking {
        val probes = ArrayDeque(listOf(28_000_000L, 22_000_000L, 8_300_000L))
        var probeCount = 0
        val scheduler = KettuMotionScheduler(
            quietWindowMs = 0L,
            slotGapMs = 0L,
            healthyFrameThresholdNs = 14_000_000L,
            maxFrameWaitAttempts = 5,
            framePacingProbe = {
                probeCount++
                probes.removeFirstOrNull() ?: 8_000_000L
            },
        )

        var executed = false
        val deferred = async {
            scheduler.runInIdleSlice {
                executed = true
            }
        }
        deferred.await()

        assertTrue(executed)
        assertEquals(3, probeCount)
    }

    @Test
    fun `withMotion always releases lease when block throws`() = runBlocking {
        val scheduler = KettuMotionScheduler(
            quietWindowMs = 0L,
            slotGapMs = 0L,
            framePacingProbe = { 8_000_000L },
        )

        var caught = false
        try {
            scheduler.withMotion(MotionPriority.CRITICAL) {
                assertEquals(MotionPriority.CRITICAL, scheduler.currentPriority)
                error("boom")
            }
        } catch (_: IllegalStateException) {
            caught = true
        }

        assertTrue(caught)
        assertEquals(MotionPriority.IDLE, scheduler.currentPriority)
    }

    @Test
    fun `MotionTrackedSpringSpec and MotionTrackedTweenSpec automatically bind animations to scheduler`() {
        val fakeClock = AtomicLong(1_000_000_000L)
        var boostCalls = 0
        val scheduler = KettuMotionScheduler(
            quietWindowMs = 0L,
            slotGapMs = 0L,
            framePacingProbe = { 8_000_000L },
            nanoClock = { fakeClock.get() },
        )
        scheduler.bindBoostCallback { boostCalls++ }

        val springSpec = MotionTrackedSpringSpec(
            delegate = spring<Float>(dampingRatio = 0.85f, stiffness = 420f),
            priority = MotionPriority.CRITICAL,
            scheduler = scheduler,
        )
        assertEquals(0.85f, springSpec.dampingRatio)
        assertEquals(420f, springSpec.stiffness)
        assertEquals(MotionPriority.IDLE, scheduler.currentPriority)

        // Vectorizing and evaluating an actual transition pulses the scheduler automatically.
        val vectorized = springSpec.vectorize(Float.VectorConverter)
        val durationNs = vectorized.getDurationNanos(
            initialValue = AnimationVector1D(0f),
            targetValue = AnimationVector1D(1f),
            initialVelocity = AnimationVector1D(0f),
        )
        assertTrue(durationNs > 0L)
        assertEquals(MotionPriority.CRITICAL, scheduler.currentPriority)
        assertEquals(1, boostCalls)
        assertEquals(1L, scheduler.telemetrySnapshot().autoTrackedAnimationPulses)

        // Advancing clock past the animation's duration drops cleanly back to IDLE.
        fakeClock.addAndGet(durationNs + 10_000_000L)
        assertEquals(MotionPriority.IDLE, scheduler.currentPriority)

        // Tween spec also binds automatically on INTERACTIVE lane and throttles boosts within 40 ms.
        val tweenSpec = MotionTrackedTweenSpec(
            delegate = tween<Float>(durationMillis = 150),
            priority = MotionPriority.INTERACTIVE,
            scheduler = scheduler,
        )
        val tweenVec = tweenSpec.vectorize(Float.VectorConverter)
        tweenVec.getValueFromNanos(
            playTimeNanos = 0L,
            initialValue = AnimationVector1D(0f),
            targetValue = AnimationVector1D(1f),
            initialVelocity = AnimationVector1D(0f),
        )
        assertEquals(MotionPriority.INTERACTIVE, scheduler.currentPriority)
        assertEquals(2, boostCalls)
    }

    @Test
    fun `frame-time telemetry classifies load pressure and adapts coalescing and quiet windows`() {
        val scheduler = KettuMotionScheduler(
            quietWindowMs = 100L,
            slotGapMs = 0L,
            framePacingProbe = { 8_000_000L },
        )
        val budget120Hz = 8_333_333L

        assertEquals(MotionLoadLevel.SMOOTH, scheduler.currentLoadLevel)
        assertEquals(16L, scheduler.recommendedPatchCoalesceMs(16L))
        assertEquals(100L, scheduler.effectiveQuietWindowMs())
        assertFalse(scheduler.shouldDeferNonEssentialWork)

        // Single slow frame moves load to BUSY.
        scheduler.recordFrameDurationNs(13_500_000L, budget120Hz)
        assertEquals(MotionLoadLevel.BUSY, scheduler.currentLoadLevel)
        assertEquals(32L, scheduler.recommendedPatchCoalesceMs(16L))
        assertEquals(200L, scheduler.effectiveQuietWindowMs())

        // Three consecutive jank frames escalate load to CONGESTED.
        scheduler.recordFrameDurationNs(18_000_000L, budget120Hz)
        scheduler.recordFrameDurationNs(19_000_000L, budget120Hz)
        assertEquals(MotionLoadLevel.CONGESTED, scheduler.currentLoadLevel)
        assertTrue(scheduler.shouldDeferNonEssentialWork)
        assertEquals(64L, scheduler.recommendedPatchCoalesceMs(16L))
        assertEquals(300L, scheduler.effectiveQuietWindowMs())

        val criticalLease = scheduler.beginMotion(MotionPriority.CRITICAL)
        assertEquals(128L, scheduler.recommendedPatchCoalesceMs(16L))
        criticalLease.close()

        // Sustained healthy frames smoothly recover back to SMOOTH.
        repeat(20) {
            scheduler.recordFrameDurationNs(5_000_000L, budget120Hz)
        }
        assertEquals(MotionLoadLevel.SMOOTH, scheduler.currentLoadLevel)
        assertFalse(scheduler.shouldDeferNonEssentialWork)
        assertEquals(16L, scheduler.recommendedPatchCoalesceMs(16L))
    }

    @Test
    fun `thread lanes dispatch onto named priority pools and defer background work during critical motion`() = runBlocking {
        val scheduler = KettuMotionScheduler(
            quietWindowMs = 0L,
            slotGapMs = 0L,
            framePacingProbe = { 8_000_000L },
        )

        val computeThreadName = scheduler.runOnLane(MotionThreadLane.COMPUTE_FAST) {
            Thread.currentThread().name
        }
        assertTrue(computeThreadName.startsWith("kettu-motion-compute-"), "Got $computeThreadName")

        // Background lane yields while CRITICAL motion is active, then runs on kettu-motion-bg-*.
        val lease = scheduler.beginMotion(MotionPriority.CRITICAL)
        var bgRan = false
        val bgDeferred = async {
            scheduler.runOnLane(MotionThreadLane.BACKGROUND_DEFERRED) {
                bgRan = true
                Thread.currentThread().name
            }
        }
        delay(45L)
        assertFalse(bgRan, "BACKGROUND_DEFERRED work must yield during CRITICAL motion")

        lease.close()
        val bgThreadName = bgDeferred.await()
        assertTrue(bgRan)
        assertTrue(bgThreadName.startsWith("kettu-motion-bg-"), "Got $bgThreadName")
    }
}
