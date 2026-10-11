package eu.kanade.tachiyomi.data.extensionsafety

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.DataInputStream
import java.io.File
import java.io.FileNotFoundException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal interface VirusTotalStorage {
    fun read(): ByteArray?
    fun write(bytes: ByteArray)
    fun delete()
}

/** Private files are never part of shared preferences, Android backups or exported libraries. */
internal class VirusTotalFile(context: Context, name: String) : VirusTotalStorage {
    private val file by lazy { AtomicFile(File(context.noBackupFilesDir, name)) }

    override fun read(): ByteArray? {
        val stream = try {
            file.openRead()
        } catch (missing: FileNotFoundException) {
            if (file.baseFile.exists()) throw missing
            return null
        }
        return stream.use {
            val length = it.channel.size()
            check(length in 1L..512L)
            val bytes = ByteArray(length.toInt())
            DataInputStream(it).readFully(bytes)
            check(it.read() == -1)
            bytes
        }
    }

    override fun write(bytes: ByteArray) {
        val stream = file.startWrite()
        try {
            stream.write(bytes)
            file.finishWrite(stream)
        } catch (failure: Throwable) {
            file.failWrite(stream)
            throw failure
        }
        // Some Android implementations only log a failed atomic rename.
        check(read()?.contentEquals(bytes) == true)
    }

    override fun delete() {
        file.delete()
        check(!file.baseFile.exists())
        check(!File(file.baseFile.path + ".bak").exists())
        check(!File(file.baseFile.path + ".new").exists())
    }
}

internal interface VirusTotalCredentials {
    fun read(): String?
    fun save(apiKey: String)
    fun clear()
}

internal class VirusTotalKeyStore(private val file: VirusTotalStorage) : VirusTotalCredentials {
    override fun read(): String? {
        val bytes = file.read() ?: return null
        return VirusTotalEnvelope.open(bytes, checkNotNull(currentKey()))
    }

    override fun save(apiKey: String) {
        require(VirusTotalReports.hex.matches(apiKey))
        val key = currentKey() ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(256)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build(),
            )
        }.generateKey()
        file.write(VirusTotalEnvelope.seal(apiKey, key))
        check(read() == apiKey)
    }

    override fun clear() {
        try {
            file.delete()
        } finally {
            val keys = keyStore()
            if (keys.containsAlias(ALIAS)) keys.deleteEntry(ALIAS)
            check(!keys.containsAlias(ALIAS))
        }
    }

    private fun currentKey(): SecretKey? = keyStore().getKey(ALIAS, null) as? SecretKey

    private fun keyStore() = KeyStore.getInstance(PROVIDER).apply { load(null) }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "nyanime.virustotal.personal.v1"
    }
}

internal object VirusTotalEnvelope {
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private val context = "nyanime.virustotal.personal.v1".encodeToByteArray()

    fun seal(apiKey: String, key: SecretKey): ByteArray {
        require(VirusTotalReports.hex.matches(apiKey))
        val cipher = Cipher.getInstance(TRANSFORMATION)
        // AndroidKeyStore must generate an independent, random IV for each write.
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(context)
        val plain = apiKey.encodeToByteArray()
        return try {
            check(cipher.iv.size == IV_BYTES)
            cipher.iv + cipher.doFinal(plain)
        } finally {
            plain.fill(0)
        }
    }

    fun open(bytes: ByteArray, key: SecretKey): String {
        require(bytes.size == IV_BYTES + 64 + TAG_BITS / 8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
        cipher.updateAAD(context)
        val plain = cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES)
        return try {
            plain.decodeToString().also { check(VirusTotalReports.hex.matches(it)) }
        } finally {
            plain.fill(0)
        }
    }
}
