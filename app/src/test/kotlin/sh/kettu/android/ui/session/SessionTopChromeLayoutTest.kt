package sh.kettu.android.ui.session

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SessionTopChromeLayoutTest {

    @Test
    fun `resting top chrome height remains constant across todo drawer expand and collapse frames`() {
        val restingBasePx = 312
        val drawerFramesPx = listOf(0, 28, 96, 184, 260, 320, 240, 140, 44, 0)

        for (drawerPx in drawerFramesPx) {
            val totalChromePx = restingBasePx + drawerPx
            assertEquals(
                restingBasePx,
                computeRestingTopChromeHeightPx(
                    totalChromeHeightPx = totalChromePx,
                    transientOverlayHeightPx = drawerPx,
                ),
            )
        }
    }

    @Test
    fun `resting top chrome height reflects sibling banners while drawer stays expanded`() {
        val baseWithoutStatusPx = 312
        val statusStripPx = 92
        val expandedDrawerPx = 280

        assertEquals(
            baseWithoutStatusPx + statusStripPx,
            computeRestingTopChromeHeightPx(
                totalChromeHeightPx = baseWithoutStatusPx + statusStripPx + expandedDrawerPx,
                transientOverlayHeightPx = expandedDrawerPx,
            ),
        )
    }

    @Test
    fun `resting top chrome height clamps negative or oversize overlay values safely`() {
        assertEquals(312, computeRestingTopChromeHeightPx(312, -16))
        assertEquals(0, computeRestingTopChromeHeightPx(120, 400))
        assertEquals(0, computeRestingTopChromeHeightPx(0, 0))
    }
}
