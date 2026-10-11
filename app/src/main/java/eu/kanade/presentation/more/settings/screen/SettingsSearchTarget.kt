package eu.kanade.presentation.more.settings.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.navigation.Screen

internal val LocalSettingsSearchTarget = compositionLocalOf<String?> { null }

internal class SettingsSearchTarget(val destination: Screen, private val rowId: String) : Screen {
    @Composable
    override fun Content() {
        CompositionLocalProvider(LocalSettingsSearchTarget provides rowId) {
            destination.Content()
        }
    }
}

internal fun Preference.PreferenceItem<*>.settingsSearchId(): String? = when (this) {
    is Preference.PreferenceItem.SwitchPreference -> preference.key()
    is Preference.PreferenceItem.ListPreference<*> -> preference.key()
    is Preference.PreferenceItem.MultiSelectListPreference -> preference.key()
    is Preference.PreferenceItem.EditTextPreference -> preference.key()
    is Preference.PreferenceItem.EditTextInfoPreference -> preference.key()
    is Preference.PreferenceItem.MultiLineEditTextPreference -> preference.key()
    is Preference.PreferenceItem.MPVConfPreference -> preference.key()
    is Preference.PreferenceItem.TextPreference -> searchId
    is Preference.PreferenceItem.BasicListPreference -> searchId
    is Preference.PreferenceItem.SliderPreference -> searchId
    is Preference.PreferenceItem.CustomPreference -> searchId
    else -> null
}
