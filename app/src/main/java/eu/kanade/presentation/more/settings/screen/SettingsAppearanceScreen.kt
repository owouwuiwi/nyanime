// Modified for Nyanime.
package eu.kanade.presentation.more.settings.screen

import android.app.Activity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import eu.kanade.domain.ui.NyanimeIdentity
import eu.kanade.domain.ui.ThemeController
import eu.kanade.domain.ui.ThemeSettingsRepository
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.StartScreen
import eu.kanade.domain.ui.model.TabletUiMode
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.appearance.AppLanguageScreen
import eu.kanade.presentation.more.settings.widget.SwitchPreferenceWidget
import eu.kanade.presentation.motion.modernMotionEnabled
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.theme.LocalDarkTheme
import eu.kanade.presentation.theme.ThemeModeCards
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.launch
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.LocalDate
import androidx.compose.ui.res.stringResource as androidStringResource

object SettingsAppearanceScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_appearance

    @Composable
    override fun getPreferences(): List<Preference> {
        val uiPreferences = remember { Injekt.get<UiPreferences>() }

        return listOf(
            getThemeGroup(uiPreferences = uiPreferences),
            getDisplayGroup(uiPreferences = uiPreferences),
        )
    }

    @Composable
    private fun getThemeGroup(
        uiPreferences: UiPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val themeController = remember { Injekt.get<ThemeController>() }
        val repository = remember { Injekt.get<ThemeSettingsRepository>() }
        val settings by repository.settings.collectAsState(repository.current())
        val themeScope = rememberCoroutineScope()
        var changingTheme by remember { mutableStateOf(false) }

        val themeModePref = uiPreferences.themeMode()
        val themeMode by themeModePref.collectAsState()

        val amoledPref = uiPreferences.themeDarkAmoled()
        val animationsEnabled = modernMotionEnabled()

        return Preference.PreferenceGroup(
            title = stringResource(AYMR.strings.nyanime_appearance_title),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.CustomPreference(
                    title = stringResource(MR.strings.pref_app_theme),
                    searchId = "app-theme-picker",
                    searchDescription = androidStringResource(R.string.settings_search_theme_terms),
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        ThemeModeCards(
                            themeMode,
                            enabled = !changingTheme,
                            animationsEnabled = animationsEnabled,
                            onSelect = { mode ->
                                changingTheme = true
                                themeScope.launch {
                                    if (themeController.select(mode).isFailure) {
                                        context.toast(AYMR.strings.nyanime_theme_save_error)
                                    }
                                    changingTheme = false
                                }
                            },
                        )
                    }
                },
                Preference.PreferenceItem.SwitchPreference(
                    preference = amoledPref,
                    title = stringResource(MR.strings.pref_dark_theme_pure_black),
                    enabled = LocalDarkTheme.current,
                    subtitle = stringResource(AYMR.strings.nyanime_amoled_description),
                    onValueChanged = {
                        (context as? Activity)?.let { ActivityCompat.recreate(it) }
                        true
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.liquidGlass(),
                    title = androidStringResource(R.string.liquid_glass_style),
                    subtitle = androidStringResource(R.string.liquid_glass_style_description),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.alwaysShowStartupIntro(),
                    title = androidStringResource(R.string.startup_intro_always),
                    subtitle = androidStringResource(R.string.startup_intro_always_description),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.sourceHomeLogo(),
                    title = stringResource(AYMR.strings.nyanime_source_logo_title),
                    subtitle = stringResource(AYMR.strings.nyanime_source_logo_description),
                ),
            ),
        )
    }

    @Composable
    private fun getDisplayGroup(
        uiPreferences: UiPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow

        val now = remember { LocalDate.now() }
        val useAnimetailLayout by uiPreferences.useAnimetailEntryLayout().collectAsState()
        val panoramicEntryCover by uiPreferences.panoramicEntryCover().collectAsState()

        val dateFormat by uiPreferences.dateFormat().collectAsState()
        val formattedNow = remember(dateFormat) {
            UiPreferences.dateFormat(dateFormat).format(now)
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_display),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = androidStringResource(R.string.interests_title),
                    subtitle = androidStringResource(R.string.interests_subtitle),
                    searchId = "home_interests",
                    searchDescription = androidStringResource(R.string.settings_search_interests_terms),
                    onClick = { navigator.push(eu.kanade.tachiyomi.ui.interests.HomeInterestsScreen()) },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.classicHomeLayout(),
                    title = androidStringResource(R.string.classic_home_layout),
                    subtitle = androidStringResource(R.string.classic_home_layout_description),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.useAnimetailEntryLayout(),
                    title = androidStringResource(R.string.animetail_entry_layout),
                    subtitle = androidStringResource(R.string.animetail_entry_layout_description),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.panoramicEntryCover(),
                    title = androidStringResource(R.string.entry_panoramic_cover),
                    enabled = useAnimetailLayout,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.topAlignEntryCover(),
                    title = androidStringResource(R.string.entry_top_aligned_cover),
                    enabled = useAnimetailLayout && !panoramicEntryCover,
                ),
                Preference.PreferenceItem.TextPreference(
                    title = androidStringResource(R.string.work_info_title),
                    subtitle = androidStringResource(R.string.work_info_setting_hint),
                    onClick = { navigator.push(eu.kanade.presentation.workinfo.WorkInfoSettingsScreen()) },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_app_language),
                    onClick = { navigator.push(AppLanguageScreen()) },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.showMangaInOtherLanguages(),
                    title = androidStringResource(R.string.nyanime_other_languages),
                    subtitle = androidStringResource(R.string.nyanime_other_languages_hint),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.tabletUiMode(),
                    entries = TabletUiMode.entries
                        .associateWith { stringResource(it.titleRes) }
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_tablet_ui_mode),
                    onValueChanged = {
                        context.toast(MR.strings.requires_app_restart)
                        true
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.startScreen(),
                    entries = StartScreen.entries
                        .associateWith { stringResource(it.titleRes) }
                        .toImmutableMap(),
                    title = stringResource(AYMR.strings.pref_start_screen),
                    onValueChanged = {
                        context.toast(MR.strings.requires_app_restart)
                        true
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.dateFormat(),
                    entries = DateFormats
                        .associateWith {
                            val formattedDate = UiPreferences.dateFormat(it).format(now)
                            "${it.ifEmpty { stringResource(MR.strings.label_default) }} ($formattedDate)"
                        }
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_date_format),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.relativeTime(),
                    title = stringResource(MR.strings.pref_relative_format),
                    subtitle = stringResource(
                        MR.strings.pref_relative_format_summary,
                        stringResource(MR.strings.relative_time_today),
                        formattedNow,
                    ),
                ),
            ),
        )
    }
}

private val DateFormats = listOf(
    "", // Default
    "MM/dd/yy",
    "dd/MM/yy",
    "yyyy-MM-dd",
    "dd MMM yyyy",
    "MMM dd, yyyy",
)
