package uz.messa.app.ui.extra

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import org.json.JSONArray
import org.json.JSONObject
import uz.messa.app.MessaApp
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.TdException
import uz.messa.app.ui.chat.FormattedTextView
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.LinkOpener
import uz.messa.app.ui.common.copyText
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.LocalNav
import java.io.File

/** Tarjima tili: ilova tili, bo'lmasa tizim tili. */
fun targetLanguage(c: Context): String = uz.messa.app.i18n.L.lang(c).ifEmpty { java.util.Locale.getDefault().language.ifEmpty { "en" } }

fun textOf(c: TdApi.MessageContent?): TdApi.FormattedText? = when (c) {
    is TdApi.MessageText -> c.text
    is TdApi.MessagePhoto -> c.caption
    is TdApi.MessageVideo -> c.caption
    is TdApi.MessageAnimation -> c.caption
    is TdApi.MessageDocument -> c.caption
    is TdApi.MessageAudio -> c.caption
    is TdApi.MessageVoiceNote -> c.caption
    else -> null
}

/** Xabar matnini ilova tiliga tarjima qiladi (Telegram serveri orqali). */
@Composable
fun TranslateDialog(m: TdApi.Message, close: () -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val lang = remember { targetLanguage(context) }
    var error by remember { mutableStateOf<String?>(null) }
    val res by produceState<TdApi.FormattedText?>(null, m.id) {
        value = try { app.td.send(TdApi.TranslateMessageText(m.chatId, m.id, lang, "")) } catch (e: TdException) {
            // Ba'zi xabarlar uchun server faqat matn tarjimasini qabul qiladi
            textOf(m.content)?.let { tx -> runCatching { app.td.send(TdApi.TranslateText(tx, lang, "")) }.getOrNull() } ?: run { error = e.message; null }
        }
    }
    val links = remember(nav) { LinkOpener(context, nav) }
    AlertDialog(
        close, icon = { Ic(R.drawable.ic_translate) }, title = { Text(t(R.string.translation)) },
        text = {
            Box(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                when {
                    res != null -> FormattedTextView(res!!, links::open)
                    error != null -> Text(error!!, color = MaterialTheme.colorScheme.error)
                    else -> LoadingIndicator()
                }
            }
        },
        confirmButton = { TextButton(close, shapes = ButtonDefaults.shapes()) { Text(t(R.string.close)) } },
        dismissButton = { res?.let { r -> TextButton({ context.copyText(r.text); context.toast(t(R.string.copied)) }, shapes = ButtonDefaults.shapes()) { Text(t(R.string.copy)) } } },
    )
}

/**
 * Shikoyat: Telegram'ning bosqichli oqimi - server sabab variantlarini beradi, keyin izoh so'rashi mumkin.
 * [messageIds] bo'sh bo'lsa - butun chat ustidan.
 */
@Composable
fun ReportDialog(chatId: Long, messageIds: LongArray, close: () -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<TdApi.ReportChatResult?>(null) }
    var option by remember { mutableStateOf(ByteArray(0)) }
    var text by remember { mutableStateOf("") }
    fun send(opt: ByteArray, txt: String = "") {
        option = opt
        scope.launch {
            try {
                val r = app.td.send(TdApi.ReportChat(chatId, opt, messageIds, txt))
                if (r is TdApi.ReportChatResultOk) { context.toast(t(R.string.report_sent)); close() } else result = r
            } catch (e: TdException) { context.toast(e.message.orEmpty()); close() }
        }
    }
    LaunchedEffect(Unit) { send(ByteArray(0)) }
    val r = result
    AlertDialog(
        close, icon = { Ic(R.drawable.ic_flag) },
        title = { Text(if (r is TdApi.ReportChatResultOptionRequired) r.title else t(R.string.report)) },
        text = {
            when (r) {
                null -> LoadingIndicator()
                is TdApi.ReportChatResultOptionRequired -> Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                    r.options.forEach { o -> Surface({ result = null; send(o.id) }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) { Text(o.text, Modifier.padding(14.dp)) } }
                }
                is TdApi.ReportChatResultTextRequired -> OutlinedTextField(text, { text = it.take(512) }, Modifier.fillMaxWidth(), label = { Text(if (r.isOptional) t(R.string.comment_optional) else t(R.string.comment)) }, shape = MaterialTheme.shapes.large)
                is TdApi.ReportChatResultMessagesRequired -> Text(t(R.string.report_select_messages))
                else -> Unit
            }
        },
        confirmButton = {
            if (r is TdApi.ReportChatResultTextRequired) Button({ val o = r.optionId; result = null; send(o, text.trim()) }, shapes = ButtonDefaults.shapes(), enabled = r.isOptional || text.isNotBlank()) { Text(t(R.string.send)) }
            else TextButton(close, shapes = ButtonDefaults.shapes()) { Text(t(R.string.close)) }
        },
    )
}

