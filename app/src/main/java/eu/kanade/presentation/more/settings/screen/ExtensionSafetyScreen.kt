package eu.kanade.presentation.more.settings.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.extensionsafety.VirusTotalKeyResult
import eu.kanade.tachiyomi.data.extensionsafety.VirusTotalService
import eu.kanade.tachiyomi.data.extensionsafety.VirusTotalStatus
import eu.kanade.tachiyomi.util.system.openInBrowser
import kotlinx.coroutines.launch
import tachiyomi.presentation.core.components.material.Scaffold

internal object ExtensionSafetyScreen : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val service = remember(context) { VirusTotalService.get(context) }
        val status by service.status.collectAsStateWithLifecycle()
        val scope = rememberCoroutineScope()
        var editing by remember { mutableStateOf(false) }
        var disabling by remember { mutableStateOf(false) }
        var failed by remember { mutableStateOf(false) }
        Scaffold(topBar = { behavior ->
            AppBar(
                title = stringResource(R.string.vt_settings_title),
                navigateUp = navigator::pop,
                scrollBehavior = behavior,
            )
        }) { padding ->
            Column(
                Modifier.fillMaxWidth().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            stringResource(
                                when (status) {
                                    VirusTotalStatus.LOADING -> R.string.vt_loading
                                    VirusTotalStatus.DISABLED -> R.string.vt_off
                                    VirusTotalStatus.ENABLED -> R.string.vt_on
                                    VirusTotalStatus.UNAVAILABLE -> R.string.vt_keystore_error
                                },
                            ),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(stringResource(R.string.vt_manual))
                        if (status == VirusTotalStatus.DISABLED) {
                            Button(
                                onClick = { editing = true },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.vt_setup))
                            }
                        } else if (status != VirusTotalStatus.LOADING) {
                            OutlinedButton(
                                onClick = {
                                    if (!disabling) {
                                        disabling = true
                                        scope.launch {
                                            failed = !service.disable()
                                            disabling = false
                                        }
                                    }
                                },
                                enabled = !disabling,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.vt_disable))
                            }
                        }
                        if (failed) {
                            Text(stringResource(R.string.vt_delete_error), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Text(stringResource(R.string.vt_disclosure_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.vt_disclosure))
                Text(stringResource(R.string.vt_credential_privacy))
                Text(
                    stringResource(R.string.vt_quota_info),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(onClick = {
                    context.openInBrowser("https://www.virustotal.com/gui/my-apikey", forceDefaultBrowser = true)
                }) {
                    Text(stringResource(R.string.vt_get_key))
                }
                TextButton(onClick = {
                    context.openInBrowser(
                        "https://docs.virustotal.com/reference/public-vs-premium-api",
                        forceDefaultBrowser = true,
                    )
                }) {
                    Text(stringResource(R.string.vt_terms))
                }
            }
        }
        if (editing) VirusTotalKeyDialog(service) { editing = false }
    }
}

@Composable
private fun VirusTotalKeyDialog(service: VirusTotalService, onDismiss: () -> Unit) {
    // Deliberately exclude credentials from saved instance state and screen captures.
    val key = remember { TextFieldState() }
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    fun close() {
        if (!saving) {
            key.clearText()
            onDismiss()
        }
    }
    AlertDialog(
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        onDismissRequest = ::close,
        title = { Text(stringResource(R.string.vt_setup)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.vt_key_hint))
                OutlinedSecureTextField(
                    state = key,
                    enabled = !saving,
                    textObfuscationMode = TextObfuscationMode.Hidden,
                    isError = error != null,
                    label = { Text(stringResource(R.string.vt_key_label)) },
                )
                error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = key.text.isNotBlank() && !saving,
                onClick = {
                    if (!saving) {
                        saving = true
                        scope.launch {
                            val result = service.saveKey(key.text.toString().trim())
                            saving = false
                            when (result) {
                                VirusTotalKeyResult.SAVED -> close()
                                VirusTotalKeyResult.INVALID -> error = R.string.vt_key_invalid
                                VirusTotalKeyResult.FAILED -> error = R.string.vt_keystore_error
                            }
                        }
                    }
                },
            ) {
                Text(stringResource(R.string.vt_enable))
            }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = ::close) { Text(stringResource(R.string.extensions_cancel)) }
        },
    )
}
