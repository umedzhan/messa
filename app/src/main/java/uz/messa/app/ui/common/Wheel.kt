package uz.messa.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt

private val ROW = 44.dp

/** Aylantirib tanlanadigan ustun: o'rtadagi qator tanlangan, har qadamda yengil tebranish. */
@Composable
fun Wheel(items: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val state = rememberLazyListState(selected.coerceIn(0, items.lastIndex))
    val px = with(LocalDensity.current) { ROW.toPx() }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val select by rememberUpdatedState(onSelect)
    fun position() = state.firstVisibleItemIndex + state.firstVisibleItemScrollOffset / px
    val center by remember { derivedStateOf { position().roundToInt() } }
    LaunchedEffect(state) { snapshotFlow { center }.drop(1).collect { haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick); select(it) } }
    LazyColumn(modifier.height(ROW * 5), state, contentPadding = PaddingValues(vertical = ROW * 2), flingBehavior = rememberSnapFlingBehavior(state)) {
        itemsIndexed(items) { i, s ->
            Box(
                Modifier.fillMaxWidth().height(ROW).graphicsLayer {
                    val d = i - position()
                    alpha = (1f - abs(d) * .32f).coerceIn(.15f, 1f); rotationX = (-d * 20f).coerceIn(-60f, 60f)
                    scaleX = 1f - abs(d).coerceAtMost(2f) * .08f; scaleY = scaleX
                }.clip(MaterialTheme.shapes.large).clickable { scope.launch { state.animateScrollToItem(i) } }, Alignment.Center,
            ) { Text(s, style = MaterialTheme.typography.titleLargeEmphasized, textAlign = TextAlign.Center, maxLines = 1) }
        }
    }
}

/** Oyda necha kun bor; yil noma'lum bo'lsa fevral 29 kun. */
fun daysIn(month: Int, year: Int): Int = when (month) {
    2 -> if (year == 0 || year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
    4, 6, 9, 11 -> 30
    else -> 31
}

/** Tug'ilgan kun: kun, oy va yil ustunlari. Yil ustunining oxiridagi "—" yilni yashiradi. */
@Composable
fun BirthdateSheet(current: TdApi.Birthdate?, close: () -> Unit, save: (TdApi.Birthdate?) -> Unit) {
    val now = remember { Calendar.getInstance() }
    val thisYear = now.get(Calendar.YEAR); val thisMonth = now.get(Calendar.MONTH) + 1; val today = now.get(Calendar.DAY_OF_MONTH)
    val first = thisYear - 120
    var day by rememberSaveable { mutableIntStateOf(current?.day ?: 1) }
    var month by rememberSaveable { mutableIntStateOf(current?.month ?: 1) }
    var year by rememberSaveable { mutableIntStateOf(current?.year ?: 2000) } // 0 - ko'rsatilmaydi
    val names = t(R.string.month_names).split(',')
    val months = if (year == thisYear) thisMonth else 12
    val m = month.coerceAtMost(months)
    val days = if (year == thisYear && m == thisMonth) today else daysIn(m, year)
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), sheetGesturesEnabled = false) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t(R.string.birthday), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmallEmphasized)
            if (current != null) TextButton({ save(null) }, ButtonDefaults.shapes()) { Text(t(R.string.remove), color = MaterialTheme.colorScheme.error) }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), Alignment.Center) {
            Box(Modifier.fillMaxWidth().height(ROW).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.secondaryContainer))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                Wheel(List(days) { "${it + 1}" }, day - 1, Modifier.weight(.8f)) { day = it + 1 }
                Wheel(names.take(months), month - 1, Modifier.weight(1.4f)) { month = it + 1 }
                Wheel(List(thisYear - first + 1) { "${first + it}" } + "—", if (year == 0) thisYear - first + 1 else year - first, Modifier.weight(1f)) { year = if (it > thisYear - first) 0 else first + it }
            }
        }
        Text(t(R.string.birth_year_hint), Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val h = ButtonDefaults.MediumContainerHeight
        Column(Modifier.padding(16.dp)) {
            Button({ save(TdApi.Birthdate(day.coerceAtMost(days), m, year)) }, ButtonDefaults.shapesFor(h), Modifier.fillMaxWidth().height(h)) { Text(t(R.string.save), style = ButtonDefaults.textStyleFor(h)) }
        }
    }
}
