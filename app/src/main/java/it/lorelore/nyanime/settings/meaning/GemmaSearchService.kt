package it.lorelore.nyanime.settings.meaning

import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import android.util.AtomicFile
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.EmbeddingEngine
import com.google.ai.edge.litertlm.EmbeddingEngineConfig
import com.google.ai.edge.litertlm.EmbeddingOptions
import com.google.ai.edge.litertlm.InputData
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.resume

class GemmaSearchService : Service() {
    private val thread = HandlerThread("settings-embeddings", android.os.Process.THREAD_PRIORITY_BACKGROUND)
    private lateinit var worker: Handler
    private lateinit var messenger: Messenger
    private val files by lazy { GemmaModelDownload.files(this) }
    private var engine: EmbeddingEngine? = null
    private var activeIndex: Pair<String, List<FloatArray>>? = null

    @Volatile private var progressTarget: Messenger? = null

    override fun onCreate() {
        super.onCreate()
        thread.start()
        worker = Handler(thread.looper)
        val requests = Handler(Looper.getMainLooper()) { message ->
            if (message.what != SEARCH) return@Handler false
            val query = message.data.getString(QUERY).orEmpty()
            val documents = message.data.getStringArrayList(DOCUMENTS).orEmpty()
            val recipient = message.replyTo
            progressTarget = recipient
            // An inference already in progress can finish. Skip any queued, superseded query.
            worker.removeCallbacksAndMessages(null)
            worker.post {
                val reply = try {
                    files.whenIdle { find(query, documents) }
                } catch (_: Exception) {
                    null
                } catch (_: LinkageError) {
                    null
                }
                try {
                    recipient?.send(
                        Message.obtain().apply {
                            if (reply != null) data = Bundle().apply { putIntArray(RESULTS, reply) }
                        },
                    )
                } catch (_: RemoteException) {
                    // The caller can leave the search while inference is running.
                }
            }
            true
        }
        messenger = Messenger(requests)
    }

    override fun onBind(intent: Intent): IBinder = messenger.binder

    override fun onDestroy() {
        progressTarget = null
        worker.removeCallbacksAndMessages(null)
        worker.post {
            try {
                engine?.close()
            } finally {
                try {
                    files.whenIdle { !files.model.exists() && files.clearDerived() }
                } catch (_: IOException) {
                    // Leftovers remain visible to the removal action in Settings.
                } finally {
                    thread.quitSafely()
                }
            }
        }
        super.onDestroy()
    }

    private fun find(query: String, documents: List<String>): IntArray {
        if (!GemmaModelDownload.installed(this) || query.isBlank() || documents.isEmpty()) return IntArray(0)
        val modelEngine = engine ?: openEngine().also { engine = it }
        val key = MessageDigest.getInstance("SHA-256")
            .digest(documents.joinToString("\u0000").encodeToByteArray()).toHexString()
        val vectors = activeIndex?.takeIf { it.first == key }?.second ?: readIndex(key, documents.size)
            ?: buildList<FloatArray> {
                for (batch in documents.chunked(8)) {
                    if (progressTarget == null) return IntArray(0)
                    modelEngine.computeEmbeddingBatch(
                        batch.map { listOf(InputData.Text(it)) },
                        EmbeddingOptions(true),
                    ).forEach { add(it.embedding) }
                    // A more recent query can reuse the same index while it is being built.
                    try {
                        progressTarget?.send(
                            Message.obtain().apply {
                                what = INDEXING
                                arg1 = this@buildList.size * 100 / documents.size
                            },
                        )
                    } catch (_: RemoteException) {
                        return IntArray(0)
                    }
                }
            }.also { writeIndex(key, it) }
        activeIndex = key to vectors
        val needle = modelEngine.computeEmbedding(
            listOf(InputData.Text("task: search result | query: $query")),
            EmbeddingOptions(true),
        ).embedding
        return relatedSettingIndices(needle, vectors)
    }

