package eu.kanade.tachiyomi.data.extensionsafety

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class VirusTotalReportsTest {
    private val hash = "ab".repeat(32)
    private val id = "Fixture_7-9=="
    private val counts = """{"malicious":1,"suspicious":1,"harmless":0,"undetected":1,"timeout":1}"""
    private val rows = """
        {
          "first":{"category":"malicious"},
          "second":{"category":"suspicious"},
          "third":{"category":"undetected"},
          "fourth":{"category":"timeout"}
        }
    """.trimIndent()
    private val expected = VirusTotalResult.Report(1, 1, 3, 1_700_000_000_000, withoutVerdict = 1)

    private fun json(raw: String) = Json.parseToJsonElement(raw).jsonObject

    private fun file(
        summary: String = counts,
        engines: String = rows,
        at: String = "1700000000",
        digest: String = hash,
    ) = json(
        """
        {"data":{"type":"file","id":"$hash","attributes":{
          "sha256":"$digest","last_analysis_date":$at,
          "last_analysis_stats":$summary,"last_analysis_results":$engines
        }}}
        """.trimIndent(),
    )

    private fun analysis(status: String, meta: String = """{"file_info":{"sha256":"$hash"}}""") = json(
        """
        {"data":{"type":"analysis","id":"$id","attributes":{
          "status":"$status","date":1700000000,"stats":$counts,"results":$rows
        }},"meta":$meta}
        """.trimIndent(),
    )

    @Test
    fun unsupportedFilesFailuresAndTimeoutsStaySeparateFromReportedVerdicts() {
        val summary = """
            {
              "malicious":0,"suspicious":0,"harmless":0,"undetected":1,
              "failure":1,"timeout":1,"confirmed-timeout":1,"type-unsupported":1
            }
        """.trimIndent()
        val engines = """
            {
              "one":{"category":"undetected"},
              "two":{"category":"failure"},
              "three":{"category":"timeout"},
              "four":{"category":"confirmed-timeout"},
              "five":{"category":"type-unsupported"}
            }
        """.trimIndent()
        assertEquals(
            VirusTotalResult.Report(0, 0, 1, 1_700_000_000_000, withoutVerdict = 4),
            VirusTotalReports.file(file(summary, engines), hash),
        )
    }

    @Test
    fun fileAndCompletedAnalysisMustMatchTheSelectedArtifact() {
        assertEquals(expected, VirusTotalReports.file(file(digest = hash.uppercase()), hash))
        assertEquals(expected, VirusTotalReports.analysis(analysis("completed"), id, hash))
        val mismatch = "11".repeat(32)
        val invalid = VirusTotalResult.InvalidResponse
        assertEquals(invalid, VirusTotalReports.file(file(digest = mismatch), hash))
        assertEquals(invalid, VirusTotalReports.file(file(), mismatch))
        assertEquals(invalid, VirusTotalReports.analysis(analysis("completed"), "other", hash))
        assertEquals(invalid, VirusTotalReports.analysis(analysis("completed"), id, mismatch))
        assertEquals(invalid, VirusTotalReports.analysis(analysis("completed", "{}"), id, hash))
        assertEquals(invalid, VirusTotalReports.analysis(analysis("unexpected"), id, hash))
    }

    @Test
    fun queuedAndPartialScansNeverPublishPartialCounts() {
        for (stage in listOf("queued", "in-progress")) {
            assertEquals(VirusTotalResult.Pending, VirusTotalReports.analysis(analysis(stage, "{}"), id, hash))
        }
    }

    @Test
    fun noVerdictForEmptyInconsistentIncompleteOrMalformedData() {
        val zero = """{"malicious":0,"suspicious":0,"harmless":0,"undetected":0}"""
        val clean = """{"malicious":0,"suspicious":0,"harmless":0,"undetected":1}"""
        val single = """{"test":{"category":"undetected"}}"""
        val samples = listOf(
            file("{}"),
            file(zero, "{}"),
            file(clean, "{}"),
            file(clean, rows),
            file("""{"malicious":0,"suspicious":0,"harmless":0,"undetected":1,"timeout":1}""", single),
            file("""{"malicious":0,"suspicious":0,"harmless":0,"undetected":1,"unknown":1}""", single),
            file("""{"malicious":0}"""),
            file("""{"malicious":0,"harmless":0,"undetected":1}""", single),
            file("""{"malicious":0,"suspicious":-1,"harmless":0,"undetected":1}""", single),
            file("""{"malicious":"0","suspicious":0,"harmless":0,"undetected":1}""", single),
            file(at = "null"),
            file(at = "0"),
            file(at = Long.MAX_VALUE.toString()),
        )
        for (sample in samples) {
            assertEquals(VirusTotalResult.Inconclusive, VirusTotalReports.file(sample, hash))
        }
        val cleanReport = VirusTotalReports.file(file(clean, single), hash)
        assertEquals(VirusTotalResult.Report(0, 0, 1, 1_700_000_000_000), cleanReport)
    }

    @Test
    fun submissionReturnsOnlyAnOpaqueIdentifier() {
        val receipt = json("""{"data":{"type":"analysis","id":"$id"}}""")
        assertEquals(VirusTotalResult.Submitted(id), VirusTotalReports.submission(receipt))
        for (invalid in listOf("", "..", "a#b", "abc&x=3", "x/y", "x%2fy", "x y", "h".repeat(300))) {
            val value = json("""{"data":{"type":"analysis","id":"$invalid"}}""")
            assertEquals(VirusTotalResult.InvalidResponse, VirusTotalReports.submission(value))
        }
        assertTrue(VirusTotalReports.analysisId.matches(id))
    }
}
