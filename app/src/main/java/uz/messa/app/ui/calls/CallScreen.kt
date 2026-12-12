package uz.messa.app.ui.calls

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.calls.callStatus
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.name
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.UserAvatar
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.profile.ProfileBackdrop
import uz.messa.app.ui.profile.userLook

/** Qo'ng'iroq oynasi: suhbatdosh, holat/vaqt, shifrlash emojilari va boshqaruv tugmalari. */
@Composable
fun CallScreen() {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val s by app.calls.state.collectAsState()
    LaunchedEffect(s == null) { if (s == null) nav.back() }
    val ui = s ?: return
    val user = app.store.users[ui.call.userId]
    val look = userLook(user)
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r[Manifest.permission.RECORD_AUDIO] == true) { app.calls.accept(); if (r[Manifest.permission.CAMERA] == true && s?.call?.isVideo == true) app.calls.toggleVideo() }
        else context.toast(t(R.string.microphone_permission_denied))
    }
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) app.calls.toggleVideo() else context.toast(t(R.string.camera_permission_denied)) }
    var keyInfo by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(ui.startedAt) { while (ui.startedAt > 0) { now = System.currentTimeMillis(); delay(500) } }
    val incoming = !ui.call.isOutgoing && ui.call.state is TdApi.CallStatePending
    val ended = ui.call.state is TdApi.CallStateDiscarded || ui.error != null
    val bg = look?.colors ?: listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.tertiaryContainer)
    val fg = Color.White
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(bg.map { it.copy(alpha = 1f) } + Color(0xFF101014)))) {
        look?.let { ProfileBackdrop(it, Modifier.fillMaxSize(), 220.dp) }
        // Suhbatdosh videosi butun ekranda, o'zimniki - burchakda
        if (ui.remoteVideo && !ended) CallVideoView(app.calls.remoteSink, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (ui.remoteVideo) .1f else .25f)))
        if (ui.video && !ended) Box(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 56.dp, end = 16.dp).size(110.dp, 160.dp).clip(MaterialTheme.shapes.large)) {
            CallVideoView(app.calls.localSink, Modifier.fillMaxSize(), mirror = ui.frontCamera)
        }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Kichraytirish: qo'ng'iroq davom etadi, tepada qaytish tabletkasi chiqadi
            Box(Modifier.fillMaxWidth()) {
                if (!ended) androidx.compose.material3.IconButton({ nav.back() }, Modifier.align(Alignment.CenterStart)) { Ic(R.drawable.ic_keyboard_arrow_down, t(R.string.minimize), tint = fg) }
            }
            // Shifrlash kaliti: ikkala tomonda bir xil 4 emoji bo'lsa, suhbat himoyalangan
            Row(Modifier.clip(CircleShape).clickable(ui.emojis.isNotEmpty()) { keyInfo = true }.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (ui.emojis.isNotEmpty()) Text(ui.emojis.joinToString(" "), fontSize = 22.sp)
                else { Ic(R.drawable.ic_lock, null, Modifier.size(16.dp), fg.copy(alpha = .8f)); Text(t(R.string.end_to_end_encrypted), Modifier.padding(start = 6.dp), color = fg.copy(alpha = .8f), style = MaterialTheme.typography.labelMedium) }
            }
            Spacer(Modifier.height(if (ui.remoteVideo) 8.dp else 48.dp))
            val pulse = rememberInfiniteTransition(label = "pulse").animateFloat(1f, 1.08f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "p")
            if (!ui.remoteVideo) {
                Box(Modifier.size(172.dp).scale(if (!ended && ui.startedAt == 0L) pulse.value else 1f), Alignment.Center) {
                    Box(Modifier.size(172.dp).clip(MaterialShapes.Cookie12Sided.toShape()).background(fg.copy(alpha = .14f)))
                    UserAvatar(user, 140.dp)
                }
                Spacer(Modifier.height(24.dp))
            }
            Text(user?.name().orEmpty(), color = fg, style = MaterialTheme.typography.headlineMediumEmphasized, textAlign = TextAlign.Center)
            val status = if (ui.startedAt > 0 && !ended) Fmt.duration(((now - ui.startedAt) / 1000).toInt()) + (if (ui.remoteMuted) " · " + t(R.string.their_mic_off) else "")
                else if (incomingVideo(ui)) t(R.string.incoming_video_call) else callStatus(ui)
            Text(status, Modifier.padding(top = 6.dp), color = fg.copy(alpha = .85f), style = MaterialTheme.typography.titleMedium)
            if (ui.startedAt > 0 && !ended) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                repeat(4) { i -> Box(Modifier.width(4.dp).height((6 + i * 4).dp).clip(CircleShape).background(fg.copy(alpha = if (i < ui.bars) 1f else .3f))) }
            }
            Spacer(Modifier.weight(1f))
            if (incoming) Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                RoundAction(R.drawable.ic_call_end, t(R.string.decline), Color(0xFFE53935)) { app.calls.hangup() }
                RoundAction(R.drawable.ic_call, t(R.string.accept), Color(0xFF43A047)) {
                    mic.launch(if (ui.call.isVideo) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA) else arrayOf(Manifest.permission.RECORD_AUDIO))
                }
            } else if (!ended) Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.SpaceEvenly, Alignment.Bottom) {
                // Har tugma teng joy oladi: uzun nomlar (tojikcha) bir-biriga yopishmaydi
                val w = Modifier.weight(1f)
                ToggleAction(R.drawable.ic_videocam, t(R.string.camera), ui.video, w) {
                    if (ui.video || ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) app.calls.toggleVideo() else cam.launch(Manifest.permission.CAMERA)
                }
                if (ui.video) ToggleAction(R.drawable.ic_swap_horiz, t(R.string.flip), false, w) { app.calls.switchCamera() }
                ToggleAction(R.drawable.ic_volume_up, t(R.string.speaker), ui.speaker, w) { app.calls.speaker() }
                ToggleAction(if (ui.muted) R.drawable.ic_mic_off else R.drawable.ic_mic_fill, t(R.string.mute_mic), ui.muted, w) { app.calls.mute() }
                RoundAction(R.drawable.ic_call_end, t(R.string.end_call), Color(0xFFE53935), w, size = if (ui.video) 60 else 68) { app.calls.hangup() }
            } else TextButton({ nav.back() }, ButtonDefaults.shapes()) { Text(t(R.string.close), color = fg) }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (keyInfo) AlertDialog(
        { keyInfo = false }, icon = { Text(ui.emojis.joinToString(" "), fontSize = 28.sp) }, title = { Text(t(R.string.encryption_key)) },
        text = { Text(t(R.string.call_emoji_explain, user?.firstName.orEmpty())) },
        confirmButton = { TextButton({ keyInfo = false }, ButtonDefaults.shapes()) { Text(t(R.string.ok)) } },
    )
}

