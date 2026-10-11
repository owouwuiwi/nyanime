package eu.kanade.tachiyomi.di

import android.app.Application
import androidx.preference.PreferenceManager
import aniyomi.core.common.torrent.TorrentPreferences
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ClassKey
import dev.zacsweers.metro.IntoMap
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.domain.ui.ThemeController
import eu.kanade.domain.ui.ThemeModeApplier
import eu.kanade.domain.ui.ThemeSettingsRepository
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import eu.kanade.tachiyomi.data.theme.AndroidThemeModeApplier
import eu.kanade.tachiyomi.data.theme.AndroidThemeSettingsRepository
import eu.kanade.tachiyomi.network.NetworkPreferences
import eu.kanade.tachiyomi.ui.player.settings.AdvancedPlayerPreferences
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.DecoderPreferences
import eu.kanade.tachiyomi.ui.player.settings.GesturePreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import eu.kanade.tachiyomi.ui.privacy.PrivacyContentIndex
import eu.kanade.tachiyomi.ui.privacy.PrivacyDisplayPreferences
import eu.kanade.tachiyomi.ui.privacy.PrivacyIncognitoResolver
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.util.system.isDebugBuildType
import tachiyomi.core.common.preference.AndroidPreferenceStore
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.storage.AndroidStorageFolderProvider
import tachiyomi.domain.backup.service.BackupPreferences
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.storage.service.StoragePreferences

internal interface PreferenceBindings {
    val app: Application

    @Provides
    @SingleIn(AppScope::class)
    fun providePreferenceStore(): PreferenceStore =
        AndroidPreferenceStore(app)

    @Provides
    @IntoMap
    @ClassKey(PreferenceStore::class)
    fun exposePreferenceStore(value: PreferenceStore): Any = value

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(ThemeSettingsRepository::class)
    fun provideThemeSettingsRepository(): Any =
        AndroidThemeSettingsRepository(PreferenceManager.getDefaultSharedPreferences(app))

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(ThemeModeApplier::class)
    fun provideThemeModeApplier(): Any = AndroidThemeModeApplier(app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(ThemeController::class)
    fun provideThemeController(): Any = ThemeController(resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    fun provideNetworkPreferences(preferences: PreferenceStore): NetworkPreferences =
        NetworkPreferences(preferences, verboseLogging = isDebugBuildType)

    @Provides
    @IntoMap
    @ClassKey(NetworkPreferences::class)
    fun exposeNetworkPreferences(value: NetworkPreferences): Any = value

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(SourcePreferences::class)
    fun provideSourcePreferences(): Any = SourcePreferences(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(SecurityPreferences::class)
    fun provideSecurityPreferences(): Any = SecurityPreferences(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(PrivacyDisplayPreferences::class)
    fun providePrivacyDisplayPreferences(): Any = PrivacyDisplayPreferences(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(PrivacyContentIndex::class)
    fun providePrivacyContentIndex(): Any = PrivacyContentIndex(resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(PrivacyIncognitoResolver::class)
    fun providePrivacyIncognitoResolver(): Any = PrivacyIncognitoResolver(resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(LibraryPreferences::class)
    fun provideLibraryPreferences(): Any = LibraryPreferences(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(ReaderPreferences::class)
    fun provideReaderPreferences(): Any = ReaderPreferences(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(PlayerPreferences::class)
    fun providePlayerPreferences(): Any = PlayerPreferences(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(GesturePreferences::class)
    fun provideGesturePreferences(): Any = GesturePreferences(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(DecoderPreferences::class)
    fun provideDecoderPreferences(): Any = DecoderPreferences(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(SubtitlePreferences::class)
    fun provideSubtitlePreferences(): Any = SubtitlePreferences(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AudioPreferences::class)
    fun provideAudioPreferences(): Any = AudioPreferences(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(TorrentPreferences::class)
    fun provideTorrentPreferences(): Any = TorrentPreferences(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AdvancedPlayerPreferences::class)
    fun provideAdvancedPlayerPreferences(): Any = AdvancedPlayerPreferences(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(TrackPreferences::class)
    fun provideTrackPreferences(): Any = TrackPreferences(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(DownloadPreferences::class)
    fun provideDownloadPreferences(): Any = DownloadPreferences(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(BackupPreferences::class)
    fun provideBackupPreferences(): Any = BackupPreferences(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(StoragePreferences::class)
    fun provideStoragePreferences(): Any {
        return StoragePreferences(
            folderProvider = resolve<AndroidStorageFolderProvider>(),
            preferenceStore = resolve(),
        )
    }

    @Provides
    @SingleIn(AppScope::class)
    fun provideUiPreferences(preferences: PreferenceStore): UiPreferences =
        UiPreferences(preferences)

    @Provides
    @IntoMap
    @ClassKey(UiPreferences::class)
    fun exposeUiPreferences(value: UiPreferences): Any = value

    @Provides
    @SingleIn(AppScope::class)
    fun provideBasePreferences(preferences: PreferenceStore): BasePreferences =
        BasePreferences(app, preferences)

    @Provides
    @IntoMap
    @ClassKey(BasePreferences::class)
    fun exposeBasePreferences(value: BasePreferences): Any = value
}
