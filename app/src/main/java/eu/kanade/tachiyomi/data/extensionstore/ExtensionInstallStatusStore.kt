package eu.kanade.tachiyomi.data.extensionstore

import android.content.Context
import eu.kanade.tachiyomi.data.imported.ExtensionPackageMetadata
import eu.kanade.tachiyomi.data.imported.ApkCatalogueEntry
import eu.kanade.tachiyomi.extension.InstallStep
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import org.json.JSONObject

internal enum class StoreInstallOutcome { AWAITING_ANDROID, ANDROID_CANCELLED, FAILED }

internal data class PendingStoreInstall(
    val packageName: String,
    val version: Long,
    val mode: StoreInstallMode,
    val androidAttempt: String?,
)

@Serializable
internal data class StoreApkRevision(
    val packageName: String,
    val version: Long,
    val url: String,
    val repository: String?,
    val signer: String?,
    val sha256: String?,
) {
    fun matches(entry: StoreEntry): Boolean = this == from(entry)

    companion object {
        fun from(entry: StoreEntry, includeBridge: Boolean = false): StoreApkRevision? {
            if (entry.privateOnly && !includeBridge) return null
            return StoreApkRevision(
                entry.packageName,
                entry.candidateVersion ?: return null,
                entry.candidateUrl ?: return null,
                entry.repository,
                entry.candidateSigner,
                entry.candidateHash,
            )
        }
    }
}

internal fun preferredStoreInstallMode(entry: StoreEntry, androidRequired: Boolean): StoreInstallMode = when {
    entry.privateOnly || entry.imported -> StoreInstallMode.PRIVATE
    entry.installed || androidRequired || !entry.canImport -> StoreInstallMode.SYSTEM
    else -> StoreInstallMode.PRIVATE
}

internal fun StoreEntry.matchesReviewedCandidate(reviewed: StoreEntry): Boolean {
    val candidate = StoreApkRevision.from(this, includeBridge = true) ?: return false
    return candidate == StoreApkRevision.from(reviewed, includeBridge = true) &&
        medium == reviewed.medium &&
        candidateApi == reviewed.candidateApi &&
        candidateDistribution == reviewed.candidateDistribution &&
        packageCandidate?.manifest == reviewed.packageCandidate?.manifest &&
        packageCandidate?.format == reviewed.packageCandidate?.format &&
        packageCandidate?.requiresAndroid == reviewed.packageCandidate?.requiresAndroid
}

@Serializable
internal data class ApprovedBridgeInstall(
    val basePackage: String,
    val medium: StoreMedium,
    val version: Long,
    val signer: String,
    val mode: StoreInstallMode,
    val bridges: List<ApkCatalogueEntry>,
    val createdAt: Long,
) {
    fun matches(base: StoreEntry): Boolean = base.installed && base.enabled &&
        base.packageName == basePackage && base.medium == medium && base.action != StoreAction.TRUST &&
        base.installedVersion == version && base.imported == (mode == StoreInstallMode.PRIVATE) &&
        base.installedMetadata?.let { it.signers.size == 1 && signer in (it.signers + it.signerHistory) } == true

    fun compatibleBridges(base: StoreEntry, current: List<StoreEntry>): List<StoreEntry> {
        if (!matches(base)) return emptyList()
        val approved = current.filter { it.packageCandidate in bridges && !it.installed }
        val related = StoreBridges.bySource(listOf(base) + approved, emptyList(), adult = true)
        return StoreBridges.forInstallation(related[base.id].orEmpty())
    }
}

/** A process restart cannot turn an interrupted transfer into a reported successful installation. */
internal class ExtensionInstallStatusStore(context: Context) {
    private val preferences = context.getSharedPreferences("extension_install_status_v1", Context.MODE_PRIVATE)
    private val mutableBridgeInstalls = MutableStateFlow(
        preferences.all.filterKeys { it.startsWith(BRIDGE_PREFIX) }.mapNotNull { (_, raw) ->
            runCatching { ExtensionPackageMetadata.json.decodeFromString<ApprovedBridgeInstall>(raw as String) }.getOrNull()
        }.associateBy { it.basePackage },
    )
    val bridgeInstalls = mutableBridgeInstalls.asStateFlow()
    private val mutableAndroidRequired = MutableStateFlow(
        preferences.all.filterKeys { it.startsWith(ANDROID_REQUIRED_PREFIX) }.mapNotNull { (_, raw) ->
            runCatching { ExtensionPackageMetadata.json.decodeFromString<StoreApkRevision>(raw as String) }.getOrNull()
        }.associateBy { it.packageName },
    )
    val androidRequired = mutableAndroidRequired.asStateFlow()
    private val mutableOutcomes = MutableStateFlow<Map<String, StoreInstallOutcome>>(emptyMap())
    val outcomes = mutableOutcomes.asStateFlow()

