package uz.messa.app.ui.rich

import uz.messa.app.i18n.t
import uz.messa.app.R
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em
import org.drinkless.tdlib.TdApi
import uz.messa.app.ui.common.Link
import uz.messa.app.ui.common.RichColors
import uz.messa.app.ui.emoji.emojiKey

/** Formatlashsiz matn: ro'yxat, bildirishnoma, nusxalash uchun. */
fun TdApi.RichText?.plain(): String = when (this) {
    null -> ""
    is TdApi.RichTextPlain -> text
    is TdApi.RichTexts -> texts.joinToString("") { it.plain() }
    is TdApi.RichTextBold -> text.plain()
    is TdApi.RichTextItalic -> text.plain()
    is TdApi.RichTextUnderline -> text.plain()
    is TdApi.RichTextStrikethrough -> text.plain()
    is TdApi.RichTextSpoiler -> text.plain()
    is TdApi.RichTextSubscript -> text.plain()
    is TdApi.RichTextSuperscript -> text.plain()
    is TdApi.RichTextMarked -> text.plain()
    is TdApi.RichTextDateTime -> text.plain()
    is TdApi.RichTextMention -> text.plain()
    is TdApi.RichTextHashtag -> text.plain()
    is TdApi.RichTextCashtag -> text.plain()
    is TdApi.RichTextBankCardNumber -> text.plain()
    is TdApi.RichTextTonAddress -> text.plain()
    is TdApi.RichTextBotCommand -> text.plain()
    is TdApi.RichTextFixed -> text.plain()
    is TdApi.RichTextMentionName -> text.plain()
    is TdApi.RichTextUrl -> text.plain()
    is TdApi.RichTextEmailAddress -> text.plain()
    is TdApi.RichTextPhoneNumber -> text.plain()
    is TdApi.RichTextCustomEmoji -> alternativeText
    is TdApi.RichTextMathematicalExpression -> prettyMath(expression)
    is TdApi.RichTextButton -> button.text.plain()
    is TdApi.RichTextDiff -> text.plain()
    is TdApi.RichTextReference -> text.plain()
    is TdApi.RichTextReferenceLink -> text.plain()
    is TdApi.RichTextAnchorLink -> text.plain()
    else -> ""
}

fun TdApi.PageBlock.plain(): String = when (this) {
    is TdApi.PageBlockTitle -> title.plain()
    is TdApi.PageBlockSubtitle -> subtitle.plain()
    is TdApi.PageBlockAuthorDate -> author.plain()
    is TdApi.PageBlockHeader -> header.plain()
    is TdApi.PageBlockSubheader -> subheader.plain()
    is TdApi.PageBlockSectionHeading -> text.plain()
    is TdApi.PageBlockKicker -> kicker.plain()
    is TdApi.PageBlockParagraph -> text.plain()
    is TdApi.PageBlockPreformatted -> text.plain()
    is TdApi.PageBlockFooter -> footer.plain()
    is TdApi.PageBlockMathematicalExpression -> prettyMath(expression)
    is TdApi.PageBlockList -> items.joinToString("\n") { i -> (if (i.hasCheckbox) (if (i.isChecked) "☑ " else "☐ ") else "${i.label.ifEmpty { "•" }} ") + plainOf(i.blocks) }
    is TdApi.PageBlockBlockQuote -> plainOf(blocks)
    is TdApi.PageBlockExpandableBlockQuote -> plainOf(blocks)
    is TdApi.PageBlockPullQuote -> text.plain()
    is TdApi.PageBlockAnimation -> "GIF"
    is TdApi.PageBlockAudio -> "🎵 ${audio.title}"
    is TdApi.PageBlockDocument -> "📎 ${document.fileName}"
    is TdApi.PageBlockPhoto -> caption?.text.plain().ifEmpty { t(R.string.photo) }
    is TdApi.PageBlockVideo -> caption?.text.plain().ifEmpty { t(R.string.video) }
    is TdApi.PageBlockVoiceNote -> t(R.string.voice_message)
    is TdApi.PageBlockCover -> cover.plain()
    is TdApi.PageBlockEmbeddedPost -> plainOf(blocks)
    is TdApi.PageBlockCollage -> plainOf(blocks)
    is TdApi.PageBlockSlideshow -> plainOf(blocks)
    is TdApi.PageBlockChatLink -> title
    is TdApi.PageBlockTable -> cells.joinToString("\n") { r -> r.joinToString(" | ") { it.text.plain() } }
    is TdApi.PageBlockDetails -> header.plain() + "\n" + plainOf(blocks)
    is TdApi.PageBlockMap -> t(R.string.location)
    is TdApi.PageBlockEmbedded -> url
    else -> ""
}

