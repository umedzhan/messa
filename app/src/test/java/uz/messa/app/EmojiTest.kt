package uz.messa.app

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.graphics.Color
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.messa.app.td.Store
import uz.messa.app.ui.common.RichColors
import uz.messa.app.ui.common.richText
import uz.messa.app.ui.emoji.EmojiField
import uz.messa.app.ui.emoji.EmojiSpan
import uz.messa.app.ui.emoji.WebmParser
import uz.messa.app.ui.emoji.previewSpans
import uz.messa.app.ui.emoji.shiftSpans

class EmojiTest {
    init { TestStrings.install() }

    private fun ft(t: String, vararg s: EmojiSpan) = TdApi.FormattedText(t, s.map { TdApi.TextEntity(it.offset, it.length, TdApi.TextEntityTypeCustomEmoji(it.id)) }.toTypedArray())

    @Test fun webmAlphaParsed() {
        val c = WebmParser.parse(javaClass.getResourceAsStream("/alpha.webm")!!.readBytes())
        assertEquals(100, c.width); assertEquals(100, c.height)
        assertEquals(15, c.frames.size)
        assertTrue(c.frames.all { it.alpha != null && it.alpha!!.isNotEmpty() && it.color.isNotEmpty() })
        assertEquals(c.frames.map { it.timeUs }.sorted(), c.frames.map { it.timeUs })
        assertTrue(c.frames[1].timeUs in 30_000..37_000)
    }

    @Test fun brokenWebmFailsCleanly() {
        val d = javaClass.getResourceAsStream("/alpha.webm")!!.readBytes()
        for (n in listOf(0, 1, 3, 50, 200, d.size / 2)) runCatching { WebmParser.parse(d.copyOf(n)) }.exceptionOrNull()?.let { assertTrue("$n: $it", it is java.io.IOException) }
        val r = java.util.Random(1)
        repeat(200) { val x = d.copyOf(); repeat(20) { x[r.nextInt(x.size)] = r.nextInt().toByte() }; runCatching { WebmParser.parse(x) }.exceptionOrNull()?.let { assertTrue("$it", it is java.io.IOException || it is IndexOutOfBoundsException) } }
    }

    @Test fun spansShift() {
        val s = listOf(EmojiSpan(3, 2, 7))
        assertEquals(listOf(EmojiSpan(4, 2, 7)), shiftSpans("ab 😀 x", "Zab 😀 x", s))
        assertEquals(s, shiftSpans("ab 😀 x", "ab 😀 xyz", s))
        assertEquals(emptyList<EmojiSpan>(), shiftSpans("ab 😀 x", "ab  x", s))
        assertEquals(listOf(EmojiSpan(0, 2, 7)), shiftSpans("ab 😀 x", "😀 x", s))
    }

    @Test fun fieldInsertAndTrim() {
        val f = EmojiField(TextFieldState("  hi "))
        f.insert("😀", 5); f.insert("😎", 6)
        assertEquals(listOf(EmojiSpan(5, 2, 5), EmojiSpan(7, 2, 6)), f.spans)
        val t = f.formatted()
        assertEquals("hi 😀😎", t.text)
        assertEquals(listOf(3, 5), t.entities.map { it.offset })
        f.state.edit { replace(0, 0, "X") }
        assertEquals(listOf(6, 8), f.also { it.sync() }.spans.map { it.offset })
        f.state.edit { replace(6, 8, "") }
        f.sync()
        assertEquals(listOf(EmojiSpan(6, 2, 6)), f.spans)
        f.clear(); assertEquals(0, f.spans.size); assertEquals("", f.formatted().text)
    }

    @Test fun textKeepsOffsets() {
        val c = RichColors(Color.Red, Color.Red, Color.Red, Color.Red)
        val t = ft("a 😀 b", EmojiSpan(2, 2, 9))
        val r = richText(t, c, true) {}
        assertEquals("a 😀 b", r.text)
        assertEquals("ce:9", r.getStringAnnotations(0, r.length).single().item)
        val spoiler = TdApi.FormattedText(t.text, t.entities + TdApi.TextEntity(0, 6, TdApi.TextEntityTypeSpoiler()))
        assertEquals(0, richText(spoiler, c, false) {}.getStringAnnotations(0, 6).size)
    }

    @Test fun previewOffset() {
        val (p, s) = Store().previewSpans(TdApi.MessagePhoto().apply { caption = ft("x 😀", EmojiSpan(2, 2, 4)) })
        assertEquals("😀", p.substring(s[0].offset, s[0].end))
    }
}
