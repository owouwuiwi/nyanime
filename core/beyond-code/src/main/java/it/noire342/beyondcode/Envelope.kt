// Copyright 2026 noire342. SPDX-License-Identifier: Apache-2.0
package it.noire342.beyondcode

import org.brotli.dec.BrotliInputStream
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream

internal const val MIB = 1024 * 1024
internal const val MAX_BYTES = 500 * MIB
internal const val EXTRA = 39 + 1024
internal const val SYMBOL = 320

internal fun valid(condition: Boolean) {
    if (!condition) throw IOException("Incomplete or corrupt Beyond Code")
}

internal fun sha256(bytes: ByteArray, offset: Int = 0, count: Int = bytes.size - offset): ByteArray =
    MessageDigest.getInstance("SHA-256").run {
        update(bytes, offset, count)
        digest()
    }

internal fun ByteArray.intAt(at: Int): Int =
    (this[at].toInt() shl 24) or ((this[at + 1].toInt() and 255) shl 16) or
        ((this[at + 2].toInt() and 255) shl 8) or (this[at + 3].toInt() and 255)

internal fun ByteArray.putInt(at: Int, value: Int) {
    this[at] = (value ushr 24).toByte()
    this[at + 1] = (value ushr 16).toByte()
    this[at + 2] = (value ushr 8).toByte()
    this[at + 3] = value.toByte()
}

/** Keep the archive and its small header separate for already compressed, large inputs. */
internal class Envelope private constructor(
    private val prefix: ByteArray,
    private val payload: ByteArray,
) {
    val size = prefix.size + payload.size
    val id: ByteArray = MessageDigest.getInstance("SHA-256").run {
        update(prefix)
        update(payload)
        digest().copyOf(16)
    }

    fun block(slot: Int, dest: ByteArray) {
        val start = slot * SYMBOL
        val copy = (prefix.size - start).coerceIn(0, SYMBOL)
        if (copy > 0) prefix.copyInto(dest, 0, start, start + copy)
        val at = (start - prefix.size).coerceAtLeast(0)
        val len = minOf(payload.size - at, SYMBOL - copy)
        if (len > 0) payload.copyInto(dest, copy, at, at + len)
        if (copy + len < SYMBOL) dest.fill(0, copy + len, SYMBOL)
    }

    companion object {
        fun stored(payload: ByteArray): Envelope {
            val name = "Nyanime.nyabk".toByteArray()
            val header = ByteBuffer.allocate(39 + name.size)
                .put(0)
                .putShort(name.size.toShort())
                .putInt(payload.size)
                .put(sha256(payload))
                .put(name)
                .array()
            return Envelope(header, payload)
        }

        fun packed(body: ByteArray) = Envelope(ByteArray(0), body)

        /** Decode block archives without creating a second copy in a browser process. */
        private fun unpack(body: ByteArray, offset: Int, length: Int): ByteArray {
            val mode = body[0].toInt()
            val output = ByteArray(length)
            var pos = 0
            var next = offset
            while (pos < length) {
                if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
                val count = if (mode == 5) minOf(8 * MIB, length - pos) else length
                val kind: Int
                val size: Int
                if (mode == 5) {
                    valid(next <= body.size - 5)
                    kind = body[next].toInt()
                    size = body.intAt(next + 1)
                    next += 5
                    valid(kind == 0 || kind == 2 || kind == 4)
                    valid(size in 1..minOf(count, body.size - next))
                } else {
                    kind = mode
                    size = body.size - next
                    if (mode == 2) valid(length <= 24 * MIB)
                }
                if (kind == 0) {
                    valid(count == size)
                    body.copyInto(output, pos, next, next + size)
                } else {
                    val input = ByteArrayInputStream(body, next, size)
                    val inflater = if (kind == 4) Inflater(true) else null
                    try {
                        val decoder = when (kind) {
                            1 -> GZIPInputStream(input)
                            2 -> BrotliInputStream(input)
                            else -> InflaterInputStream(input, checkNotNull(inflater))
                        }
                        DataInputStream(decoder).use {
                            it.readFully(output, pos, count)
                            valid(it.read() == -1)
                        }
                    } catch (e: RuntimeException) {
                        throw IOException("Invalid compression stream", e)
                    } finally {
                        inflater?.end()
                    }
                }
                next += size
                pos += count
            }
            valid(next == body.size)
            return output
        }

        /** Files are returned as data only. Embedded filenames are never interpreted as paths. */
        fun open(
            body: ByteArray,
            limit: Int,
            expand: (ByteArray, Int) -> ByteArray,
        ): ByteArray {
            valid(body.size >= 40)
            val length = body.intAt(3)
            val offset = 39 + ((body[1].toInt() and 255) shl 8) + (body[2].toInt() and 255)
            valid(body[0].toInt() in 0..8 && length in 1..limit && offset in 40..minOf(body.size, EXTRA))
            val output = when (body[0].toInt()) {
                0 -> {
                    valid(body.size - offset == length)
                    body.copyOfRange(offset, body.size)
                }
                1, 2, 4, 5 -> unpack(body, offset, length)
                else -> expand(body, length)
            }
            valid(output.size == length && MessageDigest.isEqual(sha256(output), body.copyOfRange(7, 39)))
            return output
        }
    }
}
