package it.lorelore.nyanime.settings.meaning

// The embeddings are normalized by the model. Keep the existing minimum similarity, and
// only include a second choice if its score is close to the best candidate.
private const val MIN_SIMILARITY = 0.48
private const val MAX_SCORE_GAP = 0.03
private const val MAX_SUGGESTIONS = 2

internal fun shouldSuggestSettings(query: String, hasDocuments: Boolean, hasMatches: Boolean): Boolean =
    !hasMatches && hasDocuments && query.count(Char::isLetterOrDigit) >= 4

internal fun relatedSettingIndices(needle: FloatArray, vectors: List<FloatArray>): IntArray {
    val ranked = vectors.mapIndexedNotNull { index, vector ->
        if (vector.size != needle.size) return@mapIndexedNotNull null
        val score = vector.indices.sumOf { vector[it].toDouble() * needle[it] }
        if (score.isFinite() && score >= MIN_SIMILARITY) index to score else null
    }.sortedByDescending { it.second }
    val best = ranked.firstOrNull()?.second ?: return IntArray(0)
    return ranked.take(MAX_SUGGESTIONS)
        .takeWhile { it.second >= best - MAX_SCORE_GAP }
        .map { it.first }
        .toIntArray()
}
