// Modified for Nyanime.
package tachiyomi.domain.category.anime.interactor

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import logcat.LogPriority
import tachiyomi.core.common.util.lang.withNonCancellableContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.anime.repository.AnimeCategoryRepository
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.model.CategoryUpdate
import tachiyomi.domain.category.model.moveCategoryAmongSiblings

class ReorderAnimeCategory(
    private val categoryRepository: AnimeCategoryRepository,
) {

    private val mutex = Mutex()

    suspend fun await(category: Category, target: Category) = withNonCancellableContext {
        mutex.withLock {
            val categories = categoryRepository.getAllAnimeCategories()
                .filterNot(Category::isSystemCategory)

            val reordered = categories.moveCategoryAmongSiblings(category.id, target.id)
            if (reordered === categories) {
                return@withNonCancellableContext Result.Unchanged
            }

            try {
                val updates = reordered.mapIndexed { index, category ->
                    CategoryUpdate(
                        id = category.id,
                        order = index.toLong(),
                    )
                }

                categoryRepository.updatePartialAnimeCategories(updates)
                Result.Success
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e)
                Result.InternalError(e)
            }
        }
    }

    sealed interface Result {
        data object Success : Result
        data object Unchanged : Result
        data class InternalError(val error: Throwable) : Result
    }
}
