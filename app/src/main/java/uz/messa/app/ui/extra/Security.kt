package uz.messa.app.ui.extra

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import uz.messa.app.ui.common.rememberMorph
import kotlin.math.PI
import kotlin.math.sin
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.data.Settings
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.TdException
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SectionTitle
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.settings.Page
import uz.messa.app.ui.theme.LocalSettings
import java.security.MessageDigest
import kotlin.math.roundToInt

/** Ilova qulfi: PIN xeshi Settings'da, qulf holati xotirada. */
object AppLock {
    /** Sovuq ishga tushishda PIN bo'lsa - qulflangan. */
    val locked = MutableStateFlow(true)
    private var stoppedAt = 0L

    fun hash(pin: String): String = MessageDigest.getInstance("SHA-256").digest("messa-lock:$pin".toByteArray()).joinToString("") { "%02x".format(it) }

    /** Qo'lda qulflash (chatlar tepasidagi qulf tugmasi). PIN yo'q bo'lsa hech narsa qilmaydi. */
    fun lock(s: Settings) { if (s.passcode.isNotEmpty()) locked.value = true }

    fun onStop() { stoppedAt = SystemClock.elapsedRealtime() }

    /** Faqat qulflaydi; ochish - to'g'ri PIN orqali. PIN yo'qligida [locked] e'tiborga olinmaydi. */
    fun onStart(s: Settings) {
        if (s.passcode.isNotEmpty() && stoppedAt != 0L && SystemClock.elapsedRealtime() - stoppedAt >= s.lockAfter * 1000L) locked.value = true
    }
}

private enum class Pin { Typing, Wrong, Right }

/**
 * PIN klaviaturasi: 4 raqam. Har raqamda nuqta shaklga aylanib sakraydi, qulf belgisi aylanadi; xatoda qizarib silkinadi,
 * to'g'ri bo'lsa nuqtalar to'lqinlanib qulf ochiladi. Shakl faqat o'ringa bog'liq: qaysi raqam terilgani bilinmaydi.
 */
@Composable
fun PinPad(title: String, subtitle: String? = null, error: String? = null, check: (String) -> Boolean = { true }, onDone: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var phase by remember { mutableStateOf(Pin.Typing) }
    var failed by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    val wave = remember { Animatable(0f) }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    fun press(d: String) {
        if (pin.length >= 4 || phase != Pin.Typing) return
        haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap)
        failed = false; pin += d
        if (pin.length < 4) return
        val full = pin; val ok = check(full)
        scope.launch {
            delay(140) // oxirgi nuqta ko'rinib ulgursin
            if (ok) {
                phase = Pin.Right; haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                wave.animateTo(1f, tween(320)); onDone(full); pin = ""; wave.snapTo(0f)
            } else {
                phase = Pin.Wrong; failed = true; haptic.performHapticFeedback(HapticFeedbackType.Reject)
                for (x in listOf(24f, -24f, 16f, -16f, 8f, 0f)) shake.animateTo(x, tween(50))
                // Nuqtalar oxiridan boshlab bittadan yo'qoladi
                while (pin.isNotEmpty()) { pin = pin.dropLast(1); delay(45) }
            }
            phase = Pin.Typing
        }
    }
    val badge by animateColorAsState(if (phase == Pin.Wrong) c.errorContainer else if (phase == Pin.Right) c.primary else c.primaryContainer, motion.fastEffectsSpec(), label = "badge")
    val ink = if (phase == Pin.Wrong) c.onErrorContainer else if (phase == Pin.Right) c.onPrimary else c.onPrimaryContainer
    val turn by animateFloatAsState(pin.length * 40f, motion.defaultSpatialSpec(), label = "turn")
    val grow by animateFloatAsState(if (phase == Pin.Right) 1.18f else 1f + pin.length * .02f, motion.fastSpatialSpec(), label = "grow")
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Box(Modifier.size(88.dp).graphicsLayer { scaleX = grow; scaleY = grow }, Alignment.Center) {
            Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = turn }.clip(rememberMorph(MaterialShapes.Cookie9Sided, MaterialShapes.Sunny, phase == Pin.Right)).background(badge))
            Ic(if (phase == Pin.Right) R.drawable.ic_lock_open else R.drawable.ic_lock_fill, null, Modifier.size(40.dp), ink)
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
        if (subtitle != null) Text(subtitle, Modifier.padding(top = 6.dp), color = c.onSurfaceVariant, textAlign = TextAlign.Center)
        Row(Modifier.padding(top = 24.dp).offset { IntOffset(shake.value.roundToInt(), 0) }, Arrangement.spacedBy(8.dp)) {
            repeat(4) { i -> PinDot(i, i < pin.length, phase == Pin.Wrong) { wave.value } }
        }
        // Joy oldindan band: xato matni chiqqanda klaviatura siljimaydi
        Box(Modifier.height(36.dp), Alignment.Center) { androidx.compose.animation.AnimatedVisibility(failed && error != null) { Text(error.orEmpty(), color = c.error, style = MaterialTheme.typography.bodyMediumEmphasized) } }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "<").chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    row.forEach { k ->
                        when (k) {
                            "" -> Spacer(Modifier.size(76.dp))
                            "<" -> PinKey({ if (phase == Pin.Typing && pin.isNotEmpty()) { haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap); pin = pin.dropLast(1) } }, plain = true) { Ic(R.drawable.ic_arrow_back, t(R.string.delete)) }
                            else -> PinKey({ press(k) }) { Text(k, style = MaterialTheme.typography.headlineMediumEmphasized) }
                        }
                    }
                }
            }
        }
    }
}

