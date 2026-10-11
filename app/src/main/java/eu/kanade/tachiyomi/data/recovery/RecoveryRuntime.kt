package eu.kanade.tachiyomi.data.recovery

import android.app.Application
import eu.kanade.tachiyomi.di.DatabaseAccess
import eu.kanade.tachiyomi.di.initializeNyanimeGraph

internal object RecoveryRuntime {
    private var writeMode: Boolean? = null

    @Synchronized fun initialize(app: Application, restore: Boolean) {
        writeMode?.let {
            check(it || !restore) { "Reconnect before changing recovery mode" }
            return
        }
        initializeNyanimeGraph(app, DatabaseAccess(recoveryOnly = true, recoveryWrites = restore))
        writeMode = restore
    }
}
