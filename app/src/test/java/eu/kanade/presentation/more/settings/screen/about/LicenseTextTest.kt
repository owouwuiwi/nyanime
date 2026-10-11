package eu.kanade.presentation.more.settings.screen.about

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LicenseTextTest {
    @Test
    fun largeNoticesKeepAllOriginalTextIncludingTheLastLine() {
        val raw = "  Copyright <year> & <owner> ©\t | Terms apply.  \r\n".repeat(50_000) + "End of notice"
        val blocks = LicenseText("NOTICE", raw).blocks()
        assertTrue(raw.length > 2_250_000)
        assertTrue(blocks.all { it.end - it.start in 1..LicenseText.MAX_CHARS })
        assertTrue(blocks.all { it.text().count { char -> char == '\n' } <= LicenseText.MAX_LINES })
        assertTrue(blocks.joinToString("") { it.text() } == raw)
        assertEquals(blocks.lastIndex, blocks.matchingLicenseBlocks("END OF NOTICE").single().block)
    }

    @Test
    fun unbrokenLinesDoNotSplitUnicodePairsOrWindowsLineEndings() {
        val prefix = "A".repeat(LicenseText.MAX_CHARS - 1)
        for (middle in listOf("\uD83C\uDFAC", "\r\n")) {
            val text = prefix + middle + prefix
            val blocks = LicenseText("Terms", text).blocks()
            assertTrue(blocks.none { it.text().last().isHighSurrogate() || it.text().endsWith('\r') })
            assertEquals(text, blocks.joinToString("") { it.text() })
        }
    }

    @Test
    fun aQueryCanCrossAVisualBoundaryAndBothHalvesAreHighlighted() {
        val prefix = "x".repeat(LicenseText.MAX_CHARS - 2)
        val blocks = LicenseText("Terms", prefix + "TeSt!").blocks()
        assertEquals(listOf(LicenseMatch(0, prefix.length)), blocks.matchingLicenseBlocks("test"))
        assertEquals(listOf(prefix.length..prefix.length + 1), blocks[0].highlights("TEST"))
        assertEquals(listOf(0..1), blocks[1].highlights("test"))
    }

    @Test
    fun searchResetsBetweenFilesAndJumpsOncePerMatchingSection() {
        val first = LicenseText("NOTICE", "Term term\none file").blocks()
        val second = LicenseText("LICENSE", "another file with terms").blocks()
        val blocks = first + second
        assertEquals(listOf(0, 1), blocks.matchingLicenseBlocks("term").map { it.block })
        assertEquals(2, first.single().highlights("term").size)
        assertTrue(blocks.matchingLicenseBlocks("fileanother").isEmpty())
        assertTrue(blocks.matchingLicenseBlocks("  ").isEmpty())
        assertTrue(blocks.matchingLicenseBlocks("absent").isEmpty())
        assertTrue(LicenseText("Empty", "").blocks().isEmpty())
    }

    @Test
    fun aLongFirstSectionAccountsForItsHeadingAndWrappedLinesAboveTheHit() {
        val text = "Apache License\n" +
            "A long paragraph about distribution. ".repeat(21) +
            "The copyright owner or the copyright holder."
        val blocks = LicenseText("LICENSE", text).blocks()
        val match = blocks.matchingLicenseBlocks("COPYRIGHT").single()
        assertEquals(0, match.block)
        assertEquals(text.indexOf("copyright"), match.offset)
        // Simulate the measured line in a section taller than the keyboard-adjusted viewport.
        val offset = licenseMatchScrollOffset(
            itemHeight = 2_280,
            textHeight = 2_100,
            lineTop = 1_320,
            lineBottom = 1_380,
            viewportHeight = 930,
        )
        assertEquals(1_440, offset)
        assertEquals(60, 180 + 1_320 - offset)
    }

    @Test
    fun matchingLineStaysVisibleWithLargeFontsAndANarrowReadingArea() {
        for (height in listOf(12, 58, 119, 240)) {
            for (viewport in listOf(height, height + 1, height * 2, height * 12)) {
                for (heading in listOf(0, height * 3)) {
                    for (lineTop in listOf(0, height, 45 * height)) {
                        val offset = licenseMatchScrollOffset(
                            itemHeight = height * 46 + heading,
                            textHeight = height * 46,
                            lineTop = lineTop,
                            lineBottom = lineTop + height,
                            viewportHeight = viewport,
                        )
                        val top = heading + lineTop - offset
                        assertTrue(offset >= 0)
                        assertTrue(top in 0..height)
                        assertTrue(top + height <= viewport)
                    }
                }
            }
        }
        // If a line is taller than the viewport, its start is still visible.
        assertEquals(460, licenseMatchScrollOffset(900, 840, 400, 520, 80))
    }

    @Test
    fun aDelayedJumpDoesNotOverrideManualReadingOrAnActiveScroll() {
        val origin = LicenseReadingPosition(firstItem = 7, scrollOffset = 48, scrolling = false)
        assertTrue(origin.stillAt(origin.copy()))
        assertFalse(origin.stillAt(origin.copy(scrollOffset = 50)))
        assertFalse(origin.stillAt(origin.copy(firstItem = 10)))
        assertFalse(origin.stillAt(origin.copy(scrolling = true)))
        val moving = origin.copy(scrolling = true)
        assertFalse(moving.stillAt(moving))
        assertFalse(moving.stillAt(origin))
    }

    @Test
    fun theOriginalAddressSurvivesAVisualWrapAndSurroundingPunctuation() {
        val address = "https://example.invalid/" + "a".repeat(2_100) + "_(work)"
        val blocks = LicenseText("Terms", "($address).").blocks()
        assertTrue(blocks.size >= 3)
        assertTrue(blocks.all { it.links.single().url == address })
        assertFalse(blocks.last().text().isEmpty())
    }

    @Test
    fun onlyExplicitWebLinksAreActionable() {
        val valid = "https://example.invalid/license?a=1&b=2#section"
        assertEquals(valid, licenseWebsite(" $valid "))
        assertNull(licenseWebsite("file:///private.txt"))
        assertNull(licenseWebsite("javascript:alert(1)"))
        assertNull(licenseWebsite("https://missing host/"))
        assertNull(licenseWebsite("https://name@example.invalid/file"))
        assertNull(licenseWebsite(null))
    }
}