fun plainOf(b: Array<TdApi.PageBlock>): String = b.map { it.plain() }.filter { it.isNotBlank() }.joinToString("\n")
fun TdApi.RichMessage.plain(): String = plainOf(blocks)

/** [RichText] daraxtini AnnotatedString'ga yig'adi. */
class RichBuilder(private val colors: RichColors, private val marked: Color, private val added: Color, private val revealed: Boolean, private val onLink: (Link) -> Unit, private val onButton: (TdApi.InlineButton) -> Unit) {
    val emojis = HashMap<String, Long>()
    /** Matn ichidagi kichik rasmlar (RichTextIcon). */
    val icons = HashMap<String, TdApi.RichTextIcon>()
    /** Matn ichidagi formulalar: kalit -> LaTeX manbasi. */
    val maths = HashMap<String, String>()
    private var links = 0

    fun build(t: TdApi.RichText): AnnotatedString = AnnotatedString.Builder().also { it.add(t) }.toAnnotatedString()

    private fun AnnotatedString.Builder.styled(s: SpanStyle, t: TdApi.RichText) { pushStyle(s); add(t); pop() }
    private fun AnnotatedString.Builder.link(l: Link, t: TdApi.RichText, s: SpanStyle = SpanStyle(colors.link)) {
        pushLink(LinkAnnotation.Clickable("r${links++}", TextLinkStyles(s)) { onLink(l) }); add(t); pop()
    }

    private fun AnnotatedString.Builder.add(t: TdApi.RichText?) {
        when (t) {
            null -> Unit
            is TdApi.RichTextPlain -> append(t.text)
            is TdApi.RichTexts -> t.texts.forEach { add(it) }
            is TdApi.RichTextBold -> styled(SpanStyle(fontWeight = FontWeight.Bold), t.text)
            is TdApi.RichTextItalic -> styled(SpanStyle(fontStyle = FontStyle.Italic), t.text)
            is TdApi.RichTextUnderline -> styled(SpanStyle(textDecoration = TextDecoration.Underline), t.text)
            is TdApi.RichTextStrikethrough -> styled(SpanStyle(textDecoration = TextDecoration.LineThrough), t.text)
            is TdApi.RichTextSpoiler -> if (revealed) add(t.text) else link(Link.Spoiler, TdApi.RichTextPlain(t.text.plain()), SpanStyle(color = Color.Transparent, background = colors.spoiler))
            is TdApi.RichTextSubscript -> styled(SpanStyle(baselineShift = BaselineShift.Subscript, fontSize = .75.em), t.text)
            is TdApi.RichTextSuperscript -> styled(SpanStyle(baselineShift = BaselineShift.Superscript, fontSize = .75.em), t.text)
            is TdApi.RichTextMarked -> styled(SpanStyle(background = marked), t.text)
            is TdApi.RichTextDateTime -> styled(SpanStyle(color = colors.link), t.text)
            is TdApi.RichTextMention -> link(Link.Mention(t.username), t.text)
            is TdApi.RichTextMentionName -> link(Link.User(t.userId), t.text)
            is TdApi.RichTextHashtag -> link(Link.Hashtag(t.hashtag), t.text)
            is TdApi.RichTextCashtag -> link(Link.Hashtag(t.cashtag), t.text)
            is TdApi.RichTextBankCardNumber -> link(Link.Copy(t.bankCardNumber), t.text)
            is TdApi.RichTextTonAddress -> link(Link.Copy(t.address), t.text)
            is TdApi.RichTextBotCommand -> link(Link.Command(t.botCommand), t.text)
            is TdApi.RichTextFixed -> link(Link.Copy(t.text.plain()), t.text, SpanStyle(fontFamily = FontFamily.Monospace, background = colors.codeBg))
            is TdApi.RichTextUrl -> link(Link.Url(t.url), t.text)
            is TdApi.RichTextEmailAddress -> link(Link.Email(t.emailAddress), t.text)
            is TdApi.RichTextPhoneNumber -> link(Link.Phone(t.phoneNumber), t.text)
            is TdApi.RichTextCustomEmoji -> { val id = emojiKey(t.customEmojiId); emojis[id] = t.customEmojiId; appendInlineContent(id, t.alternativeText.ifEmpty { "□" }) }
            is TdApi.RichTextIcon -> { val id = "ri:${t.document.document.id}"; icons[id] = t; appendInlineContent(id, "□") }
            is TdApi.RichTextMathematicalExpression -> { val id = "rm:${maths.size}"; maths[id] = t.expression; appendInlineContent(id, prettyMath(t.expression)) }
            is TdApi.RichTextButton -> { pushLink(LinkAnnotation.Clickable("b${links++}", TextLinkStyles(SpanStyle(colors.link, fontWeight = FontWeight.Bold))) { onButton(t.button) }); add(t.button.text); pop() }
            is TdApi.RichTextDiff -> {
                if (t.oldText != null && t.oldText.plain().isNotEmpty()) styled(SpanStyle(color = colors.quote, textDecoration = TextDecoration.LineThrough), t.oldText)
                styled(SpanStyle(background = added), t.text)
            }
            is TdApi.RichTextReference -> add(t.text)
            is TdApi.RichTextReferenceLink -> link(Link.Url(t.url), t.text)
            is TdApi.RichTextAnchorLink -> if (t.url.startsWith("http")) link(Link.Url(t.url), t.text) else styled(SpanStyle(colors.link), t.text)
            else -> Unit
        }
    }
}

