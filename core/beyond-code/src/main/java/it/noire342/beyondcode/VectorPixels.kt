// Copyright 2026 noire342. SPDX-License-Identifier: Apache-2.0
package it.noire342.beyondcode

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** The high bits of successive rendered pixels take part in decoding the next pixel. */
internal class Painting(private val rgb: IntArray, private val width: Int, private val height: Int) {
    init {
        valid(width > 0 && height > 0 && rgb.size.toLong() == width.toLong() * height)
    }

    fun color(x: Int, y: Int, w: Int, h: Int): Int {
        val a = min(x, w - 1 - x)
        val b = min(y, h - 1 - y)
        val s = min(w, h)
        val radius = 0.045084971874737
        if (a < radius * 1.35 * s && b < radius * 1.35 * s) {
            val d = max(abs((a + 0.5) / s - radius * 0.72), abs((b + 0.5) / s - radius * 0.72)) / radius
            if (d < 0.58) {
                return when {
                    d < 0.162 -> 0x171329
                    d < 0.303 -> if (x * 2 < w && y * 2 < h) 0xffcb62 else 0xffe6a3
                    d < 0.51 -> 0x18162b
                    else -> 0xc38d3a
                }
            }
        }
        val ax = (2 * x + 1) * width / (2 * w)
        val ay = (2 * y + 1) * height / (2 * h)
        return rgb[ay * width + ax] and 0xffffff
    }
}

/**
 * In RGB16 each low 13-bit residue carries data. One extra bit selects a
 * parity class of high triplets. Use the closest colour in that class.
 * The state is local to one tile, so damage can't propagate to adjacent tiles.
 */
internal object VectorPixels {
    private const val MASK = 8191
    private const val RANGE = 8192

    private fun nearest(delta: Int) = ((delta + 4096) shr 13).coerceIn(0, 7)
    private fun direction(level: Int, error: Int) = if (level == 0 || (level < 7 && error >= 0)) 1 else -1
    private fun key(last: Int, hash: Int) = ((last + 1) * 0x79b9) xor (hash ushr 16)
    private fun ByteArray.u(i: Int) = get(i).toInt() and 255

    fun seed(index: Int): Int {
        val x = (index + 1) * 0x9e3779b9.toInt()
        return x xor (x ushr 16)
    }

    fun mix(hash: Int) = hash * 1664525 + 1013904223

    fun write(
        buf: ByteArray,
        at: Int,
        rgb: Int,
        data: ByteArray,
        pos: Int,
        hash: Int,
        previous: Int,
    ): Int {
        val a = data.u(pos)
        val b = data.u(pos + 1)
        val c = data.u(pos + 2)
        val d = data.u(pos + 3)
        val e = data.u(pos + 4)
        val key = key(previous, hash)
        val u = ((a or (b shl 8)) xor key) and MASK
        val v = (((b ushr 5) or (c shl 3) or (d shl 11)) xor (hash ushr 3) xor key) and MASK
        val w = (((d ushr 2) or (e shl 6)) xor hash xor key) and MASK
        val r = (rgb ushr 16) * 257 - u
        val g = ((rgb ushr 8) and 255) * 257 - v
        val t = (rgb and 255) * 257 - w
        var x = nearest(r)
        var y = nearest(g)
        var z = nearest(t)
        if (((x xor y xor z xor (e ushr 7) xor (key ushr 13)) and 1) != 0) {
            val dr = r - x * RANGE
            val dg = g - y * RANGE
            val db = t - z * RANGE
            val sr = direction(x, dr)
            val sg = direction(y, dg)
            val sb = direction(z, db)
            val er = 4 * (4096 - dr * sr)
            val eg = 6 * (4096 - dg * sg)
            val eb = 3 * (4096 - db * sb)
            when {
                eg < er && eg < eb -> y += sg
                er < eb -> x += sr
                else -> z += sb
            }
        }
        buf[at] = ((x shl 5) or (u ushr 8)).toByte()
        buf[at + 1] = u.toByte()
        buf[at + 2] = ((y shl 5) or (v ushr 8)).toByte()
        buf[at + 3] = v.toByte()
        buf[at + 4] = ((z shl 5) or (w ushr 8)).toByte()
        buf[at + 5] = w.toByte()
        return (x shl 6) or (y shl 3) or z
    }

    fun read(buf: ByteArray, at: Int, data: ByteArray, pos: Int, hash: Int, previous: Int): Int {
        val r = (buf.u(at) shl 8) or buf.u(at + 1)
        val g = (buf.u(at + 2) shl 8) or buf.u(at + 3)
        val b = (buf.u(at + 4) shl 8) or buf.u(at + 5)
        val key = key(previous, hash)
        val u = (r xor key) and MASK
        val v = (g xor (hash ushr 3) xor key) and MASK
        val w = (b xor hash xor key) and MASK
        data[pos] = u.toByte()
        data[pos + 1] = ((u ushr 8) or (v shl 5)).toByte()
        data[pos + 2] = (v ushr 3).toByte()
        data[pos + 3] = ((v ushr 11) or (w shl 2)).toByte()
        data[pos + 4] = ((w ushr 6) or ((((r xor g xor b xor key) ushr 13) and 1) shl 7)).toByte()
        return ((r ushr 13) shl 6) or ((g ushr 13) shl 3) or (b ushr 13)
    }
}
