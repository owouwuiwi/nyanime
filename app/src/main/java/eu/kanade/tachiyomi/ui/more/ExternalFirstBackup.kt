package eu.kanade.tachiyomi.ui.more

import android.content.Intent
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.migration.MigrationState
import eu.kanade.tachiyomi.ui.base.activity.BaseActivity
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.view.setComposeContent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import mihon.core.migration.Migrator

/**
 * Keep a document grant or a validated invitation in its own Activity. No external
 * intent or callback is passed through MainActivity or serialized by the guide.
 */
internal fun BaseActivity.afterFirstBackup(ready: () -> Unit) {
    if (MigrationState.deferredStartup(this)) {
        Toast.makeText(this, R.string.tree_backup_reopen, Toast.LENGTH_LONG).show()
        startActivity(Intent(this, MainActivity::class.java))
        finish()
        return
    }
    lifecycleScope.launch {
        // Preserve the migration result for the release notes on the next visit to Main.
        Migrator.await()
        if (!verifiedFirstBackup(applicationContext)) {
            enableEdgeToEdge()
            val passed = CompletableDeferred<Unit>()
            setComposeContent {
                InitialAppSetupGate(onReady = {}, pendingBackup = null, onBackupOpened = {}) {
                    LaunchedEffect(Unit) { passed.complete(Unit) }
                }
            }
            passed.await()
        }
        this@afterFirstBackup.lifecycle.withResumed { if (!isFinishing) ready() }
    }
}