private val DOTS = listOf(MaterialShapes.Cookie4Sided, MaterialShapes.Sunny, MaterialShapes.Clover4Leaf, MaterialShapes.Cookie6Sided)

@Composable
private fun PinDot(i: Int, on: Boolean, wrong: Boolean, wave: () -> Float) {
    val c = MaterialTheme.colorScheme
    val pop by animateFloatAsState(if (on) 1f else .42f, if (on) spring(dampingRatio = .4f, stiffness = 500f) else MaterialTheme.motionScheme.fastSpatialSpec(), label = "pop")
    val spin by animateFloatAsState(if (on) 0f else -120f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "spin")
    val color by animateColorAsState(if (!on) c.outlineVariant else if (wrong) c.error else c.primary, MaterialTheme.motionScheme.fastEffectsSpec(), label = "dot")
    Box(
        Modifier.size(32.dp).graphicsLayer {
            // To'lqin nuqtalar bo'ylab chapdan o'ngga o'tadi
            val p = ((wave() * 2.2f - i * .4f)).coerceIn(0f, 1f)
            translationY = -sin(p * PI.toFloat()) * 14.dp.toPx(); scaleX = pop; scaleY = pop; rotationZ = spin
        }.clip(rememberMorph(MaterialShapes.Circle, DOTS[i], on)).background(color),
    )
}

/** Raqam tugmasi: bosilganda doiradan gulga aylanib kichrayadi, tez bosilsa ham ko'rinib ulguradi. */
@Composable
private fun PinKey(click: () -> Unit, plain: Boolean = false, content: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    var down by remember { mutableStateOf(false) }
    LaunchedEffect(source) { source.interactions.collectLatest { if (it is PressInteraction.Press) down = true else { delay(110); down = false } } }
    val scale by animateFloatAsState(if (down) .9f else 1f, spring(dampingRatio = .45f, stiffness = 700f), label = "key")
    val bg by animateColorAsState(if (down) c.secondaryContainer else if (plain) c.surface.copy(alpha = 0f) else c.surfaceContainerHigh, MaterialTheme.motionScheme.fastEffectsSpec(), label = "keyColor")
    Box(
        Modifier.size(76.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(rememberMorph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided, down)).background(bg)
            .clickable(source, null, role = androidx.compose.ui.semantics.Role.Button, onClick = click), Alignment.Center,
    ) { content() }
}

/** Qulf ekrani: to'g'ri PIN kiritilguncha ilovani yopib turadi. */
@Composable
fun LockScreen() {
    val s = LocalSettings.current
    Surface(Modifier.fillMaxSize()) {
        PinPad(t(R.string.enter_passcode), error = t(R.string.wrong_passcode), check = { AppLock.hash(it) == s.passcode }) { AppLock.locked.value = false }
    }
}

