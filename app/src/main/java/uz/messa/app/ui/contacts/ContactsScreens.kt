package uz.messa.app.ui.contacts

import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.material3.toShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.asImageBitmap
import uz.messa.app.i18n.t
import android.Manifest
import android.content.Context
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.TdException
import uz.messa.app.td.name
import uz.messa.app.td.subtitle
import uz.messa.app.ui.Landing
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.landingPart
import uz.messa.app.ui.landingSpot
import uz.messa.app.ui.Route
import uz.messa.app.ui.chat.plain
import uz.messa.app.ui.chats.ChatListModel
import uz.messa.app.ui.common.BackButton
import uz.messa.app.ui.common.ChatAvatar
import uz.messa.app.ui.common.EmptyState
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.common.UserAvatar
import uz.messa.app.ui.common.storeRevision
import uz.messa.app.ui.common.toast

/** Onlaynlar, keyin oxirgi faollik, keyin ism bo'yicha. */
@Composable
private fun contacts(reload: Int = 0): List<TdApi.User>? {
    val app = LocalContext.current.messa
    val rev = storeRevision()
    val ids by produceState<LongArray?>(null, reload) { value = app.td.tryOrNull(TdApi.GetContacts())?.userIds ?: LongArray(0) }
    return remember(ids, rev / 4) {
        ids?.toList()?.mapNotNull { app.store.users[it] }?.sortedWith(
            compareByDescending<TdApi.User> { when (val s = it.status) { is TdApi.UserStatusOnline -> Int.MAX_VALUE; is TdApi.UserStatusOffline -> s.wasOnline; is TdApi.UserStatusRecently -> 3; is TdApi.UserStatusLastWeek -> 2; is TdApi.UserStatusLastMonth -> 1; else -> 0 } }.thenBy { it.firstName.lowercase() },
        )
    }
}

@Composable
private fun UserRow(u: TdApi.User, i: Int, n: Int, checked: Boolean? = null, onClick: () -> Unit) {
    SegmentedListItem(
        onClick, ListItemDefaults.segmentedShapes(i, n), Modifier.padding(horizontal = 16.dp, vertical = 1.dp).landingSpot(Landing.chat(u.id), MaterialTheme.colorScheme.surfaceContainerLow, 16.dp),
        leadingContent = { Box(Modifier.landingPart(Landing.chat(u.id), "avatar")) { UserAvatar(u, 48.dp) } },
        supportingContent = { Text(Fmt.status(u), color = if (u.status is TdApi.UserStatusOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingContent = checked?.let { c -> { Checkbox(c, null) } }, colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) { Text(u.name(), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

private suspend fun importPhone(context: Context): Int = withContext(Dispatchers.IO) {
    val list = ArrayList<TdApi.ImportedContact>()
    context.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME), null, null, null)?.use { c ->
        while (c.moveToNext() && list.size < 3000) { val p = c.getString(0)?.filter { it.isDigit() || it == '+' }.orEmpty(); if (p.length >= 7) list += TdApi.ImportedContact(p, c.getString(1) ?: p, "", null) }
    }
    if (list.isEmpty()) 0 else context.messa.td.send(TdApi.ImportContacts(list.distinctBy { it.phoneNumber }.toTypedArray())).userIds.count { it != 0L }
}

@Composable
fun ContactsScreen(pad: PaddingValues) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var reload by remember { mutableStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    val list = contacts(reload)
    val sb = TopAppBarDefaults.pinnedScrollBehavior()
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) scope.launch { try { val n = importPhone(context); context.toast(t(R.string.x_contacts_are_on_telegram, n)); reload++ } catch (e: TdException) { context.toast(e.message.orEmpty()) } } else context.toast(t(R.string.contacts_permission_denied))
    }
    Scaffold(
        Modifier.nestedScroll(sb.nestedScrollConnection),
        topBar = { uz.messa.app.ui.common.TabTopBar(t(R.string.contacts), sb, list?.let { t(R.string.x_x_online, it.size, it.count { u -> u.status is TdApi.UserStatusOnline }) } ?: "…", actions = { uz.messa.app.ui.common.IcButton(R.drawable.ic_refresh, t(R.string.sync)) { perm.launch(Manifest.permission.READ_CONTACTS) } }) },
        floatingActionButton = { androidx.compose.material3.SmallExtendedFloatingActionButton({ Text(t(R.string.add_contact)) }, { Ic(R.drawable.ic_person_add) }, { adding = true }, Modifier.padding(bottom = pad.calculateBottomPadding()), expanded = sb.state.overlappedFraction < .01f) },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    ) { p ->
        when {
            list == null -> Box(Modifier.fillMaxSize(), androidx.compose.ui.Alignment.Center) { LoadingIndicator() }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = p.calculateTopPadding() + 8.dp, bottom = 120.dp + pad.calculateBottomPadding())) {
                // Qo'ng'iroqlar tarixi Kontaktlar ichida
                item { SegmentedGroup(listOf(Row3(t(R.string.calls), icon = R.drawable.ic_call) { nav.go(Route.Calls) }), Modifier.padding(bottom = 16.dp)) }
                if (list.isEmpty()) item { EmptyState(R.drawable.ic_contacts, t(R.string.no_contacts), t(R.string.sync_your_phone_book), Modifier.height(360.dp)) }
                itemsIndexed(list, { _, u -> u.id }) { i, u -> Box(Modifier.animateItem()) { UserRow(u, i, list.size) { scope.launch { app.td.tryOrNull(TdApi.CreatePrivateChat(u.id, false))?.let { nav.openChat(it.id) } } } } }
            }
        }
    }
    if (adding) AddContactDialog({ adding = false }) { first, last, phone ->
        adding = false
        scope.launch {
            try {
                val r = app.td.send(TdApi.ImportContacts(arrayOf(TdApi.ImportedContact(phone, first, last, null))))
                val id = r.userIds.firstOrNull() ?: 0L
                if (id == 0L) context.toast(t(R.string.contact_not_on_telegram))
                else { context.toast(t(R.string.contact_added)); reload++; app.td.tryOrNull(TdApi.CreatePrivateChat(id, false))?.let { nav.go(Route.Profile(it.id)) } }
            } catch (e: TdException) { context.toast(e.message.orEmpty()) }
        }
    }
}

