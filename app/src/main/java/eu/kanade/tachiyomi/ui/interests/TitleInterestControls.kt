package eu.kanade.tachiyomi.ui.interests

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.interests.HomeInterests
import eu.kanade.tachiyomi.data.interests.InterestKey
import eu.kanade.tachiyomi.data.interests.InterestMedia
import eu.kanade.tachiyomi.data.interests.InterestTitle
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.launch
import tachiyomi.domain.discovery.homePresentation
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Viewing the sheet records nothing. Only a deliberate change can create a preference. */
@Composable
internal fun TitleInterestControls(cover: Any?, mangaVariants: List<Manga>) {
    val title = remember(cover, mangaVariants) {
        when (cover) {
            is Anime -> InterestTitle(
                InterestMedia.VIDEO,
                cover.source,
                cover.genre.orEmpty(),
                cover.homePresentation?.choices.orEmpty().map { InterestTitle.Variant(it.sourceId, emptyList()) },
            )
            is Manga -> InterestTitle(
                InterestMedia.MANGA,
                cover.source,
                cover.genre.orEmpty(),
                mangaVariants.map { InterestTitle.Variant(it.source, it.genre.orEmpty()) },
            )
            else -> null
        }
    } ?: return
    val manager = remember { Injekt.get<HomeInterests>() }
    val state by manager.state.collectAsStateWithLifecycle()
    val options = remember(title, state) { manager.controls(title, state) }
    if (options.isEmpty()) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selected by remember(title) { mutableStateOf<InterestKey?>(null) }
    Column {
        Text(stringResource(R.string.interests_edit), style = MaterialTheme.typography.titleMedium)
        InterestChips(options, null) { selected = it.key }
    }

    fun save(change: () -> Deferred<Boolean>) {
        selected = null
        val pending = change()
        scope.launch {
            val result = if (pending.await()) R.string.interests_saved else R.string.interests_save_error
            Toast.makeText(context, result, Toast.LENGTH_SHORT).show()
        }
    }

    options.firstOrNull { it.key == selected }?.let { interest ->
        InterestControls(
            interest = interest,
            onChoice = { choice -> save { manager.choose(interest.key, choice, title) } },
            onForget = { save { manager.forget(interest.key) } },
            onDismiss = { selected = null },
        )
    }
}
