package eu.kanade.tachiyomi.discovery

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.data.discovery.ExtensionHomeFilters
import eu.kanade.tachiyomi.data.discovery.ExtensionHomeManifest
import eu.kanade.tachiyomi.data.discovery.MangaHomeFilters
import eu.kanade.tachiyomi.data.discovery.extensionHomeBranding
import eu.kanade.tachiyomi.data.discovery.homeLogoAsset
import eu.kanade.tachiyomi.extension.ExtensionPackageInspector
import eu.kanade.tachiyomi.source.model.FilterList
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import tachiyomi.domain.discovery.HomeSourceLogoAsset
import tachiyomi.domain.discovery.SourceHomeSectionRole
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ExtensionHomeManifestTest {
    private val grouped = """{"id":"films","title":"Film","source":{"name":"Ciao","lang":"it"},
        "sections":[
          {"id":"day","title":"Giorno","group":{"id":"ranking","title":"Classifica","tab":"Giorno"}},
          {"id":"week","title":"Settimana","group":{"id":"ranking","title":"Classifica","tab":"Settimana"}}
        ]}"""

    @Test fun sectionGroupsAreOptionalAndKeepTheirSourceOwnedLabels() {
        val manifest = ExtensionHomeManifest.parse(wrap(grouped)).single()
        val sections = ExtensionHomeFilters.sections(manifest, AnimeFilterList())
        assertEquals(listOf("day", "week"), sections.map { it.id })
        assertEquals(listOf("Giorno", "Settimana"), sections.map { it.group?.tab })
        assertEquals(setOf("ranking"), sections.map { it.group?.id }.toSet())
        assertEquals(setOf("Classifica"), sections.map { it.group?.title }.toSet())
        assertEquals(null, ExtensionHomeManifest.parse(wrap(film)).single().sections.single().group)
    }

    @Test fun extensiveCollectionGroupsRemainBounded() {
        fun manifest(count: Int, baseCount: Int = count): String {
            val sections = (1..count).map { number ->
                """{"id":"shelf-$number","title":"Collection $number","role":"collection",
                    "group":{"id":"shelves","title":"Collections","tab":"Collection $number"}}"""
            }
            val base = sections.take(baseCount).joinToString(",")
            val extra = sections.drop(baseCount).joinToString(",")
            return """{"id":"books","title":"Books","source":{"name":"Fixture","lang":"all"},
                "sections":[$base],"additionalSections":[$extra]}"""
        }

        assertEquals(32, ExtensionHomeManifest.parse(wrap(manifest(32))).single().sections.size)
        assertEquals(48, ExtensionHomeManifest.parse(wrap(manifest(48))).single().sections.size)
        assertEquals(48, ExtensionHomeManifest.parse(wrap(manifest(48, 16))).single().sections.size)
        for (oversized in listOf(manifest(49), manifest(49, 16))) {
            assertEquals(listOf("films"), ExtensionHomeManifest.parse(wrap("$oversized,$film")).map { it.id })
        }
    }

    @Test fun additionalSectionsAppendAndShareIdAndGroupValidation() {
        val extra = """{"id":"month","title":"Mese","group":{"id":"ranking","title":"Classifica","tab":"Mese"}}"""
        fun append(declaration: String) = """${grouped.dropLast(1)},"additionalSections":[$declaration]}"""

        assertEquals(
            listOf("day", "week", "month"),
            ExtensionHomeManifest.parse(wrap(append(extra))).single().sections.map { it.id },
        )
        for (invalid in listOf(extra.replace("\"month\"", "\"day\""), extra.replace("\"Mese\"", "\"Giorno\""))) {
            assertEquals(listOf("films"), ExtensionHomeManifest.parse(wrap("${append(invalid)},$film")).map { it.id })
        }
    }

    @Test fun ambiguousOrMalformedGroupsCannotSuppressAValidSibling() {
        for (invalid in listOf(
            grouped.replace("\"ranking\"", "\"../ranking\""),
            grouped.replace("\"Classifica\"", "\"\""),
            grouped.replace("\"Classifica\"", "\"${"x".repeat(101)}\""),
            grouped.replace("\"tab\":\"Settimana\"", "\"tab\":\"Giorno\""),
            grouped.replace("\"tab\":\"Settimana\"", "\"tab\":\"\""),
            grouped.replaceFirst("\"Classifica\"", "\"Titolo diverso\""),
        )) {
            assertEquals(listOf("films"), ExtensionHomeManifest.parse(wrap("$invalid,$film")).map { it.id })
        }
    }

    @Test fun optionalPresentationWorksForAnySourceAndUnknownLayoutsFallBack() {
        val manifest = ExtensionHomeManifest.parse(
            wrap(
                film.replace(
                    "\"sections\":",
                    "\"primary\":true,\"sections\":",
                ).replace("\"title\":\"Più visti\"", "\"title\":\"Più visti\",\"layout\":\"featured\""),
            ),
        ).single()
        assertTrue(manifest.primary)
        assertEquals("featured", ExtensionHomeFilters.sections(manifest, AnimeFilterList()).single().layout)
        val unknown = manifest.copy(sections = manifest.sections.map { it.copy(layout = "future-layout") })
        assertEquals("posters", ExtensionHomeFilters.sections(unknown, AnimeFilterList()).single().layout)
        assertEquals(false, ExtensionHomeManifest.parse(wrap(film)).single().primary)
        val ranking = manifest.copy(sections = manifest.sections.map { it.copy(layout = "ranking") })
        assertEquals("ranking", ExtensionHomeFilters.sections(ranking, AnimeFilterList()).single().layout)
    }

    @Test fun optionalSurpriseActionsRequireReservedIds() {
        val declared = film.replace(
            "\"sections\":",
            "\"random\":{\"id\":\"random\",\"title\":\"Sorprendimi\"}," +
                "\"randomEpisode\":{\"id\":\"random-episode\",\"title\":\"Episodio casuale\"},\"sections\":",
        )
        val parsed = ExtensionHomeManifest.parse(wrap(declared)).single()
        assertEquals("random", ExtensionHomeFilters.random(parsed, AnimeFilterList())?.id)
        assertEquals("random-episode", ExtensionHomeFilters.randomEpisode(parsed, AnimeFilterList())?.id)
        assertTrue(
            ExtensionHomeManifest.parse(wrap(declared.replace("\"id\":\"random\"", "\"id\":\"search\""))).isEmpty(),
        )
    }

    @Test fun editorialRoleIsOptionalAndIndependentOfConcreteSourceRequests() {
        val source = wrap(grouped.replace("\"id\":\"day\"", "\"id\":\"day\",\"role\":\"collection\""))
        val manifest = ExtensionHomeManifest.parse(source).single()
        val anime = ExtensionHomeFilters.sections(manifest, AnimeFilterList())
        val manga = MangaHomeFilters.sections(manifest, FilterList())
        for (sections in listOf(anime, manga)) {
            assertEquals(SourceHomeSectionRole.COLLECTION, sections.first().editorialRole)
            assertEquals("day", sections.first().id)
            assertEquals("ranking", sections.first().group?.id)
            assertEquals("posters", sections.first().layout)
        }
        val future = ExtensionHomeManifest.parse(source.replace("\"collection\"", "\"future-role\"")).single()
        assertEquals(
            SourceHomeSectionRole.DEFAULT,
            ExtensionHomeFilters.sections(future, AnimeFilterList()).first().editorialRole,
        )
    }
    private val film = """{"id":"films","title":"Film","source":{"name":"Ciao","lang":"it"},
        "sections":[{"id":"popular","title":"Più visti"}]}"""
    private fun wrap(homes: String) = """{"version":1,"homes":[$homes]}"""

    @Test fun arbitraryExtensionsCanDeclareNewContentKinds() {
        val result = ExtensionHomeManifest.parse(wrap(film)).single()
        assertEquals("films", result.id)
        assertEquals("Ciao", result.source.name)
        assertEquals("Film", result.title)
    }

    @Test fun missingMalformedOversizedAndUnsupportedVersionsAreIgnored() {
        for (invalid in listOf(
            "",
            "{}",
            "<html>",
            wrap(film).replace("\"version\":1", "\"version\":2"),
            "x".repeat(65_537),
        )) {
            assertTrue(ExtensionHomeManifest.parse(invalid).isEmpty())
        }
    }

    @Test fun invalidSiblingDoesNotSuppressValidHome() {
        assertEquals("films", ExtensionHomeManifest.parse(wrap("{},$film")).single().id)
    }

    @Test fun duplicateIdentifiersInsideOneExtensionAreAmbiguous() {
        assertTrue(ExtensionHomeManifest.parse(wrap("$film,$film")).isEmpty())
    }

    @Test fun identifiersLabelsAndResourceLimitsAreValidated() {
        for (invalid in listOf(
            film.replace("\"films\"", "\"../films\""),
            film.replace("\"Film\"", "\"\""),
            film.replace("\"Film\"", "\"${"é".repeat(101)}\""),
            film.replace("\"popular\"", "\"search\""),
        )) {
            assertTrue(ExtensionHomeManifest.parse(wrap(invalid)).isEmpty())
        }
        assertTrue(ExtensionHomeManifest.parse(wrap(List(9) { film }.joinToString(","))).isEmpty())
    }

    @Test fun forwardCompatibleUnknownMetadataDoesNotBecomeExecutableConfiguration() {
        val input = wrap(
            film,
        ).replace("\"version\":1", "\"version\":1,\"remoteUrl\":\"https://example.invalid/ignored\"")
        assertEquals(ExtensionHomeManifest.parse(wrap(film)), ExtensionHomeManifest.parse(input))
    }

    @Test fun bridgeBrandingInheritsExistingAssetsPerVariant() {
        val bridgeCompact = "https://example.invalid/current/compact.webp"
        val baseCompact = "https://example.invalid/base/compact.png"
        val baseWordmark = "https://example.invalid/base/wordmark.png"
        val bridge = manifestWithBranding("""{"compact":"$bridgeCompact"}""")
        val native = manifestWithBranding("""{"compact":"$baseCompact","wordmark":"$baseWordmark"}""")

        val branding = extensionHomeBranding("org.example.source", "base-revision", bridge, listOf(native))

        assertEquals("org.example.source", branding.extensionPackage)
        assertEquals(
            listOf(
                HomeSourceLogoAsset.Remote(bridgeCompact),
                HomeSourceLogoAsset.Remote(baseCompact),
                HomeSourceLogoAsset.ExtensionIcon("org.example.source", "base-revision"),
            ),
            branding.compact,
        )
        assertEquals(listOf(HomeSourceLogoAsset.Remote(baseWordmark)), branding.wordmark)
    }

    @Test fun malformedBrandingDoesNotDiscardTheHomeOrItsOtherLogo() {
        for (invalid in listOf("false", "42", "[]", "null", "\"brand\"")) {
            val manifest = manifestWithBranding(invalid)
            val branding = extensionHomeBranding("org.example.source", "revision", manifest)
            assertEquals("films", manifest.id)
            assertEquals("popular", manifest.sections.single().id)
            assertEquals(listOf(HomeSourceLogoAsset.ExtensionIcon("org.example.source", "revision")), branding.compact)
            assertTrue(branding.wordmark.isEmpty())
        }

        val wordmark = "https://example.invalid/wordmark.png"
        val partial = manifestWithBranding("""{"compact":{},"wordmark":"$wordmark"}""")
        val partialBranding = extensionHomeBranding("org.example.source", "revision", partial)
        assertEquals(listOf(HomeSourceLogoAsset.Remote(wordmark)), partialBranding.wordmark)
    }

    @Test fun packagedLogoUsesOnlyTheArchiveThatSuppliedItsHome(@TempDir directory: Path) {
        val asset = "assets/aniyomi/branding/compact.png"
        val declaration = film.dropLast(1) + """, "archivePath":"another.apk", "branding":{"compact":"$asset"}}"""
        val json = wrap(declaration)
        val archive = directory.resolve("extension.apk").toAbsolutePath()
        ZipOutputStream(Files.newOutputStream(archive)).use { zip ->
            zip.putNextEntry(ZipEntry(ExtensionHomeManifest.ASSET_PATH))
            zip.write(json.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }

        val standalone = ExtensionHomeManifest.parse(json).single()
        assertNull(standalone.archivePath)
        assertNull(homeLogoAsset(asset, standalone.archivePath, "revision"))
        val apk = archive.toString()
        val verified = ExtensionPackageInspector.homes(apk).single()
        val branding = extensionHomeBranding("org.example.source", "revision", verified)
        assertEquals(apk, verified.archivePath)
        assertEquals(HomeSourceLogoAsset.Archive(apk, asset, "revision"), branding.compact.first())
    }

    @Test fun logoReferencesRejectUnsafePathsAndNonHttpUrls() {
        val archive = "extension.apk"
        val revision = "revision"
        for (invalid in listOf(
            "",
            "file:///storage/compact.png",
            "content://org.example/compact.png",
            "data:image/png;base64,abc",
            "ftp://example.invalid/compact.png",
            "//example.invalid/compact.png",
            "https:/compact.png",
            "https://user@example.invalid/compact.png",
            "https://example.invalid/compact.png\n",
            "https://example.invalid/${"x".repeat(2_048)}",
            "assets/aniyomi/../compact.png",
            "assets/aniyomi/%2e%2e/compact.png",
            "assets/aniyomi/compact.png?version=1",
            "assets/aniyomi/compact.svg",
            "assets/other/compact.png",
        )) {
            assertNull(homeLogoAsset(invalid, archive, revision), invalid)
        }
        for (valid in listOf("https://example.invalid/logo.png?v=2", "http://example.invalid/logo.webp")) {
            assertEquals(HomeSourceLogoAsset.Remote(valid), homeLogoAsset(valid, archive, revision))
        }
    }

    private fun manifestWithBranding(branding: String) =
        ExtensionHomeManifest.parse(wrap(film.dropLast(1) + """, "branding":$branding}""")).single()
}
