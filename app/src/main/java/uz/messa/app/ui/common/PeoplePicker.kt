package uz.messa.app.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.MessaApp
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.Store
import uz.messa.app.td.TdException
import uz.messa.app.td.name
import uz.messa.app.td.senderName
import uz.messa.app.td.subtitle
import uz.messa.app.td.title

/** Odam (musbat id) yoki guruh (manfiy chat id). */
fun senderOf(id: Long): TdApi.MessageSender = if (id > 0) TdApi.MessageSenderUser(id) else TdApi.MessageSenderChat(id)

private fun seen(u: TdApi.User) = when (val s = u.status) { is TdApi.UserStatusOnline -> Int.MAX_VALUE; is TdApi.UserStatusOffline -> s.wasOnline; is TdApi.UserStatusRecently -> 3; is TdApi.UserStatusLastWeek -> 2; is TdApi.UserStatusLastMonth -> 1; else -> 0 }

/**
 * Odam tanlash varag'i: qidiruv, tanlanganlar tepada, kontaktlar, yozishganlar va Telegram bo'ylab qidiruv.
 * [present] - allaqachon a'zo bo'lganlar, ular belgilangan va bosilmaydi; [groups] - guruhlar ham tanlanadi.
 */
@Composable
fun PeoplePicker(
    title: String, action: String, close: () -> Unit, initial: Set<Long> = emptySet(), present: Set<Long> = emptySet(), single: Boolean = false,
    bots: Boolean = false, groups: Boolean = false, allowEmpty: Boolean = false, note: String? = null, link: (() -> Unit)? = null, done: (List<Long>) -> Unit,
) {
    val app = LocalContext.current.messa
    val store = app.store
    val c = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val sheet = rememberModalBottomSheetState(true)
    var picked by remember { mutableStateOf(initial.toList()) }
    var q by remember { mutableStateOf("") }
    fun finish(l: List<Long>) { scope.launch { sheet.hide() }.invokeOnCompletion { close(); done(l) } }
    fun ok(u: TdApi.User) = u.id != store.selfId && (u.type is TdApi.UserTypeRegular || bots && u.type is TdApi.UserTypeBot)
    val rev = storeRevision()
    val ids by produceState<List<Long>?>(null) { value = app.td.tryOrNull(TdApi.GetContacts())?.userIds?.toList().orEmpty() }
    val contacts = remember(ids, rev / 8) { ids.orEmpty().mapNotNull { store.users[it] }.filter(::ok).sortedWith(compareByDescending<TdApi.User> { seen(it) }.thenBy { it.name().lowercase() }) }
    val order = remember {
        store.chats.values.mapNotNull { x -> x.positions.firstOrNull { it.list is TdApi.ChatListMain && it.order != 0L }?.let { x to it.order } }.sortedByDescending { it.second }.map { it.first }
    }
    val recent = remember(contacts) { val known = contacts.mapTo(HashSet()) { it.id }; order.filter { it.type is TdApi.ChatTypePrivate }.mapNotNull { store.user(it) }.filter { ok(it) && it.id !in known } }
    val teams = remember { if (groups) order.filter { it.type is TdApi.ChatTypeBasicGroup || store.supergroup(it)?.isChannel == false } else emptyList() }
    val world by produceState<List<TdApi.User>?>(emptyList(), q) {
        value = emptyList()
        val s = q.trim().removePrefix("@")
        if (s.length < 4) return@produceState
        value = null; delay(350)
        value = app.td.tryOrNull(TdApi.SearchPublicChats(s, null))?.chatIds?.toList().orEmpty().mapNotNull { store.chats[it] }.mapNotNull { store.user(it) }.filter(::ok)
    }
    val w = q.trim().removePrefix("@").lowercase()
    fun hit(u: TdApi.User) = w.isEmpty() || u.name().lowercase().contains(w) || u.usernames?.activeUsernames?.any { it.lowercase().contains(w) } == true || u.phoneNumber.contains(w.filter(Char::isDigit).ifEmpty { "-" })
    fun toggle(id: Long) { if (single) finish(listOf(id)) else picked = if (id in picked) picked - id else picked + id }

    val a = contacts.filter(::hit); val b = recent.filter(::hit)
    val g = teams.filter { w.isEmpty() || store.title(it).lowercase().contains(w) }
    val near = (a + b).mapTo(HashSet()) { it.id }
    val far = world?.filter { it.id !in near }

    fun LazyListScope.people(head: Int, l: List<TdApi.User>) {
        if (l.isEmpty()) return
        item("h$head") { SectionTitle(t(head)) }
        itemsIndexed(l, { _, u -> "$head-${u.id}" }) { i, u ->
            Line(TdApi.MessageSenderUser(u.id), u.name(), if (u.id in present) t(R.string.already_member) else Fmt.status(u), u.status is TdApi.UserStatusOnline, u.id in picked || u.id in present, u.id !in present, single, i, l.size) { toggle(u.id) }
        }
    }

    ModalBottomSheet(close, sheetState = sheet) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.96f)) {
            Row(Modifier.padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.headlineSmallEmphasized)
                    if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                }
                IcButton(R.drawable.ic_close, t(R.string.cancel)) { scope.launch { sheet.hide() }.invokeOnCompletion { close() } }
            }
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), placeholder = { Text(t(R.string.search_people)) }, leadingIcon = { Ic(R.drawable.ic_search) },
                trailingIcon = if (q.isEmpty()) null else ({ IcButton(R.drawable.ic_close, t(R.string.cancel)) { q = "" } }), singleLine = true, shape = CircleShape, colors = searchColors())
            // Tanlanganlar: bosilsa olib tashlanadi, yangisi qo'shilganda o'ziga suriladi
            AnimatedVisibility(picked.isNotEmpty()) {
                val row = rememberLazyListState()
                LaunchedEffect(picked.size) { if (picked.isNotEmpty()) row.animateScrollToItem(picked.lastIndex) }
                LazyRow(Modifier.fillMaxWidth().padding(bottom = 4.dp), row, PaddingValues(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                    items(picked, { it }) { id ->
                        InputChip(true, { picked = picked - id }, { Text(store.senderName(senderOf(id)), maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.animateItem(), avatar = { SenderAvatar(senderOf(id), 24.dp) }, trailingIcon = { Ic(R.drawable.ic_close, t(R.string.delete), Modifier.size(16.dp)) })
                    }
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 16.dp)) {
                if (link != null && w.isEmpty()) item("link") { SegmentedGroup(listOf(Row3(t(R.string.copy_invite_link), t(R.string.copy_invite_link_text), R.drawable.ic_link, onClick = link)), Modifier.padding(top = 4.dp)) }
                people(R.string.contacts, a)
                people(R.string.recent_chats, b)
                if (g.isNotEmpty()) {
                    item("hg") { SectionTitle(t(R.string.groups)) }
                    itemsIndexed(g, { _, x -> "g${x.id}" }) { i, x -> Line(TdApi.MessageSenderChat(x.id), store.title(x), store.subtitle(x), false, x.id in picked, true, false, i, g.size) { toggle(x.id) } }
                }
                people(R.string.global_search, far.orEmpty())
                if (ids == null || far == null) item("wait") { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { LoadingIndicator() } }
                else if (a.isEmpty() && b.isEmpty() && g.isEmpty() && far.isEmpty()) item("none") { EmptyState(R.drawable.ic_search, t(R.string.nobody_found), modifier = Modifier.height(260.dp)) }
            }
            if (!single) {
                val h = ButtonDefaults.MediumContainerHeight
                Button({ finish(picked) }, ButtonDefaults.shapesFor(h), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).height(h), enabled = allowEmpty || picked.isNotEmpty()) {
                    Text(if (picked.isEmpty()) action else "$action · ${picked.size}", style = ButtonDefaults.textStyleFor(h))
                }
            }
        }
    }
}

