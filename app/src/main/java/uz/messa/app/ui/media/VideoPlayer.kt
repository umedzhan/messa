@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package uz.messa.app.ui.media

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import kotlinx.coroutines.delay
import kotlin.math.abs
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.td.Fmt
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.ModalBottomSheet
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SectionTitle
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.stories.ScrollTabs

/** Sifat varianti: [label] - "720p", [uri] - manba. */
data class Quality(val label: String, val uri: String)

/** Pleyerning ko'rinadigan holati; vaqtlar millisekundda. */
data class VideoUi(
    val playing: Boolean = false, val waiting: Boolean = false, val ended: Boolean = false, val failed: Boolean = false, val pos: Long = 0, val dur: Long = 0, val buffered: Long = 0,
    val speed: Float = 1f, val muted: Boolean = false, val loop: Boolean = false,
)

/** Ko'rilgan joy: qayta ochilganda (yoki varaqlab qaytilganda) shu yerdan davom etadi. */
object VideoMemory {
    private val at = object : LinkedHashMap<String, Long>() { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Long>?) = size > 100 }
    fun save(key: String, pos: Long, dur: Long) { if (keep(pos, dur)) at[key] = pos else at.remove(key) }
    operator fun get(key: String) = at[key] ?: 0L
    /** Qisqa video, boshlanishi va oxiri eslab qolinmaydi. */
    fun keep(pos: Long, dur: Long) = dur >= 30_000 && pos > 5_000 && pos < dur - 5_000
}

/** Bir balandlikdagi variantlardan telefonlarda eng yaxshi qo'llanadigani (h264) olinadi. */
fun qualities(v: TdApi.MessageVideo): List<Quality> = v.alternativeVideos.orEmpty().filter { it.video != null }
    .groupBy { minOf(it.width, it.height) }.toSortedMap(compareByDescending { it })
    .map { (h, l) -> Quality("${h}p", tdUri((l.firstOrNull { it.codec.contains("h264") || it.codec.contains("avc") } ?: l.first()).video.id).toString()) }

val SPEEDS = listOf(.5f, .75f, 1f, 1.25f, 1.5f, 2f)
private const val SKIP = 10_000L

private tailrec fun Context.activity(): Activity? = when (this) { is Activity -> this; is ContextWrapper -> baseContext.activity(); else -> null }

/** Ilova kichik oynada (PiP) turganmi. */
@Composable
fun rememberInPip(): Boolean {
    val a = LocalContext.current.activity() as? ComponentActivity
    var pip by remember { mutableStateOf(a?.isInPictureInPictureMode == true) }
    DisposableEffect(a) {
        val l = Consumer<PictureInPictureModeChangedInfo> { pip = it.isInPictureInPictureMode }
        a?.addOnPictureInPictureModeChangedListener(l)
        onDispose { a?.removeOnPictureInPictureModeChangedListener(l) }
    }
    return pip
}

/** Boshqaruv paneli o'z chetidan sirg'alib chiqadi va o'sha chetga qaytadi: [top] - tepadan, aks holda pastdan. */
@Composable
internal fun SlideBar(visible: Boolean, top: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val move = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>(); val away = MaterialTheme.motionScheme.fastEffectsSpec<IntOffset>()
    val dir = if (top) -1 else 1
    AnimatedVisibility(visible, modifier, enter = slideInVertically(move) { it * dir }, exit = slideOutVertically(away) { it * dir }) { content() }
}

/** Boshqaruv yashirilganda tizim panellari ham yashirinadi; chiqishda hammasi joyiga qaytadi. */
@Composable
fun Immersive(hidden: Boolean) {
    val view = LocalView.current
    val ctl = remember(view) { view.context.activity()?.window?.let { WindowCompat.getInsetsController(it, view) } }
    LaunchedEffect(ctl, hidden) {
        ctl?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hidden) ctl?.hide(WindowInsetsCompat.Type.systemBars()) else ctl?.show(WindowInsetsCompat.Type.systemBars())
    }
    DisposableEffect(ctl) { onDispose { ctl?.show(WindowInsetsCompat.Type.systemBars()); view.context.activity()?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED } }
}

