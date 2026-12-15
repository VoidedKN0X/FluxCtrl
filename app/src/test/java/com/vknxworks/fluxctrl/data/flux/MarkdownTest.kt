package com.vknxworks.fluxctrl.data.flux

import com.vknxworks.fluxctrl.data.flux.Inline.Bold
import com.vknxworks.fluxctrl.data.flux.Inline.Break
import com.vknxworks.fluxctrl.data.flux.Inline.Channel
import com.vknxworks.fluxctrl.data.flux.Inline.Code
import com.vknxworks.fluxctrl.data.flux.Inline.Command
import com.vknxworks.fluxctrl.data.flux.Inline.Emoji
import com.vknxworks.fluxctrl.data.flux.Inline.Everyone
import com.vknxworks.fluxctrl.data.flux.Inline.GuildNav
import com.vknxworks.fluxctrl.data.flux.Inline.Here
import com.vknxworks.fluxctrl.data.flux.Inline.Italic
import com.vknxworks.fluxctrl.data.flux.Inline.Link
import com.vknxworks.fluxctrl.data.flux.Inline.Role
import com.vknxworks.fluxctrl.data.flux.Inline.Spoiler
import com.vknxworks.fluxctrl.data.flux.Inline.Strike
import com.vknxworks.fluxctrl.data.flux.Inline.Timestamp
import com.vknxworks.fluxctrl.data.flux.Inline.Underline
import com.vknxworks.fluxctrl.data.flux.Inline.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The vectors of FluxCtrl for Linux's markdown.rs tests. */
class MarkdownTest {
    private fun t(s: String) = Inline.Text(s)
    private fun p(s: String) = Markdown.parseInline(s)

    @Test
    fun emphasis() {
        assertEquals(listOf(Bold(listOf(t("bold"))), t(" and "), Italic(listOf(t("it"))), t(" and "), Underline(listOf(t("u"))), t(" "), Strike(listOf(t("s")))), p("**bold** and *it* and __u__ ~~s~~"))
        assertEquals(listOf(Bold(listOf(Italic(listOf(t("both")))))), p("***both***"))
        assertEquals(listOf(Italic(listOf(t("under"))), t(" score")), p("_under_ score"))
        assertEquals(listOf(t("snake_case_name")), p("snake_case_name"))
        assertEquals(listOf(t("2 * 3 = 6")), p("2 * 3 = 6"))
        assertEquals(listOf(t("**unclosed")), p("**unclosed"))
        assertEquals(listOf(Underline(listOf(Bold(listOf(t("nested")))))), p("__**nested**__"))
    }

    @Test
    fun escapesAndCode() {
        assertEquals(listOf(t("*not*")), p("\\*not\\*"))
        assertEquals(listOf(Code("a **b**")), p("`a **b**`"))
        assertEquals(listOf(Code("a ` b")), p("``a ` b``"))
        assertEquals(listOf(Code("`x`")), p("`` `x` ``"))
    }

    @Test
    fun spoilersAndLinks() {
        assertEquals(listOf(Spoiler(listOf(t("secret "), Bold(listOf(t("x")))))), p("||secret **x**||"))
        assertEquals(
            listOf(t("see "), Link("https://example.org/a_(b)", listOf(t("https://example.org/a_(b)")), false), t(". ok")),
            p("see https://example.org/a_(b). ok"),
        )
        assertEquals(listOf(Link("https://docs.example.org", listOf(t("the docs")), true)), p("[the docs](https://docs.example.org)"))
        assertEquals(listOf(Link("https://x.example", listOf(t("https://x.example")), false)), p("<https://x.example>"))
        assertEquals(listOf(t("[no](javascript:alert(1))")), p("[no](javascript:alert(1))"))
    }

    @Test
    fun mentionsEmojiTimestamps() {
        assertEquals(listOf(User(123), t(" "), User(45), t(" "), Role(6), t(" "), Channel(7), t(" "), Everyone, t(" "), Here), p("<@123> <@!45> <@&6> <#7> @everyone @here"))
        assertEquals(listOf(Emoji("blob", 99, false), Emoji("dance", 100, true)), p("<:blob:99><a:dance:100>"))
        assertEquals(listOf(Timestamp(1700000000, 'R'), t(" "), Timestamp(1700000000, 'f')), p("<t:1700000000:R> <t:1700000000>"))
        assertEquals(listOf(Command("ping", 42), t(" "), Command("role add", 43)), p("</ping:42> </role add:43>"))
        assertEquals(listOf(t("<not a mention>")), p("<not a mention>"))
        assertEquals(listOf(GuildNav("customize")), p("<id:customize>"))
    }

    @Test
    fun blocks() {
        val b = Markdown.parse("# Title\nline one\nline two\n> quoted\n> more\n-# small\n- item\n  - deeper\n1. first\n```rust\nfn main() {}\n```after")
        assertEquals(Block.Heading(1, listOf(t("Title"))), b[0])
        assertEquals(Block.Text(listOf(t("line one"), Break, t("line two"))), b[1])
        assertEquals(Block.Quote(listOf(Block.Text(listOf(t("quoted"), Break, t("more"))))), b[2])
        assertEquals(Block.Subtext(listOf(t("small"))), b[3])
        assertEquals(Block.Item(null, 0, listOf(t("item"))), b[4])
        assertEquals(Block.Item(null, 1, listOf(t("deeper"))), b[5])
        assertEquals(Block.Item(1, 0, listOf(t("first"))), b[6])
        assertEquals(Block.Code("rust", "fn main() {}"), b[7])
        assertEquals(Block.Text(listOf(t("after"))), b[8])
        assertEquals(listOf(Block.Quote(listOf(Block.Text(listOf(t("all"), Break, t("of this")))))), Markdown.parse(">>> all\nof this"))
        assertEquals(listOf(Block.Text(listOf(t("inline "))), Block.Code(null, "code"), Block.Text(listOf(t(" here")))), Markdown.parse("inline ```code``` here"))
        assertEquals(listOf(Block.Text(listOf(t("#notaheading")))), Markdown.parse("#notaheading"))
        assertEquals(listOf(Block.Code(null, "only one line")), Markdown.parse("```\nonly one line```"))
    }

    @Test
    fun emojiOnlyAndPlain() {
        assertEquals(2, Markdown.emojiOnly(Markdown.parse("👍🏽 🎉")))
        assertEquals(2, Markdown.emojiOnly(Markdown.parse("<:a1:1><:b2:2>")))
        assertNull(Markdown.emojiOnly(Markdown.parse("hi 👋")))
        assertNull(Markdown.emojiOnly(Markdown.parse("6")))
        assertEquals(1, Markdown.emojiOnly(Markdown.parse("1️⃣")))
        val names = object : Names {
            override fun user(id: Long) = "Alex"
            override fun role(id: Long) = "mods"
            override fun channel(id: Long) = "general"
        }
        assertEquals("hey @Alex in #general ▮▮▮▮", Markdown.plain(Markdown.parse("**hey** <@1> in <#2> ||spoiler||"), names))
    }

    @Test
    fun surrogatePairsStayWhole() {
        // Emoji outside the BMP are one piece of text, not broken halves.
        assertEquals(listOf(t("a 😀 b")), p("a 😀 b"))
        assertEquals(listOf(Italic(listOf(t("😀"))), t(" x")), p("*😀* x"))
    }
}
