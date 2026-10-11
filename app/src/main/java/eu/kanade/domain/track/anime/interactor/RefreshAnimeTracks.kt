// Modified for Nyanime.
package eu.kanade.domain.track.anime.interactor

import eu.kanade.domain.source.anime.interactor.GetAnimeIncognitoState
import eu.kanade.domain.track.anime.model.toDbTrack
import eu.kanade.domain.track.anime.model.toDomainTrack
import eu.kanade.domain.track.keepFurthestProgress
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.domain.track.validImportedProgress
import eu.kanade.tachiyomi.data.track.AnimeTrackProgressReader
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import it.lorelore.nyanime.tracking.PersonalTrackingStore
import it.lorelore.nyanime.tracking.TrackingEditGate
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.withLock
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.repository.AnimeTrackRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class RefreshAnimeTracks(
    private val getTracks: GetAnimeTracks,
    private val trackerManager: TrackerManager,
    private val syncEpisodeProgressWithTrack: SyncEpisodeProgressWithTrack,
    private val trackPreferences: TrackPreferences,
) {

    /**
     * Fetches updated tracking data from all logged in trackers.
     *
     * @return Failed updates.
     */
    suspend fun await(animeId: Long, standardProgressOnly: Boolean = false): List<Pair<Tracker?, Throwable>> {
        if (standardProgressOnly && !trackPreferences.importTrackerProgress().get()) return emptyList()
        return supervisorScope {
            val entry = Injekt.get<tachiyomi.domain.entries.anime.interactor.GetAnime>().await(animeId)
                ?: return@supervisorScope emptyList()
            val incognito = if (standardProgressOnly) Injekt.get<GetAnimeIncognitoState>() else null
            if (incognito?.await(entry.source) == true) return@supervisorScope emptyList()
            val subject = it.lorelore.nyanime.tracking.TrackingSubject(
                it.lorelore.nyanime.tracking.TrackingMedium.ANIME,
                entry.source,
                entry.url,
            )
            return@supervisorScope getTracks.await(animeId)
                .map { it to trackerManager.get(it.trackerId) }
                .filter { (_, service) -> service?.isLoggedIn == true }
                .map { (track, service) ->
                    val gateKey = TrackingEditGate.key(false, track.id)
                    val gate = TrackingEditGate.entry(gateKey)
                    val generation = gate.generation.get()
                    val account = service!!.getUsername()
                    async {
                        gate.mutex.withLock {
                            if (generation != gate.generation.get() ||
                                PersonalTrackingStore.get(Injekt.get<android.app.Application>()).pending(gateKey) !=
                                null
                            ) {
                                return@withLock null
                            }
                            try {
                                val epoch = it.lorelore.nyanime.tracking.TrackingAccountBinding.current(
                                    service,
                                    subject,
                                )
                                val tracker = service.animeService
                                val refreshed = if (standardProgressOnly) {
                                    val reader = tracker as? AnimeTrackProgressReader ?: return@withLock null
                                    reader.fetchTrackProgress(track.toDbTrack()) ?: return@withLock null
                                } else {
                                    tracker.refresh(track.toDbTrack())
                                }.toDomainTrack() ?: return@withLock null
                                val progress = refreshed.lastEpisodeSeen
                                val updatedTrack = if (standardProgressOnly) {
                                    if (
                                        !validImportedProgress(progress, refreshed.totalEpisodes) ||
                                        refreshed.remoteId != track.remoteId ||
                                        !trackPreferences.importTrackerProgress().get() ||
                                        incognito?.await(entry.source) == true
                                    ) {
                                        return@withLock null
                                    }
                                    track.copy(lastEpisodeSeen = keepFurthestProgress(track.lastEpisodeSeen, progress))
                                } else {
                                    refreshed
                                }
                                currentCoroutineContext().ensureActive()
                                if (generation != gate.generation.get() ||
                                    service.getUsername() != account ||
                                    it.lorelore.nyanime.tracking.TrackingAccountBinding.current(service, subject) !=
                                    epoch ||
                                    PersonalTrackingStore.get(Injekt.get<android.app.Application>()).pending(gateKey) !=
                                    null ||
                                    getTracks.awaitOne(track.id)?.remoteId != track.remoteId
                                ) {
                                    return@withLock null
                                }
                                val repository = Injekt.get<AnimeTrackRepository>()
                                if (standardProgressOnly) {
                                    Injekt.get<AnimeDatabaseHandler>().await(inTransaction = true) {
                                        if (
                                            trackPreferences.importTrackerProgress().get() &&
                                            incognito?.await(entry.source) != true &&
                                            repository.updateIfUnchanged(track, updatedTrack)
                                        ) {
                                            syncEpisodeProgressWithTrack.importProgress(animeId, progress)
                                        }
                                    }
                                } else if (repository.updateIfUnchanged(track, updatedTrack)) {
                                    syncEpisodeProgressWithTrack.await(animeId, updatedTrack, tracker)
                                }
                                null
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (e: Exception) {
                                service to e
                            }
                        }
                    }
                }
                .awaitAll()
                .filterNotNull()
        }
    }
}
