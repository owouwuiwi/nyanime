package tachiyomi.domain.discovery

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SourceHomeBrandingTest {
    private val packageName = "org.example.source"
    private val icon = HomeSourceLogoAsset.ExtensionIcon(packageName, "base-revision")
    private val compact = HomeSourceLogoAsset.Remote("https://example.invalid/compact.png")
    private val wordmark = HomeSourceLogoAsset.Remote("https://example.invalid/wordmark.png")

    @Test
    fun sourceRowsFromOnePackageShareCategoryBranding() {
        val first = SourceHomeBranding(packageName, compact = listOf(compact, icon))
        val second = SourceHomeBranding(packageName, compact = listOf(compact, icon), wordmark = listOf(wordmark))

        assertEquals(HomeSourceBrandMark(listOf(compact, wordmark, icon)), singleExtensionHomeBrand(listOf(first, second)))
    }

    @Test
    fun anExtensionStillCountsWhenItHasNoLogo() {
        val branded = SourceHomeBranding(packageName, compact = listOf(compact))
        val unbranded = SourceHomeBranding("org.example.other")

        assertNull(singleExtensionHomeBrand(listOf(branded, unbranded)))
    }

    @Test
    fun unknownOwnersAndEmptyCategoriesKeepTheirName() {
        val branded = SourceHomeBranding(packageName, compact = listOf(compact))

        assertNull(singleExtensionHomeBrand(emptyList()))
        assertNull(singleExtensionHomeBrand(listOf(branded, null)))
        assertNull(singleExtensionHomeBrand(listOf(null)))
        assertNull(singleExtensionHomeBrand(listOf(SourceHomeBranding(packageName))))
    }

    @Test
    fun categoryFallsBackToWordmarkThenIconAndSourceTabCanUseEither() {
        val withoutCompact = SourceHomeBranding(packageName, compact = listOf(icon), wordmark = listOf(wordmark))
        val iconOnly = withoutCompact.copy(wordmark = emptyList())

        assertEquals(HomeSourceBrandMark(listOf(wordmark, icon)), singleExtensionHomeBrand(listOf(withoutCompact)))
        assertEquals(HomeSourceBrandMark(listOf(icon)), singleExtensionHomeBrand(listOf(iconOnly)))
        assertEquals(HomeSourceBrandMark(listOf(wordmark)), withoutCompact.sourceMark())
        assertNull(iconOnly.sourceMark())
        assertEquals(HomeSourceBrandMark(listOf(icon)), iconOnly.sourceIcon())
    }
}
