package com.nunna.ambercompanion.android

import android.content.Context
import com.nunna.ambercompanion.protocol.LangPick
import java.io.File

/**
 * Words the speech models should lean towards ("hotwords"): everyday slang and casual words per language (owner 11-30:
 * "commonly spoken modern slang ... as updates") plus the owner's own words (names of people, projects, companies).
 *
 * - Starter list: app asset vocab/<lang>.txt. An UPDATE is a newer list copied over USB to files/vocab/starter-<lang>.txt;
 *   the one with the higher "# version N" line wins.
 * - Personal list: files/vocab/personal-<lang>.txt, edited in Settings > Speech languages > Words.
 * Lines: one word or short phrase; optional " :2.5" boost; "#" starts a comment. Written in the script the model writes
 * (Telugu words in Telugu script, Hindi in Devanagari, ...). Laptop test 11-30: a word list fixed a misheard Telugu word;
 * starter lists at boost 1.0 did not hurt FLEURS in any language (at 2.0 Hindi went 12.7 -> 14.4 % WER), personal words get 2.5
 */
class Vocab(private val ctx: Context) {
    private val dir = File(ctx.filesDir, "vocab").apply { mkdirs() }

    private fun clean(lines: List<String>) = lines.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") && it.length <= 60 }.distinct()
    private fun version(lines: List<String>) = lines.firstNotNullOfOrNull { Regex("""^#\s*version\s+(\d+)""").find(it.trim())?.groupValues?.get(1)?.toInt() } ?: 0

    private fun assetLines(lang: String): List<String> = runCatching { ctx.assets.open("vocab/$lang.txt").bufferedReader().readLines() }.getOrDefault(emptyList())

    /** The starter list in use and its version (USB update if newer than the app's own copy). */
    fun starter(lang: String): Pair<Int, List<String>> {
        val a = assetLines(lang)
        val u = File(dir, "starter-$lang.txt").takeIf { it.exists() }?.readLines().orEmpty()
        val use = if (version(u) > version(a)) u else a
        return version(use) to clean(use)
    }

    fun personal(lang: String): List<String> = File(dir, "personal-$lang.txt").takeIf { it.exists() }?.readLines()?.let(::clean).orEmpty()

    fun setPersonal(lang: String, words: List<String>) {
        File(dir, "personal-$lang.txt").writeText(clean(words).take(MAX).joinToString("\n", postfix = "\n"))
    }

    /** The combined hotwords file for one model (eu = en+fr+es+de), or null when there are no words. */
    fun activeFile(key: String): File? {
        val langs = if (key == LangPick.EU) LangPick.EU_LANGS.toList() else listOf(key)
        // personal words first (they matter most), boosted a little more than the starter slang
        val words = langs.flatMap { l -> personal(l).map { if (it.contains(" :")) it else "$it :2.5" } } + langs.flatMap { starter(it).second }
        val list = words.distinctBy { it.substringBefore(" :") }.take(MAX)
        val f = File(dir, "active-$key.txt")
        if (list.isEmpty()) { f.delete(); return null }
        f.writeText(list.joinToString("\n", postfix = "\n"))
        return f
    }

    companion object { const val MAX = 400 }
}
