package eu.kanade.tachiyomi.data.extensionstore

import eu.kanade.presentation.browse.store.StoreEntryUi
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.extension.InstallStep
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StoreEntryUiTest {
    private val available = StoreEntry(
        id = "qa-id", packageName = "example.store.fixture", name = "Fixture",
        medium = StoreMedium.MANGA, ready = false, languages = setOf("en"), version = "1.4",
        repository = null, repositoryName = null, action = StoreAction.INSTALL, installed = false,
    )

    @Test fun androidHandoffAndCancellationAreDifferentFromAnImportFailure() {
        val ui = StoreEntryUi(
            available, InstallStep.Installing, StoreInstallMode.SYSTEM,
            androidRequired = false, outcome = StoreInstallOutcome.AWAITING_ANDROID,
        )
        assertEquals(R.string.store_confirm_in_android, ui.statusLabel)
        assertFalse(ui.actionEnabled)
        val cancelled = ui.copy(step = InstallStep.Idle, outcome = StoreInstallOutcome.ANDROID_CANCELLED)
        assertEquals(R.string.store_android_install_cancelled, cancelled.statusLabel)
        assertEquals(R.string.store_retry, cancelled.actionLabel)
        assertTrue(cancelled.actionEnabled)
        val fallback = cancelled.copy(step = InstallStep.Error, outcome = null, androidRequired = true)
        assertEquals(R.string.store_system_only, fallback.statusLabel)
        assertEquals(R.string.store_install_on_android, fallback.actionLabel)
        val androidFailed = fallback.copy(outcome = StoreInstallOutcome.FAILED)
        assertEquals(R.string.store_package_install_failed, androidFailed.statusLabel)
        assertEquals(R.string.store_retry, androidFailed.actionLabel)
    }

    @Test fun previousVersionCopyOnlyAppearsOnAFailedUpdateWithInstalledVersion() {
        val ui = StoreEntryUi(available, InstallStep.Error, StoreInstallMode.PRIVATE, androidRequired = false)
        assertEquals(R.string.store_package_install_failed, ui.statusLabel)
        val installed = available.copy(action = StoreAction.UPDATE, installed = true)
        assertEquals(R.string.package_update_failed, ui.copy(entry = installed).statusLabel)
        assertEquals(
            R.string.store_needs_approval,
            ui.copy(entry = installed.copy(action = StoreAction.TRUST)).statusLabel,
        )
    }

    @Test fun discardingSearchFiltersDoesNotMoveInstalledEntriesIntoDiscover() {
        val installed = available.copy(id = "installed", installed = true, action = StoreAction.TRUST)
        val entries = listOf(available, installed)
        fun select(shelf: StoreShelf, query: String) = StorePresentation.select(
            entries, shelf, null, StoreActivation.ALL, query, setOf("en"), false,
        )
        assertEquals(listOf(available), select(StoreShelf.DISCOVER, ""))
        assertEquals(listOf(installed), select(StoreShelf.OWNED, ""))
        assertTrue(select(StoreShelf.DISCOVER, "missing").isEmpty())
    }
}
