package uz.messa.app.ui.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.td.TdException
import uz.messa.app.ui.attach.rememberCamera
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.ModalBottomSheet
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.common.toast
import java.io.File

/**
 * Qirqish holati. [zoom] 1 - rasmning qisqa tomoni ramkaga teng; [pan] - markazdan siljish, ramka tomoniga nisbatan
 * (ekran va tayyor rasm uchun bir xil); [turn] - 90 gradusli burilishlar.
 */
data class Crop(val w: Int, val h: Int, val zoom: Float = 1f, val pan: Offset = Offset.Zero, val turn: Int = 0, val flip: Boolean = false) {
    private val rw get() = if (turn % 2 == 0) w else h
    private val rh get() = if (turn % 2 == 0) h else w
    private val short get() = minOf(w, h).toFloat()

    /** Ramka hech qachon bo'sh qolmaydi. */
    fun fit(): Crop {
        val z = zoom.coerceIn(1f, MAX)
        val mx = (rw / short * z - 1f) / 2; val my = (rh / short * z - 1f) / 2
        return copy(zoom = z, pan = Offset(pan.x.coerceIn(-mx, mx), pan.y.coerceIn(-my, my)))
    }

    /** [at] - barmoqlar markazi (ramka markazidan, ramka tomoniga nisbatan): shu nuqta joyida qoladi. */
    fun moved(by: Offset, k: Float, at: Offset): Crop {
        val z = (zoom * k).coerceIn(1f, MAX); val r = z / zoom
        return copy(zoom = z, pan = (pan - at) * r + at + by).fit()
    }
    fun turned() = copy(turn = (turn + 1) % 4, pan = Offset(-pan.y, pan.x)).fit()
    fun flipped() = copy(flip = !flip, turn = (4 - turn) % 4, pan = Offset(-pan.x, pan.y)).fit()

    /** Rasm nuqtalarini tomoni [side] bo'lgan, markazi ([cx], [cy]) dagi ramkaga o'tkazadi. */
    fun matrix(side: Float, cx: Float, cy: Float) = Matrix().apply {
        postTranslate(-w / 2f, -h / 2f)
        // Avval ko'zgu, keyin burilish: shunda burilish yo'nalishi ko'zguda ham o'zgarmaydi
        if (flip) postScale(-1f, 1f)
        postRotate(90f * turn)
        val s = side / short * zoom
        postScale(s, s)
        postTranslate(cx + pan.x * side, cy + pan.y * side)
    }

    /** Tayyor rasm tomoni: asl sifatdan oshirilmaydi, juda kichigi Telegram talab qiladigan o'lchamga keltiriladi. */
    fun side() = (short / zoom).toInt().coerceIn(640, 1280)

    companion object { const val MAX = 6f }
}

private const val DECODE = 2560

/** Rasmni kamera burilishini hisobga olib ochadi. */
private suspend fun decode(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        if (Build.VERSION.SDK_INT >= 28) android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
            d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            val k = maxOf(info.size.width, info.size.height).toFloat() / DECODE
            if (k > 1f) d.setTargetSize((info.size.width / k).toInt().coerceAtLeast(1), (info.size.height / k).toInt().coerceAtLeast(1))
        } else {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, o) }
            val n = BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit((maxOf(o.outWidth, o.outHeight) / DECODE).coerceAtLeast(1)) }
            val b = context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, n) }!!
            val deg = context.contentResolver.openInputStream(uri)!!.use { s ->
                when (android.media.ExifInterface(s).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 0)) { 3 -> 180f; 6 -> 90f; 8 -> 270f; else -> 0f }
            }
            if (deg == 0f) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(deg) }, true)
        }
    }.getOrNull()
}

internal suspend fun render(context: Context, b: Bitmap, c: Crop): File = withContext(Dispatchers.Default) {
    val n = c.side()
    val out = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(out).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(b, c.matrix(n.toFloat(), n / 2f, n / 2f), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG)) }
    File(context.cacheDir, "up/photo_${System.currentTimeMillis()}.jpg").apply { parentFile?.mkdirs(); outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 92, it) } }
}

/**
 * Profil, guruh yoki kanal rasmini qo'yish: kamera yoki galereya, keyin qirqish oynasi. [send] tugaguncha oyna turadi,
 * xato bo'lsa qirqish saqlanib qoladi. Natija - boshlovchi funksiya.
 */
