package sh.kettu.android.system

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class KettuHapticsTest {

    @Test
    fun everySemanticHapticHasValidPrimitiveSteps() {
        KettuHaptic.entries.forEach { haptic ->
            val steps = haptic.primitiveSteps()
            assertTrue(steps.isNotEmpty(), "$haptic should define at least one primitive step")
            steps.forEach { step ->
                assertTrue(step.scale in 0.05f..1.0f, "$haptic scale ${step.scale} out of valid range")
                assertTrue(step.delayMs >= 0, "$haptic delayMs ${step.delayMs} must be non-negative")
            }
        }
    }

    @Test
    fun semanticWaveformsAreDistinctAndIntentional() {
        assertEquals(PrimitiveKind.LowTick, KettuHaptic.GlassDetent.primitiveSteps().single().kind)
        assertEquals(PrimitiveKind.Tick, KettuHaptic.Tick.primitiveSteps().single().kind)
        assertEquals(2, KettuHaptic.SwitchOn.primitiveSteps().size)
        assertEquals(1, KettuHaptic.SwitchOff.primitiveSteps().size)
        assertEquals(2, KettuHaptic.Confirm.primitiveSteps().size)
        assertEquals(PrimitiveKind.Thud, KettuHaptic.Reject.primitiveSteps().first().kind)
        assertEquals(PrimitiveKind.QuickRise, KettuHaptic.SuccessRise.primitiveSteps().first().kind)
    }
}
