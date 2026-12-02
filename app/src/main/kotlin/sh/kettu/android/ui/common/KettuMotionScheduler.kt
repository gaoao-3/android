package sh.kettu.android.ui.common

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Global motion priority lane managed by [KettuMotionScheduler].
 *
 * - [IDLE]: No user gesture or transition in flight; streaming runs at full cadence and idle
 *   pre-warming drains one lightweight slot per quiet window.
 * - [INTERACTIVE]: Active list scroll, overscroll, or micro/spatial UI animation; pauses idle
 *   pre-warming and stretches streaming coalescing so 120 Hz motion never competes with heavy
 *   Markdown/Timeline rebuilds.
 * - [CRITICAL]: Active route push/pop spring, container morph, predictive-back gesture, or tab
 *   rail glide; requests peak refresh rate, pauses all idle/deferred background work, and defers
 *   non-essential patch flushes past the ~200 ms transition window.
 */
enum class MotionPriority {
    IDLE,
    INTERACTIVE,
    CRITICAL,
}

/**
 * Live frame-budget load classification inferred from real UI+RenderThread frame durations
 * (`Window.OnFrameMetricsAvailableListener` on Android, or injected probes in unit tests).
 */
enum class MotionLoadLevel {
    /** Frame times stay comfortably inside the active VSync budget. */
    SMOOTH,
    /** Moderate frame pressure (1–2 slow frames or elevated EWMA); stretch coalescing & quiet windows. */
    BUSY,
    /** Sustained jank streak or severe frame overruns; aggressively defer background & streaming churn. */
    CONGESTED,
}

/**
 * Thread execution lanes managed by [KettuMotionScheduler] so CPU/IO work is isolated by urgency
 * and OS thread priority instead of competing blindly with the UI Thread & RenderThread.
 *
 * - [UI_CRITICAL]: Main / immediate UI lane for VSync-locked animation & gesture updates.
 * - [COMPUTE_FAST]: Dedicated bounded high-priority compute pool for latency-sensitive UI prep
 *   (e.g. active session snapshot decode, search/filter passes).
 * - [BACKGROUND_DEFERRED]: Dedicated bounded low-priority background pool (`THREAD_PRIORITY_BACKGROUND`)
 *   that automatically yields while [MotionPriority.CRITICAL] motion or [MotionLoadLevel.CONGESTED]
 *   load is active.
 * - [IO_BOUND]: Dedicated disk/network I/O lane with optional critical-motion deferral.
 */
enum class MotionThreadLane {
    UI_CRITICAL,
    COMPUTE_FAST,
    BACKGROUND_DEFERRED,
    IO_BOUND,
}

/** Read-only diagnostic telemetry snapshot of [KettuMotionScheduler]. */
data class MotionSchedulerSnapshot(
    val priority: MotionPriority,
    val loadLevel: MotionLoadLevel,
    val activeCriticalLeases: Int,
    val activeInteractiveLeases: Int,
    val autoTrackedAnimationPulses: Long,
    val ewmaFrameMs: Float,
    val totalJankFrames: Long,
    val consecutiveJankFrames: Int,
    val computePoolThreads: Int,
    val backgroundPoolThreads: Int,
)

/**
 * Idempotent lease representing an active motion or gesture. Always release in `finally` or via
 * [KettuMotionScheduler.withMotion].
 */
fun interface MotionLease : AutoCloseable {
    override fun close()
}

/**
 * Smart frame-budget, auto-animation-binding, and thread-lane motion scheduler for Kettu Android.
 *
 * Coordinates four subsystems so 120 Hz animations stay lockstep with the display VSync:
 * 1. **Reference-counted & auto-bound animation priority lanes** ([beginMotion] +
 *    [pulseAutoAnimation]): combines explicit gesture/route leases with zero-boilerplate automatic
 *    binding from [MotionTrackedSpringSpec] / [MotionTrackedTweenSpec], using lock-free monotonic
 *    deadlines and rate-limited display refresh-rate boosts.
 * 2. **Live frame-budget telemetry & load pressure** ([recordFrameDurationNs]): tracks rolling
 *    EWMA frame time and consecutive jank streaks from real `FrameMetrics` to classify
 *    [MotionLoadLevel] (`SMOOTH` / `BUSY` / `CONGESTED`) in real time.
 * 3. **Thread-lane dispatcher & motion-aware gating** ([dispatcherFor] / [runOnLane]): routes
 *    off-main compute, deferred background tasks, and I/O onto priority-tuned bounded pools so
 *    background threads never preempt the UI Thread / RenderThread during critical animations.
 * 4. **Adaptive streaming coalescing & idle VSync slices** ([recommendedPatchCoalesceMs] /
 *    [runInIdleSlice]): dynamically adapts patch flush cadence and pre-warm quiet windows to both
 *    active motion priority and live frame load.
 */
