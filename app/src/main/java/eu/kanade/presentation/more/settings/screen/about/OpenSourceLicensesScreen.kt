// Modified for Nyanime.
package eu.kanade.presentation.more.settings.screen.about

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.entity.Library
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.R
import it.lorelore.nyanime.presentation.design.components.ActivityIndicator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import androidx.compose.ui.res.stringResource as androidStringResource

class OpenSourceLicensesScreen : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current.applicationContext
        val focus = LocalFocusManager.current
        var attempt by remember { mutableIntStateOf(0) }
        val catalog by produceState<LicenseCatalog?>(initialValue = null, context, attempt) {
            value = null
            value = withContext(Dispatchers.IO) { readCatalog(context) }
        }
        var query by rememberSaveable { mutableStateOf("") }
        val list = rememberLazyListState()
        fun edit(text: String) {
            query = text.take(256)
            list.requestScrollToItem(0)
        }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.licenses),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = ::edit,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    label = { Text(androidStringResource(R.string.licenses_catalog_search)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { edit("") }) {
                                Icon(Icons.Outlined.Close, androidStringResource(R.string.licenses_clear_search))
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                    singleLine = true,
                )
                val loaded = catalog
                if (loaded == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ActivityIndicator() }
                } else {
                    val results = remember(loaded, query) {
                        val terms = query.trim().split(Regex("\\s+"))
                        loaded.entries.filter { item -> terms.all { item.search.contains(it, ignoreCase = true) } }
                            .groupBy { it.catalog != null }
                    }
                    FastScrollLazyColumn(
                        state = list,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        if (loaded.incomplete) item("warning") { LicenseReadWarning { attempt++ } }
                        for (bundled in listOf(true, false)) {
                            val entries = results[bundled].orEmpty()
                            if (entries.isEmpty()) continue
                            item("heading:$bundled") {
                                val label = if (bundled) R.string.licenses_bundled else R.string.licenses_dependencies
                                Text(
                                    androidStringResource(label, entries.size),
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
                                        .semantics { heading() },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            items(entries, key = LicenseEntry::key, contentType = { "license" }) { entry ->
                                TextPreferenceWidget(
                                    title = entry.name,
                                    subtitle = entry.subtitle,
                                    onPreferenceClick = {
                                        focus.clearFocus()
                                        navigator.push(OpenSourceLibraryLicenseScreen(entry.id, bundled, entry.catalog))
                                    },
                                )
                            }
                        }
                        if (results.isEmpty() && loaded.entries.isNotEmpty()) {
                            item("empty") {
                                Column(
                                    Modifier.fillMaxWidth().padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(stringResource(MR.strings.no_results_found))
                                    TextButton(onClick = { edit("") }) {
                                        Text(androidStringResource(R.string.licenses_clear_search))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LicenseReadWarning(retry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text(androidStringResource(R.string.licenses_read_warning), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = retry) { Text(stringResource(MR.strings.action_retry)) }
    }
}

private data class LicenseEntry(
    val id: String,
    val name: String,
    val subtitle: String,
    val catalog: String?,
    val search: String,
) {
    val key = "${catalog.orEmpty()}:$id"
}

private class LicenseCatalog(val entries: List<LicenseEntry>, val incomplete: Boolean)

internal data class BundledLicense(
    val name: String,
    val website: String,
    val licenseName: String,
    val asset: String,
    val notice: String? = null,
) {
    val id get() = "$name\n$asset\n${notice.orEmpty()}"
}

private val catalogs = listOf("licenses/catalog.json", "licenses/native/catalog.json")

/** Never let a damaged optional registry hide the rest of the offline inventory. */
private fun readCatalog(context: Context): LicenseCatalog {
    var incomplete = false
    val entries = mutableListOf<LicenseEntry>()
    for (path in catalogs) {
        val group = readLicensePart { readBundledLicenses(context, path) }
        if (group == null) {
            incomplete = true
            continue
        }
        for (item in group) {
            val search = "${item.name} ${item.licenseName} ${item.asset} ${item.notice.orEmpty()}"
            entries += LicenseEntry(item.id, item.name, item.licenseName, path, search)
        }
    }
    val dependencies = readLicensePart { readDependencyLicenses(context) }
    if (dependencies == null) incomplete = true
    val counts = dependencies.orEmpty().groupingBy { it.name }.eachCount()
    for (item in dependencies.orEmpty()) {
        val licenses = item.licenses.joinToString { it.name }
        val version = item.artifactVersion.orEmpty()
        val name = item.name.ifBlank { item.uniqueId }
        val subtitle = listOf(version, licenses).filter(String::isNotBlank).joinToString(" · ")
        val label = if ((counts[item.name] ?: 0) > 1) "$subtitle\n${item.uniqueId}".trim() else subtitle
        val spdx = item.licenses.joinToString(" ") { it.spdxId.orEmpty() }
        val search = "$name ${item.uniqueId} $version $licenses $spdx"
        entries += LicenseEntry(item.uniqueId, name, label, null, search)
    }
    return LicenseCatalog(
        entries.distinctBy(LicenseEntry::key).sortedBy { it.name.lowercase() },
        incomplete || entries.isEmpty(),
    )
}

internal inline fun <T> readLicensePart(read: () -> T): T? = try {
    read()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

internal fun readBundledLicenses(context: Context, catalog: String? = null): List<BundledLicense> =
    catalogs.filter { catalog == null || it == catalog }.flatMap { path ->
        context.assets.open(path).bufferedReader().use { reader ->
            val entries = JSONArray(reader.readText())
            List(entries.length()) { index ->
                val item = entries.getJSONObject(index)
                BundledLicense(
                    item.getString("name"),
                    item.optString("website"),
                    item.getString("licenseName"),
                    item.getString("asset"),
                    item.optString("notice").takeIf(String::isNotBlank),
                )
            }
        }
    }

internal fun readDependencyLicenses(context: Context): List<Library> =
    Libs.Builder().withJson(
        context.resources.openRawResource(R.raw.aboutlibraries).bufferedReader().use { it.readText() },
    ).build().libraries.toList()
