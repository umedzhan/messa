package uz.messa.app.ui.extra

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

    fun onStop() { stoppedAt = SystemClock.elapsedRealtime() }

    /** Faqat qulflaydi; ochish - to'g'ri PIN orqali. PIN yo'qligida [locked] e'tiborga olinmaydi. */
    fun onStart(s: Settings) {
        if (s.passcode.isNotEmpty() && stoppedAt != 0L && SystemClock.elapsedRealtime() - stoppedAt >= s.lockAfter * 1000L) locked.value = true
    }
}

/** PIN klaviaturasi: 4 raqam; xato bo'lsa silkinadi. */
@Composable
fun PinPad(title: String, subtitle: String? = null, error: String? = null, onDone: (String) -> Boolean) {
    var pin by remember { mutableStateOf("") }
    val shake = remember { Animatable(0f) }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var err by remember { mutableStateOf(error) }
    fun press(d: String) {
        if (pin.length >= 4) return
        pin += d
        if (pin.length == 4) {
            val ok = onDone(pin)
            if (!ok) {
                haptic.performHapticFeedback(HapticFeedbackType.Reject)
                err = error
                scope.launch { for (x in listOf(24f, -24f, 16f, -16f, 8f, 0f)) shake.animateTo(x, MaterialTheme_motion) ; pin = "" }
            } else pin = ""
        }
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Box(Modifier.size(88.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) { Ic(R.drawable.ic_lock_fill, null, Modifier.size(40.dp), MaterialTheme.colorScheme.onPrimaryContainer) }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
        if (subtitle != null) Text(subtitle, Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Row(Modifier.padding(vertical = 28.dp).offset { IntOffset(shake.value.roundToInt(), 0) }, Arrangement.spacedBy(18.dp)) {
            repeat(4) { i ->
                val on = i < pin.length
                Box(Modifier.size(18.dp).clip(if (on) MaterialShapes.Cookie4Sided.toShape() else CircleShape).background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest))
            }
        }
        if (err != null && pin.isEmpty() && shake.value != 0f) Text(err!!, color = MaterialTheme.colorScheme.error)
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "<")
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            keys.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    row.forEach { k ->
                        when (k) {
                            "" -> Spacer(Modifier.size(76.dp))
                            "<" -> Surface({ if (pin.isNotEmpty()) pin = pin.dropLast(1) }, Modifier.size(76.dp), shape = CircleShape, color = androidx.compose.ui.graphics.Color.Transparent) { Box(contentAlignment = Alignment.Center) { Ic(R.drawable.ic_arrow_back, t(R.string.delete)) } }
                            else -> Surface({ haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap); press(k) }, Modifier.size(76.dp), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                Box(contentAlignment = Alignment.Center) { Text(k, style = MaterialTheme.typography.headlineMediumEmphasized) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val MaterialTheme_motion = androidx.compose.animation.core.tween<Float>(45)

/** Qulf ekrani: to'g'ri PIN kiritilguncha ilovani yopib turadi. */
@Composable
fun LockScreen() {
    val s = LocalSettings.current
    Surface(Modifier.fillMaxSize()) {
        PinPad(t(R.string.enter_passcode), error = t(R.string.wrong_passcode)) { pin -> (AppLock.hash(pin) == s.passcode).also { if (it) AppLock.locked.value = false } }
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
        1 -> { PinPad(t(R.string.new_passcode), t(R.string.passcode_hint)) { first = it; step = 2; true }; return }
        2 -> { PinPad(t(R.string.repeat_passcode), error = t(R.string.passcodes_differ)) { p -> (p == first).also { ok -> if (ok) { app.prefs.update { x -> x.copy(passcode = AppLock.hash(p)) }; AppLock.locked.value = false; step = 0 } } }; return }
        3 -> { PinPad(t(R.string.enter_passcode), error = t(R.string.wrong_passcode)) { p -> (AppLock.hash(p) == s.passcode).also { ok -> if (ok) { app.prefs.update { x -> x.copy(passcode = "") }; step = 0 } } }; return }
    }
    Page(t(R.string.passcode_lock)) {
        Text(t(R.string.passcode_about), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        Text(t(R.string.two_step_about), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        val pending = st.recoveryEmailAddressCodeInfo
        if (pending != null) {
            // Email tasdiqlash kodi kutilmoqda
            var code by remember { mutableStateOf("") }
            SectionTitle(t(R.string.confirm_email))
            Text(t(R.string.code_sent_to, pending.emailAddressPattern), Modifier.padding(horizontal = 24.dp))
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
                if (pw2.isNotEmpty() && pw != pw2) Text(t(R.string.passwords_differ), Modifier.padding(horizontal = 24.dp), color = MaterialTheme.colorScheme.error)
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
