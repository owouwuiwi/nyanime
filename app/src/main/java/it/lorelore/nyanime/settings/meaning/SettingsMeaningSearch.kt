package it.lorelore.nyanime.settings.meaning

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.work.WorkInfo
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

internal data class SettingsSearchDocument(val id: String, val title: String, val details: String)

internal data class MeaningSearchResults(
    val ids: List<String> = emptyList(),
    val searching: Boolean = false,
    val indexing: Int? = null,
    val unavailable: Boolean = false,
)

internal enum class MeaningSearchMode {
    TEXT,
    GEMMA,
    ;

    companion object {
        fun resolve(preference: String?, installed: Boolean): MeaningSearchMode =
            if (installed && (preference == GEMMA.name || preference == "AUTOMATIC")) GEMMA else TEXT
    }
}

internal class SettingsMeaningSearch private constructor(private val context: Context) {
    private val preferences = context.getSharedPreferences("settings-search-device", Context.MODE_PRIVATE)
    private val selected = MutableStateFlow(preferences.getString("mode", null))
    private val removed = MutableStateFlow(0)
    val preference = selected.asStateFlow()
    val gemmaWork = context.workManager.getWorkInfosForUniqueWorkFlow(GemmaModelDownload.WORK)

    fun select(value: MeaningSearchMode) {
        preferences.edit().putString("mode", value.name).apply()
        selected.value = value.name
    }

    fun downloadGemma() = GemmaModelDownload.enqueue(context)
    fun cancelGemma() {
        select(MeaningSearchMode.TEXT)
        context.workManager.cancelUniqueWork(GemmaModelDownload.WORK)
    }
    fun gemmaInstalled(): Boolean = GemmaModelDownload.installed(context)

    suspend fun hasGemmaData(work: List<WorkInfo>): Boolean = withContext(Dispatchers.IO) {
        if (work.activeGemmaDownload() != null) return@withContext false
        val files = GemmaModelDownload.files(context)
        val cancelled = work.filter { it.state == WorkInfo.State.CANCELLED }.mapTo(hashSetOf()) { it.id }
        if (cancelled.isNotEmpty()) {
            try {
                files.whenIdle { files.clearPartials(cancelled) }
            } catch (_: IOException) {
                // A failed cleanup can still be retried explicitly.
            }
        }
        files.hasData()
    }

    suspend fun removeGemma(): Boolean = withContext(Dispatchers.IO) {
        if (gemmaWork.first().activeGemmaDownload() != null) return@withContext false
        val files = GemmaModelDownload.files(context)
        try {
            files.whenIdle {
                val clean = files.remove()
                if (!files.model.exists()) {
                    select(MeaningSearchMode.TEXT)
                    removed.value += 1
                }
                clean && !files.hasData()
            } ?: false
        } catch (_: IOException) {
            false
        }
    }

    @Composable
    fun suggestions(
        query: String,
        documents: List<SettingsSearchDocument>,
        textMatches: Set<String>,
    ): MeaningSearchResults {
        // A matched title, description or intent already provides a destination. Leaving this
        // branch also cancels a previous query before it can append unrelated suggestions.
        if (!shouldSuggestSettings(query, documents.isNotEmpty(), textMatches.isNotEmpty())) {
            return MeaningSearchResults()
        }
        val desired by preference.collectAsState()
        if (MeaningSearchMode.resolve(desired, installed = true) ==
            MeaningSearchMode.TEXT
        ) {
            return MeaningSearchResults()
        }
        val work by gemmaWork.collectAsState(initial = emptyList())
        val removal by removed.collectAsState()
        val gemmaInstalled = remember(work, removal) { gemmaInstalled() }
        if (!gemmaInstalled) return MeaningSearchResults()
        val gemma = remember(context) { GemmaSearchSession(context) }
        DisposableEffect(gemma) { onDispose(gemma::close) }
        var matches by remember(query, documents) {
            mutableStateOf(MeaningSearchResults(searching = true))
        }
        LaunchedEffect(query, documents) {
            delay(550)
            val candidates = documents.take(MAX_DOCUMENTS)
            val results = withTimeoutOrNull(240_000) {
                gemma.search(query, candidates) { progress ->
                    matches = MeaningSearchResults(searching = true, indexing = progress)
                }
            }
            matches = MeaningSearchResults(
                ids = results.orEmpty().distinct(),
                unavailable = results == null,
            )
        }
        return matches
    }

    companion object {
        private const val MAX_DOCUMENTS = 450

        @Volatile private var instance: SettingsMeaningSearch? = null
        fun get(context: Context): SettingsMeaningSearch = instance ?: synchronized(this) {
            instance ?: SettingsMeaningSearch(context.applicationContext).also { instance = it }
        }
    }
}

internal fun List<WorkInfo>.activeGemmaDownload(): WorkInfo? = firstOrNull { !it.state.isFinished }
