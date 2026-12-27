package uz.messa.app.ui.bot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.title
import uz.messa.app.ui.common.ChatAvatar
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.emoji.CustomEmoji

/** Chat ekrani bajaradigan bot amallari (navigatsiya, dialoglar). */
sealed interface BotEvent {
    /** [keyboard] - pastki klaviaturadan: natija SendWebAppData bilan qaytadi. */
    data class WebApp(val botUserId: Long, val url: String, val keyboard: Boolean = false, val buttonText: String = "", val main: Boolean = false) : BotEvent
    data class Password(val messageId: Long, val data: ByteArray) : BotEvent
    data class InlineQuery(val text: String) : BotEvent
    data class Gift(val userId: Long) : BotEvent
    data class Pay(val invoice: TdApi.InputInvoice) : BotEvent
    data class PickUsers(val button: TdApi.KeyboardButtonTypeRequestUsers, val source: TdApi.KeyboardButtonSource) : BotEvent
    data class PickChat(val button: TdApi.KeyboardButtonTypeRequestChat, val source: TdApi.KeyboardButtonSource) : BotEvent
    data class SharePhone(val confirm: Boolean = true) : BotEvent
    data object Poll : BotEvent
    data object Location : BotEvent
    data class OpenChat(val chatId: Long) : BotEvent
}

@Composable
fun botButtonColors(style: TdApi.ButtonStyle?): ButtonColors {
    val c = MaterialTheme.colorScheme
    return when (style) {
        is TdApi.ButtonStylePrimary -> ButtonDefaults.buttonColors()
        is TdApi.ButtonStyleDanger -> ButtonDefaults.buttonColors(c.error, c.onError)
        is TdApi.ButtonStyleSuccess -> ButtonDefaults.buttonColors(c.tertiary, c.onTertiary)
        is TdApi.ButtonStyleLink -> ButtonDefaults.buttonColors(Color.Transparent, c.primary)
        else -> ButtonDefaults.filledTonalButtonColors()
    }
}

/** Bot tugmasi: uslub rangi, custom emoji ikonkasi va tur belgisi (havola, mini-ilova, ulashish). */
@Composable
fun BotButton(text: @Composable () -> Unit, icon: Long, style: TdApi.ButtonStyle?, kind: Int?, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick, ButtonDefaults.shapes(), modifier.heightIn(min = 44.dp), enabled = enabled, colors = botButtonColors(style),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    ) {
        if (icon != 0L) { CustomEmoji(icon, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)) }
        Row(Modifier.weight(1f, false), horizontalArrangement = Arrangement.Center) { text() }
        if (kind != null) { Spacer(Modifier.width(4.dp)); Ic(kind, null, Modifier.size(14.dp)) }
    }
}

fun inlineKind(t: TdApi.InlineKeyboardButtonType): Int? = when (t) {
    is TdApi.InlineKeyboardButtonTypeUrl, is TdApi.InlineKeyboardButtonTypeLoginUrl -> R.drawable.ic_link
    is TdApi.InlineKeyboardButtonTypeWebApp -> R.drawable.ic_auto_awesome
    is TdApi.InlineKeyboardButtonTypeSwitchInline -> R.drawable.ic_forward
    is TdApi.InlineKeyboardButtonTypeCopyText -> R.drawable.ic_content_copy
    is TdApi.InlineKeyboardButtonTypeBuy -> R.drawable.ic_stars_2
    else -> null
}

@Composable
fun InlineRows(rows: Array<Array<TdApi.InlineKeyboardButton>>, modifier: Modifier = Modifier, onClick: (TdApi.InlineKeyboardButtonType) -> Unit) {
    Column(modifier, Arrangement.spacedBy(3.dp)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(3.dp)) {
                row.forEach { b ->
                    BotButton({ Text(b.text, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis) }, b.iconCustomEmojiId, b.style, inlineKind(b.type), b.type !is TdApi.InlineKeyboardButtonTypeDisabled, Modifier.weight(1f)) { onClick(b.type) }
                }
            }
        }
    }
}

@Composable
fun PasswordDialog(close: () -> Unit, done: (String) -> Unit) {
    var pw by remember { mutableStateOf("") }
    AlertDialog(
        close, icon = { Ic(R.drawable.ic_lock) }, title = { Text(t(R.string.bot_password_title)) },
        text = { OutlinedTextField(pw, { pw = it }, Modifier.fillMaxWidth(), label = { Text(t(R.string.password)) }, singleLine = true, visualTransformation = PasswordVisualTransformation(), shape = MaterialTheme.shapes.large) },
        confirmButton = { Button({ done(pw) }, ButtonDefaults.shapes(), enabled = pw.isNotEmpty()) { Text(t(R.string.confirm)) } },
        dismissButton = { TextButton(close, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}

/** Bot so'ragan chat yoki foydalanuvchilarni tanlash. [filter] - ro'yxatga mos chatlar. */
@Composable
fun ChatPickerDialog(title: String, multi: Int, filter: (TdApi.Chat) -> Boolean, close: () -> Unit, action: String = t(R.string.send), done: (List<TdApi.Chat>) -> Unit) {
    val store = LocalContext.current.messa.store
    val chats = remember {
        store.chats.values.filter { c -> c.positions.any { it.list is TdApi.ChatListMain && it.order != 0L } && filter(c) }
            .sortedByDescending { c -> c.positions.first { it.list is TdApi.ChatListMain }.order }
    }
    var picked by remember { mutableStateOf(listOf<TdApi.Chat>()) }
    AlertDialog(
        close, title = { Text(title) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                itemsIndexed(chats, { _, c -> c.id }) { i, c ->
                    val sel = c in picked
                    SegmentedListItem(
                        selected = sel, onClick = { picked = if (sel) picked - c else if (multi <= 1) listOf(c) else (picked + c).takeLast(multi) }, shapes = ListItemDefaults.segmentedShapes(i, chats.size),
                        leadingContent = { ChatAvatar(c, 40.dp, selected = sel) },
                    ) { Text(store.title(c), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        },
        confirmButton = { Button({ done(picked) }, ButtonDefaults.shapes(), enabled = picked.isNotEmpty()) { Text(action) } },
        dismissButton = { TextButton(close, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}

/** Telegram uslubidagi narx: XTR - Stars. */
fun price(currency: String, amount: Long): String =
    if (currency == "XTR") "⭐ $amount" else java.text.NumberFormat.getCurrencyInstance().apply { runCatching { this.currency = java.util.Currency.getInstance(currency) } }.format(amount / 100.0)

