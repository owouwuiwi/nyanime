package eu.kanade.tachiyomi.data.extensionstore

import eu.kanade.domain.source.service.SourcePreferences
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore.InMemoryPreference
import tachiyomi.core.common.preference.PreferenceStore

class SourceLanguageSeedingTest {
    private val languages = InMemoryPreference("source_languages", null, setOf("all", "en", "zh"))
    private val source = SourcePreferences(mockk<PreferenceStore> {
        every { getStringSet("source_languages", any()) } returns languages
    })

    @Test fun firstCatalogueDoesNotReplaceALanguageChosenAfterManagerStartup() {
        source.enabledLanguages().set(setOf("all", "en", "it"))
        source.seedSourceSublanguages(sequenceOf("en", "zh-Hans", "zh-Hant"), deviceLanguage = "zh")
        assertEquals(setOf("all", "en", "it"), source.enabledLanguages().get())
    }

    @Test fun aCatalogueWithNoRegionalVariantsLeavesDefaultsForTheNextCatalogue() {
        val default = source.enabledLanguages().get()
        source.seedSourceSublanguages(sequenceOf("en", "zh"), deviceLanguage = "zh")
        assertFalse(source.enabledLanguages().isSet())
        source.seedSourceSublanguages(sequenceOf("zh-Hans", "en-GB"), deviceLanguage = "zh")
        assertEquals(default + "zh-Hans", source.enabledLanguages().get())
    }
}
