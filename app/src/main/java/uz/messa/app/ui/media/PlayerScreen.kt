package uz.messa.app.ui.media

import uz.messa.app.ui.common.edgeSwipe
import uz.messa.app.ui.theme.seedScheme
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.materialkolor.hct.Hct
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.produceState
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.ButtonGroup
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import uz.messa.app.i18n.t
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import uz.messa.app.ui.common.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.layout.onPlaced
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.landingPart
import uz.messa.app.ui.common.BackButton
import uz.messa.app.ui.common.EmptyState
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.TdImage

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
    LaunchedEffect(s.key) { if (s.key.isEmpty()) nav.back() }
    PlayerContent(s, queue, app.audio) { nav.back() }
}

/** Muqovaning eng to'yingan rangi: pleyer sxemasi shundan quriladi. null - rangsiz yoki hali yuklanmagan. */
private fun coverSeed(b: androidx.compose.ui.graphics.ImageBitmap): Int? {
    val n = 24
    val px = IntArray(n * n)
    android.graphics.Bitmap.createScaledBitmap(b.asAndroidBitmap(), n, n, true).getPixels(px, 0, n, 0, 0, n, n)
    // 24 ta rang sektori; chroma og'irligi bilan eng kuchlisi yutadi
    val weight = DoubleArray(24); val best = arrayOfNulls<Hct>(24)
    for (p in px) {
        val h = Hct.fromInt(p)
        if (h.chroma < 12 || h.tone < 12 || h.tone > 95) continue
        val i = (h.hue / 15).toInt().coerceIn(0, 23)
        weight[i] += h.chroma
        if ((best[i]?.chroma ?: 0.0) < h.chroma) best[i] = h
    }
    return best[weight.indices.maxBy { weight[it] }]?.toInt()
}

@Composable
private fun rememberCoverScheme(t: Track?): androidx.compose.material3.ColorScheme {
    val base = MaterialTheme.colorScheme
    val dark = base.surface.luminance() < .5f
    val f = if (t != null && !t.voice) uz.messa.app.ui.common.rememberTdFile(t.file, download = false) else null
    val seed by produceState<Int?>(null, t?.fileId, f?.local?.isDownloadingCompleted, f?.local?.downloadedPrefixSize?.let { it / (256 * 1024) }) {
        val art = f?.let { Artwork.load(it)?.first }
        value = if (art == null) null else withContext(Dispatchers.Default) { runCatching { coverSeed(art) }.getOrNull() }
    }
    return remember(seed, base, dark) { seed?.let { seedScheme(it, dark, uz.messa.app.data.Palette.TonalSpot, 0.0) } ?: base }
}

