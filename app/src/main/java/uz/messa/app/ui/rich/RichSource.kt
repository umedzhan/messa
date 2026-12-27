package uz.messa.app.ui.rich

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.text.TextRange

/** Muharrir matnidagi bo'yaladigan oraliq. */
data class Piece(val start: Int, val end: Int, val kind: Kind)

private val LINE_HEAD = Regex("""^(#{1,6})\s+\S.*$""")
private val LINE_ITEM = Regex("""^(\s*)([-*+] \[[ xX]] |[-*+] |\d{1,9}[.)] )(.*)$""")
private val LINE_PHOTO = Regex("""^!\[[^\]\n]*]\([^)\s]+\)\s*$""")

/** Yozilayotgan matn darhol natijaga o'xshab ko'rinishi uchun: sarlavha, qalin, kod va hokazo; belgilarning o'zi xiralashadi. */
fun pieces(text: String): List<Piece> {
    val out = ArrayList<Piece>()
    var pos = 0
    var fence = false
    for (l in text.split('\n')) {
        val end = pos + l.length
        when {
            l.startsWith("```") -> { fence = !fence; out += Piece(pos, end, Kind.Syntax) }
            fence -> out += Piece(pos, end, Kind.Block)
            LINE_PHOTO.matches(l) -> out += Piece(pos, end, Kind.Photo)
            l.startsWith(":::") -> { out += Piece(pos, pos + 3, Kind.Syntax); if (l.length > 3) out += Piece(pos + 3, end, Kind.Bold) }
            l.trim() == "---" -> out += Piece(pos, end, Kind.Syntax)
            LINE_HEAD.matches(l) -> {
                val n = l.indexOfFirst { it != '#' }
                out += Piece(pos, end, when (n) { 1 -> Kind.H1; 2 -> Kind.H2; else -> Kind.H3 }); out += Piece(pos, pos + n, Kind.Syntax)
                inline(l, n, pos, out)
            }
            l.startsWith(">") || l.startsWith("**>") -> {
                val n = if (l.startsWith("**>")) 3 else 1
                out += Piece(pos, end, Kind.Quote); out += Piece(pos, pos + n, Kind.Syntax); inline(l, n, pos, out)
            }
            l.trimStart().startsWith("|") -> { l.forEachIndexed { i, ch -> if (ch == '|') out += Piece(pos + i, pos + i + 1, Kind.Syntax) }; if (l.all { it in "|-: " }) out += Piece(pos, end, Kind.Syntax) }
            else -> {
                val m = LINE_ITEM.find(l)
                val n = m?.let { it.groupValues[1].length + it.groupValues[2].length } ?: 0
                if (n > 0) out += Piece(pos, pos + n, Kind.Link)
                inline(l, n, pos, out)
            }
        }
        pos = end + 1
    }
    return out.filter { it.end > it.start }
}

private fun inline(l: String, from: Int, base: Int, out: ArrayList<Piece>) {
    var i = from
    while (i < l.length) {
        if (l[i] == '\\') { i += 2; continue }
        if (l[i] == '[') {
            val m = LINK.find(l.substring(i))
            if (m != null) {
                val t = i + 1 + m.groupValues[1].length
                out += Piece(base + i + 1, base + t, Kind.Link); out += Piece(base + i, base + i + 1, Kind.Syntax); out += Piece(base + t, base + i + m.value.length, Kind.Syntax)
                i += m.value.length; continue
            }
        }
        val hit = markAt(l, i)
        if (hit == null) { i++; continue }
        val (m, e) = hit; val n = m.open.length
        out += Piece(base + i + n, base + e, m.kind); out += Piece(base + i, base + i + n, Kind.Syntax); out += Piece(base + e, base + e + n, Kind.Syntax)
        if (m.kind != Kind.Code && m.kind != Kind.Math) inline(l.substring(0, e), i + n, base, out)
        i = e + n
    }
}

/** Enter bosilgandagi natija: [insert] - yangi qator boshiga qo'shiladi, null bo'lsa bo'sh band o'chiriladi ([start] dan). */
class Enter(val start: Int, val insert: String?)

