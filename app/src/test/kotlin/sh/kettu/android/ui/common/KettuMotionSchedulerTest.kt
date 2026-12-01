package sh.kettu.android.ui.common

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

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
}
