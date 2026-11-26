package uz.messa.app.ui.stories

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.toast
import java.io.File
import kotlin.math.roundToInt

/** Barcha koordinatalar 0..1 oralig'ida (1080x1920 kadrga nisbatan), shuning uchun ekran o'lchamiga bog'liq emas. */
private class StrokeItem(val points: List<Offset>, val color: Color, val width: Float)
private class Overlay(val text: String, val color: Color, val emoji: Boolean, val filled: Boolean) {
    var x by mutableFloatStateOf(.5f); var y by mutableFloatStateOf(.45f); var scale by mutableFloatStateOf(1f); var rot by mutableFloatStateOf(0f)
}

private val PALETTE = listOf(Color.White, Color.Black, Color(0xFFFF3B30), Color(0xFFFF9500), Color(0xFFFFCC00), Color(0xFF34C759), Color(0xFF00C7BE), Color(0xFF007AFF), Color(0xFFAF52DE), Color(0xFFFF2D55))
private val EMOJIS = "😀😂🥰😍😎🤩🥳😭😡👍👏🙏💪🔥✨⭐❤️💔💯🎉🎂🎁🌹🌸☀️🌙⚡❄️🍕☕🎵📍✅❌".let { s -> buildList { var i = 0; while (i < s.length) { val n = Character.charCount(s.codePointAt(i)); var j = i + n; while (j < s.length && s.codePointAt(j) in listOf(0xFE0F, 0x200D)) j += Character.charCount(s.codePointAt(j)); add(s.substring(i, j)); i = j } } }

