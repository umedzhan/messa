package uz.messa.app.ui.manage

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import uz.messa.app.ui.common.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.Store
import uz.messa.app.td.TdException
import uz.messa.app.td.senderName
import uz.messa.app.td.title
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.bot.ChatPickerDialog
import uz.messa.app.ui.common.BackButton
import uz.messa.app.ui.common.ChatAvatar
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SectionTitle
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.common.SenderAvatar
import uz.messa.app.ui.common.copyText
import uz.messa.app.ui.common.storeRevision
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.settings.Page
import uz.messa.app.ui.stories.copyToCache

/** Joriy foydalanuvchining shu chatdagi maqomi va huquqlari. */
class Rights(val status: TdApi.ChatMemberStatus?) {
    val owner = status is TdApi.ChatMemberStatusCreator
    private val admin = (status as? TdApi.ChatMemberStatusAdministrator)?.rights
    val isAdmin = owner || admin != null
    val changeInfo = owner || admin?.canChangeInfo == true
    val restrict = owner || admin?.canRestrictMembers == true
    val promote = owner || admin?.canPromoteMembers == true
    val invite = owner || admin?.canInviteUsers == true
}

@Composable
fun chatRights(chat: TdApi.Chat?): Rights {
    val store = LocalContext.current.messa.store
    storeRevision()
    val st = chat?.let { c -> store.supergroup(c)?.status ?: (c.type as? TdApi.ChatTypeBasicGroup)?.let { store.basicGroups[it.basicGroupId]?.status } }
    return Rights(st)
}

private fun runner(context: android.content.Context, scope: kotlinx.coroutines.CoroutineScope) = { f: TdApi.Function<*>, ok: String?, after: () -> Unit ->
    scope.launch {
        try { context.messa.td.send(f); ok?.let { context.toast(it) }; after() } catch (e: TdException) { context.toast(e.message.orEmpty()) }
    }
}

