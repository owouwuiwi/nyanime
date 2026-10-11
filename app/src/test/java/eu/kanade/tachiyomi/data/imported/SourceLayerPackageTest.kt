package eu.kanade.tachiyomi.data.imported

import eu.kanade.tachiyomi.data.layer.MangaLayerDeclaration
import eu.kanade.tachiyomi.data.layer.MangaLayerTarget
import eu.kanade.tachiyomi.data.layer.SourceLayerFeature
import eu.kanade.tachiyomi.data.layer.SourceLayerPresentation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Locale

class SourceLayerPackageTest {
    private val authorSigner = "a".repeat(64)
    private val baseSigner = "b".repeat(64)
    private val archiveHash = "c".repeat(64)
    private val otherSigner = "d".repeat(64)
    private val repository = "https://example.invalid/repo"
    private val manga = MangaLayerTarget(
        packageName = "test.original.manga",
        sourceId = 42001L,
        signer = baseSigner,
        minVersionCode = 106030,
        maxVersionCode = 106045,
        capabilities = setOf("home", "reader"),
    )

    @Test
    fun `legacy manga envelope accepts an omitted target medium`() {
        val manifest = ExtensionPackageMetadata.json.decodeFromString<ExtensionPackageManifest>(
            """
            {
              "schema":2, "packageName":"test.publisher.layer", "name":"Example layer",
              "versionCode":2, "versionName":"1.0.2", "medium":"manga-layer", "extensionLib":1.0,
              "entryPoints":["test.publisher.layer.Factory"], "sources":[], "hashes":{},
              "mangaLayer":{"api":1,"targets":[{
                "packageName":"test.original.manga", "sourceId":42001,
                "signer":"$baseSigner", "minVersionCode":106030, "maxVersionCode":106045,
                "capabilities":["home","reader"]
              }]}
            }
            """.trimIndent(),
        )
        assertEquals(manga, manifest.mangaLayer?.targets?.single())
        assertTrue(manifest.isLayer)
        assertTrue(ImportedApkRepository.compatible(manifest, "apk"))
        assertFalse(ImportedApkRepository.compatible(manifest, "rin"))
        assertTrue(manifest.preservesSourceIds(emptyList()))
        assertFalse(manifest.preservesSourceIds(listOf(manga.sourceId)))
    }

    @Test
    fun `generic envelope covers separate manga anime news and TV capability scopes`() {
        val anime = target("anime", setOf("catalog", "player"))
        val news = target("news", setOf("feed", "article", "search"))
        val tv = target("tv", setOf("catalog", "guide", "player")).copy(
            requires = mapOf("guide" to setOf("catalog")),
        )
        val generic = manifest(targets = listOf(manga, anime, news, tv))
        assertTrue(generic.validMangaLayer())
        assertTrue(ImportedApkRepository.compatible(generic, "apk"))
        assertFalse(generic.copy(medium = ExtensionPackageManifest.MANGA_LAYER).validMangaLayer())
        assertTrue(manga.supports(106030))
        assertTrue(manga.supports(106045))
        assertFalse(manga.supports(106029))
        assertFalse(manga.supports(106046))
    }

    @Test
    fun `layers reject malformed publisher and capability scopes`() {
        listOf(
            manga.copy(signer = "unsigned"),
            manga.copy(capabilities = setOf("guide")),
            manga.copy(requires = mapOf("reader" to setOf("player"))),
            manga.copy(sourceId = 0),
            manga.copy(maxVersionCode = 106029),
            target("news", setOf("feed")).copy(sourceId = 10),
            target("tv", setOf("reader")),
            target("anime", setOf("guide")),
            target("unknown", setOf("catalog")),
            manga.copy(packageName = "test.publisher.layer"),
        ).forEach {
            assertFalse(manifest(targets = listOf(it)).validMangaLayer(), it.toString())
        }
        assertFalse(manifest(targets = listOf(manga, manga)).validMangaLayer())
        assertFalse(manifest().copy(schema = 1).validMangaLayer())
        assertFalse(manifest().copy(extensionLib = 2.0).validMangaLayer())
        assertFalse(manifest().copy(mangaLayer = null).validMangaLayer())
        assertFalse(manifest().copy(sources = listOf(ExtensionPackageSource(14, "New source", "it"))).validMangaLayer())
        assertFalse(manifest().copy(optionalFactories = listOf("test.publisher.OtherFactory")).validMangaLayer())
    }

    @Test
    fun `automatic layer update must preserve author origin and the approved scope`() {
        val original = manifest()
        val installed = record(original)
        val update = entry(original.copy(versionCode = 3, versionName = "1.0.3"))
        assertTrue(ApkRevisionPolicy.accepts(update, installed))
        listOf(
            update.copy(signer = otherSigner),
            update.copy(repository = "https://elsewhere.invalid/repo"),
            update.copy(requiresAndroid = true),
            update.copy(format = "rin"),
            update.copy(manifest = update.manifest.copy(medium = ExtensionPackageManifest.MANGA_LAYER)),
            update.copy(manifest = update.manifest.withTargets(manga.copy(signer = otherSigner))),
            update.copy(manifest = update.manifest.withTargets(manga.copy(capabilities = setOf("home", "reader", "identity")))),
            update.copy(manifest = update.manifest.withTargets(manga, target("anime", setOf("player")))),
        ).forEach { assertFalse(ApkRevisionPolicy.accepts(it, installed), it.toString()) }

        val narrower = update.manifest.withTargets(manga.copy(capabilities = setOf("home")))
        assertTrue(ApkRevisionPolicy.accepts(entry(narrower), installed))
        assertFalse(ApkRevisionPolicy.accepts(update.copy(manifest = update.manifest.copy(versionCode = 4)), record(narrower)))

        val disallowed = update.manifest.withTargets(manga, target("news", setOf("feed")))
        assertTrue(LocalApkImportPolicy.accepts(record(disallowed), installed))
    }

