package sh.kettu.android.ui.common

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Global motion priority lane managed by [KettuMotionScheduler].
 *
 * - [IDLE]: No user gesture or transition in flight; streaming runs at full cadence and idle
 *   pre-warming drains one lightweight slot per quiet window.
 * - [INTERACTIVE]: Active list scroll or rubber-band overscroll; pauses idle pre-warming and
 *   stretches streaming coalescing so 120 Hz touch tracking never competes with Markdown rebuilds.
 * - [CRITICAL]: Active route push/pop spring, container morph, predictive-back gesture, or tab
 *   rail glide; requests peak refresh rate, pauses all idle work, and defers non-essential patch
 *   flushes past the ~200 ms transition window.
 */
enum class MotionPriority {
    IDLE,
    INTERACTIVE,
    CRITICAL,
}

/**
 * Idempotent lease representing an active motion or gesture. Always release in `finally` or via
 * [KettuMotionScheduler.withMotion].
 */
fun interface MotionLease : AutoCloseable {
    override fun close()
}

/**
 * Frame-budget motion priority & idle-slice scheduler for Kettu Android.
 *
 * Coordinates three subsystems so 120 Hz animations stay lockstep with the display VSync:
 * 1. **Reference-counted priority lanes** ([MotionPriority.CRITICAL] / [MotionPriority.INTERACTIVE]):
 *    tracks overlapping route springs, predictive back, tab glides, scrolling, and overscroll with
 *    zero per-frame allocations and hints the display refresh-rate controller on entry.
 * 2. **Adaptive streaming coalescing** ([recommendedPatchCoalesceMs]): stretches high-frequency
 *    AI streaming patch flushes during active motion so Markdown/Timeline recomposition yields
 *    frame budget to 120 Hz transitions and scrolling without dropping any patches.
 * 3. **Idle frame-budget pre-warm queue** ([runInIdleSlice]): executes deferred screen/tab
 *    pre-warming strictly one slot at a time, only after continuous [MotionPriority.IDLE] quiet
 *    time AND a healthy VSync frame interval (<= [healthyFrameThresholdNs]).
 */
