package com.nunna.embercompanion.link

/**
 * 16 kHz mono 16-bit audio that keeps accumulating across pause / resume: the recorder simply stops calling [append]
 * while paused, so the clip is ONE continuous utterance. Refuses audio beyond [maxSeconds] (default 10 minutes).
 * Pure Kotlin so it can be unit tested.
 */
class ClipBuffer(val maxSeconds: Int = MAX_SECONDS, private val rate: Int = 16000) {
    private var bytes = ByteArray(rate * 2 * 10)
    private var len = 0

    @get:Synchronized val seconds: Double get() = len / 2.0 / rate
    @get:Synchronized val elapsedMs: Long get() = len.toLong() * 1000 / (2L * rate)
    @get:Synchronized val isEmpty: Boolean get() = len == 0
    @get:Synchronized val isFull: Boolean get() = len >= maxSeconds * rate * 2

    /** Adds [n] bytes of PCM16 little endian. Returns false when the cap was reached (the extra audio is dropped). */
    @Synchronized fun append(b: ByteArray, n: Int): Boolean {
        val room = maxSeconds * rate * 2 - len
        val take = minOf(n, room) and 1.inv()
        if (take > 0) {
            if (len + take > bytes.size) bytes = bytes.copyOf(maxOf(bytes.size * 2, len + take))
            System.arraycopy(b, 0, bytes, len, take)
            len += take
        }
        return take == n
    }

    @Synchronized fun clear() { len = 0 }

    @Synchronized fun pcm(): ShortArray = ShortArray(len / 2) { ((bytes[2 * it].toInt() and 0xFF) or (bytes[2 * it + 1].toInt() shl 8)).toShort() }

    /** What the transcriber wants: floats in -1..1. */
    fun floats(): FloatArray { val s = pcm(); return FloatArray(s.size) { s[it] / 32768f } }

    companion object { const val MAX_SECONDS = 600 }
}