    @Test
    fun `same scope updates can follow newer base versions and replace a factory implementation`() {
        val tv = target("tv", setOf("catalog", "guide"))
        val original = manifest(targets = listOf(manga, tv))
        val update = original.copy(versionCode = 3, entryPoints = listOf("test.publisher.OtherFactory")).withTargets(
            tv.copy(requires = mapOf("guide" to setOf("catalog"))),
            manga.copy(minVersionCode = 106031, maxVersionCode = null),
        )
        assertTrue(ApkRevisionPolicy.accepts(entry(update), record(original)))

        val declarative = original.copy(entryPoints = emptyList())
        assertFalse(ApkRevisionPolicy.accepts(entry(update), record(declarative)))
        assertTrue(LocalApkImportPolicy.accepts(record(update), record(declarative)))
        assertTrue(ApkRevisionPolicy.accepts(entry(update.copy(entryPoints = emptyList())), record(original)))
    }

    @Test
    fun `author descriptions are optional and may be translated without changing approval`() {
        val original = manifest()
        val translations = mapOf(
            "en" to SourceLayerPresentation("Adds a Home.", listOf(SourceLayerFeature("Recent releases", "Shows the latest chapters."))),
            "it" to SourceLayerPresentation("Aggiunge una Home.", listOf(SourceLayerFeature("Novità", "Mostra gli ultimi capitoli."))),
        )
        val translated = original.copy(
            versionCode = 3,
            mangaLayer = requireNotNull(original.mangaLayer).copy(presentation = translations),
        )
        val update = ExtensionPackageMetadata.json.decodeFromString<ExtensionPackageManifest>(ExtensionPackageMetadata.json.encodeToString(translated))
        val declaration = requireNotNull(update.mangaLayer)
        assertEquals(null, original.mangaLayer?.presentationFor(Locale.ITALY))
        assertEquals("Aggiunge una Home.", declaration.presentationFor(Locale.ITALY)?.summary)
        assertEquals("Adds a Home.", declaration.presentationFor(Locale.JAPAN)?.summary)
        assertTrue(ApkRevisionPolicy.accepts(entry(update), record(original)))
        assertFalse(declaration.copy(presentation = mapOf("?" to declaration.presentation.getValue("en"))).valid())
    }

    @Test
    fun `a rejected layer candidate does not affect a valid base update`() {
        val layer = manifest()
        val original = ExtensionPackageManifest(
            schema = 1,
            packageName = manga.packageName,
            name = "Original base",
            versionCode = 106031,
            versionName = "1.6.31",
            medium = "manga",
            extensionLib = 1.6,
            entryPoints = listOf("test.original.manga.Factory"),
            sources = listOf(ExtensionPackageSource(manga.sourceId, "Original", "it")),
            hashes = emptyMap(),
        )
        val base = record(original, signer = baseSigner)
        val nextBase = entry(original.copy(versionCode = 106032, versionName = "1.6.32"), signer = baseSigner)
        val badLayer = entry(layer.copy(versionCode = 3), signer = otherSigner)
        val nextLayer = entry(layer.copy(versionCode = 3))
        assertEquals(listOf(nextBase), ApkRevisionPolicy.updates(listOf(badLayer, nextBase), listOf(base, record(layer))))
        assertEquals(
            listOf(nextBase, nextLayer),
            ApkRevisionPolicy.updates(listOf(nextLayer, nextBase), listOf(base, record(layer))),
        )
    }

    private fun target(medium: String, capabilities: Set<String>) = MangaLayerTarget(
        packageName = "test.original.$medium",
        sourceId = if (medium == "news") 0 else 71,
        signer = baseSigner,
        minVersionCode = 1,
        capabilities = capabilities,
        medium = medium,
    )

    private fun manifest(targets: List<MangaLayerTarget> = listOf(manga)) = ExtensionPackageManifest(
        schema = 2,
        packageName = "test.publisher.layer",
        name = "Example layer",
        versionCode = 2,
        versionName = "1.0.2",
        medium = ExtensionPackageManifest.LAYER,
        extensionLib = 1.0,
        entryPoints = listOf("test.publisher.layer.Factory"),
        sources = emptyList(),
        hashes = emptyMap(),
        mangaLayer = MangaLayerDeclaration(1, targets),
    )

    private fun ExtensionPackageManifest.withTargets(vararg targets: MangaLayerTarget) =
        copy(mangaLayer = MangaLayerDeclaration(1, targets.toList()))

    private fun record(manifest: ExtensionPackageManifest, signer: String = authorSigner) =
        ImportedApkRecord(manifest, signer, archiveHash, repository, "$archiveHash.apk", format = "apk")

    private fun entry(manifest: ExtensionPackageManifest, signer: String = authorSigner) =
        ApkCatalogueEntry(manifest, "$repository/example.apk", archiveHash, signer, repository, format = "apk")
}
