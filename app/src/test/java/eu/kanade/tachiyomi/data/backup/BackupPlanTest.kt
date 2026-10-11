package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BackupPlanTest {
    private val partial = BackupOptions(libraryEntries = false, history = false)

    @Test
    fun firstExportAlwaysIncludesAllSettingsAndApksEvenOnNativeRetry() {
        for (includeApks in listOf(false, true)) {
            val first = checkNotNull(
                BackupPlan.resolve(
                    complete = false,
                    automatic = false,
                    firstOnly = true,
                    options = partial.copy(privateSettings = false, extensions = includeApks),
                    format = BackupFormat.NYABK,
                    nextArtwork = { error("random first artwork") },
                ),
            )
            assertEquals(BackupFormat.BEYOND_CODE, first.format)
            assertEquals(10, first.artwork)
            assertTrue(first.first)
            assertFalse(first.useNativeEncoder(retry = false))
            assertTrue(first.useNativeEncoder(retry = true))
            assertTrue(first.options.privateSettings)
            assertTrue(first.options.extensions)
            assertEquals(BackupOptions.complete(), first.options)
        }
    }

    @Test
    fun periodicAndManualDefaultsIncludeEveryOptionInBothFormats() {
        val full = BackupOptions.complete()
        assertTrue(full.asBooleanArray().all { it })
        assertEquals(full, BackupOptions.publicBackup())
        val defaults = BackupOptions.forRequest(null)
        for (requested in BackupFormat.entries) {
            for (automatic in listOf(false, true)) {
                val plan = checkNotNull(BackupPlan.resolve(true, automatic, false, defaults, requested) { 2 })
                assertEquals(full, plan.options)
                assertEquals(if (automatic) BackupFormat.BEYOND_CODE else requested, plan.format)
            }
        }
    }

    @Test
    fun queuedSelectionsRetainBothOptInsAndOptOuts() {
        for (privateSettings in listOf(false, true)) {
            for (extensions in listOf(false, true)) {
                val selected = partial.copy(privateSettings = privateSettings, extensions = extensions)
                val options = BackupOptions.forRequest(selected.asBooleanArray())
                for (format in BackupFormat.entries) {
                    val plan = checkNotNull(BackupPlan.resolve(true, false, false, options, format) { 2 })
                    assertEquals(selected, plan.options)
                }
            }
        }
    }

    @Test
    fun automaticDoesNotClaimFirstExportAndCompletedOnboardingCannotRepeat() {
        val noArt: () -> Int = { error("no image expected") }
        assertNull(BackupPlan.resolve(false, true, false, partial, BackupFormat.BEYOND_CODE, noArt))
        assertNull(BackupPlan.resolve(false, false, false, partial, BackupFormat.NYABK, noArt))
        assertNull(BackupPlan.resolve(false, false, false, partial, BackupFormat.BEYOND_CODE, noArt))
        assertNull(BackupPlan.resolve(true, false, true, partial, BackupFormat.BEYOND_CODE, noArt))
    }

    @Test
    fun laterManualHonorsFormatAndSelectionAndAutomaticUsesPng() {
        val legacy = checkNotNull(BackupPlan.resolve(true, false, false, partial, BackupFormat.NYABK) { error("art") })
        assertEquals(BackupPlan(partial, BackupFormat.NYABK, -1, false), legacy)
        val automatic = BackupPlan.resolve(true, true, false, partial, BackupFormat.NYABK) { 2 }
        val image = BackupPlan.resolve(true, false, false, partial, BackupFormat.BEYOND_CODE) { 2 }
        assertEquals(BackupPlan(partial, BackupFormat.BEYOND_CODE, 2, false), image)
        assertEquals(image, automatic)
        assertFalse(checkNotNull(image).useNativeEncoder(retry = true))
    }
}
