package sh.kettu.android.system

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

/**
 * Semantic tactile feedback palette for Kettu Android.
 *
 * On Android 11+ (API 30+) devices with linear X-axis motors supporting `COMPOSE_EFFECTS`
 * (such as Pixel 9 Pro), each event plays a tuned [VibrationEffect.Composition] sequence using
 * native hardware primitives (`LOW_TICK`, `TICK`, `CLICK`, `THUD`, `QUICK_RISE`) tagged with
 * [VibrationAttributes.USAGE_TOUCH] (API 33+) so system haptic intensity, DND, and Touch Feedback
 * preferences are respected automatically. Older devices fall back gracefully to predefined effects
 * or [HapticFeedbackConstants].
 */
enum class KettuHaptic {
    /** Velvety glass-droplet notch when sliding across Liquid Glass dock tabs or slider steps. */
    GlassDetent,

    /** Crisp 5ms micro-tick for segmented controls, color theme cards, and subtle toggles. */
    Tick,

    /** Two-stage mechanical snap when toggling a switch ON. */
    SwitchOn,

    /** Soft single release when toggling a switch OFF. */
    SwitchOff,

    /** Positive double-pulse confirmation for sending messages, approving requests, or applying icons. */
    Confirm,

    /** Grounded low-frequency thud for stopping generation, denying requests, or destructive actions. */
    Reject,

    /** Tactile detent when crossing a drag threshold (glass lift, pull-to-dismiss, swipe-reveal). */
    Threshold,

    /** Uplifting rise + click for completed tasks or verified actions. */
    SuccessRise;

    /** Pure primitive sequence describing the intended hardware waveform (unit-testable on JVM). */
    internal fun primitiveSteps(): List<PrimitiveStep> = when (this) {
        GlassDetent -> listOf(
            PrimitiveStep(PrimitiveKind.LowTick, scale = 0.58f, delayMs = 0),
        )
        Tick -> listOf(
            PrimitiveStep(PrimitiveKind.Tick, scale = 0.62f, delayMs = 0),
        )
        SwitchOn -> listOf(
            PrimitiveStep(PrimitiveKind.LowTick, scale = 0.44f, delayMs = 0),
            PrimitiveStep(PrimitiveKind.Click, scale = 0.72f, delayMs = 18),
        )
        SwitchOff -> listOf(
            PrimitiveStep(PrimitiveKind.LowTick, scale = 0.42f, delayMs = 0),
        )
        Confirm -> listOf(
            PrimitiveStep(PrimitiveKind.Tick, scale = 0.52f, delayMs = 0),
            PrimitiveStep(PrimitiveKind.Click, scale = 0.85f, delayMs = 30),
        )
        Reject -> listOf(
            PrimitiveStep(PrimitiveKind.Thud, scale = 0.65f, delayMs = 0),
            PrimitiveStep(PrimitiveKind.LowTick, scale = 0.50f, delayMs = 38),
        )
        Threshold -> listOf(
            PrimitiveStep(PrimitiveKind.Click, scale = 0.68f, delayMs = 0),
        )
        SuccessRise -> listOf(
            PrimitiveStep(PrimitiveKind.QuickRise, scale = 0.46f, delayMs = 0),
            PrimitiveStep(PrimitiveKind.Click, scale = 0.78f, delayMs = 16),
        )
    }
}

internal enum class PrimitiveKind {
    LowTick,
    Tick,
    Click,
    Thud,
    QuickRise;

    @RequiresApi(Build.VERSION_CODES.R)
    fun toPlatformId(): Int? = when (this) {
        LowTick -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) VibrationEffect.Composition.PRIMITIVE_LOW_TICK else VibrationEffect.Composition.PRIMITIVE_TICK
        Tick -> VibrationEffect.Composition.PRIMITIVE_TICK
        Click -> VibrationEffect.Composition.PRIMITIVE_CLICK
        Thud -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) VibrationEffect.Composition.PRIMITIVE_THUD else VibrationEffect.Composition.PRIMITIVE_CLICK
        QuickRise -> VibrationEffect.Composition.PRIMITIVE_QUICK_RISE
    }
}

internal data class PrimitiveStep(
    val kind: PrimitiveKind,
    val scale: Float,
    val delayMs: Int,
)

