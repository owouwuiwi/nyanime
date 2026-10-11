package eu.kanade.tachiyomi.data.extensionsafety

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Only compare with the hash selected locally. Never follow links embedded in a response. */
internal object VirusTotalReports {
    val hex = Regex("[0-9a-fA-F]{64}")
    val analysisId = Regex("[A-Za-z0-9_+-]{1,254}={0,2}")
    private val categories = listOf("malicious", "suspicious", "harmless", "undetected")
    private val errors = setOf("failure", "timeout", "confirmed-timeout", "type-unsupported")

    fun file(document: JsonObject, hash: String): VirusTotalResult {
        val data = document.obj("data") ?: return VirusTotalResult.InvalidResponse
        val attributes = data.obj("attributes") ?: return VirusTotalResult.InvalidResponse
        if (data.text("type") != "file" ||
            !hash.equals(data.text("id"), ignoreCase = true) ||
            !hash.equals(attributes.text("sha256"), ignoreCase = true)
        ) {
            return VirusTotalResult.InvalidResponse
        }
        return report(attributes, "last_analysis_")
    }

    fun submission(document: JsonObject): VirusTotalResult {
        val data = document.obj("data") ?: return VirusTotalResult.InvalidResponse
        val id = data.text("id") ?: return VirusTotalResult.InvalidResponse
        if (data.text("type") != "analysis" || !analysisId.matches(id)) return VirusTotalResult.InvalidResponse
        return VirusTotalResult.Submitted(id)
    }

    fun analysis(document: JsonObject, id: String, hash: String): VirusTotalResult {
        val data = document.obj("data") ?: return VirusTotalResult.InvalidResponse
        if (data.text("type") != "analysis" || data.text("id") != id) return VirusTotalResult.InvalidResponse
        val attributes = data.obj("attributes") ?: return VirusTotalResult.InvalidResponse
        val fingerprint = document.obj("meta")?.obj("file_info")?.text("sha256")
        if (fingerprint != null && !hash.equals(fingerprint, ignoreCase = true)) {
            return VirusTotalResult.InvalidResponse
        }
        return when (attributes.text("status")) {
            "queued", "in-progress" -> VirusTotalResult.Pending
            "completed" -> if (fingerprint == null) VirusTotalResult.InvalidResponse else report(attributes, "")
            else -> VirusTotalResult.InvalidResponse
        }
    }

    private fun report(attributes: JsonObject, prefix: String): VirusTotalResult {
        val date = attributes.number(prefix + "date") ?: return VirusTotalResult.Inconclusive
        if (date !in 1L..(System.currentTimeMillis() / 1_000 + 300)) return VirusTotalResult.Inconclusive
        val stats = attributes.obj(prefix + "stats") ?: return VirusTotalResult.Inconclusive
        if (!stats.keys.containsAll(categories)) return VirusTotalResult.Inconclusive
        val counts = stats.keys.associateWith { name ->
            if (name !in categories && name !in errors) return VirusTotalResult.Inconclusive
            val count = stats.number(name) ?: return VirusTotalResult.Inconclusive
            if (count !in 0L..10_000L) return VirusTotalResult.Inconclusive
            count.toInt()
        }
        val engines = categories.sumOf { counts.getValue(it) }
        if (engines == 0) return VirusTotalResult.Inconclusive
        // A missing breakdown, or an unfinished analysis with partial rows, cannot certify zero detections.
        val entries = attributes.obj(prefix + "results") ?: return VirusTotalResult.Inconclusive
        val actual = mutableMapOf<String, Int>()
        for (entry in entries.values) {
            val category = (entry as? JsonObject)?.text("category") ?: return VirusTotalResult.Inconclusive
            if (category !in counts) return VirusTotalResult.Inconclusive
            actual[category] = (actual[category] ?: 0) + 1
        }
        if (counts.any { (key, value) -> (actual[key] ?: 0) != value }) return VirusTotalResult.Inconclusive
        return VirusTotalResult.Report(
            malicious = counts.getValue("malicious"),
            suspicious = counts.getValue("suspicious"),
            engines = engines,
            analyzedAtMillis = date * 1_000L,
            withoutVerdict = errors.sumOf { counts[it] ?: 0 },
        )
    }

    private fun JsonObject.obj(key: String) = this[key] as? JsonObject

    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.number(key: String) = (this[key] as? JsonPrimitive)?.takeUnless { it.isString }?.longOrNull
}
