package eu.kanade.tachiyomi.ui.discovery

import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.tachiyomi.data.discovery.ResumeVisibility
import eu.kanade.tachiyomi.data.discovery.mangaHomeLanguageVisible
import eu.kanade.tachiyomi.data.releases.ReleaseAgendaItem
import eu.kanade.tachiyomi.data.releases.ReleaseAgendaLabel
import eu.kanade.tachiyomi.data.releases.ReleaseAgendaRepository
import eu.kanade.tachiyomi.data.releases.ReleaseMedium
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

internal data class HomeWeek(
    val upcoming: List<ReleaseAgendaItem> = emptyList(),
    val catchUp: List<CatchUp> = emptyList(),
) {
    val isEmpty: Boolean get() = upcoming.isEmpty() && catchUp.isEmpty()

    data class CatchUp(
        val next: ReleaseAgendaItem,
        val available: Int,
        val timedEpisodes: Int,
        private val remainingPlaybackMillis: Double,
    ) {
        fun estimatedWatchTime(speed: Float): Duration? {
            if (remainingPlaybackMillis <= 0) return null
            val rate = speed.takeIf { it.isFinite() && it > 0 } ?: 1f
            return ceil(remainingPlaybackMillis / rate / 60_000).toLong().minutes
        }
    }

    companion object {
        private const val PREVIEW_LIMIT = 3

        fun from(items: List<ReleaseAgendaItem>, now: Instant, zone: ZoneId): HomeWeek {
            val nextMonday = now.atZone(zone).toLocalDate()
                .with(TemporalAdjusters.next(DayOfWeek.MONDAY))
                .atStartOfDay(zone).toInstant().toEpochMilli()
            val current = now.toEpochMilli()
            val upcoming = items.asSequence()
                .filter { it.label !is ReleaseAgendaLabel.Available && it.at > current && it.at < nextMonday }
                .sortedBy { it.at }
                .take(PREVIEW_LIMIT)
                .toList()
            val catchUp = items.asSequence()
                .filter { it.label is ReleaseAgendaLabel.Available && it.itemId != null && it.at <= current }
                .groupBy { it.medium to (it.relatedEntryIds.minOrNull() ?: it.entryId) }
                .values.sortedByDescending { releases -> releases.maxOf { it.at } }
                .take(PREVIEW_LIMIT)
                .map { releases ->
                    val available = releases.sortedWith(
                        compareBy<ReleaseAgendaItem> { it.at }
                            .thenBy { it.number?.takeIf { number -> number.isFinite() && number >= 0 } }
                            .thenBy { it.key },
                    ).distinctBy { it.number?.takeIf { number -> number.isFinite() && number > 0 } ?: it.key }
                    val timings = available.mapNotNull { it.remainingPlaybackMillis }
                    CatchUp(available.first(), available.size, timings.size, timings.sumOf { it.toDouble() })
                }
            return HomeWeek(upcoming, catchUp)
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun homeWeekAgenda() = with(Injekt) {
    val agenda = ReleaseAgendaRepository()
    val sources: SourcePreferences = get()
    val library: LibraryPreferences = get()
    val otherLanguages = get<UiPreferences>().showMangaInOtherLanguages()
    val policyChanges = combine(
        sources.disabledAnimeSources().changes(),
        sources.disabledMangaSources().changes(),
        sources.incognitoAnimeExtensions().changes(),
        sources.incognitoMangaExtensions().changes(),
        library.animeUpdateCategories().changes(),
        library.animeUpdateCategoriesExclude().changes(),
        library.mangaUpdateCategories().changes(),
        library.mangaUpdateCategoriesExclude().changes(),
        get<ResumeVisibility>().hidden.changes(),
        get<AnimeSourceManager>().isInitialized,
        get<MangaSourceManager>().isInitialized,
    ) { Unit }
    val visibleSources = combine(
        get<AnimeExtensionManager>().installedExtensionsFlow,
        get<MangaExtensionManager>().installedExtensionsFlow,
        sources.enabledLanguages().changes(),
        sources.showNsfwSource().changes(),
        otherLanguages.changes(),
    ) { anime, manga, languages, showNsfw, showOtherLanguages ->
        val explicitLanguages = sources.enabledLanguages().isSet()
        val animeIds = anime.asSequence().filter { showNsfw || !it.isNsfw }
            .flatMap { it.sources.asSequence() }.filter { it.lang in languages }.map { it.id }.toSet()
        val mangaIds = manga.asSequence().filter { showNsfw || !it.isNsfw }
            .flatMap { it.sources.asSequence() }
            .filter { mangaHomeLanguageVisible(it.lang, languages, showOtherLanguages, explicitLanguages) }
            .map { it.id }.toSet()
        animeIds to mangaIds
    }.distinctUntilChanged()
    combine(visibleSources, policyChanges) { visible, _ -> visible }
        .flatMapLatest { (anime, manga) ->
            agenda.snapshots(includeIssues = false) { medium, sourceId ->
                sourceId in (if (medium == ReleaseMedium.ANIME) anime else manga)
            }.catch { emit(ReleaseAgendaRepository.Snapshot(emptyList())) }
        }
}
