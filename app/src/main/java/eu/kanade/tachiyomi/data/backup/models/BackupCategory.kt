// Modified for Nyanime.
package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.model.CategoryParentChange

@Serializable
class BackupCategory(
    @ProtoNumber(1) var name: String,
    @ProtoNumber(2) var order: Long = 0,
    @ProtoNumber(3) var id: Long = 0,
    // @ProtoNumber(3) val updateInterval: Int = 0, 1.x value not used in 0.x
    // Bump by 100 to specify this is a 0.x value
    @ProtoNumber(100) var flags: Long = 0,
    // Omitted in old backups. An empty parent name denotes an explicitly root-level category.
    @ProtoNumber(101) var parentName: String? = null,
    @ProtoNumber(102) var parentUpdatedAt: Long = 0,
) {
    fun toCategory(id: Long) = Category(
        id = id,
        name = this@BackupCategory.name,
        flags = this@BackupCategory.flags,
        order = this@BackupCategory.order,
        hidden = false,
    )
}

internal fun List<Category>.toCategoryBackups(): List<BackupCategory> {
    val categories = filterNot(Category::isSystemCategory)
    val names = categories.associate { it.id to it.name }
    return categories.map { category ->
        BackupCategory(
            id = category.id,
            name = category.name,
            order = category.order,
            flags = category.flags,
            parentName = category.parentId?.let { names[it] }.orEmpty(),
            parentUpdatedAt = category.parentUpdatedAt,
        )
    }
}

internal fun List<BackupCategory>.resolveCategoryParents(categories: List<Category>): Map<Long, CategoryParentChange> {
    val byName = categories.filterNot(Category::isSystemCategory).groupBy(Category::name)
    return buildMap {
        for (category in this@resolveCategoryParents.distinctBy(BackupCategory::name)) {
            val child = byName[category.name]?.singleOrNull() ?: continue
            val parentName = category.parentName ?: continue
            val parentId = if (parentName.isEmpty()) {
                null
            } else {
                byName[parentName]?.singleOrNull()?.id ?: continue
            }
            put(child.id, CategoryParentChange(parentId, category.parentUpdatedAt))
        }
    }
}
