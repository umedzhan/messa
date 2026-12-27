package uz.messa.app.ui.stories

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.exifinterface.media.ExifInterface
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.ui.common.Ic
import java.io.File
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Barcha koordinatalar 0..1 oralig'ida (1080x1920 kadrga nisbatan), shuning uchun ekran o'lchamiga bog'liq emas. */
class StrokeItem(val points: List<Offset>, val color: Color, val width: Float)
class Overlay(text: String, color: Color, val emoji: Boolean, filled: Boolean) {
    var text by mutableStateOf(text); var color by mutableStateOf(color); var filled by mutableStateOf(filled)
    var x by mutableFloatStateOf(.5f); var y by mutableFloatStateOf(.45f); var scale by mutableFloatStateOf(1f); var rot by mutableFloatStateOf(0f)
}

val PALETTE = listOf(Color.White, Color.Black, Color(0xFFFF3B30), Color(0xFFFF9500), Color(0xFFFFCC00), Color(0xFF34C759), Color(0xFF00C7BE), Color(0xFF007AFF), Color(0xFFAF52DE), Color(0xFFFF2D55))
val EMOJIS = "😀😂🥰😍😎🤩🥳😭😡👍👏🙏💪🔥✨⭐❤️💔💯🎉🎂🎁🌹🌸☀️🌙⚡❄️🍕☕🎵📍✅❌".let { s -> buildList { var i = 0; while (i < s.length) { val n = Character.charCount(s.codePointAt(i)); var j = i + n; while (j < s.length && s.codePointAt(j) in listOf(0xFE0F, 0x200D)) j += Character.charCount(s.codePointAt(j)); add(s.substring(i, j)); i = j } } }

const val STORY_W = 1080
const val STORY_H = 1920

/** Rasmni to'g'ri burilishda va kadrga yetarli o'lchamda o'qiydi. */
fun loadUpright(src: File): Bitmap? = runCatching {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(src.path, o)
    var sample = 1
    while (minOf(o.outWidth, o.outHeight) / (sample * 2) >= STORY_W || maxOf(o.outWidth, o.outHeight) / sample > 4096) sample *= 2
    val bmp = BitmapFactory.decodeFile(src.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val deg = runCatching { ExifInterface(src.path).rotationDegrees }.getOrDefault(0)
    if (deg == 0) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg.toFloat()) }, true)
}.getOrNull()

/** Hikoya kadri: rasm (suriladi, kattalashadi, aylanadi), chizmalar, matn va emoji. */
class StoryCanvas(val photo: Bitmap) {
    val strokes = mutableStateListOf<StrokeItem>()
    val overlays = mutableStateListOf<Overlay>()
    private val history = mutableStateListOf<Any>()
    var x by mutableFloatStateOf(.5f); var y by mutableFloatStateOf(.5f); var scale by mutableFloatStateOf(1f); var rot by mutableFloatStateOf(0f)
    /** Kadrni to'ldiradigan va to'liq sig'adigan masshtablar (1080x1920 pikselda). */
    val fill = maxOf(STORY_W.toFloat() / photo.width, STORY_H.toFloat() / photo.height)
    val fit = minOf(STORY_W.toFloat() / photo.width, STORY_H.toFloat() / photo.height)
    /** Bo'sh joylar foni rasmning yuqori va pastki chetlari rangidan olinadi. */
    val top: Int; val bottom: Int

    init {
        val s = Bitmap.createScaledBitmap(photo, 8, 8, true)
        fun edge(row: Int): Int {
            val p = IntArray(8)
            s.getPixels(p, 0, 8, 0, row, 8, 1)
            fun mean(shift: Int): Int = (p.sumOf { (it shr shift) and 0xFF } / 8 * .8f).toInt()
            return android.graphics.Color.rgb(mean(16), mean(8), mean(0))
        }
        top = edge(0); bottom = edge(7)
        // Deyarli kadrga mos rasm to'ldiriladi; keng rasmlarning chetlari kesilmaydi
        scale = if (fill / fit < 1.35f) fill else fit
    }

    fun toggleFit() { x = .5f; y = .5f; rot = 0f; scale = if (scale == fill) fit else fill }
    fun add(o: Overlay) { overlays += o; history += o }
    fun add(s: StrokeItem) { strokes += s; history += s }
    fun remove(o: Overlay) { overlays -= o; history -= o }
    val canUndo get() = history.isNotEmpty()
    fun undo() { when (val l = history.removeLastOrNull()) { is Overlay -> overlays -= l; is StrokeItem -> strokes -= l } }

