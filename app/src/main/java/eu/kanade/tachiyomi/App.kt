// Modified for Nyanime.
package eu.kanade.tachiyomi

import android.annotation.SuppressLint
import android.app.Application
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Looper
import android.webkit.WebView
import androidx.core.app.LocaleManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.lifecycleScope
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.allowRgb565
import coil3.request.crossfade
import coil3.util.DebugLogger
import eu.kanade.tachiyomi.crash.CrashActivity
import eu.kanade.tachiyomi.crash.GlobalExceptionHandler
import eu.kanade.tachiyomi.data.coil.AnimeCoverKeyer
import eu.kanade.tachiyomi.data.coil.AnimeImageFetcher
import eu.kanade.tachiyomi.data.coil.AnimeKeyer
import eu.kanade.tachiyomi.data.coil.BufferedSourceFetcher
import eu.kanade.tachiyomi.data.coil.MangaCoverFetcher
import eu.kanade.tachiyomi.data.coil.MangaCoverKeyer
import eu.kanade.tachiyomi.data.coil.MangaKeyer
import eu.kanade.tachiyomi.data.coil.TachiyomiImageDecoder
import eu.kanade.tachiyomi.data.coil.artworkDiskCache
import eu.kanade.tachiyomi.data.library.anime.AnimeLibraryUpdateJob
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.data.track.LibraryAutoTracking
import eu.kanade.tachiyomi.data.track.RetroactiveTracking
import eu.kanade.tachiyomi.data.updater.InstalledUpdateNotes
import eu.kanade.tachiyomi.data.updater.lastMigratedVersionCode
import eu.kanade.tachiyomi.di.NyanimeAppGraph
import eu.kanade.tachiyomi.di.initializeNyanimeGraph
import eu.kanade.tachiyomi.ui.base.delegate.SecureActivityDelegate
import eu.kanade.tachiyomi.util.system.DeviceUtil
import eu.kanade.tachiyomi.util.system.GLUtil
import eu.kanade.tachiyomi.util.system.WebViewUtil
import eu.kanade.tachiyomi.util.system.animatorDurationScale
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.notify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import logcat.AndroidLogcatLogger
import logcat.LogPriority
import logcat.LogcatLogger
import mihon.core.metro.GraphProvider
import mihon.core.migration.Migrator
import mihon.core.migration.migrations.migrations
import org.conscrypt.Conscrypt
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.ImageUtil
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import tachiyomi.presentation.widget.entries.anime.AnimeWidgetManager
import tachiyomi.presentation.widget.entries.manga.MangaWidgetManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.security.Security

