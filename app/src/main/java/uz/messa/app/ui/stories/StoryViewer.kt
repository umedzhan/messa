@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package uz.messa.app.ui.stories

import uz.messa.app.ui.common.sideScroll
import uz.messa.app.ui.common.edgeSwipe
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import uz.messa.app.i18n.t
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import uz.messa.app.ui.common.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.Player
import androidx.media3.ui.compose.ContentFrame
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.Store
import uz.messa.app.td.TdException
import uz.messa.app.td.senderName
import uz.messa.app.td.title
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.chat.PopupMenu
import uz.messa.app.ui.chat.ReactionGlyph
import uz.messa.app.ui.chat.plain
import uz.messa.app.ui.chat.sameReaction
import uz.messa.app.ui.common.ChatAvatar
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.LoadingBox
import uz.messa.app.ui.common.SenderAvatar
import uz.messa.app.ui.common.TdImage
import uz.messa.app.ui.common.path
import uz.messa.app.ui.common.rememberTdFile
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.emoji.EmojiText
import uz.messa.app.ui.emoji.spans
import uz.messa.app.ui.media.rememberVideoPlayer
import kotlin.math.absoluteValue

/** [only] bo'sh bo'lsa faol hikoyalar (barcha mualliflar bo'ylab), aks holda faqat berilgan ro'yxat. */
@Composable
fun StoryViewer(startChat: Long, only: List<Int>, start: Int) {
    val app = LocalContext.current.messa
    val nav = LocalNav.current
    val chats = remember {
        if (only.isNotEmpty()) listOf(startChat) else {
            val st = app.store.activeStories[startChat]
            val all = app.store.activeStories.values.filter { it.order != 0L && it.list is TdApi.StoryListMain && it.chatId != app.store.selfId }.sortedByDescending { it.order }.map { it.chatId }
            if (st?.list is TdApi.StoryListMain && startChat in all) all else listOf(startChat)
        }
    }
    val pager = rememberPagerState(chats.indexOf(startChat).coerceAtLeast(0)) { chats.size }
    val scope = rememberCoroutineScope()
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    fun step(d: Int) { val t = pager.currentPage + d; if (t in chats.indices) scope.launch { pager.animateScrollToPage(t, animationSpec = spec) } else if (d > 0) nav.back() }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            HorizontalPager(pager, Modifier.fillMaxSize().edgeSwipe(pager), key = { chats[it] }) { i -> AuthorPage(chats[i], only, start, i == pager.settledPage, pager, i) { step(it) } }
        }
    }
}

