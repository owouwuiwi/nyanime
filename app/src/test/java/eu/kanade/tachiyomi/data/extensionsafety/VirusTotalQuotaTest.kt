package eu.kanade.tachiyomi.data.extensionsafety

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.security.GeneralSecurityException
import javax.crypto.KeyGenerator

internal class VirusTotalMemory : VirusTotalStorage {
    private var blob: ByteArray? = null

    override fun read(): ByteArray? = blob?.copyOf()

    override fun write(bytes: ByteArray) {
        blob = bytes.copyOf()
    }

    override fun delete() {
        blob = null
    }
}

class VirusTotalQuotaTest {
    private val disk = VirusTotalMemory()
    private val midnight = 86_400_000L * 20_000
    private var now = midnight
    private val quota = VirusTotalQuota(disk) { now }

    @Test
    fun keyEnvelopeRoundTripsOnlyWithTheCorrectDeviceKey() {
        val generator = KeyGenerator.getInstance("AES").apply { init(256) }
        val device = generator.generateKey()
        val synthetic = "a".repeat(64)
        val first = VirusTotalEnvelope.seal(synthetic, device)
        val second = VirusTotalEnvelope.seal(synthetic, device)
        assertFalse(first.contentEquals(second))
        assertFalse(first.decodeToString().contains(synthetic))
        assertEquals(synthetic, VirusTotalEnvelope.open(first, device))
        assertThrows(GeneralSecurityException::class.java) {
            VirusTotalEnvelope.open(first, generator.generateKey())
        }
        first[first.lastIndex] = (first.last().toInt() xor 1).toByte()
        assertThrows(GeneralSecurityException::class.java) { VirusTotalEnvelope.open(first, device) }
        assertThrows(IllegalArgumentException::class.java) { VirusTotalEnvelope.open(ByteArray(0), device) }
    }

    @Test
    fun fourRequestsPerRollingMinuteEvenAcrossRestartsAndMidnight() {
        now -= 1_000L
        repeat(4) { assertNull(quota.reserve()) }
        assertEquals(VirusTotalResult.Quota(60), quota.reserve())
        now += 1_000L
        val reopened = VirusTotalQuota(disk) { now }
        assertEquals(VirusTotalResult.Quota(59), reopened.reserve())
        now += 58_999L
        assertEquals(VirusTotalResult.Quota(1), reopened.reserve())
        now += 1L
        assertNull(reopened.reserve())
    }

    @Test
    fun dailyAllowanceResetsAtMidnightUtc() {
        repeat(125) {
            repeat(4) { assertNull(quota.reserve()) }
            now += 60_000L
        }
        val reopened = VirusTotalQuota(disk) { now }
        assertEquals(VirusTotalResult.Quota(86_400L - 125L * 60L), reopened.reserve())
        now = midnight + 86_400_000L
        assertNull(reopened.reserve())
    }

    @Test
    fun serverCooldownCannotBeShortenedByConcurrentResponses() {
        assertNull(quota.reserve())
        quota.throttle(120L)
        quota.throttle(10L)
        now += 60_000L
        assertEquals(VirusTotalResult.Quota(60L), VirusTotalQuota(disk) { now }.reserve())
        now += 60_000L
        assertNull(quota.reserve())
    }
}
