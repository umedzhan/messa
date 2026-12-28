package uz.messa.app.ui.chats

import kotlin.math.sign
import kotlinx.coroutines.Job
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uz.messa.app.ui.common.Ic
import kotlin.math.abs
import kotlin.math.roundToInt

class SwipeAction(val label: String, val icon: Int, val color: Color, val onColor: Color, val run: () -> Unit)

/** Hozir surilayotgan yoki ochiq turgan qator: bir vaqtda faqat bittasi ochiq bo'ladi. */
private var openRow by mutableStateOf<Any?>(null)

/**
 * Qatorni surganda ochiladigan tugmalar. Biroz surilsa tugmalar ochiq qoladi, oxirigacha surilsa
 * birinchi amal darhol bajariladi. [side] - yon hoshiya: u ham barmoqni sezadi, aks holda chetdan boshlangan harakat jildni almashtiradi. [start] - o'ngga surganda chapda, [end] - chapga surganda o'ngda.
 */
@Composable
fun SwipeActions(key: Any, enabled: Boolean, start: List<SwipeAction>, end: List<SwipeAction>, side: Dp = 0.dp, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    var off by remember(key) { mutableFloatStateOf(0f) }
    var job by remember(key) { mutableStateOf<Job?>(null) }
    // Barmoq tegishi bilan animatsiya to'xtaydi: aks holda ular qatorni ikki tomonga tortadi
    fun go(to: Float, velocity: Float = 0f, then: () -> Unit = {}) { job?.cancel(); job = scope.launch { animate(off, to, velocity, spec) { v, _ -> off = v }; then() } }
    fun close() = go(0f)
    // Gesture qimirlamaydigan tashqi qutida: siljiyotgan qatorning o'zida o'qilsa, koordinatalar
    // barmoq bilan birga ko'chib, harakat qiymati (hatto ishorasi) buziladi
    // Qator faqat eng chekkasidan tortiladi, boshqa joydan surish jildni almashtiradi. Tizimning "orqaga"
    // chizig'i barmoqni o'ziga oladi, shuning uchun ushlash joyi undan 20dp ichkariroqqacha boradi
    val dir = LocalLayoutDirection.current
    val back = WindowInsets.systemGestures
    val edgeL = with(density) { maxOf(32.dp.toPx(), back.getLeft(this, dir) + 20.dp.toPx()) }
    val edgeR = with(density) { maxOf(32.dp.toPx(), back.getRight(this, dir) + 20.dp.toPx()) }
    val slot = with(density) { 80.dp.toPx() }
    val startNow by rememberUpdatedState(start)
    val endNow by rememberUpdatedState(end)
    val me = remember(key) { Any() }
    // Boshqa qator surila boshlasa, bunisi joyiga qaytadi
    LaunchedEffect(openRow) { if (openRow !== me && off != 0f) close() }
    // Uzoq bosib tanlash rejimi yoqilsa, surilgan qator yarim yo'lda qolib ketmasin
    LaunchedEffect(enabled) { if (!enabled && off != 0f) close() }
    BoxWithConstraints(
        Modifier.fillMaxWidth().pointerInput(enabled, key, edgeL, edgeR) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val w = size.width.toFloat()
                val open = off != 0f
                val fromEdge = down.position.x < edgeL || down.position.x > w - edgeR
                if (!fromEdge && !open) return@awaitEachGesture
                val slop = viewConfiguration.touchSlop
                var total = Offset.Zero
                while (true) {
                    val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                    if (!ch.pressed || ch.isConsumed) return@awaitEachGesture
                    total += ch.positionChange()
                    if (abs(total.y) > slop && abs(total.y) >= abs(total.x)) return@awaitEachGesture
                    // Sahifalovchidan oldinroq ushlash uchun yarim chegara
                    if (abs(total.x) > slop / 2 && abs(total.x) > abs(total.y)) { ch.consume(); break }
                }
                job?.cancel()
                openRow = me
                val tracker = VelocityTracker()
                // Ochiq qator shu harakatda faqat yopiladi: nol chizig'idan narigi tomonga o'tmaydi
                val side = sign(off)
                val min = if (endNow.isEmpty() || side > 0f) 0f else -w
                val max = if (startNow.isEmpty() || side < 0f) 0f else w
                fun drag(d: Float) { off = (off + d).coerceIn(min, max) }
                // Ushlash chegarasi hisobga olinmaydi: qator barmoq ostidan sakramay qo'zg'aladi
                var last = down.uptimeMillis
                // Barmoq ko'tarilguncha har bir hodisa (tik titrash ham) shu yerda olinadi: bittasi o'tib ketsa,
                // tashqaridagi jildlar sahifalovchisi harakatni ilib olib, boshqa jildga o'tib ketadi
                while (true) {
                    val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    val d = ch.positionChange().x
                    ch.consume()
                    if (!ch.pressed) break
                    if (d != 0f) last = ch.uptimeMillis
                    tracker.addPosition(ch.uptimeMillis, ch.position); drag(d)
                }
                // To'xtab turib qo'yib yuborilsa, avvalgi tezlik hisobga olinmaydi
                val v = if (currentEvent.changes.firstOrNull()?.let { it.uptimeMillis - last > STILL_MS } == true) 0f else tracker.calculateVelocity().x
                val o = off
                when {
                    startNow.isNotEmpty() && o > w * FULL -> go(w, v) { haptic.performHapticFeedback(HapticFeedbackType.Confirm); startNow.firstOrNull()?.run?.invoke(); close() }
                    endNow.isNotEmpty() && o < -w * FULL -> go(-w, v) { haptic.performHapticFeedback(HapticFeedbackType.Confirm); endNow.lastOrNull()?.run?.invoke(); close() }
                    startNow.isNotEmpty() && o > 0 && v > -800f && (o > slot * .5f || v > 800f) -> go(slot * startNow.size, v)
                    endNow.isNotEmpty() && o < 0 && v < 800f && (o < -slot * .5f || v < -800f) -> go(-slot * endNow.size, v)
                    else -> go(0f, v)
                }
            }
        }.padding(horizontal = side),
    ) {
        val w = constraints.maxWidth.toFloat()
        // Kirish va chiqish chegaralari har xil: barmoq chegarada titrasa, tugma u yoqdan bu yoqqa sakramaydi
        var crossed by remember(key) { mutableStateOf(false) }
        LaunchedEffect(key, w) { snapshotFlow { abs(off) }.collect { crossed = if (crossed) it > w * (FULL - .07f) else it > w * FULL } }
        LaunchedEffect(crossed) { if (crossed) haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) }
        val grow by animateFloatAsState(if (crossed) 1f else 0f, MaterialTheme.motionScheme.fastEffectsSpec(), label = "grow")

        if (off != 0f) Row(Modifier.matchParentSize(), if (off > 0) Arrangement.Start else Arrangement.End, Alignment.CenterVertically) {
            val list = if (off > 0) start else end
            val full = if (off > 0) list.firstOrNull() else list.lastOrNull()
            val each = minOf(abs(off) / list.size.coerceAtLeast(1), slot)
            list.forEach { a ->
                // Chegaradan o'tganda asosiy tugma ochilgan joyni ravon egallaydi, qolganlari shuncha torayadi
                val width = with(density) { (if (a === full) each + (abs(off) - each) * grow else each * (1f - grow)).toDp() }
                Box(Modifier.fillMaxHeight().width(width).padding(horizontal = 3.dp).clip(MaterialTheme.shapes.large).background(a.color).clickable(enabled = !crossed) { close(); a.run() }, Alignment.Center) {
                    val k = (abs(off) / (slot * list.size)).coerceIn(0f, 1f)
                    Column(Modifier.graphicsLayer { scaleX = k; scaleY = k; alpha = k }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(36.dp).clip(if (crossed && a === full) MaterialShapes.Cookie9Sided.toShape() else MaterialShapes.Circle.toShape()).background(a.onColor.copy(alpha = .16f)), Alignment.Center) { Ic(a.icon, null, Modifier.size(22.dp), a.onColor) }
                        Text(a.label, Modifier.padding(top = 2.dp), color = a.onColor, style = MaterialTheme.typography.labelSmallEmphasized, maxLines = 1)
                    }
                }
            }
        }
        val opened = off != 0f
        Box(Modifier.offset { IntOffset(off.roundToInt(), 0) }) {
            content()
            // Ochiq holatda qatorga bosish uni yopadi
            if (opened) Box(Modifier.matchParentSize().clickable(interactionSource = null, indication = null) { close() })
        }
    }
}

/** Shu ulushdan ko'p surilsa asosiy amal bajariladi. */
private const val FULL = .55f
private const val STILL_MS = 80L
