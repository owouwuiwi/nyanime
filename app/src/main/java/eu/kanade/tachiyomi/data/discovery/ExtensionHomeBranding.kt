package eu.kanade.tachiyomi.data.discovery

import tachiyomi.domain.discovery.HomeSourceLogoAsset
import tachiyomi.domain.discovery.SourceHomeBranding
import java.net.URI

private const val MAX_LOGO_URL_LENGTH = 2_048
private val archiveLogoPath = Regex("assets/aniyomi/(?:[A-Za-z0-9_-]+/)*[A-Za-z0-9_.-]+\\.(?:png|webp|jpe?g)", RegexOption.IGNORE_CASE)

internal fun extensionHomeBranding(
    extensionPackage: String,
    baseRevision: String,
    declaration: ExtensionHomeManifest? = null,
    baseDeclarations: List<ExtensionHomeManifest> = emptyList(),
    revision: String = baseRevision,
): SourceHomeBranding {
    val inherited = baseDeclarations.sortedBy { it.id != declaration?.id }
    val declarations = (listOfNotNull(declaration) + inherited).distinct()
    fun assets(variant: String) = declarations.mapNotNull { manifest ->
        val value = manifest.logoDeclaration(variant) ?: return@mapNotNull null
        homeLogoAsset(value, manifest.archivePath, revision)
    }.distinct()
    return SourceHomeBranding(
        extensionPackage = extensionPackage,
        compact = assets("compact") + HomeSourceLogoAsset.ExtensionIcon(extensionPackage, baseRevision),
        wordmark = assets("wordmark"),
        compactDark = assets("compactDark"),
        wordmarkDark = assets("wordmarkDark"),
    )
}

internal fun homeLogoAsset(value: String, archivePath: String?, revision: String): HomeSourceLogoAsset? {
    if (value.isBlank() || value.length > MAX_LOGO_URL_LENGTH || value.any(Char::isISOControl)) return null
    if (archivePath != null && archiveLogoPath.matches(value)) return HomeSourceLogoAsset.Archive(archivePath, value, revision)
    val uri = runCatching { URI(value) }.getOrNull() ?: return null
    if (uri.scheme !in setOf("http", "https") || uri.host.isNullOrBlank() || uri.userInfo != null) return null
    return HomeSourceLogoAsset.Remote(uri.toASCIIString())
}
