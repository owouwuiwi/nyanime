package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.resolveCategoryParents
import eu.kanade.tachiyomi.data.backup.models.toCategoryBackups
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.model.CategoryParentChange

@OptIn(ExperimentalSerializationApi::class)
class CategoryHierarchyBackupTest {
    @Test
    fun `old category backup leaves the existing hierarchy unspecified`() {
        val encoded = ProtoBuf.encodeToByteArray(OldCategory.serializer(), OldCategory("Archive", 3))
        val restored = ProtoBuf.decodeFromByteArray(BackupCategory.serializer(), encoded)

        assertEquals("Archive", restored.name)
        assertEquals(3L, restored.order)
        assertNull(restored.parentName)
        assertEquals(emptyMap<Long, CategoryParentChange>(), listOf(restored).resolveCategoryParents(listOf(category(1, "Archive"))))
    }

    @Test
    fun `hierarchy follows category names after restore reassigns local IDs`() {
        val original = listOf(
            category(1, "Archive"),
            category(2, "Favorites").copy(parentId = 1L, parentUpdatedAt = 100),
        )
        val destination = listOf(category(12, "Favorites"), category(90, "Archive"))
        assertEquals(
            mapOf(90L to CategoryParentChange(null, 0L), 12L to CategoryParentChange(90L, 100L)),
            original.toCategoryBackups().resolveCategoryParents(destination),
        )
    }

    private fun category(id: Long, name: String) = Category(id, name, id, 0, hidden = false)

    @Serializable
    private data class OldCategory(@ProtoNumber(1) val name: String, @ProtoNumber(2) val order: Long)
}