@Composable
private fun Line(who: TdApi.MessageSender, name: String, sub: String, accent: Boolean, on: Boolean, enabled: Boolean, single: Boolean, i: Int, n: Int, click: () -> Unit) {
    val c = MaterialTheme.colorScheme
    SegmentedListItem(
        selected = on && enabled, onClick = click, enabled = enabled, shapes = ListItemDefaults.segmentedShapes(i, n), modifier = Modifier.padding(horizontal = 16.dp, vertical = 1.dp),
        leadingContent = { SenderAvatar(who, 44.dp) }, trailingContent = if (single) null else ({ Checkbox(on, null, enabled = enabled) }),
        supportingContent = { Text(sub, color = if (accent) c.primary else c.onSurfaceVariant, maxLines = 1) },
        colors = ListItemDefaults.segmentedColors(containerColor = c.surfaceContainerHigh),
    ) { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/** Oddiy guruhga bittalab, superguruh va kanalga birdan qo'shadi. Qaytaradi: maxfiylik sababli qo'shilmaganlar. */
suspend fun addMembers(app: MessaApp, chat: TdApi.Chat, ids: List<Long>): List<TdApi.FailedToAddMember> =
    if (chat.type is TdApi.ChatTypeBasicGroup) ids.flatMap { app.td.send(TdApi.AddChatMember(chat.id, it, 100)).failedToAddMembers.toList() }
    else app.td.send(TdApi.AddChatMembers(chat.id, ids.toLongArray())).failedToAddMembers.toList()

/** Asosiy taklif havolasi; bo'lmasa yangisi yaratiladi. */
suspend fun inviteLink(app: MessaApp, chat: TdApi.Chat): String {
    app.store.supergroup(chat)?.usernames?.activeUsernames?.firstOrNull()?.let { return "https://t.me/$it" }
    val l = when (val x = chat.type) {
        is TdApi.ChatTypeSupergroup -> app.td.tryOrNull(TdApi.GetSupergroupFullInfo(x.supergroupId))?.inviteLink
        is TdApi.ChatTypeBasicGroup -> app.td.tryOrNull(TdApi.GetBasicGroupFullInfo(x.basicGroupId))?.inviteLink
        else -> null
    }
    return (l ?: app.td.send(TdApi.CreateChatInviteLink(chat.id, "", 0, 0, false))).inviteLink
}

/** Maxfiylik sozlamasi sabab qo'shib bo'lmaganlar: ularga taklif havolasini xabar qilib yuborish mumkin. */
@Composable
fun NotAddedSheet(chat: TdApi.Chat, failed: List<TdApi.FailedToAddMember>, close: () -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf(failed.filter { !it.premiumRequiredToSendMessages }.map { it.userId }.toSet()) }
    var busy by remember { mutableStateOf(false) }
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(true)) {
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Text(t(R.string.not_added_title), Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.headlineSmallEmphasized)
            Text(t(R.string.not_added_text), Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.weight(1f, false)) {
                itemsIndexed(failed, { _, f -> f.userId }) { i, f ->
                    val u = app.store.users[f.userId]
                    val can = !f.premiumRequiredToSendMessages
                    Line(TdApi.MessageSenderUser(f.userId), u?.name().orEmpty(), if (can) Fmt.status(u) else t(R.string.needs_premium_to_write), false, f.userId in picked, can, false, i, failed.size) { picked = if (f.userId in picked) picked - f.userId else picked + f.userId }
                }
            }
            val h = ButtonDefaults.MediumContainerHeight
            Button({
                busy = true
                scope.launch {
                    try {
                        val url = inviteLink(app, chat)
                        picked.forEach { id ->
                            val to = app.td.send(TdApi.CreatePrivateChat(id, false)).id
                            app.td.send(TdApi.SendMessage(to, null, null, null, null, TdApi.InputMessageText(TdApi.FormattedText(url, emptyArray()), null, false)))
                        }
                        context.toast(t(R.string.sent)); close()
                    } catch (e: TdException) { context.toast(e.message.orEmpty()) }
                    busy = false
                }
            }, ButtonDefaults.shapesFor(h), Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp).height(h), enabled = picked.isNotEmpty() && !busy) { Text(t(R.string.send_invite_link), style = ButtonDefaults.textStyleFor(h)) }
        }
    }
}
