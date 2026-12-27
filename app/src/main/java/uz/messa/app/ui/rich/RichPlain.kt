package uz.messa.app.ui.rich

import org.drinkless.tdlib.TdApi

/** Rich bloklarni oddiy xabar matniga o'giradi: Premium bo'lmaganda ham formatlash saqlanadi (jadval - bir xil enli matn). */
class PlainWriter {
    private val sb = StringBuilder()
    private val ents = ArrayList<TdApi.TextEntity>()
    private var quote = false

    fun write(blocks: List<TdApi.InputPageBlock>): TdApi.FormattedText {
        blocks(blocks)
        val s = sb.toString().trimEnd()
        return TdApi.FormattedText(s, ents.filter { it.offset < s.length }.map { TdApi.TextEntity(it.offset, minOf(it.length, s.length - it.offset), it.type) }.toTypedArray())
    }

    private fun blocks(l: List<TdApi.InputPageBlock>) = l.forEachIndexed { i, b -> if (i > 0) sb.append(if (b is TdApi.InputPageBlockParagraph || b is TdApi.InputPageBlockSectionHeading) "\n\n" else "\n"); block(b) }

    private fun span(type: TdApi.TextEntityType?, f: () -> Unit) { val s = sb.length; f(); if (type != null && sb.length > s) ents += TdApi.TextEntity(s, sb.length - s, type) }

    /** Iqtibos ichida iqtibos bo'lmaydi - ichkisi oddiy matn bo'lib qoladi. */
    private fun quoted(type: TdApi.TextEntityType, f: () -> Unit) { if (quote) f() else { quote = true; span(type, f); quote = false } }

    private fun block(b: TdApi.InputPageBlock) {
        when (b) {
            is TdApi.InputPageBlockSectionHeading -> span(TdApi.TextEntityTypeBold()) { rich(b.text) }
            is TdApi.InputPageBlockParagraph -> rich(b.text)
            is TdApi.InputPageBlockPreformatted -> span(if (b.language.isNullOrEmpty()) TdApi.TextEntityTypePre() else TdApi.TextEntityTypePreCode(b.language)) { sb.append(b.text.plain()) }
            is TdApi.InputPageBlockDivider -> sb.append("— — —")
            is TdApi.InputPageBlockMathematicalExpression -> span(TdApi.TextEntityTypeCode()) { sb.append(prettyMath(b.expression)) }
            is TdApi.InputPageBlockBlockQuote -> quoted(TdApi.TextEntityTypeBlockQuote()) { blocks(b.blocks.toList()) }
            is TdApi.InputPageBlockExpandableBlockQuote -> quoted(TdApi.TextEntityTypeExpandableBlockQuote()) { blocks(b.blocks.toList()) }
            is TdApi.InputPageBlockDetails -> { span(TdApi.TextEntityTypeBold()) { rich(b.header) }; sb.append('\n'); quoted(TdApi.TextEntityTypeExpandableBlockQuote()) { blocks(b.blocks.toList()) } }
            is TdApi.InputPageBlockList -> b.items.forEachIndexed { i, x ->
                if (i > 0) sb.append('\n')
                sb.append(if (x.hasCheckbox) (if (x.isChecked) "☑ " else "☐ ") else if (x.value > 0) "${x.value}. " else "• ")
                blocks(x.blocks.toList())
            }
            is TdApi.InputPageBlockTable -> span(TdApi.TextEntityTypePre()) { sb.append(table(b)) }
            else -> Unit
        }
    }

    private fun table(b: TdApi.InputPageBlockTable): String {
        val rows = b.cells.map { r -> r.map { it.text.plain() } }
        val w = List(rows.maxOf { it.size }) { k -> rows.maxOf { it.getOrElse(k) { "" }.length } }
        val lines = rows.map { r -> w.indices.joinToString(" │ ") { k -> r.getOrElse(k) { "" }.padEnd(w[k]) }.trimEnd() }
        return (listOf(lines.first(), w.joinToString("─┼─") { "─".repeat(it) }) + lines.drop(1)).joinToString("\n")
    }

    private fun rich(t: TdApi.RichText?) {
        when (t) {
            null -> Unit
            is TdApi.RichTexts -> t.texts.forEach { rich(it) }
            is TdApi.RichTextBold -> span(TdApi.TextEntityTypeBold()) { rich(t.text) }
            is TdApi.RichTextItalic -> span(TdApi.TextEntityTypeItalic()) { rich(t.text) }
            is TdApi.RichTextUnderline -> span(TdApi.TextEntityTypeUnderline()) { rich(t.text) }
            is TdApi.RichTextMarked -> span(TdApi.TextEntityTypeBold()) { rich(t.text) }
            is TdApi.RichTextStrikethrough -> span(TdApi.TextEntityTypeStrikethrough()) { rich(t.text) }
            is TdApi.RichTextSpoiler -> span(TdApi.TextEntityTypeSpoiler()) { rich(t.text) }
            is TdApi.RichTextFixed -> span(TdApi.TextEntityTypeCode()) { rich(t.text) }
            is TdApi.RichTextMathematicalExpression -> span(TdApi.TextEntityTypeCode()) { sb.append(prettyMath(t.expression)) }
            is TdApi.RichTextUrl -> span(TdApi.TextEntityTypeTextUrl(t.url)) { rich(t.text) }
            else -> sb.append(t.plain())
        }
    }
}

/** 4096 belgidan oshsa bo'laklar chegarasi: iloji bo'lsa qator oxirida. */
fun splitPoints(s: String, max: Int = 4096): List<IntRange> {
    val out = ArrayList<IntRange>(); var i = 0
    while (i < s.length) {
        var e = minOf(i + max, s.length)
        if (e < s.length) s.lastIndexOf('\n', e - 1).takeIf { it > i + max / 2 }?.let { e = it + 1 }
        out += i until e; i = e
    }
    return out
}