@Composable
private fun AuthorPage(chatId: Long, only: List<Int>, start: Int, active: Boolean, pager: PagerState, page: Int, step: (Int) -> Unit) {
    val app = LocalContext.current.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val ids by produceState<List<Int>?>(only.ifEmpty { null }, chatId) {
        if (value == null) {
            val s = app.store.activeStories[chatId] ?: app.td.tryOrNull(TdApi.GetChatActiveStories(chatId))
            value = s?.stories?.map { it.storyId }.orEmpty()
        }
    }
    val list = ids
    if (list == null) { LoadingBox(); return }
    if (list.isEmpty()) { Box(Modifier.fillMaxSize(), Alignment.Center) { Text(t(R.string.no_stories_available)) }; return }
    var index by remember(list) {
        val s = app.store.activeStories[chatId]
        mutableIntStateOf(if (only.isNotEmpty()) start.coerceIn(list.indices) else list.indexOfFirst { it > (s?.maxReadStoryId ?: 0) }.coerceAtLeast(0))
    }
    val id = list[index.coerceIn(list.indices)]
    var reload by remember { mutableIntStateOf(0) }
    val story by produceState<TdApi.Story?>(null, id, reload) { if (value?.id != id) value = null; value = app.td.tryOrNull(TdApi.GetStory(chatId, id, false)) }
    val progress = remember { Animatable(0f) }
    var held by remember { mutableStateOf(false) }
    var overlay by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    var stopped by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { stopped = true }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { stopped = false }
    var viewers by remember(id) { mutableStateOf(false) }
    val paused = held || overlay || typing || stopped || viewers || !active
    val pull = remember { Animatable(0f) }
    val reply = remember { androidx.compose.ui.focus.FocusRequester() }
    fun next() { if (index < list.lastIndex) index++ else step(1) }
    fun prev() { if (index > 0) index-- else step(-1) }

    LaunchedEffect(id) { progress.snapTo(0f) }
    // Ochish/yopish TDLib'da ko'rilgan deb belgilaydi
    val s = story
    DisposableEffect(s?.id, active) {
        if (s != null && active) app.td.post(TdApi.OpenStory(chatId, s.id))
        onDispose { if (s != null && active) app.td.post(TdApi.CloseStory(chatId, s.id)) }
    }
    // Keyingisini oldindan yuklash
    LaunchedEffect(id) { list.getOrNull(index + 1)?.let { n -> app.td.tryOrNull(TdApi.GetStory(chatId, n, false))?.content?.let { c -> ((c as? TdApi.StoryContentPhoto)?.photo?.sizes?.lastOrNull()?.photo ?: (c as? TdApi.StoryContentVideo)?.video?.video)?.let { app.td.post(TdApi.DownloadFile(it.id, 10, 0, 0, false)) } } } }

    val own = s != null && (chatId == app.store.selfId || s.canGetInteractions)
    // Tepaga tortish: o'zimnikida ko'rganlar, boshqalarnikida javob yozish. Pastga tortish: yopish.
    val drag = Modifier.pointerInput(s?.id, own) {
        val up = 56.dp.toPx(); val down = 120.dp.toPx(); val max = 140.dp.toPx()
        fun settle() {
            val y = pull.value
            if (y > down) { nav.back(); return }
            if (y < -up && s != null) { if (own) viewers = true else if (s.canBeReplied) runCatching { reply.requestFocus() } }
            scope.launch { pull.animateTo(0f) }
        }
        detectVerticalDragGestures(onDragEnd = { settle() }, onDragCancel = { scope.launch { pull.animateTo(0f) } }) { ch, dy -> if (!typing) { ch.consume(); scope.launch { pull.snapTo((pull.value + dy).coerceAtLeast(-max)) } } }
    }
    Column(Modifier.fillMaxSize().then(drag).graphicsLayer { val y = pull.value; translationY = if (y < 0) y * .5f else y; val k = 1f - (y / size.height).coerceIn(0f, 1f) * .35f; scaleX = k; scaleY = k }.statusBarsPadding().navigationBarsPadding().imePadding().graphicsLayer { val offset = ((pager.currentPage - page) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f); val k = 1f - offset * .12f; scaleX = k; scaleY = k; alpha = 1f - offset * .4f }) {
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color(0xFF161616))) {
            when (val c = s?.content) {
                is TdApi.StoryContentPhoto -> {
                    val size = c.photo.sizes.lastOrNull()
                    val f = rememberTdFile(size?.photo, priority = 32)
                    TdImage(size?.photo, c.photo.minithumbnail, Modifier.fillMaxSize(), ContentScale.Crop, priority = 32)
                    if (f?.path == null) Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingIndicator(color = Color.White) }
                    val nextFn by rememberUpdatedState(::next)
                    LaunchedEffect(id, f?.path != null, paused) {
                        if (f?.path != null && !paused) { progress.animateTo(1f, tween(((1f - progress.value) * 6000).toInt(), easing = LinearEasing)); nextFn() }
                    }
                }
                is TdApi.StoryContentVideo -> {
                    // To'liq yuklanishini kutmasdan oqim bilan ijro (TdDataSource): yuklangan bo'lsa - fayldan
                    val f = rememberTdFile(c.video.video, priority = 32)
                    val src = remember(c.video.video.id) { f?.path?.takeIf { f.local.isDownloadingCompleted } ?: uz.messa.app.ui.media.tdUri(c.video.video.id).toString() }
                    TdImage(c.video.thumbnail?.file, c.video.minithumbnail, Modifier.fillMaxSize(), ContentScale.Crop)
                    run {
                        val p = rememberVideoPlayer(src, loop = false, muted = c.video.isAnimation, autoplay = false)
                        var ready by remember(p) { mutableStateOf(false) }
                        LaunchedEffect(p) { while (!ready) { ready = p.playbackState == Player.STATE_READY || p.currentPosition > 0; delay(60) } }
                        ContentFrame(p, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, shutter = {})
                        if (!ready) Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingIndicator(color = Color.White) }
                        LaunchedEffect(p, paused) { if (paused) p.pause() else p.play() }
                        val nextFn by rememberUpdatedState(::next)
                        LaunchedEffect(p) {
                            while (true) {
                                if (p.duration > 0) progress.snapTo((p.currentPosition.toFloat() / p.duration).coerceIn(0f, 1f))
                                if (p.playbackState == Player.STATE_ENDED) { nextFn(); break }
                                delay(50)
                            }
                        }
                    }
                }
                is TdApi.StoryContentLive -> Box(Modifier.fillMaxSize(), Alignment.Center) { Text(t(R.string.live_streams_are_not_supported_yet)) }
                null -> LoadingBox()
                else -> Box(Modifier.fillMaxSize(), Alignment.Center) { Text(t(R.string.this_story_can_t_be_shown)) }
            }
            val nextFn by rememberUpdatedState(::next)
            val prevFn by rememberUpdatedState(::prev)
            val fm = LocalFocusManager.current
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures(
                        onPress = { val j = scope.launch { delay(180); held = true }; tryAwaitRelease(); j.cancel(); held = false }, onLongPress = {},
                        onTap = { o -> if (typing) fm.clearFocus() else if (o.x < size.width * .3f) prevFn() else nextFn() },
                    )
                },
            )
            StoryHeader(chatId, s, list.size, index, { progress.value }, held && !typing, { overlay = it }, { reload++ }, scope) { nav.back() }
            val cap = s?.caption?.text.orEmpty()
            if (cap.isNotEmpty() && !held) EmojiText(
                cap, s?.caption.spans(), Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .75f)))).padding(start = 20.dp, end = 20.dp, top = 40.dp, bottom = 20.dp),
                style = MaterialTheme.typography.bodyLarge, maxLines = 6,
            )
        }
        if (s != null) {
            if (own) OwnBar(s) { viewers = true }
            else ReplyBar(s, reply, { typing = it }, { reload++ }) { e -> context.toast(e) }
        }
    }
    if (viewers && s != null) CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) { ViewersSheet(s) { viewers = false } }
}

