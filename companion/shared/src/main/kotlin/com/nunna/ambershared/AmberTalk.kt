package com.nunna.ambershared

import java.net.URI

/** Amber Talk on the laptop (voice weekly planning with a live mind map), reached over the owner's tailnet only. */
data class AmberTalkConfig(val base: String, val token: String) {
    val host: String get() = URI(base).host
    /** Opened in the phone's browser (Chrome gives the page the microphone over https). The laptop swaps the token for a cookie. */
    val talkUrl: String get() = "$base/talk?t=$token"
    /** The voice assistant page (power button / Amber icon). "#listen" starts recording at once; nothing is sent before the owner taps Send. */
    fun assistUrl(listen: Boolean): String = "$base/assist?t=$token" + if (listen) "#listen" else ""
}

object AmberTalkPolicy {
    private val TOKEN = Regex("^at_[0-9a-f]{32}$")

    fun validToken(t: String) = TOKEN.matches(t)

    /** Same address rules as the Life OS link: https, *.ts.net, optional port, nothing else. */
    fun config(url: String, token: String): AmberTalkConfig? {
        val b = LifeOsPolicy.normalizeBase(url) ?: return null
        return if (validToken(token.trim())) AmberTalkConfig(b, token.trim()) else null
    }

    /** True only for pages of the saved laptop address (same https host and port): everything else opens outside Amber and never gets the microphone. */
    fun sameSite(url: String, base: String): Boolean = runCatching {
        val u = URI(url.trim()); val b = URI(base)
        fun port(x: URI) = if (x.port == -1) 443 else x.port
        u.scheme == "https" && u.rawUserInfo == null && u.host != null && u.host.equals(b.host, ignoreCase = true) && port(u) == port(b)
    }.getOrDefault(false)

    /**
     * One-time setup link from the laptop: ambergateway://amber-talk?base=<urlencoded>&t=at_...
     * Exactly that shape or null. Never saved without the owner's Save tap.
     */
    fun parseHandoff(uri: String): AmberTalkConfig? = runCatching {
        val u = URI(uri.trim())
        if (u.scheme !in Contract.SCHEMES || u.host != "amber-talk" || !(u.rawPath.isNullOrEmpty() || u.rawPath == "/") || u.rawFragment != null) return null
        val params = (u.rawQuery ?: return null).split('&').map { it.split('=', limit = 2) }
        if (params.any { it.size != 2 } || params.map { it[0] }.sorted() != listOf("base", "t")) return null
        val m = params.associate { it[0] to java.net.URLDecoder.decode(it[1], "UTF-8") }
        config(m.getValue("base"), m.getValue("t"))
    }.getOrNull()
}
