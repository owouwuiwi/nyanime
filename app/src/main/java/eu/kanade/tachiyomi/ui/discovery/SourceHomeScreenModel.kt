package eu.kanade.tachiyomi.ui.discovery

import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.navigation.StateScreenModel
import eu.kanade.presentation.navigation.screenModelScope
import eu.kanade.tachiyomi.data.discovery.ContinueWatchingRefresher
import eu.kanade.tachiyomi.data.discovery.ExtensionHomeServices
import eu.kanade.tachiyomi.data.discovery.LocalHomeItem
import eu.kanade.tachiyomi.data.discovery.LocalHomeSections
import eu.kanade.tachiyomi.data.discovery.SourceHomeFeatured
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.discovery.SectionState
import tachiyomi.domain.discovery.SourceHomeGroupAccess
import tachiyomi.domain.discovery.SourceHomePage
import tachiyomi.domain.discovery.SourceHomeRequest
import tachiyomi.domain.discovery.SourceHomeSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class SourceHomeScreenModel(
    homeKey: String,
    private val services: ExtensionHomeServices = Injekt.get(),
    private val locals: LocalHomeSections = Injekt.get(),
    private val continueWatchingRefresher: ContinueWatchingRefresher = Injekt.get(),
    uiPreferences: UiPreferences = Injekt.get(),
) : StateScreenModel<SourceHomeScreenModel.State>(State()) {
    private val accessFlow = services.observeGroup(homeKey)
    private val providerChoice = uiPreferences.selectedVideoHomeProvider(homeKey)
    private val effectiveAccess = MutableStateFlow(state.value.access)
    private val visible = MutableStateFlow(false)
    private val feeds = SourceHomeFeedLoader(screenModelScope, services.merged) { state.value.access }

    init {
        screenModelScope.launch {
            feeds.sections.collectLatest { sections ->
                if (sections != feeds.sections.value) return@collectLatest
                mutableState.update { it.copy(sections = sections) }
                state.value.access.group?.let { group ->
                    val privacy = Injekt.get<eu.kanade.domain.source.anime.interactor.GetAnimeIncognitoState>()
                    withContext(Dispatchers.IO) {
                        val items = sections.values.flatMap { it.data?.items.orEmpty() }
                        val privateSources = items.mapTo(mutableSetOf()) { it.source }
                            .filterTo(mutableSetOf()) { privacy.await(it) }
                        currentCoroutineContext().ensureActive()
                        eu.kanade.tachiyomi.ui.search.UnifiedSearchExploreCache.offer(
                            items.filterNot { it.source in privateSources }
                                .map {
                                    eu.kanade.tachiyomi.ui.search.UnifiedSearchEntry.video(
                                        it,
                                        group.id,
                                        group.title,
                                    )
                                },
                        )
                    }
                }
            }
        }
        screenModelScope.launch {
            combine(accessFlow, providerChoice.changes()) { full, savedKey ->
                full to savedKey.takeIf { it.isNotBlank() }
            }.collect { (full, requestedKey) ->
                val access = full.forHomeSelection(requestedKey)
                val available = full.group?.providers.orEmpty()
                if (requestedKey != access.selectedProviderKey && providerChoice.get() == requestedKey) {
                    providerChoice.delete()
                }
                val previous = state.value.access
                if (previous != access) {
                    // A change of mode restarts the lifecycle, but unchanged rows may remain
                    // composed. Discard all cards and retry just their requests on resume.
                    feeds.reset(
                        keepVisited = access.group != null &&
                            previous.group == access.group &&
                            previous.selectedProviderKey == access.selectedProviderKey,
                    )
                    mutableState.value = State(access = access, availableProviders = available)
                    effectiveAccess.value = access
                } else {
                    mutableState.update { it.copy(availableProviders = available) }
                }
            }
        }
        screenModelScope.launch {
            effectiveAccess.collectLatest { access ->
                val source = access.group ?: return@collectLatest
                visible.collectLatest { active ->
                    if (!active) return@collectLatest
                    coroutineScope {
                        if (!access.offline) launch { continueWatchingRefresher.refresh(source.sourceIds) }
                        launch {
                            locals.resume(source.sourceIds).observe().collect { value ->
                                mutableState.update { if (it.access == access) it.copy(resume = value) else it }
                            }
                        }
                        launch {
                            locals.updates(source.sourceIds).observe().collect { value ->
                                mutableState.update { if (it.access == access) it.copy(updates = value) else it }
                            }
                        }
                    }
                }
            }
        }
    }

    fun selectProvider(key: String?) {
        if (key == null) {
            providerChoice.delete()
        } else if (state.value.availableProviders.any { it.key == key }) {
            providerChoice.set(key)
        }
    }

    fun load(sectionId: String, refresh: Boolean = false, date: String? = null) {
        if (refresh && !state.value.access.offline) restartArtwork()
        feeds.load(SourceHomeRequest(sectionId, date = date), refresh)
    }

    internal fun loadFeatured(featured: SourceHomeFeatured, retry: Boolean = false) {
        val current = state.value
        val ids = featured.requests(current.access, current.sections, retry)
        if (retry && ids.isNotEmpty()) restartArtwork()
        ids.forEach { feeds.load(SourceHomeRequest(it), refresh = retry) }
    }

    fun refresh() {
        if (state.value.access.offline) return
        restartArtwork()
        feeds.refresh(force = true)
    }

    private fun restartArtwork() = mutableState.update { it.copy(artworkRefreshKey = it.artworkRefreshKey + 1) }

    fun onResume() {
        visible.value = true
        feeds.resume()
    }

    fun onPause() {
        visible.value = false
        feeds.pause()
    }

    data class State(
        val access: SourceHomeGroupAccess = SourceHomeGroupAccess(loading = true),
        val sections: Map<String, SectionState<SourceHomePage>> = emptyMap(),
        val resume: SectionState<List<LocalHomeItem>> = SectionState(),
        val updates: SectionState<List<LocalHomeItem>> = SectionState(),
        val artworkRefreshKey: Int = 0,
        val availableProviders: List<SourceHomeSource> = emptyList(),
    )
}
