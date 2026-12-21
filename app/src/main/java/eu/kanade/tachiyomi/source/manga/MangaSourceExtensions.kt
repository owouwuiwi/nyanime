// Modified for Nyanime.
package eu.kanade.tachiyomi.source.manga

import android.graphics.drawable.Drawable
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.sourceDisplayName
import eu.kanade.tachiyomi.source.sourceValueOrNull
import tachiyomi.domain.source.manga.model.StubMangaSource
import tachiyomi.source.local.entries.manga.isLocal
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

fun MangaSource.icon(): Drawable? = Injekt.get<MangaExtensionManager>().getAppIconForSource(this.id)

fun MangaSource.getPreferenceKey(): String = "source_$id"

fun MangaSource.toStubSource(): StubMangaSource = StubMangaSource(id = id, lang = lang, name = name)

fun MangaSource.getNameForMangaInfo(): String {
    val enabled = Injekt.get<SourcePreferences>().enabledLanguages().get()
    return sourceDisplayName(
        name = sourceValueOrNull { name }?.takeIf(String::isNotBlank) ?: id.toString(),
        language = sourceValueOrNull { lang }.orEmpty(),
        enabledLanguages = enabled,
    )
}

fun MangaSource.isLocalOrStub(): Boolean = isLocal() || this is StubMangaSource