@Stable
class KettuMotionScheduler(
    private val quietWindowMs: Long = DEFAULT_QUIET_WINDOW_MS,
    private val slotGapMs: Long = DEFAULT_SLOT_GAP_MS,
    private val healthyFrameThresholdNs: Long = DEFAULT_HEALTHY_FRAME_THRESHOLD_NS,
    private val maxFrameWaitAttempts: Int = DEFAULT_MAX_FRAME_WAIT_ATTEMPTS,
    private val framePacingProbe: suspend () -> Long = ::measureNextComposeFrameDeltaNs,
    private val nanoClock: () -> Long = System::nanoTime,
    uiDispatcher: CoroutineDispatcher? = null,
    computeDispatcher: CoroutineDispatcher? = null,
    backgroundDispatcher: CoroutineDispatcher? = null,
    ioDispatcher: CoroutineDispatcher? = null,
    computePoolSize: Int = defaultComputeThreadCount(),
    backgroundPoolSize: Int = defaultBackgroundThreadCount(),
) {
    private val criticalCount = AtomicInteger(0)
    private val interactiveCount = AtomicInteger(0)
    private val criticalPulseUntilNanos = AtomicLong(0L)
    private val interactivePulseUntilNanos = AtomicLong(0L)
    private val lastBoostNanos = AtomicLong(Long.MIN_VALUE)
    private val autoAnimationPulseCount = AtomicLong(0L)

    // Live frame-time telemetry (updated on FrameMetrics background HandlerThread, lock-free reads).
    @Volatile
    private var ewmaFrameDurationNs: Double = 0.0
    private val jankFrameCount = AtomicLong(0L)
    private val consecutiveJankCount = AtomicInteger(0)
    private val _loadLevel = MutableStateFlow(MotionLoadLevel.SMOOTH)

    private val _priority = MutableStateFlow(MotionPriority.IDLE)

    /** Observable global motion priority for coroutine waiters and telemetry. */
    val priority: StateFlow<MotionPriority> = _priority.asStateFlow()

    /** Observable live frame-budget load pressure inferred from FrameMetrics. */
    val loadLevel: StateFlow<MotionLoadLevel> = _loadLevel.asStateFlow()

    /** Lock-free live priority read (exact to the nanosecond even before expiry timer fires). */
    val currentPriority: MotionPriority
        get() = computeLivePriority(nanoClock())

    /** Lock-free live load pressure read (safe from any thread or Draw/Layout phase). */
    val currentLoadLevel: MotionLoadLevel
        get() = _loadLevel.value

    val isMotionActive: Boolean
        get() = currentPriority != MotionPriority.IDLE

    val isCritical: Boolean
        get() = currentPriority == MotionPriority.CRITICAL

    /** True when non-essential background work should yield to protect 120 Hz frame pacing. */
    val shouldDeferNonEssentialWork: Boolean
        get() = currentPriority == MotionPriority.CRITICAL || currentLoadLevel == MotionLoadLevel.CONGESTED

    @Volatile
    private var boostCallback: (() -> Unit)? = null

    /** Serializes idle pre-warm slices so two screens NEVER pre-compose in the same frame. */
    private val idleSliceMutex = Mutex()

    @Volatile
    private var lastMotionEndedMs: Long = 0L

    private val computeThreads = computePoolSize.coerceAtLeast(1)
    private val backgroundThreads = backgroundPoolSize.coerceAtLeast(1)

    private val uiLaneDispatcher: CoroutineDispatcher by lazy {
        uiDispatcher ?: Dispatchers.Main.immediate
    }

    private val computeLaneDispatcher: CoroutineDispatcher by lazy {
        computeDispatcher ?: Executors.newFixedThreadPool(
            computeThreads,
            namedPriorityThreadFactory(
                prefix = "kettu-motion-compute",
                androidPriority = ANDROID_PRIORITY_MORE_FAVORABLE,
                jvmPriority = (Thread.NORM_PRIORITY + 1).coerceAtMost(Thread.MAX_PRIORITY),
            ),
        ).asCoroutineDispatcher()
    }

    private val backgroundLaneDispatcher: CoroutineDispatcher by lazy {
        backgroundDispatcher ?: Executors.newFixedThreadPool(
            backgroundThreads,
            namedPriorityThreadFactory(
                prefix = "kettu-motion-bg",
                androidPriority = ANDROID_PRIORITY_BACKGROUND,
                jvmPriority = (Thread.MIN_PRIORITY + 1).coerceAtMost(Thread.NORM_PRIORITY),
            ),
        ).asCoroutineDispatcher()
    }

    private val ioLaneDispatcher: CoroutineDispatcher by lazy {
        ioDispatcher ?: Dispatchers.IO
    }

    /** Lightweight scope strictly for coalesced auto-pulse expiry timers (never blocks UI). */
    private val expiryScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val expiryLock = Any()
    private var expiryJob: Job? = null

    /** Hooks [sh.kettu.android.system.DisplayFrameRateController.notifyMotionActive]. */
    fun bindBoostCallback(callback: (() -> Unit)?) {
        boostCallback = callback
    }

    /** Returns the dedicated priority-tuned [CoroutineDispatcher] for [lane]. */
    fun dispatcherFor(lane: MotionThreadLane): CoroutineDispatcher = when (lane) {
        MotionThreadLane.UI_CRITICAL -> uiLaneDispatcher
        MotionThreadLane.COMPUTE_FAST -> computeLaneDispatcher
        MotionThreadLane.BACKGROUND_DEFERRED -> backgroundLaneDispatcher
        MotionThreadLane.IO_BOUND -> ioLaneDispatcher
    }

    /**
     * Executes [block] on the priority-tuned thread pool for [lane].
     *
     * When [yieldDuringCritical] is enabled (default `true` for [MotionThreadLane.BACKGROUND_DEFERRED]),
     * suspends briefly while [MotionPriority.CRITICAL] motion or [MotionLoadLevel.CONGESTED] load
     * is active so heavy off-main work yields big cores & L3 cache to 120 Hz animations.
     */
    suspend fun <T> runOnLane(
        lane: MotionThreadLane,
        yieldDuringCritical: Boolean = lane == MotionThreadLane.BACKGROUND_DEFERRED,
        block: suspend () -> T,
    ): T {
        if (yieldDuringCritical) {
            awaitNonCritical()
        }
        return withContext(dispatcherFor(lane)) {
            block()
        }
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
        notifyBoostThrottled(force = true)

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

    /**
     * Automatically binds an in-flight Compose animation to [KettuMotionScheduler] without requiring
     * explicit lease boilerplate at call sites.
     *
     * Lock-free and allocation-free on hot animation ticks: extends the lane's monotonic deadline
     * up to [MAX_AUTO_PULSE_NANOS], triggers a rate-limited display refresh-rate boost, and
     * schedules a single coalesced expiry wake-up so [priority] drops cleanly back to [MotionPriority.IDLE]
     * the instant the animation finishes.
     */
    fun pulseAutoAnimation(
        level: MotionPriority,
        durationNanos: Long,
    ) {
        if (level == MotionPriority.IDLE) return
        val clampedDurationNs = durationNanos.coerceIn(MIN_AUTO_PULSE_NANOS, MAX_AUTO_PULSE_NANOS)
        val now = nanoClock()
        val deadline = now + clampedDurationNs
        when (level) {
            MotionPriority.CRITICAL -> criticalPulseUntilNanos.accumulateAndGet(deadline, ::maxOf)
            MotionPriority.INTERACTIVE -> interactivePulseUntilNanos.accumulateAndGet(deadline, ::maxOf)
            MotionPriority.IDLE -> return
        }
        autoAnimationPulseCount.incrementAndGet()
        recomputePriority(now)
        notifyBoostThrottled(force = false, nowNanos = now)
        scheduleAutoPulseExpiry(deadline, now)
    }

    /**
     * Feeds a real frame duration sample (UI Thread + RenderThread `FrameMetrics.TOTAL_DURATION`)
     * against the active display's [targetBudgetNs] (e.g. 8.33 ms at 120 Hz) to update live
     * [MotionLoadLevel] classification.
     */
    fun recordFrameDurationNs(
        totalDurationNs: Long,
        targetBudgetNs: Long = DEFAULT_FRAME_BUDGET_120HZ_NS,
    ) {
        if (totalDurationNs <= 0L || targetBudgetNs <= 0L) return
        val prevEwma = ewmaFrameDurationNs
        val nextEwma = if (prevEwma <= 0.0) {
            totalDurationNs.toDouble()
        } else {
            prevEwma * (1.0 - FRAME_EWMA_ALPHA) + totalDurationNs * FRAME_EWMA_ALPHA
        }
        ewmaFrameDurationNs = nextEwma

        val isJank = totalDurationNs > (targetBudgetNs * JANK_FRAME_RATIO).toLong()
        val streak = if (isJank) {
            jankFrameCount.incrementAndGet()
            consecutiveJankCount.incrementAndGet()
        } else {
            consecutiveJankCount.set(0)
            0
        }

        val nextLoad = classifyLoadLevel(
            ewmaDurationNs = nextEwma,
            targetBudgetNs = targetBudgetNs,
            consecutiveJank = streak,
        )
        if (_loadLevel.value != nextLoad) {
            _loadLevel.value = nextLoad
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
     * Returns the smart adaptive patch coalescing window (ms) for streaming updates given [baseMs],
     * combining active [MotionPriority] AND live [MotionLoadLevel]:
     * - [MotionPriority.IDLE]: [baseMs] when smooth (16 ms), 32 ms when busy, 64 ms when congested
     * - [MotionPriority.INTERACTIVE]: at least 48 ms (80 ms when congested)
     * - [MotionPriority.CRITICAL]: at least 96 ms (128 ms when congested)
     */
    fun recommendedPatchCoalesceMs(baseMs: Long): Long {
        if (baseMs <= 0L) return baseMs
        val priority = currentPriority
        val load = currentLoadLevel
        return when (priority) {
            MotionPriority.IDLE -> when (load) {
                MotionLoadLevel.SMOOTH -> baseMs
                MotionLoadLevel.BUSY -> maxOf(baseMs * 2L, BUSY_IDLE_PATCH_COALESCE_MS)
                MotionLoadLevel.CONGESTED -> maxOf(baseMs * 4L, CONGESTED_IDLE_PATCH_COALESCE_MS)
            }
            MotionPriority.INTERACTIVE -> when (load) {
                MotionLoadLevel.CONGESTED -> maxOf(baseMs * 5L, CONGESTED_INTERACTIVE_PATCH_COALESCE_MS)
                else -> maxOf(baseMs * 3L, INTERACTIVE_PATCH_COALESCE_MS)
            }
            MotionPriority.CRITICAL -> when (load) {
                MotionLoadLevel.CONGESTED -> maxOf(baseMs * 8L, CONGESTED_CRITICAL_PATCH_COALESCE_MS)
                else -> maxOf(baseMs * 6L, CRITICAL_PATCH_COALESCE_MS)
            }
        }
    }

    /** Effective idle quiet window scaled dynamically by live [MotionLoadLevel]. */
    internal fun effectiveQuietWindowMs(): Long {
        if (quietWindowMs <= 0L) return 0L
        return when (currentLoadLevel) {
            MotionLoadLevel.SMOOTH -> quietWindowMs
            MotionLoadLevel.BUSY -> quietWindowMs * 2L
            MotionLoadLevel.CONGESTED -> quietWindowMs * 3L
        }
    }

    /** Suspends until no [MotionPriority.CRITICAL] or [MotionPriority.INTERACTIVE] work is active. */
    suspend fun awaitIdle() {
        while (true) {
            val now = nanoClock()
            if (computeLivePriority(now) == MotionPriority.IDLE) {
                recomputePriority(now)
                return
            }
            val remainingMs = remainingPulseMs(now)
            if (remainingMs > 0L && criticalCount.get() == 0 && interactiveCount.get() == 0) {
                delay(remainingMs)
            } else {
                priority.first { computeLivePriority() == MotionPriority.IDLE }
            }
        }
    }

    /** Suspends until no [MotionPriority.CRITICAL] transition is active (interactive scroll allowed). */
    suspend fun awaitNonCritical() {
        while (true) {
            val now = nanoClock()
            if (computeLivePriority(now) != MotionPriority.CRITICAL) {
                return
            }
            val remainingCriticalNs = criticalPulseUntilNanos.get() - now
            if (remainingCriticalNs > 0L && criticalCount.get() == 0) {
                delay((remainingCriticalNs / 1_000_000L).coerceAtLeast(1L))
            } else {
                priority.first { computeLivePriority() != MotionPriority.CRITICAL }
            }
        }
    }

    /**
     * Runs a single deferred pre-warm [work] block in a guaranteed-quiet frame slice:
     * 1. Delays by [initialDelayMs] so app cold-start frame 1 settles first.
     * 2. Serializes via [idleSliceMutex] so at most ONE pre-warm runs per quiet window.
     * 3. Waits for continuous [MotionPriority.IDLE] across [effectiveQuietWindowMs] AND a healthy
     *    VSync frame interval (<= [healthyFrameThresholdNs]).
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

    /** Returns an immutable telemetry snapshot for diagnostics and unit tests. */
    fun telemetrySnapshot(): MotionSchedulerSnapshot = MotionSchedulerSnapshot(
        priority = currentPriority,
        loadLevel = currentLoadLevel,
        activeCriticalLeases = criticalCount.get(),
        activeInteractiveLeases = interactiveCount.get(),
        autoTrackedAnimationPulses = autoAnimationPulseCount.get(),
        ewmaFrameMs = (ewmaFrameDurationNs / 1_000_000.0).toFloat(),
        totalJankFrames = jankFrameCount.get(),
        consecutiveJankFrames = consecutiveJankCount.get(),
        computePoolThreads = computeThreads,
        backgroundPoolThreads = backgroundThreads,
    )

    /** Resets all active leases, pulses, and telemetry (intended for unit test isolation). */
    internal fun resetForTest() {
        criticalCount.set(0)
        interactiveCount.set(0)
        criticalPulseUntilNanos.set(0L)
        interactivePulseUntilNanos.set(0L)
        lastBoostNanos.set(Long.MIN_VALUE)
        autoAnimationPulseCount.set(0L)
        ewmaFrameDurationNs = 0.0
        jankFrameCount.set(0L)
        consecutiveJankCount.set(0)
        _loadLevel.value = MotionLoadLevel.SMOOTH
        _priority.value = MotionPriority.IDLE
        lastMotionEndedMs = 0L
        boostCallback = null
        synchronized(expiryLock) {
            expiryJob?.cancel()
            expiryJob = null
        }
    }

    private suspend fun awaitQuietHealthyWindow() {
        while (true) {
            awaitIdle()
            val quietMs = effectiveQuietWindowMs()
            if (quietMs > 0L) {
                delay(quietMs)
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

    private fun computeLivePriority(nowNanos: Long = nanoClock()): MotionPriority = when {
        criticalCount.get() > 0 || nowNanos < criticalPulseUntilNanos.get() -> MotionPriority.CRITICAL
        interactiveCount.get() > 0 || nowNanos < interactivePulseUntilNanos.get() -> MotionPriority.INTERACTIVE
        else -> MotionPriority.IDLE
    }

    private fun remainingPulseMs(nowNanos: Long): Long {
        val maxDeadline = maxOf(criticalPulseUntilNanos.get(), interactivePulseUntilNanos.get())
        val diffNs = maxDeadline - nowNanos
        return if (diffNs > 0L) (diffNs / 1_000_000L).coerceAtLeast(1L) else 0L
    }

    private fun recomputePriority(nowNanos: Long = nanoClock()): MotionPriority {
        val next = computeLivePriority(nowNanos)
        if (_priority.value != next) {
            _priority.value = next
        }
        return next
    }

    private fun notifyBoostThrottled(force: Boolean, nowNanos: Long = nanoClock()) {
        val cb = boostCallback ?: return
        if (force) {
            lastBoostNanos.set(nowNanos)
            cb()
            return
        }
        val prev = lastBoostNanos.get()
        if ((prev == Long.MIN_VALUE || nowNanos - prev >= BOOST_THROTTLE_NANOS) &&
            lastBoostNanos.compareAndSet(prev, nowNanos)
        ) {
            cb()
        }
    }

    private fun scheduleAutoPulseExpiry(deadlineNanos: Long, nowNanos: Long) {
        val waitMs = ((deadlineNanos - nowNanos) / 1_000_000L).coerceAtLeast(1L) + 4L
        synchronized(expiryLock) {
            if (expiryJob?.isActive == true) return
            expiryJob = expiryScope.launch {
                var nextWaitMs = waitMs
                while (nextWaitMs > 0L) {
                    delay(nextWaitMs)
                    val now = nanoClock()
                    val next = recomputePriority(now)
                    if (next == MotionPriority.IDLE) {
                        lastMotionEndedMs = System.currentTimeMillis()
                        break
                    }
                    val remaining = remainingPulseMs(now)
                    if (remaining <= 0L) {
                        break
                    }
                    nextWaitMs = remaining + 4L
                }
            }
        }
    }

    companion object {
        /** Global process-wide smart motion scheduler shared by UI animations and background models. */
        val Global: KettuMotionScheduler = KettuMotionScheduler()

        internal const val DEFAULT_QUIET_WINDOW_MS: Long = 180L
        internal const val DEFAULT_SLOT_GAP_MS: Long = 220L
        /** 14 ms threshold allows normal 60/90/120 Hz frames while backing off on heavy GC/layout spikes. */
        internal const val DEFAULT_HEALTHY_FRAME_THRESHOLD_NS: Long = 14_000_000L
        internal const val DEFAULT_MAX_FRAME_WAIT_ATTEMPTS: Int = 4
        internal const val DEFAULT_FRAME_BUDGET_120HZ_NS: Long = 8_333_333L

        internal const val MIN_AUTO_PULSE_NANOS: Long = 16_000_000L
        internal const val MAX_AUTO_PULSE_NANOS: Long = 1_200_000_000L
        internal const val BOOST_THROTTLE_NANOS: Long = 40_000_000L

        internal const val BUSY_IDLE_PATCH_COALESCE_MS: Long = 32L
        internal const val CONGESTED_IDLE_PATCH_COALESCE_MS: Long = 64L
        internal const val INTERACTIVE_PATCH_COALESCE_MS: Long = 48L
        internal const val CONGESTED_INTERACTIVE_PATCH_COALESCE_MS: Long = 80L
        internal const val CRITICAL_PATCH_COALESCE_MS: Long = 96L
        internal const val CONGESTED_CRITICAL_PATCH_COALESCE_MS: Long = 128L

        private const val FRAME_EWMA_ALPHA: Double = 0.22
        private const val JANK_FRAME_RATIO: Double = 1.35
        private const val BUSY_EWMA_RATIO: Double = 1.15
        private const val CONGESTED_EWMA_RATIO: Double = 1.65
        private const val CONGESTED_JANK_STREAK: Int = 3

        private const val ANDROID_PRIORITY_MORE_FAVORABLE: Int = -1
        private const val ANDROID_PRIORITY_BACKGROUND: Int = 10

        internal fun classifyLoadLevel(
            ewmaDurationNs: Double,
            targetBudgetNs: Long,
            consecutiveJank: Int,
        ): MotionLoadLevel {
            if (targetBudgetNs <= 0L) return MotionLoadLevel.SMOOTH
            val ratio = ewmaDurationNs / targetBudgetNs.toDouble()
            return when {
                consecutiveJank >= CONGESTED_JANK_STREAK || ratio >= CONGESTED_EWMA_RATIO ->
                    MotionLoadLevel.CONGESTED
                consecutiveJank >= 1 || ratio >= BUSY_EWMA_RATIO ->
                    MotionLoadLevel.BUSY
                else -> MotionLoadLevel.SMOOTH
            }
        }

        internal fun defaultComputeThreadCount(
            cpus: Int = Runtime.getRuntime().availableProcessors(),
        ): Int = (cpus / 2).coerceIn(2, 4)

        internal fun defaultBackgroundThreadCount(
            cpus: Int = Runtime.getRuntime().availableProcessors(),
        ): Int = (cpus / 3).coerceIn(1, 2)

        private fun namedPriorityThreadFactory(
            prefix: String,
            androidPriority: Int,
            jvmPriority: Int,
        ): ThreadFactory {
            val counter = AtomicInteger(1)
            return ThreadFactory { runnable ->
                Thread(
                    {
                        applyOsThreadPriority(androidPriority)
                        runnable.run()
                    },
                    "$prefix-${counter.getAndIncrement()}",
                ).apply {
                    isDaemon = true
                    priority = jvmPriority
                }
            }
        }

        private fun applyOsThreadPriority(androidPriority: Int) {
            runCatching {
                android.os.Process.setThreadPriority(androidPriority)
            }
        }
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
