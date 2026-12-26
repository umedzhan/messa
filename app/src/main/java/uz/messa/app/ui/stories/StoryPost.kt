package uz.messa.app.ui.stories

import androidx.compose.foundation.horizontalScroll
import uz.messa.app.i18n.t
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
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
import androidx.exifinterface.media.ExifInterface
import coil3.compose.AsyncImage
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
import uz.messa.app.ui.chat.PlayBadge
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

/** Telegram hikoya rasmi 1080x1920 JPEG bo'lishi kerak: markazdan kesamiz, EXIF burilishini hisobga olamiz. */
fun toStoryPhoto(src: File, out: File) {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(src.path, o)
    var sample = 1
    while (minOf(o.outWidth, o.outHeight) / (sample * 2) >= 1080) sample *= 2
    val bmp = BitmapFactory.decodeFile(src.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: error("Rasm o'qilmadi")
    val deg = runCatching { ExifInterface(src.path).rotationDegrees }.getOrDefault(0)
    val rot = if (deg == 0) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg.toFloat()) }, true)
    val res = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
    val k = maxOf(1080f / rot.width, 1920f / rot.height)
    Canvas(res).drawBitmap(rot, Matrix().apply { postScale(k, k); postTranslate((1080 - rot.width * k) / 2, (1920 - rot.height * k) / 2) }, Paint(Paint.FILTER_BITMAP_FLAG))
    out.outputStream().use { res.compress(Bitmap.CompressFormat.JPEG, 88, it) }
}

@Composable
fun StoryPostScreen(path: String, video: Boolean) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    var caption by rememberSaveable { mutableStateOf("") }
    var privacy by rememberSaveable { mutableIntStateOf(1) }
    var hours by rememberSaveable { mutableIntStateOf(24) }
    var keep by rememberSaveable { mutableStateOf(false) }
    var protect by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var edited by rememberSaveable { mutableStateOf<String?>(null) }
    var editor by remember { mutableStateOf(false) }
    val photo = edited ?: path
    val can by produceState<TdApi.CanPostStoryResult?>(null) { value = app.td.tryOrNull(TdApi.CanPostStory(app.store.selfId)) }
    val premium = app.store.me?.isPremium == true
    val block = when (val c = can) {
        null, is TdApi.CanPostStoryResultOk -> null
        is TdApi.CanPostStoryResultPremiumNeeded -> t(R.string.telegram_premium_is_required_to_post_sto)
        is TdApi.CanPostStoryResultActiveStoryLimitExceeded -> t(R.string.you_reached_the_limit_of_active_stories)
        is TdApi.CanPostStoryResultWeeklyLimitExceeded -> t(R.string.weekly_limit_try_again_in_x, Fmt.ttl(c.retryAfter))
        is TdApi.CanPostStoryResultMonthlyLimitExceeded -> t(R.string.monthly_limit_try_again_in_x, Fmt.ttl(c.retryAfter))
        is TdApi.CanPostStoryResultLiveStoryIsActive -> t(R.string.end_your_live_stream_first)
        else -> t(R.string.you_can_t_post_a_story_right_now)
    }
    fun post() {
        busy = true
        // Ekran yopilsa ham yuklash davom etishi uchun ilova darajasidagi scope
        app.scope.launch {
            try {
                val content = withContext(Dispatchers.IO) {
                    if (video) TdApi.InputStoryContentVideo(TdApi.InputFileLocal(path), IntArray(0), videoInfo(File(path)).third.toDouble().coerceIn(0.0, 60.0), 0.0, false)
                    else { val o = File(context.cacheDir, "up/s_${System.nanoTime()}.jpg"); toStoryPhoto(File(photo), o); TdApi.InputStoryContentPhoto(TdApi.InputFileLocal(o.path), IntArray(0)) }
                }
                val p: TdApi.StoryPrivacySettings = when (privacy) { 0 -> TdApi.StoryPrivacySettingsEveryone(LongArray(0)); 1 -> TdApi.StoryPrivacySettingsContacts(LongArray(0)); else -> TdApi.StoryPrivacySettingsCloseFriends() }
                app.td.send(TdApi.PostStory(app.store.selfId, content, null, plain(caption.trim()), null, p, IntArray(0), hours * 3600, null, keep, protect))
                withContext(Dispatchers.Main) { context.toast(t(R.string.uploading_story)); nav.back() }
            } catch (e: TdException) { withContext(Dispatchers.Main) { busy = false; context.toast(e.message.orEmpty()) } }
            catch (e: Exception) { withContext(Dispatchers.Main) { busy = false; context.toast(t(R.string.couldn_t_prepare_the_file)) } }
        }
    }
    Scaffold(
        topBar = { TopAppBar({ Text(t(R.string.new_story), style = MaterialTheme.typography.titleLargeEmphasized) }, navigationIcon = { BackButton { nav.back() } }) },
        bottomBar = {
            val h = ButtonDefaults.LargeContainerHeight
            Button({ post() }, ButtonDefaults.shapesFor(h), Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp).height(h), enabled = !busy && block == null && can != null) {
                if (busy) LoadingIndicator() else { Ic(R.drawable.ic_send_fill, null, Modifier.size(ButtonDefaults.iconSizeFor(h))); Text(t(R.string.post), Modifier.padding(start = ButtonDefaults.iconSpacingFor(h)), style = ButtonDefaults.textStyleFor(h)) }
            }
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Box(Modifier.fillMaxWidth(), Alignment.Center) {
                Box(Modifier.width(220.dp).aspectRatio(9f / 16).clip(MaterialTheme.shapes.extraLarge).background(Color.Black)) {
                    if (video) LoopVideo(path, Modifier.fillMaxSize()) else AsyncImage(File(photo), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    if (!video) androidx.compose.material3.FilledTonalButton({ editor = true }, ButtonDefaults.shapes(), Modifier.align(Alignment.BottomCenter).padding(10.dp)) { Ic(R.drawable.ic_edit, null, Modifier.size(18.dp)); Text(t(R.string.edit), Modifier.padding(start = 6.dp)) }
                }
            }
            if (editor) StoryEditor(path, { editor = false }) { edited = it; editor = false }
            if (block != null) Text(block, Modifier.padding(16.dp).fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.errorContainer).padding(16.dp), color = MaterialTheme.colorScheme.onErrorContainer)
            OutlinedTextField(caption, { caption = it.take(if (premium) 2048 else 200) }, Modifier.fillMaxWidth().padding(16.dp), label = { Text(t(R.string.caption)) }, shape = MaterialTheme.shapes.large)
            SectionTitle(t(R.string.who_can_see_2))
            Connected(listOf(t(R.string.everybody), t(R.string.contacts), t(R.string.close_friends)), privacy) { privacy = it }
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
