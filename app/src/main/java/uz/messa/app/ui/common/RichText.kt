package uz.messa.app.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import org.drinkless.tdlib.TdApi
import uz.messa.app.ui.emoji.appendWithEmoji
import uz.messa.app.ui.emoji.spans

sealed interface Link {
    data class Url(val url: String) : Link
    data class Mention(val username: String) : Link
    data class User(val id: Long) : Link
    data class Hashtag(val tag: String) : Link
    data class Phone(val number: String) : Link
    data class Email(val email: String) : Link
    data class Command(val text: String) : Link
    data class Copy(val text: String) : Link
    data object Spoiler : Link
}

data class RichColors(val link: Color, val codeBg: Color, val spoiler: Color, val quote: Color, val underline: Boolean = false)

/** TDLib entity'lari UTF-16 ofsetda, Kotlin String bilan bir xil. */
fun richText(t: TdApi.FormattedText, colors: RichColors, revealed: Boolean, onLink: (Link) -> Unit): AnnotatedString = buildAnnotatedString {
    // Yopiq spoyler ichidagi emoji ko'rinmasligi kerak
    val hidden = if (revealed) emptyList() else t.entities.filter { it.type is TdApi.TextEntityTypeSpoiler }
    appendWithEmoji(t.text, t.spans().filter { s -> hidden.none { s.offset < it.offset + it.length && s.end > it.offset } })
    for (e in t.entities) {
        val s = e.offset.coerceIn(0, t.text.length)
        val end = (e.offset + e.length).coerceIn(s, t.text.length)
        if (s == end) continue
        val sub = t.text.substring(s, end)
        fun style(x: SpanStyle) = addStyle(x, s, end)
        fun link(l: Link, st: SpanStyle = SpanStyle(colors.link, textDecoration = if (colors.underline) TextDecoration.Underline else null)) =
            addLink(LinkAnnotation.Clickable("l$s", TextLinkStyles(st)) { onLink(l) }, s, end)
        when (val k = e.type) {
            is TdApi.TextEntityTypeBold -> style(SpanStyle(fontWeight = FontWeight.Bold))
            is TdApi.TextEntityTypeItalic -> style(SpanStyle(fontStyle = FontStyle.Italic))
            is TdApi.TextEntityTypeUnderline -> style(SpanStyle(textDecoration = TextDecoration.Underline))
            is TdApi.TextEntityTypeStrikethrough -> style(SpanStyle(textDecoration = TextDecoration.LineThrough))
            is TdApi.TextEntityTypeCode -> link(Link.Copy(sub), SpanStyle(fontFamily = FontFamily.Monospace, background = colors.codeBg))
            is TdApi.TextEntityTypePre, is TdApi.TextEntityTypePreCode -> link(Link.Copy(sub), SpanStyle(fontFamily = FontFamily.Monospace, background = colors.codeBg))
            is TdApi.TextEntityTypeBlockQuote, is TdApi.TextEntityTypeExpandableBlockQuote -> style(SpanStyle(color = colors.quote, fontStyle = FontStyle.Italic))
            is TdApi.TextEntityTypeUrl -> link(Link.Url(sub))
            is TdApi.TextEntityTypeTextUrl -> link(Link.Url(k.url))
            is TdApi.TextEntityTypeMention -> link(Link.Mention(sub.removePrefix("@")))
            is TdApi.TextEntityTypeMentionName -> link(Link.User(k.userId))
            is TdApi.TextEntityTypeHashtag, is TdApi.TextEntityTypeCashtag -> link(Link.Hashtag(sub))
            is TdApi.TextEntityTypePhoneNumber -> link(Link.Phone(sub))
            is TdApi.TextEntityTypeEmailAddress -> link(Link.Email(sub))
            is TdApi.TextEntityTypeBotCommand -> link(Link.Command(sub))
            is TdApi.TextEntityTypeBankCardNumber -> link(Link.Copy(sub))
            is TdApi.TextEntityTypeSpoiler -> if (!revealed) link(Link.Spoiler, SpanStyle(color = Color.Transparent, background = colors.spoiler))
            else -> Unit
        }
    }
}

/** 1-3 ta emojidan iborat xabarlar kattaroq ko'rsatiladi. */
fun isEmojiOnly(text: String): Int {
    var n = 0; var i = 0
    while (i < text.length) {
        val cp = text.codePointAt(i)
        val type = Character.getType(cp)
        when {
            cp == 0x200D || cp == 0xFE0F || cp in 0x1F3FB..0x1F3FF -> Unit
            cp in 0x1F1E6..0x1F1FF || type == Character.OTHER_SYMBOL.toInt() || cp in 0x1F300..0x1FAFF -> {
                val joined = i > 0 && text.codePointBefore(i) == 0x200D
                val flagSecond = cp in 0x1F1E6..0x1F1FF && i >= 2 && text.codePointBefore(i) in 0x1F1E6..0x1F1FF && flagOpen(text, i)
                if (!joined && !flagSecond) n++
            }
            else -> return 0
        }
        i += Character.charCount(cp)
    }
    return n
}

private fun flagOpen(text: String, at: Int): Boolean {
    var count = 0; var i = at
    while (i >= 2 && text.codePointBefore(i) in 0x1F1E6..0x1F1FF) { count++; i -= 2 }
    return count % 2 == 1
}
