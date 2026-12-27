package uz.messa.app.ui.attach

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.ui.chat.ChatModel
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SectionTitle
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.common.searchColors

/** Joylashuv: xarita, hozirgi yoki tanlangan joy, jonli ulashish va yaqin atrofdagi joylar. */
@Composable
fun LocationPane(model: ChatModel, bottom: Dp, done: () -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val c = MaterialTheme.colorScheme
    fun granted() = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    var access by remember { mutableStateOf(granted()) }
    var asked by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { asked = true; access = granted() }
    val perms = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    var tries by remember { mutableIntStateOf(0) }
    var finding by remember { mutableStateOf(true) }
    var here by remember { mutableStateOf<android.location.Location?>(null) }
    val map = remember { MapState(41.3111, 69.2797, 13f) }
    LaunchedEffect(Unit) { if (!access) ask.launch(perms) }
    LaunchedEffect(access, tries) {
        if (!access) return@LaunchedEffect
        finding = true; here = currentLocation(context)?.also { map.go(it.latitude, it.longitude) }; finding = false
    }
    if (!access) {
        Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
            Ic(R.drawable.ic_location_on, null, Modifier.size(56.dp), c.primary)
            Text(t(R.string.location_access), style = MaterialTheme.typography.bodyLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Button({
                // Ikki marta rad etilgach tizim oynasi chiqmaydi: sozlamalarga yo'naltiramiz
                if (asked) runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))) } else ask.launch(perms)
            }, ButtonDefaults.shapes()) { Text(t(R.string.allow_access)) }
        }
        androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { access = granted() }
        return
    }
    var live by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    val chat = model.chat
    // Maxfiy chatda joylashuv qidiruv botiga yuborilmaydi
    val places by produceState<List<TdApi.Venue>?>(null, map.x, map.y, q, here == null && !map.moved) {
        if (here == null && !map.moved || chat?.type is TdApi.ChatTypeSecret) { value = emptyList(); return@produceState }
        delay(600)
        val name = (app.td.tryOrNull(TdApi.GetOption("venue_search_bot_username")) as? TdApi.OptionValueString)?.value?.ifEmpty { null } ?: "foursquare"
        val bot = (app.td.tryOrNull(TdApi.SearchPublicChat(name))?.type as? TdApi.ChatTypePrivate)?.userId
        value = bot?.let { app.td.tryOrNull(TdApi.GetInlineQueryResults(it, model.chatId, TdApi.Location(map.lat, map.lon, 0.0), q.trim(), "")) }?.results?.mapNotNull { (it as? TdApi.InlineQueryResultVenue)?.venue }.orEmpty()
    }
    val ready = here != null || map.moved
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom)) {
        item("map") {
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(260.dp).clip(MaterialTheme.shapes.extraLarge)) {
                MapView(map, model.chatId, Modifier.fillMaxSize())
                if (finding) LoadingIndicator(Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
                FilledIconButton({ here?.let { map.go(it.latitude, it.longitude) } ?: run { tries++ } }, IconButtonDefaults.shapes(), Modifier.align(Alignment.BottomEnd).padding(12.dp).size(48.dp)) { Ic(R.drawable.ic_my_location, t(R.string.my_location)) }
            }
        }
        item("send") {
            SegmentedGroup(
                listOf(
                    Row3(
                        if (map.moved) t(R.string.send_this_location) else t(R.string.send_current_location),
                        when { map.moved -> "%.5f, %.5f".format(java.util.Locale.ROOT, map.lat, map.lon); here != null -> t(R.string.accuracy_m, here!!.accuracy.toInt().coerceAtLeast(1)); finding -> t(R.string.finding_location); else -> t(R.string.couldn_t_determine_location) },
                        R.drawable.ic_location_on,
                    ) { if (ready) { model.sendLocation(map.lat, map.lon); done() } },
                    Row3(t(R.string.share_live_location), t(R.string.live_location_note), R.drawable.ic_schedule) { live = !live },
                ),
                Modifier.padding(top = 12.dp),
            )
            AnimatedVisibility(live) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
                    listOf(900 to R.string.live_15, 3600 to R.string.live_60, 8 * 3600 to R.string.live_480).forEach { (sec, name) ->
                        // Jonli joylashuv doim haqiqiy turgan joydan boshlanadi, xaritada tanlangan joydan emas
                        FilledTonalButton({ here?.let { model.sendLiveLocation(it.latitude, it.longitude, sec); done() } }, ButtonDefaults.shapes(), Modifier.weight(1f), enabled = here != null, contentPadding = PaddingValues(horizontal = 4.dp)) { Text(t(name), maxLines = 1) }
                    }
                }
            }
        }
        if (chat?.type !is TdApi.ChatTypeSecret && ready) {
            item("title") {
                SectionTitle(t(R.string.nearby_places))
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp), placeholder = { Text(t(R.string.search_places)) }, leadingIcon = { Ic(R.drawable.ic_search) }, singleLine = true, shape = CircleShape, colors = searchColors())
            }
            val l = places
            if (l == null) item { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { LoadingIndicator() } }
            else if (l.isEmpty()) item { Text(t(R.string.nothing_found), Modifier.padding(horizontal = 24.dp, vertical = 12.dp), color = c.onSurfaceVariant) }
            else itemsIndexed(l) { i, v ->
                SegmentedListItem(
                    { model.sendVenue(v); done() }, ListItemDefaults.segmentedShapes(i, l.size), Modifier.padding(horizontal = 16.dp).padding(bottom = ListItemDefaults.SegmentedGap),
                    leadingContent = { Ic(R.drawable.ic_location_on, null, tint = c.primary) },
                    supportingContent = { Text(v.address, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = ListItemDefaults.segmentedColors(containerColor = c.surfaceContainerHigh),
                ) { Text(v.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}
