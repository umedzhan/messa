package uz.messa.app.ui.chat

import uz.messa.app.ui.common.sideScroll
import uz.messa.app.i18n.t
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import kotlin.math.abs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import uz.messa.app.td.preview
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.Store
import uz.messa.app.td.copyable
import uz.messa.app.td.senderName
import uz.messa.app.td.service
import uz.messa.app.td.subtitle
import uz.messa.app.td.title
import uz.messa.app.td.typingText
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.landingPart
import uz.messa.app.ui.landingSpot
import uz.messa.app.ui.Route
import uz.messa.app.ui.chats.setMuted
import uz.messa.app.ui.common.BackButton
import uz.messa.app.ui.common.ChatAvatar
import uz.messa.app.ui.common.EmptyState
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.LinkOpener
import uz.messa.app.ui.common.Link
import uz.messa.app.ui.common.LoadingBox
import uz.messa.app.ui.common.SenderAvatar
import uz.messa.app.ui.common.copyText
import uz.messa.app.ui.common.storeRevision
import uz.messa.app.ui.emoji.EmojiField
import uz.messa.app.ui.emoji.PreviewText
import uz.messa.app.ui.emoji.StatusEmoji
import uz.messa.app.ui.emoji.emojiId
import uz.messa.app.ui.emoji.spans
import uz.messa.app.ui.rich.Block
import uz.messa.app.ui.rich.RichActions
import uz.messa.app.ui.theme.LocalSettings
import uz.messa.app.ui.theme.accentText
import kotlin.math.roundToInt

