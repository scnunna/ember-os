package com.nunna.ambercompanion.link

import java.util.TimeZone

enum class LineStatus(val label: String) { SENDING("Sending"), WAITING("Waiting for Amber"), ANSWERED("Answered"), FAILED("Failed") }

/**
 * Status of each message the owner sent, derived from the existing conversation state only (no new calls):
 * an error line from Amber after it = FAILED, any later reply = ANSWERED, [busy] and it is the newest = SENDING, else WAITING.
 * Amber's own lines have no entry.
 */
fun threadStatuses(lines: List<AmberLine>, busy: Boolean): Map<String, LineStatus> {
    val out = HashMap<String, LineStatus>()
    val lastUser = lines.indexOfLast { !it.fromAmber }
    lines.forEachIndexed { i, l ->
        if (l.fromAmber) return@forEachIndexed
        val nextUser = (i + 1 until lines.size).firstOrNull { !lines[it].fromAmber } ?: lines.size
        val failed = (i + 1 until nextUser).any { lines[it].fromAmber && lines[it].error }
        val answered = (i + 1 until lines.size).any { lines[it].fromAmber && !lines[it].error }
        out[l.id] = when {
            failed -> LineStatus.FAILED
            answered -> LineStatus.ANSWERED
            busy && i == lastUser -> LineStatus.SENDING
            else -> LineStatus.WAITING
        }
    }
    return out
}

/** "3:05 PM" in [tz]; with the date ("Dec 5, 3:05 PM") when [atMs] is not on the same day as [nowMs]. */
fun timeLabel(atMs: Long, nowMs: Long, tz: TimeZone = TimeZone.getDefault()): String {
    val c = java.util.Calendar.getInstance(tz).apply { timeInMillis = atMs }
    val n = java.util.Calendar.getInstance(tz).apply { timeInMillis = nowMs }
    val h = c.get(java.util.Calendar.HOUR).let { if (it == 0) 12 else it }
    val t = "%d:%02d %s".format(h, c.get(java.util.Calendar.MINUTE), if (c.get(java.util.Calendar.AM_PM) == 0) "AM" else "PM")
    val same = c.get(java.util.Calendar.YEAR) == n.get(java.util.Calendar.YEAR) && c.get(java.util.Calendar.DAY_OF_YEAR) == n.get(java.util.Calendar.DAY_OF_YEAR)
    if (same) return t
    val mon = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")[c.get(java.util.Calendar.MONTH)]
    return "$mon ${c.get(java.util.Calendar.DAY_OF_MONTH)}, $t"
}
