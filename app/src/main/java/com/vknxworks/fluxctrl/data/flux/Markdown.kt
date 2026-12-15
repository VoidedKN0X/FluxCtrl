package com.vknxworks.fluxctrl.data.flux

/**
 * Fluxer's markdown (the Discord-style one), parsed into blocks and inline pieces the app draws: bold, italics, underline, strikethrough,
 * spoilers, inline code and code blocks (with a language), quotes (> and >>>), headings (#, ##, ###), subtext (-#),
 * lists, masked links and bare links, user, role and channel mentions, @everyone/@here, custom emoji, timestamps
 * (<t:…:R>), slash command mentions and backslash escapes. A port of FluxCtrl for Linux's markdown.rs (same rules,
 * same tests).
 */
sealed interface Inline {
    data class Text(val text: String) : Inline
    data object Break : Inline
    data class Bold(val c: List<Inline>) : Inline
    data class Italic(val c: List<Inline>) : Inline
    data class Underline(val c: List<Inline>) : Inline
    data class Strike(val c: List<Inline>) : Inline
    data class Spoiler(val c: List<Inline>) : Inline
    data class Code(val text: String) : Inline

    /** A link; [text] is the masked text, or the address itself for bare links. */
    data class Link(val url: String, val text: List<Inline>, val masked: Boolean) : Inline
    data class User(val id: Long) : Inline
    data class Role(val id: Long) : Inline
    data class Channel(val id: Long) : Inline
    data object Everyone : Inline
    data object Here : Inline
    data class Emoji(val name: String, val id: Long, val animated: Boolean) : Inline

    /** Unix seconds and the style letter (t T d D f F R). */
    data class Timestamp(val secs: Long, val style: Char) : Inline
    data class Command(val name: String, val id: Long) : Inline

    /** <id:customize>, <id:browse>, <id:guide>… */
    data class GuildNav(val name: String) : Inline
}

sealed interface Block {
    data class Text(val c: List<Inline>) : Block
    data class Heading(val level: Int, val c: List<Inline>) : Block
    data class Subtext(val c: List<Inline>) : Block

    /** A list item: its number when ordered, how deep it's indented (0, 1, …). */
    data class Item(val number: Int?, val depth: Int, val content: List<Inline>) : Block
    data class Quote(val blocks: List<Block>) : Block
    data class Code(val lang: String?, val code: String) : Block
}

/** Names for mentions when making plain text. */
interface Names {
    fun user(id: Long): String
    fun role(id: Long): String
    fun channel(id: Long): String
}

object Markdown {
    /** Parses a message. */
    fun parse(s: String): List<Block> {
        val out = mutableListOf<Block>()
        for (seg in splitCodeBlocks(s)) {
            when (seg) {
                is Seg.Code -> out += Block.Code(seg.lang, seg.code)
                is Seg.Text -> out += parseLines(seg.text, true)
            }
        }
        return out
    }

    private sealed interface Seg {
        data class Text(val text: String) : Seg
        data class Code(val lang: String?, val code: String) : Seg
    }

    /** Splits out ``` code blocks (they may start in the middle of a line). */
    private fun splitCodeBlocks(s: String): List<Seg> {
        val out = mutableListOf<Seg>()
        var rest = s
        val text = StringBuilder()
        while (true) {
            val i = findUnescaped(rest, "```") ?: break
            val after = rest.substring(i + 3)
            val j = after.indexOf("```")
            if (j < 0) break
            val inner = after.substring(0, j)
            if (inner.isBlank()) {
                // "``````" is literal text.
                text.append(rest, 0, i + 6 + j)
                rest = after.substring(j + 3)
                continue
            }
            text.append(rest, 0, i)
            if (text.isNotEmpty()) {
                out += Seg.Text(text.toString())
                text.clear()
            }
            val nl = inner.indexOf('\n')
            var lang: String? = null
            var code = inner
            if (nl >= 0) {
                val first = inner.substring(0, nl)
                val body = inner.substring(nl + 1)
                if (first.isNotEmpty() && first.all { it.isLetterOrDigit() && it.code < 128 || "_+-.#".contains(it) } && body.isNotBlank()) {
                    lang = first
                    code = body
                }
            }
            out += Seg.Code(lang, code.trimStart('\n').trimEnd('\n'))
            rest = after.substring(j + 3)
            // The newline right after a block belongs to it.
            rest = rest.removePrefix("\n")
        }
        text.append(rest)
        if (text.isNotEmpty()) out += Seg.Text(text.toString())
        return out
    }

