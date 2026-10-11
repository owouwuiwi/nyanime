package eu.kanade.presentation.browse.store

import androidx.annotation.StringRes
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.extensionstore.StoreAction
import eu.kanade.tachiyomi.data.extensionstore.StoreEntry
import eu.kanade.tachiyomi.data.extensionstore.StoreInstallMode
import eu.kanade.tachiyomi.data.extensionstore.StoreInstallOutcome
import eu.kanade.tachiyomi.data.extensionstore.StoreMedium
import eu.kanade.tachiyomi.extension.InstallStep
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension

/** The same status and next action drive the Store row, details, and install review. */
internal data class StoreEntryUi(
    val entry: StoreEntry,
    val step: InstallStep?,
    val mode: StoreInstallMode,
    val androidRequired: Boolean,
    val changing: Boolean = false,
    val outcome: StoreInstallOutcome? = null,
) {
    private val androidHandoff get() = outcome == StoreInstallOutcome.AWAITING_ANDROID
    private val androidCancelled get() = outcome == StoreInstallOutcome.ANDROID_CANCELLED
    val downloading get() = step == InstallStep.Pending || step == InstallStep.Downloading
    val busy get() = downloading || step == InstallStep.Installing || changing || androidHandoff
    val needsAndroid get() = !entry.installed && !entry.canImport || androidRequired
    val failed get() = outcome == StoreInstallOutcome.FAILED ||
        (step == InstallStep.Error && !androidRequired)
    val needsApproval get() = entry.action == StoreAction.TRUST || entry.requiresBridgeScopeReview

    @get:StringRes
    val statusLabel: Int? get() = when {
        changing -> R.string.store_changing_activation
        androidHandoff -> R.string.store_confirm_in_android
        downloading -> R.string.store_download_in_progress
        step == InstallStep.Installing -> R.string.store_installing
        androidCancelled -> R.string.store_android_install_cancelled
        needsApproval -> R.string.store_needs_approval
        failed && entry.installed && entry.action == StoreAction.UPDATE -> R.string.package_update_failed
        failed -> R.string.store_package_install_failed
        !entry.addonHostCompatible && entry.action in setOf(StoreAction.INSTALL, StoreAction.UPDATE) ->
            R.string.addon_host_unavailable
        needsAndroid -> R.string.store_system_only
        entry.installed && !entry.enabled -> R.string.store_inactive
        entry.installed && entry.action != StoreAction.UPDATE -> R.string.package_ready
        else -> null
    }

    @get:StringRes
    val actionLabel: Int get() = when {
        downloading -> R.string.store_cancel_download
        busy -> statusLabel ?: R.string.store_installing
        entry.requiresBridgeScopeReview -> R.string.store_bridge_scope_review
        entry.action == StoreAction.TRUST -> R.string.store_approve
        entry.installed && !entry.enabled -> R.string.store_activate
        failed || androidCancelled -> R.string.store_retry
        androidRequired -> R.string.store_install_on_android
        entry.action == StoreAction.INSTALL -> installLabel(mode)
        entry.action == StoreAction.OPEN -> openLabel()
        entry.action == StoreAction.UPDATE -> R.string.store_update
        else -> R.string.store_manage
    }

    val actionEnabled get() = downloading || (!busy &&
        (entry.addonHostCompatible || entry.action !in setOf(StoreAction.INSTALL, StoreAction.UPDATE)))

    @StringRes
    private fun openLabel(): Int {
        if (entry.medium != StoreMedium.ANIME && entry.medium != StoreMedium.MANGA) return R.string.store_open
        val anime = (entry.anime as? AnimeExtension.Installed)?.sources.orEmpty()
        val manga = (entry.manga as? MangaExtension.Installed)?.sources.orEmpty()
        return when (anime.size + manga.size) {
            0 -> R.string.detail_details
            1 -> R.string.store_open_source
            else -> R.string.store_choose_source
        }
    }

    companion object {
        @StringRes
        fun installLabel(mode: StoreInstallMode, approve: Boolean = false): Int = when (mode) {
            StoreInstallMode.PRIVATE -> if (approve) R.string.store_approve_add else R.string.store_add_to_nyanime
            StoreInstallMode.SYSTEM -> if (approve) R.string.store_approve_install_android else R.string.store_install_on_android
        }
    }
}
