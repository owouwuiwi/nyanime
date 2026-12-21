package eu.kanade.tachiyomi.data.interests

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class InterestTitleTest {
    private val video = InterestMedia.VIDEO
    private val title =
        InterestTitle(video, 42, listOf(" Adventure ", "adventure", "unknown", "https://local", "34", "Mystery"))
    private val enabled = HomeInterestState(enabled = true)

    @Test
    fun afterOptingInYouCanStartWithOnlyValidLabelsOrTheCurrentSource() {
        val options = title.controls(enabled) { _, _, _ -> true }
        assertEquals(listOf("adventure", "mystery", "42"), options.map { it.key.value })
        assertTrue(options.all { it.choice == InterestChoice.AUTO && it.works == 0 })
        assertTrue(enabled.profile.topics.isEmpty())
    }

    @Test
    fun hiddenVariantsIncognitoAndDisabledModesOfferNoControls() {
        val alternate = title.copy(variants = listOf(InterestTitle.Variant(7, listOf("private"))))
        assertTrue(alternate.controls(enabled) { _, id, _ -> id == 42L }.isEmpty())
        assertTrue(alternate.controls(enabled) { _, _, labels -> "private" !in labels }.isEmpty())
        val restricted = listOf(
            HomeInterestState.Loading,
            HomeInterestState.Inactive,
            enabled.copy(private = true),
            enabled.copy(unavailable = true),
        )
        restricted.forEach { state ->
            assertTrue(title.controls(state) { _, _, _ -> error("no source access expected") }.isEmpty())
        }
    }

    @Test
    fun theCurrentRuleIsShownWithoutConflatingVideoAndManga() {
        val key = InterestKey.source(video, 42)
        val rule = InterestPreferences(enabled = true).choose(key, InterestChoice.EXCLUDE)
        val snapshot = enabled.copy(profile = InterestProfile.build(emptyList(), rule, 42))
        assertEquals(InterestChoice.EXCLUDE, title.controls(snapshot) { _, _, _ -> true }.last().choice)
        val other = title.copy(media = InterestMedia.MANGA)
        assertEquals(InterestChoice.AUTO, other.controls(snapshot) { _, _, _ -> true }.last().choice)
    }
}
