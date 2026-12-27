package uz.messa.app.ui.chat

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.Store
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.bot.BotEvent
import uz.messa.app.ui.bot.ChatPickerDialog
import uz.messa.app.ui.bot.PasswordDialog
import uz.messa.app.ui.bot.PaymentSheet
import uz.messa.app.ui.common.LinkOpener
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.emoji.EmojiField

/** Bot tugmalari so'ragan amallarni bajaradi: mini-ilova, parol, to'lov, chat/foydalanuvchi tanlash, raqam, so'rovnoma, joylashuv. */
@Composable
fun BotHost(model: ChatModel, field: EmojiField, links: LinkOpener) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    var event by remember { mutableStateOf<BotEvent?>(null) }
    val loc = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) locate(context) { la, lo -> model.sendLocation(la, lo) } else context.toast(t(R.string.location_permission_denied))
    }
    LaunchedEffect(model) {
        model.botEvents.collect { e ->
            when (e) {
                is BotEvent.WebApp -> nav.go(Route.WebApp(model.chatId, e.botUserId, e.url, e.keyboard, e.buttonText, e.main))
                is BotEvent.InlineQuery -> field.set(e.text, emptyList())
                is BotEvent.OpenChat -> nav.openChat(e.chatId)
                is BotEvent.Location -> loc.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                else -> event = e
            }
        }
    }
    // Mini-ilovadan "switch_inline_query": shu chatga yoziladi
    LaunchedEffect(Unit) { app.botInline.collect { s -> if (s != null) { field.set(s, emptyList()); app.botInline.value = null } } }

    val close = { event = null }
    when (val e = event) {
        is BotEvent.Password -> PasswordDialog(close) { pw -> close(); model.answer(e.messageId, TdApi.CallbackQueryPayloadDataWithPassword(pw, e.data)) { links.open(it, model.chatId) } }
        is BotEvent.Gift -> uz.messa.app.ui.bot.GiftShopSheet(TdApi.MessageSenderUser(e.userId), close)
        is BotEvent.Pay -> PaymentSheet(e.invoice) { close() }
        is BotEvent.PickUsers -> ChatPickerDialog(
            t(R.string.choose_users), e.button.maxQuantity,
            { c ->
                val u = if (c.type is TdApi.ChatTypePrivate) app.store.user(c) else null
                val bot = u?.type is TdApi.UserTypeBot
                u != null && u.type !is TdApi.UserTypeDeleted && u.id != app.store.me?.id &&
                    (!e.button.restrictUserIsBot || bot == e.button.userIsBot) && (!e.button.restrictUserIsPremium || u.isPremium == e.button.userIsPremium)
            }, close,
        ) { l -> close(); model.shareUsers(e, l.map { Store.userId(it) }) }
        is BotEvent.PickChat -> ChatPickerDialog(
            t(R.string.choose_chat), 1,
            { c ->
                val sg = app.store.supergroup(c)
                val channel = sg?.isChannel == true
                val group = c.type is TdApi.ChatTypeBasicGroup || (sg != null && !channel)
                (if (e.button.chatIsChannel) channel else group) &&
                    (!e.button.restrictChatIsForum || (sg?.isForum == true) == e.button.chatIsForum) &&
                    (!e.button.restrictChatHasUsername || (sg?.usernames?.activeUsernames?.isNotEmpty() == true) == e.button.chatHasUsername) &&
                    (!e.button.chatIsCreated || sg?.status is TdApi.ChatMemberStatusCreator || app.store.basicGroups[(c.type as? TdApi.ChatTypeBasicGroup)?.basicGroupId ?: 0]?.status is TdApi.ChatMemberStatusCreator)
            }, close,
        ) { l -> close(); l.firstOrNull()?.let { model.shareChat(e, it.id) } }
        is BotEvent.SharePhone -> AlertDialog(
            close, title = { Text(t(R.string.share_phone_title)) }, text = { Text(t(R.string.share_phone_text)) },
            confirmButton = { Button({ close(); model.sharePhone() }, ButtonDefaults.shapes()) { Text(t(R.string.share)) } },
            dismissButton = { TextButton(close, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
        )
        is BotEvent.Poll -> PollDialog(close) { q, o, a, mu -> model.sendPoll(q, o, a, mu); close() }
        else -> Unit
    }
}
