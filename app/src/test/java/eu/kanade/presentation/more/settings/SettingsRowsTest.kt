package eu.kanade.presentation.more.settings

import kotlinx.collections.immutable.persistentListOf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

class SettingsRowsTest {
    @Test
    fun `translated titles do not change preference identity`() {
        fun rows(title: String) = listOf(
            Preference.PreferenceItem.TextPreference(title, searchId = "download-speed"),
            Preference.PreferenceItem.TextPreference(title, searchId = "playback-speed"),
        ).toSettingsRows()

        assertEquals(rows("Speed").map { it.id }, rows("Velocità").map { it.id })
        assertNotEquals(rows("Speed").first().id, rows("Speed").last().id)
    }

    @Test
    fun `disabled group does not shift the target position or identifier`() {
        fun rows(groupEnabled: Boolean) = listOf(
            Preference.PreferenceGroup(
                title = "Group",
                enabled = groupEnabled,
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.TextPreference("Speed", searchId = "speed"),
                ),
            ),
            Preference.PreferenceItem.TextPreference("Speed", searchId = "speed"),
        ).toSettingsRows()

        val visible = rows(true)
        val hidden = rows(false)
        assertEquals(4, visible.size)
        assertEquals(1, hidden.size)
        assertEquals(visible.last().id, hidden.single().id)
    }
}
