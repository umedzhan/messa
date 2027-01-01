package uz.messa.app.ui.chats

import uz.messa.app.ui.common.edgeSwipe
import uz.messa.app.i18n.t
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animate
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import kotlin.math.roundToInt
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import uz.messa.app.ui.common.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.Store
import uz.messa.app.td.title
import uz.messa.app.ui.Landing
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.landingPart
import uz.messa.app.ui.landingSpot
import uz.messa.app.ui.Route
import uz.messa.app.ui.chat.MiniPlayer
import uz.messa.app.ui.common.ChatAvatar
import uz.messa.app.ui.common.EmptyState
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.LoadingBox
import uz.messa.app.ui.common.SectionTitle
import uz.messa.app.ui.common.StoryRing
import uz.messa.app.ui.common.UserAvatar
import uz.messa.app.ui.common.avatarShape
import uz.messa.app.ui.common.storeRevision
import uz.messa.app.ui.emoji.EmojiText
import uz.messa.app.ui.emoji.PreviewText
import uz.messa.app.ui.emoji.StatusEmoji
import uz.messa.app.ui.emoji.appendWithEmoji
import uz.messa.app.ui.emoji.emojiContent
import uz.messa.app.ui.stories.copyToCache

@Composable
fun openRow(): (Long) -> Unit {
    val nav = LocalNav.current
    val store = LocalContext.current.messa.store
    return { id -> if (store.chats[id]?.let { store.supergroup(it)?.isForum } == true) nav.go(Route.Topics(id)) else nav.openChat(id, replace = true) }
}

