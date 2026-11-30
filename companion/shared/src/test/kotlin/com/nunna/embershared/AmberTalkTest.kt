package com.nunna.embershared

import org.junit.Assert.*
import org.junit.Test

class AmberTalkTest {
    private val tok = "at_" + "0123456789abcdef".repeat(2)

    @Test fun handoffAcceptsOnlyTheExactShape() {
        val c = AmberTalkPolicy.parseHandoff("embergateway://amber-talk?base=https%3A%2F%2Ftwp.tail1234.ts.net%3A8772&t=$tok")!!
        assertEquals("https://twp.tail1234.ts.net:8772", c.base)
        assertEquals("https://twp.tail1234.ts.net:8772/talk?t=$tok", c.talkUrl)
        for (bad in listOf(
            "embergateway://amber-talk?base=https%3A%2F%2Fevil.com&t=$tok",                    // not the tailnet
            "embergateway://amber-talk?base=http%3A%2F%2Ftwp.tail1234.ts.net&t=$tok",          // not https
            "embergateway://amber-talk?base=https%3A%2F%2Ftwp.tail1234.ts.net&t=lw_" + "0".repeat(32), // wrong token type
            "embergateway://amber-talk?base=https%3A%2F%2Ftwp.tail1234.ts.net&t=$tok&x=1",     // extra parameter
            "embergateway://lifeos-link?base=https%3A%2F%2Ftwp.tail1234.ts.net&t=$tok",        // other link type
            "embergateway://amber-talk/path?base=https%3A%2F%2Ftwp.tail1234.ts.net&t=$tok",
        )) assertNull(bad, AmberTalkPolicy.parseHandoff(bad))
    }

    @Test fun configTrimsAndValidates() {
        assertNotNull(AmberTalkPolicy.config("https://twp.tail1234.ts.net:8772/", " $tok "))
        assertNull(AmberTalkPolicy.config("https://twp.tail1234.ts.net:8772/talk", tok))
        assertFalse(AmberTalkPolicy.validToken("at_ABC"))
    }
}
