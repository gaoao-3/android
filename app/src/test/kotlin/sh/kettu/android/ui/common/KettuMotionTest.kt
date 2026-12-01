package sh.kettu.android.ui.common

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

class KettuMotionTest {

    @AfterEach
    fun resetStyle() {
        KettuMotion.style = MotionStyle.Aurora
    }

    @Test
    fun `MotionStyle parses keys and defaults to Aurora`() {
        assertEquals(MotionStyle.Aurora, MotionStyle.fromKey(null))
        assertEquals(MotionStyle.Aurora, MotionStyle.fromKey("unknown"))
        assertEquals(MotionStyle.Aurora, MotionStyle.fromKey("aurora"))
        assertEquals(MotionStyle.Standard, MotionStyle.fromKey("standard"))
    }

    @Test
    fun `KettuMotion spring damping adapts cleanly between Aurora and Standard`() {
        KettuMotion.style = MotionStyle.Aurora
        val auroraPush = KettuMotion.pagePushSpringFloat()
        val auroraTab = KettuMotion.tabSpringFloat()
        val auroraMicro = KettuMotion.microSpringFloat()

        KettuMotion.style = MotionStyle.Standard
        val stdPush = KettuMotion.pagePushSpringFloat()
        val stdTab = KettuMotion.tabSpringFloat()
        val stdMicro = KettuMotion.microSpringFloat()

        assertTrue(auroraPush.dampingRatio < stdPush.dampingRatio)
        assertTrue(auroraTab.dampingRatio < stdTab.dampingRatio)
        assertTrue(auroraMicro.dampingRatio < stdMicro.dampingRatio)
    }

    @Test
    fun `dynamicCornerRadiusDp is zero at rest and peaks smoothly mid-flight`() {
        assertEquals(0f, KettuMotion.dynamicCornerRadiusDp(0f))
        assertEquals(0f, KettuMotion.dynamicCornerRadiusDp(1f))
        val mid = KettuMotion.dynamicCornerRadiusDp(0.5f, maxDp = 28f)
        assertTrue(abs(mid - 28f) < 0.05f, "Expected ~28dp peak at 0.5, got $mid")
        assertTrue(KettuMotion.dynamicCornerRadiusDp(0.25f) in 18f..21f)
    }

    @Test
    fun `AuroraOverscrollPhysics rubberBand is symmetric, monotonic, bounded, and invertible`() {
        val maxPull = 300f
        assertEquals(0f, AuroraOverscrollPhysics.rubberBand(0f, maxPull))

        val small = AuroraOverscrollPhysics.rubberBand(40f, maxPull)
        val medium = AuroraOverscrollPhysics.rubberBand(200f, maxPull)
        val huge = AuroraOverscrollPhysics.rubberBand(50_000f, maxPull)

        assertTrue(small > 0f)
        assertTrue(medium > small)
        assertTrue(huge > medium)
        assertTrue(huge < maxPull, "Hyperbolic rubber-band must remain asymptotically below maxPull")

        val negMedium = AuroraOverscrollPhysics.rubberBand(-200f, maxPull)
        assertEquals(-medium, negMedium, 0.001f)

        val roundTrip = AuroraOverscrollPhysics.inverseRubberBand(medium, maxPull)
        assertEquals(200f, roundTrip, 0.05f)

        assertEquals(0f, AuroraOverscrollPhysics.flingImpactOffset(100f, maxPull))
        val impactPos = AuroraOverscrollPhysics.flingImpactOffset(4000f, maxPull)
        val impactNeg = AuroraOverscrollPhysics.flingImpactOffset(-4000f, maxPull)
        assertTrue(impactPos > 10f && impactPos < maxPull * 0.42f)
        assertEquals(-impactPos, impactNeg, 0.001f)
    }
}