/**
 * To'liq ekranli video. Bir bosish - boshqaruv, chetini ikki marta bosish - 10 soniya, bosib turish - 2x,
 * ikki barmoq - kattalashtirish. [key] - ko'rilgan joyni eslab qolish kaliti.
 */
@Composable
fun VideoPlayer(source: String, key: String, loop: Boolean, ui: Boolean, setUi: (Boolean) -> Unit, zoomed: (Boolean) -> Unit, start: Long = 0, qualities: List<Quality> = emptyList(), caption: String = "") {
    val context = LocalContext.current
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val p = rememberVideoPlayer(source, loop, muted = false, resume = maxOf(VideoMemory[key], start))
    var s by remember(p) { mutableStateOf(VideoUi(waiting = true, loop = loop)) }
    var failed by remember(p) { mutableStateOf(false) }
    var quality by remember(p) { mutableIntStateOf(0) }
    var drag by remember(p) { mutableStateOf<Float?>(null) }
    var fast by remember(p) { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var touched by remember { mutableIntStateOf(0) }
    val pip = rememberInPip()

    fun read() { s = VideoUi(p.playWhenReady && p.playbackState != Player.STATE_ENDED, p.playbackState == Player.STATE_BUFFERING && !failed, p.playbackState == Player.STATE_ENDED, failed, p.currentPosition.coerceAtLeast(0), p.duration.coerceAtLeast(0), p.bufferedPosition.coerceAtLeast(0), p.playbackParameters.speed, p.volume == 0f, p.repeatMode == Player.REPEAT_MODE_ONE) }
    LaunchedEffect(p) { while (true) { read(); delay(200) } }
    DisposableEffect(p) {
        val l = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { failed = true; setUi(true) }
            override fun onEvents(player: Player, events: Player.Events) = read()
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) setUi(true) }
        }
        p.addListener(l)
        // Pleyerni egasi bo'shatadi, shuning uchun joy o'sha paytgacha oxirgi o'qilgan holatdan olinadi
        onDispose { VideoMemory.save(key, s.pos, s.dur); runCatching { p.removeListener(l) } }
    }
    DisposableEffect(view, s.playing) { view.keepScreenOn = s.playing; onDispose { view.keepScreenOn = false } }
    // Ijro paytida boshqaruv uch soniyadan keyin o'zi yashirinadi
    LaunchedEffect(ui, s.playing, touched, drag == null, settings) { if (ui && s.playing && drag == null && !settings) { delay(3000); setUi(false) } }

    fun seek(ms: Long) { val d = p.duration; p.seekTo(if (d > 0) ms.coerceIn(0, d) else ms.coerceAtLeast(0)); read() }
    fun toggle() { touched++; if (failed) { failed = false; p.prepare(); p.play() } else if (p.playbackState == Player.STATE_ENDED) { p.seekTo(0); p.play() } else if (p.playWhenReady) p.pause() else p.play(); read() }

    // Ikki marta bosish: ketma-ket bosilsa soniyalar yig'iladi
    var skip by remember { mutableIntStateOf(0) }
    var skips by remember { mutableIntStateOf(0) }
    LaunchedEffect(skips) { if (skip != 0) { delay(700); skip = 0 } }
    fun jump(dir: Int) { skip = if (skip * dir > 0) skip + dir * 10 else dir * 10; skips++; seek(p.currentPosition + dir * SKIP) }

    var scale by remember(p) { mutableFloatStateOf(1f) }
    var pan by remember(p) { mutableStateOf(Offset.Zero) }
    val shown by rememberUpdatedState(ui)
    val speed by rememberUpdatedState(s.speed)

    Box(
        Modifier.fillMaxSize().pointerInput(p) {
            var before = 1f
            detectTapGestures(
                onPress = { tryAwaitRelease(); if (fast) { fast = false; p.setPlaybackSpeed(before) } },
                onLongPress = { if (p.isPlaying) { before = speed; fast = true; p.setPlaybackSpeed(2f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } },
                onDoubleTap = { o ->
                    when { o.x < size.width * .36f -> jump(-1); o.x > size.width * .64f -> jump(1); scale > 1.05f -> { scale = 1f; pan = Offset.Zero; zoomed(false) }; else -> toggle() }
                },
                onTap = { setUi(!shown) },
            )
        }.pointerInput(p) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                do {
                    val e = awaitPointerEvent()
                    if (e.changes.count { it.pressed } > 1 || scale > 1.05f) {
                        val c = e.calculateCentroid(useCurrent = false)
                        if (c != Offset.Unspecified) {
                            val z = (scale * e.calculateZoom()).coerceIn(1f, 5f)
                            val at = c - Offset(size.width / 2f, size.height / 2f)
                            val n = (pan - at) * (z / scale) + at + e.calculatePan()
                            val lx = size.width * (z - 1) / 2; val ly = size.height * (z - 1) / 2
                            scale = z; pan = Offset(n.x.coerceIn(-lx, lx), n.y.coerceIn(-ly, ly)); zoomed(z > 1.05f)
                        }
                        e.changes.forEach { it.consume() }
                    }
                } while (e.changes.any { it.pressed })
            }
        },
        Alignment.Center,
    ) {
        // TextureView: kattalashtirish va surib yopishda kadr oyna bilan birga siljiydi
        ContentFrame(p, Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = pan.x; translationY = pan.y }, SURFACE_TYPE_TEXTURE_VIEW, ContentScale.Fit, shutter = {})
        if (!pip) VideoOverlay(
            s, ui, drag, skip, fast, caption, qualities.isNotEmpty(),
            onToggle = ::toggle, onJump = { touched++; seek(p.currentPosition + it * SKIP) },
            onDrag = { f ->
                drag = f
                // Yuklab bo'lingan videoda kadr surgich bilan birga almashadi
                if (!source.startsWith("td:") && quality == 0) p.seekTo((p.duration.coerceAtLeast(0) * f).toLong())
            },
            onDrop = { drag?.let { seek((p.duration.coerceAtLeast(0) * it).toLong()) }; drag = null },
            onMute = { touched++; p.volume = if (p.volume == 0f) 1f else 0f; read() }, onSettings = { settings = true },
            onRotate = { touched++; context.activity()?.let { a -> a.requestedOrientation = if (a.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE } },
            onPip = if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) ({ enterPip(context, p) }) else null,
        )
    }
    // Kichik oynadagi "pauza" tugmasini tizim mediasessiyadan oladi
    DisposableEffect(p, pip) {
        val ms = if (pip) runCatching { MediaSession.Builder(context, p).setId("video").build() }.getOrNull() else null
        onDispose { ms?.release() }
    }
    if (settings) VideoSettings(s, qualities, quality, { settings = false }, { p.setPlaybackSpeed(it); read() }, { p.repeatMode = if (s.loop) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE; read() }) { i ->
        if (i != quality) {
            quality = i
            val at = p.currentPosition
            p.setMediaItem(videoItem(if (i == 0) source else qualities[i - 1].uri), at); failed = false; p.prepare(); p.play()
        }
    }
}

