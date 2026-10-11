package eu.kanade.presentation.browse.store.safety

import eu.kanade.tachiyomi.data.extensionsafety.VirusTotalResult
import eu.kanade.tachiyomi.data.extensionsafety.VirusTotalService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ExtensionScanSessionTest {
    private val hash = "a".repeat(64)
    private val ready = ScanDisplay.Ready(hash, 10)
    private val report = VirusTotalResult.Report(1, 0, 40, 1000)

    @Test
    fun preparingDoesNotDiscloseTheHashAndUploadNeedsTwoMoreManualStepsAfterLookup() = runTest {
        val session = ExtensionScanSession()
        val calls = mutableListOf<Pair<ScanAction, String?>>()
        backgroundScope.launch {
            session.run(hash, 10) { action, id ->
                calls.add(action to id)
                when (action) {
                    ScanAction.LOOK_UP -> VirusTotalResult.NotFound
                    ScanAction.SHARE_FILE -> VirusTotalResult.Submitted("id")
                    ScanAction.CHECK_PROGRESS -> report
                    ScanAction.REVIEW_FILE -> error("Review is local")
                }
            }
        }
        runCurrent()
        assertEquals(ready, session.display.value)
        session.request(ScanAction.SHARE_FILE)
        runCurrent()
        assertTrue(calls.isEmpty())
        session.request(ScanAction.LOOK_UP)
        runCurrent()
        session.request(ScanAction.SHARE_FILE)
        runCurrent()
        assertEquals(listOf(ScanAction.LOOK_UP), calls.map { it.first })
        session.request(ScanAction.REVIEW_FILE)
        runCurrent()
        assertTrue((session.display.value as ScanDisplay.Ready).sharingPrompt)
        assertEquals(1, calls.size)
        session.request(ScanAction.SHARE_FILE)
        runCurrent()
        assertEquals(2, calls.size)
        session.request(ScanAction.SHARE_FILE)
        runCurrent()
        assertEquals(2, calls.size)
        session.request(ScanAction.CHECK_PROGRESS)
        runCurrent()
        assertEquals(ScanAction.CHECK_PROGRESS to "id", calls.last())
        val finished = session.display.value as ScanDisplay.Ready
        assertEquals(report, finished.result)
        assertNull(finished.action)
    }

    @Test
    fun repeatedTapsWhileBusyAreNeverQueued() = runTest {
        val session = ExtensionScanSession()
        val wait = CompletableDeferred<Unit>()
        var calls = 0
        backgroundScope.launch {
            session.run(hash, 10) { _, _ ->
                calls++
                wait.await()
                VirusTotalResult.NetworkError
            }
        }
        runCurrent()
        session.request(ScanAction.LOOK_UP)
        runCurrent()
        assertTrue((session.display.value as ScanDisplay.Ready).busy)
        repeat(5) { session.request(ScanAction.LOOK_UP) }
        wait.complete(Unit)
        runCurrent()
        assertEquals(1, calls)
        assertEquals(ScanAction.LOOK_UP, (session.display.value as ScanDisplay.Ready).action)
    }

    @Test
    fun interruptedUploadOnlyOffersAnotherLookup() {
        val uncertain = ready.withResult(VirusTotalResult.NetworkError, ScanAction.SHARE_FILE)
        assertEquals(ScanAction.LOOK_UP, uncertain.action)
        assertEquals(ScanAction.LOOK_UP, uncertain.withResult(VirusTotalResult.NotFound, ScanAction.LOOK_UP).action)
        val sent = ready.withResult(VirusTotalResult.Submitted("id"), ScanAction.SHARE_FILE)
        val retry = sent.withResult(VirusTotalResult.NetworkError, ScanAction.CHECK_PROGRESS)
        assertEquals("id", retry.analysisId)
        assertEquals(ScanAction.CHECK_PROGRESS, retry.action)
        val expired = sent.withResult(VirusTotalResult.NotFound, ScanAction.CHECK_PROGRESS)
        assertNull(expired.analysisId)
        assertEquals(ScanAction.LOOK_UP, expired.action)
    }

    @Test
    fun oversizedApksCanOnlyBeCheckedByFingerprint() {
        val missing = ready.copy(result = VirusTotalResult.NotFound)
        assertEquals(ScanAction.REVIEW_FILE, missing.copy(bytes = VirusTotalService.MAX_UPLOAD_BYTES).action)
        val large = missing.copy(bytes = VirusTotalService.MAX_UPLOAD_BYTES + 1)
        assertFalse(large.canShare)
        assertEquals(ScanAction.LOOK_UP, large.action)
    }

    @Test
    fun errorsAndExistingReportsCannotLeadToAnUpload() {
        for (result in listOf(
            VirusTotalResult.InvalidResponse,
            VirusTotalResult.Inconclusive,
            VirusTotalResult.Denied,
            VirusTotalResult.NetworkError,
            VirusTotalResult.Disabled,
            VirusTotalResult.Quota(null),
            report,
        )) {
            val state = ready.withResult(result, ScanAction.LOOK_UP)
            assertFalse(state.sharingPrompt)
            assertTrue(state.action == null || state.action == ScanAction.LOOK_UP)
        }
    }
}