private val MATH get() = listOf(
    "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ", "epsilon" to "ε", "varepsilon" to "ε", "zeta" to "ζ", "eta" to "η", "theta" to "θ", "lambda" to "λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ", "pi" to "π", "rho" to "ρ",
    "sigma" to "σ", "tau" to "τ", "phi" to "φ", "varphi" to "φ", "chi" to "χ", "psi" to "ψ", "omega" to "ω", "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ", "Pi" to "Π", "Sigma" to "Σ", "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω",
    "times" to "×", "cdot" to "·", "cdots" to "⋯", "ldots" to "…", "dots" to "…", "div" to "÷", "pm" to "±", "mp" to "∓", "leq" to "≤", "le" to "≤", "geq" to "≥", "ge" to "≥", "neq" to "≠", "ne" to "≠", "approx" to "≈", "equiv" to "≡", "sim" to "∼",
    "infty" to "∞", "sum" to "∑", "prod" to "∏", "int" to "∫", "partial" to "∂", "nabla" to "∇", "to" to "→", "rightarrow" to "→", "Rightarrow" to "⇒", "leftarrow" to "←", "iff" to "⇔", "in" to "∈", "notin" to "∉", "subset" to "⊂", "subseteq" to "⊆",
    "cup" to "∪", "cap" to "∩", "forall" to "∀", "exists" to "∃", "emptyset" to "∅", "angle" to "∠", "degree" to "°", "circ" to "∘", "hbar" to "ℏ", "ell" to "ℓ", "Re" to "ℜ", "Im" to "ℑ", "quad" to "  ", "qquad" to "    ", "left" to "", "right" to "", "displaystyle" to "", "lim" to "lim", "sin" to "sin", "cos" to "cos", "tan" to "tan", "log" to "log", "ln" to "ln",
).sortedByDescending { it.first.length }
private const val SUP_FROM = "0123456789+-=()niabcdetx"
private const val SUP_TO = "⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻⁼⁽⁾ⁿⁱᵃᵇᶜᵈᵉᵗˣ"
private const val SUB_FROM = "0123456789+-=()aeoxijnkmt"
private const val SUB_TO = "₀₁₂₃₄₅₆₇₈₉₊₋₌₍₎ₐₑₒₓᵢⱼₙₖₘₜ"