/** Guruh/kanalni tahrirlash: rasm, nom, tavsif, havola, sozlamalar va boshqaruv bo'limlari. */
@Composable
fun ManageChatScreen(chatId: Long) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    storeRevision()
    val chat = app.store.chats[chatId] ?: return
    val sg = app.store.supergroup(chat)
    val channel = sg?.isChannel == true
    val r = chatRights(chat)
    val run = remember { runner(context, scope) }
    var version by remember { mutableIntStateOf(0) }
    val full by produceState<Any?>(null, chatId, version) {
        value = when (val t = chat.type) {
            is TdApi.ChatTypeSupergroup -> app.td.tryOrNull(TdApi.GetSupergroupFullInfo(t.supergroupId))
            is TdApi.ChatTypeBasicGroup -> app.td.tryOrNull(TdApi.GetBasicGroupFullInfo(t.basicGroupId))
            else -> null
        }
    }
    val sgInfo = full as? TdApi.SupergroupFullInfo
    val bgInfo = full as? TdApi.BasicGroupFullInfo
    val origDesc = sgInfo?.description ?: bgInfo?.description
    var title by remember(chat.title) { mutableStateOf(chat.title) }
    var desc by remember(origDesc) { mutableStateOf(origDesc.orEmpty()) }
    var username by remember(sg?.usernames) { mutableStateOf(sg?.usernames?.editableUsername.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    val pick = uz.messa.app.ui.profile.rememberPhotoSetter(chat.photo?.let { { run(TdApi.SetChatPhoto(chatId, null), null) {} } }) { f -> app.td.send(TdApi.SetChatPhoto(chatId, TdApi.InputChatPhotoStatic(TdApi.InputFileLocal(f.path)))); context.toast(t(R.string.photo_updated)) }
    Page(if (channel) t(R.string.edit_channel) else t(R.string.edit_group)) {
        Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) {
            Box(Modifier.clickable(r.changeInfo) { pick() }) {
                ChatAvatar(chat, 120.dp)
                if (r.changeInfo) Box(Modifier.align(Alignment.BottomEnd).size(42.dp).clip(MaterialShapes.Cookie6Sided.toShape()).background(MaterialTheme.colorScheme.tertiary), Alignment.Center) { Ic(R.drawable.ic_photo_camera, t(R.string.change_photo), tint = MaterialTheme.colorScheme.onTertiary) }
            }
        }
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(title, { title = it.take(128) }, Modifier.fillMaxWidth(), label = { Text(t(R.string.name)) }, singleLine = true, enabled = r.changeInfo, shape = MaterialTheme.shapes.large)
            OutlinedTextField(desc, { desc = it.take(255) }, Modifier.fillMaxWidth(), label = { Text(t(R.string.description)) }, enabled = r.changeInfo && full != null, shape = MaterialTheme.shapes.large)
            if (sg != null && r.owner) OutlinedTextField(username, { username = it.filter { c -> c.isLetterOrDigit() || c == '_' }.take(32) }, Modifier.fillMaxWidth(), label = { Text(t(R.string.public_link)) }, prefix = { Text("t.me/") }, supportingText = { Text(t(R.string.public_link_hint)) }, singleLine = true, shape = MaterialTheme.shapes.large)
            if (r.changeInfo) {
                val h = ButtonDefaults.MediumContainerHeight
                Button({
                    busy = true
                    scope.launch {
                        try {
                            if (title.trim() != chat.title && title.isNotBlank()) app.td.send(TdApi.SetChatTitle(chatId, title.trim()))
                            if (origDesc != null && desc != origDesc) app.td.send(TdApi.SetChatDescription(chatId, desc.trim()))
                            if (sg != null && r.owner && username != sg.usernames?.editableUsername.orEmpty()) app.td.send(TdApi.SetSupergroupUsername(sg.id, username))
                            context.toast(t(R.string.saved)); version++
                        } catch (e: TdException) { context.toast(if (e.message.orEmpty().contains("USERNAME_OCCUPIED")) t(R.string.this_username_is_taken) else e.message.orEmpty()) }
                        busy = false
                    }
                }, ButtonDefaults.shapesFor(h), Modifier.fillMaxWidth().height(h), enabled = !busy && title.isNotBlank()) { if (busy) LoadingIndicator() else Text(t(R.string.save), style = ButtonDefaults.textStyleFor(h)) }
            }
        }
        SectionTitle(t(R.string.management))
        SegmentedGroup(
            buildList {
                if (!channel && r.restrict) add(Row3(t(R.string.permissions), t(R.string.permissions_sub), R.drawable.ic_lock) { nav.go(Route.ChatPermissions(chatId)) })
                add(Row3(t(R.string.administrators), sgInfo?.administratorCount?.toString(), R.drawable.ic_shield) { nav.go(Route.ChatMembers(chatId, 1)) })
                add(Row3(if (channel) t(R.string.subscribers) else t(R.string.members), (sgInfo?.memberCount ?: bgInfo?.members?.size)?.toString(), R.drawable.ic_group) { nav.go(Route.ChatMembers(chatId, 0)) })
                if (sg != null && r.restrict) add(Row3(t(R.string.removed_users), sgInfo?.bannedCount?.toString(), R.drawable.ic_block) { nav.go(Route.ChatMembers(chatId, 2)) })
                if (r.invite) add(Row3(t(R.string.invite_links), null, R.drawable.ic_link) { nav.go(Route.InviteLinks(chatId)) })
                if (r.invite && sg != null) add(Row3(t(R.string.join_requests), null, R.drawable.ic_person_add) { nav.go(Route.JoinRequests(chatId)) })
            },
        )
        if (r.changeInfo || r.owner) {
            SectionTitle(t(R.string.settings))
            SegmentedGroup(
                buildList {
                    if (sg != null && channel && r.changeInfo) add(Row3(t(R.string.sign_messages), t(R.string.sign_messages_sub), R.drawable.ic_edit, checked = sg.signMessages) { run(TdApi.ToggleSupergroupSignMessages(sg.id, !sg.signMessages, sg.showMessageSender), null) {} })
                    if (sg != null && !channel && r.changeInfo && sgInfo != null && sg.usernames?.activeUsernames.isNullOrEmpty()) add(Row3(t(R.string.history_for_new_members), t(R.string.history_for_new_members_sub), R.drawable.ic_history, checked = sgInfo.isAllHistoryAvailable) { run(TdApi.ToggleSupergroupIsAllHistoryAvailable(sg.id, !sgInfo.isAllHistoryAvailable), null) { version++ } })
                    if (sg != null && !channel && r.restrict && !sg.usernames?.activeUsernames.isNullOrEmpty()) add(Row3(t(R.string.approve_new_members), t(R.string.approve_new_members_sub), R.drawable.ic_person_add, checked = sg.joinByRequest) { run(TdApi.ToggleSupergroupJoinByRequest(sg.id, !sg.joinByRequest, 0, false), null) {} })
                    if (r.owner) add(Row3(t(R.string.restrict_saving), t(R.string.restrict_saving_sub), R.drawable.ic_shield, checked = chat.hasProtectedContent) { run(TdApi.ToggleChatHasProtectedContent(chatId, !chat.hasProtectedContent), null) {} })
                    if (chat.type is TdApi.ChatTypeBasicGroup && r.owner) add(Row3(t(R.string.upgrade_to_supergroup), t(R.string.upgrade_to_supergroup_sub), R.drawable.ic_auto_awesome) { run(TdApi.UpgradeBasicGroupChatToSupergroupChat(chatId), t(R.string.done)) { nav.back() } })
                },
            )
        }
        if (r.owner) {
            Spacer(Modifier.height(12.dp))
            SegmentedGroup(listOf(Row3(if (channel) t(R.string.delete_channel) else t(R.string.delete_group), icon = R.drawable.ic_delete, danger = true) { delete = true }))
        }
    }
    if (delete) AlertDialog(
        { delete = false }, icon = { Ic(R.drawable.ic_delete) }, title = { Text(t(R.string.are_you_sure)) }, text = { Text(t(R.string.delete_chat_for_all, app.store.title(chat))) },
        confirmButton = { Button({ delete = false; run(TdApi.DeleteChat(chatId), t(R.string.deleted)) { nav.home() } }, ButtonDefaults.shapes(), colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError)) { Text(t(R.string.delete)) } },
        dismissButton = { TextButton({ delete = false }, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}

/** ChatPermissions maydonlari: nom va o'qish/yozish. */
private class Perm(val title: () -> String, val get: (TdApi.ChatPermissions) -> Boolean, val set: (TdApi.ChatPermissions, Boolean) -> Unit)

private val PERMS = listOf(
    Perm({ t(R.string.perm_send_messages) }, { it.canSendBasicMessages }) { p, v -> p.canSendBasicMessages = v },
    Perm({ t(R.string.perm_photos) }, { it.canSendPhotos }) { p, v -> p.canSendPhotos = v },
    Perm({ t(R.string.perm_videos) }, { it.canSendVideos }) { p, v -> p.canSendVideos = v },
    Perm({ t(R.string.perm_files) }, { it.canSendDocuments }) { p, v -> p.canSendDocuments = v },
    Perm({ t(R.string.perm_music) }, { it.canSendAudios }) { p, v -> p.canSendAudios = v },
    Perm({ t(R.string.perm_voice) }, { it.canSendVoiceNotes }) { p, v -> p.canSendVoiceNotes = v },
    Perm({ t(R.string.perm_video_notes) }, { it.canSendVideoNotes }) { p, v -> p.canSendVideoNotes = v },
    Perm({ t(R.string.perm_stickers_gifs) }, { it.canSendOtherMessages }) { p, v -> p.canSendOtherMessages = v },
    Perm({ t(R.string.perm_polls) }, { it.canSendPolls }) { p, v -> p.canSendPolls = v },
    Perm({ t(R.string.perm_link_previews) }, { it.canAddLinkPreviews }) { p, v -> p.canAddLinkPreviews = v },
    Perm({ t(R.string.perm_reactions) }, { it.canReactToMessages }) { p, v -> p.canReactToMessages = v },
    Perm({ t(R.string.perm_add_members) }, { it.canInviteUsers }) { p, v -> p.canInviteUsers = v },
    Perm({ t(R.string.perm_pin) }, { it.canPinMessages }) { p, v -> p.canPinMessages = v },
    Perm({ t(R.string.perm_change_info) }, { it.canChangeInfo }) { p, v -> p.canChangeInfo = v },
    Perm({ t(R.string.perm_topics) }, { it.canCreateTopics }) { p, v -> p.canCreateTopics = v },
)

private fun TdApi.ChatPermissions.copy() = TdApi.ChatPermissions(canSendBasicMessages, canSendAudios, canSendDocuments, canSendPhotos, canSendVideos, canSendVideoNotes, canSendVoiceNotes, canSendPolls, canSendOtherMessages, canAddLinkPreviews, canReactToMessages, canEditTag, canChangeInfo, canInviteUsers, canPinMessages, canCreateTopics)

@Composable
private fun PermToggles(p: TdApi.ChatPermissions, forum: Boolean, change: (TdApi.ChatPermissions) -> Unit) {
    SegmentedGroup(PERMS.filter { forum || it !== PERMS.last() }.map { x -> Row3(x.title(), checked = x.get(p)) { change(p.copy().also { c -> x.set(c, !x.get(p)) }) } })
}

/** Guruhdagi hamma a'zolar uchun ruxsatlar va sekin rejim. */
@Composable
fun ChatPermissionsScreen(chatId: Long) {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    storeRevision()
    val chat = app.store.chats[chatId] ?: return
    val sg = app.store.supergroup(chat)
    val run = remember { runner(context, scope) }
    var slow by remember { mutableIntStateOf(-1) }
    LaunchedEffect(sg?.id) { if (sg != null) slow = app.td.tryOrNull(TdApi.GetSupergroupFullInfo(sg.id))?.slowModeDelay ?: 0 }
    Page(t(R.string.permissions)) {
        SectionTitle(t(R.string.what_members_can_do))
        PermToggles(chat.permissions, sg?.isForum == true) { run(TdApi.SetChatPermissions(chatId, it), null) {} }
        if (sg != null && slow >= 0) {
            SectionTitle(t(R.string.slow_mode))
            FlowRow(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                listOf(0, 10, 30, 60, 300, 900, 3600).forEach { s ->
                    FilterChip(slow == s, { slow = s; run(TdApi.SetChatSlowModeDelay(chatId, s), null) {} }, { Text(if (s == 0) t(R.string.off) else Fmt.ttl(s)) })
                }
            }
            Text(t(R.string.slow_mode_sub), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A'zolar ([mode] 0), adminlar (1), chetlatilganlar (2). */
@Composable
fun ChatMembersScreen(chatId: Long, mode: Int) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    storeRevision()
    val chat = app.store.chats[chatId] ?: return
    val r = chatRights(chat)
    val channel = app.store.supergroup(chat)?.isChannel == true
    val run = remember { runner(context, scope) }
    var q by remember { mutableStateOf("") }
    var version by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<TdApi.ChatMember?>(null) }
    var add by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf<List<TdApi.FailedToAddMember>>(emptyList()) }
    val members by produceState<List<TdApi.ChatMember>?>(null, q, version) {
        delay(if (q.isEmpty()) 0 else 300)
        val filter = when (mode) { 1 -> TdApi.ChatMembersFilterAdministrators(); 2 -> TdApi.ChatMembersFilterBanned(); else -> null }
        value = app.td.tryOrNull(TdApi.SearchChatMembers(chatId, q, 200, filter))?.members?.toList().orEmpty()
    }
    Scaffold(
        topBar = { TopAppBar({ Text(when (mode) { 1 -> t(R.string.administrators); 2 -> t(R.string.removed_users); else -> if (channel) t(R.string.subscribers) else t(R.string.members) }) }, navigationIcon = { BackButton { nav.back() } }) },
        floatingActionButton = {
            if ((mode == 0 && r.invite) || (mode == 1 && r.promote)) FloatingActionButton({ add = true }, elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp)) { Ic(R.drawable.ic_person_add, t(R.string.add)) }
        },
    ) { p ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = p.calculateTopPadding(), bottom = 120.dp)) {
            item { OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(16.dp), placeholder = { Text(t(R.string.search)) }, leadingIcon = { Ic(R.drawable.ic_search) }, singleLine = true, shape = CircleShape, colors = uz.messa.app.ui.common.searchColors()) }
            val l = members
            if (l == null) item { Box(Modifier.fillMaxWidth().height(160.dp), Alignment.Center) { LoadingIndicator() } }
            else if (l.isEmpty()) item { Text(t(R.string.empty), Modifier.fillMaxWidth().padding(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            else itemsIndexed(l, { _, m -> Store.senderId(m.memberId) }) { i, m ->
                val u = (m.memberId as? TdApi.MessageSenderUser)?.let { app.store.users[it.userId] }
                SegmentedListItem(
                    onClick = { open = m }, shapes = ListItemDefaults.segmentedShapes(i, l.size), modifier = Modifier.padding(horizontal = 16.dp, vertical = 1.dp),
                    leadingContent = { SenderAvatar(m.memberId, 44.dp) },
                    supportingContent = { Text(if (mode == 2) (m.status as? TdApi.ChatMemberStatusBanned)?.bannedUntilDate?.takeIf { it > 0 }?.let { t(R.string.until_x, Fmt.full(it)) } ?: t(R.string.forever) else Fmt.status(u)) },
                    trailingContent = { statusLabel(m.status)?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium) } },
                    colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                ) { Text(app.store.senderName(m.memberId), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
    open?.let { m -> MemberSheet(chatId, m, r, { open = null }) { version++ } }
    if (add) {
        val present by produceState<Set<Long>>(emptySet()) { value = app.td.tryOrNull(TdApi.SearchChatMembers(chatId, "", 200, null))?.members?.map { Store.senderId(it.memberId) }?.toSet().orEmpty() }
        if (mode == 1) uz.messa.app.ui.common.PeoplePicker(t(R.string.add_admin), t(R.string.add), { add = false }, single = true, bots = true, note = app.store.title(chat)) { l ->
            l.firstOrNull()?.let { id -> open = TdApi.ChatMember(TdApi.MessageSenderUser(id), "", 0, 0, TdApi.ChatMemberStatusMember(0)) }
        } else uz.messa.app.ui.common.PeoplePicker(
            if (channel) t(R.string.add_subscribers) else t(R.string.add_members), t(R.string.add), { add = false }, present = present, bots = true, note = app.store.title(chat),
            link = { scope.launch { try { context.copyText(uz.messa.app.ui.common.inviteLink(app, chat)) } catch (e: TdException) { context.toast(e.message.orEmpty()) } } },
        ) { l ->
            scope.launch {
                try {
                    failed = uz.messa.app.ui.common.addMembers(app, chat, l)
                    if (failed.size < l.size) context.toast(t(R.string.x_added, l.size - failed.size))
                } catch (e: TdException) { context.toast(e.message.orEmpty()) }
                version++
            }
        }
    }
    if (failed.isNotEmpty()) uz.messa.app.ui.common.NotAddedSheet(chat, failed) { failed = emptyList() }
}

@Composable
private fun statusLabel(s: TdApi.ChatMemberStatus): String? = when (s) {
    is TdApi.ChatMemberStatusCreator -> t(R.string.owner)
    is TdApi.ChatMemberStatusAdministrator -> t(R.string.admin)
    is TdApi.ChatMemberStatusRestricted -> t(R.string.restricted)
    is TdApi.ChatMemberStatusBanned -> t(R.string.removed)
    else -> null
}

private fun fullRights(channel: Boolean) = TdApi.ChatAdministratorRights(true, true, channel, channel, true, true, !channel, !channel, !channel, false, true, true, true, true, channel, false, false, false)

/** A'zo ustidagi amallar: profil, admin huquqlari, cheklash, chiqarish, bloklash. */
@Composable
private fun MemberSheet(chatId: Long, m: TdApi.ChatMember, r: Rights, close: () -> Unit, changed: () -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val run = remember { runner(context, scope) }
    val chat = app.store.chats[chatId] ?: return
    val sg = app.store.supergroup(chat)
    val channel = sg?.isChannel == true
    val self = (m.memberId as? TdApi.MessageSenderUser)?.userId == app.store.selfId
    var adminDialog by remember { mutableStateOf(false) }
    var restrictDialog by remember { mutableStateOf(false) }
    val st = m.status
    // Admin dialogini to'g'ridan ochish (yangi admin qo'shish)
    val fresh = st is TdApi.ChatMemberStatusMember && m.joinedChatDate == 0 && m.inviterUserId == 0L
    LaunchedEffect(m) { if (fresh && r.promote) adminDialog = true }
    fun done() { changed(); close() }
    if (!adminDialog && !restrictDialog) ModalBottomSheet(close) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Row(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                SenderAvatar(m.memberId, 52.dp)
                Column(Modifier.padding(start = 16.dp)) {
                    Text(app.store.senderName(m.memberId), style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1)
                    statusLabel(st)?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                }
            }
            val rows = buildList {
                add(Row3(t(R.string.open_profile), icon = R.drawable.ic_person) {
                    close()
                    when (val s = m.memberId) {
                        is TdApi.MessageSenderUser -> scope.launch { app.td.tryOrNull(TdApi.CreatePrivateChat(s.userId, false))?.let { nav.go(Route.Profile(it.id)) } }
                        is TdApi.MessageSenderChat -> nav.go(Route.Profile(s.chatId))
                    }
                })
                if (!self && st !is TdApi.ChatMemberStatusCreator && m.memberId is TdApi.MessageSenderUser) {
                    val editable = st !is TdApi.ChatMemberStatusAdministrator || st.canBeEdited
                    if (r.promote && editable && st !is TdApi.ChatMemberStatusBanned) add(Row3(if (st is TdApi.ChatMemberStatusAdministrator) t(R.string.edit_admin_rights) else t(R.string.make_admin), icon = R.drawable.ic_shield) { adminDialog = true })
                    if (r.promote && st is TdApi.ChatMemberStatusAdministrator && editable) add(Row3(t(R.string.dismiss_admin), icon = R.drawable.ic_shield, danger = true) { run(TdApi.SetChatMemberStatus(chatId, m.memberId, TdApi.ChatMemberStatusMember(0)), t(R.string.done)) { done() } })
                    if (r.restrict && sg != null && !channel && st !is TdApi.ChatMemberStatusAdministrator && st !is TdApi.ChatMemberStatusBanned) add(Row3(t(R.string.restrict), icon = R.drawable.ic_lock) { restrictDialog = true })
                    if (r.restrict && st is TdApi.ChatMemberStatusRestricted) add(Row3(t(R.string.remove_restrictions), icon = R.drawable.ic_lock) { run(TdApi.SetChatMemberStatus(chatId, m.memberId, TdApi.ChatMemberStatusMember(0)), t(R.string.done)) { done() } })
                    if (r.restrict && st !is TdApi.ChatMemberStatusBanned && st !is TdApi.ChatMemberStatusLeft && (st !is TdApi.ChatMemberStatusAdministrator || editable)) {
                        // Chiqarish: bloklab, darhol blokdan chiqarish - qayta qo'shilishi mumkin
                        add(Row3(if (channel) t(R.string.remove_subscriber) else t(R.string.remove_from_group), icon = R.drawable.ic_logout, danger = true) {
                            scope.launch {
                                try {
                                    app.td.send(TdApi.BanChatMember(chatId, m.memberId, 0, false))
                                    if (sg != null) app.td.send(TdApi.SetChatMemberStatus(chatId, m.memberId, TdApi.ChatMemberStatusLeft()))
                                    context.toast(t(R.string.done)); done()
                                } catch (e: TdException) { context.toast(e.message.orEmpty()) }
                            }
                        })
                        if (sg != null) add(Row3(t(R.string.ban), t(R.string.ban_sub), R.drawable.ic_block, danger = true) { run(TdApi.BanChatMember(chatId, m.memberId, 0, true), t(R.string.done)) { done() } })
                    }
                    if (r.restrict && st is TdApi.ChatMemberStatusBanned) add(Row3(t(R.string.unban), icon = R.drawable.ic_block) { run(TdApi.SetChatMemberStatus(chatId, m.memberId, TdApi.ChatMemberStatusLeft()), t(R.string.done)) { done() } })
                }
            }
            SegmentedGroup(rows)
        }
    }
    if (adminDialog) AdminRightsDialog((st as? TdApi.ChatMemberStatusAdministrator)?.rights ?: fullRights(channel), channel, sg?.isForum == true, { adminDialog = false; if (fresh) close() }) { rights ->
        run(TdApi.SetChatMemberStatus(chatId, m.memberId, TdApi.ChatMemberStatusAdministrator(true, rights)), t(R.string.done)) { adminDialog = false; done() }
    }
    if (restrictDialog) RestrictDialog((st as? TdApi.ChatMemberStatusRestricted)?.permissions ?: chat.permissions, sg?.isForum == true, { restrictDialog = false }) { p, until ->
        run(TdApi.SetChatMemberStatus(chatId, m.memberId, TdApi.ChatMemberStatusRestricted(true, until, p)), t(R.string.done)) { restrictDialog = false; done() }
    }
}

private class Right(val title: () -> String, val get: (TdApi.ChatAdministratorRights) -> Boolean, val set: (TdApi.ChatAdministratorRights, Boolean) -> Unit, val channel: Boolean? = null)

private val RIGHTS = listOf(
    Right({ t(R.string.right_change_info) }, { it.canChangeInfo }, { r, v -> r.canChangeInfo = v }),
    Right({ t(R.string.right_post) }, { it.canPostMessages }, { r, v -> r.canPostMessages = v }, true),
    Right({ t(R.string.right_edit) }, { it.canEditMessages }, { r, v -> r.canEditMessages = v }, true),
    Right({ t(R.string.right_delete) }, { it.canDeleteMessages }, { r, v -> r.canDeleteMessages = v }),
    Right({ t(R.string.right_ban) }, { it.canRestrictMembers }, { r, v -> r.canRestrictMembers = v }, false),
    Right({ t(R.string.right_invite) }, { it.canInviteUsers }, { r, v -> r.canInviteUsers = v }),
    Right({ t(R.string.right_pin) }, { it.canPinMessages }, { r, v -> r.canPinMessages = v }, false),
    Right({ t(R.string.right_topics) }, { it.canManageTopics }, { r, v -> r.canManageTopics = v }, false),
    Right({ t(R.string.right_stories_post) }, { it.canPostStories }, { r, v -> r.canPostStories = v }),
    Right({ t(R.string.right_stories_edit) }, { it.canEditStories }, { r, v -> r.canEditStories = v }),
    Right({ t(R.string.right_stories_delete) }, { it.canDeleteStories }, { r, v -> r.canDeleteStories = v }),
    Right({ t(R.string.right_video_chats) }, { it.canManageVideoChats }, { r, v -> r.canManageVideoChats = v }),
    Right({ t(R.string.right_promote) }, { it.canPromoteMembers }, { r, v -> r.canPromoteMembers = v }),
    Right({ t(R.string.right_anonymous) }, { it.isAnonymous }, { r, v -> r.isAnonymous = v }, false),
)

private fun TdApi.ChatAdministratorRights.copy() = TdApi.ChatAdministratorRights(canManageChat, canChangeInfo, canPostMessages, canEditMessages, canDeleteMessages, canInviteUsers, canRestrictMembers, canPinMessages, canManageTopics, canPromoteMembers, canManageVideoChats, canPostStories, canEditStories, canDeleteStories, canManageDirectMessages, canManageTags, canSendWelcomeMessages, isAnonymous)

@Composable
private fun AdminRightsDialog(initial: TdApi.ChatAdministratorRights, channel: Boolean, forum: Boolean, close: () -> Unit, save: (TdApi.ChatAdministratorRights) -> Unit) {
    var rights by remember { mutableStateOf(initial.copy().also { it.canManageChat = true }) }
    AlertDialog(
        close, icon = { Ic(R.drawable.ic_shield) }, title = { Text(t(R.string.admin_rights)) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                RIGHTS.filter { (it.channel == null || it.channel == channel) && (forum || it.title() != t(R.string.right_topics)) }.forEach { x ->
                    Row(Modifier.fillMaxWidth().clickable { rights = rights.copy().also { c -> x.set(c, !x.get(rights)) } }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(x.title(), Modifier.weight(1f))
                        Switch(x.get(rights), { v -> rights = rights.copy().also { c -> x.set(c, v) } })
                    }
                }
            }
        },
        confirmButton = { Button({ save(rights) }, ButtonDefaults.shapes()) { Text(t(R.string.save)) } },
        dismissButton = { TextButton(close, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}

@Composable
private fun RestrictDialog(initial: TdApi.ChatPermissions, forum: Boolean, close: () -> Unit, save: (TdApi.ChatPermissions, Int) -> Unit) {
    var p by remember { mutableStateOf(initial.copy()) }
    var dur by remember { mutableIntStateOf(0) }
    AlertDialog(
        close, icon = { Ic(R.drawable.ic_lock) }, title = { Text(t(R.string.restrict)) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                PERMS.filter { forum || it !== PERMS.last() }.forEach { x ->
                    Row(Modifier.fillMaxWidth().clickable { p = p.copy().also { c -> x.set(c, !x.get(p)) } }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(x.title(), Modifier.weight(1f)); Switch(x.get(p), { v -> p = p.copy().also { c -> x.set(c, v) } })
                    }
                }
                Text(t(R.string.duration), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmallEmphasized)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 3600, 86400, 7 * 86400, 30 * 86400).forEach { s -> FilterChip(dur == s, { dur = s }, { Text(if (s == 0) t(R.string.forever) else Fmt.ttl(s)) }) }
                }
            }
        },
        confirmButton = { Button({ save(p, if (dur == 0) 0 else (System.currentTimeMillis() / 1000).toInt() + dur) }, ButtonDefaults.shapes()) { Text(t(R.string.save)) } },
        dismissButton = { TextButton(close, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}

/** Taklif havolalari: asosiy, qo'shimchalar, bekor qilinganlar. */
@Composable
fun InviteLinksScreen(chatId: Long) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val run = remember { runner(context, scope) }
    var version by remember { mutableIntStateOf(0) }
    var create by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<TdApi.ChatInviteLink?>(null) }
    val me = app.store.selfId
    val links by produceState<List<TdApi.ChatInviteLink>?>(null, version) { value = app.td.tryOrNull(TdApi.GetChatInviteLinks(chatId, me, false, 0, "", 100))?.inviteLinks?.toList().orEmpty() }
    val revoked by produceState<List<TdApi.ChatInviteLink>>(emptyList(), version) { value = app.td.tryOrNull(TdApi.GetChatInviteLinks(chatId, me, true, 0, "", 100))?.inviteLinks?.toList().orEmpty() }
    Scaffold(
        topBar = { TopAppBar({ Text(t(R.string.invite_links)) }, navigationIcon = { BackButton { nav.back() } }) },
        floatingActionButton = { FloatingActionButton({ create = true }, elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp)) { Ic(R.drawable.ic_add, t(R.string.create_link)) } },
    ) { p ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = p.calculateTopPadding(), bottom = 120.dp)) {
            val l = links
            if (l == null) Box(Modifier.fillMaxWidth().height(160.dp), Alignment.Center) { LoadingIndicator() }
            else {
                l.firstOrNull { it.isPrimary }?.let { pr ->
                    SectionTitle(t(R.string.primary_link))
                    SegmentedGroup(listOf(Row3(pr.inviteLink.removePrefix("https://"), t(R.string.joined_n, pr.memberCount), R.drawable.ic_link) { open = pr }))
                }
                val extra = l.filter { !it.isPrimary }
                if (extra.isNotEmpty()) { SectionTitle(t(R.string.additional_links)); SegmentedGroup(extra.map { x -> Row3(x.name.ifEmpty { x.inviteLink.removePrefix("https://") }, linkSub(x), R.drawable.ic_link) { open = x } }) }
                if (revoked.isNotEmpty()) { SectionTitle(t(R.string.revoked_links)); SegmentedGroup(revoked.map { x -> Row3(x.name.ifEmpty { x.inviteLink.removePrefix("https://") }, t(R.string.joined_n, x.memberCount), R.drawable.ic_link) { open = x } }) }
            }
        }
    }
    if (create) CreateLinkDialog({ create = false }) { name, exp, limit, req -> create = false; run(TdApi.CreateChatInviteLink(chatId, name, exp, limit, req), t(R.string.link_created)) { version++ } }
    open?.let { x ->
        ModalBottomSheet({ open = null }) {
            Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                Text(x.name.ifEmpty { t(R.string.invite_link) }, Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.titleLargeEmphasized)
                Text(x.inviteLink, Modifier.padding(horizontal = 24.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.primary)
                Text(linkSub(x), Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                SegmentedGroup(
                    buildList {
                        if (!x.isRevoked) {
                            add(Row3(t(R.string.copy), icon = R.drawable.ic_content_copy) { context.copyText(x.inviteLink); open = null })
                            add(Row3(t(R.string.share), icon = R.drawable.ic_share) { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, x.inviteLink), null)); open = null })
                            if (x.pendingJoinRequestCount > 0) add(Row3(t(R.string.join_requests), x.pendingJoinRequestCount.toString(), R.drawable.ic_person_add) { open = null; nav.go(Route.JoinRequests(chatId)) })
                            add(Row3(if (x.isPrimary) t(R.string.reset_link) else t(R.string.revoke_link), icon = R.drawable.ic_block, danger = true) {
                                open = null
                                if (x.isPrimary) run(TdApi.ReplacePrimaryChatInviteLink(chatId), t(R.string.done)) { version++ } else run(TdApi.RevokeChatInviteLink(chatId, x.inviteLink), t(R.string.done)) { version++ }
                            })
                        } else add(Row3(t(R.string.delete), icon = R.drawable.ic_delete, danger = true) { open = null; run(TdApi.DeleteRevokedChatInviteLink(chatId, x.inviteLink), t(R.string.deleted)) { version++ } })
                    },
                )
            }
        }
    }
}