@Composable
fun PickContactScreen(secret: Boolean) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var q by rememberSaveable { mutableStateOf("") }
    val all = contacts()
    val list = all?.filter { (it.name() + " " + it.usernames?.activeUsernames?.joinToString(" ").orEmpty()).contains(q, true) && (!secret || it.type is TdApi.UserTypeRegular && it.id != app.store.selfId) }
    val sb = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        Modifier.nestedScroll(sb.nestedScrollConnection),
        topBar = { LargeFlexibleTopAppBar({ uz.messa.app.ui.common.BigTitle(if (secret) t(R.string.new_secret_chat) else t(R.string.new_chat)) }, subtitle = { Text(if (secret) t(R.string.end_to_end_encrypted) else t(R.string.select_a_contact)) }, navigationIcon = { BackButton { nav.back() } }, scrollBehavior = sb) },
    ) { p ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = p.calculateTopPadding(), bottom = 32.dp)) {
            item { OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(16.dp), placeholder = { Text(t(R.string.search)) }, leadingIcon = { Ic(R.drawable.ic_search) }, singleLine = true, shape = CircleShape, colors = uz.messa.app.ui.common.searchColors()) }
            if (!secret && q.isEmpty()) item {
                SegmentedGroup(listOf(Row3(t(R.string.new_group), icon = R.drawable.ic_group_add) { nav.go(Route.NewGroup(false)) }, Row3(t(R.string.new_secret_chat), icon = R.drawable.ic_lock) { nav.back(); nav.go(Route.PickContact(true)) }, Row3(t(R.string.new_channel), icon = R.drawable.ic_campaign) { nav.go(Route.NewGroup(true)) }), Modifier.padding(bottom = 16.dp))
            }
            itemsIndexed(list.orEmpty(), { _, u -> u.id }) { i, u ->
                UserRow(u, i, list.orEmpty().size) {
                    scope.launch {
                        try { nav.openChat((if (secret) app.td.send(TdApi.CreateNewSecretChat(u.id)) else app.td.send(TdApi.CreatePrivateChat(u.id, false))).id) } catch (e: TdException) { context.toast(e.message.orEmpty()) }
                    }
                }
            }
        }
    }
}

