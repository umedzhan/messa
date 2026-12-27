package uz.messa.app.ui.stories

import androidx.compose.foundation.horizontalScroll
import uz.messa.app.i18n.t
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ListItemDefaults
import uz.messa.app.ui.common.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.sp
import uz.messa.app.td.Store
import uz.messa.app.ui.attach.MediaGrid
import uz.messa.app.ui.attach.rememberCamera
import uz.messa.app.ui.attach.rememberMedia
import uz.messa.app.ui.bot.ChatPickerDialog
import uz.messa.app.ui.common.IcButton
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.TdException
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.chat.plain
import uz.messa.app.ui.chat.videoInfo
import uz.messa.app.ui.common.BackButton
import uz.messa.app.ui.common.EmptyState
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.LoadingBox
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SectionTitle
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.common.TdImage
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.media.LoopVideo
import java.io.File

suspend fun copyToCache(context: Context, uri: Uri): File? = withContext(Dispatchers.IO) {
    runCatching {
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(context.contentResolver.getType(uri)) ?: "jpg"
        val f = File(context.cacheDir, "up/story_${System.currentTimeMillis()}.$ext").apply { parentFile?.mkdirs() }
        context.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
        f
    }.getOrNull()
}

/** Hikoya uchun rasm yoki video tanlash varag'i; tanlangach muharrir ochiladi. Natija - varaqni ochuvchi funksiya. */
@Composable
fun rememberStoryPicker(): () -> Unit {
    val context = LocalContext.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var open by rememberSaveable { mutableStateOf(false) }
    fun go(uri: Uri) { scope.launch {
        val video = context.contentResolver.getType(uri)?.startsWith("video") == true
        val f = copyToCache(context, uri)
        open = false
        if (f == null) context.toast(t(R.string.couldn_t_prepare_the_file)) else nav.go(Route.StoryPost(f.path, video))
    } }
    val system = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) go(it) }
    val camera = rememberCamera { open = false; nav.go(Route.StoryPost(it.path, false)) }
    if (open) ModalBottomSheet({ open = false }) {
        val media = rememberMedia()
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t(R.string.new_story), Modifier.weight(1f), style = MaterialTheme.typography.titleLargeEmphasized)
            IcButton(R.drawable.ic_library_photo, t(R.string.system_gallery)) { system.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
        }
        MediaGrid(media, emptyList(), 24.dp, multi = false, camera = camera, system = { system.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }, open = { go(it.uri) }, toggle = {})
    }
    return { open = true }
}