private fun incomingVideo(ui: uz.messa.app.calls.CallUi) = ui.call.isVideo && !ui.call.isOutgoing && ui.call.state is TdApi.CallStatePending

@Composable
private fun RoundAction(icon: Int, label: String, color: Color, modifier: Modifier = Modifier, size: Int = 76, onClick: () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        FilledIconButton(onClick, IconButtonDefaults.shapes(), Modifier.size(size.dp), colors = IconButtonDefaults.filledIconButtonColors(color, Color.White)) { Ic(icon, label, Modifier.size((size * .45f).dp)) }
        Text(label, Modifier.padding(top = 8.dp), color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

@Composable
private fun ToggleAction(icon: Int, label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        FilledIconButton(onClick, IconButtonDefaults.shapes(), Modifier.size(58.dp), colors = IconButtonDefaults.filledIconButtonColors(if (on) Color.White else Color.White.copy(alpha = .18f), if (on) Color.Black else Color.White)) { Ic(icon, label, Modifier.size(28.dp)) }
        Text(label, Modifier.padding(top = 8.dp), color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/** Foydalanuvchiga qo'ng'iroq qilish (mikrofon ruxsati bilan). */
@Composable
fun rememberCaller(video: Boolean = false): (Long) -> Unit {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableLongStateOf(0L) }
    fun go(id: Long) = scope.launch {
        when (val err = app.calls.call(id, video)) {
            null -> nav.go(uz.messa.app.ui.Route.Call)
            "unsupported" -> context.toast(t(R.string.calls_unsupported))
            "busy" -> nav.go(uz.messa.app.ui.Route.Call)
            else -> context.toast(if (err.contains("PRIVACY")) t(R.string.call_privacy) else err)
        }
    }
    val perms = if (video) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA) else arrayOf(Manifest.permission.RECORD_AUDIO)
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (r.values.all { it } && pending != 0L) go(pending) else if (!r.values.all { it }) context.toast(t(R.string.microphone_permission_denied)) }
    return { id ->
        if (perms.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) go(id) else { pending = id; mic.launch(perms) }
    }
}

/** Qo'ng'iroq oynasidan chiqilganda ilova tepasida ko'rinadigan qaytish "tabletkasi". */
@Composable
fun CallReturnPill(modifier: Modifier = Modifier) {
    val app = LocalContext.current.messa
    val nav = LocalNav.current
    val s by app.calls.state.collectAsState()
    val ui = s ?: return
    if (ui.call.state is TdApi.CallStateDiscarded || nav.stack.lastOrNull() == uz.messa.app.ui.Route.Call) return
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(ui.startedAt) { while (ui.startedAt > 0) { now = System.currentTimeMillis(); delay(500) } }
    val user = app.store.users[ui.call.userId]
    val incoming = !ui.call.isOutgoing && ui.call.state is TdApi.CallStatePending
    val pulse = rememberInfiniteTransition(label = "pill").animateFloat(.55f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "a")
    Row(
        modifier.statusBarsPadding().padding(top = 6.dp).clip(CircleShape).background(if (incoming) Color(0xFF1E88E5) else Color(0xFF2E7D32))
            .clickable { nav.go(uz.messa.app.ui.Route.Call) }.padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UserAvatar(user, 26.dp)
        Box(Modifier.padding(start = 8.dp).size(8.dp).clip(CircleShape).background(Color.White.copy(alpha = pulse.value)))
        Text(
            listOfNotNull(user?.firstName, if (ui.startedAt > 0) Fmt.duration(((now - ui.startedAt) / 1000).toInt()) else callStatus(ui)).joinToString(" · "),
            Modifier.padding(start = 8.dp), color = Color.White, style = MaterialTheme.typography.labelLargeEmphasized, maxLines = 1,
        )
        if (ui.muted) Ic(R.drawable.ic_mic_off, null, Modifier.padding(start = 6.dp).size(16.dp), Color.White)
    }
}
