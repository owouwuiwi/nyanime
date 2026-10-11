// Copyright 2026 noire342. SPDX-License-Identifier: Apache-2.0
package it.noire342.beyondcode

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.IOException
import java.util.Random
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

class CarrierTest {
    private val painting = Painting(intArrayOf(0x000000, 0x7f9080, 0xffffff, 0x3421af), 2, 2)

    private fun sample(size: Int) = ByteArray(size).also(Random(342)::nextBytes)

    private fun encode(archive: ByteArray, art: Painting = painting) = ByteArrayOutputStream().run {
        DensePng.write(Envelope.stored(archive), art, this)
        toByteArray()
    }

    private fun read(png: ByteArray, cap: Int = MAX_BYTES): ByteArray =
        DensePng.read(png.inputStream(), cap)

    private fun decode(png: ByteArray): ByteArray = Envelope.open(read(png), MAX_BYTES) { _, _ ->
        error("Unexpected expansion")
    }

    @Test
    fun roundTripsBoundariesAndIncompleteGroups() {
        for (size in listOf(1, 268, 269, 319, 320, 321, 15307, 15308, 15309, 511948, 512000, 1048577)) {
            val archive = sample(size)
            val png = encode(archive)
            assertTrue(DensePng.recognizes(png.copyOf(44)))
            assertArrayEquals(archive, decode(png), "Failed for $size bytes")
        }
    }

    @Test
    fun paintingChangesPixelsWithoutBecomingADecodingDependency() {
        val original = sample(17285)
        val a = encode(original)
        val b = encode(original, Painting(intArrayOf(0xddaaff), 1, 1))
        assertFalse(a.contentEquals(b))
        assertTrue(b.intAt(16) >= 198 && b.intAt(20) >= 204)
        verifyPng(b, 8)
        verifyPng(encode(sample(150000)), 16)
        assertArrayEquals(original, decode(a))
        assertArrayEquals(original, decode(b))
    }

    // Independent validation of PNG framing and zlib data without desktop AWT.
    private fun verifyPng(bytes: ByteArray, depth: Int) {
        assertEquals(depth, bytes[24].toInt())
        assertEquals(2, bytes[25].toInt())
        val image = ByteArrayOutputStream()
        var cursor = 8
        while (cursor < bytes.size) {
            val n = bytes.intAt(cursor)
            val crc = CRC32().apply { update(bytes, cursor + 4, n + 4) }
            assertEquals(crc.value.toInt(), bytes.intAt(cursor + 8 + n))
            if (bytes.intAt(cursor + 4) == 0x49444154) {
                image.write(bytes, cursor + 8, n)
            }
            cursor += 12 + n
        }
        assertEquals(bytes.size, cursor)
        assertEquals(0x49454e44, bytes.intAt(cursor - 8))
        val pixels = InflaterInputStream(image.toByteArray().inputStream()).use { it.readBytes() }
        val pitch = 1 + bytes.intAt(16) * 3 * depth / 8
        assertEquals(pitch * bytes.intAt(20), pixels.size)
        assertTrue((pixels.indices step pitch).all { pixels[it].toInt() == 0 })
    }

    @Test
    fun repairsContiguousLossAndReplicatedHeaderLoss() {
        val original = sample(706238)
        val png = encode(original)
        // Keep the 44-byte PNG descriptor, destroy the first fragment and
        // part of its neighbours. Header copies are distributed across rows.
        png.fill(0, 48, 900)
        png.fill(0, png.size / 2, png.size * 53 / 100)
        assertArrayEquals(original, decode(png))
    }

    @Test
    fun neverReturnsAnUnverifiedPartialArchive() {
        val png = encode(sample(185346))
        assertThrows(IOException::class.java) { read(png.copyOf(png.size / 4)) }
        assertThrows(IOException::class.java) { read(png, 100) }
        png.putInt(16, 0x7fffffff)
        assertThrows(IOException::class.java) { read(png) }
        assertFalse(DensePng.recognizes(ByteArray(44)))
        assertFalse(DensePng.recognizes(png.copyOf(43)))
    }

    @Test
    fun rejectsWrongDigestLengthsAndExpansionResults() {
        val bytes = read(encode(sample(1150)))
        val damaged = bytes.clone().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() }
        assertThrows(IOException::class.java) { Envelope.open(damaged, MAX_BYTES) { _, _ -> error("Invalid mode") } }
        assertThrows(IOException::class.java) { Envelope.open(bytes, 1149) { _, _ -> error("Over limit") } }
        val invalid = bytes.clone().apply { this[0] = 7 }
        assertThrows(IOException::class.java) { Envelope.open(invalid, MAX_BYTES) { _, n -> ByteArray(n) } }
        invalid[0] = 99
        assertThrows(IOException::class.java) { Envelope.open(invalid, MAX_BYTES) { _, _ -> error("Invalid mode") } }
    }

    @Test
    fun nativeBlockDecoderHandlesRawAndDeflatedSectionsAndRejectsJunk() {
        val source = sample(8 * MIB + 123)
        // Keep the first part verbatim. Compress only the repeated tail.
        source.fill(7, 8 * MIB, source.size)
        val encoder = Deflater(6, true)
        val payload = try {
            ByteArrayOutputStream().run {
                DeflaterOutputStream(this, encoder).use { it.write(source, 8 * MIB, 123) }
                toByteArray()
            }
        } finally {
            encoder.end()
        }
        fun block(tail: ByteArray) = ByteArrayOutputStream().run {
            DataOutputStream(this).use {
                it.writeByte(5)
                it.writeShort(1)
                it.writeInt(source.size)
                it.write(sha256(source))
                it.writeByte(65)
                it.writeByte(0)
                it.writeInt(8 * MIB)
                it.write(source, 0, 8 * MIB)
                it.writeByte(4)
                it.writeInt(tail.size)
                it.write(tail)
            }
            toByteArray()
        }
        fun open(bytes: ByteArray) = Envelope.open(bytes, MAX_BYTES) { _, _ -> error("Browser not needed") }
        assertArrayEquals(source, open(block(payload)))
        assertThrows(IOException::class.java) { open(block(byteArrayOf(3, 0))) }
        assertThrows(IOException::class.java) { open(block(payload) + byteArrayOf(0)) }
    }

    @Test
    fun pixelStateRoundTripsOnSaturatedAndNeutralColours() {
        val bytes = sample(50000)
        val recovered = ByteArray(bytes.size)
        val pixel = ByteArray(6)
        var hash = VectorPixels.seed(23)
        var last = 0
        for (i in bytes.indices step 5) {
            hash = VectorPixels.mix(hash)
            val colour = when (i % 3) {
                0 -> 0xffffff
                1 -> 0
                else -> hash and 0xffffff
            }
            val state = VectorPixels.write(pixel, 0, colour, bytes, i, hash, last)
            last = VectorPixels.read(pixel, 0, recovered, i, hash, last)
            assertEquals(state, last)
        }
        assertArrayEquals(bytes, recovered)
    }
}
