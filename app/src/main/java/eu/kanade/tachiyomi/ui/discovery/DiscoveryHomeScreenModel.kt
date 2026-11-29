package eu.kanade.tachiyomi.ui.discovery

import android.app.Application
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.navigation.StateScreenModel
import eu.kanade.presentation.navigation.screenModelScope
import eu.kanade.tachiyomi.data.discovery.ExtensionHomeRegistry
import eu.kanade.tachiyomi.data.discovery.MangaHomeRegistry
import it.lorelore.nyanime.novel.NovelStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tachiyomi.domain.discovery.SourceHomeListing
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Observes installed source capabilities only; it never loads the optional Home or its remote feeds. */
class DiscoveryHomeScreenModel(
    registry: ExtensionHomeRegistry = Injekt.get(),
    mangaRegistry: MangaHomeRegistry = Injekt.get(),
) : StateScreenModel<DiscoveryHomeAvailability>(DiscoveryHomeAvailability()) {
    val mangaListing = mangaRegistry.observe()
        .stateIn(screenModelScope, SharingStarted.Eagerly, SourceHomeListing())
    private val mutableLocalNovels = MutableStateFlow<Boolean?>(null)
    val localNovels = mutableLocalNovels.asStateFlow()

    init {
        screenModelScope.launch {
            registry.observe()
                .map { DiscoveryHomeAvailability.from(it) }
                .distinctUntilChanged()
                .collect { mutableState.value = it }
        }
        screenModelScope.launch(Dispatchers.IO) {
            val context = Injekt.get<Application>()
            val database = context.getDatabasePath(NovelStore.DATABASE_NAME)
            val store = NovelStore.shared(context)
            val downloadedOnly = Injekt.get<BasePreferences>().downloadedOnly()
            var previousScope: Boolean? = null
            combine(store.changes, downloadedOnly.changes()) { _, localFilesOnly -> localFilesOnly }
                .collectLatest { localFilesOnly ->
                    if (previousScope != localFilesOnly) {
                        previousScope = localFilesOnly
                        mutableLocalNovels.value = null
                    }
                    try {
                        mutableLocalNovels.value = database.isFile &&
                            store.page(size = 1, localFilesOnly = localFilesOnly).total > 0
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        if (mutableLocalNovels.value == null) mutableLocalNovels.value = false
                    }
                }
        }
    }
}
