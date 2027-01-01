package uz.messa.app.ui.forum

import uz.messa.app.i18n.t
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.MessaApp
import uz.messa.app.R
import uz.messa.app.td.Fmt
import uz.messa.app.td.TdException
import uz.messa.app.td.preview
import uz.messa.app.td.senderName
import uz.messa.app.td.subtitle
import uz.messa.app.td.title
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.landingSpot
import uz.messa.app.ui.Route
import uz.messa.app.ui.chat.PopupMenu
import uz.messa.app.ui.chat.TopicIcon
import uz.messa.app.ui.common.BackButton
import uz.messa.app.ui.common.ChatAvatar
import uz.messa.app.ui.common.EmptyState
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.LoadingBox
import uz.messa.app.ui.common.storeRevision
import uz.messa.app.ui.common.toast

class TopicsModel(val chatId: Long) : ViewModel() {
    private val td = MessaApp.instance.td
    var topics by mutableStateOf<List<TdApi.ForumTopic>?>(null); private set
    var error by mutableStateOf<String?>(null)
    private var next: Triple<Int, Long, Int>? = Triple(0, 0L, 0)
    private var job: Job? = null
    private var refresh: Job? = null

    init {
        td.post(TdApi.OpenChat(chatId))
        load()
        viewModelScope.launch {
            td.updates.collect { u ->
                val hit = when (u) {
                    is TdApi.UpdateForumTopicInfo -> u.info.chatId == chatId
                    is TdApi.UpdateForumTopic -> u.chatId == chatId
                    is TdApi.UpdateNewMessage -> u.message.chatId == chatId
                    is TdApi.UpdateDeleteMessages -> u.chatId == chatId && u.isPermanent
                    else -> false
                }
                if (hit) reload()
            }
        }
    }

    /** Ko'p yangilanish ketma-ket kelganda bitta so'rovga yig'iladi. */
    private fun reload() {
        if (refresh?.isActive == true) return
        refresh = viewModelScope.launch {
            delay(600)
            val n = (topics?.size ?: 0).coerceIn(30, 100)
            td.tryOrNull(TdApi.GetForumTopics(chatId, "", 0, false, false, 0, 0, 0, n))?.let { r ->
                val fresh = r.topics.toList()
                val ids = fresh.map { it.info.forumTopicId }.toSet()
                topics = fresh + topics.orEmpty().drop(n).filter { it.info.forumTopicId !in ids }
            }
        }
    }

    fun load() {
        val o = next ?: return
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            val r = td.tryOrNull(TdApi.GetForumTopics(chatId, "", 0, false, false, o.first, o.second, o.third, 50))
            val list = r?.topics?.toList().orEmpty()
            next = if (r == null || list.isEmpty() || r.nextOffsetForumTopicId == 0) null else Triple(r.nextOffsetDate, r.nextOffsetMessageId, r.nextOffsetForumTopicId)
            topics = (topics.orEmpty() + list).distinctBy { it.info.forumTopicId }
        }
    }

    private fun run(f: TdApi.Function<*>) = viewModelScope.launch { try { td.send(f); reload() } catch (e: TdException) { error = e.message } }
    fun create(name: String, color: Int) = run(TdApi.CreateForumTopic(chatId, name, false, TdApi.ForumTopicIcon(color, 0)))
    fun rename(t: TdApi.ForumTopic, name: String) = run(TdApi.EditForumTopic(chatId, t.info.forumTopicId, name, false, 0))
    fun close(t: TdApi.ForumTopic) = run(TdApi.ToggleForumTopicIsClosed(chatId, t.info.forumTopicId, !t.info.isClosed))
    fun pin(t: TdApi.ForumTopic) = run(TdApi.ToggleForumTopicIsPinned(chatId, t.info.forumTopicId, !t.isPinned))
    fun delete(t: TdApi.ForumTopic) = run(TdApi.DeleteForumTopic(chatId, t.info.forumTopicId))
    fun mute(t: TdApi.ForumTopic) {
        val s = t.notificationSettings
        s.useDefaultMuteFor = false; s.muteFor = if (s.muteFor > 0) 0 else Int.MAX_VALUE
        run(TdApi.SetForumTopicNotificationSettings(chatId, t.info.forumTopicId, s))
    }
    override fun onCleared() { td.post(TdApi.CloseChat(chatId)) }
}

