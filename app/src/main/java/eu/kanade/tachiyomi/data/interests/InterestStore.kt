package eu.kanade.tachiyomi.data.interests

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** This store is outside SharedPreferences, exported backups and the account synchronization paths. */
internal class InterestStore(context: Context) {
    private val file by lazy { AtomicFile(File(context.noBackupFilesDir, "home-interests-v1.json")) }
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    private val state = MutableStateFlow<Settings?>(null)

    val settings = flow {
        lock.withLock { load() }
        emitAll(state.filterNotNull())
    }.flowOn(Dispatchers.IO)

    private fun load(): Settings {
        state.value?.let { return it }
        val result = try {
            Settings(json.decodeFromString<InterestPreferences>(file.readFully().decodeToString()))
        } catch (_: FileNotFoundException) {
            if (file.baseFile.exists()) Settings.Unavailable else Settings(InterestPreferences())
        } catch (_: SerializationException) {
            Settings.Unavailable
        } catch (_: IOException) {
            Settings.Unavailable
        }
        state.value = result
        return result
    }

    suspend fun update(change: (InterestPreferences) -> InterestPreferences?): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            val current = load()
            val next = change(current.preferences) ?: return@withLock false
            if (next == current.preferences && !current.unavailable) return@withLock true
            val bytes = json.encodeToString(InterestPreferences.serializer(), next).encodeToByteArray()
            try {
                val stream = file.startWrite()
                try {
                    stream.write(bytes)
                    file.finishWrite(stream)
                } catch (failure: Throwable) {
                    file.failWrite(stream)
                    throw failure
                }
                // AtomicFile.finishWrite may only log a rename failure. Never confirm a reset that did not persist.
                if (!file.readFully().contentEquals(bytes)) return@withLock false
                state.value = Settings(next)
                true
            } catch (_: IOException) {
                false
            }
        }
    }

    data class Settings(val preferences: InterestPreferences, val unavailable: Boolean = false) {
        companion object {
            val Unavailable = Settings(InterestPreferences(enabled = false), unavailable = true)
        }
    }
}
