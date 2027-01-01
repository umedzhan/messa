package uz.messa.app.ui.news

import uz.messa.app.ui.chat.fresh
import uz.messa.app.ui.common.mediaSize
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.drinkless.tdlib.TdApi
import uz.messa.app.MessaApp
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.td.Fmt
import uz.messa.app.td.TdException
import uz.messa.app.td.preview
import uz.messa.app.td.service
import uz.messa.app.td.title
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.landingSpot
import uz.messa.app.ui.Route
import uz.messa.app.ui.chat.FormattedTextView
import uz.messa.app.ui.chat.PlayBadge
import uz.messa.app.ui.chat.ReactionGlyph
import uz.messa.app.ui.common.ChatAvatar
import uz.messa.app.ui.common.EmptyState
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.LinkOpener
import uz.messa.app.ui.common.TdImage
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.stories.Connected

/** Lentadagi bitta post; albom bitta post bo'lib ko'rsatiladi. */
class Post(val msgs: List<TdApi.Message>) {
    val m get() = msgs.first()
    val key get() = "${m.chatId}_${m.id}"
}

/**
 * Kanallar postlari xronologik lentasi. Har kanal uchun alohida kursor; navbatdagi sahifa
 * hamma kanal buferlaridan eng yangi postlarni birlashtirib olinadi.
 */
class Feed(private val sources: suspend () -> List<Long>) {
    private val td = MessaApp.instance.td
    private val store = MessaApp.instance.store
    val posts = MutableStateFlow<List<Post>?>(null)
    val loading = MutableStateFlow(false)
    var done = false; private set
    private var chats: List<Long>? = null
    private val buffers = HashMap<Long, ArrayDeque<TdApi.Message>>()
    private val cursor = HashMap<Long, Long>()
    private val ended = HashSet<Long>()
    private val gate = Semaphore(8)
    private var job: Job? = null

    fun reset() { job?.cancel(); chats = null; buffers.clear(); cursor.clear(); ended.clear(); done = false; loading.value = false; posts.value = null }

    private fun skip(m: TdApi.Message) = store.service(m.content, m.senderId) != null

    private suspend fun fill(chatId: Long) {
        val buf = buffers.getOrPut(chatId) { ArrayDeque() }
        // Birinchi so'rov TDLib'da ko'pincha bitta xabar qaytaradi, shuning uchun bufer to'lguncha takrorlanadi
        var tries = 0
        while (buf.size < 4 && chatId !in ended && tries++ < 3) {
            val r = gate.withPermit { td.tryOrNull(TdApi.GetChatHistory(chatId, cursor[chatId] ?: 0L, 0, 20, false)) }
            val list = r?.messages.orEmpty().filterNotNull()
            if (list.isEmpty()) { ended += chatId; break }
            cursor[chatId] = list.last().id
            list.filterNot(::skip).forEach(buf::addLast)
        }
    }

    /** Reaksiya, ko'rishlar va tahrirlar lentada ham darhol ko'rinadi. */
    fun patch(chatId: Long, id: Long, f: (TdApi.Message) -> Unit) {
        val l = posts.value ?: return
        val i = l.indexOfFirst { p -> p.m.chatId == chatId && p.msgs.any { it.id == id } }
        if (i >= 0) posts.value = l.toMutableList().also { it[i] = Post(it[i].msgs.map { m -> if (m.id == id) m.fresh().also(f) else m }) }
    }

    fun more(scope: kotlinx.coroutines.CoroutineScope) {
        if (loading.value || done) return
        loading.value = true
        job = scope.launch {
            try {
                val ids = chats ?: sources().also { chats = it }
                coroutineScope { ids.map { id -> async { fill(id) } }.awaitAll() }
                val page = ArrayList<TdApi.Message>()
                while (page.size < 30) {
                    val next = buffers.entries.filter { it.value.isNotEmpty() }.maxByOrNull { it.value.first().date } ?: break
                    val m = next.value.removeFirst()
                    page += m
                    // albomning qolgan qismlari ham shu sahifaga
                    if (m.mediaAlbumId != 0L) while (next.value.firstOrNull()?.mediaAlbumId == m.mediaAlbumId) page += next.value.removeFirst()
                    if (next.value.isEmpty()) fill(next.key)
                }
                if (page.isEmpty()) done = true
                val grouped = ArrayList<Post>()
                for (m in page) {
                    val last = grouped.lastOrNull()
                    if (last != null && m.mediaAlbumId != 0L && last.m.chatId == m.chatId && last.m.mediaAlbumId == m.mediaAlbumId) grouped[grouped.lastIndex] = Post(last.msgs + m)
                    else grouped += Post(listOf(m))
                }
                posts.value = posts.value.orEmpty() + grouped.map { p -> if (p.msgs.size > 1) Post(p.msgs.sortedBy { it.id }) else p }
            } finally { loading.value = false }
        }
    }
}

