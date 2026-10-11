package eu.kanade.tachiyomi.data.coil

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ArtworkDiskCacheTest {
    @Test
    fun budgetIsProportionalToFreeSpaceAndBounded() {
        val mib = 1024L * 1024L
        val gib = 1024L * mib
        assertEquals(mib, artworkDiskCacheBudget(0L))
        assertEquals(400L * mib, artworkDiskCacheBudget(10_000L * mib))
        assertEquals(2L * gib, artworkDiskCacheBudget(500L * gib))
    }
}