@Composable
fun PlayerContent(s: AudioState, queue: List<Track>, a: AudioPlayer, close: () -> Unit) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var showQueue by remember { mutableStateOf(false) }
    val dispatcher = androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
    val input = remember { androidx.navigationevent.DirectNavigationEventInput() }
    val place = remember { object { var at: androidx.compose.ui.layout.LayoutCoordinates? = null } }
    androidx.compose.runtime.DisposableEffect(dispatcher) { dispatcher?.addInput(input); onDispose { dispatcher?.removeInput(input) } }
    MaterialTheme(colorScheme = rememberCoverScheme(s.track)) {
        val c = MaterialTheme.colorScheme
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides c.onSurface) {
        Box(
            Modifier.fillMaxSize().onPlaced { place.at = it }.pointerInput(Unit) {
                // Pastga tortilsa sahifa barmoq ostida yuradi, qo'yib yuborilsa kichik pleyerga aylanadi.
                // Masofa ekranga nisbatan o'lchanadi: sahifaning o'zi siljigani uchun ichki o'lchov qaltiratardi
                var y = 0f; var start = 0f; var on = false
                fun screen(o: androidx.compose.ui.geometry.Offset) = place.at?.takeIf { it.isAttached }?.localToRoot(o) ?: o
                val speed = androidx.compose.ui.input.pointer.util.VelocityTracker()
                fun event(p: Float) = androidx.navigationevent.NavigationEvent(progress = p, swipeEdge = androidx.navigationevent.NavigationEvent.EDGE_NONE)
                fun finish(ok: Boolean) { if (on) { on = false; if (ok && (y > 110.dp.toPx() || speed.calculateVelocity().y > 1200f && y > 24.dp.toPx())) input.backCompleted() else input.backCancelled() } }
                detectVerticalDragGestures(onDragStart = { y = 0f; start = screen(it).y; speed.resetTracking() }, onDragEnd = { finish(true) }, onDragCancel = { finish(false) }) { ch, _ ->
                    val now = screen(ch.position)
                    ch.consume(); y = (now.y - start).coerceAtLeast(0f); speed.addPosition(ch.uptimeMillis, now)
                    if (!on && y > 0f) { on = true; input.backStarted(event(0f)) }
                    if (on) input.backProgressed(event((y / size.height).coerceIn(0f, 1f)))
                }
            }.background(c.surface),
        ) {
            val bg = s.track?.let { Artwork.cached(it.fileId)?.first }
            if (bg != null) androidx.compose.foundation.Image(bg, null, Modifier.fillMaxSize().blur(80.dp), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            else s.track?.cover?.let { TdImage(it, s.track.mini, Modifier.fillMaxSize().blur(80.dp)) }
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(c.surface.copy(alpha = .62f), c.surface.copy(alpha = .92f)))))
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IcButton(R.drawable.ic_expand_more, t(R.string.close), onClick = close)
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(t(R.string.now_playing), style = MaterialTheme.typography.labelLargeEmphasized)
                        if (s.count > 1) Text("${s.index + 1} / ${s.count}", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                    }
                    Box {
                        var menu by remember { mutableStateOf(false) }
                        IcButton(R.drawable.ic_more_vert, t(R.string.menu)) { menu = true }
                        uz.messa.app.ui.chat.PopupMenu(menu, { menu = false }, listOf(listOf(
                            Triple(t(R.string.library), R.drawable.ic_library_music) { nav.go(uz.messa.app.ui.Route.Music) }, Triple(t(R.string.stop), R.drawable.ic_close) { a.stop() },
                        )))
                    }
                }
                Covers(s, queue, a, Modifier.weight(1f).fillMaxWidth())
                Column(Modifier.widthIn(max = 520.dp).padding(horizontal = 24.dp)) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.title.ifEmpty { t(R.string.audio) }, Modifier.basicMarquee(), style = MaterialTheme.typography.headlineSmallEmphasized, maxLines = 1)
                            Text(s.artist.ifEmpty { t(R.string.unknown_artist) }, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.titleMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        s.track?.takeIf { !it.voice }?.let { ProfileToggle(it) }
                    }
                    Seek(s) { a.seek(it) }
                    Controls(s, a)
                    Tools(s, a) { showQueue = true }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        }
        if (showQueue) ModalBottomSheet({ showQueue = false }) {
            val st = rememberLazyListState((s.index - 1).coerceAtLeast(0))
            Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 12.dp)) {
                Text(t(R.string.queue), style = MaterialTheme.typography.headlineSmallEmphasized)
                Text("${queue.size} · ${Fmt.duration(queue.sumOf { it.duration })}", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            }
            LazyColumn(state = st, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                itemsIndexed(queue, { _, t -> t.key }) { i, t -> TrackRow(t, i, queue.size, t.key == s.key, s.playing) { a.playAt(i) } }
            }
        }
    }
}

