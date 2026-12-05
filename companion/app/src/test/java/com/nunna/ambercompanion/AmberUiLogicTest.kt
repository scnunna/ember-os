package com.nunna.ambercompanion

import com.nunna.ambercompanion.link.*
import com.nunna.ambercompanion.ui.AmberPalette
import com.nunna.ambercompanion.ui.Contrast
import org.junit.Assert.*
import org.junit.Test
import java.util.TimeZone

class AmberUiLogicTest {
    private fun u(id: String) = AmberLine(id, false, "x", 0)
    private fun a(id: String, err: Boolean = false) = AmberLine(id, true, "y", 0, err)

    @Test fun contrastKnownValues() {
        assertEquals(21.0, Contrast.ratio(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
        assertEquals(1.0, Contrast.ratio(0xFF336699.toInt(), 0xFF336699.toInt()), 0.001)
    }
    @Test fun everyPaletteTextPairReachesAA() {
        AmberPalette.pairs.forEach { (n, fg, bg) -> assertTrue("$n = ${Contrast.ratio(fg, bg)}", Contrast.ratio(fg, bg) >= Contrast.AA_NORMAL) }
    }
    @Test fun oldRecordLabelFailed() {  // dark purple on orange was the reported bug
        assertTrue(Contrast.ratio(0xFF381E72.toInt(), 0xFFE4572E.toInt()) < Contrast.AA_NORMAL)
    }
    @Test fun statuses() {
        assertEquals(LineStatus.WAITING, threadStatuses(listOf(u("1")), false)["1"])
        assertEquals(LineStatus.SENDING, threadStatuses(listOf(u("1")), true)["1"])
        assertEquals(LineStatus.ANSWERED, threadStatuses(listOf(u("1"), a("r")), true)["1"])
        assertEquals(LineStatus.FAILED, threadStatuses(listOf(u("1"), a("e", true)), false)["1"])
        val m = threadStatuses(listOf(u("1"), a("e", true), u("2"), a("r")), false)
        assertEquals(LineStatus.FAILED, m["1"]); assertEquals(LineStatus.ANSWERED, m["2"])
        assertNull(m["r"])
    }
    @Test fun timeLabels() {
        val utc = TimeZone.getTimeZone("UTC")
        val noon = 1_796_472_000_000L  // arbitrary instant
        val t = timeLabel(noon, noon, utc)
        assertTrue(t, Regex("\\d{1,2}:\\d{2} (AM|PM)").matches(t))
        assertTrue(timeLabel(noon, noon + 86_400_000L * 2, utc).contains(","))
        assertTrue(timeLabel(0, 0, utc).startsWith("12:00 AM"))
    }
}
