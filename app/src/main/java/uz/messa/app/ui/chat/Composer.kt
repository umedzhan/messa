package uz.messa.app.ui.chat

import uz.messa.app.i18n.t
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Paint
import android.location.LocationManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import uz.messa.app.ui.common.rememberMorph
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.senderName
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.TdImage
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.emoji.CustomEmoji
import uz.messa.app.ui.emoji.EmojiField
import uz.messa.app.ui.emoji.PreviewText
import uz.messa.app.ui.media.StickerView
import uz.messa.app.ui.media.VoiceRecorder
import uz.messa.app.ui.theme.LocalSettings
import java.io.File
import kotlin.math.roundToInt

@Composable
fun Composer(model: ChatModel, field: EmojiField) {
    val text = field.state
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val settings = LocalSettings.current
    val c = MaterialTheme.colorScheme
    var panel by rememberSaveable { mutableStateOf(false) }
    var bot by rememberSaveable { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(false) }
    val recorder = remember { VoiceRecorder(context) }
    var recording by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { recorder.cancel() } }

    LaunchedEffect(text) { var first = true; snapshotFlow { text.text.toString() }.collect { field.sync(); model.inlineQuery(it); if (!first && it.isNotEmpty() && model.editing == null) model.typing(); first = false } }
    var commands by remember { mutableStateOf(false) }

    // 0 - ovoz, 1 - dumaloq video. Bosish almashtiradi, bosib turish yozadi
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var locked by remember { mutableStateOf(false) }
    var slide by remember { mutableFloatStateOf(0f) }
    var videoOn by remember { mutableStateOf(false) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val cam = remember { NoteCamera(context) }
    DisposableEffect(Unit) { onDispose { cam.release() } }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (!r.values.all { it }) context.toast(t(R.string.microphone_permission_denied)) }
    fun granted(video: Boolean) = (if (video) listOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA) else listOf(Manifest.permission.RECORD_AUDIO)).all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    fun startRec(): Boolean {
        val video = mode == 1
        if (!granted(video)) { perms.launch(if (video) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA) else arrayOf(Manifest.permission.RECORD_AUDIO)); return false }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        locked = false; slide = 0f
        if (video) {
            videoOn = true
            cam.bind(owner) { context.toast(t(R.string.couldn_t_open_the_camera)); videoOn = false }
            // Kamera ulanishiga ozgina vaqt kerak
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (videoOn) cam.start { f, _ -> videoOn = false; if (f != null) app.td.post(NoteCamera.content(f, model.chatId, model.topicId)) }
            }, 350)
        } else { app.audio.pause(); recording = recorder.start() }
        return true
    }
    fun stopRec(send: Boolean) {
        if (videoOn) { if (cam.recording) cam.finish(send) else videoOn = false; if (!send) haptic.performHapticFeedback(HapticFeedbackType.Reject) }
        if (recording) {
            recording = false
            if (send) { val r = recorder.stop(); if (r != null) model.sendVoice(r) else context.toast(t(R.string.recording_is_too_short)) } else { recorder.cancel(); haptic.performHapticFeedback(HapticFeedbackType.Reject) }
            model.typing(TdApi.ChatActionCancel())
        }
        locked = false; slide = 0f
    }
    val active = recording || videoOn
    fun doSend() {
        val s = field.formatted()
        field.clear()
        model.send(s)
    }
    var sendMenu by remember { mutableStateOf(false) }
    var schedule by remember { mutableStateOf(false) }
    var scheduledList by remember { mutableStateOf(false) }
    LaunchedEffect(model) { model.loadScheduled() }
    fun sendWith(silent: Boolean = false, at: Int = 0, online: Boolean = false) { val s = field.formatted(); field.clear(); model.withOptions(silent, at, online) { model.send(s) } }

    val nav = LocalNav.current
    val canSend = text.text.isNotBlank() || model.attachments.isNotEmpty() || model.editing != null
    val toolbarColors = FloatingToolbarDefaults.standardFloatingToolbarColors(toolbarContainerColor = c.surfaceContainerHigh)
    Column(Modifier.fillMaxWidth()) {
        // Javob/tahrir va biriktirmalar: toolbar ustida suzuvchi karta
        AnimatedVisibility(model.replyTo != null || model.editing != null || model.attachments.isNotEmpty()) {
            Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 4.dp), shape = RoundedCornerShape(24.dp), color = c.surfaceContainerHigh, shadowElevation = 2.dp) {
                Column(Modifier.padding(vertical = 6.dp)) {
                    if (model.replyTo != null || model.editing != null) {
                        val m = model.editing ?: model.replyTo
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Ic(if (model.editing != null) R.drawable.ic_edit else R.drawable.ic_reply, null, tint = c.primary)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(if (model.editing != null) t(R.string.edit) else app.store.senderName(m?.senderId), style = MaterialTheme.typography.labelLargeEmphasized, color = c.primary, maxLines = 1)
                                PreviewText(m?.content)
                            }
                            IcButton(R.drawable.ic_close, t(R.string.cancel)) { if (model.editing != null) { model.editing = null; field.clear() }; model.replyTo = null }
                        }
                    }
                    if (model.attachments.isNotEmpty()) LazyRow(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(model.attachments, { it.file.path }) { a ->
                            Box(Modifier.size(84.dp).clip(MaterialTheme.shapes.large).background(c.surfaceContainerHighest), Alignment.Center) {
                                if (a.kind == Kind.Photo) AsyncImage(a.file, a.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                else Column(horizontalAlignment = Alignment.CenterHorizontally) { Ic(if (a.kind == Kind.Video) R.drawable.ic_videocam else R.drawable.ic_draft); Text(a.name, Modifier.padding(4.dp), style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                                Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp).clip(MaterialShapes.Cookie6Sided.toShape()).background(c.inverseSurface).clickable { model.attachments = model.attachments - a }, Alignment.Center) { Ic(R.drawable.ic_close, t(R.string.remove), Modifier.size(16.dp), c.inverseOnSurface) }
                            }
                        }
                    }
                }
            }
        }
        model.inline?.let { r ->
            if (!active) uz.messa.app.ui.bot.InlineResults(r, { field.clear(); model.sendInline(it) }) { b ->
                when (val ty = b.type) {
                    is TdApi.InlineQueryResultsButtonTypeWebApp -> model.botEvents.tryEmit(uz.messa.app.ui.bot.BotEvent.WebApp(model.inlineBotId, ty.url, keyboard = true))
                    is TdApi.InlineQueryResultsButtonTypeStartBot -> model.startInlineBot(ty.parameter)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
            if (active) HorizontalFloatingToolbar(
                true, Modifier.weight(1f), colors = toolbarColors, shape = RoundedCornerShape(32.dp), expandedShadowElevation = 3.dp,
                leadingContent = { if (locked) IcButton(R.drawable.ic_delete, t(R.string.cancel_2), tint = c.error) { stopRec(false) } },
            ) {
                if (recording) RecordingWave(recorder, model, Modifier.weight(if (locked) 1f else .55f))
                else Row(Modifier.weight(.55f).height(56.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(c.error)); Text(Fmt.duration(cam.sec), Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleMediumEmphasized, color = c.error)
                }
                if (!locked) Text(t(R.string.slide_to_cancel), Modifier.weight(.45f).graphicsLayer { translationX = slide.coerceAtMost(0f) * .4f; alpha = 1f + slide.coerceAtMost(0f) / 400f }, style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant, maxLines = 1)
            }
            else HorizontalFloatingToolbar(
                true, Modifier.weight(1f), colors = toolbarColors, shape = RoundedCornerShape(32.dp), expandedShadowElevation = 3.dp, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                leadingContent = {
                    val menu = model.botInfo?.menuButton
                    if (menu != null && model.botUserId != 0L && text.text.isEmpty()) IcButton(R.drawable.ic_auto_awesome, menu.text, tint = c.primary) { model.botEvents.tryEmit(uz.messa.app.ui.bot.BotEvent.WebApp(model.botUserId, menu.url, main = false)) }
                    else if (model.botInfo?.commands?.isNotEmpty() == true && text.text.isEmpty()) IcButton(R.drawable.ic_menu, t(R.string.bot_commands), tint = c.primary) { commands = true }
                    IcButton(R.drawable.ic_add, t(R.string.attach), enabled = model.editing == null) { sheet = true }
                },
                trailingContent = {
                    if (model.scheduled.isNotEmpty() && text.text.isEmpty()) IcButton(R.drawable.ic_schedule, t(R.string.scheduled_messages), tint = c.primary) { scheduledList = true }
                    if (model.keyboard != null) IcButton(R.drawable.ic_dialpad, t(R.string.bot_keyboard), tint = if (bot) c.primary else c.onSurfaceVariant) { bot = !bot; panel = false; if (bot) keyboard?.hide() }
                    IcButton(if (panel) R.drawable.ic_keyboard else R.drawable.ic_mood, t(R.string.emoji_and_stickers), tint = if (panel) c.primary else c.onSurfaceVariant) { panel = !panel; bot = false; if (panel) keyboard?.hide() else keyboard?.show() }
                },
            ) {
                val scroll = rememberScrollState()
                var layout by remember { mutableStateOf<(() -> TextLayoutResult?)?>(null) }
                androidx.compose.foundation.text.BasicTextField(
                    text, Modifier.weight(1f).heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 12.dp),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface),
                    scrollState = scroll, outputTransformation = field.hideOriginals, onTextLayout = { get -> layout = get },
                    lineLimits = TextFieldLineLimits.MultiLine(1, 7), cursorBrush = androidx.compose.ui.graphics.SolidColor(c.primary),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (settings.sendOnEnter) ImeAction.Send else ImeAction.Default),
                    onKeyboardAction = if (settings.sendOnEnter) androidx.compose.foundation.text.input.KeyboardActionHandler { if (text.text.isNotBlank()) doSend() } else null,
                    decorator = { inner -> Box { if (text.text.isEmpty()) Text(if (model.attachments.isEmpty()) t(R.string.message) else t(R.string.add_a_caption), color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge); inner(); FieldEmojis(field, layout, scroll) } },
                )
            }
            Spacer(Modifier.width(8.dp))
            // Asosiy tugma. Matn bo'lsa - yuborish. Bo'lmasa: bosish ovoz/video rejimini almashtiradi,
            // bosib turish yozadi; chapga surish bekor qiladi, yuqoriga surish qulflaydi
            val sendNow by rememberUpdatedState(canSend)
            val activeNow by rememberUpdatedState(active)
            val lockedNow by rememberUpdatedState(locked)
            val shape = rememberMorph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided, canSend || active)
            val big by animateFloatAsState(if (active && !locked) 1.35f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "fab")
            val fabSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
            val cancelPx = with(LocalDensity.current) { 120.dp.toPx() }
            val lockPx = with(LocalDensity.current) { 90.dp.toPx() }
            Box(
                Modifier.size(FloatingToolbarDefaults.ContainerSize).graphicsLayer { scaleX = big; scaleY = big; translationX = if (active && !locked) slide.coerceIn(-cancelPx, 0f) * .5f else 0f }
                    .clip(shape).background(if (active) c.error else c.primary).semantics { role = Role.Button; contentDescription = if (canSend) t(R.string.send) else if (mode == 0) t(R.string.record_voice) else t(R.string.round_video) }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            if (lockedNow) {
                                if (waitForUpOrCancellation() != null) { haptic.performHapticFeedback(HapticFeedbackType.Confirm); stopRec(true) }
                                return@awaitEachGesture
                            }
                            if (sendNow) {
                                // Bosib turish - yuborish menyusi (ovozsiz, rejalashtirish)
                                val tap = withTimeoutOrNull(400) { waitForUpOrCancellation() }
                                if (tap != null) { haptic.performHapticFeedback(HapticFeedbackType.Confirm); doSend() }
                                else if (model.editing == null) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); sendMenu = true; waitForUpOrCancellation() }
                                return@awaitEachGesture
                            }
                            val up = withTimeoutOrNull(220) { waitForUpOrCancellation() }
                            if (up != null || activeNow) { if (up != null) { mode = 1 - mode; haptic.performHapticFeedback(HapticFeedbackType.SegmentTick) }; return@awaitEachGesture }
                            if (!startRec()) return@awaitEachGesture
                            var total = Offset.Zero
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) { stopRec(true); return@awaitEachGesture }
                                total += ch.positionChange(); ch.consume()
                                slide = total.x
                                if (total.x < -cancelPx) { stopRec(false); return@awaitEachGesture }
                                if (total.y < -lockPx) { locked = true; slide = 0f; haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate); return@awaitEachGesture }
                            }
                            stopRec(false)
                        }
                    },
                Alignment.Center,
            ) {
                AnimatedContent(
                    when { model.editing != null -> 2; canSend || locked -> 1; active -> 3; mode == 1 -> 4; else -> 0 }, label = "fab",
                    transitionSpec = { (scaleIn(fabSpec) + fadeIn()).togetherWith(scaleOut() + fadeOut()) },
                ) { st -> Ic(when (st) { 2 -> R.drawable.ic_check; 1 -> R.drawable.ic_send_fill; 3 -> if (mode == 1) R.drawable.ic_videocam else R.drawable.ic_mic_fill; 4 -> R.drawable.ic_videocam; else -> R.drawable.ic_mic_fill }, null, tint = if (active) c.onError else c.onPrimary) }
            }
            SendMenu(sendMenu, model, { sendMenu = false }, { sendMenu = false; sendWith(silent = true) }, { sendMenu = false; schedule = true }, { sendMenu = false; sendWith(online = true) })
        }
        if (active && !locked) Row(Modifier.fillMaxWidth().padding(end = 24.dp), Arrangement.End) { Ic(R.drawable.ic_lock, t(R.string.slide_up_to_lock), Modifier.offset(y = (-96).dp).size(22.dp), c.onSurfaceVariant) }
        AnimatedVisibility(bot && model.keyboard != null) { Surface(color = c.surfaceContainer) { model.keyboard?.let { k -> BotKeyboard(k, model) { if (k.oneTime) bot = false } } } }
        AnimatedVisibility(panel) { Surface(color = c.surfaceContainer) { EmojiPanel(model, { e, id -> field.insert(e, id) }) } }
    }
    if (videoOn) androidx.compose.ui.window.Popup(
        // Oyna boshiga: aks holda ota-element (yozish joyi) burchagidan boshlanib pastga siljiydi
        popupPositionProvider = remember {
            object : androidx.compose.ui.window.PopupPositionProvider {
                override fun calculatePosition(anchorBounds: androidx.compose.ui.unit.IntRect, windowSize: androidx.compose.ui.unit.IntSize, layoutDirection: androidx.compose.ui.unit.LayoutDirection, popupContentSize: androidx.compose.ui.unit.IntSize) = androidx.compose.ui.unit.IntOffset.Zero
            }
        },
        properties = androidx.compose.ui.window.PopupProperties(focusable = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .6f)), Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Fmt.duration(cam.sec), Modifier.padding(bottom = 16.dp), style = MaterialTheme.typography.titleLargeEmphasized, color = Color.White)
                NoteCameraCircle(cam, 300.dp)
                // Qulflanganda barmoq qo'yib yuborilgan: tugmalar overlay ichida (pastdagi yozish tugmasini overlay yopadi)
                if (locked) Row(Modifier.padding(top = 32.dp), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton({ stopRec(false) }, IconButtonDefaults.shapes(), Modifier.size(56.dp)) { Ic(R.drawable.ic_delete, t(R.string.cancel_2)) }
                    androidx.compose.material3.FilledIconButton({ haptic.performHapticFeedback(HapticFeedbackType.Confirm); stopRec(true) }, IconButtonDefaults.shapes(), Modifier.size(80.dp)) { Ic(R.drawable.ic_send_fill, t(R.string.send), Modifier.size(34.dp)) }
                    FilledTonalIconButton({ cam.front = !cam.front; cam.bind(owner) {} }, IconButtonDefaults.shapes(), Modifier.size(56.dp)) { Ic(R.drawable.ic_swap_horiz, t(R.string.switch_camera)) }
                }
            }
        }
    }
    if (sheet) AttachSheet(model) { sheet = false }
    if (schedule) ScheduleDialog({ schedule = false }) { at -> schedule = false; sendWith(at = at) }
    if (scheduledList) ScheduledSheet(model) { scheduledList = false }
    if (commands) BotCommandsSheet(model.botInfo?.commands.orEmpty(), { commands = false }) { model.send("/$it"); commands = false }
}

