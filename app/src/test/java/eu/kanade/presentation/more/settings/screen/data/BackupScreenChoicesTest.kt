package eu.kanade.presentation.more.settings.screen.data

import eu.kanade.presentation.navigation.Screen
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.backup.BackupFormat
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.restore.RestoreOptions
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.i18n.MR
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream

class BackupScreenChoicesTest {
    @Test
    fun `PNG and classic backups include every supported option and warn about credentials by default`() {
        val model = CreateBackupScreenModel()
        assertEquals(BackupFormat.BEYOND_CODE, model.state.value.format)
        for (format in BackupFormat.entries) {
            model.selectFormat(format)
            val options = model.state.value.options
            assertEquals(BackupOptions.complete(), options)
            assertTrue(options.asBooleanArray().all { it })
            assertTrue(options.canCreate())
            assertEquals(R.string.quick_backup_warning, backupPrivacyWarning(options))
        }
        assertFalse(CreateBackupScreenModel(completePreset = false).state.value.options.extensions)
    }

    @Test
    fun `switching formats preserves explicit exclusions until select everything`() {
        val model = CreateBackupScreenModel()
        val credentials = BackupOptions.settingsOptions.single { it.label == MR.strings.private_settings }
        model.toggle(credentials, false)
        model.toggle(BackupOptions.extensionOptions.single(), false)
        val chosen = model.state.value.options
        assertFalse(chosen.privateSettings)
        assertFalse(chosen.extensions)
        assertEquals(R.string.backup_static_private, backupPrivacyWarning(chosen))
        assertEquals(chosen, BackupOptions.fromBooleanArray(chosen.asBooleanArray()))
        model.selectFormat(BackupFormat.NYABK)
        assertEquals(BackupFormat.NYABK, model.state.value.format)
        assertEquals(chosen, model.state.value.options)
        model.selectFormat(BackupFormat.BEYOND_CODE)
        assertEquals(chosen, model.state.value.options)
        model.selectComplete()
        assertEquals(BackupOptions.complete(), model.state.value.options)
    }

    @Test
    fun `restore keeps app and source settings and requires an explicit choice for extensions`() {
        val initial = RestoreOptions()
        assertTrue(initial.appSettings)
        assertTrue(initial.sourceSettings)
        assertFalse(initial.extensions)
        val packages = RestoreOptions.options.single { it.label == MR.strings.label_extensions }
        val selected = packages.setter(initial, true)
        assertTrue(selected.extensions)
        assertEquals(initial, packages.setter(selected, false))
    }

    @Test
    fun `disabled settings cannot retain or silently re-enable passwords`() {
        val model = CreateBackupScreenModel()
        val options = BackupOptions.settingsOptions
        val credentials = options.single { it.label == MR.strings.private_settings }
        val app = options.single { it.label == MR.strings.app_settings }
        val source = options.single { it.label == MR.strings.source_settings }
        model.toggle(credentials, true)
        model.toggle(app, false)
        assertTrue(model.state.value.options.privateSettings)
        model.toggle(source, false)
        assertFalse(model.state.value.options.privateSettings)
        model.toggle(credentials, true)
        model.toggle(app, true)
        assertFalse(model.state.value.options.privateSettings)
    }

    @Test
    fun `image picker accepts supported photo types while legacy picker accepts opaque providers`() {
        assertEquals(listOf("image/png", "image/jpeg", "image/webp"), BackupPicker.IMAGE.mimeTypes)
        assertEquals(listOf("*/*"), BackupPicker.ARCHIVE.mimeTypes)
    }

    @Test
    fun `photo advice requires an explicit optical encoding result`() {
        assertEquals(R.string.backup_static_digital, backupImageAdvice(false))
        assertEquals(R.string.backup_static_photo_ready, backupImageAdvice(true))
        assertEquals(R.string.backup_static_original, backupImageAdvice(null))
    }

    @Test
    fun `backup screens retain navigation keys through saved state`() {
        val screens = listOf(
            CreateBackupScreen(),
            BackupBrowserScreen(),
            RestoreBackupScreen("content://example/opaque"),
        )
        for (screen in screens) {
            val encoded = ByteArrayOutputStream().also { out ->
                ObjectOutputStream(out).use { it.writeObject(screen) }
            }.toByteArray()
            val restored = ObjectInputStream(ByteArrayInputStream(encoded)).use { it.readObject() as Screen }
            assertEquals(screen.key, restored.key)
        }
    }
}
