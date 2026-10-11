package eu.kanade.tachiyomi.ui.more

import eu.kanade.presentation.more.UpdateNoteCategory
import eu.kanade.presentation.more.UpdateNoteGroup
import eu.kanade.presentation.more.UpdateVersionNotes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class InstalledUpdateTimelineTest {
    @Test
    fun `offline upgrade includes each newer published release and the installed target`() {
        val archive = listOf(
            notes("0.84.0.3", "Draft notes"),
            notes("0.84.0.4", "Latest notes"),
            notes("0.84.0.1", "Already seen"),
            notes("0.84.0.2", "Published preview"),
            notes("0.84.0.5", "Future release"),
        )
        val inventory = listOf(
            "323\t0.84.0.1\trecommended",
            "324\t0.84.0.2\tpreview",
            "327\t0.84.0.5\trecommended",
            "not-a-row",
        )
        val result = installedUpdateTimeline(
            archive,
            inventory,
            fromVersionCode = 323,
            installedCode = 326,
            installedVersion = "0.84.0.4",
        )
        assertEquals(listOf("0.84.0.4", "0.84.0.2"), result.map { it.version })
        assertEquals(listOf("Latest notes", "Published preview"), result.map { it.groups.single().markdown })
        assertTrue(result.last().prerelease)
    }

    @Test
    fun `missing inventory still shows the exact destination notes`() {
        val release = notes("0.84.0.4", "Latest notes")
        assertEquals(
            listOf(release),
            installedUpdateTimeline(listOf(notes("0.84.0.2", "Other release"), release), emptyList(), 323, 326, "0.84.0.4"),
        )
    }

    private fun notes(version: String, markdown: String) = UpdateVersionNotes(
        version,
        null,
        listOf(UpdateNoteGroup(UpdateNoteCategory.FIXES, markdown)),
    )
}