/** Hikoya muharriri: butun ekran kadr, ustida asboblar, pastda izoh; "Keyingi" ulashish sozlamalarini ochadi. */
@Composable
fun StoryPostScreen(path: String, video: Boolean) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val c = MaterialTheme.colorScheme
    var caption by rememberSaveable { mutableStateOf("") }
    var share by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val premium = app.store.me?.isPremium == true
    val limit = if (premium) 2048 else 200
    val loaded by produceState<Result<StoryCanvas>?>(null) { if (!video) value = withContext(Dispatchers.IO) { runCatching { StoryCanvas(loadUpright(File(path))!!) } } }
    val canvas = loaded?.getOrNull()
    var draw by remember { mutableStateOf(false) }
    var ink by remember { mutableStateOf(Color.White) }
    var width by remember { mutableFloatStateOf(.012f) }
    var emoji by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Overlay?>(null) }
    fun post(privacy: TdApi.StoryPrivacySettings, hours: Int, keep: Boolean, protect: Boolean) {
        busy = true
        // Ekran yopilsa ham yuklash davom etishi uchun ilova darajasidagi scope
        app.scope.launch {
            try {
                val content = withContext(Dispatchers.IO) {
                    if (video) TdApi.InputStoryContentVideo(TdApi.InputFileLocal(path), IntArray(0), videoInfo(File(path)).third.toDouble().coerceIn(0.0, 60.0), 0.0, false)
                    else TdApi.InputStoryContentPhoto(TdApi.InputFileLocal(canvas!!.render(File(context.cacheDir, "up/s_${System.nanoTime()}.jpg")).path), IntArray(0))
                }
                app.td.send(TdApi.PostStory(app.store.selfId, content, null, plain(caption.trim()), null, privacy, IntArray(0), hours * 3600, null, keep, protect))
                withContext(Dispatchers.Main) { context.toast(t(R.string.uploading_story)); nav.back() }
            } catch (e: TdException) { withContext(Dispatchers.Main) { busy = false; context.toast(e.message.orEmpty()) } }
            catch (e: Exception) { withContext(Dispatchers.Main) { busy = false; context.toast(t(R.string.couldn_t_prepare_the_file)) } }
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // Klaviatura ochilganda kadr kichraymaydi: izoh maydoni uning ustiga ko'tariladi
        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Box(Modifier.fillMaxSize().padding(bottom = 80.dp), Alignment.Center) {
              Box(Modifier.aspectRatio(9f / 16)) {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(28.dp)).background(Color(0xFF1C1C1E)), Alignment.Center) {
                    if (video) LoopVideo(path, Modifier.fillMaxSize(), ContentScale.Fit)
                    else if (canvas != null) StoryStage(canvas, draw, ink, width, Modifier.fillMaxSize()) { editing = it; writing = true }
                    else if (loaded == null) LoadingIndicator() else Text(t(R.string.couldn_t_prepare_the_file), color = Color.White)
                }
                Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(12.dp), Arrangement.spacedBy(8.dp)) {
                    Glass(R.drawable.ic_close, t(R.string.cancel)) { nav.back() }
                    Spacer(Modifier.weight(1f))
                    if (canvas != null) {
                        if (canvas.canUndo) Glass(R.drawable.ic_undo, t(R.string.undo)) { canvas.undo() }
                        Glass(R.drawable.ic_edit, t(R.string.draw), draw) { draw = !draw; emoji = false }
                        Glass(R.drawable.ic_text_fields, t(R.string.add_text)) { draw = false; emoji = false; editing = null; writing = true }
                        Glass(R.drawable.ic_mood, t(R.string.add_emoji), emoji) { draw = false; emoji = !emoji }
                    }
                }
                if (canvas != null) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp)) {
                    if (draw) Column(Modifier.clip(RoundedCornerShape(24.dp)).background(Color.Black.copy(alpha = .55f)).padding(12.dp)) { Palette(ink) { ink = it }; Slider(width, { width = it }, valueRange = .004f..0.04f) }
                    if (emoji) LazyRow(Modifier.clip(RoundedCornerShape(24.dp)).background(Color.Black.copy(alpha = .55f)).padding(8.dp)) {
                        items(EMOJIS) { e -> Box(Modifier.size(48.dp).clip(CircleShape).clickable { canvas.add(Overlay(e, Color.White, true, false)); emoji = false }, Alignment.Center) { Text(e, fontSize = 30.sp) } }
                    }
                }
              }
            }
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding().padding(12.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
                BasicTextField(
                    caption, { caption = it.take(limit) }, Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF2C2C2E)).padding(horizontal = 20.dp, vertical = 16.dp),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White), maxLines = 4, cursorBrush = SolidColor(Color.White),
                    decorationBox = { f -> Box { if (caption.isEmpty()) Text(t(R.string.add_a_caption), color = Color.White.copy(alpha = .6f), style = MaterialTheme.typography.bodyLarge); f() } },
                )
                Button({ draw = false; share = true }, ButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight), Modifier.height(56.dp), enabled = video || canvas != null) { Text(t(R.string.next), style = MaterialTheme.typography.titleMediumEmphasized) }
            }
        }
        if (writing && canvas != null) TextEntry(editing, { writing = false }) { s, col, filled ->
            val o = editing
            if (o == null) { if (s.isNotEmpty()) canvas.add(Overlay(s, col, false, filled)) }
            else if (s.isEmpty()) canvas.remove(o) else { o.text = s; o.color = col; o.filled = filled }
            writing = false
        }
    }
    if (share) ShareSheet(busy, premium, { if (!busy) share = false }, ::post)
}

