package eu.kanade.tachiyomi.discovery

import eu.kanade.tachiyomi.data.discovery.MangaHomeItem
import eu.kanade.tachiyomi.data.discovery.MangaHomeChapter
import eu.kanade.tachiyomi.data.discovery.MangaHomeMerge
import eu.kanade.tachiyomi.data.discovery.MangaHomePage
import eu.kanade.tachiyomi.data.discovery.MangaHomePresentation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.manga.model.Manga

class MangaHomeMergeTest {
    @Test
    fun `different titles merge only when their shared catalogue id agrees`() {
        val first = item(1, "The First Title", mapOf("anilist" to 41))
        val translated = item(2, "Un titolo diverso", mapOf("anilist" to 41))
        val unrelated = item(3, "The First Title", mapOf("anilist" to 42))

        val result = MangaHomeMerge.merge(
            listOf(MangaHomePage(listOf(first), false), MangaHomePage(listOf(translated, unrelated), false)),
        )

        assertEquals(2, result.items.size)
        assertEquals(listOf(2L), result.items.first().alternateSources.map { it.source })
        assertEquals(3L, result.items.last().manga.source)
    }

    @Test
    fun `identical names without ids remain separate`() {
        val result = MangaHomeMerge.merge(
            listOf(
                MangaHomePage(listOf(item(1, "Same", emptyMap())), false),
                MangaHomePage(listOf(item(2, "Same", emptyMap())), false),
            ),
        )
        assertEquals(2, result.items.size)
    }

    @Test
    fun `conflicting public ids never merge even if one id agrees`() {
        val first = item(1, "Same", mapOf("anilist" to 41, "myanimelist" to 90))
        val other = item(2, "Same", mapOf("anilist" to 41, "myanimelist" to 91))

        val result = MangaHomeMerge.merge(
            listOf(
                MangaHomePage(listOf(first), false),
                MangaHomePage(listOf(other), false),
            ),
        )

        assertEquals(2, result.items.size)
    }

    @Test
    fun `earliest catalogue match takes priority over a later exact source key`() {
        val first = item(1, "First edition", mapOf("anilist" to 41))
        val later = item(2, "Later record", mapOf("anilist" to 42))
        val incoming = later.copy(presentation = MangaHomePresentation(catalogIds = mapOf("anilist" to 41)))

        val result = MangaHomeMerge.merge(listOf(MangaHomePage(listOf(first, later, incoming), false)))

        assertEquals(listOf(first.key, later.key), result.items.map { it.key })
        assertEquals(listOf(2L), result.items.first().alternateSources.map { it.source })
        assertEquals(later, result.items.last())
    }

    @Test
    fun `chapter events keep their owners across sources and paging even when work identity matches`() {
        val first = item(1, "Same work", mapOf("anilist" to 41))
        val second = item(2, "Same work", mapOf("anilist" to 41))
        fun event(item: MangaHomeItem, url: String) = item.copy(
            presentation = item.presentation!!.copy(
                id = "release",
                chapters = listOf(MangaHomeChapter(url, url)),
            ),
        )
        val english = event(first, "/read/31")
        val italian = event(second, "/leggi/29")
        val initial = MangaHomeMerge.merge(
            listOf(MangaHomePage(listOf(english), true), MangaHomePage(listOf(italian), false)),
            preferredSource = 2,
            preserveChapterEvents = true,
        )
        val repeated = MangaHomeMerge.merge(
            listOf(initial, MangaHomePage(listOf(english, italian), false)),
            preferredSource = 2,
            preserveChapterEvents = true,
        )
        assertEquals(
            listOf(1L to "/read/31", 2L to "/leggi/29"),
            repeated.items.map { it.manga.source to it.presentation!!.chapters.single().url },
        )
        assertEquals(initial.items.map { it.key }, repeated.items.map { it.key })
    }

    private fun item(source: Long, title: String, ids: Map<String, Long>) = MangaHomeItem(
        manga = Manga.create().copy(id = source, source = source, url = "/$source", title = title),
        presentation = MangaHomePresentation(catalogIds = ids),
    )
}
