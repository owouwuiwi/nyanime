package eu.kanade.tachiyomi.data.backup

import java.io.IOException

/**
 * Preflight untrusted Protobuf before building object graphs. An inflated-size bound alone
 * still allows millions of empty messages in a tiny archive. Unknown fields are skipped,
 * so existing and future extensions can coexist with the known Backup and LegacyBackup data.
 */
internal class BackupWireGuard(
    private val bytes: ByteArray,
    private var records: Long = minOf(2_000_000L, Runtime.getRuntime().maxMemory() / 256),
) {
    private var cursor = 0

    fun verify() {
        var known = false
        while (cursor < bytes.size) {
            val top = tag(bytes.size)
            val field = top ushr 3
            val type = top and 7
            if (field == 500 && type == 0) known = true // Aniyomi format marker
            if (type == 2 && (field in 1..4 || field == 101 || field in 103..109 || field in 501..518)) {
                known = true
                countRecord()
                val stop = end(bytes.size)
                // Scan repeated collections in manga, old/new anime, source settings and hidden entries.
                if (field == 1 || field == 3 || field == 501 || field == 105 || field == 507) {
                    while (cursor < stop) {
                        val child = tag(stop)
                        val number = child ushr 3
                        val entry = when (field) {
                            105 -> number == 2
                            507 -> number == 1
                            else -> number == 16 || number == 18 || number == 104
                        }
                        if (entry) countRecord()
                        skip(child and 7, stop)
                    }
                }
                cursor = stop
            } else {
                skip(type, bytes.size)
            }
        }
        if (!known) invalid()
    }

    private fun countRecord() {
        if (--records < 0) throw IOException("Il backup contiene troppi elementi per la memoria disponibile.")
    }

    private fun tag(stop: Int): Int {
        val value = varint(stop)
        if (value !in 8L..0xffff_ffffL) invalid()
        return value.toInt()
    }

    private fun skip(type: Int, stop: Int) {
        when (type) {
            0 -> varint(stop)
            1 -> if (stop - cursor >= 8) cursor += 8 else invalid()
            2 -> cursor = end(stop)
            5 -> if (stop - cursor >= 4) cursor += 4 else invalid()
            else -> invalid()
        }
    }

    private fun end(stop: Int): Int {
        val length = varint(stop)
        if (length < 0 || length > stop - cursor) invalid()
        return cursor + length.toInt()
    }

    private fun varint(stop: Int): Long {
        var value = 0L
        for (shift in 0..63 step 7) {
            if (cursor >= stop) invalid()
            val next = bytes[cursor++].toInt() and 255
            if (shift == 63 && next > 1) invalid()
            value = value or ((next and 127).toLong() shl shift)
            if (next < 128) return value
        }
        invalid()
    }

    private fun invalid(): Nothing = throw IOException("Formato del backup non valido.")
}
