package eu.kanade.tachiyomi.data.extensionstore

import eu.kanade.domain.source.interactor.ToggleLanguage
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.data.backup.BackupPreferencePolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.core.common.preference.InMemoryPreferenceStore.InMemoryPreference
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

class SourceLanguageSeedingTest {
    private val selected = MutableStateFlow<Set<String>?>(null)
    private val automatic = MutableStateFlow<Set<String>?>(null)
    private val automaticKey = Preference.appStateKey("source_language_defaults")
    private var automaticWrites = 0
    private val source = start("zh")

    // Recreate preferences with a different process locale, keeping just the persisted values.
    private fun start(language: String) = SourcePreferences(object : PreferenceStore by InMemoryPreferenceStore() {
        override fun getStringSet(key: String, defaultValue: Set<String>): Preference<Set<String>> {
            val saved = when (key) {
                "source_languages" -> selected
                automaticKey -> automatic
                else -> error(key)
            }
            val initial = if (saved === selected) setOf("all", "en", language) else defaultValue
            return object : Preference<Set<String>> by InMemoryPreference(key, null, initial) {
                override fun isSet() = saved.value != null
                override fun get() = saved.value ?: initial
                override fun changes() = saved.map { it ?: initial }
                override fun delete() {
                    saved.value = null
                }
                override fun set(value: Set<String>) {
                    if (saved === automatic) automaticWrites++
                    saved.value = value
                }
            }
        }
    })

    @Test fun restartingWithAnotherLocaleRetainsImplicitLanguagesBeforeTheActivityStarts() {
        val italian = start("it").enabledLanguages()
        assertEquals(setOf("all", "en", "it"), italian.get())
        assertFalse(italian.isSet())
        val restarted = start("en")
        val earlyReader = restarted.enabledLanguages()
        assertEquals(italian.get(), earlyReader.get())
        restarted.onAppLanguageChanged("fr")
        assertEquals(setOf("all", "en", "it", "fr"), earlyReader.get())
        assertEquals(earlyReader.get(), start("en").enabledLanguages().get())
        assertFalse(earlyReader.isSet())
        assertFalse(BackupPreferencePolicy.isPortable(automaticKey))
    }

    @Test fun retainedObserversSeeLocaleChangesAndManualExclusionsImmediately() = runTest {
        val app = start("en")
        val preference = app.enabledLanguages()
        val observed = preference.stateIn(backgroundScope)
        testScheduler.runCurrent()
        app.onAppLanguageChanged("en")
        app.onAppLanguageChanged("")
        assertEquals(0, automaticWrites)
        app.onAppLanguageChanged("it")
        testScheduler.runCurrent()
        assertEquals(setOf("all", "en", "it"), observed.value)
        app.onAppLanguageChanged("en")
        app.onAppLanguageChanged("it")
        ToggleLanguage(app).await("it")
        app.onAppLanguageChanged("it")
        app.onAppLanguageChanged("de")
        testScheduler.runCurrent()
        assertEquals(setOf("all", "en"), observed.value)
        assertTrue(preference.isSet())
        assertEquals(observed.value, start("it").enabledLanguages().get())
        assertEquals(1, automaticWrites)
    }

    @Test fun selectingAndClearingTheSameDefaultLanguagesRefreshesHomeVisibility() = runTest {
        val preference = start("en").enabledLanguages()
        val original = preference.get()
        val choices = mutableListOf<Pair<Set<String>, Boolean>>()
        backgroundScope.launch { preference.changes().collect { choices.add(it to preference.isSet()) } }
        testScheduler.runCurrent()
        preference.set(original)
        testScheduler.runCurrent()
        preference.delete()
        testScheduler.runCurrent()
        assertEquals(listOf(original to false, original to true, original to false), choices)
    }

    @Test fun anExplicitSelectionIncludingAnEmptyOneNeverSeedsDefaults() {
        for (choice in listOf(emptySet(), setOf("de"))) {
            selected.value = choice
            val app = start("it")
            app.onAppLanguageChanged("fr")
            app.seedSourceSublanguages(sequenceOf("fr-CA"), "fr")
            assertEquals(choice, app.enabledLanguages().get())
            assertEquals(choice, selected.value)
        }
        assertEquals(0, automaticWrites)
    }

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
        val restarted = start("en")
        restarted.onAppLanguageChanged("fr")
        assertEquals(default + "zh-Hans" + "fr", restarted.enabledLanguages().get())
    }
}
