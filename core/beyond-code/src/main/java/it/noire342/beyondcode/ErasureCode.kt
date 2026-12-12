// Copyright 2026 noire342. SPDX-License-Identifier: Apache-2.0
package it.noire342.beyondcode

import java.io.InterruptedIOException

/** Cauchy rows over GF(2^8), interleaved by group to distribute burst losses. */
internal class ErasureCode(val size: Int) {
    val k = (size + SYMBOL - 1) / SYMBOL
    val groups = (k + 47) / 48

    private fun width(g: Int) = (k - g + groups - 1) / groups

    fun encode(source: Envelope, slot: Int, data: ByteArray, scratch: ByteArray) {
        if (slot < k) {
            source.block(slot, data)
            return
        }
        val g = slot % groups
        val n = width(g)
        val x = 64 + slot / groups - n
        valid(x in 64..255)
        data.fill(0, 0, SYMBOL)
        for (i in 0 until n) {
            source.block(g + i * groups, scratch)
            add(data, 0, scratch, 0, inverse[x xor i], SYMBOL)
        }
    }

    /** Valid, systematic symbols go straight into the result. Retain only needed parity. */
    class Reader(private val code: ErasureCode, private val id: ByteArray) {
        private val body = ByteArray(code.size)
        private val seen = BooleanArray(code.k)
        private val missing = IntArray(code.groups) { code.width(it) }
        private val parity = HashMap<Int, MutableList<Pair<Int, ByteArray>>>()

        fun accept(slot: Int, data: ByteArray) {
            val g = slot % code.groups
            if (slot < code.k) {
                val at = slot * SYMBOL
                if (!seen[slot]) {
                    seen[slot] = true
                    missing[g]--
                    data.copyInto(body, at, 0, minOf(body.size - at, SYMBOL))
                }
            } else if (missing[g] > 0) {
                val list = parity.getOrPut(g) { ArrayList() }
                val x = 64 + slot / code.groups - code.width(g)
                if (list.size < missing[g] && x in 64..255) list.add(x to data.copyOf(SYMBOL))
            }
        }

        fun recover(): ByteArray {
            for (g in missing.indices) {
                if (missing[g] == 0) continue
                if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
                val unknown = (0 until code.width(g)).filter { !seen[g + it * code.groups] }
                val rows = parity.remove(g).orEmpty()
                val n = unknown.size
                valid(n == missing[g] && n <= rows.size)
                val matrix = Array(n) { row ->
                    val (x, part) = rows[row]
                    val line = ByteArray(n + SYMBOL)
                    part.copyInto(line, n)
                    for (i in unknown.indices) line[i] = inverse[x xor unknown[i]].toByte()
                    for (i in 0 until code.width(g)) {
                        val index = g + i * code.groups
                        if (!seen[index]) continue
                        val at = index * SYMBOL
                        add(line, n, body, at, inverse[x xor i], minOf(body.size - at, SYMBOL))
                    }
                    line
                }
                eliminate(matrix)
                for (j in unknown.indices) {
                    val at = (g + unknown[j] * code.groups) * SYMBOL
                    matrix[j].copyInto(body, at, n, n + minOf(SYMBOL, body.size - at))
                }
            }
            valid(sha256(body).copyOf(16).contentEquals(id))
            return body
        }
    }

    companion object {
        private val inverse = IntArray(256)
        private val table = Array(256) { ByteArray(256) }

        init {
            val exp = IntArray(510)
            val log = IntArray(256)
            var x = 1
            for (i in 0..254) {
                exp[i] = x
                exp[i + 255] = x
                log[x] = i
                x = x shl 1
                if (x >= 256) x = x xor 0x11d
            }
            for (i in 1..255) {
                inverse[i] = exp[255 - log[i]]
                for (j in 1..255) table[i][j] = exp[log[i] + log[j]].toByte()
            }
        }

        private fun add(
            dst: ByteArray,
            offset: Int,
            src: ByteArray,
            start: Int,
            factor: Int,
            length: Int,
        ) {
            val t = table[factor]
            for (i in 0 until length) {
                dst[i + offset] = (dst[i + offset].toInt() xor t[src[start + i].toInt() and 255].toInt()).toByte()
            }
        }

        private fun eliminate(a: Array<ByteArray>) {
            for (i in a.indices) {
                val pivot = (i until a.size).firstOrNull { a[it][i].toInt() != 0 }
                valid(pivot != null)
                val top = a[pivot!!]
                a[pivot] = a[i]
                a[i] = top
                val t = table[inverse[top[i].toInt() and 255]]
                for (j in i until top.size) top[j] = t[top[j].toInt() and 255]
                for (r in a.indices) {
                    if (r == i) continue
                    val factor = a[r][i].toInt() and 255
                    if (factor != 0) add(a[r], i, top, i, factor, top.size - i)
                }
            }
        }
    }
}