@Composable
private fun StoryHeader(
    chatId: Long, s: TdApi.Story?, count: Int, index: Int, progress: () -> Float, hidden: Boolean, overlay: (Boolean) -> Unit, reload: () -> Unit, scope: kotlinx.coroutines.CoroutineScope, close: () -> Unit,
) {
    if (hidden) return
    val app = LocalContext.current.messa
    val context = LocalContext.current
    val nav = LocalNav.current
    var menu by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf(false) }
    LaunchedEffect(menu, del) { overlay(menu || del) }
    fun run(f: TdApi.Function<*>, ok: String, after: () -> Unit = {}) = scope.launch { try { app.td.send(f); context.toast(ok); after() } catch (e: TdException) { context.toast(e.message.orEmpty()) } }
    Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .6f), Color.Transparent))).padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
            repeat(count) { i ->
                Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = .35f))) {
                    Box(Modifier.fillMaxSize().graphicsLayer { scaleX = if (i < index) 1f else if (i == index) progress() else 0f; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, .5f) }.background(Color.White))
                }
            }
        }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            val chat = app.store.chats[chatId]
            Row(Modifier.weight(1f).clip(CircleShape).clickable { nav.go(Route.Profile(chatId)) }, verticalAlignment = Alignment.CenterVertically) {
                if (chatId == app.store.selfId) uz.messa.app.ui.common.UserAvatar(app.store.me, 40.dp) else ChatAvatar(chat, 40.dp)
                Column(Modifier.padding(start = 10.dp)) {
                    Text(if (chat != null && app.store.isSelf(chat)) t(R.string.my_story) else chat?.let { app.store.title(it) }.orEmpty(), style = MaterialTheme.typography.titleSmallEmphasized, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s?.let { Fmt.ago(it.date) }.orEmpty() + if (s?.isEdited == true) t(R.string.edited) else "", style = MaterialTheme.typography.labelMedium)
                        val pi = when (s?.privacySettings) { is TdApi.StoryPrivacySettingsCloseFriends -> R.drawable.ic_star_fill; is TdApi.StoryPrivacySettingsContacts -> R.drawable.ic_contacts; is TdApi.StoryPrivacySettingsSelectedUsers -> R.drawable.ic_lock; else -> null }
                        if (pi != null) Ic(pi, null, Modifier.padding(start = 6.dp).size(14.dp))
                    }
                }
            }
            Box {
                IcButton(R.drawable.ic_more_vert, t(R.string.menu)) { menu = true }
                if (s != null) PopupMenu(
                    menu, { menu = false },
                    listOf(
                        buildList {
                            if (s.canToggleIsPostedToChatPage) add(Triple(if (s.isPostedToChatPage) t(R.string.remove_from_profile) else t(R.string.save_to_profile), R.drawable.ic_bookmark) { run(TdApi.ToggleStoryIsPostedToChatPage(chatId, s.id, !s.isPostedToChatPage), t(R.string.done), reload); Unit })
                            if (chatId == app.store.selfId) add(Triple(t(R.string.archive), R.drawable.ic_archive) { nav.go(Route.StoryArchive(chatId, true)) })
                            val st = app.store.activeStories[chatId]
                            if (st?.canBeArchived == true) add(Triple(if (st.list is TdApi.StoryListArchive) t(R.string.show_in_list) else t(R.string.hide_author), R.drawable.ic_visibility_off) { run(TdApi.SetChatActiveStoriesList(chatId, if (st.list is TdApi.StoryListArchive) TdApi.StoryListMain() else TdApi.StoryListArchive()), t(R.string.done)); Unit })
                            if (app.store.me?.isPremium == true && chatId != app.store.selfId) add(Triple(t(R.string.stealth_mode), R.drawable.ic_visibility_off) { run(TdApi.ActivateStoryStealthMode(), t(R.string.stealth_mode_enabled)); Unit })
                        },
                        buildList { if (s.canBeDeleted) add(Triple(t(R.string.delete), R.drawable.ic_delete) { del = true }) },
                    ),
                )
            }
            IcButton(R.drawable.ic_close, t(R.string.close), onClick = close)
        }
    }
    if (del && s != null) AlertDialog(
        { del = false }, icon = { Ic(R.drawable.ic_delete) }, title = { Text(t(R.string.delete_story)) },
        confirmButton = { Button({ del = false; run(TdApi.DeleteStory(chatId, s.id), t(R.string.deleted), close) }, ButtonDefaults.shapes()) { Text(t(R.string.delete)) } },
        dismissButton = { TextButton({ del = false }, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}

@Composable
private fun ReplyBar(s: TdApi.Story, focus: androidx.compose.ui.focus.FocusRequester, typing: (Boolean) -> Unit, reload: () -> Unit, toast: (String) -> Unit) {
    val app = LocalContext.current.messa
    val scope = rememberCoroutineScope()
    val fm = LocalFocusManager.current
    var text by remember(s.id) { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    val heart = TdApi.ReactionTypeEmoji("❤")
    val reactions by produceState<List<TdApi.ReactionType>>(emptyList()) { value = app.td.tryOrNull(TdApi.GetStoryAvailableReactions(8))?.let { (it.topReactions + it.popularReactions).filter { r -> !r.needsPremium && r.type is TdApi.ReactionTypeEmoji }.map { r -> r.type }.distinctBy { r -> (r as TdApi.ReactionTypeEmoji).emoji } }.orEmpty() }
    fun react(r: TdApi.ReactionType) = scope.launch {
        val same = s.chosenReactionType?.let { sameReaction(it, r) } == true
        try { app.td.send(TdApi.SetStoryReaction(s.posterChatId, s.id, if (same) null else r, true)); reload() } catch (e: TdException) { toast(e.message.orEmpty()) }
    }
    fun send() {
        val t = text.trim(); if (t.isEmpty()) return
        text = ""; fm.clearFocus()
        scope.launch {
            try { app.td.send(TdApi.SendMessage(s.posterChatId, null, TdApi.InputMessageReplyToStory(s.posterChatId, s.id), null, null, TdApi.InputMessageText(plain(t), null, true))); toast(t(R.string.reply_sent)) } catch (e: TdException) { toast(e.message.orEmpty()) }
        }
    }
    Column(Modifier.fillMaxWidth().padding(8.dp)) {
        if (focused && reactions.isNotEmpty()) Row(Modifier.fillMaxWidth().sideScroll().padding(bottom = 6.dp)) {
            reactions.forEach { r -> Box(Modifier.size(48.dp).clip(MaterialShapes.Cookie9Sided.toShape()).clickable { fm.clearFocus(); react(r) }, Alignment.Center) { ReactionGlyph(r, 28) } }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (s.canBeReplied) OutlinedTextField(
                text, { text = it }, Modifier.weight(1f).focusRequester(focus).onFocusChanged { focused = it.isFocused; typing(it.isFocused) }, placeholder = { Text(t(R.string.reply_2)) }, shape = CircleShape, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions { send() },
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, unfocusedBorderColor = Color.White.copy(alpha = .4f), focusedBorderColor = Color.White, cursorColor = Color.White, focusedPlaceholderColor = Color.White.copy(alpha = .6f), unfocusedPlaceholderColor = Color.White.copy(alpha = .6f)),
            ) else Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            if (text.isNotBlank()) FilledIconButton({ send() }, IconButtonDefaults.shapes(), Modifier.size(52.dp)) { Ic(R.drawable.ic_send_fill, t(R.string.send)) }
            else FilledIconButton({ react(heart) }, IconButtonDefaults.shapes(), Modifier.size(52.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White.copy(alpha = .16f), contentColor = Color.White)) {
                val ch = s.chosenReactionType
                if (ch == null) Ic(R.drawable.ic_favorite, t(R.string.like)) else if (sameReaction(ch, heart)) Ic(R.drawable.ic_favorite_fill, t(R.string.like), tint = Color(0xFFFF5470)) else ReactionGlyph(ch, 22)
            }
        }
    }
}

@Composable
private fun OwnBar(s: TdApi.Story, open: () -> Unit) {
    val app = LocalContext.current.messa
    val i = s.interactionInfo
    val views = i?.viewCount ?: 0
    Column(Modifier.fillMaxWidth().clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, onClick = open).padding(horizontal = 12.dp).padding(bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Ic(R.drawable.ic_keyboard_arrow_up, null, Modifier.size(20.dp), Color.White.copy(alpha = .6f))
        Row(Modifier.fillMaxWidth().clip(CircleShape).background(Color.White.copy(alpha = .14f)).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            val who = i?.recentViewerUserIds?.take(3).orEmpty()
            Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) { who.forEach { uz.messa.app.ui.common.UserAvatar(app.store.users[it], 28.dp) } }
            if (who.isEmpty()) Ic(R.drawable.ic_visibility, null, Modifier.size(20.dp))
            Text(if (views == 0) t(R.string.no_views_yet) else t(R.string.views_n, Fmt.count(views)), Modifier.padding(start = 10.dp).weight(1f), style = MaterialTheme.typography.labelLargeEmphasized)
            if ((i?.reactionCount ?: 0) > 0) { Ic(R.drawable.ic_favorite_fill, null, Modifier.size(20.dp), Color(0xFFFF5470)); Text(Fmt.count(i!!.reactionCount), Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelLargeEmphasized) }
        }
    }
}

/** Hikoyani ko'rganlar: jami sonlar, hammasi/kontaktlar, reaksiya bildirganlar tepada; oxiriga yetganda davomi yuklanadi. */
@Composable
private fun ViewersSheet(s: TdApi.Story, close: () -> Unit) {
    val app = LocalContext.current.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    val own = s.posterChatId == app.store.selfId
    var tab by remember { mutableIntStateOf(0) }
    var list by remember { mutableStateOf<List<TdApi.StoryInteraction>?>(null) }
    var offset by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    suspend fun load(first: Boolean) {
        busy = true
        val from = if (first) "" else offset
        val r = app.td.tryOrNull(if (own) TdApi.GetStoryInteractions(s.id, "", tab == 1, false, true, from, 50) else TdApi.GetChatStoryInteractions(s.posterChatId, s.id, null, false, from, 50))
        list = ((if (first) emptyList() else list.orEmpty()) + r?.interactions.orEmpty()).distinctBy { Store.senderId(it.actorId) to it.type.constructor }
        offset = r?.nextOffset.orEmpty()
        busy = false
    }
    LaunchedEffect(tab) { list = null; load(true) }
    ModalBottomSheet(close) {
        val l = list
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t(R.string.stat_viewers), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmallEmphasized)
            s.interactionInfo?.let { i ->
                Ic(R.drawable.ic_visibility, null, Modifier.size(20.dp), c.onSurfaceVariant); Text(Fmt.count(i.viewCount), Modifier.padding(start = 6.dp), style = MaterialTheme.typography.titleMediumEmphasized)
                if (i.reactionCount > 0) { Ic(R.drawable.ic_favorite_fill, null, Modifier.padding(start = 14.dp).size(20.dp), Color(0xFFFF5470)); Text(Fmt.count(i.reactionCount), Modifier.padding(start = 6.dp), style = MaterialTheme.typography.titleMediumEmphasized) }
            }
        }
        if (own) { Connected(listOf(t(R.string.all), t(R.string.contacts)), tab) { tab = it }; Spacer(Modifier.height(12.dp)) }
        when {
            l == null -> Box(Modifier.fillMaxWidth().height(240.dp), Alignment.Center) { LoadingIndicator() }
            l.isEmpty() -> Text(
                if (s.hasExpiredViewers) t(R.string.the_viewers_list_has_expired) else t(R.string.the_list_is_empty), Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = c.onSurfaceVariant,
            )
            else -> LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                itemsIndexed(l) { n, x ->
                    if (n == l.lastIndex && offset.isNotEmpty() && !busy) LaunchedEffect(offset) { scope.launch { load(false) } }
                    SegmentedListItem(
                        onClick = {
                            scope.launch {
                                val id = when (val a = x.actorId) { is TdApi.MessageSenderUser -> app.td.tryOrNull(TdApi.CreatePrivateChat(a.userId, false))?.id; is TdApi.MessageSenderChat -> a.chatId; else -> null }
                                if (id != null) { close(); nav.go(Route.Profile(id)) }
                            }
                        },
                        shapes = ListItemDefaults.segmentedShapes(n, l.size), leadingContent = { SenderAvatar(x.actorId, 44.dp) }, supportingContent = { Text(Fmt.ago(x.interactionDate)) },
                        trailingContent = {
                            when (val ty = x.type) {
                                is TdApi.StoryInteractionTypeView -> ty.chosenReactionType?.let { if (sameReaction(it, TdApi.ReactionTypeEmoji("❤"))) Ic(R.drawable.ic_favorite_fill, null, Modifier.size(22.dp), Color(0xFFFF5470)) else ReactionGlyph(it, 22) }
                                else -> Ic(R.drawable.ic_forward, null, Modifier.size(20.dp), c.onSurfaceVariant)
                            }
                        },
                        colors = ListItemDefaults.segmentedColors(containerColor = c.surfaceContainerHighest),
                    ) { Text(app.store.senderName(x.actorId).ifEmpty { t(R.string.user_x, Store.senderId(x.actorId)) }, style = MaterialTheme.typography.bodyLargeEmphasized, maxLines = 1) }
                }
            }
        }
    }
}