internal class App :
    Application(),
    DefaultLifecycleObserver,
    SingletonImageLoader.Factory,
    GraphProvider<NyanimeAppGraph> {

    override lateinit var graph: NyanimeAppGraph
        private set

    private val basePreferences get() = graph.basePreferences
    private val networkPreferences get() = graph.networkPreferences

    private val disableIncognitoReceiver = DisableIncognitoReceiver()
    private var uiDependenciesInitialized = false
    var migrationStartupDeferred = false
        private set

    // AppCompat can start legacy migration before its first activity delegate is registered.
    // In that window getApplicationLocales() reports an empty list. Respect an existing Android
    // selection, marking only that migration complete. Leave legacy preferences to AppCompat.
    private fun preserveSystemLanguage() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        try {
            if (LocaleManagerCompat.getApplicationLocales(this).isEmpty) return
            val holder = ComponentName(this, "androidx.appcompat.app.AppLocalesMetadataHolderService")
            val enabled = PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            if (packageManager.getComponentEnabledSetting(holder) != enabled) {
                packageManager.setComponentEnabledSetting(holder, enabled, PackageManager.DONT_KILL_APP)
            }
        } catch (error: RuntimeException) {
            logcat(LogPriority.WARN, error) { "Unable to check application language migration" }
        }
    }

    @SuppressLint("LaunchActivityFromNotification")
    override fun onCreate() {
        super<Application>.onCreate()
        // Isolated workers use a different Linux UID and cannot open host preferences or services.
        // Check before querying ActivityManager, which can reject isolated callers on Android 8.
        if (android.os.Process.myUid() != applicationInfo.uid) return
        val recoveryProcess = if (Build.VERSION.SDK_INT >= 28) {
            getProcessName()
        } else {
            (getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager).runningAppProcesses
                ?.firstOrNull { it.pid == android.os.Process.myPid() }?.processName
        }
        if (recoveryProcess?.startsWith("$packageName:recovery") == true) return
        if (recoveryProcess?.startsWith("$packageName:migration") == true) return
        if (recoveryProcess == "$packageName:reader_quality") return
        if (recoveryProcess == "$packageName:settings_embeddings") return
        if (eu.kanade.tachiyomi.data.migration.MigrationState.frozen(this)) {
            migrationStartupDeferred = true
            return
        }
        if (recoveryProcess?.startsWith("$packageName:panels") == true) return
        if (recoveryProcess == packageName) eu.kanade.tachiyomi.data.recovery.RecoveryJournal.record(this, "starting")

        val mainProcess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getProcessName() == packageName
        } else {
            val manager = getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager
            manager.runningAppProcesses?.firstOrNull { it.pid == android.os.Process.myPid() }
                ?.processName == packageName
        }
        if (mainProcess) GlobalExceptionHandler.initialize(applicationContext, CrashActivity::class.java)

        // TLS 1.3 support for Android < 10
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            Security.insertProviderAt(Conscrypt.newProvider(), 1)
        }

        // Avoid potential crashes
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val process = getProcessName()
            if (packageName != process) WebView.setDataDirectorySuffix(process)
        }

        graph = initializeNyanimeGraph(this)
        uiDependenciesInitialized = true
        // The crash screen runs in a separate process without the main-process startup providers.
        // It needs UI dependencies, but must never start extension loading or background workers.
        if (!mainProcess) return
        preserveSystemLanguage()
        eu.kanade.tachiyomi.data.imported.ExtensionUsageSessions.start(this)

        setupNotificationChannels()

        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(eu.kanade.tachiyomi.data.recovery.RecoveryHealthMonitor(this))

        val scope = ProcessLifecycleOwner.get().lifecycleScope
        val libraryReady = scope.async(Dispatchers.IO) {
            try {
                graph.databases.awaitReady()
                Result.success(Unit)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                logcat(LogPriority.WARN, error) { "Unable to open the library databases" }
                Result.failure(error)
            }
        }
        initializeMigrator { libraryReady.await().getOrThrow() }
        scope.launch(Dispatchers.IO) {
            try {
                Injekt.get<eu.kanade.tachiyomi.data.news.NewsRepository>().initialize()
            } catch (error: Exception) {
                logcat(LogPriority.WARN, error) { "Unable to initialize news extensions" }
            }
        }
        scope.launch(Dispatchers.IO) {
            try {
                if (libraryReady.await().isFailure) return@launch
                AnimeLibraryUpdateJob.retireHomeRefresh(this@App)
                eu.kanade.tachiyomi.data.releases.ReleaseMonitor.initialize(this@App)
            } catch (error: Exception) {
                logcat(LogPriority.WARN, error) { "Unable to retire an earlier Home refresh" }
            }
        }
        scope.launch(Dispatchers.IO) {
            eu.kanade.tachiyomi.data.backup.BackupPreferencePolicy.removeRetired(graph.preferenceStore)
            runCatching {
                eu.kanade.tachiyomi.data.backup.RetiredPreviewData.cleanArtworkCache(cacheDir)
            }.onFailure { logcat(LogPriority.WARN, it) { "Unable to clean retired preview data" } }
            removeRetiredTranslationData()
            eu.kanade.tachiyomi.data.imported.RetiredDocumentData.cleanFiles(this@App)
            if (mainProcess) {
                eu.kanade.tachiyomi.data.extensionstore.ExtensionScanPreparer(this@App).prune()
            }
        }
        scope.launch(Dispatchers.IO) {
            eu.kanade.tachiyomi.data.cleanup.RetiredProfileCleanup.run(this@App, Injekt.get())
        }
        scope.launch(Dispatchers.IO) {
            try {
                if (libraryReady.await().isFailure) return@launch
                eu.kanade.tachiyomi.data.download.anime.ultra.UltraDownloads.refreshPolicy(this@App)
            } catch (error: Exception) {
                logcat(LogPriority.WARN, error) { "Unable to refresh pending Ultra work" }
            }
        }

        // Show notification to disable Incognito Mode when it's enabled
        basePreferences.incognitoMode().changes()
            .onEach { enabled ->
                scope.launch(Dispatchers.IO) {
                    if (libraryReady.await().isFailure) return@launch
                    eu.kanade.tachiyomi.data.releases.ReleaseAgendaWidget.refresh(this@App)
                }
                if (enabled) {
                    disableIncognitoReceiver.register()
                    notify(
                        Notifications.ID_INCOGNITO_MODE,
                        Notifications.CHANNEL_INCOGNITO_MODE,
                    ) {
                        setContentTitle(stringResource(MR.strings.pref_incognito_mode))
                        setContentText(stringResource(MR.strings.notification_incognito_text))
                        setSmallIcon(R.drawable.ic_glasses_24dp)
                        setOngoing(true)

                        val pendingIntent = PendingIntent.getBroadcast(
                            this@App,
                            0,
                            Intent(ACTION_DISABLE_INCOGNITO_MODE),
                            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE,
                        )
                        setContentIntent(pendingIntent)
                    }
                } else {
                    disableIncognitoReceiver.unregister()
                    cancelNotification(Notifications.ID_INCOGNITO_MODE)
                }
            }
            .launchIn(ProcessLifecycleOwner.get().lifecycleScope)

        basePreferences.hardwareBitmapThreshold().let { preference ->
            if (!preference.isSet()) preference.set(GLUtil.DEVICE_TEXTURE_LIMIT)
        }

        basePreferences.hardwareBitmapThreshold().changes()
            .onEach { ImageUtil.hardwareBitmapThreshold = it }
            .launchIn(scope)

        graph.uiPreferences.let {
            it.installNyanimeThemeOnce()
            Injekt.get<eu.kanade.domain.ui.ThemeController>().restore()
        }

        scope.launch {
            if (libraryReady.await().isFailure) return@launch
            with(MangaWidgetManager(Injekt.get(), Injekt.get())) { this@App.init(scope) }
            with(AnimeWidgetManager(Injekt.get(), Injekt.get())) { this@App.init(scope) }
        }

        if (!LogcatLogger.isInstalled) {
            val minimumPriority = if (networkPreferences.verboseLogging().get()) {
                LogPriority.VERBOSE
            } else {
                LogPriority.WARN
            }
            LogcatLogger.install(AndroidLogcatLogger(minimumPriority))
        }
    }

    /** Removes optional model downloads from earlier previews without touching manga or reading progress. */
    private fun removeRetiredTranslationData() {
        val directories = listOf(
            File(filesDir, "manga-translation"),
            File(filesDir, "manga-translation-v2"),
            File(cacheDir, "manga-translation-v1"),
        )
        directories.forEach { directory ->
            runCatching {
                if (directory.exists()) check(directory.deleteRecursively())
            }.onFailure { logcat(LogPriority.WARN, it) { "Unable to remove retired reader data" } }
        }
        graph.preferenceStore.apply {
            getBoolean("manga_translator_enabled").delete()
            getString("manga_translator_glossary_v1").delete()
            getBoolean("manga_translator_show_in_reader").delete()
        }
    }

    private fun initializeMigrator(beforeMigration: suspend () -> Unit) {
        val preferenceStore = graph.preferenceStore
        val preference = preferenceStore.lastMigratedVersionCode()
        val previousCode = preference.get()
        if (!BuildConfig.DEBUG) {
            InstalledUpdateNotes(preferenceStore).recordUpgrade(previousCode, BuildConfig.VERSION_CODE)
        }
        eu.kanade.tachiyomi.ui.player.settings.preserveSmartAutoStartOnUpgrade(preferenceStore, previousCode)
        eu.kanade.tachiyomi.ui.search.UnifiedSearchUpgradeNotice(preferenceStore).initialize(previousCode)
        logcat { "Migration from $previousCode to ${BuildConfig.VERSION_CODE}" }
        Migrator.initialize(
            old = previousCode,
            new = BuildConfig.VERSION_CODE,
            migrations = migrations,
            beforeMigration = beforeMigration,
            onMigrationComplete = {
                logcat { "Updating last version to ${BuildConfig.VERSION_CODE}" }
                preference.set(BuildConfig.VERSION_CODE)
            },
        )
    }

    override fun newImageLoader(context: Context): ImageLoader {
        return ImageLoader.Builder(this).apply {
            diskCache { artworkDiskCache(context) }
            val callFactoryLazy = lazy { graph.networkHelper.client }
            components {
                add(it.lorelore.nyanime.novel.ui.NovelCoverMapper())
                add(it.lorelore.nyanime.novel.ui.NovelSourceCoverKeyer())
                add(it.lorelore.nyanime.novel.ui.NovelSourceCoverFetcher.Factory())
                // NetworkFetcher.Factory
                add(OkHttpNetworkFetcherFactory(callFactoryLazy::value))
                // Decoder.Factory
                add(TachiyomiImageDecoder.Factory())
                // Fetcher.Factory
                add(BufferedSourceFetcher.Factory())
                add(MangaCoverFetcher.MangaFactory(callFactoryLazy))
                add(MangaCoverFetcher.MangaCoverFactory(callFactoryLazy))
                add(AnimeImageFetcher.AnimeFactory(callFactoryLazy))
                add(AnimeImageFetcher.AnimeCoverFactory(callFactoryLazy))
                // Keyer
                add(AnimeKeyer())
                add(MangaKeyer())
                add(AnimeCoverKeyer())
                add(MangaCoverKeyer())
            }

            crossfade((300 * this@App.animatorDurationScale).toInt())
            allowRgb565(DeviceUtil.isLowRamDevice(this@App))
            if (networkPreferences.verboseLogging().get()) logger(DebugLogger())

            // Coil spawns a new thread for every image load by default
            fetcherCoroutineContext(Dispatchers.IO.limitedParallelism(8))
            decoderCoroutineContext(Dispatchers.IO.limitedParallelism(3))
        }
            .build()
    }

    override fun onStart(owner: LifecycleOwner) {
        Injekt.get<eu.kanade.domain.ui.ThemeController>().reconcile()
        SecureActivityDelegate.onApplicationStart()
        eu.kanade.tachiyomi.data.releases.ReleaseMonitor.enqueue(this)
        eu.kanade.tachiyomi.data.releases.ReleaseNotifications.afterCommit(this)
        ProcessLifecycleOwner.get().lifecycleScope.launch(Dispatchers.IO) {
            try {
                eu.kanade.tachiyomi.data.releases.ReleaseReminders.schedule(this@App)
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                logcat(LogPriority.WARN, error) { "Unable to schedule release reminders" }
            }
        }
        owner.lifecycleScope.launch(Dispatchers.IO) {
            try {
                if (eu.kanade.tachiyomi.data.extensionstore.DefaultExtensionCatalogue.addOnce(this@App)) {
                    eu.kanade.tachiyomi.data.extensionstore.ExtensionStoreRepository.get(this@App).onCataloguesChanged()
                }
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (error: Exception) {
                logcat(LogPriority.WARN, error) { "Unable to configure the default extension catalogue" }
            }
        }
        if (!BuildConfig.ISOLATED_READER_PROBE) {
            RetroactiveTracking.onForeground()
            it.lorelore.nyanime.tracking.TrackingEditWorker.resumePending(this)
            LibraryAutoTracking.onForeground()
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        SecureActivityDelegate.onApplicationStopped()
        RetroactiveTracking.onBackground()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (uiDependenciesInitialized) Injekt.get<eu.kanade.domain.ui.ThemeController>().reconcile()
    }

    override fun getPackageName(): String {
        try {
            // Override the value passed as X-Requested-With in WebView requests
            val stackTrace = Looper.getMainLooper().thread.stackTrace
            val isChromiumCall = stackTrace.any { trace ->
                trace.className.equals("org.chromium.base.BuildInfo", ignoreCase = true) &&
                    setOf("getAll", "getPackageName", "<init>").any { trace.methodName.equals(it, ignoreCase = true) }
            }

            if (isChromiumCall) return WebViewUtil.spoofedPackageName(applicationContext)
        } catch (_: Exception) {
        }

        return super.getPackageName()
    }

    private fun setupNotificationChannels() {
        try {
            Notifications.createChannels(this)
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Failed to modify notification channels" }
        }
    }

    private inner class DisableIncognitoReceiver : BroadcastReceiver() {
        private var registered = false

        override fun onReceive(context: Context, intent: Intent) {
            basePreferences.incognitoMode().set(false)
        }

        fun register() {
            if (!registered) {
                ContextCompat.registerReceiver(
                    this@App,
                    this,
                    IntentFilter(ACTION_DISABLE_INCOGNITO_MODE),
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
                registered = true
            }
        }

        fun unregister() {
            if (registered) {
                unregisterReceiver(this)
                registered = false
            }
        }
    }
}

private const val ACTION_DISABLE_INCOGNITO_MODE = "tachi.action.DISABLE_INCOGNITO_MODE"
