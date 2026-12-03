package com.nunna.ambercompanion.protocol

/**
 * Mixed-language meetings (owner 2026-11-30: people around him are bi/trilingual).
 *
 * Every chosen Indian language has a small "picker" model that adds a confidence marker <cNN> (mean probability % of the
 * spoken frames) in front of its text. Each piece of audio goes to the language whose picker is most confident.
 * English / French / Spanish (/ German) share one model ("eu"): Indian pickers are unsure on those (laptop test 11-30, cut-off 80 = Indian p10 81-88 vs English/French/Spanish p90 66-79;
 * correct Indian language ~92, other Indian languages 68-88, English/French/Spanish 45-68), so a best score under
 * [euBelow] means "not an Indian language".
 * Laptop test (FLEURS, 3-language mixes): 99% right on full sentences, 80-90% on 4-second turns, hence the smoothing.
 */
object LangPick {
    const val EU = "eu"
    val EU_LANGS = setOf("en", "fr", "es", "de")
    private val CONF = Regex("""^\s*<c(\d{1,2})>\s*""")

    /** "<c83> text" -> (83, "text"); text without a marker -> (null, text). */
    fun splitConfidence(raw: String): Pair<Int?, String> {
        val m = CONF.find(raw) ?: return null to raw.trim()
        return m.groupValues[1].toInt() to raw.substring(m.range.last + 1).trim()
    }

    /** Which model a language uses: Indian languages have their own, en/fr/es/de share [EU]. */
    fun modelKey(lang: String) = if (lang in EU_LANGS) EU else lang

    class Piece(val durationMs: Long, val conf: Map<String, Int>)

    /**
     * One model key per piece. [conf] holds the Indian pickers' scores; [euAllowed] = the meeting includes en/fr/es and
     * that model is installed. Short pieces (< [shortMs]) whose winner is not clearly ahead keep the previous language,
     * because people rarely switch language for one 3-second remark and short pieces are where the picker errs.
     */
    fun pick(pieces: List<Piece>, euAllowed: Boolean, euBelow: Int = 80, shortMs: Long = 5000, margin: Int = 4): List<String> {
        val out = ArrayList<String>(pieces.size)
        for (p in pieces) {
            val best = p.conf.maxByOrNull { it.value }
            var key = when {
                best == null -> if (euAllowed) EU else ""
                euAllowed && best.value < euBelow -> EU
                else -> best.key
            }
            val prev = out.lastOrNull()
            if (prev != null && prev != key && p.durationMs < shortMs) {
                val prevScore = if (prev == EU) euBelow else p.conf[prev]
                val keyScore = if (key == EU) euBelow else best?.value
                if (prevScore != null && keyScore != null && keyScore - prevScore < margin) key = prev
            }
            out += key
        }
        // a short piece at the very start takes the language of the next piece when the evidence is equally thin
        if (out.size > 1 && pieces[0].durationMs < shortMs && out[0] != out[1]) {
            val c = pieces[0].conf
            val s0 = if (out[0] == EU) euBelow else c[out[0]]
            val s1 = if (out[1] == EU) euBelow else c[out[1]]
            if (s0 != null && s1 != null && s0 - s1 < margin) out[0] = out[1]
        }
        return out
    }
}