private fun enterPip(context: Context, p: Player) {
    val v = p.videoSize
    val r = if (v.width > 0 && v.height > 0) (v.width * v.pixelWidthHeightRatio / v.height).coerceIn(.42f, 2.38f) else 1.77f
    runCatching { if (Build.VERSION.SDK_INT >= 26) context.activity()?.enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational((r * 1000).toInt(), 1000)).build()) }
}

/** Video foni doim qora: yorug' mavzuda asosiy rangning och varianti olinadi. */
private val accent: Color
    @Composable get() = MaterialTheme.colorScheme.run { if (primary.luminance() < .4f) inversePrimary else primary }

/** Video ustidagi boshqaruv. [drag] - surgich ushlab turilgan joy (0..1), [skip] - yig'ilgan soniyalar (manfiy - orqaga). */
@Composable
internal fun VideoOverlay(
    s: VideoUi, ui: Boolean, drag: Float?, skip: Int, fast: Boolean, caption: String, hasQuality: Boolean, onToggle: () -> Unit, onJump: (Int) -> Unit, onDrag: (Float) -> Unit, onDrop: () -> Unit,
    onMute: () -> Unit, onSettings: () -> Unit, onRotate: () -> Unit, onPip: (() -> Unit)?,
) {
    val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>(); val spring = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(skip != 0, Modifier.align(if (skip < 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 28.dp), enter = fadeIn(fade) + scaleIn(spring, .7f), exit = fadeOut(fade) + scaleOut(spring, .9f)) {
            Column(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = .55f)).size(96.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Ic(if (skip < 0) R.drawable.ic_replay_10 else R.drawable.ic_forward_10, null, Modifier.size(32.dp), Color.White)
                Text((if (skip > 0) "+" else "−") + abs(skip), color = Color.White, style = MaterialTheme.typography.titleMediumEmphasized)
            }
        }
        AnimatedVisibility(fast, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 72.dp), enter = fadeIn(fade) + scaleIn(spring, .8f), exit = fadeOut(fade)) {
            Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = .6f)).padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Text("2×", color = Color.White, style = MaterialTheme.typography.titleMediumEmphasized); Ic(R.drawable.ic_speed, null, Modifier.size(20.dp), Color.White) }
        }
        if (s.failed) Column(Modifier.align(Alignment.Center), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            Text(t(R.string.video_failed), color = Color.White, style = MaterialTheme.typography.titleMediumEmphasized)
            Button(onToggle, ButtonDefaults.shapes(), colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black)) { Text(t(R.string.retry_2)) }
        } else {
            if (s.waiting && !ui) CircularWavyProgressIndicator(Modifier.align(Alignment.Center).size(56.dp), color = Color.White)
            AnimatedVisibility(ui && drag == null && skip == 0, Modifier.align(Alignment.Center), enter = fadeIn(fade) + scaleIn(spring, .85f), exit = fadeOut(fade) + scaleOut(spring, .9f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    val side = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Color.Black.copy(alpha = .5f), contentColor = Color.White)
                    FilledTonalIconButton({ onJump(-1) }, IconButtonDefaults.shapes(), Modifier.size(56.dp), colors = side) { Ic(R.drawable.ic_replay_10, t(R.string.back_10), Modifier.size(28.dp)) }
                    Box(contentAlignment = Alignment.Center) {
                        FilledIconButton(onToggle, IconButtonDefaults.shapes(), Modifier.size(80.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = accent, contentColor = Color.Black)) {
                            Ic(if (s.ended) R.drawable.ic_refresh else if (s.playing) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill, t(if (s.playing) R.string.pause else R.string.play), Modifier.size(40.dp))
                        }
                        if (s.waiting) CircularWavyProgressIndicator(Modifier.size(108.dp), color = Color.White, trackColor = Color.Transparent)
                    }
                    FilledTonalIconButton({ onJump(1) }, IconButtonDefaults.shapes(), Modifier.size(56.dp), colors = side) { Ic(R.drawable.ic_forward_10, t(R.string.forward_10), Modifier.size(28.dp)) }
                }
            }
        }
        SlideBar(ui || drag != null, top = false, Modifier.align(Alignment.BottomCenter)) {
            Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .75f)))).windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility).displayCutoutPadding().padding(start = 16.dp, end = 16.dp, top = 40.dp, bottom = 8.dp)) {
                if (drag != null) Text(Fmt.duration((s.dur * drag / 1000).toInt()), Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp), color = Color.White, style = MaterialTheme.typography.displaySmallEmphasized)
                else if (caption.isNotEmpty()) {
                    var all by remember(caption) { mutableStateOf(false) }
                    Text(caption, Modifier.pointerInput(Unit) { detectTapGestures { all = !all } }.padding(bottom = 8.dp), color = Color.White, style = MaterialTheme.typography.bodyMedium, maxLines = if (all) 10 else 2, overflow = TextOverflow.Ellipsis)
                }
                SeekBar(s, drag, onDrag, onDrop)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val at = drag?.let { (s.dur * it).toLong() } ?: s.pos
                    Text("${Fmt.duration((at / 1000).toInt())} / ${Fmt.duration((s.dur / 1000).toInt())}", Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    IcButton(if (s.muted) R.drawable.ic_volume_off else R.drawable.ic_volume_up, t(R.string.sound), tint = Color.White, onClick = onMute)
                    if (onPip != null) IcButton(R.drawable.ic_picture_in_picture_alt, t(R.string.small_window), tint = Color.White, onClick = onPip)
                    IcButton(R.drawable.ic_screen_rotation, t(R.string.rotate), tint = Color.White, onClick = onRotate)
                    IcButton(R.drawable.ic_tune, t(if (hasQuality) R.string.speed_and_quality else R.string.playback_speed), tint = if (s.speed != 1f) accent else Color.White, onClick = onSettings)
                }
            }
        }
    }
}

