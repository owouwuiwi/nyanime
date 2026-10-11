package eu.kanade.tachiyomi.source

import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.source.anime.isTorrentSource
import kotlinx.coroutines.CancellationException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class SourceDisplayTest {
    private val languages = setOf("it", "en", "all", "other")

    @Test
    fun objectIdentityIsNeverPresentedAsASourceName() {
        val plain = object {
            override fun hashCode(): Int = error("Object.toString should never run")
        }
        assertEquals("Catalogo (IT)", plain.sourceDisplayName("Catalogo", "it", languages))
        assertEquals("Catalogo", plain.sourceDisplayName("Catalogo", "", languages))
        assertEquals("Catalogo", plain.sourceDisplayName("Catalogo", "it", setOf("it", "all")))
        assertEquals("Catalogo (IT)", plain.sourceDisplayName("Catalogo", "it", setOf("en")))
    }

    @Test
    fun customLabelsAreRespectedAndBrokenLabelsFallBackToMetadata() {
        val custom = object {
            override fun toString() = "Catalogo · sottotitoli"
        }
        val incompatible = object {
            override fun toString(): String = throw NoSuchMethodError()
        }
        assertEquals("Catalogo · sottotitoli", custom.sourceDisplayName("Catalogo", "it", languages))
        assertEquals("Catalogo", custom.sourceDisplayName("Catalogo", "it", setOf("it")))
        assertEquals("Catalogo (IT)", incompatible.sourceDisplayName("Catalogo", "it", languages))
    }

    @Test
    fun cancelledMetadataIsNotSilentlyReplaced() {
        val cancelled = object {
            override fun toString(): String = throw CancellationException()
        }
        assertThrows(CancellationException::class.java) {
            cancelled.sourceDisplayName("Catalogo", "it", languages)
        }
    }

    @Test
    fun refreshingOrUninstalledExtensionsDoNotEnableTorrentSupport() {
        assertFalse(emptyList<AnimeExtension.Installed>().isTorrentSource(7L))
    }
}
