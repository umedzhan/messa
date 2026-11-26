package uz.messa.app.ui.chats

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import uz.messa.app.ui.common.Ic
import kotlin.math.abs
import kotlin.math.roundToInt

class SwipeAction(val label: String, val icon: Int, val color: Color, val onColor: Color, val run: () -> Unit)

private enum class Swipe { Start, Settled, End, FullStart, FullEnd }

/**
 * Qatorni surganda ochiladigan tugmalar. Biroz surilsa tugmalar ochiq qoladi, oxirigacha surilsa
 * birinchi amal darhol bajariladi. [start] - o'ngga surganda chapda, [end] - chapga surganda o'ngda.
 */
@Composable
fun SwipeActions(key: Any, enabled: Boolean, start: List<SwipeAction>, end: List<SwipeAction>, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val state = remember(key) { AnchoredDraggableState(Swipe.Settled) }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    // Gesture qimirlamaydigan tashqi qutida: siljiyotgan qatorning o'zida o'qilsa, koordinatalar
    // barmoq bilan birga ko'chib, harakat qiymati (hatto ishorasi) buziladi
    val edge = with(density) { 64.dp.toPx() }
    val slotPx = with(density) { 80.dp.toPx() }
    val startNow by rememberUpdatedState(start)
    val endNow by rememberUpdatedState(end)
    BoxWithConstraints(
        Modifier.fillMaxWidth().pointerInput(enabled) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val w = size.width.toFloat()
                val open = state.offset.let { !it.isNaN() && it != 0f }
                val fromEdge = down.position.x < edge || down.position.x > w - edge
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
                val tracker = VelocityTracker()
                // Ochiq qator shu harakatda faqat yopiladi: nol chizig'idan narigi tomonga o'tmaydi
                val side = if (open) kotlin.math.sign(state.offset) else 0f
                fun drag(d: Float) {
                    val next = state.offset + d
                    state.dispatchRawDelta(if (side != 0f && kotlin.math.sign(next) != side) -state.offset else d)
                }
                drag(total.x)
                horizontalDrag(down.id) { ch -> val d = ch.positionChange().x; ch.consume(); tracker.addPosition(ch.uptimeMillis, ch.position); drag(d) }
                val v = tracker.calculateVelocity().x
                val o = state.offset
                val target = when {
                    startNow.isNotEmpty() && o > w * .55f -> Swipe.FullStart
                    endNow.isNotEmpty() && o < -w * .55f -> Swipe.FullEnd
                    startNow.isNotEmpty() && (o > slotPx * .5f || v > 800f && o > 0) -> Swipe.Start
                    endNow.isNotEmpty() && (o < -slotPx * .5f || v < -800f && o < 0) -> Swipe.End
                    else -> Swipe.Settled
                }
                scope.launch { state.animateTo(target, spec) }
            }
        },
    ) {
        val w = constraints.maxWidth.toFloat()
        val slot = with(density) { 80.dp.toPx() }
        LaunchedEffect(w, start.size, end.size) {
            state.updateAnchors(DraggableAnchors {
                Swipe.Settled at 0f
                if (start.isNotEmpty()) { Swipe.Start at slot * start.size; Swipe.FullStart at w }
                if (end.isNotEmpty()) { Swipe.End at -slot * end.size; Swipe.FullEnd at -w }
            })
        }
        // Oxirigacha surilganda asosiy amal
        LaunchedEffect(state) {
            snapshotFlow { state.settledValue }.distinctUntilChanged().collect { v ->
                val a = when (v) { Swipe.FullStart -> start.firstOrNull(); Swipe.FullEnd -> end.lastOrNull(); else -> null } ?: return@collect
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                a.run()
                state.animateTo(Swipe.Settled, spec)
            }
        }
        val off = if (state.offset.isNaN()) 0f else state.offset
        val crossed = abs(off) > w * .55f
        LaunchedEffect(crossed) { if (crossed) haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) }
        fun close() = scope.launch { state.animateTo(Swipe.Settled, spec) }

        if (off != 0f) Row(Modifier.matchParentSize(), if (off > 0) Arrangement.Start else Arrangement.End, Alignment.CenterVertically) {
            val list = if (off > 0) start else end
            val full = if (off > 0) list.firstOrNull() else list.lastOrNull()
            list.forEach { a ->
                // Chegaradan o'tganda asosiy tugma butun ochilgan joyni egallaydi
                val grow = crossed && a === full
                val fraction by animateFloatAsState(if (crossed && a !== full) 0f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "act")
                val width = if (grow) with(density) { abs(off).toDp() } else with(density) { (minOf(abs(off) / list.size, slot) * fraction).toDp() }
                Box(Modifier.fillMaxHeight().width(width).padding(horizontal = 3.dp).clip(MaterialTheme.shapes.large).background(a.color).clickable(enabled = !crossed) { close(); a.run() }, Alignment.Center) {
                    val k = (abs(off) / (slot * list.size)).coerceIn(0f, 1f)
                    Column(Modifier.graphicsLayer { scaleX = k; scaleY = k; alpha = k }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(36.dp).clip(if (grow) MaterialShapes.Cookie9Sided.toShape() else MaterialShapes.Circle.toShape()).background(a.onColor.copy(alpha = .16f)), Alignment.Center) { Ic(a.icon, null, Modifier.size(22.dp), a.onColor) }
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
