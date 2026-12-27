package uz.messa.app

import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.messa.app.ui.rich.parseBlocks
import uz.messa.app.ui.rich.parseInline
import uz.messa.app.ui.rich.heading
import uz.messa.app.ui.rich.lines
import uz.messa.app.ui.rich.toggle
import uz.messa.app.ui.rich.placeCells
import uz.messa.app.ui.rich.plain
import uz.messa.app.ui.rich.prettyMath
import uz.messa.app.ui.rich.preview

class RichTest {
    init { TestStrings.install() }

    @Test fun blocks() {
        val b = parseBlocks("# Sarlavha\n\nMatn **qalin**\nikkinchi qator\n\n- [x] bir\n- [ ] ikki\n\n1. a\n2. b\n\n> iqtibos\n> davomi\n\n```kotlin\nval x = 1\n\n# emas\n```\n---\n| A | B |\n|---|:-:|\n| 1 | 2 |\n\n$$ E = mc^2 $$")
        assertEquals(
            listOf("SectionHeading", "Paragraph", "List", "List", "BlockQuote", "Preformatted", "Divider", "Table", "MathematicalExpression"),
            b.map { it.javaClass.simpleName.removePrefix("InputPageBlock") },
        )
        val task = b[2] as TdApi.InputPageBlockList
        assertTrue(task.items[0].hasCheckbox && task.items[0].isChecked); assertFalse(task.items[1].isChecked)
        assertEquals(2, (b[3] as TdApi.InputPageBlockList).items[1].value)
        assertEquals("val x = 1\n\n# emas", (b[5] as TdApi.InputPageBlockPreformatted).text.plain())
        val t = b[7] as TdApi.InputPageBlockTable
        assertEquals(2, t.cells.size); assertTrue(t.cells[0][0].isHeader); assertFalse(t.cells[1][0].isHeader)
        assertTrue(t.cells[1][1].align is TdApi.PageBlockHorizontalAlignmentCenter)
        assertEquals("E = mc^2", (b[8] as TdApi.InputPageBlockMathematicalExpression).expression)
        b.forEach { assertFalse(preview(it) is TdApi.PageBlockUnsupported) }
    }

    @Test fun unterminatedInputDoesNotHang() {
        listOf("```\nabc", "$$\nabc", "**", "[x](", "> ", "|", "| a |\n|---", "- ", "#", "\\", "$", "$$", "``` ", "|---|\n|---|").forEach { parseBlocks(it) }
    }

    @Test fun inline() {
        val t = parseInline("a **b *c*** [d](t.me/x) `e*f*` ~~g~~ ||h||")
        assertTrue(parseInline("**qalin**") is TdApi.RichTextBold)
        assertTrue(parseInline("`k`") is TdApi.RichTextFixed)
        assertEquals("https://t.me/x", ((parseInline("[d](t.me/x)")) as TdApi.RichTextUrl).url)
        assertTrue(t is TdApi.RichTexts)
        // Formatlash bo'lmagan holatlar
        assertTrue(parseInline("2 * 3 * 4") is TdApi.RichTextPlain)
        assertTrue(parseInline("snake_case_name") is TdApi.RichTextPlain)
        assertTrue(parseInline("narxi 5$ va 6$ edi") is TdApi.RichTextPlain)
        assertEquals("*x*", parseInline("\\*x\\*").plain())
    }

    @Test fun math() {
        assertEquals("E = mc²", prettyMath("E = mc^2"))
        assertEquals("a⁄b", prettyMath("\\frac{a}{b}"))
        assertEquals("√x ≤ ∞", prettyMath("\\sqrt{x} \\leq \\infty"))
        assertEquals("∑ₙ xⁿ", prettyMath("\\sum_n x^n"))
        assertEquals("x¹²", prettyMath("x^{12}"))
    }

    @Test fun tableSpans() {
        val (p, cols) = placeCells(listOf(listOf(2 to 1, 1 to 2), listOf(1 to 1, 1 to 1)))
        assertEquals(3, cols)
        assertEquals(listOf(0 to 0, 0 to 2, 1 to 0, 1 to 1), p)
        assertEquals(listOf(0 to 0, 0 to 1, 1 to 1), placeCells(listOf(listOf(1 to 2, 1 to 1), listOf(1 to 1))).first)
    }

    private fun enter(before: String): String {
        val st = androidx.compose.foundation.text.input.TextFieldState(before)
        val e = uz.messa.app.ui.rich.onEnter(before + "\n", before.length)
        return if (e == null) before + "\n" else if (e.insert == null) st.text.substring(0, e.start) else before + "\n" + e.insert
    }

