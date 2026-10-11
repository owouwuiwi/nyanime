package tachiyomi.domain.discovery

/** An optional logo declared by an enabled source or supplied by its installed APK. */
sealed interface HomeSourceLogoAsset {
    data class Remote(val url: String) : HomeSourceLogoAsset

    data class Archive(val apk: String, val path: String, val revision: String) : HomeSourceLogoAsset

    data class ExtensionIcon(val packageName: String, val revision: String) : HomeSourceLogoAsset
}

data class HomeSourceBrandMark(
    val assets: List<HomeSourceLogoAsset>,
    val darkAssets: List<HomeSourceLogoAsset> = emptyList(),
) {
    fun forTheme(dark: Boolean): List<HomeSourceLogoAsset> =
        if (dark) (darkAssets + assets).distinct() else assets
}

data class SourceHomeBranding(
    val extensionPackage: String,
    val compact: List<HomeSourceLogoAsset> = emptyList(),
    val wordmark: List<HomeSourceLogoAsset> = emptyList(),
    val compactDark: List<HomeSourceLogoAsset> = emptyList(),
    val wordmarkDark: List<HomeSourceLogoAsset> = emptyList(),
) {
    fun sourceMark(): HomeSourceBrandMark? = mark(wordmark, wordmarkDark)

    fun sourceIcon(): HomeSourceBrandMark? = mark(compact, compactDark)
}

/** One package can expose several Home variants. Unbranded packages still count. */
fun singleExtensionHomeBrand(members: List<SourceHomeBranding?>): HomeSourceBrandMark? {
    if (members.isEmpty() || members.any { it == null }) return null
    val extensions = members.filterNotNull().groupBy { it.extensionPackage }
    val variants = extensions.values.singleOrNull() ?: return null
    val compact = variants.flatMap { it.compact }.distinct()
    val wordmarks = variants.flatMap { it.wordmark }.distinct()
    val darkCompact = variants.flatMap { it.compactDark }.distinct()
    val darkWordmarks = variants.flatMap { it.wordmarkDark }.distinct()
    val icons = compact.filterIsInstance<HomeSourceLogoAsset.ExtensionIcon>()
    val logos = compact.filterNot { it is HomeSourceLogoAsset.ExtensionIcon }
    return mark(
        assets = (logos + wordmarks + icons).distinct(),
        darkAssets = (darkCompact + logos + darkWordmarks).takeIf { darkCompact.isNotEmpty() || darkWordmarks.isNotEmpty() }
            .orEmpty().distinct(),
    )
}

private fun mark(assets: List<HomeSourceLogoAsset>, darkAssets: List<HomeSourceLogoAsset>): HomeSourceBrandMark? =
    if (assets.isEmpty() && darkAssets.isEmpty()) null else HomeSourceBrandMark(assets, darkAssets)
