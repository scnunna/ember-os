package com.nunna.embercompanion

import com.nunna.embercompanion.protocol.LangPick
import com.nunna.embercompanion.protocol.LangPick.Piece
import org.junit.Assert.assertEquals
import org.junit.Test

class LangPickTest {
    @Test fun confidenceMarkerIsReadAndStripped() {
        assertEquals(83 to "యుఎస్ అధ్యక్షుడు", LangPick.splitConfidence("<c83> యుఎస్ అధ్యక్షుడు"))
        assertEquals(7 to "", LangPick.splitConfidence(" <c7>"))
        assertEquals(null to "plain text", LangPick.splitConfidence("plain text "))
    }

    @Test fun modelKeys() {
        assertEquals("eu", LangPick.modelKey("fr")); assertEquals("eu", LangPick.modelKey("en")); assertEquals("te", LangPick.modelKey("te"))
    }

    @Test fun mostConfidentIndianLanguageWins() {
        val p = listOf(Piece(9000, mapOf("te" to 92, "hi" to 73)), Piece(9000, mapOf("te" to 79, "hi" to 93)))
        assertEquals(listOf("te", "hi"), LangPick.pick(p, euAllowed = true))
    }

    @Test fun lowIndianScoresMeanEnglishFrenchSpanish() {
        val p = listOf(Piece(9000, mapOf("te" to 65, "hi" to 63)))
        assertEquals(listOf("eu"), LangPick.pick(p, euAllowed = true))
        assertEquals(listOf("te"), LangPick.pick(p, euAllowed = false)) // no eu model chosen: best Indian guess
    }

    @Test fun shortUnclearPieceKeepsThePreviousLanguage() {
        val p = listOf(Piece(9000, mapOf("te" to 92, "hi" to 70)), Piece(3000, mapOf("te" to 85, "hi" to 87)), Piece(3000, mapOf("te" to 70, "hi" to 95)))
        assertEquals(listOf("te", "te", "hi"), LangPick.pick(p, euAllowed = false))
    }

    @Test fun shortFirstPieceFollowsTheNext() {
        val p = listOf(Piece(2000, mapOf("te" to 84, "hi" to 82)), Piece(9000, mapOf("te" to 70, "hi" to 94)))
        assertEquals(listOf("hi", "hi"), LangPick.pick(p, euAllowed = false))
    }

    @Test fun noIndianLanguagesChosenUsesEu() {
        assertEquals(listOf("eu", "eu"), LangPick.pick(listOf(Piece(9000, emptyMap()), Piece(1000, emptyMap())), euAllowed = true))
    }
}
