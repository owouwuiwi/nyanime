package eu.kanade.tachiyomi.ui.player

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DecoderVideoFiltersTest {
    @Test
    fun `CPU video filters only receive frames the decoder can copy to memory`() {
        assertEquals(Decoder.AutoCopy, Decoder.Auto.withVideoFilters(true))
        assertEquals(Decoder.AutoCopy, Decoder.AutoCopy.withVideoFilters(true))
        assertEquals(Decoder.HW, Decoder.HWPlus.withVideoFilters(true))
        assertEquals(Decoder.HW, Decoder.HW.withVideoFilters(true))
        assertEquals(Decoder.SW, Decoder.SW.withVideoFilters(true))
    }

    @Test
    fun `all decoder choices are preserved without a CPU filter`() {
        Decoder.entries.forEach { assertEquals(it, it.withVideoFilters(false)) }
    }
}