/** Muqovalar: yonga surilsa qo'shiq almashadi, pauzada muqova kichrayadi. */
@Composable
private fun Covers(s: AudioState, queue: List<Track>, a: AudioPlayer, modifier: Modifier) {
    val list = queue.ifEmpty { listOfNotNull(s.track) }
    val at = s.index.coerceIn(0, (list.size - 1).coerceAtLeast(0))
    val pager = rememberPagerState(at) { list.size }
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    var swiped by remember { mutableStateOf(false) }
    val index by rememberUpdatedState(at)
    LaunchedEffect(dragged) { if (dragged) swiped = true }
    LaunchedEffect(at, list.size) { if (!swiped && pager.currentPage != at) pager.animateScrollToPage(at) }
    LaunchedEffect(pager) {
        snapshotFlow { Triple(pager.isScrollInProgress, pager.settledPage, swiped) }.collect { (moving, page, by) -> if (!moving && by) { swiped = false; if (page != index) a.playAt(page) } }
    }
    val zoom by animateFloatAsState(if (s.playing || s.buffering) 1f else .86f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "cover")
    HorizontalPager(pager, modifier.edgeSwipe(pager), key = { list.getOrNull(it)?.key ?: it }) { i ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp), Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 420.dp)
            Cover(list.getOrNull(i), side, androidx.compose.foundation.shape.RoundedCornerShape(36.dp), s.playing, Modifier.graphicsLayer { scaleX = zoom; scaleY = zoom }.then(if (i == at) Modifier.landingPart(uz.messa.app.ui.Landing.PLAYER, "cover", page = true) else Modifier))
        }
    }
}

/** Qo'shiqni profilga qo'shish / olib tashlash. */
@Composable
private fun ProfileToggle(tr: Track) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val v by ProfileMusic.version.collectAsState()
    val on by produceState(false, tr.fileId, v) { value = ProfileMusic.isOnProfile(tr) }
    FilledTonalIconToggleButton(on, { scope.launch { if (on) ProfileMusic.remove(ctx, tr.fileId) else ProfileMusic.add(ctx, tr) } }, shapes = IconButtonDefaults.toggleableShapes(), modifier = Modifier.padding(start = 12.dp).size(48.dp)) {
        Ic(if (on) R.drawable.ic_check else R.drawable.ic_add, if (on) t(R.string.remove_from_profile) else t(R.string.add_to_profile))
    }
}

/** Katta bog'langan tugmalar: bosilgani kengayadi, qo'shnilari torayadi. */
@Composable
private fun Controls(s: AudioState, a: AudioPlayer) {
    val c = MaterialTheme.colorScheme
    val round by animateDpAsState(if (s.playing) 28.dp else 44.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "play")
    ButtonGroup({}, Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        customItem({
            val src = remember { MutableInteractionSource() }
            FilledTonalIconButton({ a.previous() }, IconButtonDefaults.shapes(), Modifier.weight(1f).height(88.dp).animateWidth(src), interactionSource = src) { Ic(R.drawable.ic_skip_previous_fill, t(R.string.previous), Modifier.size(34.dp)) }
        }, {})
        customItem({
            val src = remember { MutableInteractionSource() }
            FilledIconButton(
                { a.playPause() }, IconButtonDefaults.shapes(shape = androidx.compose.foundation.shape.RoundedCornerShape(round.coerceAtLeast(0.dp)), pressedShape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)),
                Modifier.weight(1.5f).height(88.dp).animateWidth(src), interactionSource = src,
            ) { if (s.buffering) LoadingIndicator(Modifier.size(48.dp), c.onPrimary) else Ic(if (s.playing) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill, t(R.string.play), Modifier.size(44.dp)) }
        }, {})
        customItem({
            val src = remember { MutableInteractionSource() }
            FilledTonalIconButton({ a.next() }, IconButtonDefaults.shapes(), Modifier.weight(1f).height(88.dp).animateWidth(src), enabled = s.shuffle || s.index < s.count - 1 || s.repeat == Player.REPEAT_MODE_ALL, interactionSource = src) { Ic(R.drawable.ic_skip_next, t(R.string.next), Modifier.size(34.dp)) }
        }, {})
    }
}