@Stable
class KettuMotionScheduler(
    private val quietWindowMs: Long = DEFAULT_QUIET_WINDOW_MS,
    private val slotGapMs: Long = DEFAULT_SLOT_GAP_MS,
    private val healthyFrameThresholdNs: Long = DEFAULT_HEALTHY_FRAME_THRESHOLD_NS,
    private val maxFrameWaitAttempts: Int = DEFAULT_MAX_FRAME_WAIT_ATTEMPTS,
    private val framePacingProbe: suspend () -> Long = ::measureNextComposeFrameDeltaNs,
) {
    private val criticalCount = AtomicInteger(0)
    private val interactiveCount = AtomicInteger(0)
    private val _priority = MutableStateFlow(MotionPriority.IDLE)

    /** Observable global motion priority for coroutine waiters and telemetry. */
    val priority: StateFlow<MotionPriority> = _priority.asStateFlow()

    /** Lock-free current priority read (safe from any thread or Draw/Layout phase). */
    val currentPriority: MotionPriority
        get() = _priority.value

    val isMotionActive: Boolean
        get() = currentPriority != MotionPriority.IDLE

    val isCritical: Boolean
        get() = currentPriority == MotionPriority.CRITICAL

    @Volatile
    private var boostCallback: (() -> Unit)? = null

    /** Serializes idle pre-warm slices so two screens NEVER pre-compose in the same frame. */
    private val idleSliceMutex = Mutex()

    @Volatile
    private var lastMotionEndedMs: Long = 0L

    /** Hooks [sh.kettu.android.system.DisplayFrameRateController.notifyMotionActive]. */
    fun bindBoostCallback(callback: (() -> Unit)?) {
        boostCallback = callback
    }

    /**
     * Acquires a reference-counted motion lease at [level]. Calling [MotionLease.close] more than
     * once is safe and ignored.
     */
    fun beginMotion(level: MotionPriority): MotionLease {
        if (level == MotionPriority.IDLE) return MotionLease {}
        when (level) {
            MotionPriority.CRITICAL -> criticalCount.incrementAndGet()
            MotionPriority.INTERACTIVE -> interactiveCount.incrementAndGet()
            MotionPriority.IDLE -> Unit
        }
        recomputePriority()
        boostCallback?.invoke()

        val released = AtomicBoolean(false)
        return MotionLease {
            if (!released.compareAndSet(false, true)) return@MotionLease
            when (level) {
                MotionPriority.CRITICAL -> criticalCount.updateAndGet { (it - 1).coerceAtLeast(0) }
                MotionPriority.INTERACTIVE -> interactiveCount.updateAndGet { (it - 1).coerceAtLeast(0) }
                MotionPriority.IDLE -> Unit
            }
            val next = recomputePriority()
            if (next == MotionPriority.IDLE) {
                lastMotionEndedMs = System.currentTimeMillis()
            }
        }
    }

    /** Runs [block] while holding a motion lease at [level], always releasing on completion/cancel. */
    suspend inline fun <T> withMotion(
        level: MotionPriority,
        block: () -> T,
    ): T {
        val lease = beginMotion(level)
        try {
            return block()
        } finally {
            lease.close()
        }
    }

    /**
     * Returns the adaptive patch coalescing window (ms) for streaming updates given [baseMs]:
     * - [MotionPriority.IDLE]: [baseMs] (default 16 ms = 60 fps streaming)
     * - [MotionPriority.INTERACTIVE]: at least 48 ms (keeps 120 Hz scroll/overscroll silky)
     * - [MotionPriority.CRITICAL]: at least 96 ms (yields frame budget during route/tab springs)
     */
    fun recommendedPatchCoalesceMs(baseMs: Long): Long {
        if (baseMs <= 0L) return baseMs
        return when (currentPriority) {
            MotionPriority.IDLE -> baseMs
            MotionPriority.INTERACTIVE -> maxOf(baseMs * 3L, INTERACTIVE_PATCH_COALESCE_MS)
            MotionPriority.CRITICAL -> maxOf(baseMs * 6L, CRITICAL_PATCH_COALESCE_MS)
        }
    }

    /** Suspends until no [MotionPriority.CRITICAL] or [MotionPriority.INTERACTIVE] work is active. */
    suspend fun awaitIdle() {
        if (currentPriority == MotionPriority.IDLE) return
        priority.first { it == MotionPriority.IDLE }
    }

    /**
     * Runs a single deferred pre-warm [work] block in a guaranteed-quiet frame slice:
     * 1. Delays by [initialDelayMs] so app cold-start frame 1 settles first.
     * 2. Serializes via [idleSliceMutex] so at most ONE pre-warm runs per quiet window.
     * 3. Waits for continuous [MotionPriority.IDLE] across [quietWindowMs] AND a healthy VSync
     *    frame interval (<= [healthyFrameThresholdNs]).
     * 4. Re-checks [MotionPriority.IDLE] immediately before invoking [work], then enforces
     *    [slotGapMs] cooldown before the next queued pre-warm slot may execute.
     */
    suspend fun runInIdleSlice(
        initialDelayMs: Long = 0L,
        work: suspend () -> Unit,
    ) {
        if (initialDelayMs > 0L) {
            delay(initialDelayMs)
        }
        idleSliceMutex.withLock {
            awaitQuietHealthyWindow()
            work()
            if (slotGapMs > 0L) {
                delay(slotGapMs)
            }
        }
    }

    /** Resets all active leases and priority state (intended for unit test isolation). */
    internal fun resetForTest() {
        criticalCount.set(0)
        interactiveCount.set(0)
        _priority.value = MotionPriority.IDLE
        lastMotionEndedMs = 0L
        boostCallback = null
    }

    private suspend fun awaitQuietHealthyWindow() {
        while (true) {
            awaitIdle()
            if (quietWindowMs > 0L) {
                delay(quietWindowMs)
            }
            if (currentPriority != MotionPriority.IDLE) continue

            // Probe VSync pacing: defer if the main thread just took a heavy frame (GC / I/O / layout).
            var attempts = 0
            var healthy = false
            while (attempts < maxFrameWaitAttempts) {
                if (currentPriority != MotionPriority.IDLE) break
                val deltaNs = try {
                    framePacingProbe()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    0L
                }
                if (deltaNs <= healthyFrameThresholdNs) {
                    healthy = true
                    break
                }
                attempts++
            }
            if (healthy && currentPriority == MotionPriority.IDLE) {
                return
            }
        }
    }

    private fun recomputePriority(): MotionPriority {
        val next = when {
            criticalCount.get() > 0 -> MotionPriority.CRITICAL
            interactiveCount.get() > 0 -> MotionPriority.INTERACTIVE
            else -> MotionPriority.IDLE
        }
        _priority.value = next
        return next
    }

    companion object {
        /** Global process-wide scheduler shared by UI motion hooks and streaming models. */
        val Global: KettuMotionScheduler = KettuMotionScheduler()

        internal const val DEFAULT_QUIET_WINDOW_MS: Long = 180L
        internal const val DEFAULT_SLOT_GAP_MS: Long = 220L
        /** 14 ms threshold allows normal 60/90/120 Hz frames while backing off on heavy GC/layout spikes. */
        internal const val DEFAULT_HEALTHY_FRAME_THRESHOLD_NS: Long = 14_000_000L
        internal const val DEFAULT_MAX_FRAME_WAIT_ATTEMPTS: Int = 4
        internal const val INTERACTIVE_PATCH_COALESCE_MS: Long = 48L
        internal const val CRITICAL_PATCH_COALESCE_MS: Long = 96L
    }
}

/** Measures the wall-clock duration between two consecutive Compose Choreographer VSync frames. */
private suspend fun measureNextComposeFrameDeltaNs(): Long {
    val first = withFrameNanos { it }
    val second = withFrameNanos { it }
    return (second - first).coerceAtLeast(0L)
}

/** Provides the active [KettuMotionScheduler] through Composition without subtree invalidations. */
val LocalMotionScheduler = staticCompositionLocalOf { KettuMotionScheduler.Global }