@Composable
private fun BotCommandsSheet(list: Array<out TdApi.BotCommand>, close: () -> Unit, pick: (String) -> Unit) {
    androidx.compose.material3.ModalBottomSheet(close) {
        androidx.compose.foundation.lazy.LazyColumn(Modifier.padding(bottom = 24.dp)) {
            items(list.size) { i ->
                val cmd = list[i]
                Column(Modifier.fillMaxWidth().clickable { pick(cmd.command) }.padding(horizontal = 24.dp, vertical = 12.dp)) {
                    Text("/" + cmd.command, style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary)
                    if (cmd.description.isNotEmpty()) Text(cmd.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun BotKeyboard(k: TdApi.ReplyMarkupShowKeyboard, model: ChatModel, used: () -> Unit) {
    Column(Modifier.fillMaxWidth().heightIn(max = 320.dp).then(Modifier.verticalScroll(rememberScrollState())).padding(8.dp), Arrangement.spacedBy(4.dp)) {
        k.rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                row.forEach { b ->
                    val kind = when (b.type) {
                        is TdApi.KeyboardButtonTypeWebApp -> R.drawable.ic_auto_awesome
                        is TdApi.KeyboardButtonTypeRequestLocation -> R.drawable.ic_location_on
                        is TdApi.KeyboardButtonTypeRequestPhoneNumber -> R.drawable.ic_call
                        is TdApi.KeyboardButtonTypeRequestPoll -> R.drawable.ic_poll
                        is TdApi.KeyboardButtonTypeRequestUsers, is TdApi.KeyboardButtonTypeRequestChat -> R.drawable.ic_person
                        else -> null
                    }
                    uz.messa.app.ui.bot.BotButton({ Text(b.text, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, overflow = TextOverflow.Ellipsis) }, b.iconCustomEmojiId, b.style, kind, true, Modifier.weight(1f)) {
                        model.keyboardPress(b); if (b.type is TdApi.KeyboardButtonTypeText) used()
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingWave(r: VoiceRecorder, model: ChatModel, modifier: Modifier) {
    val levels = remember { mutableStateListOf<Float>() }
    var sec by remember { mutableIntStateOf(0) }
    val c = MaterialTheme.colorScheme
    LaunchedEffect(Unit) {
        var n = 0
        while (true) { levels.add(r.level()); if (levels.size > 48) levels.removeAt(0); sec = r.elapsed; if (n++ % 50 == 0) model.typing(TdApi.ChatActionRecordingVoiceNote()); delay(80) }
    }
    Row(modifier.height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(c.error))
        Text(Fmt.duration(sec), Modifier.padding(horizontal = 10.dp), style = MaterialTheme.typography.titleMediumEmphasized, color = c.error)
        Canvas(Modifier.weight(1f).height(36.dp).padding(end = 12.dp)) {
            val w = size.width / 48
            levels.forEachIndexed { i, v -> val h = (size.height * v).coerceAtLeast(4.dp.toPx()); drawRoundRect(c.primary, Offset((i + 48 - levels.size) * w, (size.height - h) / 2), Size(w * .6f, h), CornerRadius(w)) }
        }
    }
}

@Composable
private fun AttachSheet(model: ChatModel, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var poll by remember { mutableStateOf(false) }
    val nav = LocalNav.current
    fun add(uris: List<Uri>, file: Boolean) { scope.launch { val l = uris.mapNotNull { attach(context, it, file) }; if (l.size < uris.size) context.toast(t(R.string.some_files_couldn_t_be_read)); model.attachments = model.attachments + l; close() } }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { if (it.isNotEmpty()) add(it, false) }
    val docs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { if (it.isNotEmpty()) add(it, true) }
    var camPath by rememberSaveable { mutableStateOf("") }
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) { model.attachments = model.attachments + Attachment(File(camPath), Kind.Photo, "rasm.jpg"); close() } }
    var place by remember { mutableStateOf(false) }
    var contact by remember { mutableStateOf(false) }
    val loc = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (r.values.any { it }) place = true else { context.toast(t(R.string.location_permission_denied)); close() } }
    data class T(val name: String, val icon: Int, val shape: androidx.graphics.shapes.RoundedPolygon, val f: () -> Unit)
    val tiles = listOf(
        T(t(R.string.gallery), R.drawable.ic_image, MaterialShapes.Cookie9Sided) { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
        T(t(R.string.camera), R.drawable.ic_photo_camera, MaterialShapes.Clover4Leaf) {
            val f = File(context.cacheDir, "cam/${System.currentTimeMillis()}.jpg").apply { parentFile?.mkdirs() }
            camPath = f.path
            runCatching { cam.launch(FileProvider.getUriForFile(context, "uz.messa.app.files", f)) }.onFailure { context.toast(t(R.string.no_camera_found)) }
        },
        T(t(R.string.file), R.drawable.ic_draft, MaterialShapes.Cookie4Sided) { docs.launch(arrayOf("*/*")) },
        T(t(R.string.location_2), R.drawable.ic_location_on, MaterialShapes.Pill) { loc.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) },
        T(t(R.string.round_video), R.drawable.ic_videocam, MaterialShapes.Circle) { close(); nav.go(Route.VideoNote(model.chatId, model.topicId)) },
        T(t(R.string.rich_message_2), R.drawable.ic_auto_awesome, MaterialShapes.Flower) { close(); nav.go(Route.RichEditor(model.chatId, model.topicId)) },
        T(t(R.string.poll), R.drawable.ic_poll, MaterialShapes.Sunny) { poll = true },
        T(t(R.string.contact), R.drawable.ic_person, MaterialShapes.Cookie6Sided) { contact = true },
    )
    ModalBottomSheet(close) {
        LazyVerticalGrid(GridCells.Adaptive(96.dp), Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            items(tiles) { t ->
                Column(Modifier.clip(MaterialTheme.shapes.large).clickable(onClick = t.f).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(68.dp).clip(t.shape.toShape()).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) { Ic(t.icon, null, Modifier.size(30.dp), MaterialTheme.colorScheme.onPrimaryContainer) }
                    Text(t.name, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLargeEmphasized)
                }
            }
        }
    }
    if (poll) PollDialog({ poll = false }) { q, o, a, mu -> model.sendPoll(q, o, a, mu); poll = false; close() }
    if (place) LocationDialog({ place = false; close() }) { live ->
        place = false
        locate(context) { la, lo -> if (live > 0) model.sendLiveLocation(la, lo, live) else model.sendLocation(la, lo) }
        close()
    }
    if (contact) ContactPicker({ contact = false }) { u -> contact = false; model.sendContact(u); close() }
}

@SuppressLint("MissingPermission")
internal fun locate(context: Context, done: (Double, Double) -> Unit) {
    val lm = context.getSystemService(LocationManager::class.java)
    val p = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) } ?: return context.toast(t(R.string.location_services_are_off))
    runCatching {
        lm.getLastKnownLocation(p)?.takeIf { System.currentTimeMillis() - it.time < 120_000 }?.let { done(it.latitude, it.longitude); return }
        LocationManagerCompat.getCurrentLocation(lm, p, null as CancellationSignal?, ContextCompat.getMainExecutor(context)) { l -> if (l != null) done(l.latitude, l.longitude) else context.toast(t(R.string.couldn_t_determine_location)) }
    }.onFailure { context.toast(t(R.string.couldn_t_determine_location)) }
}

@Composable
internal fun PollDialog(close: () -> Unit, send: (String, List<String>, Boolean, Boolean) -> Unit) {
    var q by remember { mutableStateOf("") }
    val o = remember { mutableStateListOf("", "") }
    var anon by remember { mutableStateOf(true) }
    var multi by remember { mutableStateOf(false) }
    val valid = q.isNotBlank() && o.count { it.isNotBlank() } >= 2
    AlertDialog(
        close, icon = { Ic(R.drawable.ic_poll) }, title = { Text(t(R.string.poll)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(q, { q = it.take(255) }, Modifier.fillMaxWidth(), label = { Text(t(R.string.question)) }, shape = MaterialTheme.shapes.large)
                o.forEachIndexed { i, v -> OutlinedTextField(v, { o[i] = it.take(100); if (i == o.lastIndex && it.isNotEmpty() && o.size < 10) o.add("") }, Modifier.fillMaxWidth(), label = { Text("${i + 1}-variant") }, singleLine = true, shape = MaterialTheme.shapes.large) }
                Row(Modifier.clickable { anon = !anon }, verticalAlignment = Alignment.CenterVertically) { Checkbox(anon, { anon = it }); Text(t(R.string.anonymous)) }
                Row(Modifier.clickable { multi = !multi }, verticalAlignment = Alignment.CenterVertically) { Checkbox(multi, { multi = it }); Text(t(R.string.multiple_answers)) }
            }
        },
        confirmButton = { Button({ send(q.trim(), o.filter { it.isNotBlank() }.map { it.trim() }, anon, multi) }, ButtonDefaults.shapes(), enabled = valid) { Text(t(R.string.send)) } },
        dismissButton = { TextButton(close, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}

private val emojis: List<String> by lazy {
    val paint = Paint()
    val ranges = listOf(0x1F600..0x1F64F, 0x1F910..0x1F92F, 0x1F970..0x1F97A, 0x1F9D0..0x1F9D0, 0x1FAE0..0x1FAE8, 0x1F440..0x1F450, 0x1F90C..0x1F90F, 0x1FAF0..0x1FAF8, 0x1F466..0x1F478, 0x1F493..0x1F49F, 0x1F90D..0x1F90E, 0x1F9E1..0x1F9E1, 0x1F4A0..0x1F4AF, 0x1F525..0x1F525, 0x1F400..0x1F43F, 0x1F980..0x1F9AE, 0x1F330..0x1F37F, 0x1F950..0x1F96F, 0x1F380..0x1F393, 0x1F3A0..0x1F3CA, 0x1F680..0x1F6A2, 0x1F4A9..0x1F4AC, 0x1F4B0..0x1F4FC, 0x1F30D..0x1F320)
    (listOf("❤️", "👍", "👎", "🙏", "👏", "🔥", "🎉", "😂", "🥰", "😢", "😱", "💯", "✅", "⭐", "⚡", "☀️", "☕", "✈️", "⚽") + ranges.flatMap { r -> r.map { String(Character.toChars(it)) } }).distinct().filter { paint.hasGlyph(it) }
}

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun EmojiPanel(model: ChatModel, onEmoji: (String, Long) -> Unit) {
    val context = LocalContext.current
    val app = LocalContext.current.messa
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth().height(320.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            listOf(t(R.string.emoji) to R.drawable.ic_emoji_emotions, t(R.string.stickers) to R.drawable.ic_sticker, "GIF" to R.drawable.ic_gif_box).forEachIndexed { i, (t, ic) ->
                ToggleButton(tab == i, { tab = i }, Modifier.weight(1f), icon = { Ic(ic, null, Modifier.size(20.dp)) }, shapes = when (i) { 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes(); 2 -> ButtonGroupDefaults.connectedTrailingButtonShapes(); else -> ButtonGroupDefaults.connectedMiddleButtonShapes() }) { Text(t) }
            }
        }
        when (tab) {
            0 -> {
                val sets by produceState<List<TdApi.StickerSetInfo>>(emptyList()) { value = app.td.tryOrNull(TdApi.GetInstalledStickerSets(TdApi.StickerTypeCustomEmoji()))?.sets?.toList().orEmpty() }
                var set by remember { mutableStateOf(0L) }
                val list by produceState<List<TdApi.Sticker>?>(null, set) { value = null; if (set != 0L) value = app.td.tryOrNull(TdApi.GetStickerSet(set))?.stickers?.toList().orEmpty() }
                // Premium'siz faqat "Saqlangan xabarlar"da jonli yuboriladi
                val allowed = app.store.me?.isPremium == true || model.chat?.let { model.store.isSelf(it) } == true
                if (sets.isNotEmpty()) LazyRow(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { SetChip(set == 0L, { set = 0 }) { Ic(R.drawable.ic_emoji_emotions) } }
                    items(sets, { it.id }) { s -> SetChip(set == s.id, { set = s.id }) { s.covers.firstOrNull()?.let { StickerView(it, Modifier.size(30.dp), animate = false, tint = if (s.needsRepainting) MaterialTheme.colorScheme.primary else null, px = 100) } } }
                }
                if (set == 0L) LazyVerticalGrid(GridCells.Adaptive(46.dp), Modifier.fillMaxSize().padding(horizontal = 8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(emojis) { e -> Box(Modifier.aspectRatio(1f).clip(MaterialTheme.shapes.medium).clickable { onEmoji(e, 0) }, Alignment.Center) { Text(e, fontSize = 26.sp, lineHeight = 32.sp) } }
                } else if (list == null) Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingIndicator() }
                else LazyVerticalGrid(GridCells.Adaptive(52.dp), Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                    items(list.orEmpty(), { it.sticker.id }) { s ->
                        val full = s.fullType as? TdApi.StickerFullTypeCustomEmoji
                        Box(Modifier.aspectRatio(1f).clip(MaterialTheme.shapes.medium).clickable {
                            if (!allowed) context.toast(t(R.string.telegram_premium_is_required_to_send_cus))
                            onEmoji(s.emoji, if (allowed) full?.customEmojiId ?: 0 else 0)
                        }.padding(6.dp)) { StickerView(s, Modifier.fillMaxSize(), animate = LocalSettings.current.autoplay, tint = if (full?.needsRepainting == true) MaterialTheme.colorScheme.primary else null, px = 100) }
                    }
                }
            }
            1 -> {
                var q by rememberSaveable { mutableStateOf("") }
                var trend by rememberSaveable { mutableStateOf(false) }
                var openSet by remember { mutableStateOf<Long?>(null) }
                openSet?.let { id -> StickerSetSheet(SetRequest.Id(id), { model.sendSticker(it) }) { openSet = null } }
                PanelSearch(q, t(R.string.search_stickers)) { q = it }
                if (q.isNotEmpty() || trend) { StickerSearch(q, model) { openSet = it }; return@Column }
                val sets by produceState<List<TdApi.StickerSetInfo>?>(null) { value = app.td.tryOrNull(TdApi.GetInstalledStickerSets(TdApi.StickerTypeRegular()))?.sets?.toList().orEmpty() }
                var set by remember { mutableStateOf(0L) }
                val stickers by produceState<List<TdApi.Sticker>?>(null, set) {
                    value = null
                    value = if (set == 0L) (app.td.tryOrNull(TdApi.GetFavoriteStickers())?.stickers.orEmpty().toList() + app.td.tryOrNull(TdApi.GetRecentStickers(false))?.stickers.orEmpty().toList()).distinctBy { it.sticker.id }
                    else app.td.tryOrNull(TdApi.GetStickerSet(set))?.stickers?.toList().orEmpty()
                }
                LazyRow(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { SetChip(trend, { trend = true }) { Ic(R.drawable.ic_trending_up) } }
                    item { SetChip(set == 0L, { set = 0 }) { Ic(R.drawable.ic_history) } }
                    items(sets.orEmpty(), { it.id }) { s -> SetChip(set == s.id, { set = s.id }) { (s.covers.firstOrNull()?.thumbnail?.file ?: s.covers.firstOrNull()?.sticker)?.let { TdImage(it, null, Modifier.size(30.dp), ContentScale.Fit) } } }
                }
                val st = stickers
                if (st == null) Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingIndicator() }
                else if (st.isEmpty()) Box(Modifier.fillMaxSize(), Alignment.Center) { Text(t(R.string.no_stickers), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                else LazyVerticalGrid(GridCells.Adaptive(76.dp), Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                    items(st, { it.sticker.id }) { s -> Box(Modifier.aspectRatio(1f).clip(MaterialTheme.shapes.large).combinedClickable(onLongClick = { if (s.setId != 0L) openSet = s.setId }) { model.sendSticker(s) }.padding(6.dp)) { StickerView(s, Modifier.fillMaxSize(), animate = false) } }
                }
            }
            else -> {
                var q by rememberSaveable { mutableStateOf("") }
                PanelSearch(q, t(R.string.search_gifs)) { q = it }
                if (q.isNotBlank()) { GifSearch(q, model); return@Column }
                val gifs by produceState<List<TdApi.Animation>?>(null) { value = app.td.tryOrNull(TdApi.GetSavedAnimations())?.animations?.toList().orEmpty() }
                val g = gifs
                if (g == null) Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingIndicator() }
                else if (g.isEmpty()) Box(Modifier.fillMaxSize(), Alignment.Center) { Text(t(R.string.no_saved_gifs), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                else LazyVerticalGrid(GridCells.Adaptive(120.dp), Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(g, { it.animation.id }) { x -> TdImage(x.thumbnail?.file?.takeIf { x.thumbnail?.format !is TdApi.ThumbnailFormatMpeg4 }, x.minithumbnail, Modifier.aspectRatio(1.2f).clip(MaterialTheme.shapes.large).clickable { model.sendGif(x) }) }
                }
            }
        }
    }
}

/** Maydondagi custom emojilar ustma-ust chiziladi. */
@Composable
private fun FieldEmojis(field: EmojiField, layout: (() -> TextLayoutResult?)?, scroll: ScrollState) {
    val density = LocalDensity.current
    val spans = field.spans
    if (spans.isEmpty()) return
    val res = layout?.invoke() ?: return
    Box(Modifier.clipToBounds()) {
        spans.forEach { s ->
            if (s.end > res.layoutInput.text.length) return@forEach
            val r = res.getPathForRange(s.offset, s.end).getBounds()
            if (r.width <= 0f) return@forEach
            val side = minOf(r.width, r.height)
            CustomEmoji(s.id, Modifier.offset { IntOffset((r.center.x - side / 2).roundToInt(), (r.center.y - side / 2).roundToInt() - scroll.value) }.size(with(density) { side.toDp() }))
        }
    }
}

@Composable
private fun SetChip(sel: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.size(44.dp).clip(if (sel) MaterialShapes.Cookie4Sided.toShape() else MaterialTheme.shapes.large).background(if (sel) c.secondaryContainer else Color.Transparent).clickable(onClick = onClick), Alignment.Center) { content() }
}
