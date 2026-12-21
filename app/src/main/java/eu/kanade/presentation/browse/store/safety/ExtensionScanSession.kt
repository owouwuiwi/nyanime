package eu.kanade.presentation.browse.store.safety

import eu.kanade.tachiyomi.data.extensionsafety.VirusTotalResult
import eu.kanade.tachiyomi.data.extensionsafety.VirusTotalService
import eu.kanade.tachiyomi.data.extensionstore.ExtensionScanApk
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class ScanAction { LOOK_UP, REVIEW_FILE, SHARE_FILE, CHECK_PROGRESS }

internal sealed interface ScanDisplay {
    data object Preparing : ScanDisplay
    data object FileError : ScanDisplay

    data class Ready(
        val fingerprint: String,
        val bytes: Long,
        val result: VirusTotalResult? = null,
        val sharingPrompt: Boolean = false,
        val attemptedUpload: Boolean = false,
        val analysisId: String? = null,
        val busy: Boolean = false,
    ) : ScanDisplay {
        val action: ScanAction?
            get() = when {
                busy -> null
                sharingPrompt -> ScanAction.SHARE_FILE
                result is VirusTotalResult.Report ||
                    result == VirusTotalResult.Denied ||
                    result == VirusTotalResult.Disabled ||
                    result == VirusTotalResult.InvalidFile ||
                    result == VirusTotalResult.FileTooLarge ||
                    result == VirusTotalResult.ConfirmationRequired -> null
                analysisId != null -> ScanAction.CHECK_PROGRESS
                result == VirusTotalResult.NotFound && !attemptedUpload && canShare -> ScanAction.REVIEW_FILE
                else -> ScanAction.LOOK_UP
            }

        val canShare: Boolean get() = bytes in 1L..VirusTotalService.MAX_UPLOAD_BYTES

        fun withResult(next: VirusTotalResult, operation: ScanAction): Ready = copy(
            result = next,
            sharingPrompt = false,
            attemptedUpload = attemptedUpload || operation == ScanAction.SHARE_FILE,
            analysisId = when (next) {
                is VirusTotalResult.Submitted -> next.analysisId
                VirusTotalResult.NotFound -> null
                else -> analysisId
            },
            busy = false,
        )
    }
}

/** Lives only while the dialog owns the exact, verified APK. A second tap cannot queue a request. */
internal class ExtensionScanSession {
    private val current = MutableStateFlow<ScanDisplay>(ScanDisplay.Preparing)
    val display = current.asStateFlow()
    private val requests = Channel<ScanAction>(Channel.RENDEZVOUS)

    fun request(action: ScanAction) {
        requests.trySend(action)
    }

    fun fileError() {
        current.value = ScanDisplay.FileError
    }

    suspend fun run(apk: ExtensionScanApk, service: VirusTotalService) {
        run(apk.sha256, apk.size) { action, analysisId ->
            when (action) {
                ScanAction.LOOK_UP -> service.checkReport(apk.sha256)
                ScanAction.SHARE_FILE -> service.upload(apk.file, apk.sha256, confirmed = true)
                ScanAction.CHECK_PROGRESS -> service.checkAnalysis(requireNotNull(analysisId), apk.sha256)
                ScanAction.REVIEW_FILE -> error("Local confirmation cannot issue a request")
            }
        }
    }

    internal suspend fun run(
        fingerprint: String,
        bytes: Long,
        perform: suspend (ScanAction, String?) -> VirusTotalResult,
    ) {
        var state = ScanDisplay.Ready(fingerprint, bytes)
        current.value = state
        while (true) {
            val action = requests.receive()
            if (action != state.action) continue
            if (action == ScanAction.REVIEW_FILE) {
                state = state.copy(sharingPrompt = true)
            } else {
                current.value = state.copy(busy = true)
                state = state.withResult(perform(action, state.analysisId), action)
            }
            current.value = state
        }
    }
}
