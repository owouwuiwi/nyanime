package eu.kanade.tachiyomi.data.interests

import eu.kanade.domain.base.BasePreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest

internal data class HomeInterestState(
    val loading: Boolean = false,
    val enabled: Boolean = true,
    val private: Boolean = false,
    val unavailable: Boolean = false,
    val after: Long = 0L,
    val profile: InterestProfile = InterestProfile.Empty,
    // Eligibility can change even when no work from the affected source is in the library yet.
    val sourceRevision: Long = 0L,
) {
    val personalized: Boolean get() = enabled && !private && !loading && !unavailable
    val hasTopics: Boolean get() = personalized && profile.topics.isNotEmpty()

    companion object {
        val Loading = HomeInterestState(loading = true)
        val Inactive = HomeInterestState(enabled = false)
    }
}

/** One read subscription shared by visible Home pages and the interest controls. No startup worker. */
internal class HomeInterests(
    private val store: InterestStore,
    private val base: BasePreferences,
    private val signals: LocalInterestSignals,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val incognito = base.incognitoMode()

    val state = combine(store.settings, incognito.changes()) { settings, private -> settings to private }
        .distinctUntilChanged()
        .transformLatest { (settings, private) ->
            val preferences = settings.preferences
            val initial = HomeInterestState(
                enabled = preferences.enabled,
                private = private,
                unavailable = settings.unavailable,
                after = preferences.after,
            )
            if (!initial.personalized) {
                emit(initial)
                return@transformLatest
            }
            // Invalidate the previous projection immediately, including while resetting or pausing.
            emit(initial.copy(loading = true))
            var revision = 0L
            val cutoffs = preferences.rules.map { it.after }.filter { it > preferences.after }.distinct()
            emitAll(
                flow { emitAll(signals.observe(preferences.after, cutoffs)) }.map { inputs ->
                    val allowed = preferences.rules.filter { rule ->
                        val key = rule.key
                        key.kind == InterestKind.GENRE ||
                            key.value.toLongOrNull()?.let { signals.eligible(key.media, it, emptyList()) } == true
                    }
                    val profile = InterestProfile.build(inputs, preferences.copy(rules = allowed), now())
                    initial.copy(profile = profile, sourceRevision = ++revision)
                }.catch { failure ->
                    if (failure is CancellationException) throw failure
                    emit(initial.copy(unavailable = true))
                },
            )
        }.stateIn(
            scope,
            SharingStarted.WhileSubscribed(stopTimeoutMillis = 0, replayExpirationMillis = 0),
            HomeInterestState.Loading,
        )

    /** Candidates are checked independently: a private source must not receive recommendations from another. */
    fun recommender(snapshot: HomeInterestState) = HomeRecommender(
        if (snapshot.personalized) snapshot.profile else InterestProfile.Empty,
        signals::eligible,
    )

    // A row may leave composition immediately after a choice. The subscription snapshot belongs to
    // the tap, while visibility and the reset boundary are checked again under the write lock.
    private fun submit(change: (InterestPreferences) -> InterestPreferences?) =
        scope.async(start = CoroutineStart.UNDISPATCHED) { store.update(change) }

    fun setEnabled(enabled: Boolean) = submit { it.setEnabled(enabled, now()) }

    fun clear() = submit { it.clear(now()) }

    fun canShowProgress(sourceId: Long, genres: List<String>): Boolean =
        signals.eligible(InterestMedia.VIDEO, sourceId, genres)

    fun controls(title: InterestTitle, snapshot: HomeInterestState): List<Interest> =
        if (incognito.get()) emptyList() else title.controls(snapshot, signals::eligible)

    fun choose(key: InterestKey, choice: InterestChoice, title: InterestTitle? = null) =
        edit(key, title) { it.choose(key, choice) }

    fun forget(key: InterestKey) = edit(key, null) { it.forget(key, now()) }

    private fun edit(
        key: InterestKey,
        title: InterestTitle?,
        change: (InterestPreferences) -> InterestPreferences,
    ): kotlinx.coroutines.Deferred<Boolean> {
        val snapshot = state.value
        return submit { current ->
            if (!current.enabled || incognito.get() || !snapshot.personalized || current.after != snapshot.after) {
                return@submit null
            }
            if (title != null) {
                if (controls(title, snapshot).none { it.key == key }) return@submit null
            } else {
                if (key !in snapshot.profile.topics) return@submit null
                if (key.kind == InterestKind.SOURCE) {
                    val id = key.value.toLongOrNull() ?: return@submit null
                    if (!signals.eligible(key.media, id, emptyList())) return@submit null
                }
            }
            change(current)
        }
    }
}
