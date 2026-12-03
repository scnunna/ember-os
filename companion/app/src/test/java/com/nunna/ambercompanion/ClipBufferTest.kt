package com.nunna.ambercompanion

import com.nunna.ambercompanion.link.ClipBuffer
import org.junit.Assert.*
import org.junit.Test

class ClipBufferTest {
    private fun secs(n: Int) = ByteArray(16000 * 2 * n) { 1 }

    @Test fun audioAccumulatesAcrossPauseIntoOneClip() {
        val b = ClipBuffer()
        assertTrue(b.append(secs(2), 16000 * 2 * 2))      // first stretch
        // (pause: the recorder just stops appending)
        assertTrue(b.append(secs(3), 16000 * 2 * 3))      // after resume
        assertEquals(5.0, b.seconds, 0.001)
        assertEquals(5000L, b.elapsedMs)
        assertEquals(80000, b.pcm().size)
        assertEquals(80000, b.floats().size)
    }

    @Test fun holdsMoreThanFiveMinutesAndStopsAtTheCap() {
        val b = ClipBuffer()
        repeat(6 * 60) { assertTrue(b.append(secs(1), 32000)) }          // 6 minutes: fine
        assertFalse(b.isFull)
        repeat(4 * 60) { b.append(secs(1), 32000) }
        assertTrue(b.isFull)
        assertFalse(b.append(secs(1), 32000))                            // beyond 10 minutes is refused
        assertEquals(600.0, b.seconds, 0.001)
        b.clear()
        assertTrue(b.isEmpty)
    }
}
