package eu.kanade.tachiyomi.data.download.anime

import tachiyomi.domain.items.episode.model.Episode
import java.util.Locale

internal fun matchEpisodeImports(fileNames: List<String>, episodes: List<Episode>): List<Episode?> {
    val names = episodes.groupBy { it.name.lowercase(Locale.ROOT) }
    val numbering = episodes.filter(Episode::isRecognizedNumber).groupBy(Episode::episodeNumber)
    val seasonal = episodes.mapNotNull { episode ->
        seasonNumber(episode.name)?.let { it to episode }
    }.groupBy({ it.first }, { it.second })
    val matches = fileNames.map { name ->
        if (name.episodeImportFormat() == null) return@map null
        val stem = name.substringBeforeLast('.').trim()
        names[stem.lowercase(Locale.ROOT)]?.let { return@map it.singleOrNull() }
        val label = decorations.replace(stem, "").replace('_', ' ').trim()
        if (explicitSeason.containsMatchIn(label)) {
            return@map seasonNumber(label)?.let { seasonal[it]?.singleOrNull() }
        }
        val numbered = labelledEpisode.findAll(label).take(2).toList()
        val match = if (numbered.isEmpty()) standaloneEpisode.find(label) else numbered.singleOrNull()
        val number = match?.groupValues?.get(1)?.toDoubleOrNull() ?: return@map null
        numbering[number]?.singleOrNull()
    }
    val counts = matches.filterNotNull().groupingBy(Episode::id).eachCount()
    return matches.map { episode -> episode?.takeIf { counts[it.id] == 1 } }
}

internal fun String.episodeImportFormat(): VideoTransferFormat? = when (substringAfterLast('.', "").lowercase(Locale.ROOT)) {
    "mp4" -> VideoTransferFormat.MP4
    "mkv" -> VideoTransferFormat.MKV
    else -> null
}

private fun seasonNumber(name: String): Pair<Int, Int>? = explicitSeason.findAll(name).take(2).singleOrNull()?.let {
    val season = it.groupValues[1].toIntOrNull() ?: return null
    val episode = it.groupValues[2].toIntOrNull() ?: return null
    season to episode
}

private val decorations = Regex("""\[[^\]]*]|\([^)]*\)""")
private val explicitSeason = Regex(
    """(?<![a-z0-9])(?:s|season)\s*(\d+)\s*[-_]?\s*(?:e|episode)\s*(\d+)(?:v\d+)?(?![a-z0-9.])""",
    RegexOption.IGNORE_CASE,
)
private const val EPISODE_NUMBER = """(\d+(?:\.\d+)?)(?:v\d+)?"""
private val labelledEpisode = Regex(
    """(?<![a-z0-9])(?:episodes?|ep|e)[ ._-]*$EPISODE_NUMBER(?![a-z0-9.])""",
    RegexOption.IGNORE_CASE,
)
private val standaloneEpisode = Regex("""(?:^|\s+-\s+)$EPISODE_NUMBER$""", RegexOption.IGNORE_CASE)