    init {
        val saved = preferences.all
        val outdated = saved.filterKeys {
            it.startsWith(ANDROID_REQUIREMENT_RECORD_PREFIX) && !it.startsWith(ANDROID_REQUIRED_PREFIX)
        }
        if (outdated.isNotEmpty()) {
            val editor = preferences.edit()
            for ((key, payload) in outdated) {
                editor.remove(key)
                val revision = runCatching {
                    ExtensionPackageMetadata.json.decodeFromString<StoreApkRevision>(payload as String)
                }.getOrNull() ?: continue
                if (key != ANDROID_REQUIREMENT_RECORD_PREFIX + revision.packageName) continue
                val status = runCatching {
                    JSONObject(saved[revision.packageName] as String)
                }.getOrNull() ?: continue
                if (status.optString("step") == InstallStep.Error.name &&
                    status.optString("mode") == StoreInstallMode.PRIVATE.name &&
                    status.optLong("version") == revision.version
                ) {
                    editor.remove(revision.packageName)
                }
            }
            editor.apply()
        }
        mutableOutcomes.value = packageStates().mapNotNull { (name, state) ->
            val outcome = state.optString("outcome").takeIf(String::isNotBlank)?.let {
                runCatching { StoreInstallOutcome.valueOf(it) }.getOrNull()
            }
            outcome?.let { name to it }
        }.toMap()
    }

    private fun packageStates(): Map<String, JSONObject> = preferences.all.filterKeys {
        !it.startsWith(BRIDGE_PREFIX) && !it.startsWith(ANDROID_REQUIREMENT_RECORD_PREFIX)
    }.mapNotNull { (name, raw) ->
        runCatching { name to JSONObject(raw as String) }.getOrNull()
    }.toMap()

    @Synchronized fun read(): Map<String, InstallStep> = packageStates().mapNotNull { (name, data) ->
        runCatching {
            val step = InstallStep.valueOf(data.getString("step"))
            name to when (step) {
                InstallStep.Pending, InstallStep.Downloading -> InstallStep.Error
                else -> step
            }
        }.getOrNull()
    }.toMap()

    @Synchronized fun pendingInstalls(): List<PendingStoreInstall> =
        packageStates().mapNotNull { (name, state) -> state.pendingInstall(name) }

    @Synchronized fun pendingInstall(packageName: String): PendingStoreInstall? =
        packageState(packageName).pendingInstall(packageName)

    private fun JSONObject.pendingInstall(packageName: String): PendingStoreInstall? {
        if (optString("step") != InstallStep.Installing.name) return null
        val version = optLong("version").takeIf { it > 0 } ?: return null
        val mode = runCatching { StoreInstallMode.valueOf(getString("mode")) }.getOrNull() ?: return null
        return PendingStoreInstall(packageName, version, mode, optString("androidAttempt").takeIf(String::isNotBlank))
    }

    private fun packageState(packageName: String): JSONObject = runCatching {
        JSONObject(requireNotNull(preferences.getString(packageName, null)))
    }.getOrDefault(JSONObject())

    @Synchronized fun set(
        packageName: String,
        step: InstallStep,
        expectedVersion: Long? = null,
        mode: StoreInstallMode? = null,
        outcome: StoreInstallOutcome? = null,
        androidAttempt: String? = null,
    ) {
        val data = packageState(packageName)
        expectedVersion?.let { data.put("version", it) }
        mode?.let { data.put("mode", it.name) }
        data.put("outcome", outcome?.name)
        data.put("androidAttempt", androidAttempt)
        preferences.edit().putString(
            packageName,
            data.put("step", step.name).put("at", System.currentTimeMillis()).toString(),
        ).apply()
        mutableOutcomes.update { if (outcome == null) it - packageName else it + (packageName to outcome) }
    }

    @Synchronized fun forget(packageName: String) {
        preferences.edit().remove(packageName).apply()
        mutableOutcomes.update { it - packageName }
    }

    @Synchronized fun rememberAndroidRequirement(entry: StoreEntry) {
        val revision = StoreApkRevision.from(entry) ?: return
        preferences.edit().putString(
            ANDROID_REQUIRED_PREFIX + revision.packageName,
            ExtensionPackageMetadata.json.encodeToString(revision),
        ).apply()
        mutableAndroidRequired.update { it + (revision.packageName to revision) }
    }

    @Synchronized fun approveBridges(plan: ApprovedBridgeInstall) {
        val payload = ExtensionPackageMetadata.json.encodeToString(plan)
        check(preferences.edit().putString(BRIDGE_PREFIX + plan.basePackage, payload).commit())
        mutableBridgeInstalls.update { it + (plan.basePackage to plan) }
    }

    @Synchronized fun clearBridgeApproval(plan: ApprovedBridgeInstall) {
        if (mutableBridgeInstalls.value[plan.basePackage] != plan) return
        preferences.edit().remove(BRIDGE_PREFIX + plan.basePackage).commit()
        mutableBridgeInstalls.update { it - plan.basePackage }
    }

    private companion object {
        const val BRIDGE_PREFIX = "bridge:"
        const val ANDROID_REQUIREMENT_RECORD_PREFIX = "android-required:"
        // Earlier records predate recognition of optional web link activities.
        const val ANDROID_REQUIRED_PREFIX = "${ANDROID_REQUIREMENT_RECORD_PREFIX}v2:"
    }
}
