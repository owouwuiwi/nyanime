// Copyright 2026 noire342. SPDX-License-Identifier: Apache-2.0
package it.noire342.beyondcode

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.InterruptedIOException
import java.io.OutputStream
import java.util.zip.Adler32
import java.util.zip.CRC32
import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * Streaming carrier for large archives. One strip of pixels in memory,
 * standard RGB8 or RGB16 PNG on disk. No metadata, sidecar or reference artwork
 * is needed to reconstruct the archive. Local block checksums deliberately
 * allow recovery even if a damaged IDAT has an invalid PNG checksum.
 */
internal object DensePng {
    private const val MAGIC = 0x42435304
    private const val DX = 13
    private const val DY = 5
    private val signature = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)
    private val crcTable = IntArray(256) {
        var c = it
        repeat(8) { c = (c ushr 1) xor if (c and 1 != 0) 0xedb88320.toInt() else 0 }
        c
    }

    private fun crc(b: ByteArray, offset: Int, length: Int, slot: Int = 0): Int {
        var c = slot.inv()
        for (i in offset until offset + length) c = crcTable[(c xor b[i].toInt()) and 255] xor (c ushr 8)
        return c.inv()
    }

    private fun headers(n: Int) = maxOf(3, (n + 232) / 233)

    /** Integer arithmetic here must also work above four million blocks. */
    private fun slot(id: Int, n: Int, copies: Int): Int {
        val x = id.toLong() * copies + n - 1
        val after = ((x + copies) / n).toInt()
        return if (after > (x / n).toInt()) -1 else id - after
    }

    private fun dimensions(k: Int, compact: Boolean): Pair<Int, Int> {
        val target = k + if (k < 1600) (k + 3) / 4 else (k + 11) / 12
        if (compact) {
            // Even a new installation with a few settings gets a recognizable
            // image. Each extra tile is parity, including the corner marks.
            if (target <= 184) return 11 to 17
            val side = sqrt((target + 3) * 216.0)
            val cols = ceil(side / 18).toInt()
            var rows = ceil(side / 12).toInt()
            while (cols * rows - headers(cols * rows) < target) rows++
            return cols to rows
        }
        val centre = sqrt((target + maxOf(3, (target + 231) / 232)) * DY.toDouble() / DX)
        var best = Double.MAX_VALUE
        var result = 1 to 5
        for (x in maxOf(1, (centre * 0.965).toInt())..ceil(centre * 1.04).toInt()) {
            var y = (target + x - 1) / x
            while (x * y - headers(x * y) < target) y++
            val diff = x.toDouble() * DX / (y * DY) - 1.0
            val score = x * y * (1.0 + diff * diff * 0.9)
            if (score < best) {
                best = score
                result = x to y
            }
        }
        return result
    }

    fun write(envelope: Envelope, painting: Painting, output: OutputStream) {
        val code = ErasureCode(envelope.size)
        val compact = code.k <= 383
        val dx = if (compact) 18 else DX
        val dy = if (compact) 12 else DY
        val step = if (compact) 3 else 6
        val (cols, rows) = dimensions(code.k, compact)
        val count = cols * rows
        val copies = headers(count)
        val width = cols * dx
        val height = rows * dy
        val pitch = width * step + 1
        val out = DataOutputStream(output)
        val check = CRC32()
        fun chunk(tag: String, data: ByteArray, length: Int = data.size) {
            val label = tag.toByteArray(Charsets.US_ASCII)
            check.reset()
            check.update(label)
            check.update(data, 0, length)
            out.writeInt(length)
            out.write(label)
            out.write(data, 0, length)
            out.writeInt(check.value.toInt())
        }
        out.write(signature)
        val ihdr = ByteArray(13)
        ihdr.putInt(0, width)
        ihdr.putInt(4, height)
        ihdr[8] = if (compact) 8 else 16
        ihdr[9] = 2
        chunk("IHDR", ihdr)
        val sum = Adler32()
        val block = ByteArray(325)
        val scratch = ByteArray(SYMBOL)
        val raw = ByteArray(pitch * dy)
        val packed = ByteArray(raw.size + ((raw.size + 65534) / 65535) * 5 + 6)
        for (r in 0 until rows) {
            if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
            for (x in 0 until cols) {
                val id = r * cols + x
                val index = slot(id, count, copies)
                if (index < 0) {
                    for (at in 0 until SYMBOL step 32) {
                        block.putInt(at, MAGIC)
                        envelope.id.copyInto(block, at + 4)
                        block.putInt(at + 20, envelope.size)
                        block.putInt(at + 24, count)
                        block.putInt(at + 28, crc(block, at, 28))
                    }
                } else {
                    code.encode(envelope, index, block, scratch)
                }
                block.putInt(SYMBOL, crc(block, 0, SYMBOL, index))
                var hash = VectorPixels.seed(id)
                var last = 0
                var pos = 0
                for (j in 0 until dy) {
                    var at = j * pitch + 1 + x * dx * step
                    for (i in 0 until dx) {
                        val rgb = painting.color(x * dx + i, r * dy + j, width, height)
                        if (compact) {
                            for (shift in 16 downTo 0 step 8) {
                                hash = VectorPixels.mix(hash)
                                val nibble = block[pos / 2].toInt() ushr ((pos and 1) * 4)
                                val value = (nibble xor ((last + 1) * 0x79b9) xor (hash ushr 16)) and 15
                                val colour = (rgb ushr shift) and 255
                                last = ((colour - value + 8) shr 4).coerceIn(0, 15)
                                raw[at++] = ((last shl 4) or value).toByte()
                                pos++
                            }
                        } else {
                            hash = VectorPixels.mix(hash)
                            last = VectorPixels.write(raw, at, rgb, block, pos, hash, last)
                            pos += 5
                            at += 6
                        }
                    }
                }
            }
            sum.update(raw)
            var cursor = 0
            if (r == 0) {
                packed[cursor++] = 0x78
                packed[cursor++] = if (compact) 0x9c.toByte() else 0xda.toByte()
            }
            var start = 0
            while (start < raw.size) {
                val len = minOf(65535, raw.size - start)
                val terminal = r == rows - 1 && start + len == raw.size
                packed[cursor++] = if (terminal) 1 else 0
                packed[cursor++] = len.toByte()
                packed[cursor++] = (len ushr 8).toByte()
                packed[cursor++] = len.inv().toByte()
                packed[cursor++] = (len.inv() ushr 8).toByte()
                raw.copyInto(packed, cursor, start, start + len)
                cursor += len
                start += len
            }
            if (r == rows - 1) {
                packed.putInt(cursor, sum.value.toInt())
                cursor += 4
            }
            chunk("IDAT", packed, cursor)
        }
        chunk("IEND", ByteArray(0))
        out.flush()
    }

    fun recognizes(prefix: ByteArray): Boolean =
        prefix.size >= 44 &&
            signature.indices.all { prefix[it] == signature[it] } &&
            prefix.intAt(12) == 0x49484452 &&
            prefix.intAt(37) == 0x49444154 &&
            prefix[25].toInt() == 2 &&
            prefix[28].toInt() == 0 &&
            prefix[41].toInt() == 120 &&
            prefix[43].toInt() == 0 &&
            when (prefix[42].toInt() and 255) {
                0xda -> prefix[24].toInt() == 16
                0x9c -> prefix[24].toInt() == 16 || prefix[24].toInt() == 8
                else -> false
            }

    // Earlier Static files use 12 or 4 bits per colour component. Decode
    // them strip by strip, including large browser exports, without a WebView
    // copy of the input PNG or the corresponding full-resolution bitmap.
    private fun readLegacy(
        raw: ByteArray,
        pitch: Int,
        id: Int,
        column: Int,
        wide: Boolean,
        data: ByteArray,
    ) {
        val rows = if (wide) 8 else 12
        val channels = if (wide) 27 else 54
        val shift = if (wide) 12 else 4
        val mask = (1 shl shift) - 1
        var hash = VectorPixels.seed(id)
        var previous = 0
        var bit = 0
        data.fill(0)
        repeat(rows) { j ->
            var at = j * pitch + 1 + column * 54
            repeat(channels) {
                var value = raw[at++].toInt() and 255
                if (wide) value = (value shl 8) or (raw[at++].toInt() and 255)
                hash = VectorPixels.mix(hash)
                val residue = (value xor ((previous + 1) * 0x79b9) xor (hash ushr 16)) and mask
                previous = value ushr shift
                val n = bit ushr 3
                val offset = bit and 7
                data[n] = (data[n].toInt() or (residue shl offset)).toByte()
                if (wide) data[n + 1] = (residue ushr (8 - offset)).toByte()
                bit += shift
            }
        }
    }

    fun read(input: InputStream, limit: Int): ByteArray {
        val stream = DataInputStream(input)
        val prefix = ByteArray(44)
        stream.readFully(prefix)
        valid(recognizes(prefix))
        val width = prefix.intAt(16)
        val height = prefix.intAt(20)
        val vector = prefix[42] == 0xda.toByte()
        val wide = prefix[24].toInt() == 16
        val dx = if (vector) {
            DX
        } else if (wide) {
            9
        } else {
            18
        }
        val dy = if (vector) {
            DY
        } else if (wide) {
            8
        } else {
            12
        }
        valid(width in dx..16300 && height in dy..16300 && width % dx == 0 && height % dy == 0)
        val cols = width / dx
        val rows = height / dy
        val count = cols * rows
        val copies = headers(count)
        val pitch = width * (if (wide) 6 else 3) + 1
        val raw = ByteArray(pitch * dy)
        val strip = raw.size + ((raw.size + 65534) / 65535) * 5
        val smallCanvas = !wide && cols == 11 && rows == 17
        valid(rows > 1 && prefix.intAt(33) == strip + 2)
        valid(smallCanvas || count - copies <= 4L * ((limit + EXTRA + 319) / 320) + 16)
        val packed = ByteArray(strip + 18)
        val data = ByteArray(325)
        val pending = ArrayList<Pair<Int, ByteArray>>()
        var reader: ErasureCode.Reader? = null
        for (r in 0 until rows) {
            if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
            val n = strip + 12 + (if (r == 0) 2 else 0) + (if (r == rows - 1) 4 else 0)
            val begin = if (r == 0) 11 else 0
            if (r == 0) prefix.copyInto(packed, 0, 33, 44)
            // A missing tail is recoverable if all the required symbols arrived.
            try {
                stream.readFully(packed, begin, n - begin)
            } catch (_: java.io.EOFException) {
                break
            }
            var pos = if (r == 0) 10 else 8
            var start = 0
            while (start < raw.size) {
                val len = minOf(65535, raw.size - start)
                pos += 5
                packed.copyInto(raw, start, pos, pos + len)
                pos += len
                start += len
            }
            for (x in 0 until cols) {
                val id = r * cols + x
                var hash = VectorPixels.seed(id)
                var last = 0
                var offset = 0
                if (vector) {
                    for (j in 0 until DY) {
                        var at = j * pitch + 1 + x * DX * 6
                        repeat(DX) {
                            hash = VectorPixels.mix(hash)
                            last = VectorPixels.read(raw, at, data, offset, hash, last)
                            offset += 5
                            at += 6
                        }
                    }
                } else {
                    readLegacy(raw, pitch, id, x, wide, data)
                }
                val index = slot(id, count, copies)
                if (index < 0) {
                    if (reader != null) continue
                    for (i in 0 until SYMBOL step 32) {
                        if (data.intAt(i) != MAGIC ||
                            data.intAt(i + 24) != count ||
                            data.intAt(i + 28) != crc(data, i, 28)
                        ) {
                            continue
                        }
                        val size = data.intAt(i + 20)
                        if (size !in 40..(limit + EXTRA)) continue
                        val code = ErasureCode(size)
                        if (count - copies < code.k || !smallCanvas && count - copies > 4 * code.k + 16) continue
                        reader = ErasureCode.Reader(code, data.copyOfRange(i + 4, i + 20))
                        for ((slot, bytes) in pending) reader.accept(slot, bytes)
                        pending.clear()
                        break
                    }
                } else if (data.intAt(SYMBOL) == crc(data, 0, SYMBOL, index)) {
                    if (reader != null) {
                        reader.accept(index, data)
                    } else if (pending.size < 4096) {
                        pending.add(index to data.copyOf(SYMBOL))
                    }
                }
            }
        }
        return reader?.recover() ?: throw java.io.IOException("Missing Beyond Code header")
    }
}
