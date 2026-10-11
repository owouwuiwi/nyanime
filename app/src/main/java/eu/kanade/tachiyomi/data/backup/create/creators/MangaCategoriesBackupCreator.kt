// Modified for Nyanime.
package eu.kanade.tachiyomi.data.backup.create.creators

import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.toCategoryBackups
import tachiyomi.domain.category.manga.interactor.GetMangaCategories
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class MangaCategoriesBackupCreator(
    private val getMangaCategories: GetMangaCategories = Injekt.get(),
) {

    suspend operator fun invoke(): List<BackupCategory> {
        return getMangaCategories.await()
            .toCategoryBackups()
    }
}