/** Lentadan qo'shilingan kanallar: kartalar butun Store'ni kuzatmasligi uchun. */
private val joinedNow = MutableStateFlow<Set<Long>>(emptySet())

class NewsModel : ViewModel() {
    private val app = MessaApp.instance
    private val td = app.td
    private val store = app.store

    private fun isChannel(c: TdApi.Chat) = (c.type as? TdApi.ChatTypeSupergroup)?.isChannel == true
    private fun joined(c: TdApi.Chat) = store.supergroup(c)?.status.let { it != null && it !is TdApi.ChatMemberStatusLeft && it !is TdApi.ChatMemberStatusBanned }

    /** Obuna bo'lingan kanallar, oxirgi post sanasi bo'yicha. */
    private fun followed(): List<Long> = store.chats.values.filter { isChannel(it) && joined(it) }.sortedByDescending { it.lastMessage?.date ?: 0 }.take(150).map { it.id }

    /** Tavsiya etilgan kanallar va obunalarga o'xshash kanallar; obuna bo'linganlari chiqarib tashlanadi. */
    private suspend fun recommended(): List<Long> {
        val out = LinkedHashSet<Long>()
        td.tryOrNull(TdApi.GetRecommendedChats())?.chatIds?.let { out += it.toList() }
        followed().take(6).forEach { id -> td.tryOrNull(TdApi.GetChatSimilarChats(id))?.chatIds?.take(6)?.let { out += it } }
        return out.filter { id -> store.chats[id]?.let { isChannel(it) && !joined(it) } == true }.take(40)
    }

    val forYou = Feed { recommended() }
    val following = Feed { followed() }
    val found = MutableStateFlow<List<Post>?>(null)
    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            td.updates.collect { u ->
                when (u) {
                    is TdApi.UpdateMessageInteractionInfo -> patch(u.chatId, u.messageId) { it.interactionInfo = u.interactionInfo }
                    is TdApi.UpdateMessageContent -> patch(u.chatId, u.messageId) { it.content = u.newContent }
                }
            }
        }
    }

    private fun patch(chatId: Long, id: Long, f: (TdApi.Message) -> Unit) { forYou.patch(chatId, id, f); following.patch(chatId, id, f) }

    fun feed(tab: Int) = if (tab == 0) forYou else following
    fun more(tab: Int) = feed(tab).more(viewModelScope)
    fun refresh(tab: Int) { feed(tab).reset(); more(tab) }

    /** Obuna bo'lingan kanallar postlari orasidan qidiruv. */
    fun search(q: String) {
        searchJob?.cancel()
        if (q.isBlank()) { found.value = null; return }
        found.value = null
        searchJob = viewModelScope.launch {
            val r = td.tryOrNull(TdApi.SearchMessages(TdApi.ChatListMain(), q.trim(), "", 50, null, TdApi.SearchMessagesChatTypeFilterChannel(), 0, 0))
            found.value = r?.messages.orEmpty().filterNotNull().map { Post(listOf(it)) }
        }
    }

    suspend fun join(chatId: Long) { td.send(TdApi.JoinChat(chatId)); joinedNow.value += chatId }
}

