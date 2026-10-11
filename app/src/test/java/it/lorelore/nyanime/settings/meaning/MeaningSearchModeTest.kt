package it.lorelore.nyanime.settings.meaning

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MeaningSearchModeTest {
    @Test
    fun aMissingModelNeverStartsADownloadOrEnablesSemanticSearch() {
        for (preference in listOf(null, "GEMMA", "AUTOMATIC", "NANO", "TEXT", "unknown")) {
            assertEquals(MeaningSearchMode.TEXT, MeaningSearchMode.resolve(preference, installed = false))
        }
    }

    @Test
    fun onlyExistingCompatiblePreferencesEnableAnInstalledModel() {
        for (preference in listOf(null, "TEXT", "NANO", "unknown")) {
            assertEquals(MeaningSearchMode.TEXT, MeaningSearchMode.resolve(preference, installed = true))
        }
        for (preference in listOf("GEMMA", "AUTOMATIC")) {
            assertEquals(MeaningSearchMode.GEMMA, MeaningSearchMode.resolve(preference, installed = true))
        }
    }
}