fun onEnter(text: CharSequence, nl: Int): Enter? {
    val s = text.toString()
    val start = if (nl == 0) 0 else s.lastIndexOf('\n', nl - 1) + 1
    if (s.substring(0, start).lineSequence().count { it.startsWith("```") } % 2 == 1) return null
    val l = s.substring(start, nl)
    if (l.startsWith("> ")) return if (l.isBlank() || l == "> ") Enter(start, null) else Enter(start, "> ")
    val m = LINE_ITEM.find(l) ?: return null
    if (m.groupValues[3].isBlank()) return Enter(start, null)
    val p = m.groupValues[2]
    val next = when {
        p.contains('[') -> p.take(2) + "[ ] "
        p[0].isDigit() -> "${(p.dropLast(2).toLongOrNull() ?: 0) + 1}${p[p.length - 2]} "
        else -> p
    }
    return Enter(start, m.groupValues[1] + next)
}

/** Ro'yxat, vazifa va iqtibosni Enter bosilganda davom ettiradi; bo'sh bandda ro'yxatdan chiqadi. */
val ContinueLists = InputTransformation {
    if (changes.changeCount != 1) return@InputTransformation
    val r = changes.getRange(0); val o = changes.getOriginalRange(0)
    if (r.length != 1 || !o.collapsed || asCharSequence()[r.min] != '\n') return@InputTransformation
    val e = onEnter(asCharSequence(), r.min) ?: return@InputTransformation
    if (e.insert == null) { replace(e.start, r.max, ""); selection = TextRange(e.start) }
    else { replace(r.max, r.max, e.insert); selection = TextRange(r.max + e.insert.length) }
}

/** Belgini qo'yadi yoki, allaqachon bo'lsa, olib tashlaydi. */
fun TextFieldState.toggle(mark: String) = edit {
    val s = selection.min; val e = selection.max; val n = mark.length
    val t = asCharSequence().toString()
    // Yonma-yon belgilar soni: "*" - 1 yoki 3 ta, "**" - 2 yoki 3 ta bo'lganda bor hisoblanadi
    fun has(run: Int) = if (n == 1) run % 2 == 1 else run >= 2
    val left = t.substring(0, s).takeLastWhile { it == mark[0] }.length; val right = t.substring(e).takeWhile { it == mark[0] }.length
    val sel = t.substring(s, e); val inL = sel.takeWhile { it == mark[0] }.length; val inR = sel.takeLastWhile { it == mark[0] }.length
    when {
        has(left) && has(right) -> { replace(e, e + n, ""); replace(s - n, s, ""); selection = TextRange(s - n, e - n) }
        e - s > 2 * n && has(inL) && has(inR) -> { replace(e - n, e, ""); replace(s, s + n, ""); selection = TextRange(s, e - 2 * n) }
        else -> { replace(e, e, mark); replace(s, s, mark); selection = TextRange(s + n, e + n) }
    }
}

private val PREFIX = Regex("""^(#{1,6} |[-*+] \[[ xX]] |[-*+] |\d{1,9}[.)] |\*\*> |> )""")

/** Tanlangan qatorlarning boshini almashtiradi; [prefix] qator tartibini oladi. Hammasida shu tur bo'lsa olib tashlanadi. */
fun TextFieldState.lines(prefix: (Int) -> String) = edit {
    val t = asCharSequence().toString()
    val from = t.lastIndexOf('\n', selection.min - 1) + 1
    val to = t.indexOf('\n', selection.max).let { if (it < 0) t.length else it }
    val old = t.substring(from, to).split('\n')
    val all = old.withIndex().all { (i, l) -> PREFIX.find(l)?.value == prefix(i) }
    val new = old.mapIndexed { i, l -> (if (all) "" else prefix(i)) + l.replaceFirst(PREFIX, "") }.joinToString("\n")
    replace(from, to, new); selection = if (old.size == 1) TextRange((selection.max).coerceIn(from, from + new.length).let { from + new.length }) else TextRange(from, from + new.length)
}

/** Sarlavha: # -> ## -> ### -> oddiy. */
fun TextFieldState.heading() {
    val t = text.toString(); val from = t.lastIndexOf('\n', selection.min - 1) + 1
    val n = t.substring(from).takeWhile { it == '#' }.length
    if (n >= 3) lines { "#".repeat(n) + " " } else lines { "#".repeat(n + 1) + " " }
}

/** Alohida blok: o'z qatoridan boshlanadi, kursor [caret] siljishida qoladi. */
fun TextFieldState.block(body: String, caret: Int = body.length) = edit {
    val s = selection.max; val t = asCharSequence()
    val before = if (s > 0 && t[s - 1] != '\n') "\n" else ""
    val after = if (s < length && t[s] != '\n') "\n" else ""
    replace(s, s, before + body + after); selection = TextRange(s + before.length + caret)
}