@OptIn(kotlinx.coroutines.FlowPreview::class)
@Composable
fun NewsScreen(pad: PaddingValues) {
    val context = LocalContext.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val model = viewModel<NewsModel>()
    var tab by rememberSaveable { mutableStateOf(0) }
    var q by rememberSaveable { mutableStateOf("") }
    val feed = model.feed(tab)
    val posts by feed.posts.collectAsState()
    val loading by feed.loading.collectAsState()
    val found by model.found.collectAsState()
    val links = remember(nav) { LinkOpener(context, nav) }
    val state = rememberLazyListState()
    // Yangilash faqat barmoq ro'yxat eng tepasida turganda qo'yilsa ishlaydi: surib qaytganda ko'rsatkich chiqmasin
    val guard = remember(state) {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            var blocked = false
            override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (consumed.y < 0f) blocked = true
                return if (blocked && available.y > 0f) available.copy(x = 0f) else androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    LaunchedEffect(tab) { if (state.firstVisibleItemIndex > 1) state.scrollToItem(1); if (feed.posts.value == null) model.more(tab) }
    LaunchedEffect(Unit) { snapshotFlow { q }.debounce(400).collect { model.search(it) } }
    LaunchedEffect(state, tab) {
        snapshotFlow { state.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) to it.totalItemsCount } }
            .collect { (last, total) -> if (q.isBlank() && total > 0 && last >= total - 6) model.more(tab) }
    }
    val shown = if (q.isNotBlank()) found else posts
    Scaffold(
        topBar = { uz.messa.app.ui.common.TabTopBar(t(R.string.news), null) },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    ) { p ->
        PullToRefreshBox(loading && posts.isNullOrEmpty().not() && q.isBlank(), { model.refresh(tab) }, Modifier.fillMaxSize().padding(top = p.calculateTopPadding())) {
            androidx.compose.runtime.CompositionLocalProvider(uz.messa.app.ui.emoji.LocalEmojiAnimate provides !state.isScrollInProgress) {
            LazyColumn(
                Modifier.fillMaxSize().nestedScroll(guard).pointerInput(guard) {
                    awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); guard.blocked = state.canScrollBackward }
                },
                state, contentPadding = PaddingValues(bottom = 24.dp + pad.calculateBottomPadding()),
            ) {
                item {
                    OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp), placeholder = { Text(t(R.string.search_posts)) }, leadingIcon = { Ic(R.drawable.ic_search) }, singleLine = true, shape = CircleShape, colors = uz.messa.app.ui.common.searchColors())
                }
                // For You / Following tepada yopishib turadi; foni sarlavha bilan bir xil va surilganda o'zgarmaydi
                if (q.isBlank()) stickyHeader("tabs") {
                    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(bottom = 12.dp)) { Connected(listOf(t(R.string.for_you), t(R.string.following_feed)), tab) { tab = it } }
                }
                when {
                    shown == null -> item { Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { LoadingIndicator() } }
                    shown!!.isEmpty() -> item {
                        if (q.isNotBlank()) EmptyState(R.drawable.ic_search, t(R.string.nothing_found), modifier = Modifier.height(320.dp))
                        else if (tab == 0) EmptyState(R.drawable.ic_news, t(R.string.no_recommendations), modifier = Modifier.height(320.dp))
                        else EmptyState(R.drawable.ic_news, t(R.string.no_posts), t(R.string.no_posts_text), Modifier.height(320.dp))
                    }
                    else -> items(shown!!, { it.key }) { post ->
                        PostCard(post, links::open, onJoin = { id -> scope.launch { try { model.join(id) } catch (e: TdException) { context.toast(e.message.orEmpty()) } } }) { nav.openChat(post.m.chatId, messageId = post.m.id) }
                    }
                }
                if (loading && !shown.isNullOrEmpty() && q.isBlank()) item { Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { LoadingIndicator() } }
            }
            }
        }
    }
}

@Composable
private fun PostCard(post: Post, onLink: (uz.messa.app.ui.common.Link) -> Unit, onJoin: (Long) -> Unit, open: () -> Unit) {
    val app = MessaApp.instance
    val store = app.store
    val nav = LocalNav.current
    val m = post.m
    val chat = store.chats[m.chatId]
    val justJoined by joinedNow.collectAsState()
    val joined = m.chatId in justJoined || remember(m.chatId) { chat?.let { store.supergroup(it)?.status }.let { it != null && it !is TdApi.ChatMemberStatusLeft && it !is TdApi.ChatMemberStatusBanned } }
    val cs = MaterialTheme.colorScheme
    val text = remember(post) { post.msgs.firstNotNullOfOrNull { x -> textOf(x.content)?.takeIf { it.text.isNotEmpty() } } }
    val long = text != null && text.text.length > LIMIT
    // Uzun post: birinchi bosish matnni to'liq ochadi, ikkinchisi postni kanalda ochadi
    var expanded by rememberSaveable(post.key) { mutableStateOf(false) }
    Surface({ if (long && !expanded) expanded = true else open() }, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).landingSpot(uz.messa.app.ui.Landing.post(m.chatId, m.id), cs.surfaceContainerLow, 28.dp), shape = RoundedCornerShape(28.dp), color = cs.surfaceContainerLow) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Row(Modifier.padding(horizontal = 12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ChatAvatar(chat, 40.dp, Modifier.clickable { nav.go(Route.Profile(m.chatId)) })
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(chat?.let { store.title(it) }.orEmpty(), style = MaterialTheme.typography.titleSmallEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(Fmt.short(m.date), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                }
                if (!joined && chat != null) Button({ onJoin(m.chatId) }, shapes = ButtonDefaults.shapes(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) { Text(t(R.string.join)) }
            }
            if (text != null) {
                val shown = remember(text, expanded) { if (!long || expanded) text else uz.messa.app.ui.chat.sliceText(text, 0, LIMIT).let { TdApi.FormattedText(it.text.trimEnd() + "…", it.entities) } }
                Column(Modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) { FormattedTextView(shown, onLink, Modifier.padding(horizontal = 16.dp).padding(top = 10.dp)) }
                if (long && !expanded) Text(t(R.string.show_more), Modifier.padding(horizontal = 16.dp).padding(top = 4.dp), color = cs.primary, style = MaterialTheme.typography.labelLargeEmphasized)
            }
            else if (!hasMedia(m.content)) Text(store.preview(m.content), Modifier.padding(horizontal = 16.dp, vertical = 10.dp), color = cs.onSurfaceVariant)
            Media(post)
            Footer(post.msgs.firstOrNull { !it.interactionInfo?.reactions?.reactions.isNullOrEmpty() } ?: m)
        }
    }
}