@Composable
fun TopicsScreen(chatId: Long) {
    val m = viewModel(key = "topics$chatId") { TopicsModel(chatId) }
    val app = MessaApp.instance
    val nav = LocalNav.current
    storeRevision()
    val chat = app.store.chats[chatId]
    val sb = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val list = rememberLazyListState()
    val context = LocalContext.current
    var create by remember { mutableStateOf(false) }
    val expanded by remember { derivedStateOf { list.firstVisibleItemIndex == 0 } }
    val end by remember { derivedStateOf { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= list.layoutInfo.totalItemsCount - 6 } }
    LaunchedEffect(end, m.topics?.size) { if (end && m.topics != null) m.load() }
    LaunchedEffect(m.error) { m.error?.let { context.toast(it); m.error = null } }
    val sg = chat?.let { app.store.supergroup(it) }
    val st = sg?.status
    val manage = st is TdApi.ChatMemberStatusCreator || (st as? TdApi.ChatMemberStatusAdministrator)?.rights?.canManageTopics == true
    val canCreate = manage || st is TdApi.ChatMemberStatusMember && chat.permissions.canCreateTopics || st is TdApi.ChatMemberStatusAdministrator && chat.permissions.canCreateTopics
    Scaffold(
        Modifier.nestedScroll(sb.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                { Row(Modifier.clip(MaterialTheme.shapes.large).clickable { nav.go(Route.Profile(chatId)) }, verticalAlignment = Alignment.CenterVertically) { ChatAvatar(chat, 40.dp); Text(chat?.let { app.store.title(it) }.orEmpty(), Modifier.padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                subtitle = { Text(chat?.let { app.store.subtitle(it) }.orEmpty()) }, navigationIcon = { BackButton { nav.back() } }, scrollBehavior = sb,
            )
        },
        floatingActionButton = { if (canCreate) MediumExtendedFloatingActionButton({ Text(t(R.string.new_topic)) }, { Ic(R.drawable.ic_add) }, { create = true }, expanded = expanded) },
    ) { pad ->
        val t = m.topics
        when {
            t == null -> LoadingBox()
            t.isEmpty() -> EmptyState(R.drawable.ic_topic, t(R.string.no_topics))
            else -> LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = pad.calculateTopPadding() + 8.dp, bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                itemsIndexed(t, { _, x -> x.info.forumTopicId }) { i, x -> Box(Modifier.animateItem()) { TopicRow(m, x, i, t.size, manage) } }
            }
        }
    }
    if (create) TopicDialog(t(R.string.new_topic), "", true, { create = false }) { n, c -> m.create(n, c); create = false }
}

private val TOPIC_COLORS get() = listOf(0x6FB9F0, 0xFFD67E, 0xCB86DB, 0x8EEE98, 0xFF93B2, 0xFB6F5F)

@Composable
private fun TopicDialog(title: String, initial: String, colors: Boolean, close: () -> Unit, done: (String, Int) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    var color by remember { mutableIntStateOf(TOPIC_COLORS[0]) }
    AlertDialog(
        close, icon = { Ic(R.drawable.ic_topic) }, title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(name, { name = it.take(128) }, Modifier.fillMaxWidth(), label = { Text(t(R.string.name)) }, singleLine = true, shape = MaterialTheme.shapes.large)
                if (colors) Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    TOPIC_COLORS.forEach { c -> Box(Modifier.size(38.dp).clip(if (c == color) MaterialShapes.Cookie6Sided.toShape() else MaterialShapes.Circle.toShape()).background(Color(0xFF000000 or c.toLong())).clickable { color = c }, Alignment.Center) { if (c == color) Ic(R.drawable.ic_check, null, tint = Color.Black) } }
                }
            }
        },
        confirmButton = { Button({ done(name.trim(), color) }, ButtonDefaults.shapes(), enabled = name.isNotBlank()) { Text(t(R.string.save)) } },
        dismissButton = { TextButton(close, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}

@Composable
private fun TopicRow(m: TopicsModel, t: TdApi.ForumTopic, index: Int, count: Int, manage: Boolean) {
    val nav = LocalNav.current
    val store = MessaApp.instance.store
    val haptic = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    val own = manage || t.info.isOutgoing
    val muted = t.notificationSettings.let { !it.useDefaultMuteFor && it.muteFor > 0 }
    Box {
        SegmentedListItem(
            { nav.go(Route.Chat(m.chatId, t.info.forumTopicId)) }, ListItemDefaults.segmentedShapes(index, count), Modifier.fillMaxWidth().landingSpot(uz.messa.app.ui.Landing.topic(m.chatId, t.info.forumTopicId), if (t.isPinned) c.surfaceContainerHigh else c.surfaceContainerLow, 16.dp),
            leadingContent = { TopicIcon(t.info, 48) },
            supportingContent = { t.lastMessage?.let { x -> val who = if (x.isOutgoing) t(R.string.you) else store.senderName(x.senderId).substringBefore(' '); Text("$who: ${store.preview(x.content)}".replace('\n', ' '), maxLines = 2, overflow = TextOverflow.Ellipsis) } },
            trailingContent = {
                Column(horizontalAlignment = Alignment.End) {
                    Text(Fmt.short(t.lastMessage?.date ?: t.info.creationDate), style = MaterialTheme.typography.labelMedium)
                    if (t.unreadCount > 0) Badge(Modifier.padding(top = 6.dp), containerColor = if (muted) c.surfaceContainerHighest else c.primary, contentColor = if (muted) c.onSurfaceVariant else c.onPrimary) { Text(Fmt.count(t.unreadCount)) }
                    else if (t.isPinned) Ic(R.drawable.ic_push_pin_fill, t(R.string.pinned), Modifier.padding(top = 6.dp).size(16.dp))
                }
            },
            onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); menu = true },
            colors = ListItemDefaults.segmentedColors(containerColor = if (t.isPinned) c.surfaceContainerHigh else c.surfaceContainerLow),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t.info.name, Modifier.weight(1f, false), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (t.info.isClosed) { Spacer(Modifier.width(4.dp)); Ic(R.drawable.ic_lock, t(R.string.closed), Modifier.size(15.dp), c.onSurfaceVariant) }
                if (muted) { Spacer(Modifier.width(4.dp)); Ic(R.drawable.ic_notifications_off, t(R.string.muted), Modifier.size(15.dp), c.onSurfaceVariant) }
            }
        }
        PopupMenu(
            menu, { menu = false },
            listOf(
                buildList {
                    add(Triple(if (muted) t(R.string.unmute) else t(R.string.mute), if (muted) R.drawable.ic_notifications else R.drawable.ic_notifications_off) { m.mute(t); Unit })
                    if (manage) add(Triple(if (t.isPinned) t(R.string.unpin) else t(R.string.pin), R.drawable.ic_push_pin) { m.pin(t); Unit })
                    if (own) add(Triple(t(R.string.edit), R.drawable.ic_edit) { rename = true })
                    if (own) add(Triple(if (t.info.isClosed) t(R.string.reopen) else t(R.string.close), if (t.info.isClosed) R.drawable.ic_lock_open else R.drawable.ic_lock) { m.close(t); Unit })
                },
                buildList { if (manage && !t.info.isGeneral) add(Triple(t(R.string.delete), R.drawable.ic_delete) { delete = true }) },
            ),
        )
    }
    if (rename) TopicDialog(t(R.string.edit_topic), t.info.name, false, { rename = false }) { n, _ -> m.rename(t, n); rename = false }
    if (delete) AlertDialog(
        { delete = false }, icon = { Ic(R.drawable.ic_delete) }, title = { Text(t(R.string.delete_x, t.info.name)) }, text = { Text(t(R.string.all_messages_in_the_topic_will_be_delete)) },
        confirmButton = { Button({ delete = false; m.delete(t) }, ButtonDefaults.shapes()) { Text(t(R.string.delete)) } }, dismissButton = { TextButton({ delete = false }, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}
