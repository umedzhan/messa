package uz.messa.app.ui.calls

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.calls.GroupCalls
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.SenderAvatar
import uz.messa.app.ui.common.toast

/** Video chatga qo'shilish: mikrofon ruxsatini so'raydi, keyin ekranni ochadi. */
@Composable
fun rememberGroupJoiner(): (Long) -> Unit {
    val context = LocalContext.current
    val nav = LocalNav.current
    var pending by remember { mutableStateOf(0L) }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok && pending != 0L) { GroupCalls.instance.join(pending); nav.go(uz.messa.app.ui.Route.GroupCall) } else if (!ok) context.toast(t(R.string.microphone_permission_denied))
    }
    return { chatId ->
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { GroupCalls.instance.join(chatId); nav.go(uz.messa.app.ui.Route.GroupCall) }
        else { pending = chatId; mic.launch(Manifest.permission.RECORD_AUDIO) }
    }
}

@Composable
fun GroupCallScreen() {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val gc = GroupCalls.instance
    val s by gc.state.collectAsState()
    var confirmEnd by remember { mutableStateOf(false) }
    LaunchedEffect(s == null) { if (s == null) nav.back() }
    val st = s ?: return
    LaunchedEffect(st.error) { st.error?.let { context.toast(it) } }
    val c = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = c.surfaceContainerLowest) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(st.call.title.ifEmpty { app.store.chats[st.chatId]?.title.orEmpty() }, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (!st.connected) t(R.string.connecting) else t(R.string.x_participants, st.call.participantCount), color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
                if (st.call.canBeManaged) TextButton({ confirmEnd = true }, shapes = ButtonDefaults.shapes()) { Text(t(R.string.end_for_all), color = c.error) }
            }
            if (st.participants.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) { LoadingIndicator() }
            else LazyVerticalGrid(GridCells.Adaptive(104.dp), Modifier.weight(1f), contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items(st.participants, { p -> (p.participantId as? TdApi.MessageSenderUser)?.userId ?: (p.participantId as? TdApi.MessageSenderChat)?.chatId ?: 0L }) { p ->
                    val talking = p.isSpeaking || (p.audioSourceId != 0 && p.audioSourceId in st.speaking && !(p.isCurrentUser && st.muted))
                    val scale by animateFloatAsState(if (talking) 1.08f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "talk")
                    val muted = p.isMutedForAllUsers || p.isMutedForCurrentUser || (p.isCurrentUser && st.muted)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(84.dp).scale(scale).then(if (talking) Modifier.border(3.dp, c.primary, MaterialShapes.Cookie9Sided.toShape()) else Modifier).padding(5.dp), Alignment.Center) {
                            SenderAvatar(p.participantId, 74.dp)
                            if (muted) Box(Modifier.align(Alignment.BottomEnd).size(26.dp).clip(CircleShape).background(c.errorContainer), Alignment.Center) { Ic(R.drawable.ic_mic_off, null, Modifier.size(16.dp), c.onErrorContainer) }
                            if (p.isHandRaised) Text("✋", Modifier.align(Alignment.TopEnd))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(name(app, p), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        Text(if (talking) t(R.string.speaking) else if (muted) t(R.string.muted) else t(R.string.listening), style = MaterialTheme.typography.labelSmall, color = if (talking) c.primary else c.onSurfaceVariant)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(24.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                FilledIconButton({ gc.toggleSpeaker() }, Modifier.size(64.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = if (st.speaker) c.secondary else c.secondaryContainer, contentColor = if (st.speaker) c.onSecondary else c.onSecondaryContainer)) {
                    Ic(R.drawable.ic_volume_up, t(R.string.speaker), Modifier.size(28.dp))
                }
                FilledIconButton({ gc.toggleMute() }, Modifier.size(96.dp), shape = MaterialShapes.Cookie9Sided.toShape(), enabled = st.connected && (!st.muted || st.canUnmute),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = if (st.muted) c.primaryContainer else c.primary, contentColor = if (st.muted) c.onPrimaryContainer else c.onPrimary)) {
                    Ic(if (st.muted) R.drawable.ic_mic_off else R.drawable.ic_mic, if (st.muted) t(R.string.unmute) else t(R.string.mute), Modifier.size(40.dp))
                }
                FilledIconButton({ gc.leave() }, Modifier.size(64.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = c.error, contentColor = c.onError)) {
                    Ic(R.drawable.ic_call_end, t(R.string.leave), Modifier.size(28.dp))
                }
            }
            if (!st.canUnmute && st.muted) Text(t(R.string.muted_by_admin), Modifier.fillMaxWidth().padding(bottom = 12.dp), textAlign = TextAlign.Center, color = c.onSurfaceVariant)
        }
    }
    if (confirmEnd) AlertDialog(
        { confirmEnd = false }, title = { Text(t(R.string.end_video_chat)) }, text = { Text(t(R.string.end_video_chat_text)) },
        confirmButton = { Button({ confirmEnd = false; gc.end() }, shapes = ButtonDefaults.shapes(), colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = c.onError)) { Text(t(R.string.end_for_all)) } },
        dismissButton = { TextButton({ confirmEnd = false }, shapes = ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}

private fun name(app: uz.messa.app.MessaApp, p: TdApi.GroupCallParticipant): String = when (val id = p.participantId) {
    is TdApi.MessageSenderUser -> app.store.users[id.userId]?.let { "${it.firstName} ${it.lastName}".trim() }
    is TdApi.MessageSenderChat -> app.store.chats[id.chatId]?.title
    else -> null
}.orEmpty().ifEmpty { "…" } + if (p.isCurrentUser) " (${t(R.string.you)})" else ""

/** Chat sarlavhasi ostidagi "video chat ketmoqda" paneli. */
@Composable
fun VideoChatBanner(chat: TdApi.Chat?) {
    val vc = chat?.videoChat ?: return
    if (vc.groupCallId == 0) return
    val joined by GroupCalls.instance.state.collectAsState()
    val join = rememberGroupJoiner()
    val nav = LocalNav.current
    val inThis = joined?.chatId == chat.id
    Surface({ if (inThis) nav.go(uz.messa.app.ui.Route.GroupCall) else join(chat.id) }, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.tertiaryContainer) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Ic(R.drawable.ic_groups, null, Modifier.size(22.dp))
            Text(t(R.string.video_chat), Modifier.padding(start = 12.dp).weight(1f), style = MaterialTheme.typography.labelLargeEmphasized)
            Text(if (inThis) t(R.string.open) else t(R.string.join), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLargeEmphasized)
        }
    }
}
