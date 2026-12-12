package eu.kanade.tachiyomi.data.backup.create.creators

import eu.kanade.tachiyomi.data.backup.BackupPayload
import eu.kanade.tachiyomi.data.backup.models.BackupExtension
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import java.io.DataInputStream
import java.io.File
import java.io.IOException

/** An unopened APK and the same metadata that will be restored with its bytes. */
internal data class BackupApkSource(val file: File, val metadata: BackupExtension)

/**
 * Protobuf repeated messages can be appended in one contiguous run. Serialize one APK
 * at a time into the existing backup's field, without collecting all APKs in memory.
 */
@Serializable
private data class ExtensionField(@ProtoNumber(504) val values: List<BackupExtension>)

internal fun List<BackupApkSource>.appendApks(
    parser: ProtoBuf,
    baseLength: Int,
    maxLength: Long = BackupPayload.wireLimit,
    maxHeap: Long = Runtime.getRuntime().maxMemory(),
    emit: (ByteArray) -> Unit,
) {
    if (isEmpty()) return
    val sizes = IntArray(size)
    var length = baseLength.toLong()
    // Reserve room for the archive, the input array and the serializer's nested message buffers.
    forEachIndexed { index, source ->
        val size = source.file.length()
        if (!source.file.isFile || size <= 0L) throw IOException("APK dell’estensione non disponibile.")
        val template = parser.encodeToByteArray(ExtensionField.serializer(), ExtensionField(listOf(source.metadata)))
        // The lengths of both the binary field and its containing message can grow by up to 4 bytes.
        length += template.size + 8L
        if (size > Int.MAX_VALUE ||
            size > maxLength - length ||
            size > maxHeap / 8 ||
            length + 5 * size > maxHeap / 3 * 2
        ) {
            throw IOException("Memoria insufficiente per includere gli APK delle estensioni.")
        }
        length += size
        sizes[index] = size.toInt()
    }
    forEachIndexed { index, source ->
        val apk = ByteArray(sizes[index])
        DataInputStream(source.file.inputStream()).use { input ->
            input.readFully(apk)
            if (input.read() != -1) throw IOException("APK modificato durante il backup.")
        }
        val record = source.metadata.copy(apk = apk)
        emit(parser.encodeToByteArray(ExtensionField.serializer(), ExtensionField(listOf(record))))
    }
}