/** Abstraction for triggering semantic [KettuHaptic] events from Compose UI. */
@Stable
fun interface KettuHaptics {
    fun perform(haptic: KettuHaptic)

    companion object {
        val NoOp: KettuHaptics = KettuHaptics {}
    }
}

val LocalKettuHaptics = staticCompositionLocalOf<KettuHaptics> { KettuHaptics.NoOp }

/** Remembers a hardware-backed [KettuHaptics] instance bound to the current Compose [View]. */
@Composable
fun rememberKettuHaptics(enabled: Boolean = true): KettuHaptics {
    val context = LocalContext.current.applicationContext
    val view = LocalView.current
    val hardware = remember(context, view) {
        AndroidKettuHaptics(context = context, view = view)
    }
    return if (enabled) hardware else KettuHaptics.NoOp
}

private class AndroidKettuHaptics(
    private val context: Context,
    private val view: View,
) : KettuHaptics {

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
    }.getOrNull()?.takeIf { it.hasVibrator() }

    private val touchAttributes: VibrationAttributes? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_TOUCH)
                .build()
        } else {
            null
        }

    // Pre-build & cache VibrationEffect compositions once so every touch has zero IPC/allocation overhead.
    private val cachedEffects: Map<KettuHaptic, VibrationEffect?> = KettuHaptic.entries.associateWith { haptic ->
        buildHardwareEffect(haptic)
    }

    override fun perform(haptic: KettuHaptic) {
        val effect = cachedEffects[haptic]
        val vib = vibrator
        if (effect != null && vib != null) {
            val attrs = touchAttributes
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && attrs != null) {
                // On API 33+, USAGE_TOUCH natively enforces system Touch Feedback toggle & intensity
                // inside VibratorManagerService without a synchronous ContentResolver IPC on the UI thread.
                runCatching {
                    vib.vibrate(effect, attrs)
                    return
                }
            } else if (isSystemTouchFeedbackEnabled()) {
                runCatching {
                    @Suppress("DEPRECATION")
                    vib.vibrate(effect)
                    return
                }
            } else {
                return
            }
        }
        if (isSystemTouchFeedbackEnabled()) {
            performViewFallback(haptic)
        }
    }

    private fun isSystemTouchFeedbackEnabled(): Boolean {
        return runCatching {
            @Suppress("DEPRECATION")
            Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0
        }.getOrDefault(true)
    }

    private fun buildHardwareEffect(haptic: KettuHaptic): VibrationEffect? {
        val vib = vibrator ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val steps = haptic.primitiveSteps()
            val ids = steps.mapNotNull { it.kind.toPlatformId() }.distinct().toIntArray()
            if (ids.size == steps.map { it.kind }.distinct().size && vib.areAllPrimitivesSupported(*ids)) {
                val comp = VibrationEffect.startComposition()
                steps.forEach { step ->
                    val id = step.kind.toPlatformId() ?: return null
                    comp.addPrimitive(id, step.scale.coerceIn(0f, 1f), step.delayMs.coerceAtLeast(0))
                }
                return comp.compose()
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val predefined = when (haptic) {
                KettuHaptic.GlassDetent, KettuHaptic.Tick, KettuHaptic.SwitchOff -> VibrationEffect.EFFECT_TICK
                KettuHaptic.SwitchOn, KettuHaptic.Threshold -> VibrationEffect.EFFECT_CLICK
                KettuHaptic.Confirm, KettuHaptic.SuccessRise -> VibrationEffect.EFFECT_DOUBLE_CLICK
                KettuHaptic.Reject -> VibrationEffect.EFFECT_HEAVY_CLICK
            }
            return runCatching { VibrationEffect.createPredefined(predefined) }.getOrNull()
        }
        return null
    }

    private fun performViewFallback(haptic: KettuHaptic) {
        val constant = when (haptic) {
            KettuHaptic.GlassDetent -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
            KettuHaptic.Tick, KettuHaptic.SwitchOff -> HapticFeedbackConstants.CLOCK_TICK
            KettuHaptic.SwitchOn -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.TOGGLE_ON
            } else {
                HapticFeedbackConstants.CONTEXT_CLICK
            }
            KettuHaptic.Confirm, KettuHaptic.SuccessRise -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.CONTEXT_CLICK
            }
            KettuHaptic.Reject -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.REJECT
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
            KettuHaptic.Threshold -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
        }
        runCatching { view.performHapticFeedback(constant) }
    }
}