/** LaTeX'ning keng tarqalgan qismini Unicode'ga o'giradi (to'liq LaTeX dvigateli emas). */
fun prettyMath(src: String): String {
    var s = src.trim()
    val frac = Regex("""\\[dt]?frac\s*\{([^{}]*)\}\s*\{([^{}]*)\}""")
    val sqrt = Regex("""\\sqrt\s*\{([^{}]*)\}""")
    val wrap = Regex("""\\(?:text|mathrm|mathbf|mathbb|mathcal|operatorname|vec|hat|bar|overline|boxed)\s*\{([^{}]*)\}""")
    fun part(x: String) = if (x.length <= 1 || x.all { it.isLetterOrDigit() }) x else "($x)"
    repeat(6) {
        s = wrap.replace(s) { it.groupValues[1] }
        s = sqrt.replace(s) { "√" + part(it.groupValues[1]) }
        s = frac.replace(s) { part(it.groupValues[1]) + "⁄" + part(it.groupValues[2]) }
    }
    for ((k, v) in MATH) s = Regex("""\\$k(?![A-Za-z])""").replace(s, Regex.escapeReplacement(v))
    fun script(m: String, from: String, to: String, mark: String): String = if (m.all { it in from }) m.map { to[from.indexOf(it)] }.joinToString("") else mark + part(m)
    s = Regex("""\^\{([^{}]*)\}|\^(.)""").replace(s) { m -> script(m.groupValues[1].ifEmpty { m.groupValues[2] }, SUP_FROM, SUP_TO, "^") }
    s = Regex("""_\{([^{}]*)\}|_(.)""").replace(s) { m -> script(m.groupValues[1].ifEmpty { m.groupValues[2] }, SUB_FROM, SUB_TO, "_") }
    return s.replace("\\\\", "\n").replace(Regex("""\\[,;:! ]"""), " ").replace("{", "").replace("}", "").replace("&", "").replace("\\", "")
}

// ---------- Yuborish: Markdown ko'rinishidagi matndan bloklar ----------

private val RULE = Regex("""^\s*([-*_])(\s*\1){2,}\s*$""")
private val HEAD = Regex("""^(#{1,6})\s+(.+)$""")
private val TASK = Regex("""^\s*[-*+]\s+\[([ xX])]\s+(.*)$""")
private val BULLET = Regex("""^\s*[-*+]\s+(.*)$""")
private val NUMBER = Regex("""^\s*(\d{1,9})[.)]\s+(.*)$""")
private val TABLE_SEP = Regex("""^\s*\|?\s*:?-+:?\s*(\|\s*:?-+:?\s*)*\|?\s*$""")

private val DETAILS = Regex("""^:::\s+(\S.*)$""")
private val PHOTO = Regex("""^!\[([^\]\n]*)]\(([^)\s]+)\)\s*$""")

/** Muharrirga qo'shilgan rasm; matnda ![izoh](kalit) qatori bilan turadi. */
data class RichPhoto(val path: String, val width: Int, val height: Int)

