package eu.kanade.tachiyomi.data.extensionsafety

internal enum class VirusTotalStatus { LOADING, DISABLED, ENABLED, UNAVAILABLE }

internal enum class VirusTotalKeyResult { SAVED, INVALID, FAILED }

/** No server messages, credentials, raw JSON or file paths cross the UI boundary. */
internal sealed interface VirusTotalResult {
    data object Disabled : VirusTotalResult
    data object NotFound : VirusTotalResult
    data object Denied : VirusTotalResult
    data object NetworkError : VirusTotalResult
    data object InvalidResponse : VirusTotalResult
    data object InvalidFile : VirusTotalResult
    data object FileTooLarge : VirusTotalResult
    data object ConfirmationRequired : VirusTotalResult
    data object Inconclusive : VirusTotalResult
    data object Pending : VirusTotalResult

    data class Quota(val retryAfterSeconds: Long?) : VirusTotalResult
    data class Submitted(val analysisId: String) : VirusTotalResult

    /** Engines counts only explicit verdicts, excluding errors, timeouts and unsupported file types. */
    data class Report(
        val malicious: Int,
        val suspicious: Int,
        val engines: Int,
        val analyzedAtMillis: Long,
        val withoutVerdict: Int = 0,
    ) : VirusTotalResult
}
