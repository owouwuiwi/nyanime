// Modified for Nyanime.
package eu.kanade.tachiyomi.data.backup

import android.content.Context
import android.net.Uri
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.LegacyBackup
import it.noire342.beyondcode.BeyondCode
import kotlinx.serialization.SerializationException
import kotlinx.serialization.protobuf.ProtoBuf
import okio.ByteString.Companion.toByteString
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.IOException
import java.security.MessageDigest

internal class BackupChangedException : IOException()

class BackupDecoder(
    private val context: Context,
    private val parser: ProtoBuf = Injekt.get(),
) {
    fun decode(uri: Uri): Backup = decode(uri, null)

    internal fun decode(uri: Uri, proof: BackupPayload.Proof?): Backup = parse(read(uri, proof))

    internal class Preview(val backup: Backup, val sha256: String)

    internal fun preview(uri: Uri): Preview {
        val wire = read(uri)
        return Preview(parse(wire), fingerprint(wire))
    }

    /** Verify the exact bytes that will be parsed, without reopening the document after the check. */
    internal fun decodeForRestore(uri: Uri, expectedSha256: String?): Backup {
        val wire = read(uri)
        if (expectedSha256 != null && fingerprint(wire) != expectedSha256) throw BackupChangedException()
        return parse(wire)
    }

    private fun fingerprint(wire: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(wire).toByteString().hex()

    private fun read(uri: Uri, proof: BackupPayload.Proof? = null): ByteArray {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException(context.stringResource(MR.strings.invalid_backup_file_unknown))
        return input.use { stream ->
            BackupPayload.read(
                stream,
                expected = proof,
                jsonError = { context.stringResource(MR.strings.invalid_backup_file_json) },
                decodeImage = { BeyondCode.decode(context, it) },
            )
        }
    }

    private fun parse(backupString: ByteArray): Backup {
        BackupWireGuard(backupString).verify()
        return try {
            if (BackupDetector.isLegacyBackup(backupString)) {
                parser
                    .decodeFromByteArray(LegacyBackup.serializer(), backupString)
                    .toBackup()
            } else {
                parser.decodeFromByteArray(Backup.serializer(), backupString)
            }
                .also { backup ->
                    backup.novelMetadata?.let { metadata ->
                        try {
                            it.lorelore.nyanime.novel.NovelBackup.validate(metadata)
                        } catch (error: IllegalArgumentException) {
                            throw IOException(
                                context.stringResource(MR.strings.invalid_backup_file_unknown),
                                error,
                            )
                        }
                    }
                    if (
                        backup.personalTracking.size > 100_000 ||
                        backup.personalTracking.any { !it.valid() }
                    ) {
                        throw IOException(
                            context.stringResource(MR.strings.invalid_backup_file_unknown),
                        )
                    }
                }
        } catch (_: SerializationException) {
            throw IOException(context.stringResource(MR.strings.invalid_backup_file_unknown))
        }
    }
}