/** Kim ko'radi, qancha turadi va qo'shimcha cheklovlar; "Joylash" shu yerda. */
@Composable
private fun ShareSheet(busy: Boolean, premium: Boolean, close: () -> Unit, post: (TdApi.StoryPrivacySettings, Int, Boolean, Boolean) -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val c = MaterialTheme.colorScheme
    var who by rememberSaveable { mutableIntStateOf(1) }
    var people by rememberSaveable { mutableStateOf(longArrayOf()) }
    var choose by remember { mutableStateOf(false) }
    var hours by rememberSaveable { mutableIntStateOf(24) }
    var keep by rememberSaveable { mutableStateOf(false) }
    var protect by rememberSaveable { mutableStateOf(false) }
    val can by produceState<TdApi.CanPostStoryResult?>(null) { value = app.td.tryOrNull(TdApi.CanPostStory(app.store.selfId)) }
    val block = when (val r = can) {
        null, is TdApi.CanPostStoryResultOk -> null
        is TdApi.CanPostStoryResultPremiumNeeded -> t(R.string.telegram_premium_is_required_to_post_sto)
        is TdApi.CanPostStoryResultActiveStoryLimitExceeded -> t(R.string.you_reached_the_limit_of_active_stories)
        is TdApi.CanPostStoryResultWeeklyLimitExceeded -> t(R.string.weekly_limit_try_again_in_x, Fmt.ttl(r.retryAfter))
        is TdApi.CanPostStoryResultMonthlyLimitExceeded -> t(R.string.monthly_limit_try_again_in_x, Fmt.ttl(r.retryAfter))
        is TdApi.CanPostStoryResultLiveStoryIsActive -> t(R.string.end_your_live_stream_first)
        else -> t(R.string.you_can_t_post_a_story_right_now)
    }
    val rows = listOf(
        Triple(t(R.string.everybody), t(R.string.everybody_sub), R.drawable.ic_public), Triple(t(R.string.contacts), t(R.string.contacts_sub), R.drawable.ic_group),
        Triple(t(R.string.close_friends), t(R.string.close_friends_sub), R.drawable.ic_star), Triple(t(R.string.selected_people), if (people.isEmpty()) t(R.string.choose_people) else t(R.string.n_people, people.size), R.drawable.ic_person_add),
    )
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState())) {
            Text(t(R.string.share_story), Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.headlineSmallEmphasized)
            if (block != null) Text(block, Modifier.padding(16.dp).fillMaxWidth().clip(MaterialTheme.shapes.large).background(c.errorContainer).padding(16.dp), color = c.onErrorContainer)
            SectionTitle(t(R.string.who_can_see_2))
            Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                rows.forEachIndexed { i, (title, sub, icon) ->
                    SegmentedListItem(
                        selected = who == i, onClick = { if (i == 3) choose = true else who = i }, shapes = ListItemDefaults.segmentedShapes(i, rows.size),
                        leadingContent = { Ic(icon, null) }, supportingContent = { Text(sub) }, trailingContent = { if (who == i) Ic(R.drawable.ic_check_circle_fill, null, tint = c.primary) },
                        colors = ListItemDefaults.segmentedColors(containerColor = c.surfaceContainerHigh),
                    ) { Text(title) }
                }
            }
            SectionTitle(t(R.string.duration))
            val opts = listOf(6, 12, 24, 48)
            Connected(opts.map { t(R.string.n_hours_short, it) }, opts.indexOf(hours)) { i -> if (opts[i] == 24 || premium) hours = opts[i] else context.toast(t(R.string.durations_other_than_24_hours_are_premiu)) }
            SectionTitle(t(R.string.more))
            SegmentedGroup(
                listOf(
                    Row3(t(R.string.keep_on_profile), t(R.string.stays_on_your_profile_after_it_expires), R.drawable.ic_bookmark, checked = keep) { keep = !keep },
                    Row3(t(R.string.disallow_forwarding_and_screenshots), icon = R.drawable.ic_shield, checked = protect) { protect = !protect },
                ),
            )
        }
        val h = ButtonDefaults.MediumContainerHeight
        Button({
            post(when (who) { 0 -> TdApi.StoryPrivacySettingsEveryone(LongArray(0)); 1 -> TdApi.StoryPrivacySettingsContacts(LongArray(0)); 2 -> TdApi.StoryPrivacySettingsCloseFriends(); else -> TdApi.StoryPrivacySettingsSelectedUsers(people) }, hours, keep, protect)
        }, ButtonDefaults.shapesFor(h), Modifier.fillMaxWidth().padding(16.dp).height(h), enabled = !busy && block == null && can != null) {
            if (busy) LoadingIndicator(Modifier.size(28.dp)) else { Ic(R.drawable.ic_send_fill, null, Modifier.size(ButtonDefaults.iconSizeFor(h))); Text(t(R.string.post), Modifier.padding(start = ButtonDefaults.iconSpacingFor(h)), style = ButtonDefaults.textStyleFor(h)) }
        }
    }
    if (choose) ChatPickerDialog(t(R.string.choose_people), 100, { x -> x.type is TdApi.ChatTypePrivate && app.store.user(x)?.let { it.type is TdApi.UserTypeRegular && it.id != app.store.selfId } == true }, { choose = false }, t(R.string.done)) { l ->
        people = l.map { Store.userId(it) }.toLongArray(); who = 3; choose = false
    }
}

