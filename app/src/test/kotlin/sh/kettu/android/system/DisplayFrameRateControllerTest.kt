package sh.kettu.android.system

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import sh.kettu.android.app.AppRoute
import sh.kettu.android.app.NewSessionTarget
import sh.kettu.android.app.SessionRef
import sh.kettu.android.ui.common.KettuMotion

class DisplayFrameRateControllerTest {

    @Test
    fun parsesFrameRateModeKeysWithAutoDefault() {
        assertEquals(FrameRateMode.Auto, FrameRateMode.fromKey(null))
        assertEquals(FrameRateMode.Auto, FrameRateMode.fromKey("unknown"))
        assertEquals(FrameRateMode.Auto, FrameRateMode.fromKey("auto"))
        assertEquals(FrameRateMode.System, FrameRateMode.fromKey("system"))
    }

    @Test
    fun picksHighestRefreshRateMatchingCurrentResolution() {
        val modes = listOf(
            DisplayModeSpec(1, 1440, 3168, 60f),
            DisplayModeSpec(2, 1440, 3168, 120f),
            DisplayModeSpec(3, 1080, 2376, 144f),
        )
        assertEquals(120f, resolveHighestRefreshRateForCurrentResolution(1440, 3168, modes))
        assertEquals(144f, resolveHighestRefreshRateForCurrentResolution(1080, 2376, modes))
    }

    @Test
    fun systemModeAlwaysDefersToOs() {
        val active = resolveFrameRateDecision(
            mode = FrameRateMode.System,
            sdkInt = 36,
            isPowerSaveMode = false,
            isMotionActive = true,
            maxRefreshRateHz = 120f,
        )
        assertEquals(FrameRateVote.SystemDefault, active.vote)
        assertEquals(0f, active.preferredRefreshRateHz)
        assertTrue(active.powerSavingsBalanced)
    }

    @Test
    fun autoModeOnAndroid15PlusBoostsOnlyDuringActiveMotion() {
        val active = resolveFrameRateDecision(
            mode = FrameRateMode.Auto,
            sdkInt = 35,
            isPowerSaveMode = false,
            isMotionActive = true,
            maxRefreshRateHz = 120f,
        )
        assertEquals(FrameRateVote.HighCategory, active.vote)
        assertEquals(0f, active.preferredRefreshRateHz)
        assertTrue(active.boostOnTouch)
        assertTrue(active.powerSavingsBalanced)

        val idle = resolveFrameRateDecision(
            mode = FrameRateMode.Auto,
            sdkInt = 35,
            isPowerSaveMode = false,
            isMotionActive = false,
            maxRefreshRateHz = 120f,
        )
        assertEquals(FrameRateVote.SystemDefault, idle.vote)
        assertEquals(0f, idle.preferredRefreshRateHz)
    }

    @Test
    fun powerSaveModeRelaxesAutoRefreshRate() {
        val decision = resolveFrameRateDecision(
            mode = FrameRateMode.Auto,
            sdkInt = 36,
            isPowerSaveMode = true,
            isMotionActive = true,
            maxRefreshRateHz = 120f,
        )
        assertEquals(FrameRateVote.SystemDefault, decision.vote)
        assertEquals(0f, decision.preferredRefreshRateHz)
    }

    @Test
    fun preAndroid14UsesPreferredHzOnHighRefreshPanels() {
        val highPanel = resolveFrameRateDecision(
            mode = FrameRateMode.Auto,
            sdkInt = 33,
            isPowerSaveMode = false,
            isMotionActive = false,
            maxRefreshRateHz = 120f,
        )
        assertEquals(FrameRateVote.PreferredHz, highPanel.vote)
        assertEquals(120f, highPanel.preferredRefreshRateHz)

        val standardPanel = resolveFrameRateDecision(
            mode = FrameRateMode.Auto,
            sdkInt = 33,
            isPowerSaveMode = false,
            isMotionActive = true,
            maxRefreshRateHz = 60f,
        )
        assertEquals(FrameRateVote.SystemDefault, standardPanel.vote)
        assertEquals(0f, standardPanel.preferredRefreshRateHz)
    }

    @Test
    fun classifiesModalRoutesAndClampsPredictiveEase() {
        assertTrue(KettuMotion.isModalRoute(AppRoute.NewSession(NewSessionTarget())))
        assertTrue(KettuMotion.isModalRoute(AppRoute.Search))
        assertTrue(KettuMotion.isModalRoute(AppRoute.AddComputer))
        assertFalse(KettuMotion.isModalRoute(AppRoute.Session(SessionRef("h", "s"))))
        assertFalse(KettuMotion.isModalRoute(AppRoute.You))

        assertEquals(0f, KettuMotion.predictiveBackEase(-0.2f))
        assertEquals(0.75f, KettuMotion.predictiveBackEase(0.5f), 0.0001f)
        assertEquals(1f, KettuMotion.predictiveBackEase(1.4f))
    }
}