@Composable
fun ChatScreen(route: Route.Chat) {
    val model = viewModel(key = "chat_${route.chatId}_${route.topicId}_${route.messageId}") { ChatModel(route.chatId, route.topicId, route.messageId) }
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val rev = storeRevision()
    val chat = model.chat
    val fieldState = rememberTextFieldState()
    val text = remember(fieldState) { EmojiField(fieldState) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var invite by remember { mutableStateOf<Pair<String, TdApi.ChatInviteLinkInfo>?>(null) }
    var delete by remember { mutableStateOf<List<Long>?>(null) }
    var searching by remember { mutableStateOf(false) }
    val links = remember(nav) { LinkOpener(context, nav) { l, i -> invite = l to i } }
    val actions = remember(model, nav) { BubbleActions(model, { links.open(it, model.chatId) }) { m -> nav.go(Route.Media(m.chatId, m.id)) } }
    actions.callBack = uz.messa.app.ui.calls.rememberCaller()

    // Maxfiy chatda va himoyalangan kontentda skrinshot taqiqlanadi
    val activity = LocalActivity.current
    val secure = chat?.type is TdApi.ChatTypeSecret || chat?.hasProtectedContent == true
    DisposableEffect(secure) {
        if (secure) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (secure) activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    LifecycleResumeEffect(route.chatId) { app.notifier.openChatId = route.chatId; onPauseOrDispose { app.notifier.openChatId = 0; model.saveDraft(text.formatted()) } }
    LaunchedEffect(model.initialText) { model.initialText?.let { text.set(it.text, it.spans()); model.initialText = null } }
    LaunchedEffect(model) { model.toasts.collect { m -> launch { snack.showSnackbar(m) } } }
    LaunchedEffect(model) {
        model.scrollTo.collect { id ->
            if (id == 0L) list.animateScrollToItem(0)
            else model.items.indexOfFirst { i -> i is ChatItem.Bubble && i.msgs.any { it.id == id } || i is ChatItem.Service && i.msg.id == id }.takeIf { it >= 0 }?.let { list.scrollToItem(it, -300) }
        }
    }
    BotHost(model, text, links)
    model.reactPick?.let { m -> ReactionPickerSheet(m, model) { model.reactPick = null } }
    LaunchedEffect(model.highlight) { if (model.highlight != 0L) { delay(1600); model.highlight = 0 } }
    // Ko'rilganlarni belgilash va sahifalash
    LaunchedEffect(model, list) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.map { it.key } to model.items.size }.distinctUntilChanged().collect {
            val keys = it.first.toSet()
            if (app.notifier.foreground) model.viewed(model.items.filter { i -> i.key in keys }.flatMap { i -> when (i) { is ChatItem.Bubble -> i.msgs.map { m -> m.id }; is ChatItem.Service -> listOf(i.msg.id); else -> emptyList() } })
            val info = list.layoutInfo
            if (info.totalItemsCount > 0) {
                if ((info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 12) model.loadOlder()
                if ((info.visibleItemsInfo.firstOrNull()?.index ?: 0) <= 6) model.loadNewer()
            }
        }
    }
    // Pastda turganda yangi xabar ko'rinishi uchun: LazyColumn kalit bo'yicha eski joyida qoladi
    LaunchedEffect(model.items.firstOrNull()?.key) { if (model.atNewest && model.ready && list.firstVisibleItemIndex in 1..2) list.animateScrollToItem(0) }
    BackHandler(model.selected.isNotEmpty()) { model.selected = emptySet() }
    BackHandler(searching) { searching = false; model.clearSearch() }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snack, Modifier.padding(bottom = 88.dp)) },
        topBar = {
            Column {
                if (searching) SearchBarRow(model) { searching = false; model.clearSearch() }
                else ChatTopBar(model, chat, rev) { searching = true }
                model.pinned?.let { p ->
                    Surface({ model.jump(p.id, true) }, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Ic(R.drawable.ic_push_pin_fill, null, Modifier.size(20.dp))
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(t(R.string.pinned_message), style = MaterialTheme.typography.labelLargeEmphasized)
                                PreviewText(p.content)
                            }
                        }
                    }
                }
                uz.messa.app.ui.calls.VideoChatBanner(chat)
                MiniPlayer()
            }
        },
        bottomBar = { Box(Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))) { BottomArea(model, chat, text, rev) } },
    ) { pad ->
        // Xabarlar ro'yxati butun ekran bo'ylab: qadalgan xabar va yozish maydoni ustida "suzib" turadi
        Box(Modifier.fillMaxSize()) {
            uz.messa.app.ui.extra.ChatWallpaper(chat)
            when {
                !model.ready -> LoadingBox(Modifier.padding(pad))
                model.items.isEmpty() -> Box(Modifier.padding(pad)) { Empty(model, chat) }
                else -> LazyColumn(Modifier.fillMaxSize(), list, reverseLayout = true, contentPadding = PaddingValues(top = pad.calculateTopPadding() + 8.dp, bottom = pad.calculateBottomPadding() + 8.dp)) {
                    model.pending?.let { u ->
                        item("pending") {
                            Surface(Modifier.padding(start = 10.dp, end = 44.dp, top = 10.dp, bottom = 10.dp).widthIn(max = 340.dp), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                Column(Modifier.padding(vertical = 8.dp)) {
                                    when (val pc = u.content) {
                                        is TdApi.MessageRichMessage -> pc.message.blocks.forEach { Block(it, RichActions(actions.link) {}, MaterialTheme.colorScheme.onSurface, 0) }
                                        is TdApi.MessageText -> FormattedTextView(pc.text, actions.link, Modifier.padding(horizontal = 12.dp))
                                        else -> Unit
                                    }
                                    LinearWavyProgressIndicator(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth())
                                }
                            }
                        }
                    }
                    items(model.items, { it.key }, { it.javaClass }) { i ->
                        when (i) {
                            is ChatItem.Bubble -> MessageRow(i, model, chat, chat?.lastReadOutboxMessageId ?: 0, actions) { delete = it }
                            is ChatItem.Service -> if (uz.messa.app.ui.bot.isGift(i.msg.m.content)) uz.messa.app.ui.bot.GiftBubble(i.msg.m) else Pill(app.store.service(i.msg.m.content, i.msg.m.senderId).orEmpty())
                            is ChatItem.Day -> Pill(Fmt.day(i.date), true)
                            ChatItem.Unread -> Surface(Modifier.fillMaxWidth().padding(vertical = 8.dp), color = MaterialTheme.colorScheme.tertiaryContainer) { Text(t(R.string.new_messages), Modifier.padding(6.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLargeEmphasized) }
                        }
                    }
                    if (model.loadingOlder) item("older") { Box(Modifier.fillMaxWidth().padding(12.dp), Alignment.Center) { LoadingIndicator() } }
                }
            }
            val away by remember { derivedStateOf { list.firstVisibleItemIndex > 4 } }
            AnimatedVisibility(
                (away || !model.atNewest) && model.selected.isEmpty(), Modifier.align(Alignment.BottomEnd).padding(pad).padding(16.dp),
                enter = fadeIn() + scaleIn(MaterialTheme.motionScheme.fastSpatialSpec()), exit = fadeOut() + scaleOut(MaterialTheme.motionScheme.fastSpatialSpec()),
            ) {
                val n = chat?.unreadCount ?: 0
                // Soya = 0 shart: hwui botiq shakl soyasini hisoblashda RenderThread'ni cheksiz aylantiradi (ANR)
                BadgedBox({ if (n > 0 && route.topicId == 0) Badge { Text(Fmt.count(n)) } }) { SmallFloatingActionButton({ model.toNewest() }, shape = MaterialShapes.Cookie9Sided.toShape(), elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp)) { Ic(R.drawable.ic_keyboard_arrow_down, t(R.string.scroll_down)) } }
            }
            SelectToolbar(model, Modifier.align(Alignment.BottomCenter).padding(pad)) { delete = it }
        }
    }
    delete?.let { ids -> DeleteDialog(model, ids) { delete = null } }
    model.dialog?.let { (kind, m) ->
        val close = { model.dialog = null }
        when (kind) {
            "translate" -> uz.messa.app.ui.extra.TranslateDialog(m, close)
            "report" -> uz.messa.app.ui.extra.ReportDialog(m.chatId, longArrayOf(m.id), close)
            "history" -> uz.messa.app.ui.extra.EditHistoryDialog(m, close)
        }
    }
    invite?.let { (l, i) ->
        AlertDialog(
            { invite = null }, icon = { Ic(R.drawable.ic_group_add) }, title = { Text(i.title) }, text = { Text(listOf(t(R.string.x_members, i.memberCount), i.description).filter { it.isNotEmpty() }.joinToString("\n\n")) },
            confirmButton = {
                Button({
                    invite = null
                    app.td.post(TdApi.JoinChatByInviteLink(l)) { r -> scope.launch { when (r) { is TdApi.ChatJoinResultSuccess -> nav.openChat(r.chatId); is TdApi.ChatJoinResultRequestSent -> snack.showSnackbar(t(R.string.request_sent)); is TdApi.Error -> snack.showSnackbar(r.message); else -> snack.showSnackbar(t(R.string.couldn_t_join)) } } }
                }, ButtonDefaults.shapes()) { Text(if (i.createsJoinRequest) t(R.string.send_request) else t(R.string.join)) }
            },
            dismissButton = { TextButton({ invite = null }, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Empty(model: ChatModel, chat: TdApi.Chat?) {
    val store = model.store
    when {
        chat?.type is TdApi.ChatTypeSecret -> EmptyState(
            R.drawable.ic_lock_fill, t(R.string.secret_chat),
            t(R.string.messages_are_encrypted_only_on_these_two),
        )
        chat != null && store.user(chat)?.type is TdApi.UserTypeBot -> EmptyState(R.drawable.ic_auto_awesome, store.title(chat), t(R.string.start_the_bot)) { Button({ model.send("/start") }, ButtonDefaults.shapes()) { Text(t(R.string.start)) } }
        else -> EmptyState(R.drawable.ic_chat_bubble, t(R.string.no_messages_yet), t(R.string.be_the_first_to_start_the_conversation)) { if (chat != null && store.user(chat) != null) FilledTonalButton({ model.send("👋") }, ButtonDefaults.shapes()) { Text(t(R.string.say_hello)) } }
    }
}

@Composable
private fun ChatTopBar(model: ChatModel, chat: TdApi.Chat?, rev: Long, search: () -> Unit) {
    val nav = LocalNav.current
    val store = model.store
    val typing by store.typing.collectAsState()
    var menu by remember { mutableStateOf(false) }
    var ttl by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    var themes by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf(false) }
    val title = model.topic?.name ?: chat?.let { store.title(it) }.orEmpty()
    val sub = remember(rev, typing, model.topic) { chat?.let { c -> store.typingText(c, model.topicId) ?: if (model.topicId != 0) store.title(c) else store.subtitle(c) }.orEmpty() }
    TopAppBar(
        {
            Row(Modifier.clip(MaterialTheme.shapes.large).clickable { if (model.topicId != 0) nav.go(Route.Topics(model.chatId)) else nav.go(Route.Profile(model.chatId)) }.padding(4.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (model.topicId != 0) TopicIcon(model.topic, 44) else Box(Modifier.landingPart(uz.messa.app.ui.Landing.chat(model.chatId), "avatar", page = true)) { ChatAvatar(chat, 44.dp, online = chat?.let { store.user(it)?.status } is TdApi.UserStatusOnline && !store.isSelf(chat)) }
                Column(Modifier.padding(start = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (chat?.type is TdApi.ChatTypeSecret) { Ic(R.drawable.ic_lock_fill, t(R.string.secret), Modifier.size(16.dp), MaterialTheme.colorScheme.tertiary); Spacer(Modifier.width(4.dp)) }
                        Text(title, Modifier.weight(1f, false), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (model.topicId == 0 && chat != null && !store.isSelf(chat)) StatusEmoji((chat.emojiStatus ?: store.user(chat)?.emojiStatus).emojiId(), Modifier.padding(start = 4.dp).size(20.dp))
                    }
                    Text(sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (sub.endsWith("…") || sub == t(R.string.online)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        navigationIcon = { BackButton { nav.back() } },
        actions = {
            if (chat != null && chat.messageAutoDeleteTime > 0) IcButton(R.drawable.ic_timer, t(R.string.timer), tint = MaterialTheme.colorScheme.tertiary) { ttl = true }
            val callUser = chat?.takeIf { it.type is TdApi.ChatTypePrivate && !store.isSelf(it) }?.let { store.user(it) }?.takeIf { it.type is TdApi.UserTypeRegular }
            if (callUser != null) { val caller = uz.messa.app.ui.calls.rememberCaller(); IcButton(R.drawable.ic_call, t(R.string.call_short)) { caller(callUser.id) } }
            val videoCaller = uz.messa.app.ui.calls.rememberCaller(video = true)
            Box {
                IcButton(R.drawable.ic_more_vert, t(R.string.menu)) { menu = true }
                val muted = chat?.let { store.isMuted(it) } == true
                val privateChat = chat?.type is TdApi.ChatTypePrivate || chat?.type is TdApi.ChatTypeSecret
                val a = buildList {
                    if (callUser != null) add(Triple(t(R.string.video_call), R.drawable.ic_videocam) { videoCaller(callUser.id) })
                    if (chat?.type !is TdApi.ChatTypeSecret) add(Triple(t(R.string.search), R.drawable.ic_search, search))
                    add(Triple(if (muted) t(R.string.unmute) else t(R.string.mute), if (muted) R.drawable.ic_notifications else R.drawable.ic_notifications_off) { chat?.let { setMuted(it, !muted) }; Unit })
                    if (privateChat || chat?.type is TdApi.ChatTypeBasicGroup) add(Triple(t(R.string.auto_delete), R.drawable.ic_timer) { ttl = true })
                    if (callUser != null) add(Triple(t(R.string.send_gift), R.drawable.ic_card_giftcard) { model.botEvents.tryEmit(uz.messa.app.ui.bot.BotEvent.Gift(callUser.id)); Unit })
                }
                val sg = chat?.let { store.supergroup(it) }
                val admin = sg?.status.let { it is TdApi.ChatMemberStatusCreator || it is TdApi.ChatMemberStatusAdministrator }
                val joinGroup = uz.messa.app.ui.calls.rememberGroupJoiner()
                val look = buildList {
                    if (chat != null && chat.type !is TdApi.ChatTypeSecret && !(sg?.isChannel == true && !admin)) add(Triple(t(R.string.chat_theme), R.drawable.ic_palette) { themes = true })
                    if (chat != null) add(Triple(t(R.string.chat_wallpaper), R.drawable.ic_image) { nav.go(Route.Wallpapers(chat.id)) })
                    if (chat != null && admin && (chat.videoChat?.groupCallId ?: 0) == 0) add(Triple(t(R.string.start_video_chat), R.drawable.ic_groups) { joinGroup(chat.id) })
                    if (sg != null && admin) {
                        add(Triple(t(R.string.statistics), R.drawable.ic_poll) { nav.go(Route.Stats(chat.id)) })
                        add(Triple(t(R.string.boosts), R.drawable.ic_trending_up) { nav.go(Route.Boosts(chat.id)) })
                    }
                }
                val b = buildList {
                    if (privateChat) add(Triple(t(R.string.clear_history), R.drawable.ic_delete) { clear = true })
                    if (chat != null && !store.isSelf(chat) && chat.type !is TdApi.ChatTypeSecret) add(Triple(t(R.string.report), R.drawable.ic_flag) { report = true })
                }
                PopupMenu(menu, { menu = false }, listOf(a, look, b))
            }
        },
    )
    if (themes && chat != null) uz.messa.app.ui.extra.ChatThemeSheet(chat.id, { nav.go(Route.Wallpapers(chat.id)) }) { themes = false }
    if (report && chat != null) uz.messa.app.ui.extra.ReportDialog(chat.id, LongArray(0)) { report = false }
    if (ttl && chat != null) TtlDialog(chat) { s -> ttl = false; if (s >= 0) model.setTtl(s) }
    if (clear && chat != null) {
        var both by remember { mutableStateOf(false) }
        AlertDialog(
            { clear = false }, icon = { Ic(R.drawable.ic_delete) }, title = { Text(t(R.string.clear_history_2)) },
            text = { if (chat.canBeDeletedForAllUsers) Row(Modifier.clickable { both = !both }, verticalAlignment = Alignment.CenterVertically) { Checkbox(both, { both = it }); Text(t(R.string.also_for_the_other_person)) } else Text(t(R.string.all_messages_will_be_deleted_for_you)) },
            confirmButton = { Button({ clear = false; model.clearHistory(both) }, ButtonDefaults.shapes()) { Text(t(R.string.clear)) } }, dismissButton = { TextButton({ clear = false }, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
        )
    }
}

/** M3 Expressive guruhlangan menyu. */
@Composable
fun PopupMenu(expanded: Boolean, dismiss: () -> Unit, groups: List<List<Triple<String, Int, () -> Unit>>>, header: (@Composable () -> Unit)? = null) {
    val g = groups.filter { it.isNotEmpty() }
    DropdownMenuPopup(expanded, dismiss) {
        if (header != null) { header(); Spacer(Modifier.height(MenuDefaults.GroupSpacing)) }
        g.forEachIndexed { gi, items ->
            DropdownMenuGroup(MenuDefaults.groupShape(gi, g.size)) {
                items.forEachIndexed { i, (t, ic, f) ->
                    DropdownMenuItem({ dismiss(); f() }, { Text(t) }, MenuDefaults.itemShape(i, items.size).shape, leadingIcon = { Ic(ic, null, Modifier.size(MenuDefaults.LeadingIconSize)) })
                }
            }
            if (gi < g.lastIndex) Spacer(Modifier.height(MenuDefaults.GroupSpacing))
        }
    }
}

@Composable
private fun TtlDialog(chat: TdApi.Chat, done: (Int) -> Unit) {
    val secret = chat.type is TdApi.ChatTypeSecret
    val opts = if (secret) listOf(0, 5, 10, 30, 60, 3600, 86400, 604800) else listOf(0, 86400, 604800, 2678400)
    AlertDialog(
        { done(-1) }, icon = { Ic(R.drawable.ic_timer) }, title = { Text(if (secret) t(R.string.self_destruct_timer) else t(R.string.auto_delete)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                opts.forEach { s ->
                    val sel = chat.messageAutoDeleteTime == s
                    Surface({ done(s) }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = if (sel) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent) { Text(Fmt.ttl(s), Modifier.padding(14.dp), style = MaterialTheme.typography.bodyLargeEmphasized) }
                }
            }
        },
        confirmButton = { TextButton({ done(-1) }, ButtonDefaults.shapes()) { Text(t(R.string.close)) } },
    )
}

@Composable
private fun SearchBarRow(model: ChatModel, close: () -> Unit) {
    val app = LocalContext.current.messa
    var q by remember { mutableStateOf("") }
    var pos by remember { mutableIntStateOf(0) }
    var filter by remember { mutableIntStateOf(0) }
    var sender by remember { mutableStateOf<TdApi.MessageSender?>(null) }
    var pickSender by remember { mutableStateOf(false) }
    var list by remember { mutableStateOf(false) }
    val filters = listOf<Pair<String, () -> TdApi.SearchMessagesFilter?>>(
        t(R.string.all) to { null }, t(R.string.photos) to { TdApi.SearchMessagesFilterPhoto() }, t(R.string.videos) to { TdApi.SearchMessagesFilterVideo() },
        t(R.string.files) to { TdApi.SearchMessagesFilterDocument() }, t(R.string.links) to { TdApi.SearchMessagesFilterUrl() }, t(R.string.voice) to { TdApi.SearchMessagesFilterVoiceNote() },
        t(R.string.music) to { TdApi.SearchMessagesFilterAudio() }, "GIF" to { TdApi.SearchMessagesFilterAnimation() }, t(R.string.round_video) to { TdApi.SearchMessagesFilterVideoNote() },
        t(R.string.mentions) to { TdApi.SearchMessagesFilterMention() }, t(R.string.pinned) to { TdApi.SearchMessagesFilterPinned() },
    )
    LaunchedEffect(q, filter, sender) { delay(350); pos = 0; model.search(q, filters[filter].second(), sender) }
    val group = model.chat?.type.let { it is TdApi.ChatTypeBasicGroup || it is TdApi.ChatTypeSupergroup }
    Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
        TopAppBar(
            { OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), placeholder = { Text(t(R.string.search_in_chat)) }, singleLine = true, shape = CircleShape, colors = uz.messa.app.ui.common.searchColors()) },
            navigationIcon = { BackButton(close) },
            actions = {
                if (model.searchIds.isNotEmpty()) {
                    Text("${pos + 1}/${model.searchIds.size}", style = MaterialTheme.typography.labelLarge)
                    IcButton(R.drawable.ic_keyboard_arrow_up, t(R.string.previous), enabled = pos < model.searchIds.lastIndex) { pos++; model.jump(model.searchIds[pos], true) }
                    IcButton(R.drawable.ic_keyboard_arrow_down, t(R.string.next), enabled = pos > 0) { pos--; model.jump(model.searchIds[pos], true) }
                    IcButton(R.drawable.ic_menu, t(R.string.results_list), tint = if (list) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) { list = !list }
                }
            },
        )
        uz.messa.app.ui.common.LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (group) item("from") {
                androidx.compose.material3.FilterChip(sender != null, { if (sender != null) sender = null else pickSender = true }, {
                    Text(sender?.let { t(R.string.from_x, app.store.senderName(it)) } ?: t(R.string.from_whom), maxLines = 1)
                }, leadingIcon = { Ic(R.drawable.ic_person, null, Modifier.size(18.dp)) }, trailingIcon = if (sender != null) ({ Ic(R.drawable.ic_close, null, Modifier.size(16.dp)) }) else null)
            }
            items(filters.size) { i -> androidx.compose.material3.FilterChip(filter == i, { filter = i }, { Text(filters[i].first) }) }
        }
        if (list && model.searchResults.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
            items(model.searchResults.size) { i ->
                val m = model.searchResults[i]
                Row(Modifier.fillMaxWidth().clickable { pos = i; list = false; model.jump(m.id, true) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(app.store.senderName(m.senderId), style = MaterialTheme.typography.labelLargeEmphasized, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                        Text(app.store.preview(m.content), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Text(Fmt.full(m.date), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (pickSender) MemberPicker(model.chatId, { pickSender = false }) { sender = it; pickSender = false }
}

/** Guruh a'zolaridan birini tanlash (qidiruv bilan). */
@Composable
fun MemberPicker(chatId: Long, close: () -> Unit, pick: (TdApi.MessageSender) -> Unit) {
    val app = LocalContext.current.messa
    var q by remember { mutableStateOf("") }
    val members by produceState<List<TdApi.ChatMember>>(emptyList(), q) { delay(250); value = app.td.tryOrNull(TdApi.SearchChatMembers(chatId, q, 50, null))?.members?.toList().orEmpty() }
    AlertDialog(
        close, title = { Text(t(R.string.from_whom)) },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), placeholder = { Text(t(R.string.search)) }, singleLine = true, shape = CircleShape, colors = uz.messa.app.ui.common.searchColors())
                LazyColumn(Modifier.heightIn(max = 380.dp).padding(top = 8.dp)) {
                    items(members.size) { i ->
                        val mb = members[i]
                        Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { pick(mb.memberId) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            uz.messa.app.ui.common.SenderAvatar(mb.memberId, 36.dp)
                            Text(app.store.senderName(mb.memberId), Modifier.padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {}, dismissButton = { TextButton(close, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}

@Composable
fun MiniPlayer() {
    val app = LocalContext.current.messa
    val nav = LocalNav.current
    val s by app.audio.state.collectAsState()
    AnimatedVisibility(s.key.isNotEmpty()) {
        Surface({ nav.go(Route.Player) }, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).landingSpot(uz.messa.app.ui.Landing.PLAYER, MaterialTheme.colorScheme.tertiaryContainer, 28.dp), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
            Column {
                Row(Modifier.padding(start = 6.dp, end = 4.dp, top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    uz.messa.app.ui.media.Cover(s.track, 40.dp, MaterialShapes.Cookie9Sided.toShape(), s.playing, Modifier.landingPart(uz.messa.app.ui.Landing.PLAYER, "cover"))
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(s.title.ifEmpty { t(R.string.audio) }, style = MaterialTheme.typography.labelLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (s.artist.isNotEmpty()) Text(s.artist, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IcButton(if (s.playing) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill, t(R.string.play)) { app.audio.playPause() }
                    IcButton(R.drawable.ic_skip_next, t(R.string.next), enabled = s.index < s.count - 1) { app.audio.next() }
                    IcButton(R.drawable.ic_close, t(R.string.stop)) { app.audio.stop() }
                }
                LinearWavyProgressIndicator({ s.position }, Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 6.dp).height(6.dp), amplitude = { if (s.playing) 1f else 0f }, color = MaterialTheme.colorScheme.tertiary)
            }
        }
    }
}

@Composable
private fun Pill(t: String, strong: Boolean = false) = Box(Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 32.dp), Alignment.Center) {
    Surface(shape = CircleShape, color = if (strong) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh) {
        Text(t, Modifier.padding(horizontal = 14.dp, vertical = 5.dp), style = if (strong) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

@Composable
private fun MessageRow(item: ChatItem.Bubble, model: ChatModel, chat: TdApi.Chat?, lastRead: Long, a: BubbleActions, askDelete: (List<Long>) -> Unit) {
    val m = item.msgs.last().m
    val store = model.store
    val c = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val settings = LocalSettings.current
    val compact = settings.compactChat
    // Ixcham rejimda hammasi chapda, pufaksiz, ekran bo'ylab (o'zimnikilar ham avatar va ism bilan)
    val mine = m.isOutgoing && !m.isChannelPost && !compact
    val group = chat?.type is TdApi.ChatTypeBasicGroup || (chat?.type as? TdApi.ChatTypeSupergroup)?.isChannel == false || chat != null && store.isSelf(chat) && m.forwardInfo != null
    val ids = item.msgs.map { it.id }
    val selected = ids.any { it in model.selected }
    val selecting = model.selected.isNotEmpty()
    val flash by animateFloatAsState(if (model.highlight in ids) .25f else 0f, MaterialTheme.motionScheme.slowEffectsSpec(), label = "flash")
    val pickScale by animateFloatAsState(if (selected) .96f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "pick")
    val offset = remember(m.id) { Animatable(0f) }
    val spring = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    fun toggle() { model.selected = if (selected) model.selected - ids.toSet() else model.selected + ids }
    val bareMsg = bare(m.content) && item.msgs.size == 1
    // Uzun xabar ham kimniki ekani bilinib tursin: qarama-qarshi chetda kattaroq joy qoladi (avatarli guruhda kamroq)
    val far = if (group && !mine) 28.dp else 44.dp

    Row(
        Modifier.fillMaxWidth().background(if (selected) c.primary.copy(alpha = .12f) else c.tertiary.copy(alpha = flash.coerceIn(0f, 1f)))
            .pointerInput(selecting) {
                if (selecting) return@pointerInput
                // Faqat chapga: o'ngga surish ilovaning "orqaga" gesture'iga tegishli
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val slop = viewConfiguration.touchSlop
                    var total = Offset.Zero
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                        if (!ch.pressed || ch.isConsumed) return@awaitEachGesture
                        total += ch.positionChange()
                        if (abs(total.y) > slop && abs(total.y) >= abs(total.x) || total.x > slop) return@awaitEachGesture
                        if (total.x < -slop && -total.x > abs(total.y) * 1.5f) { ch.consume(); break }
                    }
                    horizontalDrag(down.id) { ch -> val d = ch.positionChange().x; ch.consume(); scope.launch { offset.snapTo((offset.value + d * .6f).coerceIn(-180f, 0f)) } }
                    scope.launch {
                        if (offset.value < -110f) { haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate); model.editing = null; model.replyTo = m }
                        offset.animateTo(0f, spring)
                    }
                }
            }
            .padding(start = if (mine) far else 10.dp, end = if (mine || compact) 10.dp else far, top = if (item.first) 6.dp else 1.5.dp, bottom = 1.5.dp).offset { IntOffset(offset.value.roundToInt(), 0) }.scale(pickScale),
        if (mine) Arrangement.End else Arrangement.Start, if (compact) Alignment.Top else Alignment.Bottom,
    ) {
        if (compact) {
            if (item.first) SenderAvatar(m.senderId, 36.dp, Modifier.clip(CircleShape).clickable { openSender(m.senderId, nav, a) }) else Spacer(Modifier.width(36.dp))
            Spacer(Modifier.width(8.dp))
        } else if (group && !mine) {
            if (item.last) SenderAvatar(m.senderId, 36.dp, Modifier.clip(CircleShape).clickable { openSender(m.senderId, nav, a) }) else Spacer(Modifier.width(36.dp))
            Spacer(Modifier.width(6.dp))
        }
        Column(if (compact) Modifier.weight(1f) else Modifier.widthIn(max = 340.dp).weight(1f, false), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
            val r = settings.bubbleRadius.dp
            val s = 6.dp
            val shape = if (mine) RoundedCornerShape(r, if (item.first) r else s, if (item.last) r else s, r) else RoundedCornerShape(if (item.first) r else s, r, r, if (item.last) r else s)
            val bg = if (mine) c.primaryContainer else c.surfaceContainerHigh
            val fg = if (mine) c.onPrimaryContainer else c.onSurface
            // Giveaway kartasi dialog ochadi - u asosiy ranglarda qoladi
            val own = mine && !bareMsg && m.content !is TdApi.MessageGiveaway
            val scheme = if (own) remember(c) { ownBubble(c) } else c
            Box {
                MaterialTheme(colorScheme = scheme) { Surface(Modifier.then(if (compact) Modifier.fillMaxWidth() else Modifier), shape = shape, color = if (bareMsg || compact) Color.Transparent else bg, contentColor = if (compact) c.onSurface else fg) {
                    TailLayout(
                        item.msgs, Modifier.combinedClickable(
                            onClick = { if (selecting) toggle() else model.menuFor = m.id },
                            onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); toggle() },
                            onDoubleClick = if (selecting) null else ({ haptic.performHapticFeedback(HapticFeedbackType.Confirm); model.react(m, TdApi.ReactionTypeEmoji("❤")) }),
                        ).padding(if (bareMsg) 0.dp else 4.dp).padding(vertical = if (bareMsg) 0.dp else 2.dp),
                        { MetaRow(m, lastRead, false, Modifier.padding(horizontal = 10.dp).padding(top = 2.dp, bottom = 3.dp)) },
                    ) {
                        if (compact && item.first) Row(Modifier.padding(horizontal = 12.dp).padding(top = 2.dp), verticalAlignment = Alignment.Bottom) {
                            Text(store.senderName(m.senderId), Modifier.weight(1f, false), style = MaterialTheme.typography.labelLargeEmphasized, color = if (m.isOutgoing) c.primary else accentText(Store.senderId(m.senderId)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        else if (group && !mine && item.first && !bareMsg) Text(store.senderName(m.senderId), Modifier.padding(horizontal = 12.dp).padding(top = 4.dp), style = MaterialTheme.typography.labelLargeEmphasized, color = accentText(Store.senderId(m.senderId)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (m.forwardInfo != null) ForwardView(m, Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                        if (m.viaBotUserId != 0L) { val bot = store.users[m.viaBotUserId]?.usernames?.activeUsernames?.firstOrNull().orEmpty(); Text(t(R.string.via_x, bot), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.labelMedium, color = c.primary) }
                        if (m.replyTo != null) ReplyView(m, a, Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        ContentView(item.msgs, a, if (compact) c.onSurface else fg)
                        ReactionsRow(item.msgs.firstOrNull { !it.m.interactionInfo?.reactions?.reactions.isNullOrEmpty() }?.m ?: m, a, Modifier.padding(horizontal = 8.dp).padding(top = 6.dp))
                    }
                } }
                if (model.menuFor == m.id) MessageMenu(m, item.msgs, model, a) { askDelete(ids) }
            }
            val replies = item.msgs.firstNotNullOfOrNull { it.m.interactionInfo?.replyInfo }
            if (m.isChannelPost && replies != null) FilledTonalButton({
                scope.launch { val t = model.thread(m); if (t != null) nav.openChat(t.chatId, 0, t.messages.lastOrNull()?.id ?: t.messageThreadId) }
            }, ButtonDefaults.shapes(), Modifier.padding(top = 3.dp)) { Ic(R.drawable.ic_comment, null, Modifier.size(18.dp)); Text(if (replies.replyCount == 0) t(R.string.leave_a_comment) else t(R.string.x_comments, Fmt.count(replies.replyCount)), Modifier.padding(start = 8.dp)) }
            InlineKeyboard(m, a)
        }
    }
}

private fun openSender(s: TdApi.MessageSender, nav: uz.messa.app.ui.NavModel, a: BubbleActions) { if (s is TdApi.MessageSenderUser) a.link(Link.User(s.userId)) else if (s is TdApi.MessageSenderChat) nav.go(Route.Profile(s.chatId)) }

@Composable
private fun MessageMenu(m: TdApi.Message, msgs: List<Msg>, model: ChatModel, a: BubbleActions, askDelete: () -> Unit) {
    val context = LocalContext.current
    val td = context.messa.td
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val props by produceState<TdApi.MessageProperties?>(null, m.id) { value = td.tryOrNull(TdApi.GetMessageProperties(m.chatId, m.id)) }
    val reactions by produceState<List<TdApi.AvailableReaction>>(emptyList(), m.id) { value = td.tryOrNull(TdApi.GetMessageAvailableReactions(m.chatId, m.id, 8))?.let { (it.topReactions + it.popularReactions).filter { r -> !r.needsPremium }.distinctBy { r -> (r.type as? TdApi.ReactionTypeEmoji)?.emoji ?: r } }.orEmpty() }
    val p = props
    val cap = msgs.firstNotNullOfOrNull { x -> x.m.content.copyable() }
    val failed = m.sendingState is TdApi.MessageSendingStateFailed
    val main = buildList<Triple<String, Int, () -> Unit>> {
        if (failed) add(Triple(t(R.string.retry), R.drawable.ic_refresh) { model.resend(m) })
        if (p?.canBeReplied == true) add(Triple(t(R.string.reply_3), R.drawable.ic_reply) { model.editing = null; model.replyTo = m })
        if (p?.canBeEdited == true && m.content !is TdApi.MessageRichMessage) add(Triple(t(R.string.edit), R.drawable.ic_edit) { model.startEdit(m) })
        if (cap != null && m.canBeSaved) add(Triple(t(R.string.copy), R.drawable.ic_content_copy) { context.copyText(cap) })
        if (p?.canBeForwarded == true) add(Triple(t(R.string.forward), R.drawable.ic_forward) { nav.go(Route.Forward(m.chatId, msgs.map { it.id })) })
    }
    val more = buildList<Triple<String, Int, () -> Unit>> {
        if (p?.canBePinned == true) add(Triple(if (m.isPinned) t(R.string.unpin) else t(R.string.pin), if (m.isPinned) R.drawable.ic_keep_off else R.drawable.ic_push_pin) { model.pin(m) })
        if (p?.canGetLink == true) add(Triple(t(R.string.copy_link), R.drawable.ic_link) { scope.launch { td.tryOrNull(TdApi.GetMessageLink(m.chatId, m.id, 0, 0, "", false, false))?.let { context.copyText(it.link) } } })
        if (p?.canRecognizeSpeech == true) add(Triple(t(R.string.transcribe), R.drawable.ic_translate) { model.transcribe(m) })
        if (uz.messa.app.ui.extra.textOf(m.content)?.text?.isNotBlank() == true) add(Triple(t(R.string.translate), R.drawable.ic_translate) { model.dialog = "translate" to m })
        if (m.editDate > 0) add(Triple(t(R.string.edit_history), R.drawable.ic_history) { model.dialog = "history" to m })
        if (p?.canGetStatistics == true) add(Triple(t(R.string.statistics), R.drawable.ic_poll) { nav.go(Route.Stats(m.chatId)) })
        if (p?.canReportChat == true) add(Triple(t(R.string.report), R.drawable.ic_flag) { model.dialog = "report" to m })
        (m.content as? TdApi.MessageAudio)?.let { a -> add(Triple(t(R.string.add_to_profile), R.drawable.ic_library_music) { scope.launch { uz.messa.app.ui.media.ProfileMusic.add(context, uz.messa.app.ui.media.Track.of(a.audio, "m${m.id}")) } }) }
        add(Triple(t(R.string.choose), R.drawable.ic_check_circle) { model.selected = model.selected + msgs.map { it.id } })
        if (p?.canBeDeletedForAllUsers == true || p?.canBeDeletedOnlyForSelf == true) add(Triple(t(R.string.delete), R.drawable.ic_delete, askDelete))
    }
    PopupMenu(true, { model.menuFor = 0 }, listOf(main, more), header = if (reactions.isEmpty()) null else ({
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 2.dp) {
            Row(Modifier.widthIn(max = 280.dp).sideScroll().padding(6.dp)) {
                reactions.take(24).forEach { r -> Box(Modifier.size(42.dp).clip(MaterialShapes.Cookie9Sided.toShape()).clickable { model.menuFor = 0; model.react(m, r.type) }, Alignment.Center) { ReactionGlyph(r.type, 26) } }
                Box(Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer).clickable { model.menuFor = 0; model.reactPick = m }, Alignment.Center) { Ic(R.drawable.ic_add, t(R.string.more_reactions), tint = MaterialTheme.colorScheme.onSecondaryContainer) }
            }
        }
    }))
}

@Composable
private fun SelectToolbar(model: ChatModel, modifier: Modifier, askDelete: (List<Long>) -> Unit) {
    val context = LocalContext.current
    val nav = LocalNav.current
    AnimatedVisibility(model.selected.isNotEmpty(), modifier.padding(bottom = 12.dp), enter = fadeIn() + scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec(), .6f), exit = fadeOut() + scaleOut(MaterialTheme.motionScheme.fastSpatialSpec(), .6f)) {
        val msgs = model.selected.sorted().mapNotNull { model.message(it) }
        HorizontalFloatingToolbar(
            true, colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
            leadingContent = { IcButton(R.drawable.ic_close, t(R.string.cancel)) { model.selected = emptySet() }; Text("${model.selected.size}", Modifier.padding(horizontal = 8.dp).align(Alignment.CenterVertically), style = MaterialTheme.typography.titleMediumEmphasized) },
        ) {
            if (msgs.size == 1) IcButton(R.drawable.ic_reply, t(R.string.reply)) { model.replyTo = msgs[0]; model.selected = emptySet() }
            if (msgs.all { it.canBeSaved } && msgs.any { it.content.copyable() != null }) IcButton(R.drawable.ic_content_copy, t(R.string.copy)) { context.copyText(msgs.mapNotNull { it.content.copyable() }.joinToString("\n\n")); model.selected = emptySet() }
            if (model.chat?.type !is TdApi.ChatTypeSecret && msgs.all { it.canBeSaved }) IcButton(R.drawable.ic_forward, t(R.string.forward)) { val l = model.selected.sorted(); model.selected = emptySet(); nav.go(Route.Forward(model.chatId, l)) }
            IcButton(R.drawable.ic_delete, t(R.string.delete)) { askDelete(model.selected.toList()) }
        }
    }
}

@Composable
private fun DeleteDialog(model: ChatModel, ids: List<Long>, close: () -> Unit) {
    val td = LocalContext.current.messa.td
    val all by produceState<Pair<Boolean, Boolean>?>(null, ids) {
        val l = ids.take(50).map { td.tryOrNull(TdApi.GetMessageProperties(model.chatId, it)) }
        value = l.all { it?.canBeDeletedForAllUsers == true } to l.all { it?.canBeDeletedOnlyForSelf == true }
    }
    var revoke by remember { mutableStateOf(true) }
    val s = all ?: return
    AlertDialog(
        close, icon = { Ic(R.drawable.ic_delete) }, title = { Text(if (ids.size == 1) t(R.string.delete_message) else t(R.string.delete_x_messages, ids.size)) },
        text = {
            when {
                s.first && s.second -> Row(Modifier.clickable { revoke = !revoke }, verticalAlignment = Alignment.CenterVertically) { Checkbox(revoke, { revoke = it }); Text(t(R.string.delete_for_everyone)) }
                s.first -> Text(t(R.string.will_be_deleted_for_everyone))
                s.second -> Text(t(R.string.will_be_deleted_only_for_you))
                else -> Text(t(R.string.some_of_the_selected_messages_can_t_be_d))
            }
        },
        confirmButton = { Button({ close(); model.delete(ids, if (s.first && s.second) revoke else s.first) }, ButtonDefaults.shapes(), enabled = s.first || s.second, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)) { Text(t(R.string.delete)) } },
        dismissButton = { TextButton(close, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}

@Composable
private fun BottomArea(model: ChatModel, chat: TdApi.Chat?, text: EmojiField, @Suppress("UNUSED_PARAMETER") rev: Long) {
    if (chat == null) return
    val store = model.store
    val nav = LocalNav.current
    // Fonsiz: tugma/yozuv xabarlar ustida suzib turadi (yozish maydoni kabi)
    @Composable fun bar(label: String, action: (() -> Unit)?) = Box(Modifier.fillMaxWidth().padding(12.dp), Alignment.Center) {
        if (action == null) Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) { Text(label, Modifier.padding(horizontal = 20.dp, vertical = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center) }
        else { val h = ButtonDefaults.MediumContainerHeight; Button(action, ButtonDefaults.shapesFor(h), Modifier.fillMaxWidth().height(h)) { Text(label, style = ButtonDefaults.textStyleFor(h)) } }
    }
    val sg = store.supergroup(chat)
    val st = sg?.status ?: (chat.type as? TdApi.ChatTypeBasicGroup)?.let { store.basicGroups[it.basicGroupId]?.status }
    val admin = st is TdApi.ChatMemberStatusCreator || st is TdApi.ChatMemberStatusAdministrator
    val secret = store.secret(chat)
    when {
        secret?.state is TdApi.SecretChatStatePending -> bar(if (secret.isOutbound) t(R.string.waiting_for_the_other_person_to_come_onl) else t(R.string.exchanging_keys), null)
        secret?.state is TdApi.SecretChatStateClosed -> bar(t(R.string.delete_secret_chat)) { uz.messa.app.ui.chats.deleteChat(chat, false); nav.back() }
        chat.blockList is TdApi.BlockListMain -> bar(t(R.string.unblock)) { model.unblock(TdApi.MessageSenderUser(Store.userId(chat))) }
        store.user(chat)?.type is TdApi.UserTypeDeleted -> bar(t(R.string.this_account_was_deleted), null)
        st is TdApi.ChatMemberStatusBanned -> bar(t(R.string.you_were_removed_from_this_chat), null)
        sg != null && (st is TdApi.ChatMemberStatusLeft && (sg.isChannel || sg.joinToSendMessages) || (st as? TdApi.ChatMemberStatusRestricted)?.isMember == false) -> bar(if (sg.joinByRequest) t(R.string.send_request) else t(R.string.join)) { model.join() }
        st is TdApi.ChatMemberStatusLeft && sg == null -> bar(t(R.string.you_are_not_a_member_of_this_group), null)
        sg?.isChannel == true && !(st is TdApi.ChatMemberStatusCreator || (st as? TdApi.ChatMemberStatusAdministrator)?.rights?.canPostMessages == true) ->
            store.isMuted(chat).let { muted -> bar(if (muted) t(R.string.unmute) else t(R.string.mute)) { setMuted(chat, !muted) } }
        model.topic?.isClosed == true && !admin && model.topic?.isOutgoing != true -> bar(t(R.string.this_topic_is_closed), null)
        !admin && ((st as? TdApi.ChatMemberStatusRestricted)?.permissions?.canSendBasicMessages == false || st != null && !chat.permissions.canSendBasicMessages) -> bar(t(R.string.writing_is_restricted_here), null)
        else -> Composer(model, text)
    }
}