fun parseBlocks(src: String, photos: Map<String, RichPhoto> = emptyMap()): List<TdApi.InputPageBlock> {
    val lines = src.replace("\r\n", "\n").split('\n')
    val out = ArrayList<TdApi.InputPageBlock>()
    var i = 0
    fun para(t: String): TdApi.InputPageBlock = TdApi.InputPageBlockParagraph(parseInline(t))
    fun special(l: String) = l.isBlank() || l.startsWith("```") || l.startsWith(">") || l.startsWith("**>") || DETAILS.matches(l) || PHOTO.find(l)?.let { it.groupValues[2] in photos } == true || l.trim().startsWith("$$") || RULE.matches(l) || HEAD.matches(l) || BULLET.matches(l) || NUMBER.matches(l)
    while (i < lines.size) {
        val l = lines[i]
        when {
            l.isBlank() -> i++
            l.startsWith("```") -> {
                val lang = l.drop(3).trim(); val b = ArrayList<String>(); i++
                while (i < lines.size && !lines[i].startsWith("```")) b += lines[i++]
                i++
                out += TdApi.InputPageBlockPreformatted(TdApi.RichTextPlain(b.joinToString("\n")), lang)
            }
            l.trim().startsWith("$$") -> {
                val first = l.trim().removePrefix("$$")
                if (first.endsWith("$$") && first.length > 2) { out += TdApi.InputPageBlockMathematicalExpression(first.removeSuffix("$$").trim()); i++ }
                else {
                    val b = arrayListOf(first); i++
                    while (i < lines.size && !lines[i].trim().endsWith("$$")) b += lines[i++]
                    if (i < lines.size) b += lines[i++].trim().removeSuffix("$$")
                    out += TdApi.InputPageBlockMathematicalExpression(b.joinToString("\n").trim())
                }
            }
            RULE.matches(l) -> { out += TdApi.InputPageBlockDivider(); i++ }
            HEAD.matches(l) -> { val m = HEAD.find(l)!!; out += TdApi.InputPageBlockSectionHeading(parseInline(m.groupValues[2].trim()), m.groupValues[1].length); i++ }
            PHOTO.find(l)?.let { it.groupValues[2] in photos } == true -> {
                val m = PHOTO.find(l)!!; val p = photos.getValue(m.groupValues[2]); i++
                out += TdApi.InputPageBlockPhoto(TdApi.InputPhoto(TdApi.InputFileLocal(p.path), null, null, IntArray(0), p.width, p.height), TdApi.PageBlockCaption(parseInline(m.groupValues[1]), TdApi.RichTextPlain("")), false)
            }
            DETAILS.matches(l) -> {
                val head = DETAILS.find(l)!!.groupValues[1].trim(); val b = ArrayList<String>(); i++
                while (i < lines.size && lines[i].trim() != ":::") b += lines[i++]
                i++
                out += TdApi.InputPageBlockDetails(parseInline(head), parseBlocks(b.joinToString("\n")).toTypedArray(), false)
            }
            // Yig'iladigan iqtibos: birinchi qatori "**>" bilan boshlanadi (Bot API'dagi kabi)
            l.startsWith("**>") -> {
                val b = arrayListOf(l.removePrefix("**>").removePrefix(" ")); i++
                while (i < lines.size && lines[i].startsWith(">")) b += lines[i++].removePrefix(">").removePrefix(" ")
                out += TdApi.InputPageBlockExpandableBlockQuote(parseBlocks(b.joinToString("\n")).toTypedArray(), null)
            }
            l.startsWith(">") -> {
                val b = ArrayList<String>()
                while (i < lines.size && lines[i].startsWith(">")) b += lines[i++].removePrefix(">").removePrefix(" ")
                out += TdApi.InputPageBlockBlockQuote(parseBlocks(b.joinToString("\n")).toTypedArray(), null)
            }
            BULLET.matches(l) || NUMBER.matches(l) -> {
                val numbered = NUMBER.matches(l)
                val items = ArrayList<TdApi.InputPageBlockListItem>()
                while (i < lines.size && (if (numbered) NUMBER.matches(lines[i]) else BULLET.matches(lines[i]))) {
                    val x = lines[i++]
                    val t = TASK.find(x)
                    items += when {
                        t != null -> TdApi.InputPageBlockListItem(arrayOf(para(t.groupValues[2])), true, t.groupValues[1] != " ", 0, "")
                        numbered -> NUMBER.find(x)!!.let { TdApi.InputPageBlockListItem(arrayOf(para(it.groupValues[2])), false, false, it.groupValues[1].toInt(), "1") }
                        else -> TdApi.InputPageBlockListItem(arrayOf(para(BULLET.find(x)!!.groupValues[1])), false, false, 0, "")
                    }
                }
                out += TdApi.InputPageBlockList(items.toTypedArray())
            }
            l.contains('|') && i + 1 < lines.size && lines[i + 1].contains('-') && lines[i + 1].contains('|') && TABLE_SEP.matches(lines[i + 1]) -> {
                fun split(x: String) = x.trim().removePrefix("|").removeSuffix("|").split('|').map { it.trim() }
                val head = split(l)
                val align = split(lines[i + 1]).map { if (it.startsWith(":") && it.endsWith(":")) TdApi.PageBlockHorizontalAlignmentCenter() else if (it.endsWith(":")) TdApi.PageBlockHorizontalAlignmentRight() else TdApi.PageBlockHorizontalAlignmentLeft() }
                val rows = arrayListOf(head); i += 2
                while (i < lines.size && lines[i].contains('|') && lines[i].isNotBlank()) rows += split(lines[i++])
                out += TdApi.InputPageBlockTable(
                    TdApi.RichTextPlain(""),
                    rows.mapIndexed { n, r -> Array(head.size) { k -> TdApi.PageBlockTableCell(parseInline(r.getOrElse(k) { "" }), n == 0, 1, 1, align.getOrElse(k) { TdApi.PageBlockHorizontalAlignmentLeft() }, TdApi.PageBlockVerticalAlignmentMiddle()) } }.toTypedArray(),
                    true, true, false,
                )
            }
            else -> {
                val b = arrayListOf(l); i++
                while (i < lines.size && !special(lines[i])) b += lines[i++]
                out += para(b.joinToString("\n"))
            }
        }
    }
    return out
}

