package eu.kanade.tachiyomi.ui.more

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import androidx.work.WorkInfo
import eu.kanade.tachiyomi.data.backup.FirstBackupGate
import eu.kanade.tachiyomi.data.backup.create.BackupCreateJob
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import tachiyomi.core.common.preference.InMemoryPreferenceStore.InMemoryPreference
import java.io.File

class FirstBackupGuideTest {
    @TempDir lateinit var root: File

    @Suppress("DEPRECATION")
    private fun installation(installed: Long = 1): Context {
        val info = mockk<PackageInfo>().apply { firstInstallTime = installed }
        val packages = mockk<PackageManager>()
        every { packages.getPackageInfo("nyanime.test", 0) } returns info
        return mockk {
            every { packageManager } returns packages
            every { packageName } returns "nyanime.test"
            every { getDir("beyond_code", Context.MODE_PRIVATE) } returns root
        }
    }

    @Test
    fun resumingTheGuideAndGoingBackNeverUnlockTheApp() {
        val first = installation()
        assertFalse(FirstBackupGate.isPresented(first))
        assertEquals(0, FirstBackupGate.step(first))
        FirstBackupGate.markPresented(first)
        FirstBackupGate.saveStep(first, 1)
        val resumed = installation()
        assertTrue(FirstBackupGate.isPresented(resumed))
        assertEquals(1, FirstBackupGate.step(resumed))
        FirstBackupGate.saveStep(resumed, 2)
        assertEquals(2, FirstBackupGate.step(installation()))
        FirstBackupGate.saveStep(resumed, 1)
        assertEquals(1, FirstBackupGate.step(installation()))
        assertFalse(FirstBackupGate.isComplete(resumed))
        assertThrows(IllegalArgumentException::class.java) { FirstBackupGate.saveStep(resumed, 3) }
    }

    @Test
    fun successfulWorkRequiresTheInstallationMarkerAndSurvivesOnlyAnUpdate() = runTest {
        val first = installation()
        assertFalse(verifiedFirstBackup(first, WorkInfo.State.SUCCEEDED))
        assertFalse(verifiedFirstBackup(first))
        FirstBackupGate.markPublished(first)
        for (state in WorkInfo.State.values()) {
            assertEquals(state == WorkInfo.State.SUCCEEDED, verifiedFirstBackup(first, state))
        }
        // Work history may be pruned. The on-disk marker remains authoritative on cold start.
        assertTrue(verifiedFirstBackup(installation()))
        assertFalse(verifiedFirstBackup(installation(installed = 2)))
    }

    @Test
    fun onlyAnInterruptedFirstAttemptUsesTheNativeRetryOnRestart() {
        for (state in WorkInfo.State.values()) {
            assertFalse(interruptedFirstBackup(state, setOf("BackupCreator:manual")))
            assertEquals(
                state == WorkInfo.State.FAILED || state == WorkInfo.State.CANCELLED,
                interruptedFirstBackup(state, setOf(BackupCreateJob.TAG_FIRST)),
            )
        }
    }

    @Test
    fun confirmingThePngDoesNotRescheduleAutomaticBackups() = runTest {
        for (hours in listOf(0, 6, 12, 24, 48, 168)) {
            val interval = InMemoryPreference("backup_interval", hours, 12)
            applyFirstBackupSchedule(interval, disableAutomatic = false) { error("Unexpected cancellation") }
            assertEquals(hours, interval.get())
        }
    }

    @Test
    fun turningOffBackupsDisablesTheWorkerBeforeAwaitingCancellation() = runTest {
        val interval = InMemoryPreference("backup_interval", 48, 12)
        var cancellations = 0
        repeat(2) {
            applyFirstBackupSchedule(interval, disableAutomatic = true) {
                assertEquals(0, interval.get())
                cancellations++
            }
        }
        assertEquals(1, cancellations)
        assertEquals(0, interval.get())
    }

    @Test
    fun cancellationFailurePropagatesWithoutReactivatingTheSchedule() = runTest {
        val interval = InMemoryPreference("backup_interval", 12, 12)
        val result = runCatching {
            applyFirstBackupSchedule(interval, disableAutomatic = true) { error("WorkManager unavailable") }
        }
        assertTrue(result.isFailure)
        assertEquals(0, interval.get())
    }

    @Test
    fun alternateLocationNeverHandsAnExistingBackupToTheWriter() = runTest {
        val resolver = mockk<ContentResolver>()
        val context = mockk<Context> { every { contentResolver } returns resolver }
        val uri = mockk<Uri> { every { scheme } returns "content" }
        every { resolver.openInputStream(uri) } returns byteArrayOf(0).inputStream()
        val failure = runCatching { preserveEmptyDestination(context, uri) }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
        verify(exactly = 0) { resolver.takePersistableUriPermission(any(), any()) }
        every { resolver.openInputStream(uri) } returns byteArrayOf().inputStream()
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        justRun { resolver.takePersistableUriPermission(uri, flags) }
        preserveEmptyDestination(context, uri)
        verify(exactly = 1) { resolver.takePersistableUriPermission(uri, flags) }
    }
}
