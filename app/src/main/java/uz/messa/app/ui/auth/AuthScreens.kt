package uz.messa.app.ui.auth

import uz.messa.app.i18n.t
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecureTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.BuildConfig
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.Td
import uz.messa.app.td.TdException
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.LoadingBox

fun humanError(e: Throwable): String {
    val m = e.message.orEmpty()
    return when {
        m.startsWith("PHONE_NUMBER_INVALID") -> t(R.string.invalid_phone_number)
        m.startsWith("PHONE_CODE_INVALID") -> t(R.string.invalid_code)
        m.startsWith("PHONE_CODE_EXPIRED") -> t(R.string.the_code_has_expired_request_a_new_one)
        m.startsWith("PASSWORD_HASH_INVALID") -> t(R.string.wrong_password)
        m.startsWith("PHONE_NUMBER_BANNED") -> t(R.string.this_number_is_banned_by_telegram)
        m.startsWith("API_ID_INVALID") || m.contains("api_id") -> t(R.string.api_id_or_api_hash_is_invalid)
        m.startsWith("Too Many Requests") || m.startsWith("FLOOD") -> t(R.string.too_many_attempts_try_again_later_x, m)
        else -> m
    }
}

@Composable
fun AuthFlow(state: TdApi.AuthorizationState?) {
    Surface(Modifier.fillMaxSize()) {
        val stage: Int = when (state) {
            null, is TdApi.AuthorizationStateWaitTdlibParameters -> 0
            is TdApi.AuthorizationStateWaitPhoneNumber -> 1
            is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> 2
            is TdApi.AuthorizationStateWaitCode -> 3
            is TdApi.AuthorizationStateWaitPassword -> 4
            is TdApi.AuthorizationStateWaitRegistration -> 5
            is TdApi.AuthorizationStateWaitEmailAddress -> 6
            is TdApi.AuthorizationStateWaitEmailCode -> 7
            is TdApi.AuthorizationStateWaitPremiumPurchase -> 8
            else -> 0
        }
        AnimatedContent(stage, label = "auth") { s ->
            when (s) {
                1 -> PhoneScreen()
                2 -> QrScreen((state as? TdApi.AuthorizationStateWaitOtherDeviceConfirmation)?.link.orEmpty())
                3 -> (state as? TdApi.AuthorizationStateWaitCode)?.let { CodeScreen(it.codeInfo) }
                4 -> (state as? TdApi.AuthorizationStateWaitPassword)?.let { PasswordScreen(it) }
                5 -> RegisterScreen()
                6 -> EmailScreen()
                7 -> EmailCodeScreen((state as? TdApi.AuthorizationStateWaitEmailCode)?.codeInfo)
                8 -> AuthScaffold(R.drawable.ic_error, t(R.string.premium_required), t(R.string.telegram_requires_a_premium_purchase_in)) {}
                else -> LoadingBox()
            }
        }
    }
}

@Composable
private fun AuthScaffold(icon: Int, title: String, text: String, content: @Composable ColumnScope.() -> Unit) {
    val t = rememberInfiniteTransition(label = "hero")
    val angle by t.animateFloat(0f, 360f, infiniteRepeatable(tween(24000, easing = LinearEasing), RepeatMode.Restart), label = "angle")
    Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), Alignment.Center) {
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(144.dp), Alignment.Center) {
                Box(Modifier.fillMaxSize().rotate(angle).clip(MaterialShapes.Cookie9Sided.toShape()).background(MaterialTheme.colorScheme.primaryContainer))
                Ic(icon, null, Modifier.size(64.dp), MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text(title, style = MaterialTheme.typography.displaySmallEmphasized, textAlign = TextAlign.Center)
            Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            content()
            // Yangi hisob qo'shilayotgan bo'lsa - bekor qilib avvalgisiga qaytish
            val td = androidx.compose.ui.platform.LocalContext.current.messa.td
            val accounts by td.accounts.collectAsState()
            if (accounts.size > 1) androidx.compose.material3.TextButton({ td.cancelAdding() }, ButtonDefaults.shapes()) { Text(uz.messa.app.i18n.t(R.string.cancel_adding_account)) }
        }
    }
}

@Composable
private fun BigButton(text: String, busy: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val h = ButtonDefaults.MediumContainerHeight
    Button(
        onClick, ButtonDefaults.shapesFor(h), Modifier.fillMaxWidth().height(h), enabled = enabled && !busy,
        contentPadding = ButtonDefaults.contentPaddingFor(h),
    ) {
        if (busy) LoadingIndicator(Modifier.size(32.dp), MaterialTheme.colorScheme.onSurface)
        else Text(text, style = ButtonDefaults.textStyleFor(h))
    }
}

