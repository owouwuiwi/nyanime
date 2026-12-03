package eu.kanade.tachiyomi.data.extensionstore

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import eu.kanade.tachiyomi.util.system.hasMiuiPackageInstaller

/** Bridges Android's installer result to the already verified Store attempt. */
internal class StoreAndroidInstallActivity : Activity() {
    private lateinit var repository: ExtensionStoreRepository
    private lateinit var packageNameToInstall: String
    private lateinit var attemptId: String
    private var ignoreCancellationUntil = 0L
    private var ignoredCancellation = false
    private var completed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val name = intent.getStringExtra(EXTRA_PACKAGE)
        val attempt = intent.getStringExtra(EXTRA_ATTEMPT)
        val uri = intent.data
        if (name == null || attempt == null || uri == null) {
            finish()
            return
        }
        repository = ExtensionStoreRepository.get(applicationContext)
        if (!repository.attachAndroidInstaller(name, attempt)) {
            finish()
            return
        }
        packageNameToInstall = name
        attemptId = attempt
        if (savedInstanceState != null) {
            ignoreCancellationUntil = savedInstanceState.getLong(STATE_CANCELLATION_WINDOW)
            ignoredCancellation = savedInstanceState.getBoolean(STATE_EARLY_CANCELLATION)
            return
        }
        if (hasMiuiPackageInstaller) {
            ignoreCancellationUntil = SystemClock.elapsedRealtime() + MIUI_PREMATURE_RESULT_WINDOW_MS
        }
        try {
            @Suppress("DEPRECATION")
            val installer = Intent(Intent.ACTION_INSTALL_PACKAGE)
                .setDataAndType(uri, APK_MIME_TYPE)
                .putExtra(Intent.EXTRA_RETURN_RESULT, true)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivityForResult(installer, INSTALL_REQUEST)
        } catch (_: Exception) {
            complete(AndroidStoreInstallResult.FAILED)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != INSTALL_REQUEST || completed) return
        if (resultCode == RESULT_CANCELED && SystemClock.elapsedRealtime() < ignoreCancellationUntil) {
            // Some MIUI installers signal cancellation before showing their confirmation UI.
            ignoredCancellation = true
            return
        }
        complete(
            when (resultCode) {
                RESULT_OK -> AndroidStoreInstallResult.ACCEPTED
                RESULT_CANCELED -> AndroidStoreInstallResult.CANCELLED
                else -> AndroidStoreInstallResult.FAILED
            },
        )
    }

    override fun onStart() {
        super.onStart()
        if (ignoredCancellation) complete(AndroidStoreInstallResult.UNKNOWN)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(STATE_CANCELLATION_WINDOW, ignoreCancellationUntil)
        outState.putBoolean(STATE_EARLY_CANCELLATION, ignoredCancellation)
    }

    private fun complete(result: AndroidStoreInstallResult) {
        if (completed) return
        completed = true
        repository.androidInstallationFinished(packageNameToInstall, attemptId, result)
        finish()
    }

    companion object {
        private const val EXTRA_PACKAGE = "package"
        private const val EXTRA_ATTEMPT = "attempt"
        private const val STATE_CANCELLATION_WINDOW = "cancellation-window"
        private const val STATE_EARLY_CANCELLATION = "early-cancellation"
        private const val MIUI_PREMATURE_RESULT_WINDOW_MS = 1_000L
        private const val INSTALL_REQUEST = 500
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

        fun createIntent(context: Context, uri: Uri, packageName: String, attemptId: String): Intent =
            Intent(context, StoreAndroidInstallActivity::class.java)
                .setDataAndType(uri, APK_MIME_TYPE)
                .putExtra(EXTRA_PACKAGE, packageName)
                .putExtra(EXTRA_ATTEMPT, attemptId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

internal enum class AndroidStoreInstallResult { ACCEPTED, CANCELLED, FAILED, UNKNOWN }