@Composable
fun ChatsScreen(bottomPadding: PaddingValues, actionsBottom: androidx.compose.ui.unit.Dp = bottomPadding.calculateBottomPadding(), onSelecting: (Boolean) -> Unit = {}) {
    val app0 = LocalContext.current.messa
    val folders0 by app0.store.folders.collectAsState()
    val mainPos0 by app0.store.mainListPosition.collectAsState()
    val lists = remember(folders0, mainPos0) {
        buildList<TdApi.ChatList> { folders0.forEach { add(TdApi.ChatListFolder(it.id)) }; add(mainPos0.coerceIn(0, size), TdApi.ChatListMain()) }
    }
    val pager = rememberPagerState(lists.indexOfFirst { it is TdApi.ChatListMain }.coerceAtLeast(0)) { lists.size }
    val first = viewModel(key = "list_main") { ChatListModel(false, TdApi.ChatListMain()) }
    var current by remember { mutableStateOf(first) }
    val m = current
    val app = LocalContext.current.messa
    val nav = LocalNav.current
    val density = LocalDensity.current
    val folders by app.store.folders.collectAsState()
    val mainPos by app.store.mainListPosition.collectAsState()
    val connection by app.store.connection.collectAsState()
    val unread by app.store.unread.collectAsState()
    val list = lists.getOrElse(pager.currentPage) { TdApi.ChatListMain() }
    val scope = rememberCoroutineScope()
    var menu by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    val selecting = m.selected.isNotEmpty()
    BackHandler(selecting) { m.selected = emptySet() }
    androidx.compose.runtime.DisposableEffect(selecting) { onSelecting(selecting); onDispose { onSelecting(false) } }
    BackHandler(menu) { menu = false }
    BackHandler(searching) { searching = false }

    // Hikoyalar qatori ro'yxat bilan birga yig'iladi: avval u, keyin ro'yxat scroll bo'ladi
    val max = with(density) { 108.dp.toPx() }
    // Saqlanadi: chatdan qaytganda ro'yxat qanday qolgan bo'lsa shunday turadi, chat o'z qatoriga aniq tushadi
    var off by rememberSaveable { mutableFloatStateOf(0f) }
    val snap = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val collapse = remember(max) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y >= 0) return Offset.Zero
                val c = available.y.coerceAtLeast(-max - off)
                off += c
                return Offset(0f, c)
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y <= 0) return Offset.Zero
                val c = available.y.coerceAtMost(-off)
                off += c
                return Offset(0f, c)
            }
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val v = off
                if (v < 0f && v > -max) animate(v, if (v < -max / 2) -max else 0f, animationSpec = snap) { x, _ -> off = x }
                return super.onPostFling(consumed, available)
            }
        }
    }
    val fraction = if (max > 0) -off / max else 0f

    Box(Modifier.fillMaxSize().nestedScroll(collapse)) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.background(MaterialTheme.colorScheme.surface).statusBarsPadding()) {
                Header(connection, fraction, { searching = true }) { nav.go(Route.MyProfile) }
                Box(
                    Modifier.fillMaxWidth().clipToBounds().layout { mm, c ->
                        val pl = mm.measure(c)
                        val h = (pl.height + off).roundToInt().coerceAtLeast(0)
                        layout(pl.width, h) { pl.placeRelative(0, h - pl.height) }
                    }.graphicsLayer { alpha = 1f - fraction; val k = 1f - fraction * .15f; scaleX = k; scaleY = k },
                ) { StoriesRow() }
                MiniPlayer()
                if (folders.isNotEmpty()) FolderTabs(folders, mainPos, pager.currentPage, unread) { l -> lists.indexOfFirst { Store.same(it, l) }.takeIf { it >= 0 }?.let { scope.launch { pager.animateScrollToPage(it) } } }
            }
            // Jildlar sahifalari: o'rtadan chapga/o'ngga surish keyingi jildga o'tkazadi
            HorizontalPager(pager, Modifier.fillMaxSize().edgeSwipe(pager, 100.dp, left = 200.dp), key = { Store.listKey(lists[it]) }, beyondViewportPageCount = 0) { page ->
                val l = lists[page]
                val pm = viewModel(key = "list_" + Store.listKey(l)) { ChatListModel(false, l) }
                val pr by pm.rows.collectAsState()
                if (page == pager.currentPage) SideEffect { current = pm }
                ChatList(
                    pm, pr, PaddingValues(bottom = bottomPadding.calculateBottomPadding() + 104.dp, top = 4.dp),
                    header = { if (l is TdApi.ChatListMain) item("archive") { ArchiveRow() } },
                )
            }
        }

        AnimatedVisibility(
            !selecting && !searching, Modifier.align(Alignment.BottomEnd).padding(bottom = bottomPadding.calculateBottomPadding()),
            enter = fadeIn() + scaleIn(MaterialTheme.motionScheme.fastSpatialSpec()), exit = fadeOut() + scaleOut(MaterialTheme.motionScheme.fastSpatialSpec()),
        ) { NewMenu(menu) { menu = it } }
        SelectionToolbar(m, false, Modifier.align(Alignment.BottomCenter).padding(bottom = actionsBottom))
        AnimatedVisibility(
            searching, enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) + scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec(), .9f, TransformOrigin(.9f, .05f)),
            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) + scaleOut(MaterialTheme.motionScheme.fastSpatialSpec(), .9f, TransformOrigin(.9f, .05f)),
        ) { SearchOverlay(bottomPadding.calculateBottomPadding()) { searching = false } }
    }
}

