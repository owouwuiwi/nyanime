// Modified for Nyanime.
package eu.kanade.tachiyomi.source.anime

import android.graphics.drawable.Drawable
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.source.sourceDisplayName
import eu.kanade.tachiyomi.source.sourceValueOrNull
import tachiyomi.domain.source.anime.model.StubAnimeSource
import tachiyomi.source.local.entries.anime.isLocal
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

fun AnimeSource.icon(): Drawable? = Injekt.get<AnimeExtensionManager>().getAppIconForSource(this.id)

fun AnimeSource.getPreferenceKey(): String = "source_$id"

fun AnimeSource.toStubSource(): StubAnimeSource = StubAnimeSource(id = id, lang = lang, name = name)

fun AnimeSource.getNameForAnimeInfo(): String {
    val enabled = Injekt.get<SourcePreferences>().enabledLanguages().get()
    return sourceDisplayName(
        name = sourceValueOrNull { name }?.takeIf(String::isNotBlank) ?: id.toString(),
        language = sourceValueOrNull { lang }.orEmpty(),
        enabledLanguages = enabled,
    )
}

fun AnimeSource.isLocalOrStub(): Boolean = isLocal() || this is StubAnimeSource

fun AnimeSource?.isSourceForTorrents(): Boolean {
    if (this == null) return false
    val sourceId = sourceValueOrNull { if (isLocalOrStub()) null else id } ?: return false
    return Injekt.get<AnimeExtensionManager>().installedExtensionsFlow.value.isTorrentSource(sourceId)
}

internal fun List<AnimeExtension.Installed>.isTorrentSource(sourceId: Long): Boolean =
    firstOrNull { extension -> extension.sources.any { sourceValueOrNull { it.id } == sourceId } }
        ?.isTorrent == true
