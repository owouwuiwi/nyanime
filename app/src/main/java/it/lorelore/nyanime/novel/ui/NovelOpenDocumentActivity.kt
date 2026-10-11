package it.lorelore.nyanime.novel.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Process
import android.widget.Toast
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.base.activity.BaseActivity
import eu.kanade.tachiyomi.ui.more.afterFirstBackup

/** Untrusted Android entry point: forwards only a read-granted document, never caller extras. */
class NovelOpenDocumentActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        registerSecureActivity(this)
        val uri = intent.data
        val authority = uri?.authority.orEmpty().substringAfterLast('@')
        if (
            intent.action != Intent.ACTION_VIEW ||
            uri?.scheme != "content" ||
            authority.isBlank() ||
            authority.startsWith(BuildConfig.APPLICATION_ID, ignoreCase = true)
        ) {
            finish()
            return
        }
        afterFirstBackup {
            try {
                // A temporary grant may expire while the user is completing setup.
                val grant = checkUriPermission(
                    uri,
                    Process.myPid(),
                    Process.myUid(),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
                if (grant == PackageManager.PERMISSION_GRANTED) {
                    startActivity(NovelReaderActivity.importIntent(this, uri))
                } else {
                    Toast.makeText(this, R.string.tree_backup_reopen, Toast.LENGTH_LONG).show()
                }
            } catch (_: SecurityException) {
                Toast.makeText(this, R.string.tree_backup_reopen, Toast.LENGTH_LONG).show()
            } finally {
                finish()
            }
        }
    }
}