@Composable
private fun Header(connection: TdApi.ConnectionState, fraction: Float, search: () -> Unit, profile: () -> Unit) {
    val app = LocalContext.current.messa
    val nav = LocalNav.current
    storeRevision()
    val me = app.store.me
    Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.clip(MaterialShapes.Cookie9Sided.toShape()).clickable(onClick = profile)) { UserAvatar(me, 40.dp, shape = MaterialShapes.Cookie9Sided.toShape()) }
        Spacer(Modifier.width(12.dp))
        // Sarlavha qolgan joyni oladi: uzun holat matni tugmalarni siqib chiqarmaydi
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            val ready = connection is TdApi.ConnectionStateReady
            AnimatedContent(ready, label = "title", transitionSpec = { (fadeIn() + scaleIn(initialScale = .9f)).togetherWith(fadeOut()) }) { ok ->
                if (ok) Text("Messa", style = MaterialTheme.typography.headlineSmallEmphasized, color = MaterialTheme.colorScheme.primary)
                else Row(verticalAlignment = Alignment.CenterVertically) {
                    LoadingIndicator(Modifier.size(28.dp))
                    Text(
                        when (connection) { is TdApi.ConnectionStateWaitingForNetwork -> t(R.string.waiting_for_network); is TdApi.ConnectionStateUpdating -> t(R.string.updating); is TdApi.ConnectionStateConnectingToProxy -> t(R.string.proxy); else -> t(R.string.connecting) },
                        Modifier.padding(start = 6.dp), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // Yig'ilganda hikoyalar sarlavha yonida kichik dastaga aylanadi
            val rev by app.store.storyRevision.collectAsState()
            val top = remember(rev) { app.store.activeStories.values.filter { it.list is TdApi.StoryListMain && it.order != 0L && it.chatId != app.store.selfId }.sortedByDescending { it.order }.take(3) }
            if (fraction > .55f && top.isNotEmpty()) Box(Modifier.padding(start = 12.dp).graphicsLayer { alpha = ((fraction - .55f) / .45f).coerceIn(0f, 1f) }.clip(CircleShape).clickable { nav.go(Route.StoryViewer(top[0].chatId)) }.padding(4.dp)) {
                top.forEachIndexed { i, s -> ChatAvatar(app.store.chats[s.chatId], 30.dp, Modifier.padding(start = (i * 18).dp).border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)) }
            }
        }
        // PIN o'rnatilgan bo'lsa - ilovani shu yerning o'zida qulflash
        val settings = uz.messa.app.ui.theme.LocalSettings.current
        if (settings.passcode.isNotEmpty()) {
            val haptic = LocalHapticFeedback.current
            FilledTonalIconButton({ haptic.performHapticFeedback(HapticFeedbackType.Confirm); uz.messa.app.ui.extra.AppLock.lock(settings) }, IconButtonDefaults.shapes(), Modifier.size(48.dp)) { Ic(R.drawable.ic_lock, t(R.string.lock_now)) }
            Spacer(Modifier.width(4.dp))
        }
        FilledTonalIconButton(search, IconButtonDefaults.shapes(), Modifier.size(48.dp)) { Ic(R.drawable.ic_search, t(R.string.search)) }
    }
}

@Composable
private fun SearchOverlay(bottom: androidx.compose.ui.unit.Dp, close: () -> Unit) {
    val sm = viewModel { SearchModel() }
    var q by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { sm.query(""); focus.requestFocus() }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(Modifier.weight(1f).height(56.dp), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IcButton(R.drawable.ic_arrow_back, t(R.string.close), onClick = close)
                        BasicTextField(
                            q, { q = it; sm.query(it) }, Modifier.weight(1f).focusRequester(focus), singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            decorationBox = { inner -> Box { if (q.isEmpty()) Text(t(R.string.chats_channels_messages), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge); inner() } },
                        )
                        if (q.isNotEmpty()) IcButton(R.drawable.ic_close, t(R.string.clear)) { q = ""; sm.query("") }
                    }
                }
            }
            SearchResults(sm, q, bottom, close)
        }
    }
}

