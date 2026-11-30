package eu.kanade.tachiyomi.imported

import android.app.Activity
import android.app.Instrumentation
import android.content.ContextWrapper
import android.os.Bundle
import eu.kanade.tachiyomi.data.imported.ExtensionPackageManifest
import eu.kanade.tachiyomi.data.imported.ExtensionPackageMetadata
import eu.kanade.tachiyomi.data.imported.ImportedAddonDeclaration
import eu.kanade.tachiyomi.data.imported.ImportedApkLegacyState
import eu.kanade.tachiyomi.data.imported.ImportedApkLoader
import eu.kanade.tachiyomi.data.imported.ImportedApkRecord
import eu.kanade.tachiyomi.data.imported.ImportedApkStorage
import eu.kanade.tachiyomi.extension.ExtensionPackageArchive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonArray
import java.io.File
import java.nio.file.Files

/** Opt-in verification of the active APK inventory and, with a fixture, the import ABI. */
class ApkImportDeviceProbe : Instrumentation() {
    private var arguments = Bundle()

    override fun onCreate(arguments: Bundle?) {
        this.arguments = arguments ?: Bundle()
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        val output = Bundle()
        try {
            runBlocking(Dispatchers.IO) {
                val directory = Files.createTempDirectory(targetContext.cacheDir.toPath(), "apk-import-probe-").toFile()
                try {
                    val isolated = object : ContextWrapper(targetContext) {
                        override fun getFilesDir(): File = directory
                    }
                    val storage = ImportedApkStorage(isolated)
                    checkRegistry(directory, storage)
                    arguments.getString("asset")?.let { asset ->
                        val fixture = File(directory, "fixture.apk")
                        context.assets.open(asset).use { input -> fixture.outputStream().use { input.copyTo(it) } }
                        val hash = ExtensionPackageArchive.sha256(fixture)
                        val signer = requireNotNull(arguments.getString("signer"))
                        val record = storage.stage(fixture, signer, hash, "https://example.invalid/index.json")
                        require(ImportedApkLoader.instantiate(isolated, record).isNotEmpty())
                    }
                } finally {
                    directory.deleteRecursively()
                }
            }
            output.putString("stream", "Imported APK inventory and retirement verified.")
            finish(Activity.RESULT_OK, output)
        } catch (error: Throwable) {
            output.putString("stream", android.util.Log.getStackTraceString(error))
            finish(Activity.RESULT_CANCELED, output)
        }
    }

    private fun checkRegistry(directory: File, storage: ImportedApkStorage) {
        val root = File(directory, ImportedApkLegacyState.DIRECTORY)
        val labels = mapOf("en" to "Example add-on")
        fun record(namespace: String, activation: String, digit: Char, shared: Boolean = false): ImportedApkRecord {
            val hash = digit.toString().repeat(64)
            val manifest = ExtensionPackageManifest(
                schema = 2,
                packageName = namespace,
                name = namespace,
                versionCode = 1,
                versionName = "1.0.0",
                medium = "addon",
                extensionLib = 2.0,
                entryPoints = listOf("$namespace.Entry"),
                sources = emptyList(),
                hashes = emptyMap(),
                addon = ImportedAddonDeclaration(2, activation, labels, labels, labels),
            )
            return ImportedApkRecord(
                manifest,
                "a".repeat(64),
                hash,
                "https://example.invalid/index.json",
                "$hash.apk",
                format = "apk",
                isShared = shared,
            ).also { storage.file(it).writeText("registry fixture only") }
        }

        val feed = record("test.addon.feed", "explore_feed", 'b')
        val android = record("test.addon.android", "explore_feed", 'c', shared = true)
        val active = record("test.addon.action", "more_action", 'd')
        val old = record("test.addon.old", "more_action", 'e')
            .let { it.copy(file = "${it.sha256}.rin", format = "rin") }
        File(root, old.file).writeText("unrecognized historical content")
        val json = ExtensionPackageMetadata.json
        val noFormat = JsonObject((json.encodeToJsonElement(old) as JsonObject) - "format")
        val index = File(root, "active.json")
        index.writeText(JsonArray(listOf(feed, android, active, old).map { json.encodeToJsonElement(it) } + noFormat).toString())

        check(storage.records() == listOf(android, active))
        check(runCatching { storage.file(old) }.isFailure)
        check(storage.retireExploreFeeds() == listOf(android, active))
        val rewritten = index.readText()
        val entries = json.parseToJsonElement(rewritten).jsonArray
        check(entries == JsonArray(listOf(android, active, old).map { json.encodeToJsonElement(it) } + noFormat))
        check(storage.file(feed).isFile)
        check(storage.retireExploreFeeds() == listOf(android, active))
        check(index.readText() == rewritten)
    }
}
