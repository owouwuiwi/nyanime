// Modified for Nyanime.
package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

@Serializable
data class BackupExtension(
    @ProtoNumber(1) val pkgName: String,
    @ProtoNumber(2) val apk: ByteArray,
    @ProtoNumber(3) val format: String = "apk",
    @ProtoNumber(4) val importedSigner: String = "",
    @ProtoNumber(5) val importedRepository: String = "",
    @ProtoNumber(6) val rinEnabled: Boolean = true,
    @ProtoNumber(7) val privatelyInstalled: Boolean = false,
    @ProtoNumber(8) val automaticUpdates: Boolean = true,
    @ProtoNumber(9) val storagePublisher: String = "",
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as BackupExtension

        if (pkgName != other.pkgName ||
            format != other.format ||
            importedSigner != other.importedSigner ||
            importedRepository != other.importedRepository ||
            rinEnabled != other.rinEnabled ||
            privatelyInstalled != other.privatelyInstalled ||
            automaticUpdates != other.automaticUpdates ||
            storagePublisher != other.storagePublisher
        ) {
            return false
        }
        if (!apk.contentEquals(other.apk)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = 31 * pkgName.hashCode() + format.hashCode() + importedSigner.hashCode() + importedRepository.hashCode()
        result = 31 * result + apk.contentHashCode()
        result = 31 * result + rinEnabled.hashCode()
        result = 31 * result + privatelyInstalled.hashCode()
        result = 31 * result + automaticUpdates.hashCode()
        result = 31 * result + storagePublisher.hashCode()
        return result
    }
}