@Composable
fun Connected(items: List<String>, selected: Int, onSelect: (Int) -> Unit) = Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
    items.forEachIndexed { i, t ->
        ToggleButton(
            i == selected, { onSelect(i) }, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
            shapes = when (i) { 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes(); items.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes(); else -> ButtonGroupDefaults.connectedMiddleButtonShapes() },
        ) { Text(t, maxLines = 1) }
    }
}

/** Ko'p tablar uchun: gorizontal aylanadigan bog'langan tugmalar guruhi. */
@Composable
fun ScrollTabs(items: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val scroll = androidx.compose.foundation.rememberScrollState()
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 16.dp), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        items.forEachIndexed { i, t ->
            ToggleButton(
                i == selected, { onSelect(i) }, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                shapes = when (i) { 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes(); items.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes(); else -> ButtonGroupDefaults.connectedMiddleButtonShapes() },
            ) { Text(t, maxLines = 1) }
        }
    }
}

@Composable
fun StoryArchiveScreen(chatId: Long, archive: Boolean) {
    val app = LocalContext.current.messa
    val nav = LocalNav.current
    val sb = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val list by produceState<List<TdApi.Story>?>(null) {
        val all = ArrayList<TdApi.Story>()
        var from = 0
        while (all.size < 300) {
            val p = app.td.tryOrNull(if (archive) TdApi.GetChatArchivedStories(chatId, from, 100) else TdApi.GetChatPostedToChatPageStories(chatId, from, 100))?.stories.orEmpty()
            if (p.isEmpty()) break
            all += p; from = p.last().id
            value = all.toList()
        }
        value = all.toList()
    }
    Scaffold(
        Modifier.nestedScroll(sb.nestedScrollConnection),
        topBar = { LargeFlexibleTopAppBar({ uz.messa.app.ui.common.BigTitle(if (archive) t(R.string.story_archive) else t(R.string.stories)) }, subtitle = { Text(t(R.string.x_items, list?.size ?: 0)) }, navigationIcon = { BackButton { nav.back() } }, scrollBehavior = sb) },
    ) { pad ->
        val l = list
        when {
            l == null -> LoadingBox()
            l.isEmpty() -> EmptyState(R.drawable.ic_amp_stories, t(R.string.no_stories))
            else -> LazyVerticalGrid(GridCells.Adaptive(112.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(8.dp, pad.calculateTopPadding(), 8.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(l, { _, s -> s.id }) { i, s -> StoryTile(s) { nav.go(Route.StoryViewer(chatId, l.map { it.id }, i)) } }
            }
        }
    }
}

@Composable
fun StoryTile(s: TdApi.Story, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.aspectRatio(.6f).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick), Alignment.Center) {
        when (val c = s.content) {
            is TdApi.StoryContentPhoto -> TdImage(c.photo.sizes.firstOrNull { it.width >= 320 }?.photo ?: c.photo.sizes.lastOrNull()?.photo, c.photo.minithumbnail, Modifier.fillMaxSize())
            is TdApi.StoryContentVideo -> { 
                TdImage(c.video.thumbnail?.file, c.video.minithumbnail, Modifier.fillMaxSize())
                Row(Modifier.align(Alignment.TopEnd).padding(6.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color.Black.copy(alpha = .45f)).padding(start = 4.dp, end = 7.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Ic(R.drawable.ic_play_arrow_fill, null, Modifier.size(14.dp), Color.White)
                    Text(Fmt.duration(c.video.duration.toInt()), Modifier.padding(start = 2.dp), color = Color.White, style = MaterialTheme.typography.labelSmallEmphasized)
                }
            }
            else -> Ic(R.drawable.ic_amp_stories)
        }
        s.interactionInfo?.let {
            // Och rasmda ham o'qilishi uchun to'q taglik
            Row(Modifier.align(Alignment.BottomStart).padding(6.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color.Black.copy(alpha = .45f)).padding(horizontal = 7.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Ic(R.drawable.ic_visibility, null, Modifier.size(13.dp), Color.White)
                Text(Fmt.count(it.viewCount), Modifier.padding(start = 4.dp), color = Color.White, style = MaterialTheme.typography.labelSmallEmphasized)
            }
        }
    }
}