    private fun findUnescaped(s: String, pat: String): Int? {
        var from = 0
        while (true) {
            val at = s.indexOf(pat, from)
            if (at < 0) return null
            var backslashes = 0
            var k = at - 1
            while (k >= 0 && s[k] == '\\') {
                backslashes++
                k--
            }
            if (backslashes % 2 == 0) return at
            from = at + pat.length
        }
    }

    private fun parseLines(s: String, allowQuotes: Boolean): List<Block> {
        val out = mutableListOf<Block>()
        val lines = s.split('\n')
        val para = mutableListOf<String>()
        fun flush() {
            if (para.isEmpty()) return
            val joined = para.joinToString("\n")
            para.clear()
            val inl = parseInline(joined)
            if (inl.isNotEmpty()) out += Block.Text(inl)
        }
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (allowQuotes) {
                if (line.startsWith(">>> ")) {
                    flush()
                    val body = (listOf(line.removePrefix(">>> ")) + lines.drop(i + 1)).joinToString("\n")
                    out += Block.Quote(parseLines(body, false))
                    return out
                }
                if (line.startsWith("> ") || line == ">") {
                    flush()
                    val q = mutableListOf<String>()
                    while (i < lines.size && (lines[i].startsWith("> ") || lines[i] == ">")) {
                        q += if (lines[i].startsWith("> ")) lines[i].substring(2) else ""
                        i++
                    }
                    out += Block.Quote(parseLines(q.joinToString("\n"), false))
                    continue
                }
            }
            val h = heading(line)
            val sub = if (line.startsWith("-# ") && line.substring(3).isNotBlank()) line.substring(3) else null
            val item = if (h == null && sub == null) listItem(line) else null
            when {
                h != null -> {
                    flush()
                    out += Block.Heading(h.first, parseInline(h.second))
                }
                sub != null -> {
                    flush()
                    out += Block.Subtext(parseInline(sub))
                }
                item != null -> {
                    flush()
                    out += Block.Item(item.first, item.second, parseInline(item.third))
                }
                else -> para += line
            }
            i++
        }
        flush()
        return out
    }

    private fun heading(line: String): Pair<Int, String>? {
        for ((p, l) in listOf("### " to 3, "## " to 2, "# " to 1)) {
            if (line.startsWith(p)) {
                val rest = line.substring(p.length)
                if (rest.isNotBlank()) return l to rest
            }
        }
        return null
    }

    private fun listItem(line: String): Triple<Int?, Int, String>? {
        val indent = line.length - line.trimStart(' ').length
        val t = line.substring(indent)
        val depth = minOf(indent / 2, 4)
        for (p in listOf("- ", "* ")) {
            if (t.startsWith(p)) {
                val rest = t.substring(2)
                if (rest.isNotBlank()) return Triple(null, depth, rest)
            }
        }
        val digits = t.takeWhile { it in '0'..'9' }
        if (digits.isNotEmpty() && digits.length <= 9) {
            val after = t.substring(digits.length)
            if (after.startsWith(". ")) {
                val rest = after.substring(2)
                if (rest.isNotBlank()) return Triple(digits.toIntOrNull(), depth, rest)
            }
        }
        return null
    }

    private fun isWord(cp: Int) = Character.isLetterOrDigit(cp) || cp == '_'.code

    private fun cpLen(s: String, i: Int): Int = if (i < s.length) Character.charCount(s.codePointAt(i)) else 1

    /** Where the closing [delim] is (searching from [from]), skipping escapes; [notFollowed] mustn't follow it. */
    private fun findClose(s: String, from: Int, delim: String, notFollowed: Char?): Int? {
        var j = from
        while (j < s.length) {
            if (s[j] == '\\') {
                j += 1 + if (j + 1 < s.length) cpLen(s, j + 1) else 0
                continue
            }
            if (s.startsWith(delim, j) && j > from) {
                val next = s.getOrNull(j + delim.length)
                if (notFollowed == null || next != notFollowed) return j
            }
            j += cpLen(s, j)
        }
        return null
    }

    /** The closing `*` of an italic span: content can hold `**` pairs, can't end with a space, not followed by another. */
    private fun findStarClose(s: String, from: Int): Int? {
        var j = from
        var prev: Int? = null
        while (j < s.length) {
            if (s[j] == '\\') {
                val n = if (j + 1 < s.length) s.codePointAt(j + 1) else null
                j += 1 + (n?.let { Character.charCount(it) } ?: 0)
                prev = n
                continue
            }
            if (s.startsWith("**", j)) {
                j += 2
                prev = '*'.code
                continue
            }
            if (s[j] == '*' && j > from && !(prev != null && Character.isWhitespace(prev))) return j
            val c = s.codePointAt(j)
            prev = c
            j += Character.charCount(c)
        }
        return null
    }

    /** The closing `_` of an underscore italic: followed by a non-word character or the end. */
    private fun findUnderscoreClose(s: String, from: Int): Int? {
        var j = from
        while (j < s.length) {
            if (s[j] == '\\') {
                j += 1 + if (j + 1 < s.length) cpLen(s, j + 1) else 0
                continue
            }
            if (s.startsWith("__", j)) {
                j += 2
                continue
            }
            if (s[j] == '_' && j > from) {
                val next = if (j + 1 < s.length) s.codePointAt(j + 1) else null
                if (next == null || !isWord(next)) return j
            }
            j += cpLen(s, j)
        }
        return null
    }

    private fun pushText(out: MutableList<Inline>, t: String) {
        if (t.isEmpty()) return
        val last = out.lastOrNull()
        if (last is Inline.Text) out[out.size - 1] = Inline.Text(last.text + t) else out += Inline.Text(t)
    }

    private fun digits(s: String): Long? {
        if (s.isEmpty() || s.length > 20 || !s.all { it in '0'..'9' }) return null
        return s.toULongOrNull()?.toLong()
    }

    /** <…> forms: mentions, emoji, timestamps, commands, server pages, embed-less links. */
    private fun angle(inner: String): Inline? {
        if (inner.startsWith("@&")) return digits(inner.substring(2))?.let { Inline.Role(it) }
        if (inner.startsWith("@!")) return digits(inner.substring(2))?.let { Inline.User(it) }
        if (inner.startsWith("@")) return digits(inner.substring(1))?.let { Inline.User(it) }
        if (inner.startsWith("#")) return digits(inner.substring(1))?.let { Inline.Channel(it) }
        if (inner.startsWith("t:")) {
            val r = inner.substring(2)
            val colon = r.indexOf(':')
            val n: String
            val style: Char
            if (colon >= 0) {
                val st = r.substring(colon + 1)
                if (st.length == 1 && "tTdDfFR".contains(st)) {
                    n = r.substring(0, colon)
                    style = st[0]
                } else return null
            } else {
                n = r
                style = 'f'
            }
            val neg = n.startsWith("-")
            val secs = digits(n.trimStart('-')) ?: return null
            return Inline.Timestamp(if (neg) -secs else secs, style)
        }
        if (inner.startsWith("/")) {
            val r = inner.substring(1)
            val k = r.lastIndexOf(':')
            if (k < 0) return null
            val name = r.substring(0, k)
            if (name.isEmpty()) return null
            return Inline.Command(name, digits(r.substring(k + 1)) ?: return null)
        }
        if (inner.startsWith("id:")) {
            val r = inner.substring(3)
            return if (r.isNotEmpty() && r.all { (it.isLetterOrDigit() && it.code < 128) || it == '-' }) Inline.GuildNav(r) else null
        }
        val animated: Boolean
        val r: String
        when {
            inner.startsWith("a:") -> {
                animated = true
                r = inner.substring(2)
            }
            inner.startsWith(":") -> {
                animated = false
                r = inner.substring(1)
            }
            else -> {
                animated = false
                r = ""
            }
        }
        if (r.isNotEmpty()) {
            val k = r.indexOf(':')
            if (k < 0) return null
            val name = r.substring(0, k)
            if (name.length >= 2 && name.all { it.isLetterOrDigit() || it == '_' }) {
                return Inline.Emoji(name, digits(r.substring(k + 1)) ?: return null, animated)
            }
            return null
        }
        if ((inner.startsWith("https://") || inner.startsWith("http://")) && !inner.contains(' ')) {
            return Inline.Link(inner, listOf(Inline.Text(inner)), false)
        }
        return null
    }

    /** The end of a bare link: up to a space or <, without trailing punctuation (balanced parentheses kept). */
    private fun urlEnd(s: String): Int {
        var end = s.indexOfFirst { it.isWhitespace() || it == '<' }.let { if (it < 0) s.length else it }
        while (end > 0) {
            val t = s.substring(0, end)
            val last = t.last()
            if (".,:;\"'!?".contains(last)) {
                end -= 1
            } else if (last == ')' && t.count { it == '(' } < t.count { it == ')' }) {
                end -= 1
            } else if (last == '*' || last == '_' || last == '~' || last == '|') {
                end -= 1
            } else {
                break
            }
        }
        return end
    }

    /** Parses inline formatting. */
    fun parseInline(s: String): List<Inline> {
        val out = mutableListOf<Inline>()
        var i = 0
        fun prevCp(): Int? = if (i > 0) s.codePointBefore(i) else null
        while (i < s.length) {
            val rest = s.substring(i)
            val c = rest[0]
            // Backslash escapes for punctuation.
            if (c == '\\' && rest.length > 1) {
                val n = rest[1]
                if (n.code < 128 && isAsciiPunct(n)) {
                    pushText(out, n.toString())
                    i += 2
                    continue
                }
            }
            if (c == '\n') {
                out += Inline.Break
                i += 1
                continue
            }
            if (c == '<') {
                val j = rest.indexOf('>')
                if (j >= 0) {
                    val node = angle(rest.substring(1, j))
                    if (node != null) {
                        out += node
                        i += j + 1
                        continue
                    }
                }
            }
            if (c == '`') {
                val n = rest.takeWhile { it == '`' }.length
                val fence = "`".repeat(n)
                var from = n
                var found: Int? = null
                while (true) {
                    val at = rest.indexOf(fence, from)
                    if (at < 0) break
                    val run = rest.substring(at).takeWhile { it == '`' }.length
                    if (run == n) {
                        found = at
                        break
                    }
                    from = at + run
                }
                if (found != null && found > n) {
                    var inner = rest.substring(n, found)
                    if (inner.length >= 2 && inner.startsWith(' ') && inner.endsWith(' ') && inner.isNotBlank()) inner = inner.substring(1, inner.length - 1)
                    out += Inline.Code(inner)
                    i += found + n
                    continue
                }
                pushText(out, fence)
                i += n
                continue
            }
            if (rest.startsWith("||")) {
                val j = findClose(rest, 2, "||", null)
                if (j != null) {
                    out += Inline.Spoiler(parseInline(rest.substring(2, j)))
                    i += j + 2
                    continue
                }
            }
            if (rest.startsWith("**")) {
                val j = findClose(rest, 2, "**", '*')
                if (j != null) {
                    out += Inline.Bold(parseInline(rest.substring(2, j)))
                    i += j + 2
                    continue
                }
            }
            if (rest.startsWith("__")) {
                val j = findClose(rest, 2, "__", '_')
                if (j != null) {
                    out += Inline.Underline(parseInline(rest.substring(2, j)))
                    i += j + 2
                    continue
                }
            }
            if (rest.startsWith("~~")) {
                val j = findClose(rest, 2, "~~", '~')
                if (j != null) {
                    out += Inline.Strike(parseInline(rest.substring(2, j)))
                    i += j + 2
                    continue
                }
            }
            if (c == '*' && rest.length > 1 && !Character.isWhitespace(rest.codePointAt(1))) {
                val j = findStarClose(rest, 1)
                if (j != null) {
                    out += Inline.Italic(parseInline(rest.substring(1, j)))
                    i += j + 1
                    continue
                }
            }
            if (c == '_' && !(prevCp()?.let { isWord(it) } ?: false)) {
                val j = findUnderscoreClose(rest, 1)
                if (j != null) {
                    out += Inline.Italic(parseInline(rest.substring(1, j)))
                    i += j + 1
                    continue
                }
            }
            if (c == '[') {
                val used = maskedLink(rest, out)
                if (used != null) {
                    i += used
                    continue
                }
            }
            if ((rest.startsWith("https://") || rest.startsWith("http://")) && !(prevCp()?.let { Character.isLetterOrDigit(it) } ?: false)) {
                val end = urlEnd(rest)
                if (end > 8) {
                    val url = rest.substring(0, end)
                    out += Inline.Link(url, listOf(Inline.Text(url)), false)
                    i += end
                    continue
                }
            }
            if (rest.startsWith("@everyone")) {
                out += Inline.Everyone
                i += 9
                continue
            }
            if (rest.startsWith("@here")) {
                out += Inline.Here
                i += 5
                continue
            }
            val len = cpLen(s, i)
            pushText(out, s.substring(i, i + len))
            i += len
        }
        return out
    }

    private fun isAsciiPunct(c: Char) = c in '!'..'/' || c in ':'..'@' || c in '['..'`' || c in '{'..'~'

    /** [text](https://…) or [text](<https://…>); returns how much it used. */
    private fun maskedLink(rest: String, out: MutableList<Inline>): Int? {
        val close = findClose(rest, 1, "](", null) ?: return null
        val text = rest.substring(1, close)
        if (text.isEmpty() || text.contains('\n')) return null
        val after = rest.substring(close + 2)
        val end = after.indexOf(')')
        if (end < 0) return null
        var url = after.substring(0, end).trim()
        if (url.startsWith("<") && url.endsWith(">")) url = url.substring(1, url.length - 1)
        if (!(url.startsWith("https://") || url.startsWith("http://")) || url.contains(' ')) return null
        out += Inline.Link(url, parseInline(text), true)
        return close + 2 + end + 1
    }

    /** Unicode emoji (enough to tell an emoji-only message). */
    fun isEmojiChar(c: Int): Boolean = c in 0x1F000..0x1FAFF || c in 0x2600..0x27BF || c in 0x2B00..0x2BFF || c in 0x2190..0x21FF ||
        c in 0x2300..0x23FF || c == 0xFE0F || c == 0x200D || c == 0x20E3 || c in 0xE0020..0xE007F || c == 0x3030 || c == 0x303D ||
        c == 0x3297 || c == 0x3299 || c == 0x00A9 || c == 0x00AE || c == 0x2122 || c == 0x2139 || c == 0x24C2 || c in 0x25AA..0x25FE

    /** How many emoji a message is made of, when it's only emoji (and spaces): such messages show big (up to 30). */
    fun emojiOnly(blocks: List<Block>): Int? {
        val only = blocks.singleOrNull() as? Block.Text ?: return null
        var n = 0
        for (x in only.c) {
            when (x) {
                is Inline.Emoji -> n++
                is Inline.Text -> {
                    val t = x.text
                    var k = 0
                    while (k < t.length) {
                        val cp = t.codePointAt(k)
                        k += Character.charCount(cp)
                        if (Character.isWhitespace(cp)) continue
                        val keycap = (cp in '0'.code..'9'.code || cp == '#'.code || cp == '*'.code) && t.contains('⃣')
                        if (!isEmojiChar(cp) && !keycap) return null
                        // Count base characters only (not joiners, selectors, skin tones).
                        if (!(cp == 0xFE0F || cp == 0x200D || cp == 0x20E3 || cp in 0x1F3FB..0x1F3FF || cp in 0xE0020..0xE007F)) n++
                    }
                }
                is Inline.Break -> {}
                else -> return null
            }
        }
        return if (n in 1..30) n else null
    }

    /** The message as plain text (notifications, reply previews, search): formatting dropped, mentions as @name. */
    fun plain(blocks: List<Block>, names: Names): String {
        val out = StringBuilder()
        blocks.forEachIndexed { i, b ->
            if (i > 0) out.append('\n')
            when (b) {
                is Block.Text -> plainInline(b.c, names, out)
                is Block.Heading -> plainInline(b.c, names, out)
                is Block.Subtext -> plainInline(b.c, names, out)
                is Block.Item -> {
                    out.append(if (b.number != null) "${b.number}. " else "• ")
                    plainInline(b.content, names, out)
                }
                is Block.Quote -> {
                    out.append("> ")
                    out.append(plain(b.blocks, names).replace("\n", "\n> "))
                }
                is Block.Code -> out.append(b.code)
            }
        }
        return out.toString()
    }

    private fun plainInline(x: List<Inline>, names: Names, out: StringBuilder) {
        for (i in x) {
            when (i) {
                is Inline.Text -> out.append(i.text)
                Inline.Break -> out.append('\n')
                is Inline.Bold -> plainInline(i.c, names, out)
                is Inline.Italic -> plainInline(i.c, names, out)
                is Inline.Underline -> plainInline(i.c, names, out)
                is Inline.Strike -> plainInline(i.c, names, out)
                is Inline.Spoiler -> out.append("▮▮▮▮")
                is Inline.Code -> out.append(i.text)
                is Inline.Link -> plainInline(i.text, names, out)
                is Inline.User -> out.append("@").append(names.user(i.id))
                is Inline.Role -> out.append("@").append(names.role(i.id))
                is Inline.Channel -> out.append("#").append(names.channel(i.id))
                Inline.Everyone -> out.append("@everyone")
                Inline.Here -> out.append("@here")
                is Inline.Emoji -> out.append(":").append(i.name).append(":")
                is Inline.Timestamp -> out.append("<t:").append(i.secs).append(">")
                is Inline.Command -> out.append("/").append(i.name)
                is Inline.GuildNav -> out.append(i.name)
            }
        }
    }
}
