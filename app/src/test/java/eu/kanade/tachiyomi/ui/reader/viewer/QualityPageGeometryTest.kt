package eu.kanade.tachiyomi.ui.reader.viewer

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class QualityPageGeometryTest {
    @Test
    fun `native page coordinates stay unchanged`() {
        val geometry = checkNotNull(QualityPageGeometry.resolve(600, 960, 600, 960, sampledByRenderer = false))

        assertEquals(192f, geometry.sourceX(192f))
        assertEquals(384f, geometry.renderedY(384))
        assertEquals(1.75f, geometry.sourceScale(1.75f))
    }

    @Test
    fun `sampled webtoon maps both page edges even when axes round differently`() {
        val geometry = checkNotNull(QualityPageGeometry.resolve(3301, 7201, 1651, 3600, sampledByRenderer = true))

        assertEquals(3301f, geometry.sourceX(1651f), .001f)
        assertEquals(7201f, geometry.sourceY(3600f), .001f)
        assertEquals(1651f, geometry.renderedX(3301), .001f)
        assertEquals(3600f, geometry.renderedY(7201), .001f)
        assertEquals(.5f, geometry.sourceScale(1f), .001f)
    }

    @Test
    fun `only consistent decoder sampling enables a mismatched size`() {
        assertNotNull(QualityPageGeometry.resolve(4099, 6999, 1025, 1750, sampledByRenderer = true))
        assertNull(QualityPageGeometry.resolve(3301, 7201, 1651, 3600, sampledByRenderer = false))
        assertNull(QualityPageGeometry.resolve(3301, 7201, 1651, 3300, sampledByRenderer = true))
        assertNull(QualityPageGeometry.resolve(3301, 7201, 7201, 3301, sampledByRenderer = true))
        assertNull(QualityPageGeometry.resolve(0, 960, 600, 960, sampledByRenderer = true))
    }
}