    /** Ekrandagi ko'rinishni 1080x1920 JPEG qilib chizadi. */
    fun render(out: File): File {
        val w = STORY_W.toFloat(); val h = STORY_H.toFloat()
        val res = Bitmap.createBitmap(STORY_W, STORY_H, Bitmap.Config.ARGB_8888)
        val cv = android.graphics.Canvas(res)
        cv.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, h, top, bottom, Shader.TileMode.CLAMP) })
        cv.drawBitmap(photo, Matrix().apply { postTranslate(-photo.width / 2f, -photo.height / 2f); postScale(scale, scale); postRotate(rot); postTranslate(x * w, y * h) }, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        strokes.toList().forEach { s ->
            val p = android.graphics.Path().apply { moveTo(s.points[0].x * w, s.points[0].y * h); s.points.drop(1).forEach { lineTo(it.x * w, it.y * h) } }
            cv.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = s.width * w; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = s.color.toArgb() })
        }
        overlays.toList().forEach { o ->
            val size = w * fontOf(o)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER; color = inkOf(o).toArgb() }
            val lines = o.text.lines(); val lh = size * 1.2f
            val tw = lines.maxOf { paint.measureText(it) }; val th = lh * lines.size
            cv.save(); cv.translate(o.x * w, o.y * h); cv.rotate(o.rot); cv.scale(o.scale, o.scale)
            if (o.filled && !o.emoji) cv.drawRoundRect(RectF(-tw / 2 - 30, -th / 2 - 12, tw / 2 + 30, th / 2 + 12), 36f, 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = o.color.toArgb() })
            lines.forEachIndexed { i, l -> cv.drawText(l, 0f, -th / 2 + lh * i + size * .95f, paint) }
            cv.restore()
        }
        out.parentFile?.mkdirs()
        out.outputStream().use { res.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return out
    }
}

private fun fontOf(o: Overlay) = if (o.emoji) .14f else .075f
private fun inkOf(o: Overlay) = if (o.filled && !o.emoji) inkOn(o.color) else o.color
private fun inkOn(c: Color) = if (.2126f * c.red + .7152f * c.green + .0722f * c.blue > .6f) Color.Black else Color.White

/** Surish, masshtab va aylantirish; barmoqlar ko'tarilganda [end] chaqiriladi. */
private suspend fun PointerInputScope.transform(end: () -> Unit = {}, on: (Offset, Float, Float) -> Unit) = awaitEachGesture {
    awaitFirstDown(requireUnconsumed = true)
    do {
        val e = awaitPointerEvent()
        if (e.changes.any { it.isConsumed }) break
        val pan = e.calculatePan(); val zoom = e.calculateZoom(); val r = e.calculateRotation()
        if (pan != Offset.Zero || zoom != 1f || r != 0f) { on(pan, zoom, r); e.changes.forEach { if (it.positionChanged()) it.consume() } }
    } while (e.changes.any { it.pressed })
    end()
}

