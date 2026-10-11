package eu.kanade.tachiyomi.data.imported

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ImportedApkUpdateScheduleTest {
    private val checked = 10 * 60 * 60 * 1000L

    @Test fun `a known update discovered just after a check is applied without waiting six hours`() {
        assertEquals(
            ImportedApkUpdateSchedule.Plan.APPLY_CACHED,
            ImportedApkUpdateSchedule.plan(checked + 1, checked, true, false, null),
        )
        assertEquals(ImportedApkUpdateSchedule.Plan.IDLE, ImportedApkUpdateSchedule.plan(checked + 1, checked, false, false, null))
    }

    @Test fun `a completed or partial refresh is reused instead of causing a second request`() {
        listOf(true, false).forEach { complete ->
            assertEquals(ImportedApkUpdateSchedule.Plan.APPLY_CACHED, ImportedApkUpdateSchedule.plan(checked, 0, true, false, complete))
        }
    }

    @Test fun `forced due and clock rollback checks refresh the catalogue`() {
        assertEquals(ImportedApkUpdateSchedule.Plan.REFRESH, ImportedApkUpdateSchedule.plan(checked, checked, false, true, null))
        assertEquals(ImportedApkUpdateSchedule.Plan.REFRESH, ImportedApkUpdateSchedule.plan(checked, 0, false, false, null))
        assertEquals(ImportedApkUpdateSchedule.Plan.REFRESH, ImportedApkUpdateSchedule.plan(checked - 1, checked, false, false, null))
        assertEquals(
            ImportedApkUpdateSchedule.Plan.REFRESH,
            ImportedApkUpdateSchedule.plan(checked + 6 * 60 * 60 * 1000L, checked, false, false, null),
        )
    }
}
