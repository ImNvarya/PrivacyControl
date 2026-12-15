package com.nvarya.privacycontrol

import android.content.Context
import java.io.FileNotFoundException

/**
 * Domain filter. [isBlocked] checks the queried name and each of its parent
 * domains against the block and allow sets; an allowlist match always wins.
 */
class Blocklist(
    private val blocked: Set<String>,
    private val allowed: Set<String> = emptySet()
) {
    /** Number of block rules loaded. */
    val size: Int get() = blocked.size

    fun isBlocked(name: String): Boolean {
        var d = name.lowercase().trimEnd('.')
        var listed = false
        while (true) {
            if (d in allowed) return false
            if (d in blocked) listed = true
            val dot = d.indexOf('.')
            if (dot < 0) return listed
            d = d.substring(dot + 1)
        }
    }

    companion object {
        /** Hosts-file entries that are not real domains. */
        private val HOSTS_RESERVED = setOf(
            "localhost", "localhost.localdomain", "local", "broadcasthost",
            "ip6-localhost", "ip6-loopback", "ip6-localnet", "ip6-mcastprefix",
            "ip6-allnodes", "ip6-allrouters", "ip6-allhosts"
        )

        fun fromAssets(
            ctx: Context,
            blockFile: String = "blocklist.txt",
            allowFile: String = "allowlist.txt"
        ): Blocklist = Blocklist(readAsset(ctx, blockFile), readAsset(ctx, allowFile))

        private fun readAsset(ctx: Context, name: String): Set<String> {
            val out = HashSet<String>(1 shl 17)
            try {
                ctx.assets.open(name).bufferedReader().useLines { lines ->
                    for (line in lines) parseLine(line)?.let { out.add(it) }
                }
            } catch (_: FileNotFoundException) {
                // File is optional; an empty set disables that list.
            }
            return out
        }

        /**
         * Extracts one domain from a list line. Accepted syntaxes:
         *  - plain domain:        example.com
         *  - wildcard domain:     *.example.com
         *  - hosts file:          0.0.0.0 example.com
         *  - adblock (domain):    ||example.com^
         * Comments (# or !) and anything else yield null.
         */
        fun parseLine(raw: String): String? {
            var line = raw.trim()
            if (line.isEmpty() || line[0] == '#' || line[0] == '!') return null

            // Trailing comment: '#' preceded by whitespace ("##" cosmetic rules are not comments).
            for (i in 1 until line.length) {
                if (line[i] == '#' && (line[i - 1] == ' ' || line[i - 1] == '\t')) {
                    line = line.substring(0, i).trim()
                    break
                }
            }

            if (line.startsWith("||")) {
                val end = line.indexOf('^')
                return normalize(if (end > 2) line.substring(2, end) else line.substring(2))
            }

            val tokens = line.split(' ', '\t').filter { it.isNotEmpty() }
            val token = when {
                tokens.size == 1 -> tokens[0]
                tokens.size >= 2 && isIp(tokens[0]) -> tokens[1]
                else -> return null
            }
            return normalize(token)
        }

        private fun normalize(s: String): String? {
            var d = s.lowercase().trim().trim('.')
            if (d.startsWith("*.")) d = d.substring(2)
            if (d.isEmpty() || d in HOSTS_RESERVED || isIp(d)) return null
            for (ch in d) {
                val ok = ch in 'a'..'z' || ch in '0'..'9' || ch == '-' || ch == '_' || ch == '.'
                if (!ok) return null
            }
            return d
        }

        private fun isIp(s: String): Boolean {
            if (s.indexOf(':') >= 0) return true   // IPv6 literal
            val parts = s.split('.')
            return parts.size == 4 && parts.all { p -> p.isNotEmpty() && p.all { it in '0'..'9' } }
        }
    }
}