/** Tahrirlanadigan kadr. [draw] yoqilganda barmoq chizadi, aks holda rasm va yozuvlarni suradi. */
@Composable
fun StoryStage(s: StoryCanvas, draw: Boolean, color: Color, width: Float, modifier: Modifier, edit: (Overlay) -> Unit) {
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var dragging by remember { mutableStateOf<Overlay?>(null) }
    val image = remember(s) { s.photo.asImageBitmap() }
    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        Canvas(
            Modifier.fillMaxSize()
                .pointerInput(s, draw) { if (!draw) detectTapGestures(onDoubleTap = { s.toggleFit() }) }
                .pointerInput(s, draw, color, width) {
                    if (draw) detectDragGestures(
                        onDragStart = { current = listOf(Offset(it.x / w, it.y / h)) },
                        onDragEnd = { if (current.size > 1) s.add(StrokeItem(current, color, width)); current = emptyList() },
                        onDragCancel = { current = emptyList() },
                    ) { ch, _ -> ch.consume(); current = current + Offset(ch.position.x / w, ch.position.y / h) }
                    else transform { pan, zoom, r ->
                        s.x = (s.x + pan.x / w).coerceIn(-.2f, 1.2f); s.y = (s.y + pan.y / h).coerceIn(-.2f, 1.2f)
                        s.scale = (s.scale * zoom).coerceIn(s.fit * .3f, s.fill * 6f); s.rot += r
                    }
                },
        ) {
            val k = size.width / STORY_W
            drawRect(Brush.verticalGradient(listOf(Color(s.top), Color(s.bottom))))
            withTransform({ translate(s.x * size.width, s.y * size.height); rotate(s.rot, Offset.Zero); scale(s.scale * k, s.scale * k, Offset.Zero); translate(-image.width / 2f, -image.height / 2f) }) { drawImage(image, filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium) }
            (s.strokes + listOfNotNull(current.takeIf { it.size > 1 }?.let { StrokeItem(it, color, width) })).forEach { l ->
                val p = Path().apply { moveTo(l.points[0].x * size.width, l.points[0].y * size.height); l.points.drop(1).forEach { lineTo(it.x * size.width, it.y * size.height) } }
                drawPath(p, l.color, style = Stroke(l.width * size.width, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        val density = LocalDensity.current
        s.overlays.forEach { o ->
            // Shrift o'lchami kadr kengligiga nisbatan: chiqarishda ham shunday hisoblanadi
            val px = w * fontOf(o); val unit = with(density) { (w / STORY_W).toDp() }
            Box(
                Modifier.offset { IntOffset((o.x * w).roundToInt(), (o.y * h).roundToInt()) }
                    .graphicsLayer { translationX = -size.width / 2; translationY = -size.height / 2; scaleX = o.scale; scaleY = o.scale; rotationZ = o.rot }
                    .then(if (draw) Modifier else Modifier.pointerInput(o) { detectTapGestures(onTap = { if (!o.emoji) edit(o) }) }.pointerInput(o) {
                        transform({ if (dragging === o && o.y > .9f) s.remove(o); dragging = null }) { pan, zoom, r ->
                            // Surish yozuvning burilgan o'qlarida keladi: ekran o'qlariga qaytaramiz
                            val a = Math.toRadians(o.rot.toDouble()); val dx = (pan.x * cos(a) - pan.y * sin(a)).toFloat() * o.scale; val dy = (pan.x * sin(a) + pan.y * cos(a)).toFloat() * o.scale
                            o.x = (o.x + dx / w).coerceIn(0f, 1f); o.y = (o.y + dy / h).coerceIn(0f, 1f); o.scale = (o.scale * zoom).coerceIn(.3f, 6f); o.rot += r; dragging = o
                        }
                    })
                    .then(if (o.filled && !o.emoji) Modifier.background(o.color, RoundedCornerShape(unit * 36)).padding(horizontal = unit * 30, vertical = unit * 12) else Modifier),
            ) { Text(o.text, fontSize = with(density) { px.toSp() }, lineHeight = with(density) { (px * 1.2f).toSp() }, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = inkOf(o)) }
        }
        dragging?.let { o ->
            val hot = o.y > .9f
            Box(Modifier.align(Alignment.BottomCenter).padding(12.dp).size(if (hot) 64.dp else 52.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(if (hot) MaterialTheme.colorScheme.error else Color.Black.copy(alpha = .5f)), Alignment.Center) { Ic(R.drawable.ic_delete, t(R.string.delete), tint = if (hot) MaterialTheme.colorScheme.onError else Color.White) }
        }
    }
}

/** Ranglar qatori. */
@Composable
fun Palette(selected: Color, modifier: Modifier = Modifier, pick: (Color) -> Unit) = LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    items(PALETTE) { c -> Box(Modifier.size(34.dp).clip(CircleShape).background(c).border(if (c == selected) 4.dp else 1.5.dp, if (c == selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = .7f), CircleShape).clickable { pick(c) }) }
}

/** Matnni to'g'ridan-to'g'ri kadr ustida yozish: ko'rinishi natijadagidek. */
@Composable
fun TextEntry(o: Overlay?, close: () -> Unit, done: (String, Color, Boolean) -> Unit) {
    var s by remember { mutableStateOf(o?.text.orEmpty()) }
    var c by remember { mutableStateOf(o?.color ?: Color.White) }
    var filled by remember { mutableStateOf(o?.filled ?: false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    androidx.activity.compose.BackHandler { close() }
    val ink = if (filled) inkOn(c) else c
    Column(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .7f)).systemBarsPadding().imePadding().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Glass(R.drawable.ic_text_fields, t(R.string.text_background), filled) { filled = !filled }
            Button({ done(s.trim(), c, filled) }, ButtonDefaults.shapes()) { Text(t(R.string.done)) }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            BasicTextField(
                s, { s = it.take(200) }, Modifier.focusRequester(focus).then(if (filled) Modifier.background(c, RoundedCornerShape(12.dp)) else Modifier).padding(horizontal = 12.dp, vertical = 4.dp),
                textStyle = androidx.compose.ui.text.TextStyle(color = ink, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center), cursorBrush = SolidColor(ink),
            )
        }
        Palette(c, Modifier.fillMaxWidth()) { c = it }
    }
}

/** Kadr ustidagi yarim shaffof dumaloq tugma. */
@Composable
fun Glass(icon: Int, desc: String, on: Boolean = false, enabled: Boolean = true, modifier: Modifier = Modifier, click: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(modifier.size(48.dp).clip(if (on) MaterialShapes.Cookie9Sided.toShape() else CircleShape).background(if (on) c.primary else Color.Black.copy(alpha = .45f)).clickable(enabled, onClick = click), Alignment.Center) { Ic(icon, desc, Modifier.size(24.dp), if (on) c.onPrimary else Color.White.copy(alpha = if (enabled) 1f else .4f)) }
}
