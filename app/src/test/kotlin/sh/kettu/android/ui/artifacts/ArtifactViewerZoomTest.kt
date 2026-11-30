package sh.kettu.android.ui.artifacts

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ArtifactViewerZoomTest {

    @Test
    fun `stripAuthorViewportMeta removes restrictive author viewport tags case-insensitively`() {
        val raw = """
            <!doctype html>
            <html>
            <head>
              <META NAME="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
              <title>Demo</title>
            </head>
            <body>hi</body>
            </html>
        """.trimIndent()

        val stripped = stripAuthorViewportMeta(raw)

        assertFalse(stripped.contains("user-scalable=no"), "Author viewport meta should be stripped")
        assertTrue(stripped.contains("<title>Demo</title>"), "Other head elements should be preserved")
    }

    @Test
    fun `buildArtifactViewportContent fits 1024px desktop overview to phone width and enables zoom`() {
        val content = buildArtifactViewportContent(desktopWidth = 1024, screenWidthDp = 412f)

        assertTrue(content.contains("width=1024"))
        assertTrue(content.contains("initial-scale=0.4023"))
        assertTrue(content.contains("minimum-scale=0.2"))
        assertTrue(content.contains("maximum-scale=5.0"))
        assertTrue(content.contains("user-scalable=yes"))
    }

    @Test
    fun `buildArtifactViewportContent keeps pinch zoom enabled in mobile reflow mode`() {
        val content = buildArtifactViewportContent(desktopWidth = null, screenWidthDp = 412f)

        assertTrue(content.contains("width=device-width"))
        assertTrue(content.contains("initial-scale=1.0"))
        assertTrue(content.contains("minimum-scale=0.5"))
        assertTrue(content.contains("maximum-scale=5.0"))
        assertTrue(content.contains("user-scalable=yes"))
    }
}
