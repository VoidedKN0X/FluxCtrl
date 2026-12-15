package com.vknxworks.fluxctrl.data.flux

import java.io.InputStream

/**
 * Unicode emoji with their shortcodes (:thumbsup:), for the picker, :name suggestions and turning typed shortcodes
 * into emoji. From GitHub's gemoji list (MIT licence).
 */
class EmojiTable(val all: List<Entry>) {
    data class Entry(val ch: String, val category: Int, val names: List<String>, val description: String)

    private val byName: Map<String, String> = buildMap { for (e in all) for (n in e.names) putIfAbsent(n, e.ch) }

    /** The emoji for a shortcode ("thumbsup", "+1", "heart"). */
    fun byName(name: String): String? = byName[name]

    /** The first shortcode of an emoji (for :name: text). */
    fun nameOf(ch: String): String? {
        val base = ch.trimEnd('️')
        return all.firstOrNull { it.ch == ch || it.ch.trimEnd('️') == base }?.names?.firstOrNull()
    }

    /** Emoji whose names start with (then contain) [q]. */
    fun search(q: String, max: Int): List<Entry> {
        val ql = q.lowercase()
        val first = all.filter { e -> e.names.any { it.startsWith(ql) } }.toMutableList()
        if (first.size < max) {
            for (e in all) {
                if (e.names.none { it.startsWith(ql) } && (e.names.any { it.contains(ql) } || e.description.contains(ql))) first += e
            }
        }
        return first.take(max)
    }

    /** Replaces :shortcodes: of Unicode emoji in a message being sent (custom ones are already <:x:id>). */
    fun replaceShortcodes(text: String): String {
        val out = StringBuilder(text.length)
        var rest = text
        while (true) {
            val i = rest.indexOf(':')
            if (i < 0) break
            out.append(rest, 0, i)
            val after = rest.substring(i + 1)
            val j = after.indexOf(':')
            if (j > 0 && after.substring(0, j).all { (it.isLetterOrDigit() && it.code < 128) || it == '_' || it == '+' || it == '-' }) {
                val e = byName(after.substring(0, j))
                if (e != null) {
                    out.append(e)
                    rest = after.substring(j + 1)
                    continue
                }
            }
            out.append(':')
            rest = after
        }
        out.append(rest)
        return out.toString()
    }

    companion object {
        fun load(input: InputStream): EmojiTable = EmojiTable(
            input.bufferedReader(Charsets.UTF_8).readLines().filter { it.isNotEmpty() && !it.startsWith("#") }.mapNotNull { l ->
                val p = l.split('\t')
                if (p.size < 3) return@mapNotNull null
                Entry(p[0], p[1].toIntOrNull() ?: return@mapNotNull null, p[2].split(' '), p.getOrElse(3) { "" })
            },
        )
    }
}