    private fun openEngine(): EmbeddingEngine {
        val model = files.model
        if (!GemmaModelDownload.verify(model)) {
            files.remove()
            throw IOException("EmbeddingGemma file failed verification")
        }
        val cache = files.cache.apply { mkdirs() }
        return EmbeddingEngine(
            EmbeddingEngineConfig(model.absolutePath, Backend.CPU(), null, null, cache.absolutePath),
        ).apply { initialize() }
    }

    private fun indexFile() = AtomicFile(files.index)

    private fun readIndex(key: String, count: Int): List<FloatArray>? = try {
        DataInputStream(indexFile().openRead().buffered()).use { input ->
            if (input.readUTF() != key || input.readInt() != count) return null
            List(count) {
                val length = input.readInt()
                if (length !in 1..1024) return null
                FloatArray(length) { input.readFloat() }
            }
        }
    } catch (_: IOException) {
        null
    }

    private fun writeIndex(key: String, vectors: List<FloatArray>) {
        if (!GemmaModelDownload.installed(this)) return
        val file = indexFile()
        val stream = try {
            file.startWrite()
        } catch (_: IOException) {
            return
        }
        try {
            val output = DataOutputStream(stream.buffered())
            output.writeUTF(key)
            output.writeInt(vectors.size)
            vectors.forEach { vector ->
                output.writeInt(vector.size)
                vector.forEach { output.writeFloat(it) }
            }
            output.flush()
            file.finishWrite(stream)
            if (!GemmaModelDownload.installed(this)) file.delete()
        } catch (_: IOException) {
            file.failWrite(stream)
        }
    }
}

private const val SEARCH = 1
private const val INDEXING = 2
private const val QUERY = "query"
private const val DOCUMENTS = "documents"
private const val RESULTS = "results"

// Bound only while the search screen is composed. All connection callbacks run on the UI thread.
internal class GemmaSearchSession(private val context: Context) : ServiceConnection {
    private var bound = false
    private var endpoint = CompletableDeferred<Messenger?>()
    private var pendingReply: ((IntArray?) -> Unit)? = null

    override fun onServiceConnected(name: ComponentName, binder: IBinder) {
        endpoint.complete(Messenger(binder))
    }

    override fun onServiceDisconnected(name: ComponentName) = close()
    override fun onBindingDied(name: ComponentName) = close()
    override fun onNullBinding(name: ComponentName) = close()

    private suspend fun connect(): Messenger? {
        if (!bound) {
            endpoint = CompletableDeferred()
            bound = try {
                context.bindService(Intent(context, GemmaSearchService::class.java), this, Context.BIND_AUTO_CREATE)
            } catch (_: RuntimeException) {
                false
            }
            if (!bound) return null
        }
        return endpoint.await()
    }

    suspend fun search(
        query: String,
        documents: List<SettingsSearchDocument>,
        onIndexProgress: (Int) -> Unit,
    ): List<String>? {
        val service = connect() ?: return null
        val hits = suspendCancellableCoroutine<IntArray?> { continuation ->
            val finish: (IntArray?) -> Unit = { if (continuation.isActive) continuation.resume(it) }
            pendingReply = finish
            val receiver = Messenger(
                Handler(Looper.getMainLooper()) { reply ->
                    if (reply.what == INDEXING) {
                        if (continuation.isActive && pendingReply === finish) onIndexProgress(reply.arg1)
                        return@Handler true
                    }
                    if (pendingReply === finish) pendingReply = null
                    finish(reply.data.getIntArray(RESULTS))
                    true
                },
            )
            try {
                service.send(
                    Message.obtain(null, SEARCH).apply {
                        replyTo = receiver
                        data = Bundle().apply {
                            putString(QUERY, query.take(512))
                            putStringArrayList(
                                DOCUMENTS,
                                ArrayList(
                                    documents.map { "title: ${it.title.take(100)} | text: ${it.details.take(200)}" },
                                ),
                            )
                        }
                    },
                )
            } catch (_: RemoteException) {
                close()
            }
        }
        return hits?.asSequence()?.mapNotNull { documents.getOrNull(it)?.id }?.toList()
    }

    fun close() {
        if (bound) {
            bound = false
            context.unbindService(this)
        }
        endpoint.complete(null)
        val reply = pendingReply
        pendingReply = null
        reply?.invoke(null)
    }
}