@Composable
private fun ErrorText(e: String?) = AnimatedVisibility(e != null) {
    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Text(e.orEmpty(), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onErrorContainer)
    }
}

/** Umumiy "so'rov yuborish" holati: band, xato. */
private class Req(val td: Td, val launch: (suspend () -> Unit) -> Unit) {
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    fun run(fn: TdApi.Function<*>, done: () -> Unit = {}) {
        if (busy) return
        busy = true; error = null
        launch { try { td.send(fn); done() } catch (e: TdException) { error = humanError(e) } finally { busy = false } }
    }
}

@Composable
private fun rememberReq(): Req {
    val td = LocalContext.current.messa.td
    val scope = rememberCoroutineScope()
    return remember { Req(td) { b -> scope.launch { b() } } }
}

@Composable
fun ApiKeysScreen() {
    val app = LocalContext.current.messa
    val uri = LocalUriHandler.current
    var id by rememberSaveable { mutableStateOf("") }
    var hash by rememberSaveable { mutableStateOf("") }
    val ok = (id.toIntOrNull() ?: 0) > 0 && hash.matches(Regex("[0-9a-fA-F]{32}"))
    Surface(Modifier.fillMaxSize()) {
        AuthScaffold(R.drawable.ic_key, t(R.string.one_time_setup), t(R.string.every_telegram_client_needs_its_own_api)) {
            OutlinedTextField(id, { id = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), label = { Text("api_id") }, singleLine = true, shape = MaterialTheme.shapes.large, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(hash, { hash = it.trim() }, Modifier.fillMaxWidth(), label = { Text("api_hash") }, singleLine = true, shape = MaterialTheme.shapes.large, supportingText = { Text(t(R.string.n_32_characters)) })
            BigButton(t(R.string.continue_s), false, ok) {
                app.prefs.update { it.copy(apiId = id.toInt(), apiHash = hash) }
                app.startTd(id.toInt(), hash)
            }
            TextButton({ uri.openUri("https://my.telegram.org/apps") }, ButtonDefaults.shapes()) { Text(t(R.string.open_my_telegram_org)) }
        }
    }
}

@Composable
private fun PhoneScreen() {
    val req = rememberReq()
    val paramError by req.td.authError.collectAsState()
    var phone by rememberSaveable { mutableStateOf("+998") }
    AuthScaffold(R.drawable.ic_send_fill, "Messa", t(R.string.unofficial_telegram_client_enter_your_ph)) {
        ConnectedMode(0) { if (it == 1) req.run(TdApi.RequestQrCodeAuthentication(LongArray(0))) }
        OutlinedTextField(
            phone, { v -> phone = "+" + v.filter(Char::isDigit) }, Modifier.fillMaxWidth(), label = { Text(t(R.string.phone_number)) }, singleLine = true,
            shape = MaterialTheme.shapes.large, textStyle = MaterialTheme.typography.headlineSmall, leadingIcon = { Ic(R.drawable.ic_call) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions { req.run(TdApi.SetAuthenticationPhoneNumber(phone, null)) },
        )
        ErrorText(req.error ?: paramError)
        BigButton(t(R.string.continue_s), req.busy, phone.length >= 8) { req.run(TdApi.SetAuthenticationPhoneNumber(phone, null)) }
        if (uz.messa.app.ApiKeys.id == 0) {
            val context = LocalContext.current
            TextButton({
                context.messa.prefs.update { it.copy(apiId = 0, apiHash = "") }.invokeOnCompletion {
                    context.startActivity(Intent.makeRestartActivityTask(context.packageManager.getLaunchIntentForPackage(context.packageName)!!.component))
                    Runtime.getRuntime().exit(0)
                }
            }, ButtonDefaults.shapes()) { Text(t(R.string.change_api_key)) }
        }
    }
}

@Composable
private fun ConnectedMode(selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        listOf(t(R.string.phone) to R.drawable.ic_dialpad, t(R.string.qr_code) to R.drawable.ic_qr_code_2).forEachIndexed { i, (t, ic) ->
            ToggleButton(
                selected == i, { onSelect(i) }, Modifier.weight(1f), icon = { Ic(ic, null, Modifier.size(20.dp)) },
                shapes = if (i == 0) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
            ) { Text(t) }
        }
    }
}

@Composable
private fun QrScreen(link: String) {
    val req = rememberReq()
    AuthScaffold(R.drawable.ic_qr_code_2, t(R.string.log_in_with_qr), t(R.string.telegram_on_another_phone_settings_devic)) {
        // QR holatida raqam yuborib bo'lmaydi: LogOut sessiyani yopadi, Td yangisini telefon bosqichidan boshlaydi
        ConnectedMode(1) { if (it == 0) req.run(TdApi.LogOut()) }
        Surface(shape = MaterialTheme.shapes.extraLarge, color = Color.White) { QrCode(link, Modifier.padding(20.dp).size(240.dp)) }
        ErrorText(req.error)
    }
}

/**
 * Yumaloq nuqtali QR. [hole] - o'rtadagi rasm uchun bo'sh doira ulushi (0 - yo'q); bo'lsa eng yuqori tuzatish darajasi olinadi.
 * [reveal] - nuqtalarning o'rtadan chetga chiqish jarayoni (0..1).
 */
@Composable
fun QrCode(text: String, modifier: Modifier = Modifier, color: Color = Color.Black, hole: Float = 0f, brush: androidx.compose.ui.graphics.Brush = androidx.compose.ui.graphics.SolidColor(color), reveal: () -> Float = { 1f }) {
    val level = if (hole > 0f) com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.H else com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M
    val m = remember(text, level) { if (text.isEmpty()) null else QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to level)) }
    Canvas(modifier) {
        if (m == null) return@Canvas
        val n = m.width
        val s = size.width / n
        fun eye(x: Int, y: Int) = (x < 7 || x >= n - 7) && y < 7 || x < 7 && y >= n - 7
        val r = size.width * hole / 2
        val p = reveal() * 1.4f
        for (x in 0 until n) for (y in 0 until n) if (m[x, y] && !eye(x, y)) {
            val o = Offset((x + .5f) * s, (y + .5f) * s)
            val far = (o - center).getDistance()
            if (far > r) drawCircle(brush, s * .46f * ((p - far / size.width) / .4f).coerceIn(0f, 1f), o)
        }
        // Burchak belgilari: yumaloqlangan halqa va ichidagi nuqta (1:1:3:1:1 nisbat saqlanadi)
        for ((x, y) in listOf(0 to 0, n - 7 to 0, 0 to n - 7)) {
            drawRoundRect(brush, Offset((x + .5f) * s, (y + .5f) * s), Size(6 * s, 6 * s), androidx.compose.ui.geometry.CornerRadius(2.1f * s), style = androidx.compose.ui.graphics.drawscope.Stroke(s))
            drawRoundRect(brush, Offset((x + 2) * s, (y + 2) * s), Size(3 * s, 3 * s), androidx.compose.ui.geometry.CornerRadius(1.1f * s))
        }
    }
}

