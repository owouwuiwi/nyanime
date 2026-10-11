// Modified for Nyanime.
package eu.kanade.presentation.more.settings.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.privacy.privacyDisplayPreferences
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import eu.kanade.tachiyomi.ui.history.HistoriesTab
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.authenticate
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.isAuthenticationSupported
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableMap
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import androidx.compose.ui.res.stringResource as androidStringResource

object SettingsSecurityScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_security

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow
        val basePreferences = remember { Injekt.get<BasePreferences>() }
        val securityPreferences = remember { Injekt.get<SecurityPreferences>() }
        val authSupported = remember { context.isAuthenticationSupported() }

        val useAuthPref = securityPreferences.useAuthenticator()
        val useAuth by useAuthPref.collectAsState()

        return listOf(
            Preference.PreferenceItem.SwitchPreference(
                preference = basePreferences.incognitoMode(),
                title = stringResource(MR.strings.pref_incognito_mode),
                subtitle = stringResource(AYMR.strings.pref_incognito_mode_summary),
                searchDescription = androidStringResource(R.string.settings_search_incognito_terms),
            ),
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.history),
                searchId = "watch-and-read-history",
                searchDescription = androidStringResource(R.string.settings_search_viewing_history_terms),
                onClick = { navigator.push(HistoriesTab) },
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = useAuthPref,
                title = stringResource(MR.strings.lock_with_biometrics),
                searchDescription = androidStringResource(R.string.settings_search_lock_terms),
                enabled = authSupported,
                onValueChanged = {
                    (context as FragmentActivity).authenticate(
                        title = context.stringResource(MR.strings.lock_with_biometrics),
                    )
                },
            ),
            Preference.PreferenceItem.ListPreference(
                preference = securityPreferences.lockAppAfter(),
                entries = LockAfterValues
                    .associateWith {
                        when (it) {
                            -1 -> stringResource(MR.strings.lock_never)
                            0 -> stringResource(MR.strings.lock_always)
                            else -> pluralStringResource(
                                MR.plurals.lock_after_mins,
                                count = it,
                                it,
                            )
                        }
                    }
                    .toImmutableMap(),
                title = stringResource(MR.strings.lock_when_idle),
                enabled = authSupported && useAuth,
                onValueChanged = {
                    (context as FragmentActivity).authenticate(
                        title = context.stringResource(MR.strings.lock_when_idle),
                    )
                },
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = securityPreferences.hideNotificationContent(),
                title = stringResource(MR.strings.hide_notification_content),
                searchDescription = androidStringResource(R.string.settings_search_private_notification_terms),
            ),
            Preference.PreferenceItem.ListPreference(
                preference = securityPreferences.secureScreen(),
                entries = SecurityPreferences.SecureScreenMode.entries
                    .associateWith { stringResource(it.titleRes) }
                    .toImmutableMap(),
                title = stringResource(MR.strings.secure_screen),
                searchDescription = androidStringResource(R.string.settings_search_secure_screen_terms),
            ),
            Preference.PreferenceItem.InfoPreference(stringResource(MR.strings.secure_screen_summary)),
            Preference.PreferenceItem.TextPreference(
                title = androidStringResource(R.string.vt_settings_title),
                subtitle = androidStringResource(R.string.vt_settings_summary),
                searchId = "extension-safety",
                searchDescription = androidStringResource(R.string.vt_search_terms),
                onClick = { navigator.push(ExtensionSafetyScreen) },
            ),
            privacyDisplayPreferences(),
        )
    }
}

private val LockAfterValues = persistentListOf(
    0, // Always
    1,
    2,
    5,
    10,
    -1, // Never
)