/** Muharrirdagi matn bo'lagining turi: ko'rinishi [RichSource] da belgilanadi. */
enum class Kind { Syntax, H1, H2, H3, Bold, Italic, Underline, Strike, Spoiler, Marked, Code, Math, Link, Quote, Block, Photo }

internal class Mark(val open: String, val kind: Kind, val make: (String) -> TdApi.RichText)

private val MARKS = listOf(
    Mark("`", Kind.Code) { TdApi.RichTextFixed(TdApi.RichTextPlain(it)) },
    Mark("$", Kind.Math) { TdApi.RichTextMathematicalExpression(it) },
    Mark("**", Kind.Bold) { TdApi.RichTextBold(parseInline(it)) },
    Mark("__", Kind.Underline) { TdApi.RichTextUnderline(parseInline(it)) },
    Mark("~~", Kind.Strike) { TdApi.RichTextStrikethrough(parseInline(it)) },
    Mark("||", Kind.Spoiler) { TdApi.RichTextSpoiler(parseInline(it)) },
    Mark("==", Kind.Marked) { TdApi.RichTextMarked(parseInline(it)) },
    Mark("*", Kind.Italic) { TdApi.RichTextItalic(parseInline(it)) },
    Mark("_", Kind.Italic) { TdApi.RichTextItalic(parseInline(it)) },
)

/** [i] da ochilgan belgi va yopuvchisining o'rni. Yuborish ham, muharrirdagi bo'yash ham shu qoidadan foydalanadi. */
internal fun markAt(src: String, i: Int): Pair<Mark, Int>? {
    for (m in MARKS) {
        if (!src.startsWith(m.open, i)) continue
        val s = i + m.open.length
        var e = src.indexOf(m.open, s)
        // "***x***": tashqi yopuvchi belgilarning oxirgisi
        if (e > 0 && m.open.length == 2) while (src.getOrNull(e + 2) == m.open[0]) e++
        // Ochuvchi belgidan keyin va yopuvchidan oldin bo'shliq bo'lsa, bu formatlash emas (masalan "2 * 3 * 4", "5$ va 6$")
        if (e <= s || src[s].isWhitespace() || src[e - 1].isWhitespace()) continue
        if ((m.open == "_" || m.open == "$") && (i > 0 && src[i - 1].isLetterOrDigit() || e + 1 < src.length && src[e + 1].isLetterOrDigit())) continue
        return m to e
    }
    return null
}
internal val LINK = Regex("""^\[([^\]\n]+)]\(([^)\s]+)\)""")

fun parseInline(src: String): TdApi.RichText {
    val out = ArrayList<TdApi.RichText>()
    val buf = StringBuilder()
    fun flush() { if (buf.isNotEmpty()) { out += TdApi.RichTextPlain(buf.toString()); buf.clear() } }
    var i = 0
    next@ while (i < src.length) {
        if (src[i] == '\\' && i + 1 < src.length && !src[i + 1].isLetterOrDigit()) { buf.append(src[i + 1]); i += 2; continue }
        if (src[i] == '[') LINK.find(src.substring(i))?.let { m ->
            flush(); out += TdApi.RichTextUrl(parseInline(m.groupValues[1]), m.groupValues[2].let { if ("://" in it || it.startsWith("tg:") || it.startsWith("mailto:")) it else "https://$it" }, false); i += m.value.length
        }?.let { continue@next }
        markAt(src, i)?.let { (m, e) -> flush(); out += m.make(src.substring(i + m.open.length, e)); i = e + m.open.length }?.let { continue@next }
        buf.append(src[i++])
    }
    flush()
    return when (out.size) { 0 -> TdApi.RichTextPlain(""); 1 -> out[0]; else -> TdApi.RichTexts(out.toTypedArray()) }
}
