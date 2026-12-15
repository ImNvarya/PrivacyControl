package com.imnvarya.privacycontrol

import android.content.Context

/** Set of blocked domains. A domain also blocks all of its subdomains. */
class Blocklist(private val domains: Set<String>) {

    fun isBlocked(name: String): Boolean {
        var d = name.lowercase().trimEnd('.')
        while (true) {
            if (d in domains) return true
            val dot = d.indexOf('.')
            if (dot < 0) return false
            d = d.substring(dot + 1)
        }
    }

    companion object {
        fun fromAssets(ctx: Context, file: String = "blocklist.txt"): Blocklist {
            val set = HashSet<String>()
            ctx.assets.open(file).bufferedReader().useLines { lines ->
                lines.map { it.trim() }
                    .filter { it.isNotEmpty() && !it.startsWith("#") }
                    .forEach { set.add(it.lowercase()) }
            }
            return Blocklist(set)
        }
    }
}