@Composable
private fun OtpField(value: String, length: Int, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BasicTextField(
        value, { onChange(it.filter(Char::isDigit).take(length)) }, Modifier.focusRequester(focus),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true,
        decorationBox = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(length) { i ->
                    val filled = i < value.length
                    val c = MaterialTheme.colorScheme
                    val shape = if (filled) MaterialShapes.Cookie4Sided.toShape() else RoundedCornerShape(16.dp)
                    Box(
                        Modifier.size(48.dp).clip(shape).background(if (filled) c.primaryContainer else c.surfaceContainerHighest)
                            .border(if (i == value.length) 2.dp else 0.dp, if (i == value.length) c.primary else Color.Transparent, shape),
                        Alignment.Center,
                    ) { Text(value.getOrNull(i)?.toString().orEmpty(), style = MaterialTheme.typography.headlineSmallEmphasized, color = c.onPrimaryContainer) }
                }
            }
        },
    )
}

@Composable
private fun CodeScreen(info: TdApi.AuthenticationCodeInfo) {
    val req = rememberReq()
    val uri = LocalUriHandler.current
    var code by rememberSaveable { mutableStateOf("") }
    var left by remember(info) { mutableIntStateOf(info.timeout) }
    LaunchedEffect(info) { while (left > 0) { delay(1000); left-- } }
    val (len, where) = when (val t = info.type) {
        is TdApi.AuthenticationCodeTypeTelegramMessage -> t.length to t(R.string.the_code_was_sent_to_the_telegram_app_on)
        is TdApi.AuthenticationCodeTypeSms -> t.length to t(R.string.the_code_was_sent_via_sms)
        is TdApi.AuthenticationCodeTypeCall -> t.length to t(R.string.we_ll_call_you_and_dictate_the_code)
        is TdApi.AuthenticationCodeTypeMissedCall -> t.length to t(R.string.you_ll_get_a_call_from_a_number_starting, t.phoneNumberPrefix, t.length)
        is TdApi.AuthenticationCodeTypeFragment -> t.length to t(R.string.the_code_was_sent_via_fragment)
        is TdApi.AuthenticationCodeTypeFirebaseAndroid -> t.length to t(R.string.the_code_will_be_sent_via_sms)
        is TdApi.AuthenticationCodeTypeSmsWord -> 0 to t(R.string.enter_the_word_from_the_sms) + (if (t.firstLetter.isEmpty()) "." else t(R.string.starts_with_x, t.firstLetter))
        is TdApi.AuthenticationCodeTypeSmsPhrase -> 0 to t(R.string.enter_the_phrase_from_the_sms) + (if (t.firstWord.isEmpty()) "." else t(R.string.starts_with_the_word_x, t.firstWord))
        else -> 5 to t(R.string.enter_the_confirmation_code)
    }
    AuthScaffold(R.drawable.ic_mark_chat_unread, "+" + info.phoneNumber.removePrefix("+"), where) {
        if (len > 0) OtpField(code, len) { code = it; if (it.length == len) req.run(TdApi.CheckAuthenticationCode(it)) }
        else OutlinedTextField(code, { code = it }, Modifier.fillMaxWidth(), singleLine = true, shape = MaterialTheme.shapes.large)
        (info.type as? TdApi.AuthenticationCodeTypeFragment)?.let { f -> TextButton({ uri.openUri(f.url) }, ButtonDefaults.shapes()) { Text(t(R.string.open_fragment)) } }
        ErrorText(req.error)
        BigButton(t(R.string.confirm), req.busy, if (len > 0) code.length == len else code.isNotBlank()) { req.run(TdApi.CheckAuthenticationCode(code)) }
        TextButton({ req.run(TdApi.ResendAuthenticationCode(TdApi.ResendCodeReasonUserRequest())) { code = "" } }, ButtonDefaults.shapes(), enabled = left == 0 && !req.busy) {
            Text(if (left > 0) t(R.string.resend_in_x_s, left) else t(R.string.resend_code))
        }
    }
}

