package uz.messa.app

import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.messa.app.ui.rich.parseBlocks
import uz.messa.app.ui.rich.parseInline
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
}
