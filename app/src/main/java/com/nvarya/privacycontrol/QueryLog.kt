package com.nvarya.privacycontrol

import java.util.ArrayDeque

/**
 * In-memory ring buffer of recent DNS lookups. Never written to disk or sent
 * anywhere; cleared when the process exits or on [clear].
 */
object QueryLog {

    class Entry(val timeMs: Long, val domain: String, val blocked: Boolean)

    private const val MAX_ENTRIES = 500
    private val entries = ArrayDeque<Entry>()

    @Volatile
    var blockedCount = 0
        private set

    @Volatile
    var allowedCount = 0
        private set

    fun add(domain: String, blocked: Boolean) = synchronized(entries) {
        if (entries.size >= MAX_ENTRIES) entries.removeFirst()
        entries.addLast(Entry(System.currentTimeMillis(), domain, blocked))
        if (blocked) blockedCount++ else allowedCount++
    }

    /** Newest entries first. */
    fun snapshot(limit: Int): List<Entry> = synchronized(entries) {
        entries.toList().takeLast(limit).reversed()
    }

    fun clear() = synchronized(entries) {
        entries.clear()
        blockedCount = 0
        allowedCount = 0
    }
}
