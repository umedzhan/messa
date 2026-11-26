package uz.messa.app.ui.emoji

import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import org.drinkless.tdlib.TdApi

/** Matn o'zgarganda emoji oraliqlarini siljitadi; tahrirlangan joyga tushganlari olib tashlanadi. */
fun shiftSpans(old: String, new: String, spans: List<EmojiSpan>): List<EmojiSpan> {
    if (old == new || spans.isEmpty()) return spans
    var p = 0
    val min = minOf(old.length, new.length)
    while (p < min && old[p] == new[p]) p++
    // Emojilarning yuqori surrogati bir xil bo'ladi - juftlik o'rtasidan bo'lmaymiz
    if (p > 0 && old[p - 1].isHighSurrogate()) p--
    var s = 0
    while (s < min - p && old[old.length - 1 - s] == new[new.length - 1 - s]) s++
    if (s > 0 && old[old.length - s].isLowSurrogate()) s--
    val editEnd = old.length - s
    val delta = new.length - old.length
    return spans.mapNotNull { x -> if (x.end <= p) x else if (x.offset >= editEnd) x.copy(offset = x.offset + delta) else null }
}

/** Yozish maydoni: matn TextFieldState'da, custom emoji oraliqlari yonida. */
class EmojiField(val state: TextFieldState) {
    var spans by mutableStateOf<List<EmojiSpan>>(emptyList()); private set
    private var last = state.text.toString()

    val text: String get() = state.text.toString()

    fun sync() { val t = text; if (t != last) { spans = shiftSpans(last, t, spans); last = t } }

    fun set(text: String, s: List<EmojiSpan>) { state.setTextAndPlaceCursorAtEnd(text); last = text; spans = s.filter { it.end <= text.length } }
    fun clear() { state.clearText(); last = ""; spans = emptyList() }

    /** [id] 0 bo'lsa oddiy emoji. */
    fun insert(alt: String, id: Long) {
        sync()
        val sel = state.selection
        val from = sel.min
        state.edit { replace(from, sel.max, alt); selection = TextRange(from + alt.length) }
        val t = text
        // Joyi aniq ma'lum, shuning uchun farqni taxmin qilish shart emas
        spans = (spans.filter { it.end <= from } + spans.filter { it.offset >= sel.max }.map { it.copy(offset = it.offset + t.length - last.length) } +
            if (id != 0L) listOf(EmojiSpan(from, alt.length, id)) else emptyList()).sortedBy { it.offset }
        last = t
    }

    fun formatted(): TdApi.FormattedText {
        sync()
        val t = text
        val lead = t.length - t.trimStart().length
        val body = t.trim()
        return TdApi.FormattedText(body, spans.map { it.copy(offset = it.offset - lead) }.filter { it.offset >= 0 && it.end <= body.length }.map { TdApi.TextEntity(it.offset, it.length, TdApi.TextEntityTypeCustomEmoji(it.id)) }.toTypedArray())
    }

    /** Ostidagi oddiy emoji ko'rinmasligi uchun shaffof qilinadi, ustiga jonlisi chiziladi. */
    val hideOriginals = OutputTransformation { spans.forEach { if (it.end <= length) addStyle(SpanStyle(color = Color.Transparent), it.offset, it.end) } }
}
