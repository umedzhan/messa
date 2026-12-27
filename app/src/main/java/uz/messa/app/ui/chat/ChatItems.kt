package uz.messa.app.ui.chat

import androidx.compose.runtime.Immutable
import org.drinkless.tdlib.TdApi
import uz.messa.app.td.Fmt
import uz.messa.app.td.Store

private val FIELDS = TdApi.Message::class.java.fields.filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) }

/**
 * Sayoz nusxa. Compose TDLib ob'ektlarini havola bo'yicha solishtiradi: xabar joyida o'zgartirilsa, uni parametr qilib olgan
 * qismlar (reaksiyalar, bot tugmalari) qayta chizilmaydi. Shuning uchun har o'zgarish yangi ob'ektda qilinadi.
 */
fun TdApi.Message.fresh(): TdApi.Message = TdApi.Message().also { c -> FIELDS.forEach { it.set(c, it.get(this)) } }

/** TDLib ob'ekti o'zgaruvchan; [rev] o'zgarsa Compose qayta chizadi. */
@Immutable
data class Msg(val m: TdApi.Message, val rev: Int = 0) { val id get() = m.id }

@Immutable
sealed interface ChatItem {
    val key: String

    /** [msgs] - bitta xabar yoki albom (eskidan yangiga). first/last - bir muallif ketma-ketligidagi o'rni. */
    data class Bubble(val msgs: List<Msg>, val first: Boolean, val last: Boolean) : ChatItem { override val key get() = "m${msgs[0].id}" }
    data class Service(val msg: Msg) : ChatItem { override val key get() = "s${msg.id}" }
    data class Day(val date: Int) : ChatItem { override val key get() = "d$date" }
    data object Unread : ChatItem { override val key get() = "unread" }
}

private const val GROUP_GAP = 600

/**
 * @param desc yangi xabardan eskisiga tartiblangan
 * @return reverseLayout uchun ham shu tartibda elementlar
 */
fun buildItems(desc: List<Msg>, unreadAfter: Long, isService: (TdApi.Message) -> Boolean): List<ChatItem> {
    val units = ArrayList<List<Msg>>()
    for (x in desc) {
        val prev = units.lastOrNull()
        if (prev != null && x.m.mediaAlbumId != 0L && prev[0].m.mediaAlbumId == x.m.mediaAlbumId && Store.senderId(prev[0].m.senderId) == Store.senderId(x.m.senderId))
            units[units.lastIndex] = listOf(x) + prev
        else units += listOf(x)
    }
    fun joined(older: List<Msg>?, newer: List<Msg>?): Boolean {
        val a = older?.last()?.m ?: return false
        val b = newer?.first()?.m ?: return false
        return !isService(a) && !isService(b) && Store.senderId(a.senderId) == Store.senderId(b.senderId) && a.isOutgoing == b.isOutgoing &&
            b.date - a.date < GROUP_GAP && Fmt.sameDay(a.date, b.date) && !(unreadAfter != 0L && a.id <= unreadAfter && b.id > unreadAfter && !b.isOutgoing)
    }
    val out = ArrayList<ChatItem>(units.size + 8)
    var marked = unreadAfter == 0L
    units.forEachIndexed { i, u ->
        val newer = units.getOrNull(i - 1)
        val older = units.getOrNull(i + 1)
        out += if (isService(u[0].m)) ChatItem.Service(u[0]) else ChatItem.Bubble(u, first = !joined(older, u), last = !joined(u, newer))
        if (!marked && !u[0].m.isOutgoing && u[0].id > unreadAfter && (older == null || older.last().id <= unreadAfter)) { out += ChatItem.Unread; marked = true }
        if (older == null || !Fmt.sameDay(older.last().m.date, u[0].m.date)) out += ChatItem.Day(u[0].m.date)
    }
    return out
}
