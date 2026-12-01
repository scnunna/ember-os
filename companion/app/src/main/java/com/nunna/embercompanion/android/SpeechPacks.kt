package com.nunna.embercompanion.android

import android.content.Context
import com.nunna.embercompanion.protocol.LangPick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Speech language packs (owner 2026-11-30: Telugu, Hindi, Punjabi, Gujarati, French, Spanish).
 * They are copied over USB from the laptop (the Indian ones are converted there from AI4Bharat's official models, no
 * third-party files), into files/models/<id>/. Each folder carries MANIFEST.sha256 ("<sha256> <size> <name>" per file).
 * This app pins the manifest's own checksum, so a pack is used only after every file matches what the laptop built.
 * Laptop side: companion/tools/speech-models (README, export scripts, push-packs.ps1).
 */
data class SpeechPack(
    val id: String, val name: String, val langs: List<String>, val manifestSha256: String, val diskMb: Int,
    /** Indian packs also hold the small "picker" model used to tell languages apart in mixed meetings. */
    val hasPicker: Boolean,
)

object SpeechPacks {
    val TE = SpeechPack("lang-te", "Telugu", listOf("te"), MANIFEST_TE, 268, true)
    val HI = SpeechPack("lang-hi", "Hindi", listOf("hi"), MANIFEST_HI, 268, true)
    val PA = SpeechPack("lang-pa", "Punjabi", listOf("pa"), MANIFEST_PA, 268, true)
    val GU = SpeechPack("lang-gu", "Gujarati", listOf("gu"), MANIFEST_GU, 268, true)
    val EU = SpeechPack("lang-eu", "English, French, Spanish, German", listOf("en", "fr", "es", "de"), MANIFEST_EU, 132, false)
    val all = listOf(TE, HI, PA, GU, EU)

    /** The pack that transcribes [lang], or null when no pack covers it (then Whisper is used). */
    fun forLang(lang: String) = all.firstOrNull { lang in it.langs }
    fun forKey(key: String) = if (key == LangPick.EU) EU else forLang(key)
}

sealed interface PackState {
    data object Missing : PackState
    data object Checking : PackState
    data object Ready : PackState
    data class Bad(val message: String) : PackState
}

class PackStore(ctx: Context, val pack: SpeechPack) {
    val dir = File(ctx.filesDir, "models/${pack.id}")
    private val okMark = File(dir, ".verified")
    private val _state = MutableStateFlow(initial())
    val state: StateFlow<PackState> = _state

    fun file(name: String) = File(dir, name)
    val ready get() = _state.value == PackState.Ready

    private fun initial(): PackState = when {
        !file(MANIFEST).exists() -> PackState.Missing
        okMark.exists() && okMark.readText() == stamp() -> PackState.Ready
        else -> PackState.Bad("Not checked yet. Tap Check files.")
    }

    /** Sizes + change times of every file: if anything is replaced after the check, the pack must be checked again. */
    private fun stamp(): String = dir.listFiles().orEmpty().filter { it.name != okMark.name }.sortedBy { it.name }
        .joinToString("|") { "${it.name}:${it.length()}:${it.lastModified()}" }

    fun refresh() { _state.value = initial() }

    /** Full check: the manifest matches the pinned checksum and every listed file matches the manifest. Takes ~10 s. */
    suspend fun verify(): PackState = withContext(Dispatchers.IO) {
        _state.value = PackState.Checking
        val r = runCatching { check() }.getOrElse { PackState.Bad("ST-12: Could not read the ${pack.name} files (${it.message}).") }
        if (r == PackState.Ready) okMark.writeText(stamp()) else okMark.delete()
        _state.value = r
        r
    }

    private fun check(): PackState {
        val mf = file(MANIFEST)
        if (!mf.exists()) return PackState.Missing
        if (sha256(mf) != pack.manifestSha256) return PackState.Bad("ST-10: The ${pack.name} pack is not the one this app version expects. Copy it again from the laptop.")
        for (line in mf.readLines().filter { it.isNotBlank() }) {
            val (sum, size, name) = line.trim().split(Regex("\\s+"), limit = 3)
            val f = file(name)
            if (!f.exists() || f.length() != size.toLong() || sha256(f) != sum)
                return PackState.Bad("ST-11: ${pack.name}: the file $name is missing or damaged. Copy the pack again from the laptop.")
        }
        return PackState.Ready
    }

    fun delete() { dir.deleteRecursively(); _state.value = PackState.Missing }

    companion object {
        const val MANIFEST = "MANIFEST.sha256"
        fun sha256(f: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            f.inputStream().buffered(1 shl 20).use { i -> val b = ByteArray(1 shl 20); while (true) { val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
