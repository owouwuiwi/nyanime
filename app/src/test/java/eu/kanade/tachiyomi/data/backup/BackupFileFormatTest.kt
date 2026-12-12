package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.create.BackupCreator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BackupFileFormatTest {
    @Test fun newBackupsUsePngWhileOlderOnesRemainOpenable() {
        assertTrue(BackupCreator.getFilename().endsWith(".png"))
        assertTrue(BackupCreator.getFilename(BackupFormat.NYABK).endsWith(".nyabk"))
        assertEquals("image/png", BackupFormat.BEYOND_CODE.mimeType)
        assertTrue(BackupFileFormat.acceptsPath("/Download/library.PNG"))
        assertTrue(BackupFileFormat.acceptsPath("/Download/picture.jpg"))
        assertTrue(BackupFileFormat.acceptsPath("/Download/picture.JPEG"))
        assertTrue(BackupFileFormat.acceptsPath("/Download/picture.webp"))
        assertFalse(BackupFileFormat.acceptsPath(null))
        assertTrue(BackupFileFormat.acceptsPath("/Download/library.nyabk"))
        assertTrue(BackupFileFormat.acceptsPath("/Download/library.tachibk"))
        assertFalse(BackupFileFormat.acceptsPath("/Download/library.zip"))
    }

    @Test fun listDoesNotClaimUnrelatedPicturesOrIncompleteFiles() {
        assertTrue(BackupFileFormat.isExport("Nyanime_2026-12-12_21-30-16-503.png"))
        assertTrue(BackupFileFormat.isExport(BackupCreator.getFilename()))
        assertTrue(BackupFileFormat.isExport("archive.nyabk"))
        assertTrue(BackupFileFormat.isExport("archive.tachibk"))
        assertFalse(BackupFileFormat.isExport("Nyanime_2026-12-12_21-30-16-503.png.part"))
        assertFalse(BackupFileFormat.isExport("photo.png"))
        assertFalse(BackupFileFormat.isExport("photo.jpg"))
    }
}
