package uz.messa.app.ui.common

import uz.messa.app.i18n.t
import uz.messa.app.R
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.messa
import uz.messa.app.td.TdException
import uz.messa.app.ui.NavModel
import uz.messa.app.ui.Route

fun Context.toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
fun Context.copyText(s: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("text", s))
    toast(t(R.string.copied))
}

class LinkOpener(private val context: Context, private val nav: NavModel, private val onInvite: ((String, TdApi.ChatInviteLinkInfo) -> Unit)? = null) {
    private val td = context.messa.td
    private val scope: CoroutineScope = MainScope()

    fun open(l: Link, chatId: Long = 0) {
        when (l) {
            is Link.Copy -> context.copyText(l.text)
            is Link.Phone -> start(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${l.number}")))
            is Link.Email -> start(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${l.email}")))
            is Link.User -> run { openUser(l.id) }
            is Link.Mention -> run { openPublic(l.username) }
            is Link.Command -> if (chatId != 0L) td.post(TdApi.SendMessage(chatId, null, null, null, null, TdApi.InputMessageText(TdApi.FormattedText(l.text, emptyArray()), null, false)))
            is Link.Hashtag, Link.Spoiler -> Unit
            is Link.Url -> run { url(l.url) }
        }
    }

    private fun run(f: suspend () -> Unit) = scope.launch(Dispatchers.Main) { try { f() } catch (e: TdException) { context.toast(e.message.orEmpty()) } }
    private fun start(i: Intent) = try { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: ActivityNotFoundException) { context.toast(t(R.string.no_app_found)) }

    private suspend fun openUser(id: Long) { val c = td.send(TdApi.CreatePrivateChat(id, false)); nav.go(Route.Profile(c.id)) }
    private suspend fun openPublic(name: String) = openChat(td.send(TdApi.SearchPublicChat(name)))
    private fun openChat(c: TdApi.Chat) { if (context.messa.store.supergroup(c)?.isForum == true) nav.go(Route.Topics(c.id)) else nav.openChat(c.id) }

    private suspend fun url(raw: String) {
        val url = if (raw.contains("://") || raw.startsWith("tg:")) raw else "https://$raw"
        when (val t = td.tryOrNull(TdApi.GetInternalLinkType(url))) {
            is TdApi.InternalLinkTypePublicChat -> openPublic(t.chatUsername)
            is TdApi.InternalLinkTypeBotStart -> openPublic(t.botUsername)
            is TdApi.InternalLinkTypeMessage -> {
                val m = td.send(TdApi.GetMessageLinkInfo(t.url))
                if (m.chatId != 0L) nav.openChat(m.chatId, (m.topicId as? TdApi.MessageTopicForum)?.forumTopicId ?: 0, m.message?.id ?: 0) else context.toast(t(R.string.message_not_found))
            }
            is TdApi.InternalLinkTypeChatInvite -> {
                val info = td.send(TdApi.CheckChatInviteLink(t.inviteLink))
                if (info.chatId != 0L && info.accessibleFor == 0) openChat(td.send(TdApi.GetChat(info.chatId)))
                else if (onInvite != null) onInvite.invoke(t.inviteLink, info)
                else context.toast(t(R.string.invite_link_to_x_open_it_inside_a_chat, info.title))
            }
            is TdApi.InternalLinkTypeStory -> {
                val c = td.send(TdApi.SearchPublicChat(t.storyPosterUsername))
                nav.go(Route.StoryViewer(c.id, listOf(t.storyId)))
            }
            is TdApi.InternalLinkTypeUserPhoneNumber -> openUser(td.send(TdApi.SearchUserByPhoneNumber(t.phoneNumber, false)).id)
            is TdApi.InternalLinkTypeStickerSet -> context.messa.stickerSet.value = uz.messa.app.ui.chat.SetRequest.Name(t.stickerSetName)
            is TdApi.InternalLinkTypeUpgradedGift -> context.messa.nft.value = td.send(TdApi.GetUpgradedGift(t.name))
            is TdApi.InternalLinkTypePremiumFeaturesPage, is TdApi.InternalLinkTypePremiumGiftPurchase -> nav.go(Route.Premium)
            is TdApi.InternalLinkTypeStarPurchase -> nav.go(Route.Stars)
            is TdApi.InternalLinkTypeProxy -> { td.send(TdApi.AddProxy(t.proxy, true, "")); context.toast(t(R.string.proxy_added)); nav.go(Route.Proxy) }
            is TdApi.InternalLinkTypeSavedMessages -> openChat(td.send(TdApi.CreatePrivateChat(context.messa.store.myId.value, false)))
            null -> if (url.startsWith("tg:")) context.toast(t(R.string.unknown_link)) else start(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            else -> if (url.startsWith("tg:")) context.toast(t(R.string.this_link_type_is_not_supported_yet)) else start(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }
}