@Composable
private fun linkSub(x: TdApi.ChatInviteLink) = buildList {
    add(t(R.string.joined_n, x.memberCount))
    if (x.memberLimit > 0) add(t(R.string.limit_n, x.memberLimit))
    if (x.expirationDate > 0) add(t(R.string.until_x, Fmt.full(x.expirationDate)))
    if (x.createsJoinRequest) add(t(R.string.with_approval))
}.joinToString(" · ")

@Composable
private fun CreateLinkDialog(close: () -> Unit, create: (String, Int, Int, Boolean) -> Unit) {
    var name by remember { mutableStateOf("") }
    var exp by remember { mutableIntStateOf(0) }
    var limit by remember { mutableIntStateOf(0) }
    var req by remember { mutableStateOf(false) }
    AlertDialog(
        close, icon = { Ic(R.drawable.ic_link) }, title = { Text(t(R.string.create_link)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(32) }, Modifier.fillMaxWidth(), label = { Text(t(R.string.link_name_optional)) }, singleLine = true, shape = MaterialTheme.shapes.large)
                Row(Modifier.fillMaxWidth().clickable { req = !req }, verticalAlignment = Alignment.CenterVertically) { Text(t(R.string.approve_new_members), Modifier.weight(1f)); Switch(req, { req = it }) }
                Text(t(R.string.expires), style = MaterialTheme.typography.titleSmallEmphasized)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf(0, 3600, 86400, 7 * 86400).forEach { s -> FilterChip(exp == s, { exp = s }, { Text(if (s == 0) t(R.string.never) else Fmt.ttl(s)) }) } }
                if (!req) {
                    Text(t(R.string.member_limit), style = MaterialTheme.typography.titleSmallEmphasized)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf(0, 1, 10, 100, 1000).forEach { n -> FilterChip(limit == n, { limit = n }, { Text(if (n == 0) t(R.string.no_limit) else "$n") }) } }
                }
            }
        },
        confirmButton = { Button({ create(name.trim(), if (exp == 0) 0 else (System.currentTimeMillis() / 1000).toInt() + exp, if (req) 0 else limit, req) }, ButtonDefaults.shapes()) { Text(t(R.string.create)) } },
        dismissButton = { TextButton(close, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}

/** Qo'shilish so'rovlari: qabul qilish yoki rad etish. */
@Composable
fun JoinRequestsScreen(chatId: Long) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val run = remember { runner(context, scope) }
    var version by remember { mutableIntStateOf(0) }
    val list by produceState<List<TdApi.ChatJoinRequest>?>(null, version) { value = app.td.tryOrNull(TdApi.GetChatJoinRequests(chatId, "", "", null, 100))?.requests?.toList().orEmpty() }
    Scaffold(topBar = { TopAppBar({ Text(t(R.string.join_requests)) }, navigationIcon = { BackButton { nav.back() } }) }) { p ->
        val l = list
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = p.calculateTopPadding(), bottom = 48.dp)) {
            if (l == null) item { Box(Modifier.fillMaxWidth().height(160.dp), Alignment.Center) { LoadingIndicator() } }
            else if (l.isEmpty()) item { Text(t(R.string.no_join_requests), Modifier.fillMaxWidth().padding(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            else {
                item { if (l.size > 1) Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ run(TdApi.ProcessChatJoinRequests(chatId, "", true), t(R.string.done)) { version++ } }, ButtonDefaults.shapes()) { Text(t(R.string.approve_all)) }
                    TextButton({ run(TdApi.ProcessChatJoinRequests(chatId, "", false), t(R.string.done)) { version++ } }, ButtonDefaults.shapes()) { Text(t(R.string.decline_all)) }
                } }
                itemsIndexed(l, { _, x -> x.userId }) { _, x ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        SenderAvatar(TdApi.MessageSenderUser(x.userId), 48.dp)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(app.store.senderName(TdApi.MessageSenderUser(x.userId)), style = MaterialTheme.typography.titleSmallEmphasized, maxLines = 1)
                            Text(x.bio.ifEmpty { Fmt.full(x.date) }, style = MaterialTheme.typography.bodySmall, maxLines = 2, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton({ run(TdApi.ProcessChatJoinRequest(chatId, x.userId, false), null) { version++ } }, ButtonDefaults.shapes()) { Text(t(R.string.decline)) }
                        Button({ run(TdApi.ProcessChatJoinRequest(chatId, x.userId, true), null) { version++ } }, ButtonDefaults.shapes()) { Text(t(R.string.accept)) }
                    }
                }
            }
        }
    }
}
