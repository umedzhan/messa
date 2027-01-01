@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package uz.messa.app.ui.media

import android.graphics.PorterDuff
import android.util.Log
import android.graphics.PorterDuffColorFilter
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.rememberLottieDynamicProperties
import com.airbnb.lottie.compose.rememberLottieDynamicProperty
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import uz.messa.app.messa
import uz.messa.app.ui.common.TdImage
import uz.messa.app.ui.emoji.WebmPlayer
import uz.messa.app.ui.common.path
import uz.messa.app.ui.common.rememberTdFile
import java.io.File
import java.util.zip.GZIPInputStream

internal fun videoItem(path: String): MediaItem = MediaItem.fromUri(if (path.startsWith("td:") || path.startsWith("content:")) android.net.Uri.parse(path) else android.net.Uri.fromFile(File(path)))

@Composable
fun rememberVideoPlayer(path: String, loop: Boolean, muted: Boolean, autoplay: Boolean = true, resume: Long = 0): ExoPlayer {
    val context = LocalContext.current
    val player = remember(path) {
        ExoPlayer.Builder(context, mediaSources(context)).build().apply {
            setMediaItem(videoItem(path), resume)
            repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            volume = if (muted) 0f else 1f
            playWhenReady = autoplay
            prepare()
        }
    }
    if (!muted) androidx.compose.runtime.LaunchedEffect(player) { context.messa.audio.pause() }
    DisposableEffect(player) { onDispose { player.release() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.pause() }
    return player
}

/** GIF, video xabar va webm stikerlar uchun ovozsiz takrorlanuvchi video. */
@Composable
fun LoopVideo(path: String, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Crop) {
    val p = rememberVideoPlayer(path, loop = true, muted = true)
    LifecycleEventEffect(Lifecycle.Event.ON_START) { p.play() }
    ContentFrame(p, modifier, SURFACE_TYPE_TEXTURE_VIEW, scale, shutter = {})
}

/** Jonli versiya tayyor bo'lguncha oddiy emoji. */
@Composable
fun EmojiFallback(e: String, modifier: Modifier) = androidx.compose.foundation.layout.BoxWithConstraints(modifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
    val sp = with(androidx.compose.ui.platform.LocalDensity.current) { (maxHeight * .8f).toSp() }
    androidx.compose.material3.Text(e, fontSize = sp, lineHeight = sp)
}

@Composable
fun StickerView(s: TdApi.Sticker, modifier: Modifier = Modifier, animate: Boolean = true, tint: Color? = null, px: Int = 256) {
    val filter = tint?.let { ColorFilter.tint(it) }
    when (s.format) {
        is TdApi.StickerFormatTgs -> {
            val f = rememberTdFile(s.sticker)
            val path = f?.path
            val json by produceState<String?>(null, path) {
                value = path?.let { p -> withContext(Dispatchers.IO) { runCatching { GZIPInputStream(File(p).inputStream()).bufferedReader().use { it.readText() }.let(::safeLottie) }.getOrNull() } }
            }
            val j = json
            if (j != null) {
                val comp by rememberLottieComposition(LottieCompositionSpec.JsonString(j), cacheKey = path)
                val dyn = if (tint == null) null else rememberLottieDynamicProperties(rememberLottieDynamicProperty(LottieProperty.COLOR_FILTER, PorterDuffColorFilter(tint.toArgb(), PorterDuff.Mode.SRC_ATOP), "**"))
                LottieAnimation(comp, modifier, isPlaying = animate, iterations = LottieConstants.IterateForever, dynamicProperties = dyn)
            } else if (s.thumbnail != null) TdImage(s.thumbnail?.file, null, modifier, ContentScale.Fit, filter = filter) else EmojiFallback(s.emoji, modifier)
        }
        // ExoPlayer VP9 alfa-kanalini ko'rsatmaydi (qora fon) - o'z dekoderimiz
        is TdApi.StickerFormatWebm -> {
            val path = rememberTdFile(s.sticker, download = animate)?.path
            val frame by produceState<ImageBitmap?>(null, path, animate) { if (path != null && animate) { Log.i("CEmoji", "webm boshlandi ${px}px"); WebmPlayer.play(path, px).collect { value = it } } }
            val f = frame
            if (f != null) Image(f, s.emoji, modifier, contentScale = ContentScale.Fit, colorFilter = filter) else if (s.thumbnail != null) TdImage(s.thumbnail?.file, null, modifier, ContentScale.Fit, filter = filter) else EmojiFallback(s.emoji, modifier)
        }
        else -> TdImage(s.sticker, null, modifier, ContentScale.Fit, filter = filter)
    }
}
