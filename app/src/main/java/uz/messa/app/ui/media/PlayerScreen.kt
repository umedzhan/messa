package uz.messa.app.ui.media

import uz.messa.app.i18n.t
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.Player
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.MessaApp
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.common.BackButton
import uz.messa.app.ui.common.EmptyState
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.TdImage
import uz.messa.app.ui.common.rememberMorph

/** Muqova: bo'lmasa tonal fonda nota. */
@Composable
fun Cover(t: Track?, size: Dp, shape: Shape, playing: Boolean, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    // To'liq o'lchamdagi muqova audio fayl ichidan; bo'lmasa eng katta eskiz
    val f = if (t != null && !t.voice) uz.messa.app.ui.common.rememberTdFile(t.file, download = false) else null
    val art by androidx.compose.runtime.produceState(t?.let { Artwork.cached(it.fileId)?.first }, t?.fileId, f?.local?.isDownloadingCompleted, f?.local?.downloadedPrefixSize?.let { it / (256 * 1024) }) {
        if (f != null && value == null) Artwork.load(f)?.let { value = it.first }
    }
    Box(modifier.size(size).clip(shape).background(c.tertiary), Alignment.Center) {
        val a = art
        if (a != null) androidx.compose.foundation.Image(a, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else if (t?.cover != null) TdImage(t.cover, t.mini, Modifier.fillMaxSize(), priority = 20)
        else Ic(if (t?.voice == true) R.drawable.ic_mic_fill else R.drawable.ic_music_note, null, Modifier.size(size * .45f), c.onTertiary)
    }
}

@Composable
fun PlayerScreen() {
    val app = LocalContext.current.messa
    val nav = LocalNav.current
    val s by app.audio.state.collectAsState()
    val queue by app.audio.queue.collectAsState()
    var showQueue by remember { mutableStateOf(false) }
    LaunchedEffect(s.key) { if (s.key.isEmpty()) nav.back() }
    val c = MaterialTheme.colorScheme
    val spin = rememberInfiniteTransition(label = "spin")
    val angle by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(20000, easing = LinearEasing), RepeatMode.Restart), label = "angle")
    Box(Modifier.fillMaxSize().background(c.surface)) {
        // Fon: muqovaning xira, kattalashtirilgan nusxasi
        val bg = s.track?.let { Artwork.cached(it.fileId)?.first }
        if (bg != null) androidx.compose.foundation.Image(bg, null, Modifier.fillMaxSize().blur(80.dp), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else s.track?.cover?.let { TdImage(it, s.track?.mini, Modifier.fillMaxSize().blur(80.dp)) }
        Box(Modifier.fillMaxSize().background(c.surface.copy(alpha = .72f)))
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IcButton(R.drawable.ic_expand_more, t(R.string.close)) { nav.back() }
                Text(if (s.count > 1) "${s.index + 1} / ${s.count}" else t(R.string.now_playing), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLargeEmphasized)
                s.track?.takeIf { !it.voice }?.let { tr ->
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    val scope2 = androidx.compose.runtime.rememberCoroutineScope()
                    val pv by ProfileMusic.version.collectAsState()
                    val on by androidx.compose.runtime.produceState(false, tr.fileId, pv) { value = ProfileMusic.isOnProfile(tr) }
                    IcButton(if (on) R.drawable.ic_check_circle else R.drawable.ic_add, if (on) t(R.string.remove_from_profile) else t(R.string.add_to_profile)) {
                        scope2.launch { if (on) ProfileMusic.remove(ctx, tr.fileId) else ProfileMusic.add(ctx, tr) }
                    }
                }
                IcButton(R.drawable.ic_queue_music, t(R.string.queue)) { showQueue = true }
            }
            Spacer(Modifier.weight(.5f))
            // O'ynayotganda gulsimon shakl sekin aylanadi, pauzada yumaloq kvadratga qaytadi
            val shape = rememberMorph(MaterialShapes.Square, MaterialShapes.Cookie12Sided, s.playing)
            Box(Modifier.fillMaxWidth().widthIn(max = 380.dp).aspectRatio(1f), Alignment.Center) {
                Cover(s.track, 340.dp, shape, s.playing, Modifier.rotate(if (s.playing) angle else 0f))
            }
            Spacer(Modifier.weight(.5f))
            Text(s.title.ifEmpty { t(R.string.audio) }, Modifier.fillMaxWidth().basicMarquee(), style = MaterialTheme.typography.headlineMediumEmphasized, maxLines = 1, textAlign = TextAlign.Center)
            Text(s.artist.ifEmpty { t(R.string.unknown_artist) }, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            Seek(s.position, s.playing) { app.audio.seek(it) }
            Row(Modifier.fillMaxWidth()) {
                Text(Fmt.duration(s.positionSec), style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.weight(1f))
                Text(Fmt.duration(s.durationSec), style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                IconToggleButton(s.shuffle, { app.audio.toggleShuffle() }, shapes = IconButtonDefaults.toggleableShapes()) { Ic(R.drawable.ic_shuffle, t(R.string.shuffle), tint = if (s.shuffle) c.primary else c.onSurfaceVariant) }
                FilledTonalIconButton({ app.audio.previous() }, IconButtonDefaults.shapes(), Modifier.size(64.dp)) { Ic(R.drawable.ic_skip_previous_fill, t(R.string.previous), Modifier.size(30.dp)) }
                // Asosiy tugma: ijroda kvadrat, pauzada doira (expressive shakl almashinuvi)
                FilledIconButton(
                    { app.audio.playPause() }, IconButtonDefaults.shapes(shape = if (s.playing) RoundedSquare else CircleShape, pressedShape = MaterialShapes.Cookie9Sided.toShape()), Modifier.size(96.dp),
                ) { if (s.buffering) LoadingIndicator(Modifier.size(48.dp), c.onPrimary) else Ic(if (s.playing) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill, t(R.string.play), Modifier.size(44.dp)) }
                FilledTonalIconButton({ app.audio.next() }, IconButtonDefaults.shapes(), Modifier.size(64.dp), enabled = s.index < s.count - 1 || s.repeat == Player.REPEAT_MODE_ALL) { Ic(R.drawable.ic_skip_next, t(R.string.next), Modifier.size(30.dp)) }
                IconToggleButton(s.repeat != Player.REPEAT_MODE_OFF, { app.audio.cycleRepeat() }, shapes = IconButtonDefaults.toggleableShapes()) { Ic(if (s.repeat == Player.REPEAT_MODE_ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat, t(R.string.repeat), tint = if (s.repeat != Player.REPEAT_MODE_OFF) c.primary else c.onSurfaceVariant) }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val sp = s.speed.toString().removeSuffix(".0"); TextButton({ app.audio.cycleSpeed() }, ButtonDefaults.shapes()) { Text(t(R.string.xx_speed, sp)) }
                TextButton({ nav.go(uz.messa.app.ui.Route.Music) }, ButtonDefaults.shapes()) { Ic(R.drawable.ic_library_music, null, Modifier.size(18.dp)); Text(t(R.string.library), Modifier.padding(start = 6.dp)) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (showQueue) ModalBottomSheet({ showQueue = false }) {
        val st = rememberLazyListState(s.index.coerceAtLeast(0))
        Text(t(R.string.queue), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLargeEmphasized)
        LazyColumn(state = st, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            itemsIndexed(queue, { _, t -> t.key }) { i, t -> TrackRow(t, i, queue.size, t.key == s.key, s.playing) { app.audio.playAt(i) } }
        }
    }
}

private val RoundedSquare = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)

/** To'lqinli trek ustida ko'rinmas slayder: surish va bosish ishlaydi. */
@Composable
private fun Seek(position: Float, playing: Boolean, onSeek: (Float) -> Unit) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val v = drag ?: position
    Box(Modifier.fillMaxWidth().height(48.dp), Alignment.Center) {
        LinearWavyProgressIndicator({ v }, Modifier.fillMaxWidth().height(14.dp), amplitude = { if (playing && drag == null) 1f else 0f }, wavelength = 36.dp)
        Slider(
            v, { drag = it }, Modifier.fillMaxWidth(), onValueChangeFinished = { drag?.let(onSeek); drag = null },
            colors = SliderDefaults.colors(activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
        )
    }
}

@Composable
fun TrackRow(t: Track, i: Int, n: Int, active: Boolean, playing: Boolean, onLong: (() -> Unit)? = null, menu: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    SegmentedListItem(
        selected = active, onClick = onClick, onLongClick = onLong, shapes = ListItemDefaults.segmentedShapes(i, n),
        leadingContent = {
            Box(contentAlignment = Alignment.Center) {
                Cover(t, 48.dp, MaterialShapes.Cookie9Sided.toShape(), false)
                if (active) Box(Modifier.size(48.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(Color.Black.copy(alpha = .45f)), Alignment.Center) { Ic(if (playing) R.drawable.ic_graphic_eq else R.drawable.ic_pause_fill, null, tint = Color.White) }
            }
        },
        supportingContent = { Text(t.artist.ifEmpty { t(R.string.unknown) }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = { androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) { Text(Fmt.duration(t.duration), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant); menu?.invoke() } },
        colors = ListItemDefaults.segmentedColors(containerColor = c.surfaceContainerHigh),
    ) { Text(t.title, style = MaterialTheme.typography.titleSmallEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

class MusicModel : ViewModel() {
    private val td = MessaApp.instance.td
    var tracks by mutableStateOf<List<Track>?>(null); private set
    var busy by mutableStateOf(false); private set
    private var next = ""
    private var query = ""
    private var job: Job? = null

    init { search("") }

    fun search(q: String) {
        query = q; next = ""; job?.cancel()
        job = viewModelScope.launch { delay(if (q.isEmpty()) 0 else 350); tracks = null; load() }
    }

    fun more() { if (next.isNotEmpty() && !busy) viewModelScope.launch { load() } }

    private suspend fun load() {
        busy = true
        val r = td.tryOrNull(TdApi.SearchMessages(null, query, next, 100, TdApi.SearchMessagesFilterAudio(), null, 0, 0))
        val add = r?.messages.orEmpty().mapNotNull { m -> (m.content as? TdApi.MessageAudio)?.let { Track.of(it.audio, "a${m.chatId}_${m.id}_") } }
        tracks = (tracks.orEmpty() + add).distinctBy { it.fileId }
        next = r?.nextOffset.orEmpty()
        busy = false
    }
}

/** Barcha chatlardagi musiqa. */
@Composable
fun MusicScreen() {
    val app = LocalContext.current.messa
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val nav = LocalNav.current
    val m = viewModel { MusicModel() }
    val s by app.audio.state.collectAsState()
    var q by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    val end = remember { androidx.compose.runtime.derivedStateOf { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= list.layoutInfo.totalItemsCount - 8 } }
    LaunchedEffect(end.value) { if (end.value) m.more() }
    Scaffold(
        topBar = { TopAppBar({ Text(t(R.string.music), style = MaterialTheme.typography.titleLargeEmphasized) }, navigationIcon = { BackButton { nav.back() } }) },
        bottomBar = { Box(Modifier.navigationBarsPadding()) { uz.messa.app.ui.chat.MiniPlayer() } },
    ) { p ->
        val t = m.tracks
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = p.calculateTopPadding(), bottom = p.calculateBottomPadding() + 16.dp), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            item { OutlinedTextField(q, { q = it; m.search(it) }, Modifier.fillMaxWidth().padding(bottom = 12.dp), placeholder = { Text(t(R.string.song_or_artist)) }, leadingIcon = { Ic(R.drawable.ic_search) }, singleLine = true, shape = CircleShape, colors = uz.messa.app.ui.common.searchColors()) }
            when {
                t == null -> item { Box(Modifier.fillMaxWidth().height(240.dp), Alignment.Center) { LoadingIndicator() } }
                t.isEmpty() -> item { EmptyState(R.drawable.ic_library_music, t(R.string.no_music_found), t(R.string.audio_files_from_your_chats_are_collecte), Modifier.height(420.dp)) }
                else -> itemsIndexed(t, { _, x -> x.key }) { i, x -> TrackRow(x, i, t.size, x.key == s.key, s.playing, onLong = { scope.launch { ProfileMusic.add(context, x) } }) { app.audio.toggle(x, t) } }
            }
            if (m.busy && t != null) item { Box(Modifier.fillMaxWidth().padding(12.dp), Alignment.Center) { LoadingIndicator() } }
        }
    }
}
