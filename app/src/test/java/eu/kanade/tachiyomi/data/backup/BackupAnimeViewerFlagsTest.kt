package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.create.creators.AnimeBackupCreator
import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime

class BackupAnimeViewerFlagsTest {
    @Test
    fun `legacy backups restore intro duration without treating airing data as a setting`() {
        val legacy = LegacyAnime(1, "/legacy", 0xA023071C.toInt())
        val bytes = ProtoBuf.encodeToByteArray(LegacyAnime.serializer(), legacy)
        val restored = ProtoBuf.decodeFromByteArray(BackupAnime.serializer(), bytes).getAnimeImpl()

        assertEquals(28L, restored.viewerFlags)
    }

    @Test
    fun `current backups preserve intro settings and the previous reader can still open them`() = runTest {
        val airingCache = Anime.ANIME_AIRING_TIME_MASK or Anime.ANIME_AIRING_EPISODE_MASK
        val settings = listOf(Anime.ANIME_INTRO_DISABLE_MASK, 28L)
        val entries = settings.mapIndexed { index, flags ->
            Anime.create().copy(id = index.toLong(), url = "/$index", viewerFlags = flags or airingCache)
        }
        val options = BackupOptions(categories = false, chapters = false, tracking = false, history = false)
        val creator = AnimeBackupCreator(mockk(), mockk(), mockk(), mockk())

        for ((expected, archived) in settings.zip(creator(entries, options))) {
            val bytes = ProtoBuf.encodeToByteArray(BackupAnime.serializer(), archived)
            val previous = ProtoBuf.decodeFromByteArray(LegacyAnime.serializer(), bytes)
            val current = ProtoBuf.decodeFromByteArray(BackupAnime.serializer(), bytes)

            assertEquals(expected.toInt(), previous.viewerFlags)
            assertEquals(expected, current.getAnimeImpl().viewerFlags)
        }
    }

    @Serializable
    private data class LegacyAnime(
        @ProtoNumber(1) val source: Long,
        @ProtoNumber(2) val url: String,
        @ProtoNumber(103) val viewerFlags: Int = 0,
    )
}
