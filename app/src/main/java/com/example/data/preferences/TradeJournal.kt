package com.example.data.preferences

import android.content.Context
import android.content.SharedPreferences

/**
 * V9.5 - the user's own WIN / LOSS log (one tap on the overlay).
 * Drives the real loss-streak counter and per-setup win rates ("learning from your own results").
 * Stored in SharedPreferences (no database migration needed).
 */
object TradeJournal {
    private const val PREFS = "hd95_trade_journal"
    private const val KEY = "entries"
    private const val MAX_ENTRIES = 300
    private const val STREAK_RESET_MS = 30 * 60 * 1000L   // new session after 30 min of silence

    private var prefs: SharedPreferences? = null

    private data class Entry(val ts: Long, val tag: String, val won: Boolean)

    @Synchronized
    fun init(context: Context) {
        if (prefs == null) prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    @Synchronized
    private fun load(): MutableList<Entry> {
        val raw = prefs?.getString(KEY, "") ?: ""
        val out = mutableListOf<Entry>()
        for (line in raw.lines()) {
            val parts = line.split(",")
            if (parts.size != 3) continue
            val ts = parts[0].toLongOrNull() ?: continue
            out += Entry(ts, parts[1], parts[2] == "1")
        }
        return out
    }

    @Synchronized
    fun record(tag: String, won: Boolean, nowMs: Long = System.currentTimeMillis()) {
        val list = load()
        list += Entry(nowMs, tag.ifBlank { "MIXED" }, won)
        val trimmed = list.takeLast(MAX_ENTRIES)
        prefs?.edit()?.putString(KEY, trimmed.joinToString("\n") { "${it.ts},${it.tag},${if (it.won) 1 else 0}" })?.apply()
    }

    /** Consecutive losses at the end of the log (0 if the last result was a win or is >30 min old). */
    @Synchronized
    fun lossStreak(nowMs: Long = System.currentTimeMillis()): Int {
        val list = load()
        if (list.isEmpty()) return 0
        if (nowMs - list.last().ts > STREAK_RESET_MS) return 0
        var n = 0
        for (e in list.asReversed()) { if (e.won) break else n++ }
        return n
    }

    /** (total, wins) over the last 30 results of this setup type. */
    @Synchronized
    fun stats(tag: String): Pair<Int, Int> {
        val last = load().filter { it.tag == tag }.takeLast(30)
        return last.size to last.count { it.won }
    }

    @Synchronized
    fun clear() { prefs?.edit()?.remove(KEY)?.apply() }
}