/**
 * Tahrirlar tarixi. Telegram API eski versiyalarni bermaydi, shuning uchun ilova ko'rgan matnni o'zi eslab qoladi:
 * xabar tahrirlanganda avvalgi matn faylga yoziladi (har chat-xabar uchun 10 tagacha versiya).
 */
object EditHistory {
    private val seen = object : LinkedHashMap<String, String>(2048, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, String>?) = size > 4000 }
    private val file by lazy { File(MessaApp.instance.filesDir, "edit_history.json") }
    private val data: JSONObject by lazy { runCatching { JSONObject(file.readText()) }.getOrElse { JSONObject() } }
    private val io = CoroutineScope(Dispatchers.IO)

    private fun key(chatId: Long, id: Long) = "${chatId}_$id"

    /** Td yangilanishlaridan: yangi xabar matnini eslaydi, tahrirda eskisini tarixga yozadi. */
    fun onUpdate(u: TdApi.Object) {
        when (u) {
            is TdApi.UpdateNewMessage -> textOf(u.message.content)?.text?.takeIf { it.isNotEmpty() }?.let { synchronized(this) { seen[key(u.message.chatId, u.message.id)] = it } }
            is TdApi.UpdateMessageContent -> {
                val k = key(u.chatId, u.messageId)
                val new = textOf(u.newContent)?.text.orEmpty()
                val old = synchronized(this) { seen[k].also { seen[k] = new } }
                if (old != null && old != new) record(k, old)
            }
        }
    }

    /** Chat ochiq bo'lganda ChatModel eski kontentni beradi (seen'da bo'lmasa ham). */
    fun onEdit(chatId: Long, id: Long, oldContent: TdApi.MessageContent, newContent: TdApi.MessageContent) {
        val old = textOf(oldContent)?.text.orEmpty(); val new = textOf(newContent)?.text.orEmpty()
        val k = key(chatId, id)
        synchronized(this) { seen[k] = new }
        if (old.isNotEmpty() && old != new) record(k, old)
    }

    private fun record(k: String, text: String): Unit = synchronized(this) {
        val arr = data.optJSONArray(k) ?: JSONArray().also { data.put(k, it) }
        if (arr.length() > 0 && arr.getJSONObject(arr.length() - 1).optString("t") == text) return
        arr.put(JSONObject().put("t", text).put("d", (System.currentTimeMillis() / 1000).toInt()))
        while (arr.length() > 10) arr.remove(0)
        // Fayl 2000 ta xabardan oshsa eng eskilari o'chiriladi
        if (data.length() > 2000) data.keys().asSequence().take(data.length() - 2000).toList().forEach { data.remove(it) }
        val snapshot = data.toString()
        io.launch { runCatching { file.writeText(snapshot) } }
        Unit
    }

    fun versions(chatId: Long, id: Long): List<Pair<String, Int>> = synchronized(this) {
        val arr = data.optJSONArray(key(chatId, id)) ?: return emptyList()
        (0 until arr.length()).map { arr.getJSONObject(it).let { o -> o.optString("t") to o.optInt("d") } }
    }
}

@Composable
fun EditHistoryDialog(m: TdApi.Message, close: () -> Unit) {
    val list = remember(m.id) { EditHistory.versions(m.chatId, m.id) }
    AlertDialog(
        close, icon = { Ic(R.drawable.ic_history) }, title = { Text(t(R.string.edit_history)) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                if (list.isEmpty()) Text(t(R.string.edit_history_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                list.forEach { (text, d) ->
                    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Column(Modifier.padding(12.dp)) {
                            Text(t(R.string.until_x, Fmt.full(d)), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(text, Modifier.padding(top = 4.dp))
                        }
                    }
                }
                textOf(m.content)?.let { cur ->
                    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer) {
                        Column(Modifier.padding(12.dp)) {
                            Text(t(R.string.current_version, Fmt.full(m.editDate)), style = MaterialTheme.typography.labelMedium)
                            Text(cur.text, Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(close, shapes = ButtonDefaults.shapes()) { Text(t(R.string.close)) } },
    )
}
