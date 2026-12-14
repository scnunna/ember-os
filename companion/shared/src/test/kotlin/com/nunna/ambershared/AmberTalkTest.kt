package com.nunna.ambershared

import org.junit.Assert.*
import org.junit.Test

class AmberTalkTest {
    private val tok = "at_" + "0123456789abcdef".repeat(2)

    @Test fun handoffAcceptsOnlyTheExactShape() {
        val c = AmberTalkPolicy.parseHandoff("ambergateway://amber-talk?base=https%3A%2F%2Ftwp.tail1234.ts.net%3A8772&t=$tok")!!
        assertEquals("https://twp.tail1234.ts.net:8772", c.base)
        assertEquals("https://twp.tail1234.ts.net:8772/talk?t=$tok", c.talkUrl)
        for (bad in listOf(
            "ambergateway://amber-talk?base=https%3A%2F%2Fevil.com&t=$tok",                    // not the tailnet
            "ambergateway://amber-talk?base=http%3A%2F%2Ftwp.tail1234.ts.net&t=$tok",          // not https
            "ambergateway://amber-talk?base=https%3A%2F%2Ftwp.tail1234.ts.net&t=lw_" + "0".repeat(32), // wrong token type
            "ambergateway://amber-talk?base=https%3A%2F%2Ftwp.tail1234.ts.net&t=$tok&x=1",     // extra parameter
            "ambergateway://lifeos-link?base=https%3A%2F%2Ftwp.tail1234.ts.net&t=$tok",        // other link type
            "ambergateway://amber-talk/path?base=https%3A%2F%2Ftwp.tail1234.ts.net&t=$tok",
        )) assertNull(bad, AmberTalkPolicy.parseHandoff(bad))
    }

    @Test fun configTrimsAndValidates() {
        assertNotNull(AmberTalkPolicy.config("https://twp.tail1234.ts.net:8772/", " $tok "))
        assertNull(AmberTalkPolicy.config("https://twp.tail1234.ts.net:8772/talk", tok))
        assertFalse(AmberTalkPolicy.validToken("at_ABC"))
    }

    @Test fun assistantPageAndSameSite() {
        val c = AmberTalkPolicy.config("https://lap.tail1.ts.net:8772", "at_" + "a".repeat(32))!!
        assertEquals("https://lap.tail1.ts.net:8772/assist?t=at_" + "a".repeat(32) + "#listen", c.assistUrl(true))
        assertEquals(false, c.assistUrl(false).contains("#"))
        for (ok in listOf("https://lap.tail1.ts.net:8772/talk", "https://LAP.tail1.ts.net:8772/")) assertEquals(ok, true, AmberTalkPolicy.sameSite(ok, c.base))
        for (bad in listOf("http://lap.tail1.ts.net:8772/", "https://lap.tail1.ts.net/", "https://lap.tail1.ts.net:8410/", "https://lap.tail1.ts.net:8772@evil.example/",
            "https://lap.tail1.ts.net.evil.example:8772/", "https://u@lap.tail1.ts.net:8772/", "javascript:alert(1)", "about:blank", "")) assertEquals(bad, false, AmberTalkPolicy.sameSite(bad, c.base))
    }
}
