package eu.kanade.presentation.components.releases

import android.app.Application
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import eu.kanade.presentation.navigation.StateScreenModel
import eu.kanade.presentation.navigation.screenModelScope
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.releases.AiringIssue
import eu.kanade.tachiyomi.data.releases.FollowMode
import eu.kanade.tachiyomi.data.releases.ReleaseAgendaActions
import eu.kanade.tachiyomi.data.releases.ReleaseAgendaItem
import eu.kanade.tachiyomi.data.releases.ReleaseAgendaRepository
import eu.kanade.tachiyomi.data.releases.ReleaseMedium
import eu.kanade.tachiyomi.data.releases.ReleaseMonitor
import eu.kanade.tachiyomi.data.releases.ReleasePreferences
import eu.kanade.tachiyomi.data.releases.ReleaseReminders
import eu.kanade.tachiyomi.data.releases.ReleaseStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Reads local snapshots only. Source and catalog requests belong to the durable monitor. */
class ReleaseCalendarScreenModel(private val scope: ReleaseMedium? = null) :
    StateScreenModel<ReleaseCalendarScreenModel.State>(State(medium = scope)) {
    private val store = ReleaseStore()
    private val app: Application = Injekt.get()
    private val zone = MutableStateFlow(ZoneId.systemDefault())
    val snackbarHostState = SnackbarHostState()
    private val dismissedAgenda = ReleasePreferences().dismissedAgenda

    init {
        screenModelScope.launch(Dispatchers.IO) {
            var previousItems = emptyList<ReleaseAgendaItem>()
            var previousZone: ZoneId? = null
            var agendas = emptyMap<ReleaseMedium?, ReleaseAgendaIndex>()
            ReleaseAgendaRepository().snapshots(scope).combine(zone, ::Pair)
                .collectLatest { (snapshot, zone) ->
                    if (snapshot.items != previousItems || zone != previousZone) {
                        agendas = ReleaseAgendaIndex.byMedium(snapshot.items, scope, zone)
                        previousItems = snapshot.items
                        previousZone = zone
                    }
                    mutableState.update {
                        it.copy(
                            agendas = agendas,
                            loading = false,
                            warnings = snapshot.warnings,
                            issues = snapshot.issues,
                        )
                    }
                }
        }
        refresh()
    }

    fun refresh() = ReleaseMonitor.enqueue(app)

    fun dismiss(item: ReleaseAgendaItem) {
        val added = ReleaseAgendaActions.dismissalKeys(item) - dismissedAgenda.get()
        if (added.isEmpty()) return
        dismissedAgenda.set(dismissedAgenda.get() + added)
        screenModelScope.launch {
            if (snackbarHostState.showSnackbar(
                    app.getString(R.string.release_entry_removed),
                    app.getString(R.string.release_action_undo),
                ) == SnackbarResult.ActionPerformed
            ) {
                dismissedAgenda.set(dismissedAgenda.get() - added)
            }
        }
    }

    fun unfollow(item: ReleaseAgendaItem) {
        screenModelScope.launch {
            try {
                val previous = ReleaseAgendaActions.entries(item).associateWith { store.subscription(item.medium, it) }
                store.setSubscriptions(item.medium, previous.mapValues { it.value.copy(mode = FollowMode.IGNORE) })
                updateReminders()
                if (snackbarHostState.showSnackbar(
                        app.getString(R.string.release_entry_unfollowed),
                        app.getString(R.string.release_action_undo),
                    ) == SnackbarResult.ActionPerformed
                ) {
                    val restored = previous.mapNotNull { (id, old) ->
                        val current = store.subscription(item.medium, id)
                        if (current.mode == FollowMode.IGNORE) id to current.copy(mode = old.mode) else null
                    }.toMap()
                    store.setSubscriptions(item.medium, restored)
                    updateReminders()
                    ReleaseMonitor.enqueue(app)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                snackbarHostState.showSnackbar(app.getString(R.string.release_save_failed))
            }
        }
    }

    private fun updateReminders() {
        screenModelScope.launch(Dispatchers.IO) {
            try {
                ReleaseReminders.schedule(app)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Subscription changes are durable; the monitor retries scheduling independently.
            }
        }
    }

    fun setMonth(month: YearMonth) {
        mutableState.update { it.copy(month = month, date = null) }
    }

    fun setDate(date: LocalDate?) {
        mutableState.update { it.copy(date = date) }
    }

    fun setMedium(medium: ReleaseMedium?) {
        if (scope != null) return
        mutableState.update { it.copy(medium = medium) }
    }

    fun setZone(zone: ZoneId) {
        this.zone.value = zone
    }

    data class State(
        val month: YearMonth = YearMonth.now(),
        val date: LocalDate? = null,
        val medium: ReleaseMedium? = null,
        private val agendas: Map<ReleaseMedium?, ReleaseAgendaIndex> = emptyMap(),
        val loading: Boolean = true,
        val warnings: Map<ReleaseMedium, AiringIssue.Reason> = emptyMap(),
        val issues: List<AiringIssue> = emptyList(),
    ) {
        val agenda: ReleaseAgendaIndex get() = agendas[medium] ?: ReleaseAgendaIndex.Empty
        val warning: AiringIssue.Reason? get() = if (medium == null) warnings.values.firstOrNull() else warnings[medium]
    }
}