@Composable
fun NewGroupScreen(channel: Boolean) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    var name by rememberSaveable { mutableStateOf("") }
    var about by rememberSaveable { mutableStateOf("") }
    var forum by rememberSaveable { mutableStateOf(false) }
    var picked by remember { mutableStateOf(setOf<Long>()) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var pick by remember { mutableStateOf(false) }
    var photo by remember { mutableStateOf<java.io.File?>(null) }
    val face = remember(photo) { photo?.let { android.graphics.BitmapFactory.decodeFile(it.path)?.asImageBitmap() } }
    val setPhoto = uz.messa.app.ui.profile.rememberPhotoSetter(photo?.let { { photo = null } }) { photo = it }
    var failed by remember { mutableStateOf<Pair<Long, List<TdApi.FailedToAddMember>>?>(null) }
    storeRevision()
    fun enter(id: Long) { if (forum && !channel) { nav.home(); nav.go(Route.Topics(id)) } else nav.openChat(id) }
    val sb = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    fun create() {
        busy = true
        scope.launch {
            try {
                val (id, missed) = if (!channel && !forum) app.td.send(TdApi.CreateNewBasicGroupChat(picked.toLongArray(), name.trim(), 0)).let { it.chatId to it.failedToAddMembers.failedToAddMembers.toList() }
                else {
                    val c = app.td.send(TdApi.CreateNewSupergroupChat(name.trim(), forum && !channel, channel, about.trim(), null, 0, false))
                    // Guruh allaqachon yaratildi: a'zo qo'shishdagi xato uni ochishga xalaqit bermaydi
                    c.id to if (picked.isEmpty()) emptyList() else try { app.td.send(TdApi.AddChatMembers(c.id, picked.toLongArray())).failedToAddMembers.toList() } catch (e: TdException) { context.toast(e.message.orEmpty()); emptyList() }
                }
                photo?.let { f -> app.td.tryOrNull(TdApi.SetChatPhoto(id, TdApi.InputChatPhotoStatic(TdApi.InputFileLocal(f.path)))) }
                if (missed.isEmpty() || app.store.chats[id] == null) enter(id) else failed = id to missed
            } catch (e: TdException) { context.toast(e.message.orEmpty()) } finally { busy = false }
        }
    }
    Scaffold(
        Modifier.nestedScroll(sb.nestedScrollConnection),
        topBar = { LargeFlexibleTopAppBar({ uz.messa.app.ui.common.BigTitle(if (channel) t(R.string.new_channel) else t(R.string.new_group)) }, subtitle = { if (picked.isNotEmpty()) Text(t(R.string.x_members_selected, picked.size)) }, navigationIcon = { BackButton { nav.back() } }, scrollBehavior = sb) },
        floatingActionButton = { MediumExtendedFloatingActionButton({ Text(t(R.string.create)) }, { if (busy) LoadingIndicator() else Ic(R.drawable.ic_check) }, { if (!busy && name.isNotBlank()) create() else if (name.isBlank()) context.toast(t(R.string.enter_a_name)) }) },
    ) { p ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = p.calculateTopPadding(), bottom = 120.dp)) {
            item {
                Box(Modifier.fillMaxWidth().padding(top = 16.dp), Alignment.Center) {
                    Box(Modifier.size(112.dp).clip(uz.messa.app.ui.common.Flower.toShape()).background(MaterialTheme.colorScheme.primaryContainer).clickable(onClick = setPhoto), Alignment.Center) {
                        val f = face
                        if (f != null) androidx.compose.foundation.Image(f, t(R.string.change_photo), Modifier.fillMaxSize()) else Ic(R.drawable.ic_add_photo_alternate, t(R.string.set_photo), Modifier.size(36.dp), MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(name, { name = it.take(128) }, Modifier.fillMaxWidth(), label = { Text(t(R.string.name)) }, singleLine = true, shape = MaterialTheme.shapes.large)
                    if (channel || forum) OutlinedTextField(about, { about = it.take(255) }, Modifier.fillMaxWidth(), label = { Text(t(R.string.description_optional)) }, shape = MaterialTheme.shapes.large)
                }
                if (!channel) SegmentedGroup(listOf(Row3(t(R.string.forum_with_topics), t(R.string.conversations_are_split_into_separate_to), R.drawable.ic_forum, checked = forum) { forum = !forum }), Modifier.padding(bottom = 16.dp))
            }
            val l = picked.toList()
            item("members") {
                SegmentedGroup(listOf(Row3(if (channel) t(R.string.add_subscribers) else t(R.string.add_members), if (l.isEmpty()) t(R.string.add_members_text) else t(R.string.x_members_selected, l.size), R.drawable.ic_person_add) { pick = true }), Modifier.padding(bottom = 8.dp))
            }
            itemsIndexed(l, { _, id -> id }) { i, id -> app.store.users[id]?.let { u -> UserRow(u, i, l.size, true) { picked = picked - id } } }
        }
    }
    if (pick) uz.messa.app.ui.common.PeoplePicker(if (channel) t(R.string.add_subscribers) else t(R.string.add_members), t(R.string.done), { pick = false }, picked, bots = true, allowEmpty = true) { picked = it.toSet() }
    failed?.let { (id, l) -> app.store.chats[id]?.let { chat -> uz.messa.app.ui.common.NotAddedSheet(chat, l) { failed = null; enter(id) } } }
}