/** Hikoya rasmi muharriri: chizish, matn va emoji qo'shish. Natija 1080x1920 JPEG fayl. */
@Composable
fun StoryEditor(src: String, close: () -> Unit, done: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val base = remember(src) { runCatching { File(context.cacheDir, "up/base_${System.nanoTime()}.jpg").also { toStoryPhoto(File(src), it) } }.getOrNull() }
    val bmp = remember(base) { base?.let { BitmapFactory.decodeFile(it.path) } }
    val strokes = remember { mutableStateListOf<StrokeItem>() }
    val overlays = remember { mutableStateListOf<Overlay>() }
    var tool by remember { mutableIntStateOf(0) } // 0 - ko'chirish, 1 - chizish
    var color by remember { mutableStateOf(Color.White) }
    var width by remember { mutableFloatStateOf(.012f) }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var textDialog by remember { mutableStateOf(false) }
    var emojiBar by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (bmp == null) { Text(t(R.string.couldn_t_prepare_the_file), Modifier.align(Alignment.Center), color = Color.White); return@Box }
            BoxWithConstraints(Modifier.align(Alignment.Center).fillMaxWidth().aspectRatio(9f / 16).clip(RoundedCornerShape(16.dp))) {
                val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
                val image = remember(bmp) { bmp.asImageBitmap() }
                Canvas(Modifier.fillMaxSize().pointerInput(tool, color, width) {
                    if (tool == 1) detectDragGestures(
                        onDragStart = { current = listOf(Offset(it.x / w, it.y / h)) },
                        onDragEnd = { if (current.size > 1) strokes += StrokeItem(current, color, width); current = emptyList() },
                        onDragCancel = { current = emptyList() },
                    ) { ch, _ -> current = current + Offset(ch.position.x / w, ch.position.y / h) }
                }) {
                    drawImage(image, dstSize = androidx.compose.ui.unit.IntSize(size.width.roundToInt(), size.height.roundToInt()))
                    (strokes + listOfNotNull(current.takeIf { it.size > 1 }?.let { StrokeItem(it, color, width) })).forEach { s ->
                        val p = Path().apply { moveTo(s.points[0].x * size.width, s.points[0].y * size.height); s.points.drop(1).forEach { lineTo(it.x * size.width, it.y * size.height) } }
                        drawPath(p, s.color, style = Stroke(s.width * size.width, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
                val density = LocalDensity.current
                overlays.forEach { o ->
                    // Shrift o'lchami kadr kengligiga nisbatan: chiqarishda ham shunday hisoblanadi
                    val fontPx = w * (if (o.emoji) .14f else .075f)
                    Box(
                        Modifier.offset { IntOffset((o.x * w).roundToInt(), (o.y * h).roundToInt()) }
                            .graphicsLayer { translationX = -size.width / 2; translationY = -size.height / 2; scaleX = o.scale; scaleY = o.scale; rotationZ = o.rot }
                            .pointerInput(o, tool) {
                                if (tool == 0) detectTransformGestures { _, pan, zoom, r -> o.x = (o.x + pan.x * o.scale / w).coerceIn(0f, 1f); o.y = (o.y + pan.y * o.scale / h).coerceIn(0f, 1f); o.scale = (o.scale * zoom).coerceIn(.3f, 6f); o.rot += r }
                            }
                            .pointerInput(o) { detectTapGestures(onLongPress = { overlays.remove(o) }) }
                            .then(if (o.filled && !o.emoji) Modifier.background(o.color, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 4.dp) else Modifier),
                    ) {
                        Text(o.text, fontSize = with(density) { fontPx.toSp() }, lineHeight = with(density) { (fontPx * 1.2f).toSp() }, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                            color = if (o.filled) (if (o.color.luminanceApprox() > .6f) Color.Black else Color.White) else o.color)
                    }
                }
            }
            // Yuqori panel
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IcButton(R.drawable.ic_close, t(R.string.cancel), tint = Color.White, onClick = close)
                Box(Modifier.weight(1f))
                IcButton(R.drawable.ic_undo, t(R.string.undo), enabled = strokes.isNotEmpty() || overlays.isNotEmpty(), tint = Color.White) { if (strokes.isNotEmpty() && tool == 1) strokes.removeAt(strokes.lastIndex) else if (overlays.isNotEmpty()) overlays.removeAt(overlays.lastIndex) else if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) }
                FilledTonalIconToggleButton(tool == 1, { tool = if (it) 1 else 0 }, shapes = IconButtonDefaults.toggleableShapes()) { Ic(R.drawable.ic_edit, t(R.string.draw)) }
                IcButton(R.drawable.ic_text_fields, t(R.string.add_text), tint = Color.White) { tool = 0; textDialog = true }
                IcButton(R.drawable.ic_mood, t(R.string.add_emoji), tint = Color.White) { tool = 0; emojiBar = !emojiBar }
            }
            // Pastki panel: rang, qalinlik, tayyor
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(12.dp), Arrangement.spacedBy(8.dp)) {
                if (emojiBar) LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(EMOJIS) { e -> Box(Modifier.size(44.dp).clip(CircleShape).clickable { overlays += Overlay(e, Color.White, true, false); emojiBar = false }, Alignment.Center) { Text(e, fontSize = 28.sp) } }
                }
                if (tool == 1) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(PALETTE) { c -> Box(Modifier.size(32.dp).clip(CircleShape).background(c).border(if (c == color) 3.dp else 1.dp, if (c == color) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = .5f), CircleShape).clickable { color = c }) }
                    }
                    Slider(width, { width = it }, valueRange = 0.004f..0.04f)
                } else Text(t(R.string.story_editor_hint), color = Color.White.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall)
                Button({
                    saving = true
                    scope.launch {
                        val out = withContext(Dispatchers.Default) { runCatching { render(bmp, strokes.toList(), overlays.toList(), File(context.cacheDir, "up/edit_${System.nanoTime()}.jpg")) }.getOrNull() }
                        saving = false
                        if (out != null) done(out.path) else context.toast(t(R.string.couldn_t_prepare_the_file))
                    }
                }, ButtonDefaults.shapes(), Modifier.fillMaxWidth().height(52.dp), enabled = !saving) { if (saving) LoadingIndicator() else Text(t(R.string.done)) }
            }
        }
    }
    if (textDialog) {
        var s by remember { mutableStateOf("") }
        var tc by remember { mutableStateOf(Color.White) }
        var filled by remember { mutableStateOf(false) }
        AlertDialog(
            { textDialog = false }, title = { Text(t(R.string.add_text)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(s, { s = it.take(200) }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(PALETTE) { c -> Box(Modifier.size(28.dp).clip(CircleShape).background(c).border(if (c == tc) 3.dp else 1.dp, if (c == tc) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape).clickable { tc = c }) } }
                    Row(Modifier.clickable { filled = !filled }, verticalAlignment = Alignment.CenterVertically) { androidx.compose.material3.Checkbox(filled, { filled = it }); Text(t(R.string.text_background)) }
                }
            },
            confirmButton = { Button({ if (s.isNotBlank()) overlays += Overlay(s.trim(), tc, false, filled); textDialog = false }, ButtonDefaults.shapes()) { Text(t(R.string.add)) } },
            dismissButton = { TextButton({ textDialog = false }, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
        )
    }
}

private fun Color.luminanceApprox() = .2126f * red + .7152f * green + .0722f * blue

/** Ekrandagi tahrirni 1080x1920 rasmga chizish. */
private fun render(base: Bitmap, strokes: List<StrokeItem>, overlays: List<Overlay>, out: File): File {
    val W = 1080f; val H = 1920f
    val res = base.copy(Bitmap.Config.ARGB_8888, true)
    val cv = android.graphics.Canvas(res)
    strokes.forEach { s ->
        val p = android.graphics.Path().apply { moveTo(s.points[0].x * W, s.points[0].y * H); s.points.drop(1).forEach { lineTo(it.x * W, it.y * H) } }
        cv.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = s.width * W; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = s.color.toArgb() })
    }
    overlays.forEach { o ->
        val size = W * (if (o.emoji) .14f else .075f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER; color = if (o.filled) (if (o.color.luminanceApprox() > .6f) android.graphics.Color.BLACK else android.graphics.Color.WHITE) else o.color.toArgb() }
        val lines = o.text.lines()
        val lh = size * 1.2f
        val tw = lines.maxOf { paint.measureText(it) }
        val th = lh * lines.size
        cv.save()
        cv.translate(o.x * W, o.y * H); cv.rotate(o.rot); cv.scale(o.scale, o.scale)
        if (o.filled && !o.emoji) cv.drawRoundRect(RectF(-tw / 2 - 30, -th / 2 - 12, tw / 2 + 30, th / 2 + 12), 36f, 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = o.color.toArgb() })
        lines.forEachIndexed { i, l -> cv.drawText(l, 0f, -th / 2 + lh * i + size * .95f, paint) }
        cv.restore()
    }
    out.parentFile?.mkdirs()
    out.outputStream().use { res.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    return out
}
