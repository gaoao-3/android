package sh.kettu.android.ui.common

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import sh.kettu.android.ui.session.buildMediaReadCandidatePaths
import sh.kettu.android.ui.session.guessImageMimeType
import sh.kettu.android.ui.session.isImageFilePath

/**
 * Unit tests for full-screen edge-to-edge image viewer dialog properties, zoom/pan clamping,
 * double-tap zoom toggling, pull-to-dismiss thresholds, and page memory eviction windows.
 */
class ImageViewerStateTest {

    @Test
    fun `full screen viewer dialog disables platform default width and decorFitsSystemWindows`() {
        assertFalse(FULL_SCREEN_VIEWER_DIALOG_PROPERTIES.usePlatformDefaultWidth)
        assertFalse(FULL_SCREEN_VIEWER_DIALOG_PROPERTIES.decorFitsSystemWindows)
        assertTrue(FULL_SCREEN_VIEWER_DIALOG_PROPERTIES.dismissOnBackPress)
        assertFalse(FULL_SCREEN_VIEWER_DIALOG_PROPERTIES.dismissOnClickOutside)
    }

    @Test
    fun `clampViewerOffset resets at 1x and clamps pan bounds when zoomed`() {
        val viewport = IntSize(width = 1000, height = 2000)

        assertEquals(Offset.Zero, clampViewerOffset(Offset(200f, -300f), scale = 1f, viewportSize = viewport))

        // At 2x scale, max horizontal pan is 500px and max vertical pan is 1000px.
        assertEquals(
            Offset(500f, -1000f),
            clampViewerOffset(Offset(900f, -1400f), scale = 2f, viewportSize = viewport),
        )
        assertEquals(
            Offset(-250f, 300f),
            clampViewerOffset(Offset(-250f, 300f), scale = 2f, viewportSize = viewport),
        )
    }

    @Test
    fun `toggleViewerZoom zooms in around tap point and resets back to 1x`() {
        val viewport = IntSize(width = 1000, height = 2000)

        val zoomed = toggleViewerZoom(currentScale = 1f, tapOffset = Offset(750f, 500f), viewportSize = viewport)
        assertEquals(2.5f, zoomed.scale)
        assertEquals(-375f, zoomed.offset.x)
        assertEquals(750f, zoomed.offset.y)

        val reset = toggleViewerZoom(currentScale = zoomed.scale, tapOffset = Offset(500f, 1000f), viewportSize = viewport)
        assertEquals(1f, reset.scale)
        assertEquals(Offset.Zero, reset.offset)
    }

    @Test
    fun `shouldDismissViewerDrag triggers only after passing downward threshold`() {
        assertFalse(shouldDismissViewerDrag(dragY = -100f, thresholdPx = 300f))
        assertFalse(shouldDismissViewerDrag(dragY = 299f, thresholdPx = 300f))
        assertTrue(shouldDismissViewerDrag(dragY = 300f, thresholdPx = 300f))
        assertTrue(shouldDismissViewerDrag(dragY = 450f, thresholdPx = 300f))
    }

    @Test
    fun `viewerPagesToKeep retains only nearby pages around current index`() {
        assertEquals(IntRange.EMPTY, viewerPagesToKeep(currentPage = 0, pageCount = 0))
        assertEquals(0..2, viewerPagesToKeep(currentPage = 0, pageCount = 10))
        assertEquals(3..7, viewerPagesToKeep(currentPage = 5, pageCount = 10))
        assertEquals(7..9, viewerPagesToKeep(currentPage = 9, pageCount = 10))
    }

    @Test
    fun `detects image file paths and builds ordered media read candidates`() {
        assertTrue(isImageFilePath("/tmp/screen_smart_scheduler_todo.png"))
        assertTrue(isImageFilePath("photo.HEIC"))
        assertTrue(isImageFilePath("shot.avif"))
        assertFalse(isImageFilePath("SessionScreen.kt"))
        assertEquals("image/jpeg", guessImageMimeType("pic.JPG"))
        assertEquals("image/webp", guessImageMimeType("pic.webp"))

        val extUrl = "file:///home/hina/.gemini/antigravity-cli/brain/14ff9ce6/scratch/screen_smart_scheduler_todo.png"
        val extDecoded = "/home/hina/.gemini/antigravity-cli/brain/14ff9ce6/scratch/screen_smart_scheduler_todo.png"
        val extCandidates = buildMediaReadCandidatePaths(
            url = extUrl,
            decodedPath = extDecoded,
            projectFolder = "/home/hina/数据盘/projects/kettu-android",
        )
        assertEquals(extDecoded, extCandidates.first())
        assertTrue(extUrl in extCandidates)

        val cjkUrl = "file:///home/hina/%E6%95%B0%E6%8D%AE%E7%9B%98/projects/kettu-android/docs/demo.png#L1"
        val cjkDecoded = "/home/hina/数据盘/projects/kettu-android/docs/demo.png"
        val cjkCandidates = buildMediaReadCandidatePaths(
            url = cjkUrl,
            decodedPath = cjkDecoded,
            projectFolder = "/home/hina/数据盘/projects/kettu-android",
        )
        assertEquals("docs/demo.png", cjkCandidates.first())
        assertTrue(cjkDecoded in cjkCandidates)
        assertTrue("/home/hina/%E6%95%B0%E6%8D%AE%E7%9B%98/projects/kettu-android/docs/demo.png" in cjkCandidates)
    }
}
