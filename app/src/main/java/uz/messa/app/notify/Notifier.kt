package uz.messa.app.notify

import uz.messa.app.i18n.t
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.MainActivity
import uz.messa.app.MessaApp
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.preview
import uz.messa.app.td.senderName
import uz.messa.app.td.title

/** TDLib bildirishnoma guruhlarini Android bildirishnomalariga o'giradi (ovozsiz chatlar TDLib tomonida saralanadi). */
class Notifier(private val app: MessaApp) : DefaultLifecycleObserver {
    @Volatile var foreground = false; private set
    @Volatile var openChatId = 0L
    private val nm = NotificationManagerCompat.from(app)
    private val shown = HashMap<Int, MutableList<TdApi.Notification>>()
    private val groupChat = HashMap<Int, Long>()

    init {
        nm.createNotificationChannel(NotificationChannel(CH_MSG, "Xabarlar", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_SVC, "Ulanish", NotificationManager.IMPORTANCE_MIN))
    }

    override fun onStart(owner: LifecycleOwner) { foreground = true; app.td.post(TdApi.SetOption("online", TdApi.OptionValueBoolean(true))) }
    override fun onStop(owner: LifecycleOwner) { foreground = false; app.td.post(TdApi.SetOption("online", TdApi.OptionValueBoolean(false))) }

    fun start(scope: CoroutineScope) = scope.launch {
        app.td.updates.collect { u ->
            when (u) {
                is TdApi.UpdateNotificationGroup -> group(u)
                is TdApi.UpdateActiveNotifications -> u.groups.forEach { g -> shown[g.id] = g.notifications.toMutableList(); groupChat[g.id] = g.chatId }
                is TdApi.UpdateNotification -> shown[u.notificationGroupId]?.let { l ->
                    val i = l.indexOfFirst { it.id == u.notification.id }
                    if (i >= 0) { l[i] = u.notification; show(u.notificationGroupId, true) }
                }
                is TdApi.UpdateAuthorizationState -> when (u.authorizationState) {
                    is TdApi.AuthorizationStateReady -> app.td.post(TdApi.SetOption("online", TdApi.OptionValueBoolean(foreground)))
                    is TdApi.AuthorizationStateLoggingOut -> { nm.cancelAll(); shown.clear() }
                }
            }
        }
    }

    private fun group(u: TdApi.UpdateNotificationGroup) {
        val list = shown.getOrPut(u.notificationGroupId) { ArrayList() }
        groupChat[u.notificationGroupId] = u.chatId
        list.removeAll { n -> n.id in u.removedNotificationIds }
        list.addAll(u.addedNotifications)
        list.sortBy { it.id }
        if (list.isEmpty()) { nm.cancel(TAG, u.notificationGroupId); shown.remove(u.notificationGroupId); return }
        if (foreground && openChatId == u.chatId) return
        show(u.notificationGroupId, u.addedNotifications.isEmpty() || u.notificationSoundId == 0L)
    }

    private fun show(groupId: Int, silent: Boolean) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val list = shown[groupId].orEmpty().ifEmpty { return }
        val chat = app.store.chats[groupChat[groupId] ?: return] ?: return
        val secret = chat.type is TdApi.ChatTypeSecret
        val groupChat = chat.type is TdApi.ChatTypeBasicGroup || chat.type is TdApi.ChatTypeSupergroup
        val style = NotificationCompat.MessagingStyle(Person.Builder().setName(t(R.string.you)).build())
            .setConversationTitle(if (groupChat) app.store.title(chat) else null).setGroupConversation(groupChat)
        for (n in list.takeLast(8)) {
            val (text, who) = when (val t = n.type) {
                is TdApi.NotificationTypeNewMessage -> (if (t.showPreview) app.store.preview(t.message.content) else t(R.string.new_message)) to app.store.senderName(t.message.senderId)
                is TdApi.NotificationTypeNewSecretChat -> t(R.string.new_secret_chat) to app.store.title(chat)
                is TdApi.NotificationTypeNewPushMessage -> t(R.string.new_message) to t.senderName
                else -> continue
            }
            style.addMessage(if (secret) t(R.string.new_message) else text, n.date * 1000L, Person.Builder().setName(who.ifEmpty { app.store.title(chat) }).build())
        }
        if (style.messages.isEmpty()) return
        val open = PendingIntent.getActivity(
            app, chat.id.hashCode(), Intent(app, MainActivity::class.java).setAction("chat").putExtra("chatId", chat.id).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        fun action(name: String, mutable: Boolean) = PendingIntent.getBroadcast(
            app, (chat.id.toString() + name).hashCode(),
            Intent(app, NotificationReceiver::class.java).setAction(name).putExtra("chatId", chat.id).putExtra("messageId", lastId(list)).putExtra("groupId", groupId),
            PendingIntent.FLAG_UPDATE_CURRENT or if (mutable && Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else if (mutable) 0 else PendingIntent.FLAG_IMMUTABLE,
        )
        val b = NotificationCompat.Builder(app, CH_MSG).setSmallIcon(R.drawable.ic_send_fill).setStyle(style).setContentIntent(open).setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE).setSilent(silent).setWhen(list.last().date * 1000L).setGroup("chats")
            .setVisibility(if (secret) NotificationCompat.VISIBILITY_SECRET else NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(R.drawable.ic_mark_chat_read, t(R.string.mark_as_read), action("read", false))
        if (!secret && lastId(list) != 0L) b.addAction(
            NotificationCompat.Action.Builder(R.drawable.ic_reply, t(R.string.reply), action("reply", true)).addRemoteInput(RemoteInput.Builder("text").setLabel(t(R.string.reply)).build()).setAllowGeneratedReplies(true).build(),
        )
        chat.photo?.small?.let { app.store.file(it).value.local }?.takeIf { it.isDownloadingCompleted }?.let { b.setLargeIcon(BitmapFactory.decodeFile(it.path)) }
        runCatching { nm.notify(TAG, groupId, b.build()) }
    }

    private fun lastId(l: List<TdApi.Notification>) = (l.last().type as? TdApi.NotificationTypeNewMessage)?.message?.id ?: 0L

    companion object { const val CH_MSG = "messages"; const val CH_SVC = "service"; const val TAG = "td" }
}

class NotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.messa
        val chatId = intent.getLongExtra("chatId", 0)
        val messageId = intent.getLongExtra("messageId", 0)
        if (chatId == 0L) return
        when (intent.action) {
            "reply" -> {
                val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence("text")?.toString()?.trim().orEmpty()
                if (text.isNotEmpty()) app.td.post(
                    TdApi.SendMessage(chatId, null, TdApi.InputMessageReplyToMessage(messageId, null, 0, ""), null, null, TdApi.InputMessageText(TdApi.FormattedText(text, emptyArray()), null, false)),
                )
            }
        }
        if (messageId != 0L) app.td.post(TdApi.ViewMessages(chatId, longArrayOf(messageId), TdApi.MessageSourceNotification(), true))
        NotificationManagerCompat.from(context).cancel(Notifier.TAG, intent.getIntExtra("groupId", 0))
    }
}