/** Sozlamalar: PIN o'rnatish/o'zgartirish/o'chirish va avto-qulflash vaqti. */
@Composable
fun PasscodeScreen() {
    val app = LocalContext.current.messa
    val s = LocalSettings.current
    // 0 - ko'rish, 1 - yangi PIN, 2 - tasdiqlash, 3 - o'chirish uchun eski PIN
    var step by remember { mutableIntStateOf(0) }
    var first by remember { mutableStateOf("") }
    when (step) {
        1 -> { PinPad(t(R.string.new_passcode), t(R.string.passcode_hint)) { first = it; step = 2 }; return }
        2 -> { PinPad(t(R.string.repeat_passcode), error = t(R.string.passcodes_differ), check = { it == first }) { p -> app.prefs.update { x -> x.copy(passcode = AppLock.hash(p)) }; AppLock.locked.value = false; step = 0 }; return }
        3 -> { PinPad(t(R.string.enter_passcode), error = t(R.string.wrong_passcode), check = { AppLock.hash(it) == s.passcode }) { app.prefs.update { x -> x.copy(passcode = "") }; step = 0 }; return }
    }
    Page(t(R.string.passcode_lock)) {
        uz.messa.app.ui.common.Note(t(R.string.passcode_about))
        val on = s.passcode.isNotEmpty()
        SegmentedGroup(buildList {
            add(Row3(t(R.string.passcode_lock), if (on) t(R.string.on) else t(R.string.off), R.drawable.ic_lock, checked = on) { if (on) step = 3 else step = 1 })
            if (on) add(Row3(t(R.string.change_passcode), icon = R.drawable.ic_key) { step = 1 })
        })
        if (on) {
            SectionTitle(t(R.string.auto_lock))
            val opts = listOf(0 to t(R.string.immediately), 60 to t(R.string.after_1_min), 300 to t(R.string.after_5_min), 3600 to t(R.string.after_1_hour))
            SegmentedGroup(opts.map { (sec, label) -> Row3(label, checked = s.lockAfter == sec) { app.prefs.update { it.copy(lockAfter = sec) } } })
        }
    }
}