/** Uzatish va ulashish uchun chat tanlash. */
@Composable
fun PickChatScreen(title: String, send: suspend (Long) -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val m = viewModel(key = "pick") { ChatListModel(false) }
    val rows by m.rows.collectAsState()
    var q by rememberSaveable { mutableStateOf("") }
    var picked by remember { mutableStateOf(setOf<Long>()) }
    val sb = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val list = rows.orEmpty().filter { r ->
        val c = app.store.chats[r.id] ?: return@filter false
        val sg = app.store.supergroup(c)
        val st = sg?.status
        r.title.contains(q, true) && !(sg?.isChannel == true && st !is TdApi.ChatMemberStatusCreator && (st as? TdApi.ChatMemberStatusAdministrator)?.rights?.canPostMessages != true) && (c.type !is TdApi.ChatTypeSecret || app.store.secret(c)?.state is TdApi.SecretChatStateReady)
    }
    Scaffold(
        Modifier.nestedScroll(sb.nestedScrollConnection),
        topBar = { LargeFlexibleTopAppBar({ uz.messa.app.ui.common.BigTitle(title) }, subtitle = { Text(if (picked.isEmpty()) t(R.string.select_a_chat_2) else t(R.string.x_selected, picked.size)) }, navigationIcon = { BackButton { nav.back() } }, scrollBehavior = sb) },
        floatingActionButton = {
            if (picked.isNotEmpty()) MediumExtendedFloatingActionButton({ Text(t(R.string.send)) }, { Ic(R.drawable.ic_send_fill) }, {
                scope.launch { try { picked.forEach { send(it) }; if (picked.size == 1) nav.openChat(picked.first()) else { context.toast(t(R.string.sent)); nav.back() } } catch (e: TdException) { context.toast(e.message.orEmpty()) } }
            })
        },
    ) { p ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = p.calculateTopPadding(), bottom = 120.dp)) {
            item { OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(16.dp), placeholder = { Text(t(R.string.search)) }, leadingIcon = { Ic(R.drawable.ic_search) }, singleLine = true, shape = CircleShape, colors = uz.messa.app.ui.common.searchColors()) }
            itemsIndexed(list, { _, r -> r.id }) { i, r ->
                val c = app.store.chats[r.id]
                SegmentedListItem(
                    selected = r.id in picked, onClick = { picked = if (r.id in picked) picked - r.id else picked + r.id }, shapes = ListItemDefaults.segmentedShapes(i, list.size), modifier = Modifier.padding(horizontal = 16.dp, vertical = 1.dp),
                    leadingContent = { ChatAvatar(c, 48.dp, selected = r.id in picked) }, supportingContent = { Text(c?.let { app.store.subtitle(it) }.orEmpty(), maxLines = 1) },
                    colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) { Text(r.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

@Composable
fun ForwardScreen(r: Route.Forward) {
    val td = LocalContext.current.messa.td
    PickChatScreen(t(R.string.forward)) { id -> r.messageIds.sorted().chunked(100).forEach { td.send(TdApi.ForwardMessages(id, null, r.fromChatId, it.toLongArray(), null, false, false)) } }
}

@Composable
fun ShareTextScreen(text: String) {
    val td = LocalContext.current.messa.td
    PickChatScreen(t(R.string.share)) { id -> td.send(TdApi.SendMessage(id, null, null, null, null, TdApi.InputMessageText(plain(text.take(4096)), null, false))) }
}


/** Yangi kontakt: ism, familiya va telefon raqam (xalqaro formatda). */
@Composable
private fun AddContactDialog(close: () -> Unit, save: (String, String, String) -> Unit) {
    var first by remember { mutableStateOf("") }
    var last by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("+998") }
    val digits = phone.count(Char::isDigit)
    androidx.compose.material3.AlertDialog(
        close, icon = { Ic(R.drawable.ic_person_add) }, title = { Text(t(R.string.add_contact)) },
        text = {
            androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(first, { first = it.take(64) }, Modifier.fillMaxWidth(), label = { Text(t(R.string.first_name)) }, singleLine = true, shape = MaterialTheme.shapes.large)
                OutlinedTextField(last, { last = it.take(64) }, Modifier.fillMaxWidth(), label = { Text(t(R.string.last_name)) }, singleLine = true, shape = MaterialTheme.shapes.large)
                OutlinedTextField(phone, { v -> phone = "+" + v.filter(Char::isDigit).take(15) }, Modifier.fillMaxWidth(), label = { Text(t(R.string.phone)) }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone), shape = MaterialTheme.shapes.large)
            }
        },
        confirmButton = { androidx.compose.material3.Button({ save(first.trim(), last.trim(), phone) }, androidx.compose.material3.ButtonDefaults.shapes(), enabled = first.isNotBlank() && digits >= 7) { Text(t(R.string.add)) } },
        dismissButton = { androidx.compose.material3.TextButton(close, androidx.compose.material3.ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}
