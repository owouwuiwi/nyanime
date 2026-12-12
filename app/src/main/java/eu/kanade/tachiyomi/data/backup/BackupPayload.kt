package eu.kanade.tachiyomi.data.backup

import okio.Buffer
import okio.ByteString.Companion.decodeHex
import okio.ForwardingSource
import okio.HashingSource
import okio.Source
import okio.buffer
import okio.gzip
import okio.sink
import okio.source
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestOutputStream
import java.security.MessageDigest

/** One transport layer for public PNGs, existing Gzip archives and older bare Protobuf. */
internal object BackupPayload {
    private const val MIB = 1024L * 1024L
    private const val MAX_IMAGE = 2L * 1024L * MIB
    private const val MAX_ARCHIVE = 512L * MIB
    internal val wireLimit get() = minOf(MAX_ARCHIVE, Runtime.getRuntime().maxMemory() / 3)

    data class Proof(val encoded: ByteArray, val protobuf: ByteArray, val length: Int)

    fun write(
        output: OutputStream,
        wire: ByteArray,
        format: BackupFormat,
        append: ((ByteArray) -> Unit) -> Unit = {},
        encodeImage: (ByteArray, OutputStream) -> Unit,
    ): Proof {
        val digest = MessageDigest.getInstance("SHA-256")
        val protobuf = MessageDigest.getInstance("SHA-256")
        var length = 0

        fun compress(sink: okio.Sink) {
            sink.gzip().buffer().use { gzip ->
                fun emit(bytes: ByteArray) {
                    if (bytes.size >
                        wireLimit - length
                    ) {
                        throw IOException("Backup troppo grande per la memoria disponibile.")
                    }
                    gzip.write(bytes)
                    protobuf.update(bytes)
                    length += bytes.size
                }
                emit(wire)
                append(::emit)
            }
        }

        DigestOutputStream(output, digest).use { stream ->
            if (wire.isEmpty() ||
                wire.size > wireLimit
            ) {
                throw IOException("Backup troppo grande per la memoria disponibile.")
            }
            when (format) {
                BackupFormat.NYABK -> compress(stream.sink())
                BackupFormat.BEYOND_CODE -> {
                    val archive = Buffer()
                    compress(archive)
                    encodeImage(archive.readByteArray(), stream)
                }
            }
        }
        return Proof(digest.digest(), protobuf.digest(), length)
    }

    /** Verification reads the actual destination once. Check both file and decoded bytes. */
    fun read(
        input: InputStream,
        expected: Proof? = null,
        limit: Long = wireLimit,
        jsonError: () -> String,
        decodeImage: (InputStream) -> ByteArray,
    ): ByteArray {
        val source = input.source().limited(MAX_IMAGE)
        val hashed = expected?.let { HashingSource.sha256(source) }
        val bytes = (hashed ?: source).buffer().use { stream ->
            val image = stream.rangeEquals(0, png) ||
                stream.rangeEquals(0, jpeg) ||
                (stream.rangeEquals(0, riff) && stream.rangeEquals(8, webp))
            val payload = if (image) {
                val archive = decodeImage(object : FilterInputStream(stream.inputStream()) {
                    override fun close() = Unit
                })
                // A pixel decoder can finish before the PNG trailer.
                if (hashed != null) {
                    val scratch = ByteArray(8192)
                    while (stream.read(scratch) != -1) Unit
                }
                if (archive.isEmpty() || archive.size > MAX_ARCHIVE) throw IOException("Archivio non valido.")
                // Do not copy the full decoded archive into a second Okio buffer.
                archive.inputStream().source().buffer()
            } else {
                stream
            }
            payload.require(2L)
            val decoded = when (payload.peek().readShort().toInt() and 0xffff) {
                0x1f8b -> payload.limited(MAX_ARCHIVE).gzip()
                0x7b7d, 0x7b22, 0x7b0a -> throw IOException(jsonError())
                else -> payload
            }
            val result = decoded.limited(limit).buffer().use { wire ->
                if (expected == null) {
                    wire.readByteArray()
                } else {
                    // Verification knows the exact output length. Read into a single array and
                    // require the Gzip trailer, checking for a short write or any surplus bytes.
                    if (expected.length.toLong() !in 1L..limit) throw IOException("Dimensione del backup non valida.")
                    val target = ByteArray(expected.length)
                    wire.readFully(target)
                    if (!wire.exhausted()) throw IOException("Dati inattesi alla fine del backup.")
                    target
                }
            }
            if (result.isEmpty()) throw IOException("Il backup è vuoto.")
            result
        }
        if (expected != null) {
            val actual = checkNotNull(hashed).hash.toByteArray()
            if (!MessageDigest.isEqual(expected.encoded, actual) ||
                !MessageDigest.isEqual(expected.protobuf, MessageDigest.getInstance("SHA-256").digest(bytes))
            ) {
                throw IOException("La copia salvata non corrisponde al backup originale.")
            }
        }
        return bytes
    }

    private val png = "89504e470d0a1a0a".decodeHex()
    private val jpeg = "ffd8ff".decodeHex()
    private val riff = "52494646".decodeHex()
    private val webp = "57454250".decodeHex()

    private fun Source.limited(max: Long): Source = object : ForwardingSource(this) {
        private var remaining = max

        override fun read(sink: Buffer, byteCount: Long): Long {
            val read = super.read(sink, minOf(byteCount, remaining + 1))
            if (read > remaining) throw IOException("Il backup supera il limite consentito.")
            if (read > 0) remaining -= read
            return read
        }
    }
}
