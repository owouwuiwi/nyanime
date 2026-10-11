package eu.kanade.presentation.more.settings.screen.about

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.text.HtmlCompat
import com.google.android.material.textview.MaterialTextView
import com.mikepenz.aboutlibraries.ui.compose.m3.util.htmlReadyLicenseContent
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.util.Screen
import it.lorelore.nyanime.presentation.design.components.ActivityIndicator
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource

class OpenSourceLibraryLicenseScreen(
    private val id: String,
    private val bundled: Boolean,
) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val uriHandler = LocalUriHandler.current
        val context = LocalContext.current.applicationContext
        val result by produceState<Result<LicenseDetail>?>(initialValue = null, context, id, bundled) {
            value = withContext(Dispatchers.IO) {
                runCatching { readLicenseDetail(context, id, bundled) }
            }
        }
        val license = result?.getOrNull()
        val website = license?.website?.takeIf(String::isNotBlank)

        Scaffold(
            topBar = {
                AppBar(
                    title = license?.name ?: stringResource(MR.strings.licenses),
                    navigateUp = navigator::pop,
                    actions = {
                        if (website != null) {
                            AppBarActions(
                                persistentListOf(
                                    AppBar.Action(
                                        title = stringResource(MR.strings.website),
                                        icon = Icons.Default.Public,
                                        onClick = { uriHandler.openUri(website) },
                                    ),
                                ),
                            )
                        }
                    },
                    scrollBehavior = it,
                )
            },
        ) { contentPadding ->
            if (license == null) {
                Box(Modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.Center) {
                    if (result == null) ActivityIndicator() else Text(stringResource(MR.strings.unknown_error))
                }
            } else {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(contentPadding)
                        .padding(16.dp),
                ) {
                    AndroidView(
                        factory = { MaterialTextView(it).apply { isSaveEnabled = false } },
                        update = { it.text = license.text },
                    )
                }
            }
        }
    }
}

private data class LicenseDetail(val name: String, val website: String?, val text: CharSequence)

private fun readLicenseDetail(context: Context, id: String, bundled: Boolean): LicenseDetail {
    if (bundled) {
        val entry = readBundledLicenses(context).first { it.name == id }
        val text = buildString {
            entry.notice?.let { notice ->
                context.assets.open(notice).bufferedReader().use { append(it.readText()) }
                append("\n\n")
            }
            context.assets.open(entry.asset).bufferedReader().use { append(it.readText()) }
        }
        return LicenseDetail(entry.name, entry.website, text)
    }
    val library = readDependencyLicenses(context).first { it.uniqueId == id }
    val html = library.licenses.joinToString("<br><br>") {
        it.htmlReadyLicenseContent ?: android.text.TextUtils.htmlEncode(it.name)
    }
    return LicenseDetail(library.name, library.website, HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT))
}
