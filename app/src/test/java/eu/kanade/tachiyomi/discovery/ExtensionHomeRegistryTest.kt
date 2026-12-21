package eu.kanade.tachiyomi.discovery

import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.data.discovery.DiscoverySourceService
import eu.kanade.tachiyomi.data.discovery.ExtensionHomeManifest
import eu.kanade.tachiyomi.data.discovery.ExtensionHomeRegistry
import eu.kanade.tachiyomi.data.layer.MangaLayerRegistry
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference
import tachiyomi.domain.discovery.SourceHomeListing
import tachiyomi.domain.source.anime.service.AnimeSourceManager

class ExtensionHomeRegistryTest {
    private val source = source()
    private val installed = MutableStateFlow(listOf(extension(source)))
    private val registered = MutableStateFlow<List<AnimeSource>>(listOf(source))
    private val readWhileReplacing = Channel<Unit>(Channel.CONFLATED)
    private val revision = MutableStateFlow(0L)
    private var bridgeSnapshot: MangaLayerRegistry.HomeSnapshot? = null
    private var enabled = true

    private val registry = ExtensionHomeRegistry(
        manager = mockk<AnimeSourceManager> {
            every { isInitialized } returns MutableStateFlow(true)
            every { sources } returns registered
            every { getAll() } answers {
                registered.value.also {
                    val expected = installed.value.singleOrNull()?.sources?.single()
                    if (expected != null && it.single() !== expected) readWhileReplacing.trySend(Unit)
                }
            }
        },
        extensions = mockk<AnimeExtensionManager> { every { installedExtensionsFlow } returns installed },
        visibility = mockk<DiscoverySourceService> { every { isEnabled(any(), false) } answers { enabled } },
        preferences = mockk<SourcePreferences> {
            every { disabledAnimeSources() } returns preference(emptySet())
            every { enabledLanguages() } returns preference(setOf("it"))
            every { showNsfwSource() } returns preference(false)
            every { incognitoAnimeExtensions() } returns preference(emptySet())
        },
        base = mockk<BasePreferences> {
            every { downloadedOnly() } returns preference(false)
            every { incognitoMode() } returns preference(false)
        },
        incognito = mockk(relaxed = true),
        manifests = { emptyList() },
        layers = mockk<MangaLayerRegistry> {
            every { revision } returns this@ExtensionHomeRegistryTest.revision
            every { animeHomes(any()) } answers { bridgeSnapshot }
        },
    )

    @Test
    fun repeatedAccessChecksReuseDeclarationsAndStillRespectVisibilityAndReplacements() {
        fun snapshot(title: String) = MangaLayerRegistry.HomeSnapshot(
            listOf(source),
            mapOf(source to MangaLayerRegistry.Home(listOf(home("live", title)), "v1")),
        )
        bridgeSnapshot = snapshot("Concerti")
        val original = registry.current().homes.single()
        repeat(10) {
            assertEquals(original, registry.access(original.key).source)
            assertEquals(original, registry.groupAccess("live").group!!.providers.single())
        }
        verify(exactly = 1) { source.getFilterList() }
        bridgeSnapshot = snapshot("Dirette")
        val changed = registry.access(original.key).source!!
        assertEquals("Dirette", changed.title)
        installed.value = listOf(extension(source).copy(contentRevision = "new-package"))
        assertTrue(changed.revision != registry.access(original.key).source!!.revision)
        enabled = false
        assertTrue(registry.current().homes.isEmpty())
        enabled = true
        assertEquals("Dirette", registry.access(original.key).source!!.title)
    }

    @Test
    fun `Home waits for bridges, shows their categories and then removes uninstalled categories`() = runBlocking {
        val listings = Channel<SourceHomeListing>(Channel.UNLIMITED)
        val observer = launch { registry.observe().collect { listings.send(it) } }
        try {
            withTimeout(5_000) {
                assertTrue(listings.receive().loading)
                assertTrue(registry.current().loading)

                val declaredHomes = listOf(home("concerts", "Concerti"), home("archive", "Archivio"))
                bridgeSnapshot = MangaLayerRegistry.HomeSnapshot(
                    listOf(source),
                    mapOf(source to MangaLayerRegistry.Home(declaredHomes, "v1")),
                )
                revision.value++
                assertEquals(listOf("Archivio", "Concerti"), listings.receive().groups.map { it.title })

                installed.value = listOf(extension(source())) // The source manager still holds the old instance.
                readWhileReplacing.receive()
                assertTrue(registry.current().loading)

                installed.value = emptyList()
                val removed = listings.receive()
                assertFalse(removed.loading)
                assertTrue(removed.groups.isEmpty())
                assertFalse(removed.nativeFallback)
            }
        } finally {
            observer.cancel()
        }
    }

    private fun home(id: String, title: String) = ExtensionHomeManifest(
        id,
        title,
        ExtensionHomeManifest.Source("Example", "it"),
        sections = listOf(ExtensionHomeManifest.Section("recent", "Recent")),
    )

    private fun source() = mockk<AnimeCatalogueSource> {
        every { id } returns 1L
        every { name } returns "Example"
        every { lang } returns "it"
        every { getFilterList() } returns AnimeFilterList()
    }

    private fun extension(source: AnimeSource) = AnimeExtension.Installed(
        name = "Example",
        pkgName = "test.example",
        versionName = "1",
        versionCode = 1,
        libVersion = 14.0,
        lang = "it",
        isNsfw = false,
        isTorrent = false,
        pkgFactory = null,
        sources = listOf(source),
        icon = null,
        isShared = false,
    )

    private fun <T> preference(value: T) = mockk<Preference<T>> {
        every { changes() } returns flowOf(value)
        every { get() } returns value
    }
}
