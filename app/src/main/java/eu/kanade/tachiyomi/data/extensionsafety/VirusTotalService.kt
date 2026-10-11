package eu.kanade.tachiyomi.data.extensionsafety

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okhttp3.Call
import okio.Buffer
import okio.source
import java.io.File

/** Only an explicit UI action can create a network call. There is no polling, retry loop or background scan. */
internal class VirusTotalService(
    private val keys: VirusTotalCredentials,
    private val quota: VirusTotalQuota,
    private val client: VirusTotalClient,
) {
    private val lock = Mutex()
    private val mutableStatus = MutableStateFlow(VirusTotalStatus.LOADING)
    val status: StateFlow<VirusTotalStatus> = mutableStatus.asStateFlow()
    private var generation = 0L
    private val calls = mutableSetOf<Call>()
    private val uploads = mutableMapOf<String, Upload>()

    init {
        CoroutineScope(Dispatchers.IO).launch {
            lock.withLock {
                if (mutableStatus.value == VirusTotalStatus.LOADING) {
                    mutableStatus.value = try {
                        if (keys.read() == null) VirusTotalStatus.DISABLED else VirusTotalStatus.ENABLED
                    } catch (_: Exception) {
                        VirusTotalStatus.UNAVAILABLE
                    }
                }
            }
        }
    }

    suspend fun saveKey(apiKey: String): VirusTotalKeyResult {
        if (!VirusTotalReports.hex.matches(apiKey)) return VirusTotalKeyResult.INVALID
        return withContext(Dispatchers.IO) {
            lock.withLock {
                revoke()
                try {
                    keys.save(apiKey)
                    mutableStatus.value = VirusTotalStatus.ENABLED
                    VirusTotalKeyResult.SAVED
                } catch (_: Exception) {
                    mutableStatus.value = VirusTotalStatus.UNAVAILABLE
                    VirusTotalKeyResult.FAILED
                }
            }
        }
    }

    suspend fun disable(): Boolean = withContext(NonCancellable + Dispatchers.IO) {
        lock.withLock {
            revoke()
            try {
                keys.clear()
                true
            } catch (_: Exception) {
                mutableStatus.value = VirusTotalStatus.UNAVAILABLE
                false
            }
        }
    }

    private fun revoke() {
        mutableStatus.value = VirusTotalStatus.DISABLED
        generation++
        calls.forEach(Call::cancel)
        calls.clear()
        uploads.clear()
    }

    suspend fun checkReport(sha256: String): VirusTotalResult = manual(sha256) { session, hash ->
        execute(session, hash, Action.REPORT, build = { client.report(it, hash) }) {
            VirusTotalReports.file(it, hash)
        }
    }

    suspend fun checkAnalysis(analysisId: String, sha256: String): VirusTotalResult = manual(sha256) { session, hash ->
        if (!VirusTotalReports.analysisId.matches(analysisId)) return@manual VirusTotalResult.InvalidResponse
        execute(session, hash, Action.ANALYSIS, analysisId, build = { client.analysis(it, analysisId) }) {
            VirusTotalReports.analysis(it, analysisId, hash)
        }
    }

    /** The caller already verified the APK and must obtain separate permission to share this exact digest. */
    suspend fun upload(
        file: File,
        sha256: String,
        confirmed: Boolean,
    ): VirusTotalResult = manual(sha256) { session, hash ->
        if (!confirmed) return@manual VirusTotalResult.ConfirmationRequired
        val bytes = try {
            val length = file.length()
            if (length > MAX_UPLOAD_BYTES) return@manual VirusTotalResult.FileTooLarge
            if (length <= 0L || !file.isFile) return@manual VirusTotalResult.InvalidFile
            val data = Buffer()
            file.source().use { source ->
                while (data.size <= MAX_UPLOAD_BYTES) {
                    currentCoroutineContext().ensureActive()
                    val limit = minOf(65_536L, MAX_UPLOAD_BYTES + 1L - data.size)
                    if (source.read(data, limit) == -1L) break
                }
            }
            if (data.size > MAX_UPLOAD_BYTES) return@manual VirusTotalResult.FileTooLarge
            if (data.size != length) return@manual VirusTotalResult.InvalidFile
            // The request reads only these immutable segments, never the path after verification.
            data.readByteString()
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            return@manual VirusTotalResult.InvalidFile
        }
        if (bytes.sha256().hex() != hash) return@manual VirusTotalResult.InvalidFile
        execute(session, hash, Action.UPLOAD, build = { client.upload(it, bytes) }) {
            VirusTotalReports.submission(it)
        }
    }

    private suspend fun manual(
        sha256: String,
        action: suspend (Long, String) -> VirusTotalResult,
    ): VirusTotalResult = withContext(Dispatchers.IO) {
        val session = lock.withLock {
            if (mutableStatus.value != VirusTotalStatus.ENABLED) return@withContext VirusTotalResult.Disabled
            generation
        }
        if (!VirusTotalReports.hex.matches(sha256)) return@withContext VirusTotalResult.InvalidFile
        action(session, sha256.lowercase())
    }

    private suspend fun execute(
        session: Long,
        hash: String,
        action: Action,
        id: String? = null,
        build: (String) -> Call,
        parse: (JsonObject) -> VirusTotalResult,
    ): VirusTotalResult {
        val call = lock.withLock {
            currentCoroutineContext().ensureActive()
            if (session != generation || mutableStatus.value != VirusTotalStatus.ENABLED) {
                return VirusTotalResult.Disabled
            }
            if (action == Action.UPLOAD) {
                uploads[hash]?.let { previous ->
                    return previous.id?.let { VirusTotalResult.Submitted(it) } ?: VirusTotalResult.Pending
                }
            }
            val key = try {
                checkNotNull(keys.read())
            } catch (_: Exception) {
                revoke()
                mutableStatus.value = VirusTotalStatus.UNAVAILABLE
                return VirusTotalResult.Disabled
            }
            val next = try {
                build(key)
            } catch (_: Exception) {
                return VirusTotalResult.InvalidResponse
            }
            try {
                quota.reserve()?.let { return it }
            } catch (_: Exception) {
                return VirusTotalResult.Quota(null)
            }
            if (action == Action.UPLOAD) uploads[hash] = Upload(inFlight = true)
            calls += next
            next
        }

        var outcome: VirusTotalResult = VirusTotalResult.NetworkError
        try {
            outcome = client.execute(call, parse)
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
        } finally {
            withContext(NonCancellable) {
                lock.withLock {
                    calls.remove(call)
                    if (session != generation) {
                        outcome = VirusTotalResult.Disabled
                    } else {
                        updateUpload(hash, action, id, outcome)
                        val limit = outcome as? VirusTotalResult.Quota
                        if (limit != null) runCatching { quota.throttle(limit.retryAfterSeconds) }
                    }
                }
            }
        }
        return outcome
    }

    /** Ambiguous transport failures require a manual hash check before a fresh, separately confirmed submission. */
    private fun updateUpload(hash: String, action: Action, id: String?, result: VirusTotalResult) {
        val existing = uploads[hash] ?: return
        when (action) {
            Action.UPLOAD -> when (result) {
                is VirusTotalResult.Submitted -> uploads[hash] = Upload(id = result.analysisId)
                VirusTotalResult.NetworkError, VirusTotalResult.InvalidResponse -> uploads[hash] = Upload()
                else -> uploads.remove(hash)
            }
            Action.REPORT, Action.ANALYSIS -> {
                if (existing.inFlight || existing.id != id) return
                if (result is VirusTotalResult.Report ||
                    result == VirusTotalResult.NotFound ||
                    result == VirusTotalResult.Inconclusive
                ) {
                    uploads.remove(hash)
                }
            }
        }
    }

    private enum class Action { REPORT, UPLOAD, ANALYSIS }

    private class Upload(val id: String? = null, val inFlight: Boolean = false)

    companion object {
        const val MAX_UPLOAD_BYTES = 32_000_000L

        @Volatile
        private var instance: VirusTotalService? = null

        fun get(context: Context): VirusTotalService = instance ?: synchronized(this) {
            instance ?: run {
                val app = context.applicationContext
                VirusTotalService(
                    VirusTotalKeyStore(VirusTotalFile(app, "virustotal-key-v1.bin")),
                    VirusTotalQuota(VirusTotalFile(app, "virustotal-quota-v1.bin")),
                    VirusTotalClient(),
                ).also { instance = it }
            }
        }
    }
}