private fun textOf(c: TdApi.MessageContent): TdApi.FormattedText? = when (c) {
    is TdApi.MessageText -> c.text
    is TdApi.MessagePhoto -> c.caption
    is TdApi.MessageVideo -> c.caption
    is TdApi.MessageAnimation -> c.caption
    is TdApi.MessageDocument -> c.caption
    is TdApi.MessageAudio -> c.caption
    is TdApi.MessageVoiceNote -> c.caption
    else -> null
}

/** Lentada matn shu belgigacha; to'liq post kanalda ochiladi. */
private const val LIMIT = 400

private fun hasMedia(c: TdApi.MessageContent) = c is TdApi.MessagePhoto || c is TdApi.MessageVideo || c is TdApi.MessageAnimation

private fun ratio(w: Int, h: Int) = if (w <= 0 || h <= 0) 1f else (w.toFloat() / h).coerceIn(.7f, 1.9f)

@Composable
private fun Media(post: Post) {
    val nav = LocalNav.current
    val m = post.msgs.firstOrNull { hasMedia(it.content) } ?: return
    val mod = Modifier.padding(horizontal = 12.dp).padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable { nav.go(Route.Media(m.chatId, m.id)) }
    val extra = post.msgs.count { hasMedia(it.content) } - 1
    when (val c = m.content) {
        is TdApi.MessagePhoto -> { val s = c.photo.sizes.firstOrNull { it.width >= 720 || it.height >= 720 } ?: c.photo.sizes.lastOrNull(); Box(mod.mediaSize(ratio(s?.width ?: 0, s?.height ?: 0), 520.dp)) { TdImage(s?.photo, c.photo.minithumbnail, Modifier.fillMaxSize(), priority = 8); More(extra) } }
        is TdApi.MessageVideo -> Box(mod.mediaSize(ratio(c.video.width, c.video.height), 520.dp), Alignment.Center) {
            TdImage(c.cover?.sizes?.lastOrNull()?.photo ?: c.video.thumbnail?.file, c.video.minithumbnail, Modifier.fillMaxSize(), priority = 8)
            PlayBadge()
            Label(Fmt.duration(c.video.duration), Modifier.align(Alignment.TopStart)); More(extra)
        }
        is TdApi.MessageAnimation -> Box(mod.mediaSize(ratio(c.animation.width, c.animation.height), 520.dp), Alignment.Center) {
            TdImage(c.animation.thumbnail?.file, c.animation.minithumbnail, Modifier.fillMaxSize(), priority = 8)
            Label("GIF", Modifier.align(Alignment.TopStart))
        }
        else -> Unit
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.More(n: Int) { if (n > 0) Label("+$n", Modifier.align(Alignment.BottomEnd)) }

@Composable
private fun Label(s: String, modifier: Modifier) =
    Text(s, modifier.padding(8.dp).background(Color.Black.copy(alpha = .55f), CircleShape).padding(horizontal = 8.dp, vertical = 2.dp), color = Color.White, style = MaterialTheme.typography.labelSmallEmphasized)

@Composable
private fun Footer(m: TdApi.Message) {
    val info = m.interactionInfo ?: return
    val cs = MaterialTheme.colorScheme
    val reactions = info.reactions?.reactions.orEmpty()
    Row(Modifier.padding(horizontal = 16.dp).padding(top = 10.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (reactions.isNotEmpty()) {
            reactions.sortedByDescending { it.totalCount }.take(3).forEach { ReactionGlyph(it.type, 15) }
            Text(Fmt.count(reactions.sumOf { it.totalCount }), Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
        }
        info.replyInfo?.replyCount?.takeIf { it > 0 }?.let {
            Spacer(Modifier.width(12.dp)); Ic(R.drawable.ic_chat, null, Modifier.size(15.dp), cs.onSurfaceVariant)
            Text(Fmt.count(it), Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
        }
        Spacer(Modifier.weight(1f))
        if (info.viewCount > 0) { Ic(R.drawable.ic_visibility, null, Modifier.size(15.dp), cs.onSurfaceVariant); Text(Fmt.count(info.viewCount), Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant) }
    }
}
