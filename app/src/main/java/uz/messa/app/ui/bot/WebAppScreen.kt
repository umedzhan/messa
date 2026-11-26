package uz.messa.app.ui.bot

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import org.json.JSONObject
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.TdException
import uz.messa.app.td.title
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.Link
import uz.messa.app.ui.common.LinkOpener
import uz.messa.app.ui.common.toast

@Composable
fun themeParameters(): TdApi.ThemeParameters {
    val c = MaterialTheme.colorScheme
    return TdApi.ThemeParameters(
        c.surface.toArgb(), c.surfaceContainer.toArgb(), c.surfaceContainer.toArgb(), c.surfaceContainer.toArgb(), c.surfaceContainerLow.toArgb(), c.outlineVariant.toArgb(),
        c.onSurface.toArgb(), c.primary.toArgb(), c.primary.toArgb(), c.onSurfaceVariant.toArgb(), c.error.toArgb(), c.onSurfaceVariant.toArgb(), c.primary.toArgb(), c.primary.toArgb(), c.onPrimary.toArgb(),
    )
}

private fun hex(c: Int) = String.format("#%06x", c and 0xFFFFFF)
private fun themeJson(p: TdApi.ThemeParameters) = JSONObject().apply {
    put("bg_color", hex(p.backgroundColor)); put("secondary_bg_color", hex(p.secondaryBackgroundColor)); put("header_bg_color", hex(p.headerBackgroundColor))
    put("bottom_bar_bg_color", hex(p.bottomBarBackgroundColor)); put("section_bg_color", hex(p.sectionBackgroundColor)); put("section_separator_color", hex(p.sectionSeparatorColor))
    put("text_color", hex(p.textColor)); put("accent_text_color", hex(p.accentTextColor)); put("section_header_text_color", hex(p.sectionHeaderTextColor))
    put("subtitle_text_color", hex(p.subtitleTextColor)); put("destructive_text_color", hex(p.destructiveTextColor)); put("hint_color", hex(p.hintColor))
    put("link_color", hex(p.linkColor)); put("button_color", hex(p.buttonColor)); put("button_text_color", hex(p.buttonTextColor))
}

private class MainButton(val visible: Boolean = false, val active: Boolean = true, val text: String = "", val color: Color? = null, val textColor: Color? = null, val progress: Boolean = false)

private fun parseColor(s: String?): Color? = s?.takeIf { it.startsWith("#") }?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }

