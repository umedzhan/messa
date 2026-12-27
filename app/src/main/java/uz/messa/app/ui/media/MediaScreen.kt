@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package uz.messa.app.ui.media

import uz.messa.app.ui.common.edgeSwipe
import uz.messa.app.i18n.t
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.media3.common.Player
import androidx.media3.ui.compose.ContentFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.caption
import uz.messa.app.td.senderName
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.common.BackButton
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.LoadingBox
import uz.messa.app.ui.common.TdImage
import uz.messa.app.ui.common.path
import uz.messa.app.ui.common.progress
import uz.messa.app.ui.common.rememberTdFile
import uz.messa.app.ui.common.toast
import java.io.File

private fun mediaFile(c: TdApi.MessageContent): TdApi.File? = when (c) {
    is TdApi.MessagePhoto -> c.photo.sizes.lastOrNull()?.photo
    is TdApi.MessageVideo -> c.video.video
    is TdApi.MessageAnimation -> c.animation.animation
    is TdApi.MessageVideoNote -> c.videoNote.video
    else -> null
}

@Composable
fun MediaScreen(chatId: Long, messageId: Long) {
    val td = LocalContext.current.messa.td
    val list by produceState<List<TdApi.Message>?>(null, messageId) {
        val one = td.tryOrNull(TdApi.GetMessage(chatId, messageId)) ?: run { value = emptyList(); return@produceState }
        val album = one.content is TdApi.MessagePhoto || one.content is TdApi.MessageVideo
        val around = if (album) td.tryOrNull(TdApi.SearchChatMessages(chatId, one.topicId, "", null, messageId, -15, 31, TdApi.SearchMessagesFilterPhotoAndVideo()))?.messages?.toList().orEmpty() else emptyList()
        value = (if (around.any { it.id == messageId }) around else listOf(one)).sortedBy { it.id }
    }
    val l = list
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            when { l == null -> LoadingBox(); l.isEmpty() -> LaunchedEffect(Unit) {}; else -> Pager(l, l.indexOfFirst { it.id == messageId }.coerceAtLeast(0)) }
        }
    }
}

@Composable
private fun Pager(l: List<TdApi.Message>, start: Int) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    val state = rememberPagerState(start) { l.size }
    var ui by remember { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    val m = l[state.currentPage]
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(state, Modifier.fillMaxSize().edgeSwipe(state), userScrollEnabled = !zoomed, key = { l[it].id }) { i ->
            val c = l[i].content
            if (c is TdApi.MessagePhoto) ZoomImage(c.photo.sizes.lastOrNull()?.photo, c.photo.minithumbnail, { zoomed = it }) { ui = !ui } else VideoPage(l[i], i == state.currentPage, ui) { ui = !ui }
        }
        AnimatedVisibility(ui, Modifier.align(Alignment.TopCenter)) {
            Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = .5f)).statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                BackButton { nav.back() }
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text(app.store.senderName(m.senderId), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1)
                    Text("${Fmt.full(m.date)}${if (l.size > 1) " · ${state.currentPage + 1}/${l.size}" else ""}", style = MaterialTheme.typography.labelMedium)
                }
                if (m.canBeSaved) {
                    IcButton(R.drawable.ic_share, t(R.string.share)) { mediaFile(m.content)?.let { f -> app.store.file(f).value.path }?.let { share(context, it) } ?: context.toast(t(R.string.not_downloaded_yet)) }
                    IcButton(R.drawable.ic_file_save, t(R.string.save)) { scope.launch { val p = mediaFile(m.content)?.let { app.store.file(it).value.path }; context.toast(if (p != null && save(context, p, m.content !is TdApi.MessagePhoto)) t(R.string.saved_to_gallery) else t(R.string.couldn_t_save)) } }
                }
            }
        }
        val cap = m.content.caption()?.text.orEmpty()
        AnimatedVisibility(ui && cap.isNotEmpty() && m.content is TdApi.MessagePhoto, Modifier.align(Alignment.BottomCenter)) { Text(cap, Modifier.fillMaxWidth().background(Color.Black.copy(alpha = .5f)).navigationBarsPadding().padding(16.dp), maxLines = 6, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
internal fun ZoomImage(file: TdApi.File?, mini: TdApi.Minithumbnail?, zoomed: (Boolean) -> Unit, tap: () -> Unit) {
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val f = rememberTdFile(file, priority = 32) ?: return
    Box(
        Modifier.fillMaxSize()
            .pointerInput(Unit) { detectTapGestures(onTap = { tap() }, onDoubleTap = { scope.launch { if (scale.value > 1.1f) { pan = Offset.Zero; zoomed(false); scale.animateTo(1f, spec) } else { zoomed(true); scale.animateTo(2.6f, spec) } } }) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val e = awaitPointerEvent()
                        if (e.changes.size > 1 || scale.value > 1.05f) {
                            val z = (scale.value * e.calculateZoom()).coerceIn(1f, 6f)
                            scope.launch { scale.snapTo(z) }
                            val lim = Offset(this.size.width * (z - 1) / 2, this.size.height * (z - 1) / 2)
                            val p = pan + e.calculatePan()
                            pan = Offset(p.x.coerceIn(-lim.x, lim.x), p.y.coerceIn(-lim.y, lim.y))
                            zoomed(z > 1.05f)
                            e.changes.forEach { it.consume() }
                        }
                    } while (e.changes.any { it.pressed })
                }
            }, Alignment.Center,
    ) {
        TdImage(file, mini, Modifier.fillMaxSize().graphicsLayer { scaleX = scale.value; scaleY = scale.value; translationX = pan.x; translationY = pan.y }, ContentScale.Fit, priority = 32)
        if (f.path == null) CircularWavyProgressIndicator({ f.progress }, Modifier.size(56.dp), color = Color.White)
    }
}