@Composable
private fun Tools(s: AudioState, a: AudioPlayer, queue: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val colors = IconButtonDefaults.iconToggleButtonColors(contentColor = c.onSurfaceVariant, checkedContainerColor = c.secondaryContainer, checkedContentColor = c.onSecondaryContainer)
    androidx.compose.material3.Surface(Modifier.fillMaxWidth(), shape = CircleShape, color = c.surfaceContainerHigh.copy(alpha = .8f)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconToggleButton(s.shuffle, { a.toggleShuffle() }, shapes = IconButtonDefaults.toggleableShapes(), colors = colors) { Ic(R.drawable.ic_shuffle, t(R.string.shuffle)) }
            IconToggleButton(s.repeat != Player.REPEAT_MODE_OFF, { a.cycleRepeat() }, shapes = IconButtonDefaults.toggleableShapes(), colors = colors) { Ic(if (s.repeat == Player.REPEAT_MODE_ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat, t(R.string.repeat)) }
            val sp = s.speed.toString().removeSuffix(".0")
            val label = t(R.string.xx_speed, sp)
            IconToggleButton(s.speed != 1f, { a.cycleSpeed() }, shapes = IconButtonDefaults.toggleableShapes(), modifier = Modifier.semantics { contentDescription = label }, colors = colors) { Text("$sp×", style = MaterialTheme.typography.labelLargeEmphasized, maxLines = 1, softWrap = false) }
            IcButton(R.drawable.ic_queue_music, t(R.string.queue), tint = c.onSurfaceVariant, onClick = queue)
        }
    }
}

/**
 * Slayder ostidagi to'lqinli trek. Tutqich markazi chetdan THUMB / 2 ichkarida yuradi, tayyor indikator esa to'liq
 * kenglikda chizadi va oxirida tutqichdan o'tib ketadi. Bu yerda to'lqin tutqichgacha, qolgani tutqichdan keyin chiziladi.
 */
@Composable
private fun WaveTrack(value: () -> Float, amp: () -> Float, moving: Boolean, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val phase = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        var last = androidx.compose.runtime.withFrameNanos { it }
        while (true) androidx.compose.runtime.withFrameNanos { phase.floatValue = (phase.floatValue + (it - last) / 1e9f) % 1f; last = it }
    }
    val path = remember { androidx.compose.ui.graphics.Path() }
    androidx.compose.foundation.Canvas(modifier) {
        val w = 4.dp.toPx(); val r = w / 2; val thumb = 4.dp.toPx(); val gap = thumb / 2 + 4.dp.toPx()
        val mid = size.height / 2
        val x = thumb / 2 + value().coerceIn(0f, 1f) * (size.width - thumb)
        val from = x + gap + r; val end = size.width - r
        if (from < end) {
            drawLine(c.secondaryContainer, androidx.compose.ui.geometry.Offset(from, mid), androidx.compose.ui.geometry.Offset(end, mid), w, androidx.compose.ui.graphics.StrokeCap.Round)
            drawCircle(c.primary, r, androidx.compose.ui.geometry.Offset(end, mid))
        }
        val to = x - gap - r
        if (to <= r) return@Canvas
        val h = (mid - r) * amp(); val len = 36.dp.toPx(); val soft = 12.dp.toPx()
        // Tutqichga yaqinlashganda to'lqin o'rta chiziqqa tekislanadi
        fun y(px: Float) = mid + h * minOf(1f, (to - px) / soft) * kotlin.math.sin((px / len - phase.floatValue) * 2 * Math.PI).toFloat()
        path.reset(); path.moveTo(r, y(r))
        var px = r
        while (px < to) { px = minOf(px + 2.dp.toPx(), to); path.lineTo(px, y(px)) }
        drawPath(path, c.primary, style = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

/** To'lqinli trek ustida ko'rinmas slayder; surilayotganda vaqt ham siljiydi, o'ngda qolgan vaqt. */
@Composable
private fun Seek(s: AudioState, onSeek: (Float) -> Unit) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val v = drag ?: s.position
    val amp by animateFloatAsState(if (s.playing && drag == null) 1f else 0f, label = "wave")
    Box(Modifier.fillMaxWidth().height(40.dp), Alignment.Center) {
        WaveTrack({ v }, { amp }, s.playing, Modifier.fillMaxWidth().height(14.dp))
        Slider(
            v, { drag = it }, Modifier.fillMaxWidth(), onValueChangeFinished = { drag?.let(onSeek); drag = null },
            colors = SliderDefaults.colors(activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
        )
    }
    val sec = drag?.let { (it * s.durationSec).toInt() } ?: s.positionSec
    Row(Modifier.fillMaxWidth()) {
        Text(Fmt.duration(sec), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("-" + Fmt.duration((s.durationSec - sec).coerceAtLeast(0)), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