/** Surgich: ko'rilgan, yuklangan va qolgan qismlar. */
@Composable
private fun SeekBar(s: VideoUi, drag: Float?, onDrag: (Float) -> Unit, onDrop: () -> Unit) {
    val c = accent
    val v = (drag ?: if (s.dur > 0) s.pos.toFloat() / s.dur else 0f).coerceIn(0f, 1f)
    val ready = if (s.dur > 0) (s.buffered.toFloat() / s.dur).coerceIn(0f, 1f) else 0f
    val label = t(R.string.video_position)
    val state = remember { SliderState(v) }
    state.value = v
    Slider(
        state, onDrag, Modifier.fillMaxWidth().height(40.dp).semantics { contentDescription = label }, enabled = s.dur > 0, onValueChangeFinished = onDrop,
        thumb = { Box(Modifier.size(width = if (drag != null) 6.dp else 4.dp, height = 28.dp).clip(CircleShape).background(c)) },
        track = {
            Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                val r = size.height / 2; val gap = 8.dp.toPx(); val x = size.width * v; val y = size.height / 2
                fun line(color: Color, a: Float, b: Float) { if (b - r > a + r) drawLine(color, Offset(a + r, y), Offset(b - r, y), size.height, StrokeCap.Round) }
                line(Color.White.copy(alpha = .28f), x + gap, size.width)
                line(Color.White.copy(alpha = .45f), x + gap, size.width * ready)
                line(c, 0f, x - gap)
            }
        },
    )
}

@Composable
private fun VideoSettings(s: VideoUi, qualities: List<Quality>, quality: Int, close: () -> Unit, onSpeed: (Float) -> Unit, onLoop: () -> Unit, onQuality: (Int) -> Unit) {
    ModalBottomSheet(close) {
        Column(Modifier.padding(bottom = 20.dp)) {
            SectionTitle(t(R.string.playback_speed))
            ScrollTabs(SPEEDS.map { it.toString().removeSuffix(".0") + "×" }, SPEEDS.indexOf(s.speed)) { onSpeed(SPEEDS[it]) }
            if (qualities.isNotEmpty()) {
                SectionTitle(t(R.string.video_quality))
                ScrollTabs(listOf(t(R.string.original_quality)) + qualities.map { it.label }, quality, onQuality)
            }
            SegmentedGroup(listOf(Row3(t(R.string.repeat), icon = R.drawable.ic_repeat, checked = s.loop, onClick = onLoop)), Modifier.padding(top = 16.dp))
        }
    }
}