@Composable
private fun PasswordScreen(st: TdApi.AuthorizationStateWaitPassword) {
    val req = rememberReq()
    val pw = rememberTextFieldState()
    AuthScaffold(R.drawable.ic_lock_fill, t(R.string.two_step_verification), t(R.string.your_account_is_protected_with_an_additi)) {
        SecureTextField(pw, Modifier.fillMaxWidth(), label = { Text(t(R.string.password)) }, supportingText = if (st.passwordHint.isNotEmpty()) ({ Text(t(R.string.hint_x, st.passwordHint)) }) else null)
        ErrorText(req.error)
        BigButton(t(R.string.log_in), req.busy, pw.text.isNotEmpty()) { req.run(TdApi.CheckAuthenticationPassword(pw.text.toString())) }
    }
}

@Composable
private fun RegisterScreen() {
    val req = rememberReq()
    var first by rememberSaveable { mutableStateOf("") }
    var last by rememberSaveable { mutableStateOf("") }
    AuthScaffold(R.drawable.ic_person_add, t(R.string.nice_to_meet_you), t(R.string.there_is_no_account_with_this_number_ent)) {
        OutlinedTextField(first, { first = it }, Modifier.fillMaxWidth(), label = { Text(t(R.string.first_name)) }, singleLine = true, shape = MaterialTheme.shapes.large)
        OutlinedTextField(last, { last = it }, Modifier.fillMaxWidth(), label = { Text(t(R.string.last_name_optional)) }, singleLine = true, shape = MaterialTheme.shapes.large)
        ErrorText(req.error)
        BigButton(t(R.string.sign_up), req.busy, first.isNotBlank()) { req.run(TdApi.RegisterUser(first.trim(), last.trim(), false)) }
    }
}

@Composable
private fun EmailScreen() {
    val req = rememberReq()
    var mail by rememberSaveable { mutableStateOf("") }
    AuthScaffold(R.drawable.ic_alternate_email, t(R.string.email), t(R.string.telegram_asks_for_an_email_address_to_lo)) {
        OutlinedTextField(mail, { mail = it.trim() }, Modifier.fillMaxWidth(), label = { Text(t(R.string.email_2)) }, singleLine = true, shape = MaterialTheme.shapes.large, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
        ErrorText(req.error)
        BigButton(t(R.string.continue_s), req.busy, '@' in mail) { req.run(TdApi.SetAuthenticationEmailAddress(mail)) }
    }
}

@Composable
private fun EmailCodeScreen(info: TdApi.EmailAddressAuthenticationCodeInfo?) {
    val req = rememberReq()
    var code by rememberSaveable { mutableStateOf("") }
    AuthScaffold(R.drawable.ic_alternate_email, t(R.string.check_your_email), t(R.string.the_code_was_sent_to_x, info?.emailAddressPattern.orEmpty())) {
        OutlinedTextField(code, { code = it.trim() }, Modifier.fillMaxWidth(), label = { Text(t(R.string.code)) }, singleLine = true, shape = MaterialTheme.shapes.large)
        ErrorText(req.error)
        BigButton(t(R.string.confirm), req.busy, code.isNotEmpty()) { req.run(TdApi.CheckAuthenticationEmailCode(TdApi.EmailAddressAuthenticationCode(code))) }
    }
}
