package uz.messa.app.ui.attach

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.ui.common.Ic
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Web Mercator: dunyo 0..1 oralig'ida. Xarita rasmida 1 mantiqiy piksel = 1dp, dunyo eni 256 * 2^zoom. */
object Mercator {
    fun x(lon: Double) = (lon + 180) / 360
    fun y(lat: Double): Double { val s = sin(lat.coerceIn(-85.0, 85.0) * PI / 180); return .5 - ln((1 + s) / (1 - s)) / (4 * PI) }
    fun lon(x: Double) = x * 360 - 180
    fun lat(y: Double) = 90 - 360 * atan(exp((y - .5) * 2 * PI)) / PI
    fun world(zoom: Float) = 256.0 * 2.0.pow(zoom.toDouble())
}

/** Xarita ko'rinishi: markaz (0..1) va masshtab. */
class MapState(lat: Double, lon: Double, zoom: Float = 16f) {
    var x by mutableDoubleStateOf(Mercator.x(lon)); private set
    var y by mutableDoubleStateOf(Mercator.y(lat)); private set
    var zoom by mutableFloatStateOf(zoom); private set
    /** Foydalanuvchi xaritani surgan: endi "hozirgi joy" emas, tanlangan joy yuboriladi. */
    var moved by mutableStateOf(false)
    val lat get() = Mercator.lat(y)
    val lon get() = Mercator.lon(x)
    fun go(lat: Double, lon: Double) { x = Mercator.x(lon); y = Mercator.y(lat); moved = false }
    fun drag(dx: Float, dy: Float, k: Float) {
        val w = Mercator.world(zoom)
        x = (x - dx / w).coerceIn(0.0, 1.0); y = (y - dy / w).coerceIn(.01, .99)
        zoom = (zoom + ln(k) / ln(2f)).coerceIn(13f, 19f); moved = true
    }
}

private class MapTile(val x: Double, val y: Double, val zoom: Int, val w: Int, val h: Int, val image: ImageBitmap)

// Telegram xarita rasmi faqat yorug': tungi mavzuda yorug'lik teskari qilinadi, ranglar saqlanadi
private val NIGHT = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
    .52f, -1.29f, -.13f, 0f, 245f, -.38f, -.39f, -.13f, 0f, 245f, -.38f, -1.29f, .77f, 0f, 245f, 0f, 0f, 0f, 1f, 0f,
)))

@Composable
private fun mapFilter() = if (MaterialTheme.colorScheme.surface.luminance() < .3f) NIGHT else null

private suspend fun fetch(context: Context, lat: Double, lon: Double, zoom: Int, w: Int, h: Int, chatId: Long): ImageBitmap? {
    val td = context.messa.td
    val f = td.tryOrNull(TdApi.GetMapThumbnailFile(TdApi.Location(lat, lon, 0.0), zoom, w, h, 2, chatId)) ?: return null
    val path = if (f.local.isDownloadingCompleted) f.local.path else td.tryOrNull(TdApi.DownloadFile(f.id, 24, 0, 0, true))?.local?.path
    return withContext(Dispatchers.IO) { path?.takeIf { it.isNotEmpty() }?.let { BitmapFactory.decodeFile(it) }?.asImageBitmap() }
}

/** Xaritani Telegram serveri chizadi (boshqa xizmatga so'rov ketmaydi). Surish va ikki barmoq bilan kattalashtirish. */
@Composable
fun MapView(state: MapState, chatId: Long, modifier: Modifier = Modifier, interactive: Boolean = true) {
    val context = LocalContext.current
    var tile by remember { mutableStateOf<MapTile?>(null) }
    BoxWithConstraints(
        modifier.clipToBounds().background(MaterialTheme.colorScheme.surfaceContainerHighest).then(
            if (interactive) Modifier.pointerInput(state) { detectTransformGestures { _, pan, k, _ -> state.drag(pan.x / density, pan.y / density, k) } } else Modifier,
        ), Alignment.Center,
    ) {
        val margin = if (interactive) 160 else 0
        val w = (maxWidth.value.roundToInt() + margin).coerceIn(16, 1024); val h = (maxHeight.value.roundToInt() + margin).coerceIn(16, 1024)
        LaunchedEffect(state.x, state.y, state.zoom, w, h) {
            val z = state.zoom.roundToInt(); val x = state.x; val y = state.y
            if (tile != null) delay(180)
            fetch(context, Mercator.lat(y), Mercator.lon(x), z, w, h, chatId)?.let { tile = MapTile(x, y, z, w, h, it) }
        }
        tile?.let { p ->
            Image(
                p.image, null, contentScale = ContentScale.FillBounds, colorFilter = mapFilter(),
                modifier = Modifier.requiredSize(p.w.dp, p.h.dp).graphicsLayer {
                    val world = Mercator.world(state.zoom) * density
                    translationX = ((p.x - state.x) * world).toFloat(); translationY = ((p.y - state.y) * world).toFloat()
                    val k = 2f.pow(state.zoom - p.zoom); scaleX = k; scaleY = k
                },
            )
        }
        MapPin(Modifier.offset(y = (-20).dp))
    }
}

@Composable
private fun MapPin(modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    Box(modifier.size(40.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(c.primary), Alignment.Center) { Ic(R.drawable.ic_location_on, null, Modifier.size(24.dp), c.onPrimary) }
}

/** Xabardagi qo'zg'almas xarita. */
@Composable
fun MapPreview(lat: Double, lon: Double, chatId: Long, modifier: Modifier = Modifier) {
    val s = remember(lat, lon) { MapState(lat, lon, 15f) }
    MapView(s, chatId, modifier, interactive = false)
}

/** Hozirgi joylashuv: avval yaqinda aniqlangani, bo'lmasa yangi so'rov (15 soniyagacha). */
@SuppressLint("MissingPermission")
suspend fun currentLocation(context: Context): Location? {
    val lm = context.getSystemService(LocationManager::class.java) ?: return null
    val on = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
    on.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.filter { System.currentTimeMillis() - it.time < 120_000 }.minByOrNull { it.accuracy }?.let { return it }
    for (p in on) {
        val l = withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine<Location?> { k ->
                val stop = CancellationSignal(); k.invokeOnCancellation { stop.cancel() }
                runCatching { LocationManagerCompat.getCurrentLocation(lm, p, stop, ContextCompat.getMainExecutor(context)) { if (k.isActive) k.resume(it) } }.onFailure { if (k.isActive) k.resume(null) }
            }
        }
        if (l != null) return l
    }
    return null
}