/** Telegram mini-ilovasi: web-app.js `TelegramWebviewProxy.postEvent` orqali gaplashadi. */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun WebAppScreen(r: Route.WebApp) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val theme = themeParameters()
    var url by remember { mutableStateOf<String?>(null) }
    var launch by remember { mutableLongStateOf(0L) }
    var loading by remember { mutableStateOf(true) }
    var main by remember { mutableStateOf(MainButton()) }
    var back by remember { mutableStateOf(false) }
    var header by remember { mutableStateOf<Color?>(null) }
    var pay by remember { mutableStateOf<Pair<String, TdApi.InputInvoice>?>(null) }
    val bot = app.store.users[r.botUserId]
    val title = bot?.let { "${it.firstName} ${it.lastName}".trim() } ?: ""
    LaunchedEffect(r) {
        val params = TdApi.WebAppOpenParameters(theme, "Messa", TdApi.WebAppOpenModeFullSize())
        try {
            when {
                r.keyboard -> url = app.td.send(TdApi.GetWebAppUrl(r.botUserId, r.url, params)).url
                r.main -> url = app.td.send(TdApi.GetMainWebApp(r.chatId, r.botUserId, r.url, params)).url.url
                else -> app.td.send(TdApi.OpenWebApp(r.chatId, r.botUserId, r.url, null, null, params)).let { launch = it.launchId; url = it.url.url }
            }
        } catch (e: TdException) { context.toast(e.message.orEmpty()); nav.back() }
    }
    DisposableEffect(Unit) { onDispose { if (launch != 0L) app.td.post(TdApi.CloseWebApp(launch)) } }
    val web = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.mediaPlaybackRequiresUserGesture = false
            setBackgroundColor(theme.backgroundColor)
        }
    }
    fun send(event: String, data: JSONObject? = null) = web.post { web.evaluateJavascript("window.Telegram && window.Telegram.WebView && window.Telegram.WebView.receiveEvent('$event', ${data ?: "null"});", null) }
    val links = remember { LinkOpener(context, nav) }
    DisposableEffect(web) {
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, u: String?) { loading = false }
            override fun shouldOverrideUrlLoading(view: WebView?, req: WebResourceRequest?): Boolean {
                val u = req?.url ?: return false
                if (u.scheme == "http" || u.scheme == "https") return false
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, u)) }; return true
            }
        }
        web.addJavascriptInterface(object {
            @JavascriptInterface
            fun postEvent(type: String, raw: String?) {
                val d = runCatching { JSONObject(raw ?: "{}") }.getOrDefault(JSONObject())
                web.post {
                    when (type) {
                        "web_app_close" -> nav.back()
                        "web_app_ready", "web_app_expand" -> loading = false
                        "web_app_request_theme" -> send("theme_changed", JSONObject().put("theme_params", themeJson(theme)))
                        "web_app_request_viewport" -> send("viewport_changed", JSONObject().put("height", web.height / context.resources.displayMetrics.density).put("is_state_stable", true).put("is_expanded", true))
                        "web_app_setup_main_button" -> main = MainButton(d.optBoolean("is_visible"), d.optBoolean("is_active", true), d.optString("text"), parseColor(d.optString("color")), parseColor(d.optString("text_color")), d.optBoolean("is_progress_visible"))
                        "web_app_setup_back_button" -> back = d.optBoolean("is_visible")
                        "web_app_set_header_color" -> header = parseColor(d.optString("color"))
                        "web_app_open_link" -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(d.optString("url")))) }
                        "web_app_open_tg_link" -> { nav.back(); links.open(Link.Url("https://t.me" + d.optString("path_full"))) }
                        "web_app_trigger_haptic_feedback" -> haptic.performHapticFeedback(if (d.optString("type") == "impact") HapticFeedbackType.ContextClick else HapticFeedbackType.Confirm)
                        "web_app_data_send" -> if (r.keyboard) { app.td.post(TdApi.SendWebAppData(r.botUserId, r.buttonText, d.optString("data"))); nav.back() }
                        "web_app_switch_inline_query" -> { app.botInline.value = "@" + (bot?.usernames?.activeUsernames?.firstOrNull().orEmpty()) + " " + d.optString("query"); nav.back() }
                        "web_app_open_invoice" -> d.optString("slug").takeIf { it.isNotEmpty() }?.let { pay = it to TdApi.InputInvoiceName(it) }
                        "web_app_read_text_from_clipboard" -> send("clipboard_text_received", JSONObject().put("req_id", d.optString("req_id")).put("data", context.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() ?: JSONObject.NULL))
                        "web_app_request_phone" -> send("phone_requested", JSONObject().put("status", "cancelled"))
                        "web_app_request_write_access" -> send("write_access_requested", JSONObject().put("status", "allowed"))
                    }
                }
            }
        }, "TelegramWebviewProxy")
        onDispose { web.removeJavascriptInterface("TelegramWebviewProxy"); web.destroy() }
    }
    LaunchedEffect(url) { url?.let { web.loadUrl(it) } }
    BackHandler(back) { send("back_button_pressed") }
    Scaffold(
        topBar = {
            TopAppBar(
                { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IcButton(if (back) R.drawable.ic_arrow_back else R.drawable.ic_close, t(R.string.close)) { if (back) send("back_button_pressed") else nav.back() } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = header ?: MaterialTheme.colorScheme.surfaceContainer),
            )
        },
        bottomBar = {
            AnimatedVisibility(main.visible) {
                Button(
                    { send("main_button_pressed") }, ButtonDefaults.shapes(), Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(12.dp).height(56.dp), enabled = main.active,
                    colors = ButtonDefaults.buttonColors(main.color ?: MaterialTheme.colorScheme.primary, main.textColor ?: MaterialTheme.colorScheme.onPrimary),
                ) { if (main.progress) LoadingIndicator() else Text(main.text) }
            }
        },
    ) { p ->
        Box(Modifier.fillMaxSize().padding(p)) {
            AndroidView({ web }, Modifier.fillMaxSize())
            if (loading) Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) { LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
        }
    }
    pay?.let { (slug, inv) ->
        PaymentSheet(inv, { status -> pay = null; send("invoice_closed", JSONObject().put("slug", slug).put("status", status)) })
    }
}
