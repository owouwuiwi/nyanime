package eu.kanade.tachiyomi.data.discovery

import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.manga.interactor.GetMangaIncognitoState
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.tachiyomi.ui.updates.inboxKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import tachiyomi.domain.history.manga.model.MangaHistoryWithRelations
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.domain.updates.manga.model.MangaUpdatesWithRelations

/** Local Home rows. Filtering never changes stored history or reading progress. */
internal class MangaHomeLocalContent(
    private val manager: MangaSourceManager,
    private val preferences: SourcePreferences,
    private val base: BasePreferences,
    private val incognito: GetMangaIncognitoState,
    private val uiPreferences: UiPreferences,
    private val visibleSources: Flow<Set<Long>>,
) {
    // Database rows can arrive before source registration after an upgrade/cold start.
    // Reevaluate them when sources become ready or are replaced, without another DB write.
    private fun <T> sourceAware(entries: Flow<List<T>>) = combine(
        entries,
        manager.catalogueSources,
        manager.isInitialized,
    ) { rows, _, initialized -> if (initialized) rows else emptyList() }

    private fun <T> visibleRows(entries: Flow<List<T>>, sourceId: (T) -> Long) = combine(
        sourceAware(entries),
        preferences.disabledMangaSources().changes(),
        preferences.enabledLanguages().changes(),
        base.incognitoMode().changes(),
        combine(
            preferences.incognitoMangaExtensions().changes(),
            uiPreferences.showMangaInOtherLanguages().changes(),
            visibleSources,
        ) { _, showOtherLanguages, visible -> showOtherLanguages to visible },
    ) { rows, disabled, languages, private, (showOtherLanguages, visible) ->
        if (private) {
            emptyList()
        } else {
            val explicitSelection = preferences.enabledLanguages().isSet()
            val allowed = mutableMapOf<Long, Boolean>()
            rows.filter { row ->
                val id = sourceId(row)
                allowed.getOrPut(id) {
                    val language = manager.get(id)?.lang ?: return@getOrPut false
                    // Only a listed source may use the wider implicit language selection.
                    id.toString() !in disabled &&
                        (id in visible || language in languages) &&
                        mangaHomeLanguageVisible(language, languages, showOtherLanguages, explicitSelection) &&
                        !incognito.await(id)
                }
            }
        }
    }

    fun history(entries: Flow<List<MangaHistoryWithRelations>>, limit: Int = 20) =
        visibleRows(entries) { it.coverData.sourceId }
            .map { rows -> rows.asSequence().distinctBy { it.mangaId }.take(limit).toList() }
            .distinctUntilChanged()

    fun updates(entries: Flow<List<MangaUpdatesWithRelations>>, limit: Int = 30) = combine(
        visibleRows(entries) { it.sourceId },
        uiPreferences.dismissedLibraryUpdates().changes(),
    ) { updates, dismissed ->
        updates.asSequence()
            .distinctBy { it.mangaId }
            .filterNot { it.read || it.inboxKey() in dismissed }
            .take(limit)
            .toList()
    }.distinctUntilChanged()
}
