package eu.kanade.tachiyomi.data.interests

import eu.kanade.domain.base.BasePreferences
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference

class InterestOptInTest {
    private val source = InterestKey.source(InterestMedia.MANGA, 31)
    private val saved = InterestSignal(InterestMedia.MANGA, 7, 31, listOf("Adventure"), 30, 40, true)

    private fun read(text: String) = InterestStore.Settings.decode(text.encodeToByteArray())

    private fun persisted(settings: InterestPreferences): InterestPreferences {
        val text = Json.encodeToString(InterestPreferences.serializer(), settings)
        assertTrue(text.contains("\"enabled\":${settings.enabled}"))
        val restored = read(text)
        assertFalse(restored.unavailable)
        assertEquals(settings, restored.preferences)
        return restored.preferences
    }

    @Test
    fun freshAndLoadingStatesNeverPersonalizeHome() {
        assertFalse(HomeInterestState.Loading.enabled)
        assertFalse(HomeInterestState.Loading.personalized)
        assertFalse(HomeInterestState().personalized)
        val fresh = InterestStore.Settings()
        assertEquals(fresh, read("{}"))
        assertFalse(persisted(fresh.preferences).enabled)
        assertFalse(persisted(fresh.preferences.clear(50)).enabled)
        assertEquals(InterestProfile.Empty, InterestProfile.build(listOf(saved), fresh.preferences, 80))
    }

    @Test
    fun legacyRulesAndResetDatesStayDormantUntilOptIn() {
        val rule = """{"key":{"media":"MANGA","kind":"SOURCE","value":"31"},"choice":"EXCLUDE"}"""
        val old = read("""{"rules":[$rule],"after":20}""")
        assertFalse(old.unavailable)
        assertFalse(old.preferences.enabled)
        assertEquals(20L, old.preferences.after)
        assertEquals(listOf(InterestRule(source, InterestChoice.EXCLUDE)), old.preferences.rules)
        assertFalse(read("""{"after":20}""").preferences.enabled)
        assertFalse(read("""{"rules":[$rule]}""").preferences.enabled)
        assertEquals(InterestProfile.Empty, InterestProfile.build(listOf(saved), old.preferences, 60))

        val resumed = persisted(old.preferences.setEnabled(true, 60))
        assertEquals(60L, resumed.after)
        assertEquals(old.preferences.rules, resumed.rules)
        val profile = InterestProfile.build(listOf(saved), resumed, 80)
        assertTrue(profile.known.isEmpty())
        assertEquals(InterestChoice.EXCLUDE, profile.topics.getValue(source).choice)
        assertEquals(0, profile.topics.getValue(source).works)
    }

    @Test
    fun explicitStatesSurviveRestartAndOnlyNewActivityCounts() {
        assertTrue(read("""{"enabled":true,"after":20,"extra":1}""").preferences.enabled)
        val disabled = persisted(read("""{"enabled":false}""").preferences)
        assertFalse(disabled.enabled)
        val active = persisted(disabled.setEnabled(true, 40))
        assertEquals(InterestProfile.Empty, InterestProfile.build(listOf(saved), active, 50))
        val newer = saved.copy(engagedAt = 41)
        assertEquals(1, InterestProfile.build(listOf(newer), active, 50).known.size)
        val paused = persisted(active.setEnabled(false, 50))
        assertFalse(paused.enabled)
        assertEquals(40L, paused.after)
        assertFalse(persisted(paused.clear(55)).enabled)
    }

    @Test
    fun corruptSettingsNeverEnableLearning() {
        val invalid = listOf(
            "{",
            "[]",
            """{"enabled":"true"}""",
            """{"enabled":null}""",
            """{"enabled":1}""",
            """{"enabled":true,"rules":[{}]}""",
            """{"enabled":true,"after":-1}""",
        )
        for (text in invalid) assertEquals(InterestStore.Settings.Unavailable, read(text))
        val damaged = """{"enabled":true,"extra":"x"}""".encodeToByteArray()
        damaged[damaged.lastIndex - 2] = 0xff.toByte()
        assertEquals(InterestStore.Settings.Unavailable, InterestStore.Settings.decode(damaged))
    }

    @Test
    fun disabledStateSkipsBothLibraryQueries() = runBlocking {
        val store = mockk<InterestStore> {
            every { settings } returns flowOf(InterestStore.Settings())
        }
        val incognito = mockk<Preference<Boolean>> {
            every { changes() } returns flowOf(false)
        }
        val base = mockk<BasePreferences> {
            every { incognitoMode() } returns incognito
        }
        val signals = mockk<LocalInterestSignals>()
        val manager = HomeInterests(store, base, signals)
        val state = withTimeout(5_000) { manager.state.first { !it.loading } }
        assertEquals(HomeInterestState.Inactive, state)
        verify(exactly = 0) { signals.observe(any(), any()) }
    }
}