@Composable
fun rememberPhotoSetter(remove: (() -> Unit)? = null, send: suspend (File) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    fun open(u: Uri) { scope.launch { photo = decode(context, u) ?: run { context.toast(t(R.string.couldnt_open_photo)); null } } }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u: Uri? -> if (u != null) open(u) }
    val camera = rememberCamera { open(Uri.fromFile(it)) }
    if (menu) ModalBottomSheet({ menu = false }) {
        SegmentedGroup(buildList {
            add(Row3(t(R.string.from_gallery), icon = R.drawable.ic_image) { menu = false; gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
            add(Row3(t(R.string.take_photo), icon = R.drawable.ic_photo_camera) { menu = false; camera() })
            if (remove != null) add(Row3(t(R.string.delete_current_photo), icon = R.drawable.ic_delete, danger = true) { menu = false; remove() })
        }, Modifier.padding(bottom = 16.dp))
    }
    photo?.let { b -> Dialog({ photo = null }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false)) { CropPane(b, { photo = null }, send) } }
    return { menu = true }
}

@Composable
internal fun CropPane(b: Bitmap, close: () -> Unit, send: suspend (File) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var crop by remember(b) { mutableStateOf(Crop(b.width, b.height)) }
    var touch by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val locked by rememberUpdatedState(busy)
    val paint = remember { android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(b) {
                detectTapGestures(onDoubleTap = { p ->
                    if (!locked) { val s = side(size.width.toFloat(), size.height.toFloat()); val at = Offset((p.x - size.width / 2f) / s, (p.y - size.height / 2f) / s); crop = if (crop.zoom > 1.2f) crop.moved(Offset.Zero, 1f / crop.zoom, at) else crop.moved(Offset.Zero, 2.5f, at) }
                })
            }.pointerInput(b) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    touch = true
                    val s = side(size.width.toFloat(), size.height.toFloat()); val mid = Offset(size.width / 2f, size.height / 2f)
                    do {
                        val e = awaitPointerEvent()
                        val at = e.calculateCentroid(useCurrent = false)
                        if (!locked && at != Offset.Unspecified) crop = crop.moved(e.calculatePan() / s, e.calculateZoom(), (at - mid) / s)
                        e.changes.forEach { if (it.positionChanged()) it.consume() }
                    } while (e.changes.any { it.pressed })
                    touch = false
                }
            },
        ) {
            val s = side(size.width, size.height)
            drawIntoCanvas { it.nativeCanvas.drawBitmap(b, crop.matrix(s, size.width / 2, size.height / 2), paint) }
            val r = Rect(Offset(size.width / 2 - s / 2, size.height / 2 - s / 2), Size(s, s))
            drawPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addOval(r) }, Color.Black.copy(alpha = if (touch) .5f else .72f))
            drawOval(Color.White.copy(alpha = .9f), r.topLeft, r.size, style = Stroke(2.dp.toPx()))
            // Surilayotganda tekislash chiziqlari
            if (touch) for (k in 1..2) {
                val d = s * k / 3; val line = Color.White.copy(alpha = .35f)
                drawLine(line, Offset(r.left + d, r.top), Offset(r.left + d, r.bottom), 1.dp.toPx()); drawLine(line, Offset(r.left, r.top + d), Offset(r.right, r.top + d), 1.dp.toPx())
            }
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IcButton(R.drawable.ic_close, t(R.string.cancel), tint = Color.White, onClick = close)
            Text(t(R.string.crop_photo), Modifier.weight(1f).padding(start = 8.dp), color = Color.White, style = MaterialTheme.typography.titleLargeEmphasized)
            IcButton(R.drawable.ic_swap_horiz, t(R.string.mirror), tint = Color.White) { if (!busy) crop = crop.flipped() }
            IcButton(R.drawable.ic_redo, t(R.string.rotate), tint = Color.White) { if (!busy) crop = crop.turned() }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            Text(t(R.string.crop_hint), color = Color.White.copy(alpha = .75f), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            val h = ButtonDefaults.MediumContainerHeight
            Button({
                if (!busy) {
                    busy = true
                    scope.launch {
                        try { send(render(context, b, crop)); close() } catch (e: TdException) { context.toast(e.message.orEmpty()) }
                        busy = false
                    }
                }
            }, ButtonDefaults.shapesFor(h), Modifier.fillMaxWidth().height(h)) { if (busy) LoadingIndicator(color = MaterialTheme.colorScheme.onPrimary) else Text(t(R.string.set_photo), style = ButtonDefaults.textStyleFor(h)) }
        }
    }
}

private fun side(w: Float, h: Float) = minOf(w * .92f, h * .6f)