@Composable
private fun NewMenu(open: Boolean, set: (Boolean) -> Unit) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pick = uz.messa.app.ui.stories.rememberStoryPicker()
    data class A(val t: String, val i: Int, val f: () -> Unit)
    val actions = listOf(
        A(t(R.string.story_2), R.drawable.ic_amp_stories) { pick() },
        A(t(R.string.channel_2), R.drawable.ic_campaign) { nav.go(Route.NewGroup(true)) },
        A(t(R.string.group_2), R.drawable.ic_group_add) { nav.go(Route.NewGroup(false)) },
        A(t(R.string.secret_chat), R.drawable.ic_lock) { nav.go(Route.PickContact(true)) },
        A(t(R.string.new_chat), R.drawable.ic_person_add) { nav.go(Route.PickContact(false)) },
    )
    FloatingActionButtonMenu(open, button = {
        ToggleFloatingActionButton(open, set) {
            val p = checkedProgress
            Ic(if (p > .5f) R.drawable.ic_close else R.drawable.ic_edit, t(R.string.new_s), Modifier.animateIcon({ p }), if (p > .5f) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }) {
        actions.forEach { a -> FloatingActionButtonMenuItem({ set(false); a.f() }, { Text(a.t) }, { Ic(a.i) }) }
    }
}

@Composable
private fun FolderTabs(folders: List<TdApi.ChatFolderInfo>, mainPos: Int, selected: Int, unread: Map<String, Int>, onSelect: (TdApi.ChatList) -> Unit) {
    val items = buildList {
        folders.forEach { add(it.name.text to (TdApi.ChatListFolder(it.id) as TdApi.ChatList)) }
        add(mainPos.coerceIn(0, size), TdApi.FormattedText(t(R.string.all), emptyArray()) to TdApi.ChatListMain())
    }
    // Sahifa surilganda tanlangan jild tugmasi ko'rinadigan joyga keladi
    val row = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(selected) { if (selected in items.indices) row.animateScrollToItem((selected - 1).coerceAtLeast(0)) }
    val c = MaterialTheme.colorScheme
    LazyRow(Modifier.fillMaxWidth().padding(vertical = 4.dp), row, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        items(items.size, { Store.listKey(items[it].second) }) { i ->
            val (name, l) = items[i]
            val n = unread[Store.listKey(l)] ?: 0
            val on = i == selected
            ToggleButton(
                on, { onSelect(l) },
                shapes = when (i) { 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes(); items.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes(); else -> ButtonGroupDefaults.connectedMiddleButtonShapes() },
            ) {
                EmojiText(name, maxLines = 1)
                if (n > 0) { Spacer(Modifier.width(6.dp)); Badge(containerColor = if (on) c.onPrimary else c.tertiary, contentColor = if (on) c.primary else c.onTertiary) { Text(Fmt.count(n)) } }
            }
        }
    }
}

@Composable
private fun StoriesRow() {
    val app = LocalContext.current.messa
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rev by app.store.storyRevision.collectAsState()
    val crev = storeRevision()
    val my by app.store.myId.collectAsState()
    val items = remember(rev, crev / 8) {
        app.store.activeStories.values.filter { it.list is TdApi.StoryListMain && it.order != 0L && it.chatId != my }.sortedByDescending { it.order }
    }
    val mine = app.store.activeStories[my]
    val pick = uz.messa.app.ui.stories.rememberStoryPicker()
    val flower = uz.messa.app.ui.common.Flower.toShape()
    LazyRow(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 8.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        item("me") {
            StoryBubble(t(R.string.my_story), mine != null, mine?.let { s -> s.stories.any { it.storyId > s.maxReadStoryId } } == true, flower, {
                if (mine != null) nav.go(Route.StoryViewer(my)) else pick()
            }, badge = { pick() }) { UserAvatar(app.store.me, 56.dp, shape = flower) }
        }
        items(items, { it.chatId }) { s ->
            val chat = app.store.chats[s.chatId]
            StoryBubble(chat?.title?.substringBefore(' ').orEmpty(), true, s.stories.any { it.storyId > s.maxReadStoryId }, flower, { nav.go(Route.StoryViewer(s.chatId)) }) { ChatAvatar(chat, 56.dp, shape = flower) }
        }
    }
}

@Composable
private fun StoryBubble(name: String, ring: Boolean, unread: Boolean, shape: androidx.compose.ui.graphics.Shape, onClick: () -> Unit, badge: (() -> Unit)? = null, avatar: @Composable () -> Unit) {
    Column(Modifier.width(72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // Faqat avatar qirqiladi: "+" belgisi chetga chiqib tursa ham kesilmaydi
        Box {
            Box(Modifier.clip(MaterialTheme.shapes.large).clickable(onClick = onClick)) {
                if (ring) StoryRing(unread, shape) { avatar() } else Box(Modifier.padding(5.dp)) { avatar() }
            }
            if (badge != null) Box(
                Modifier.align(Alignment.BottomEnd).size(26.dp).clip(MaterialShapes.Cookie6Sided.toShape()).background(MaterialTheme.colorScheme.tertiary).clickable(onClick = badge), Alignment.Center,
            ) { Ic(R.drawable.ic_add, t(R.string.add_story), Modifier.size(18.dp), MaterialTheme.colorScheme.onTertiary) }
        }
        Text(name, Modifier.padding(top = 4.dp), style = if (unread) MaterialTheme.typography.labelMediumEmphasized else MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ArchiveRow() {
    val app = LocalContext.current.messa
    val nav = LocalNav.current
    val rev = storeRevision()
    val info = remember(rev) {
        app.store.chats.values.filter { c -> c.positions.any { it.list is TdApi.ChatListArchive && it.order != 0L } }
            .let { l -> l.size to l.sortedByDescending { it.lastMessage?.date ?: 0 }.take(3).joinToString { app.store.title(it) } }
    }
    if (info.first == 0) return
    SegmentedListItem(
        { nav.go(Route.Archive) }, ListItemDefaults.segmentedShapes(0, 1), Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp),
        leadingContent = { Box(Modifier.size(52.dp).clip(MaterialShapes.Cookie4Sided.toShape()).background(MaterialTheme.colorScheme.tertiaryContainer), Alignment.Center) { Ic(R.drawable.ic_archive, tint = MaterialTheme.colorScheme.onTertiaryContainer) } },
        supportingContent = { Text(info.second, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = { Badge(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurfaceVariant) { Text("${info.first}") } },
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) { Text(t(R.string.archive), style = MaterialTheme.typography.titleMediumEmphasized) }
}

@Composable
fun ChatList(m: ChatListModel, rows: List<ChatRow>?, pad: PaddingValues, header: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {}) {
    val state = rememberLazyListState()
    val open = openRow()
    val nearEnd by remember { derivedStateOf { (state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) > state.layoutInfo.totalItemsCount - 12 } }
    LaunchedEffect(nearEnd, rows?.size) { if (nearEnd && rows != null) m.loadMore() }
    if (rows == null || rows.isEmpty() && m.loading) { LoadingBox(); return }
    val pinned = rows.count { it.pinned }
    LazyColumn(Modifier.fillMaxSize(), state, contentPadding = pad) {
        header()
        itemsIndexed(rows, { _, r -> r.id }, { _, _ -> "chat" }) { i, r ->
            val top = i < pinned
            Box(Modifier.animateItem().padding(bottom = if (top && i == pinned - 1) 8.dp else ListItemDefaults.SegmentedGap)) {
                ChatRowItem(m, r, if (top) i else i - pinned, if (top) pinned else rows.size - pinned, open)
            }
        }
        if (m.loading) item("load") { Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { LoadingIndicator() } }
        if (rows.isEmpty()) item("empty") { EmptyState(R.drawable.ic_chat, t(R.string.no_chats_here_yet), modifier = Modifier.height(360.dp)) }
    }
}

@Composable
private fun ChatRowItem(m: ChatListModel, r: ChatRow, index: Int, count: Int, open: (Long) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val app = LocalContext.current.messa
    val nav = LocalNav.current
    val c = MaterialTheme.colorScheme
    val chat = app.store.chats[r.id]
    val scope = rememberCoroutineScope()
    var askDelete by remember { mutableStateOf(false) }
    val read = r.unread > 0 || r.markedUnread
    SwipeActions(
        r.id, m.selected.isEmpty(),
        start = listOf(
            SwipeAction(if (read) t(R.string.mark_as_read) else t(R.string.mark_as_unread), if (read) R.drawable.ic_mark_chat_read else R.drawable.ic_mark_chat_unread, c.tertiary, c.onTertiary) { m.toggleRead(r.id) },
            SwipeAction(if (r.pinned) t(R.string.unpin_2) else t(R.string.pin), if (r.pinned) R.drawable.ic_keep_off else R.drawable.ic_push_pin, c.secondary, c.onSecondary) { m.togglePin(r.id) },
        ),
        end = listOf(
            SwipeAction(t(R.string.delete), R.drawable.ic_delete, c.error, c.onError) { askDelete = true },
            SwipeAction(if (m.isArchive) t(R.string.unarchive) else t(R.string.archive), if (m.isArchive) R.drawable.ic_unarchive else R.drawable.ic_archive, c.primary, c.onPrimary) { m.archive(r.id) },
        ),
        side = 12.dp,
    ) {
        val sel = r.id in m.selected
        SegmentedListItem(
            selected = sel,
            onClick = { if (m.selected.isNotEmpty()) m.toggle(r.id) else open(r.id) },
            shapes = ListItemDefaults.segmentedShapes(index, count),
            modifier = Modifier.fillMaxWidth().landingSpot(Landing.chat(r.id), if (r.pinned) c.surfaceContainerHigh else c.surfaceContainerLow, 16.dp),
            onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); m.toggle(r.id) },
            colors = ListItemDefaults.segmentedColors(containerColor = if (r.pinned) c.surfaceContainerHigh else c.surfaceContainerLow),
            leadingContent = {
                // Halqa bilan ham o'lcham 52dp: matnlar bir chiziqda turadi; onlayn nuqtasi halqa ustida, qirqilmaydi
                if (r.story > 0 && !sel) Box {
                    Box(Modifier.clip(avatarShape(chat)).clickable { nav.go(Route.StoryViewer(r.id)) }) { StoryRing(r.story == 2, avatarShape(chat)) { Box(Modifier.landingPart(Landing.chat(r.id), "avatar")) { ChatAvatar(chat, 42.dp) } } }
                    if (r.online) uz.messa.app.ui.common.OnlineDot(52.dp, Modifier.align(Alignment.BottomEnd))
                }
                else Box(Modifier.landingPart(Landing.chat(r.id), "avatar")) { ChatAvatar(chat, 52.dp, selected = sel, online = r.online) }
            },
            supportingContent = {
                Text(
                    buildAnnotatedString {
                        if (r.author != null) { withStyle(SpanStyle(color = if (r.draft) c.error else c.primary)) { append(r.author) }; append(": ") }
                        if (r.typing) withStyle(SpanStyle(color = c.primary)) { append(r.text) } else appendWithEmoji(r.text, r.spans)
                    },
                    maxLines = 1, overflow = TextOverflow.Ellipsis, inlineContent = emojiContent(r.spans.map { it.id }, Color.Unspecified),
                )
            },
            trailingContent = {
                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when (r.sent) {
                            Sent.Read -> Ic(R.drawable.ic_done_all, null, Modifier.size(16.dp), c.primary)
                            Sent.Sent -> Ic(R.drawable.ic_check, null, Modifier.size(16.dp), c.onSurfaceVariant)
                            Sent.Pending -> Ic(R.drawable.ic_schedule, null, Modifier.size(14.dp), c.onSurfaceVariant)
                            Sent.Failed -> Ic(R.drawable.ic_error, null, Modifier.size(16.dp), c.error)
                            Sent.None -> Unit
                        }
                        Spacer(Modifier.width(3.dp))
                        Text(r.time, style = MaterialTheme.typography.labelMedium, color = if (r.unread > 0 && !r.muted) c.primary else c.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (r.mentions > 0) Box(Modifier.size(20.dp).background(c.tertiary, CircleShape), Alignment.Center) { Ic(R.drawable.ic_alternate_email, null, Modifier.size(14.dp), c.onTertiary) }
                        if (r.reactions > 0) Box(Modifier.size(20.dp).background(c.error, CircleShape), Alignment.Center) { Ic(R.drawable.ic_favorite_fill, null, Modifier.size(13.dp), c.onError) }
                        if (r.unread > 0 || r.markedUnread) Badge(containerColor = if (r.muted) c.surfaceContainerHighest else c.primary, contentColor = if (r.muted) c.onSurfaceVariant else c.onPrimary, modifier = Modifier.height(20.dp)) {
                            Text(if (r.unread > 0) Fmt.count(r.unread) else " ", Modifier.padding(horizontal = 3.dp), style = MaterialTheme.typography.labelMediumEmphasized)
                        } else if (r.pinned) Ic(R.drawable.ic_push_pin_fill, t(R.string.pinned), Modifier.size(16.dp), c.onSurfaceVariant)
                    }
                }
            },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (r.secret) { Ic(R.drawable.ic_lock_fill, t(R.string.secret), Modifier.size(16.dp), c.tertiary); Spacer(Modifier.width(4.dp)) }
                if (r.forum) { Ic(R.drawable.ic_forum, t(R.string.forum), Modifier.size(16.dp), c.tertiary); Spacer(Modifier.width(4.dp)) }
                Text(r.title, Modifier.weight(1f, false), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (r.secret) c.tertiary else Color.Unspecified)
                if (r.status != 0L) StatusEmoji(r.status, Modifier.padding(start = 4.dp).size(20.dp))
                if (r.verified) { Spacer(Modifier.width(4.dp)); Box(Modifier.size(16.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(c.primary), Alignment.Center) { Ic(R.drawable.ic_check, t(R.string.verified), Modifier.size(11.dp), c.onPrimary) } }
                if (r.muted) { Spacer(Modifier.width(4.dp)); Ic(R.drawable.ic_notifications_off, t(R.string.muted), Modifier.size(15.dp), c.onSurfaceVariant) }
            }
        }
    }
    if (askDelete && chat != null) DeleteChatDialog(chat) { askDelete = false }
}

@Composable
fun DeleteChatDialog(chat: TdApi.Chat, close: () -> Unit) {
    val store = LocalContext.current.messa.store
    var both by remember { mutableStateOf(false) }
    val user = store.user(chat) != null && chat.type is TdApi.ChatTypePrivate
    AlertDialog(
        close, icon = { Ic(R.drawable.ic_delete) }, title = { Text(t(R.string.delete_x_2, store.title(chat))) },
        text = {
            Column {
                Text(if (user || chat.type is TdApi.ChatTypeSecret) t(R.string.the_chat_history_will_be_deleted) else t(R.string.you_will_leave_the_group_or_channel))
                if (user && chat.canBeDeletedForAllUsers) Row(Modifier.padding(top = 12.dp).clickable { both = !both }, verticalAlignment = Alignment.CenterVertically) { androidx.compose.material3.Checkbox(both, { both = it }); Text(t(R.string.also_delete_for_the_other_person)) }
            }
        },
        confirmButton = { Button({ close(); deleteChat(chat, both) }, ButtonDefaults.shapes(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)) { Text(t(R.string.delete)) } },
        dismissButton = { TextButton(close, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}

@Composable
fun SelectionToolbar(m: ChatListModel, archive: Boolean, modifier: Modifier) {
    val store = LocalContext.current.messa.store
    var ask by remember { mutableStateOf(false) }
    AnimatedVisibility(
        m.selected.isNotEmpty(), modifier.padding(bottom = 16.dp),
        enter = fadeIn() + scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec(), .6f), exit = fadeOut() + scaleOut(MaterialTheme.motionScheme.fastSpatialSpec(), .6f),
    ) {
        val chats = m.selected.mapNotNull { store.chats[it] }
        HorizontalFloatingToolbar(
            true, colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
            leadingContent = { IcButton(R.drawable.ic_close, t(R.string.cancel_2)) { m.selected = emptySet() }; Text("${m.selected.size}", Modifier.padding(horizontal = 8.dp).align(Alignment.CenterVertically), style = MaterialTheme.typography.titleMediumEmphasized) },
        ) {
            IcButton(if (chats.all { c -> c.positions.any { it.isPinned } }) R.drawable.ic_keep_off else R.drawable.ic_push_pin, t(R.string.pin)) { m.pin() }
            IcButton(if (chats.all { store.isMuted(it) }) R.drawable.ic_notifications else R.drawable.ic_notifications_off, t(R.string.sound)) { m.mute() }
            IcButton(if (chats.any { it.unreadCount > 0 }) R.drawable.ic_mark_chat_read else R.drawable.ic_mark_chat_unread, t(R.string.read)) { m.read() }
            IcButton(if (archive) R.drawable.ic_unarchive else R.drawable.ic_archive, t(R.string.archive)) { m.archiveToggle() }
            IcButton(R.drawable.ic_delete, t(R.string.delete)) { ask = true }
        }
    }
    if (ask) {
        var both by remember { mutableStateOf(false) }
        AlertDialog(
            { ask = false }, icon = { Ic(R.drawable.ic_delete) }, title = { Text(t(R.string.delete_x_chats, m.selected.size)) },
            text = {
                Column {
                    Text(t(R.string.you_will_leave_groups_and_channels_priva))
                    Row(Modifier.padding(top = 12.dp).clickable { both = !both }, verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(both, { both = it }); Text(t(R.string.also_delete_for_the_other_person))
                    }
                }
            },
            confirmButton = { Button({ ask = false; m.delete(both) }, ButtonDefaults.shapes(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)) { Text(t(R.string.delete)) } },
            dismissButton = { TextButton({ ask = false }, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
        )
    }
}

@Composable
private fun SearchResults(sm: SearchModel, query: String, bottom: androidx.compose.ui.unit.Dp, close: () -> Unit) {
    val app = LocalContext.current.messa
    val nav = LocalNav.current
    val open = openRow()
    val r = sm.result
    val c = MaterialTheme.colorScheme
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp + bottom)) {
        if (r.busy) item { LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)) }
        fun chats(title: String, ids: List<Long>) {
            if (ids.isEmpty()) return
            item(title) { SectionTitle(title) }
            itemsIndexed(ids, { _, id -> "$title$id" }) { i, id ->
                val chat = app.store.chats[id]
                SegmentedListItem(
                    { app.td.post(TdApi.AddRecentlyFoundChat(id)); close(); open(id) }, ListItemDefaults.segmentedShapes(i, ids.size), Modifier.padding(horizontal = 16.dp, vertical = 1.dp).landingSpot(Landing.chat(id), c.surfaceContainerLow, 16.dp),
                    leadingContent = { Box(Modifier.landingPart(Landing.chat(id), "avatar")) { ChatAvatar(chat, 44.dp) } },
                    supportingContent = { Text(chat?.let { ch -> (app.store.supergroup(ch)?.usernames ?: app.store.user(ch)?.usernames)?.activeUsernames?.firstOrNull()?.let { "@$it" } } ?: "", maxLines = 1) },
                    colors = ListItemDefaults.segmentedColors(containerColor = c.surfaceContainerLow),
                ) { Text(chat?.let { app.store.title(it) }.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        chats(if (query.isBlank()) t(R.string.recent_searches) else t(R.string.chats_and_contacts), r.local)
        chats(t(R.string.global_search), r.global)
        if (r.messages.isNotEmpty()) {
            item { SectionTitle(t(R.string.messages)) }
            itemsIndexed(r.messages, { _, x -> "m${x.chatId}_${x.id}" }) { i, x ->
                val chat = app.store.chats[x.chatId]
                SegmentedListItem(
                    { close(); nav.openChat(x.chatId, (x.topicId as? TdApi.MessageTopicForum)?.forumTopicId ?: 0, x.id) }, ListItemDefaults.segmentedShapes(i, r.messages.size), Modifier.padding(horizontal = 16.dp, vertical = 1.dp).landingSpot(Landing.post(x.chatId, x.id), c.surfaceContainerLow, 16.dp),
                    leadingContent = { ChatAvatar(chat, 44.dp) },
                    supportingContent = { PreviewText(x.content, style = MaterialTheme.typography.bodyMedium, maxLines = 2) },
                    trailingContent = { Text(Fmt.short(x.date), style = MaterialTheme.typography.labelMedium) },
                    colors = ListItemDefaults.segmentedColors(containerColor = c.surfaceContainerLow),
                ) { Text(chat?.let { app.store.title(it) }.orEmpty().let { t -> if (x.isOutgoing) t(R.string.x_you, t) else t }, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        if (query.isNotBlank() && !r.busy && r.local.isEmpty() && r.global.isEmpty() && r.messages.isEmpty())
            item { EmptyState(R.drawable.ic_search, t(R.string.nothing_found), t(R.string.no_results_for_x, query), Modifier.height(400.dp)) }
    }
}
