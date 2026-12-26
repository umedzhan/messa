package uz.messa.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.TdException
import uz.messa.app.td.title
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.bot.ChatPickerDialog
import uz.messa.app.ui.common.ChatAvatar
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SectionTitle
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.common.toast

/** Papkalar ro'yxati: tartib, tahrirlash, o'chirish, tavsiya etilganlar. */
@Composable
fun FoldersScreen() {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val folders by app.store.folders.collectAsState()
    val mainPos by app.store.mainListPosition.collectAsState()
    var del by remember { mutableStateOf<TdApi.ChatFolderInfo?>(null) }
    var version by remember { mutableIntStateOf(0) }
    val recommended by produceState<List<TdApi.RecommendedChatFolder>>(emptyList(), version, folders.size) { value = app.td.tryOrNull(TdApi.GetRecommendedChatFolders())?.chatFolders?.toList().orEmpty() }
    fun run(f: TdApi.Function<*>) = scope.launch { try { app.td.send(f); version++ } catch (e: TdException) { context.toast(e.message.orEmpty()) } }
    fun move(i: Int, d: Int) {
        val ids = folders.map { it.id }.toMutableList()
        val j = i + d
        if (j !in ids.indices) return
        ids.add(j, ids.removeAt(i))
        run(TdApi.ReorderChatFolders(ids.toIntArray(), mainPos))
    }
    Page(t(R.string.chat_folders), t(R.string.chat_folders_sub)) {
        SegmentedGroup(listOf(Row3(t(R.string.create_folder), icon = R.drawable.ic_add) { nav.go(Route.EditFolder(0)) }))
        if (folders.isNotEmpty()) {
            SectionTitle(t(R.string.my_folders))
            Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(androidx.compose.material3.ListItemDefaults.SegmentedGap)) {
                folders.forEachIndexed { i, f ->
                    androidx.compose.material3.SegmentedListItem(
                        onClick = { nav.go(Route.EditFolder(f.id)) }, shapes = androidx.compose.material3.ListItemDefaults.segmentedShapes(i, folders.size),
                        leadingContent = { Text(f.icon?.name?.let(::folderIconEmoji) ?: "📁", style = MaterialTheme.typography.titleLarge) },
                        trailingContent = {
                            Row {
                                uz.messa.app.ui.common.IcButton(R.drawable.ic_keyboard_arrow_up, t(R.string.move_up), enabled = i > 0) { move(i, -1) }
                                uz.messa.app.ui.common.IcButton(R.drawable.ic_keyboard_arrow_down, t(R.string.move_down), enabled = i < folders.lastIndex) { move(i, 1) }
                                uz.messa.app.ui.common.IcButton(R.drawable.ic_delete, t(R.string.delete)) { del = f }
                            }
                        },
                        colors = androidx.compose.material3.ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) { Text(f.name.text.text, style = MaterialTheme.typography.bodyLargeEmphasized) }
                }
            }
        }
        if (recommended.isNotEmpty()) {
            SectionTitle(t(R.string.recommended_folders))
            SegmentedGroup(recommended.map { r -> Row3(r.folder.name.text.text, r.description, R.drawable.ic_add) { run(TdApi.CreateChatFolder(r.folder)) } })
        }
    }
    del?.let { f ->
        AlertDialog(
            { del = null }, icon = { Ic(R.drawable.ic_delete) }, title = { Text(t(R.string.delete_folder)) }, text = { Text(t(R.string.delete_folder_text, f.name.text.text)) },
            confirmButton = { Button({ del = null; run(TdApi.DeleteChatFolder(f.id, LongArray(0))) }, ButtonDefaults.shapes(), colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError)) { Text(t(R.string.delete)) } },
            dismissButton = { TextButton({ del = null }, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
        )
    }
}