    @Test fun enterContinuesLists() {
        assertEquals("- a\n- ", enter("- a")); assertEquals("- [x] a\n- [ ] ", enter("- [x] a")); assertEquals("9. a\n10. ", enter("9. a")); assertEquals("> a\n> ", enter("> a"))
        // Bo'sh band ro'yxatni tugatadi, kod ichida esa hech narsa qo'shilmaydi
        assertEquals("- a\n", enter("- a\n- ")); assertEquals("```\n- a\n", enter("```\n- a")); assertEquals("oddiy\n", enter("oddiy")); assertEquals("\n", enter(""))
    }

    @Test fun toggles() {
        fun st(s: String, a: Int, b: Int) = androidx.compose.foundation.text.input.TextFieldState(s, androidx.compose.ui.text.TextRange(a, b))
        run {
            st("bir ikki", 4, 8).let { it.toggle("**"); assertEquals("bir **ikki**", it.text.toString()); it.toggle("*"); assertEquals("bir ***ikki***", it.text.toString()); it.toggle("*"); assertEquals("bir **ikki**", it.text.toString()); it.toggle("**"); assertEquals("bir ikki", it.text.toString()) }
            st("a\nb", 0, 3).let { it.lines { i -> "${i + 1}. " }; assertEquals("1. a\n2. b", it.text.toString()); it.lines { "- " }; assertEquals("- a\n- b", it.text.toString()); it.lines { "- " }; assertEquals("a\nb", it.text.toString()) }
            st("x", 1, 1).let { s -> repeat(3) { s.heading() }; assertEquals("### x", s.text.toString()); s.heading(); assertEquals("x", s.text.toString()) }
        }
    }

    @Test fun boldItalic() {
        val b = parseInline("***x***") as TdApi.RichTextBold
        assertEquals("x", (b.text as TdApi.RichTextItalic).text.plain())
    }

    @Test fun newBlocks() {
        val ph = mapOf("photo1" to uz.messa.app.ui.rich.RichPhoto("/a.jpg", 10, 20))
        val b = parseBlocks("matn\n![izoh](photo1)\n::: Bosh\nichi\n\n- a\n:::\n**> uzun\n> davomi\noxiri", ph)
        assertEquals(listOf("InputPageBlockParagraph", "InputPageBlockPhoto", "InputPageBlockDetails", "InputPageBlockExpandableBlockQuote", "InputPageBlockParagraph"), b.map { it.javaClass.simpleName })
        assertEquals(2, (b[2] as TdApi.InputPageBlockDetails).blocks.size)
        // Noma'lum rasm va yopilmagan bo'lim matnni yo'qotmaydi
        assertTrue(parseBlocks("![x](photo9)").single() is TdApi.InputPageBlockParagraph)
        listOf("::: ", ":::", "::: a", "**>", "![](photo1)", "**", "***", "****").forEach { parseBlocks(it, ph); uz.messa.app.ui.rich.pieces(it) }
    }

    @Test fun plainFallback() {
        val f = uz.messa.app.ui.rich.PlainWriter().write(parseBlocks("# Bosh\n\n**a** va [h](t.me/x)\n\n1. b\n2. c\n\n> q\n\n| A | Bir |\n|---|---|\n| 12 | 3 |"))
        assertEquals("Bosh\n\na va h\n1. b\n2. c\nq\nA  │ Bir\n───┼────\n12 │ 3", f.text)
        f.entities.forEach { assertTrue(it.offset >= 0 && it.length > 0 && it.offset + it.length <= f.text.length) }
        assertEquals("Bosh", f.entities.first { it.type is TdApi.TextEntityTypeBold }.let { f.text.substring(it.offset, it.offset + it.length) })
        assertEquals("q", f.entities.single { it.type is TdApi.TextEntityTypeBlockQuote }.let { f.text.substring(it.offset, it.offset + it.length) })
        val long = "a".repeat(3000) + "\n" + "b".repeat(3000)
        val cut = uz.messa.app.ui.rich.splitPoints(long)
        assertEquals(long, cut.joinToString("") { long.substring(it.first, it.last + 1) }); assertTrue(cut.all { it.last - it.first < 4096 }); assertEquals(3001, cut[1].first)
    }

    @Test fun piecesStayInside() {
        val s = "# T\n**q** `k` [a](b.c) ==m==\n```\n**x**\n```\n| a | b |\n|---|---|\n- [ ] z\n**> q"
        val p = uz.messa.app.ui.rich.pieces(s)
        assertTrue(p.all { it.start in 0 until it.end && it.end <= s.length })
        fun of(k: uz.messa.app.ui.rich.Kind) = p.filter { it.kind == k }.map { s.substring(it.start, it.end) }
        assertEquals(listOf("q"), of(uz.messa.app.ui.rich.Kind.Bold)); assertEquals(listOf("k"), of(uz.messa.app.ui.rich.Kind.Code)); assertEquals(listOf("**x**"), of(uz.messa.app.ui.rich.Kind.Block)); assertEquals(listOf("# T"), of(uz.messa.app.ui.rich.Kind.H1))
    }
}
