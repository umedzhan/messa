package uz.messa.app.ui.calls

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.Store
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.common.ChatAvatar
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.IcButton
import uz.messa.app.td.title
import uz.messa.app.ui.stories.Connected

/** Qo'ng'iroqlar tarixi: hammasi yoki o'tkazib yuborilganlar; bosish - qayta qo'ng'iroq. */
@Composable
fun CallsScreen(pad: PaddingValues, back: Boolean = false) {
    val app = LocalContext.current.messa
    val nav = LocalNav.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val list = remember(tab) { mutableStateListOf<TdApi.Message>() }
    var offset by remember(tab) { mutableStateOf("") }
    var done by remember(tab) { mutableStateOf(false) }
    var loading by remember(tab) { mutableStateOf(false) }
    val call = rememberCaller()
    val video = rememberCaller(video = true)
    suspend fun more() {
        if (loading || done) return
        loading = true
        val r = app.td.tryOrNull(TdApi.SearchCallMessages(offset, 50, tab == 1))
        if (r == null || r.messages.isEmpty()) done = true else { list += r.messages; offset = r.nextOffset; if (r.nextOffset.isEmpty()) done = true }
        loading = false
    }
    val state = rememberLazyListState()
    LaunchedEffect(tab) { more() }
    LaunchedEffect(state, tab) { snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { if (it >= list.size - 8) more() } }
    val sb = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        Modifier.nestedScroll(sb.nestedScrollConnection).padding(bottom = pad.calculateBottomPadding()),
        topBar = { LargeFlexibleTopAppBar({ uz.messa.app.ui.common.BigTitle(t(R.string.calls)) }, navigationIcon = { if (back) uz.messa.app.ui.common.BackButton { nav.back() } }, scrollBehavior = sb) },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    ) { p ->
        LazyColumn(Modifier.fillMaxSize(), state, contentPadding = PaddingValues(top = p.calculateTopPadding(), bottom = 24.dp)) {
            item { Connected(listOf(t(R.string.all), t(R.string.call_missed_tab)), tab) { tab = it }; Spacer(Modifier.height(12.dp)) }
            if (list.isEmpty() && done) item { Text(t(R.string.no_calls), Modifier.fillMaxWidth().padding(40.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            itemsIndexed(list, { _, m -> "${m.chatId}_${m.id}" }) { i, m ->
                val c = m.content as? TdApi.MessageCall ?: return@itemsIndexed
                val chat = app.store.chats[m.chatId]
                val userId = chat?.let { Store.userId(it) } ?: 0L
                val missed = !m.isOutgoing && (c.discardReason is TdApi.CallDiscardReasonMissed || c.discardReason is TdApi.CallDiscardReasonDeclined)
                val status = when {
                    missed -> t(R.string.call_missed)
                    c.discardReason is TdApi.CallDiscardReasonMissed || c.discardReason is TdApi.CallDiscardReasonDeclined -> t(R.string.call_no_answer)
                    else -> (if (m.isOutgoing) t(R.string.outgoing) else t(R.string.incoming)) + (if (c.duration > 0) " · " + Fmt.duration(c.duration) else "")
                }
                SegmentedListItem(
                    onClick = { if (userId != 0L) (if (c.isVideo) video else call)(userId) },
                    shapes = ListItemDefaults.segmentedShapes(i, list.size), modifier = Modifier.padding(horizontal = 16.dp, vertical = 1.dp),
                    leadingContent = { Box(Modifier.size(48.dp).let { it }) { ChatAvatar(chat, 48.dp) } },
                    supportingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Ic(if (m.isOutgoing) R.drawable.ic_call_made else R.drawable.ic_call_received, null, Modifier.size(16.dp), if (missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                            Text("  $status · ${Fmt.short(m.date)}", color = if (missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    },
                    trailingContent = { IcButton(if (c.isVideo) R.drawable.ic_videocam else R.drawable.ic_call, t(R.string.call_short), tint = MaterialTheme.colorScheme.primary) { if (userId != 0L) (if (c.isVideo) video else call)(userId) } },
                    colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                ) { Text(chat?.let { app.store.title(it) }.orEmpty(), color = if (missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            if (loading) item { Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { LoadingIndicator() } }
        }
    }
}
