// Copyright 2026 noire342. SPDX-License-Identifier: Apache-2.0
package it.noire342.beyondcode

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Looper
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.io.OutputStream
import java.security.SecureRandom
import java.util.concurrent.locks.ReentrantLock

/**
 * Single-image, offline archive transport. Calls are blocking and must be made
 * on a worker thread. The caller owns both streams and validates the restored
 * bytes with its own backup parser before making changes to application data.
 */
object BeyondCode {
    const val TREE_OF_LIFE = 10
    private val subjects = intArrayOf(0, 1, 2, 3, 4, 5, 7, 8, 9, 10, 11, 12, 13, 15)
    private val random by lazy { SecureRandom() }
    private val processLock = ReentrantLock(true)
    private var last = TREE_OF_LIFE

    @Synchronized
    fun randomArtwork(): Int {
        var next: Int
        do {
            next = subjects[random.nextInt(subjects.size)]
        } while (next == last)
        last = next
        return next
    }

    fun artworkResource(id: Int): Int = when (id) {
        0 -> R.drawable.beyond_night
        1 -> R.drawable.beyond_scream
        2 -> R.drawable.beyond_portrait
        3 -> R.drawable.beyond_sunflowers
        4 -> R.drawable.beyond_kiss
        5 -> R.drawable.beyond_ermine
        7 -> R.drawable.beyond_bridge
        8 -> R.drawable.beyond_gothic
        9 -> R.drawable.beyond_alps
        10 -> R.drawable.beyond_tree
        11 -> R.drawable.beyond_fruit
        12 -> R.drawable.beyond_milkmaid
        13 -> R.drawable.beyond_room
        15 -> R.drawable.beyond_fuji
        else -> throw IllegalArgumentException("Unknown artwork")
    }

    private fun limit(): Int = minOf(MAX_BYTES.toLong(), Runtime.getRuntime().maxMemory() / 3).toInt()

    private fun <T> serialized(operation: () -> T): T {
        check(Looper.myLooper() != Looper.getMainLooper()) { "Run the codec on a worker thread" }
        try {
            processLock.lockInterruptibly()
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException()
        }
        try {
            return operation()
        } finally {
            processLock.unlock()
        }
    }

    /**
     * Returns true only for the optical profile. Always retain the original PNG.
     * Use nativeOnly for a low-memory digital copy that does not require WebView.
     */
    fun encode(
        context: Context,
        payload: ByteArray,
        artwork: Int,
        output: OutputStream,
        nativeOnly: Boolean = false,
    ): Boolean = serialized {
        val subject = artworkResource(artwork)
        valid(payload.size in 1..limit())
        // Large Gzip archives are already compressed. Keep them byte-for-byte
        // and avoid a second full-size copy or a browser-sized pixel buffer.
        val result = if (!nativeOnly && payload.size <= 12 * MIB) {
            try {
                LocalCodec.process(context, LocalCodec.Operation.PACK, payload, limit(), artwork)
            } catch (cancelled: InterruptedIOException) {
                throw cancelled
            } catch (_: IOException) {
                // Older or disabled WebViews still get a self-contained digital carrier.
                null
            }
        } else {
            null
        }
        if (result?.kind == LocalCodec.ResultKind.PNG) {
            output.write(result.bytes)
            output.flush()
            true
        } else {
            val envelope = if (result != null) Envelope.packed(result.bytes) else Envelope.stored(payload)
            val image = BitmapFactory.decodeResource(
                context.resources,
                subject,
                BitmapFactory.Options().apply { inScaled = false },
            ) ?: throw IOException("Artwork unavailable")
            val painting = try {
                val rgb = IntArray(image.width * image.height)
                image.getPixels(rgb, 0, image.width, 0, 0, image.width, image.height)
                Painting(rgb, image.width, image.height)
            } finally {
                image.recycle()
            }
            DensePng.write(envelope, painting, output)
            false
        }
    }

    fun decode(context: Context, input: InputStream): ByteArray = serialized {
        val source = input.buffered(64 * 1024)
        val head = ByteArray(44)
        source.mark(64)
        java.io.DataInputStream(source).readFully(head)
        source.reset()
        val limit = limit()
        if (DensePng.recognizes(head)) {
            val body = DensePng.read(source, limit)
            Envelope.open(body, limit) { data, length ->
                LocalCodec.process(context, LocalCodec.Operation.EXPAND, data, length).bytes
            }
        } else {
            val media = when {
                head.intAt(0) == 0x89504e47.toInt() -> "image/png"
                head.intAt(0) ushr 8 == 0xffd8ff -> "image/jpeg"
                head.intAt(0) == 0x52494646 && head.intAt(8) == 0x57454250 -> "image/webp"
                else -> throw IOException("Unsupported Beyond Code image")
            }
            // Previous digital PNGs are read as strips by the compatibility
            // reader. Do not send unbounded photo dimensions to a bitmap decoder.
            val digital = media == "image/png" &&
                head[25].toInt() == 2 &&
                head.intAt(37) == 0x49444154 &&
                head[41].toInt() == 120 &&
                head[42].toInt() and 255 in setOf(1, 94, 156) &&
                head[43].toInt() == 0
            val bytes = readBounded(source, minOf(limit, if (digital) 96 * MIB else 40 * MIB))
            if (!digital) {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                valid(options.outWidth in 1..16384 && options.outHeight in 1..16384)
                valid(options.outWidth.toLong() * options.outHeight <= 64_000_000L)
            }
            LocalCodec.process(context, LocalCodec.Operation.READ, bytes, limit, media = media).bytes
        }
    }

    private fun readBounded(input: InputStream, max: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        while (true) {
            if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
            val n = input.read(buf)
            if (n < 0) return output.toByteArray()
            valid(n > 0 && n <= max - output.size())
            output.write(buf, 0, n)
        }
    }
}