/** Ikki bosqichli tekshiruv: bulutli parol, maslahat va tiklash email'i. */
@Composable
fun TwoStepScreen() {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    var v by remember { mutableIntStateOf(0) }
    val state by produceState<TdApi.PasswordState?>(null, v) { value = app.td.tryOrNull(TdApi.GetPasswordState()) }
    // 0 - ko'rinish, 1 - parol o'rnatish/o'zgartirish, 2 - email, 3 - o'chirish, 4 - tiklash kodi
    var mode by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    fun run(f: TdApi.Function<*>, ok: String) {
        busy = true
        scope.launch { try { app.td.send(f); context.toast(ok); mode = 0; v++ } catch (e: TdException) { context.toast(e.message.orEmpty()) } finally { busy = false } }
    }
    Page(t(R.string.two_step)) {
        val st = state
        if (st == null) { Box(Modifier.fillMaxWidth().height(200.dp), Alignment.Center) { LoadingIndicator() }; return@Page }
        uz.messa.app.ui.common.Note(t(R.string.two_step_about))
        val pending = st.recoveryEmailAddressCodeInfo
        if (pending != null) {
            // Email tasdiqlash kodi kutilmoqda
            var code by remember { mutableStateOf("") }
            SectionTitle(t(R.string.confirm_email))
            Text(t(R.string.code_sent_to, pending.emailAddressPattern), Modifier.padding(horizontal = 16.dp))
            OutlinedTextField(code, { code = it.filter(Char::isDigit).take(8) }, Modifier.fillMaxWidth().padding(16.dp), label = { Text(t(R.string.code)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = MaterialTheme.shapes.large)
            Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                Button({ run(TdApi.CheckRecoveryEmailAddressCode(code), t(R.string.done)) }, shapes = ButtonDefaults.shapes(), enabled = code.isNotEmpty() && !busy) { Text(t(R.string.confirm)) }
                TextButton({ run(TdApi.ResendRecoveryEmailAddressCode(), t(R.string.code_resent)) }, shapes = ButtonDefaults.shapes()) { Text(t(R.string.resend)) }
            }
            return@Page
        }
        if (mode == 0) {
            SegmentedGroup(buildList {
                if (!st.hasPassword) add(Row3(t(R.string.set_password), icon = R.drawable.ic_key) { mode = 1 })
                else {
                    add(Row3(t(R.string.change_password), st.passwordHint.ifEmpty { null }?.let { t(R.string.hint_x, it) }, R.drawable.ic_key) { mode = 1 })
                    add(Row3(t(R.string.recovery_email), if (st.hasRecoveryEmailAddress) t(R.string.set) else t(R.string.not_set), R.drawable.ic_alternate_email) { mode = 2 })
                    if (st.hasRecoveryEmailAddress) add(Row3(t(R.string.forgot_password), icon = R.drawable.ic_info) {
                        scope.launch { try { app.td.send(TdApi.RequestPasswordRecovery()); mode = 4 } catch (e: TdException) { context.toast(e.message.orEmpty()) } }
                    })
                    add(Row3(t(R.string.disable_password), icon = R.drawable.ic_lock_open, danger = true) { mode = 3 })
                }
            })
            return@Page
        }
        var old by remember(mode) { mutableStateOf("") }
        var pw by remember(mode) { mutableStateOf("") }
        var pw2 by remember(mode) { mutableStateOf("") }
        var hint by remember(mode) { mutableStateOf("") }
        var email by remember(mode) { mutableStateOf("") }
        var code by remember(mode) { mutableStateOf("") }
        @Composable fun field(v: String, label: String, secret: Boolean = true, kb: KeyboardType = KeyboardType.Password, set: (String) -> Unit) =
            OutlinedTextField(v, set, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), label = { Text(label) }, singleLine = true, shape = MaterialTheme.shapes.large,
                visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None, keyboardOptions = KeyboardOptions(keyboardType = kb))
        Spacer(Modifier.height(8.dp))
        when (mode) {
            1 -> {
                if (st.hasPassword) field(old, t(R.string.current_password)) { old = it }
                field(pw, t(R.string.new_password)) { pw = it }
                field(pw2, t(R.string.repeat_password)) { pw2 = it }
                field(hint, t(R.string.password_hint), secret = false, kb = KeyboardType.Text) { hint = it }
                if (!st.hasPassword) field(email, t(R.string.recovery_email_optional), secret = false, kb = KeyboardType.Email) { email = it }
                if (pw2.isNotEmpty() && pw != pw2) Text(t(R.string.passwords_differ), Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
                Actions(busy, pw.isNotEmpty() && pw == pw2, { mode = 0 }) { run(TdApi.SetPassword(old, pw, hint, email.isNotBlank(), email.trim()), t(R.string.password_saved)) }
            }
            2 -> {
                field(old, t(R.string.current_password)) { old = it }
                field(email, t(R.string.recovery_email), secret = false, kb = KeyboardType.Email) { email = it }
                Actions(busy, old.isNotEmpty() && email.contains('@'), { mode = 0 }) { run(TdApi.SetRecoveryEmailAddress(old, email.trim()), t(R.string.done)) }
            }
            3 -> {
                field(old, t(R.string.current_password)) { old = it }
                Actions(busy, old.isNotEmpty(), { mode = 0 }, danger = true) { run(TdApi.SetPassword(old, "", "", false, ""), t(R.string.password_disabled)) }
            }
            4 -> {
                field(code, t(R.string.code_from_email), secret = false, kb = KeyboardType.Number) { code = it }
                field(pw, t(R.string.new_password_optional)) { pw = it }
                Actions(busy, code.isNotEmpty(), { mode = 0 }) { run(TdApi.RecoverPassword(code, pw, ""), t(R.string.password_saved)) }
            }
        }
    }
}

@Composable
private fun Actions(busy: Boolean, enabled: Boolean, cancel: () -> Unit, danger: Boolean = false, ok: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp, Alignment.End)) {
        TextButton(cancel, shapes = ButtonDefaults.shapes()) { Text(t(R.string.cancel)) }
        Button(ok, shapes = ButtonDefaults.shapes(), enabled = enabled && !busy, colors = if (danger) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError) else ButtonDefaults.buttonColors()) {
            if (busy) LoadingIndicator(Modifier.size(24.dp)) else Text(t(R.string.save))
        }
    }
}