private val ICONS = listOf("All", "Unread", "Unmuted", "Bots", "Channels", "Groups", "Private", "Custom", "Setup", "Cat", "Crown", "Favorite", "Flower", "Game", "Home", "Love", "Mask", "Party", "Sport", "Study", "Trade", "Travel", "Work", "Airplane", "Book", "Light", "Like", "Money", "Note", "Palette")

/** Papka yaratish/tahrirlash: nom, chat turlari, istisnolar, qo'shilgan va chiqarilgan chatlar. */
@Composable
fun EditFolderScreen(id: Int) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var f by remember { mutableStateOf<TdApi.ChatFolder?>(if (id == 0) TdApi.ChatFolder(TdApi.ChatFolderName(TdApi.FormattedText("", emptyArray()), true), null, -1, false, LongArray(0), LongArray(0), LongArray(0), false, false, false, false, false, false, false, false) else null) }
    LaunchedEffect(id) { if (id != 0) f = app.td.tryOrNull(TdApi.GetChatFolder(id)) }
    var name by remember { mutableStateOf("") }
    LaunchedEffect(f == null) { f?.let { name = it.name.text.text } }
    var pick by remember { mutableIntStateOf(0) } // 1 - qo'shish, 2 - chiqarish
    var busy by remember { mutableStateOf(false) }
    val cur = f ?: return
    fun upd(block: TdApi.ChatFolder.() -> Unit) { f = TdApi.ChatFolder(cur.name, cur.icon, cur.colorId, cur.isShareable, cur.pinnedChatIds, cur.includedChatIds, cur.excludedChatIds, cur.excludeMuted, cur.excludeRead, cur.excludeArchived, cur.includeContacts, cur.includeNonContacts, cur.includeBots, cur.includeGroups, cur.includeChannels).apply(block) }
    val hasAny = cur.includeContacts || cur.includeNonContacts || cur.includeBots || cur.includeGroups || cur.includeChannels || cur.includedChatIds.isNotEmpty() || cur.pinnedChatIds.isNotEmpty()
    Page(if (id == 0) t(R.string.create_folder) else t(R.string.edit_folder)) {
        OutlinedTextField(name, { name = it.take(12) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), label = { Text(t(R.string.folder_name)) }, singleLine = true, shape = MaterialTheme.shapes.large, supportingText = { Text("${name.length}/12") })
        SectionTitle(t(R.string.icon))
        FlowRow(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(6.dp)) {
            FilterChip(cur.icon == null, { upd { icon = null } }, { Text(t(R.string.auto)) })
            ICONS.forEach { n -> FilterChip(cur.icon?.name == n, { upd { icon = TdApi.ChatFolderIcon(n) } }, { Text(folderIconEmoji(n)) }) }
        }
        SectionTitle(t(R.string.included_chats))
        SegmentedGroup(
            listOf(
                Row3(t(R.string.contacts), icon = R.drawable.ic_person, checked = cur.includeContacts) { upd { includeContacts = !includeContacts } },
                Row3(t(R.string.non_contacts), icon = R.drawable.ic_person_add, checked = cur.includeNonContacts) { upd { includeNonContacts = !includeNonContacts } },
                Row3(t(R.string.groups), icon = R.drawable.ic_group, checked = cur.includeGroups) { upd { includeGroups = !includeGroups } },
                Row3(t(R.string.channels), icon = R.drawable.ic_campaign, checked = cur.includeChannels) { upd { includeChannels = !includeChannels } },
                Row3(t(R.string.bots), icon = R.drawable.ic_auto_awesome, checked = cur.includeBots) { upd { includeBots = !includeBots } },
                Row3(t(R.string.add_chats), icon = R.drawable.ic_add) { pick = 1 },
            ) + (cur.pinnedChatIds + cur.includedChatIds).distinct().mapNotNull { cid -> app.store.chats[cid]?.let { c -> Row3(app.store.title(c), t(R.string.tap_to_remove), leading = { ChatAvatar(c, 40.dp) }) { upd { includedChatIds = includedChatIds.filter { it != cid }.toLongArray(); pinnedChatIds = pinnedChatIds.filter { it != cid }.toLongArray() } } } },
        )
        SectionTitle(t(R.string.excluded_chats))
        SegmentedGroup(
            listOf(
                Row3(t(R.string.muted_chats), icon = R.drawable.ic_notifications_off, checked = cur.excludeMuted) { upd { excludeMuted = !excludeMuted } },
                Row3(t(R.string.read_chats), icon = R.drawable.ic_done_all, checked = cur.excludeRead) { upd { excludeRead = !excludeRead } },
                Row3(t(R.string.archived_chats), icon = R.drawable.ic_archive, checked = cur.excludeArchived) { upd { excludeArchived = !excludeArchived } },
                Row3(t(R.string.exclude_chats), icon = R.drawable.ic_block) { pick = 2 },
            ) + cur.excludedChatIds.toList().mapNotNull { cid: Long -> app.store.chats[cid]?.let { c -> Row3(app.store.title(c), t(R.string.tap_to_remove), leading = { ChatAvatar(c, 40.dp) }) { upd { excludedChatIds = excludedChatIds.filter { it != cid }.toLongArray() } } } },
        )
        Spacer(Modifier.height(16.dp))
        val h = ButtonDefaults.MediumContainerHeight
        Button({
            busy = true
            scope.launch {
                try {
                    val out = TdApi.ChatFolder(TdApi.ChatFolderName(TdApi.FormattedText(name.trim(), emptyArray()), true), cur.icon, cur.colorId, cur.isShareable, cur.pinnedChatIds, cur.includedChatIds, cur.excludedChatIds, cur.excludeMuted, cur.excludeRead, cur.excludeArchived, cur.includeContacts, cur.includeNonContacts, cur.includeBots, cur.includeGroups, cur.includeChannels)
                    if (id == 0) app.td.send(TdApi.CreateChatFolder(out)) else app.td.send(TdApi.EditChatFolder(id, out))
                    nav.back()
                } catch (e: TdException) { context.toast(e.message.orEmpty()) }
                busy = false
            }
        }, ButtonDefaults.shapesFor(h), Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(h), enabled = !busy && name.isNotBlank() && hasAny) { Text(t(R.string.save), style = ButtonDefaults.textStyleFor(h)) }
        if (!hasAny) Text(t(R.string.folder_needs_chats), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    if (pick != 0) ChatPickerDialog(if (pick == 1) t(R.string.add_chats) else t(R.string.exclude_chats), 100, { c -> if (pick == 1) c.id !in cur.includedChatIds else c.id !in cur.excludedChatIds }, { pick = 0 }) { l ->
        val ids = l.map { it.id }
        if (pick == 1) upd { includedChatIds = (includedChatIds.toList() + ids).distinct().toLongArray(); excludedChatIds = excludedChatIds.filter { it !in ids }.toLongArray() }
        else upd { excludedChatIds = (excludedChatIds.toList() + ids).distinct().toLongArray(); includedChatIds = includedChatIds.filter { it !in ids }.toLongArray() }
        pick = 0
    }
}

fun folderIconEmoji(n: String) = when (n) {
    "All" -> "💬"; "Unread" -> "✅"; "Unmuted" -> "🔔"; "Bots" -> "🤖"; "Channels" -> "📢"; "Groups" -> "👥"; "Private" -> "👤"; "Custom" -> "📁"; "Setup" -> "📋"
    "Cat" -> "🐱"; "Crown" -> "👑"; "Favorite" -> "⭐"; "Flower" -> "🌹"; "Game" -> "🎮"; "Home" -> "🏠"; "Love" -> "❤️"; "Mask" -> "🎭"; "Party" -> "🍸"
    "Sport" -> "⚽"; "Study" -> "🎓"; "Trade" -> "📈"; "Travel" -> "✈️"; "Work" -> "💼"; "Airplane" -> "✈️"; "Book" -> "📖"; "Light" -> "💡"; "Like" -> "👍"
    "Money" -> "💰"; "Note" -> "📝"; "Palette" -> "🎨"; else -> "📁"
}

/** Proksi: ro'yxat, ping, yoqish/o'chirish, qo'shish (havola yoki qo'lda). */
@Composable
fun ProxyScreen() {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    var edit by remember { mutableStateOf<TdApi.AddedProxy?>(null) }
    var add by remember { mutableStateOf(false) }
    val pings = remember { mutableStateMapOf<Int, String>() }
    val list by produceState<List<TdApi.AddedProxy>>(emptyList(), version) { value = app.td.tryOrNull(TdApi.GetProxies())?.proxies?.toList().orEmpty() }
    val conn by app.store.connection.collectAsState()
    fun run(f: TdApi.Function<*>) = scope.launch { try { app.td.send(f); version++ } catch (e: TdException) { context.toast(e.message.orEmpty()) } }
    LaunchedEffect(list) {
        list.forEach { p -> launch { pings[p.id] = app.td.tryOrNull(TdApi.PingProxy(p.proxy))?.let { "${(it.seconds * 1000).toInt()} ms" } ?: t(R.string.unavailable) } }
    }
    val anyOn = list.any { it.isEnabled }
    Page(t(R.string.proxy_title), if (anyOn) (if (conn is TdApi.ConnectionStateReady) t(R.string.connected) else t(R.string.connecting)) else null) {
        SegmentedGroup(
            listOf(
                Row3(t(R.string.use_proxy), icon = R.drawable.ic_shield, checked = anyOn) { if (anyOn) run(TdApi.DisableProxy()) else list.firstOrNull()?.let { run(TdApi.EnableProxy(it.id)) } ?: run { add = true } },
                Row3(t(R.string.add_proxy), icon = R.drawable.ic_add) { add = true },
            ),
        )
        if (list.isNotEmpty()) {
            SectionTitle(t(R.string.saved_proxies))
            SegmentedGroup(list.map { p ->
                Row3(
                    "${p.proxy.server}:${p.proxy.port}", "${proxyKind(p.proxy.type)} · ${pings[p.id] ?: "…"}${if (p.isEnabled) " · ${t(R.string.active)}" else ""}",
                    if (p.isEnabled) R.drawable.ic_check else R.drawable.ic_language, onLong = { edit = p },
                ) { run(TdApi.EnableProxy(p.id)) }
            })
            Text(t(R.string.proxy_hint), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (add || edit != null) ProxyDialog(edit, { add = false; edit = null }, { id -> add = false; edit = null; run(TdApi.RemoveProxy(id)) }) { proxy ->
        val e = edit
        add = false; edit = null
        run(if (e != null) TdApi.EditProxy(e.id, proxy, e.isEnabled, e.comment) else TdApi.AddProxy(proxy, true, ""))
    }
}

private fun proxyKind(t: TdApi.ProxyType) = when (t) { is TdApi.ProxyTypeMtproto -> "MTProto"; is TdApi.ProxyTypeSocks5 -> "SOCKS5"; is TdApi.ProxyTypeHttp -> "HTTP"; else -> "?" }

/** tg://proxy?server=&port=&secret= va t.me/socks?server=&port=&user=&pass= havolalarini o'qish. */
fun parseProxyLink(s: String): TdApi.Proxy? = runCatching {
    val u = android.net.Uri.parse(s.trim().replace("tg://", "https://t.me/"))
    val server = u.getQueryParameter("server") ?: return null
    val port = u.getQueryParameter("port")?.toInt() ?: return null
    val secret = u.getQueryParameter("secret")
    TdApi.Proxy(server, port, if (secret != null) TdApi.ProxyTypeMtproto(secret) else TdApi.ProxyTypeSocks5(u.getQueryParameter("user").orEmpty(), u.getQueryParameter("pass").orEmpty()))
}.getOrNull()

@Composable
private fun ProxyDialog(initial: TdApi.AddedProxy?, close: () -> Unit, remove: (Int) -> Unit, save: (TdApi.Proxy) -> Unit) {
    val p = initial?.proxy
    var kind by remember { mutableIntStateOf(when (p?.type) { is TdApi.ProxyTypeSocks5 -> 1; is TdApi.ProxyTypeHttp -> 2; else -> 0 }) }
    var link by remember { mutableStateOf("") }
    var server by remember { mutableStateOf(p?.server.orEmpty()) }
    var port by remember { mutableStateOf(p?.port?.toString().orEmpty()) }
    var secret by remember { mutableStateOf((p?.type as? TdApi.ProxyTypeMtproto)?.secret.orEmpty()) }
    var user by remember { mutableStateOf((p?.type as? TdApi.ProxyTypeSocks5)?.username ?: (p?.type as? TdApi.ProxyTypeHttp)?.username.orEmpty()) }
    var pass by remember { mutableStateOf((p?.type as? TdApi.ProxyTypeSocks5)?.password ?: (p?.type as? TdApi.ProxyTypeHttp)?.password.orEmpty()) }
    AlertDialog(
        close, icon = { Ic(R.drawable.ic_shield) }, title = { Text(if (initial == null) t(R.string.add_proxy) else t(R.string.edit_proxy)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                if (initial == null) OutlinedTextField(link, { v ->
                    link = v
                    parseProxyLink(v)?.let { x -> server = x.server; port = x.port.toString(); when (val ty = x.type) { is TdApi.ProxyTypeMtproto -> { kind = 0; secret = ty.secret }; is TdApi.ProxyTypeSocks5 -> { kind = 1; user = ty.username; pass = ty.password } } }
                }, Modifier.fillMaxWidth(), label = { Text(t(R.string.proxy_link)) }, placeholder = { Text("tg://proxy?server=…") }, singleLine = true, shape = MaterialTheme.shapes.large)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("MTProto", "SOCKS5", "HTTP").forEachIndexed { i, n -> FilterChip(kind == i, { kind = i }, { Text(n) }) } }
                OutlinedTextField(server, { server = it.trim() }, Modifier.fillMaxWidth(), label = { Text(t(R.string.server)) }, singleLine = true, shape = MaterialTheme.shapes.large)
                OutlinedTextField(port, { port = it.filter(Char::isDigit).take(5) }, Modifier.fillMaxWidth(), label = { Text(t(R.string.port)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = MaterialTheme.shapes.large)
                if (kind == 0) OutlinedTextField(secret, { secret = it.trim() }, Modifier.fillMaxWidth(), label = { Text(t(R.string.secret_key)) }, singleLine = true, shape = MaterialTheme.shapes.large)
                else {
                    OutlinedTextField(user, { user = it }, Modifier.fillMaxWidth(), label = { Text(t(R.string.username)) }, singleLine = true, shape = MaterialTheme.shapes.large)
                    OutlinedTextField(pass, { pass = it }, Modifier.fillMaxWidth(), label = { Text(t(R.string.password)) }, singleLine = true, shape = MaterialTheme.shapes.large)
                }
                if (initial != null) TextButton({ remove(initial.id) }, ButtonDefaults.shapes()) { Ic(R.drawable.ic_delete, null, Modifier.size(18.dp), MaterialTheme.colorScheme.error); Text(t(R.string.delete), Modifier.padding(start = 6.dp), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            val ok = server.isNotBlank() && (port.toIntOrNull() ?: 0) in 1..65535 && (kind != 0 || secret.isNotBlank())
            Button({ save(TdApi.Proxy(server, port.toInt(), when (kind) { 0 -> TdApi.ProxyTypeMtproto(secret); 1 -> TdApi.ProxyTypeSocks5(user, pass); else -> TdApi.ProxyTypeHttp(user, pass, false) })) }, ButtonDefaults.shapes(), enabled = ok) { Text(t(R.string.save)) }
        },
        dismissButton = { TextButton(close, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}