@Composable
private fun VideoPage(m: TdApi.Message, current: Boolean, ui: Boolean, tap: () -> Unit) {
    val file = mediaFile(m.content) ?: return
    val streaming = (m.content as? TdApi.MessageVideo)?.video?.supportsStreaming == true
    val f = rememberTdFile(file, download = current && !streaming, priority = 32)
    // Yuklash o'rtada tugasa ham pleyer qayta yaratilmasligi uchun manba bir marta tanlanadi
    val path = if (streaming) remember(file.id) { f?.path ?: tdUri(file.id).toString() } else f?.path
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { tap() } }, Alignment.Center) {
        if (path == null) {
            val (t, mini) = when (val c = m.content) { is TdApi.MessageVideo -> c.video.thumbnail to c.video.minithumbnail; is TdApi.MessageVideoNote -> c.videoNote.thumbnail to c.videoNote.minithumbnail; else -> null to null }
            TdImage(t?.file, mini, Modifier.fillMaxSize(), ContentScale.Fit)
            CircularWavyProgressIndicator({ f?.progress ?: 0f }, Modifier.size(64.dp), color = Color.White)
        } else if (current) {
            val p = rememberVideoPlayer(path, loop = m.content !is TdApi.MessageVideo, muted = false)
            ContentFrame(p, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            AnimatedVisibility(ui, Modifier.align(Alignment.BottomCenter)) { VideoControls(p) }
        }
    }
}

/** Xabarga bog'lanmagan fayl (rich bloklar). */
@Composable
fun FileViewScreen(fileId: Int, video: Boolean) {
    val td = LocalContext.current.messa.td
    val nav = LocalNav.current
    val file by produceState<TdApi.File?>(null, fileId) { value = td.tryOrNull(TdApi.GetFile(fileId)) }
    var ui by remember { mutableStateOf(true) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            val f = file
            if (f == null) LoadingBox()
            else if (!video) ZoomImage(f, null, {}) { ui = !ui }
            else Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { ui = !ui } }, Alignment.Center) {
                val p = rememberVideoPlayer(tdUri(fileId).toString(), loop = false, muted = false)
                ContentFrame(p, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                AnimatedVisibility(ui, Modifier.align(Alignment.BottomCenter)) { VideoControls(p) }
            }
            AnimatedVisibility(ui) { Box(Modifier.statusBarsPadding().padding(4.dp)) { BackButton { nav.back() } } }
        }
    }
}

@Composable
fun VideoControls(p: Player) {
    var playing by remember { mutableStateOf(p.isPlaying) }
    var pos by remember { mutableFloatStateOf(0f) }
    var drag by remember { mutableStateOf(false) }
    LaunchedEffect(p) { while (true) { playing = p.isPlaying; if (!drag) pos = if (p.duration > 0) p.currentPosition.toFloat() / p.duration else 0f; delay(100) } }
    Column(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = .5f)).navigationBarsPadding().padding(16.dp)) {
        Slider(pos.coerceIn(0f, 1f), { drag = true; pos = it }, onValueChangeFinished = { p.seekTo((p.duration.coerceAtLeast(0) * pos).toLong()); drag = false })
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(Fmt.duration((p.currentPosition / 1000).toInt()))
            FilledIconButton({ if (p.isPlaying) p.pause() else { if (p.playbackState == Player.STATE_ENDED) p.seekTo(0); p.play() } }, IconButtonDefaults.shapes(), Modifier.size(64.dp)) { Ic(if (playing) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill, t(R.string.play), Modifier.size(32.dp)) }
            Text(Fmt.duration((p.duration.coerceAtLeast(0) / 1000).toInt()))
        }
    }
}

fun share(context: Context, path: String) = runCatching {
    val f = File(path)
    val uri = FileProvider.getUriForFile(context, "uz.messa.app.files", f)
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(if (f.extension.lowercase() in listOf("jpg", "jpeg", "png", "webp")) "image/*" else "video/*").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
}

suspend fun save(context: Context, path: String, video: Boolean): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val f = File(path)
        val v = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "messa_${System.currentTimeMillis()}.${f.extension.ifEmpty { if (video) "mp4" else "jpg" }}")
            put(MediaStore.MediaColumns.MIME_TYPE, if (video) "video/mp4" else "image/jpeg")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.MediaColumns.RELATIVE_PATH, "${if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES}/Messa")
        }
        val uri = context.contentResolver.insert(if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
        context.contentResolver.openOutputStream(uri)!!.use { o -> f.inputStream().use { it.copyTo(o) } }
    }.isSuccess
}
