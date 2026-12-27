package uz.messa.app.ui.chat

import uz.messa.app.i18n.t
import uz.messa.app.R
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import uz.messa.app.MessaApp
import uz.messa.app.td.Store
import uz.messa.app.td.TdException
import uz.messa.app.td.caption
import uz.messa.app.td.senderName
import uz.messa.app.td.service
import uz.messa.app.ui.common.Link
import uz.messa.app.ui.media.Track
import uz.messa.app.ui.media.Recording
import java.io.File

enum class Kind { Photo, Video, File }
data class Attachment(val file: File, val kind: Kind, val name: String)

fun plain(s: String) = TdApi.FormattedText(s, emptyArray())

class ChatModel(val chatId: Long, val topicId: Int, private val startAt: Long) : ViewModel() {
    private val app = MessaApp.instance
    private val td = app.td
    val store = app.store
    val chat: TdApi.Chat? get() = store.chats[chatId]

    private var msgs: List<Msg> = emptyList()
    var items by mutableStateOf<List<ChatItem>>(emptyList()); private set
    var ready by mutableStateOf(false); private set
    var loadingOlder by mutableStateOf(false); private set
    var atNewest by mutableStateOf(true); private set
    private var noOlder = false
    private var loadingNewer = false
    private var unreadAfter = 0L
    private var loadJob: Job? = null

    var replyTo by mutableStateOf<TdApi.Message?>(null)
    var editing by mutableStateOf<TdApi.Message?>(null)
    var attachments by mutableStateOf<List<Attachment>>(emptyList())
    var selected by mutableStateOf(setOf<Long>())
    var menuFor by mutableStateOf(0L)
    /** Xabar ustidagi dialog: "translate" | "report" | "history". Menyu yopilgandan keyin ham ko'rinadi. */
    var dialog by mutableStateOf<Pair<String, TdApi.Message>?>(null)
    /** To'liq reaksiya tanlash oynasi qaysi xabar uchun. */
    var reactPick by mutableStateOf<TdApi.Message?>(null)
    var highlight by mutableStateOf(0L)
    var pinned by mutableStateOf<TdApi.Message?>(null); private set
    var keyboard by mutableStateOf<TdApi.ReplyMarkupShowKeyboard?>(null); private set
    var topic by mutableStateOf<TdApi.ForumTopicInfo?>(null); private set
    /** null - qoralama hali yuklanmagan, saqlash mumkin emas. */
    private var savedDraft: String? = null
    var initialText by mutableStateOf<TdApi.FormattedText?>(null)
    var searchIds by mutableStateOf<List<Long>>(emptyList()); private set
    var searchResults by mutableStateOf<List<TdApi.Message>>(emptyList()); private set

    /** Bot hali yozayotgan (oqimli) javob. */
    var pending by mutableStateOf<TdApi.UpdatePendingMessage?>(null); private set
    private var pendingJob: Job? = null

    /** UI uchun bir martalik signallar. */
    val toasts = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val scrollTo = MutableSharedFlow<Long>(extraBufferCapacity = 2)

    private val topicRef: TdApi.MessageTopic? get() = if (topicId != 0) TdApi.MessageTopicForum(topicId) else null

    init {
        td.post(TdApi.OpenChat(chatId))
        viewModelScope.launch { td.updates.collect(::onUpdate) }
        viewModelScope.launch {
            val c = td.tryOrNull(TdApi.GetChat(chatId))
            val t = if (topicId != 0) td.tryOrNull(TdApi.GetForumTopic(chatId, topicId)) else null
            topic = t?.info
            val unread = t?.unreadCount ?: c?.unreadCount ?: 0
            val lastRead = t?.lastReadInboxMessageId ?: c?.lastReadInboxMessageId ?: 0
            if (unread > 0) unreadAfter = lastRead
            val draft = if (topicId != 0) t?.draftMessage else c?.draftMessage
            initialText = (draft?.content as? TdApi.DraftMessageContentText)?.text?.let { markdown(it) } ?: plain("")
            savedDraft = initialText!!.text.trim()
            (draft?.replyTo as? TdApi.InputMessageReplyToMessage)?.let { r -> replyTo = td.tryOrNull(TdApi.GetMessage(chatId, r.messageId)) }
            when {
                startAt != 0L -> jump(startAt, true)
                unread > 5 && lastRead != 0L -> jump(lastRead, false)
                else -> reload()
            }
            loadPinned(); loadKeyboard(); loadBotInfo()
        }
    }

    private suspend fun page(from: Long, offset: Int, limit: Int): List<TdApi.Message> =
        (if (topicId != 0) td.tryOrNull(TdApi.GetForumTopicHistory(chatId, topicId, from, offset, limit)) else td.tryOrNull(TdApi.GetChatHistory(chatId, from, offset, limit, false)))
            ?.messages?.filterNotNull().orEmpty()

    private suspend fun reload() {
        // TDLib birinchi so'rovda faqat lokal xabarlarni berishi mumkin - to'lguncha davom etamiz
        var all = page(0, 0, 30)
        var tries = 0
        while (all.size < 20 && tries++ < 4) {
            val more = page(all.lastOrNull()?.id ?: 0, 0, 30)
            if (more.isEmpty()) break
            all = all + more
        }
        atNewest = true; noOlder = false
        set(all.map { Msg(it) })
        ready = true
    }

    fun jump(id: Long, flash: Boolean) {
        if (msgs.any { it.id == id }) { if (flash) highlight = id; scrollTo.tryEmit(id); return }
        viewModelScope.launch {
            val p = page(id, -20, 40)
            if (p.isEmpty()) { reload(); return@launch }
            atNewest = chat?.lastMessage?.id?.let { l -> p.any { it.id == l } } ?: true
            if (topicId != 0) atNewest = page(p.first().id, -5, 6).none { it.id > p.first().id }
            noOlder = false
            set(p.map { Msg(it) })
            ready = true
            if (flash) highlight = id
            delay(60)
            scrollTo.tryEmit(id)
        }
    }

    fun toNewest() { if (atNewest) scrollTo.tryEmit(0) else viewModelScope.launch { reload(); delay(60); scrollTo.tryEmit(0) } }

    fun loadOlder() {
        if (noOlder || !ready || loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            loadingOlder = true
            val p = page(msgs.lastOrNull()?.id ?: 0, 0, 50)
            if (p.isEmpty()) noOlder = true else set(msgs + p.map { Msg(it) })
            loadingOlder = false
        }
    }

    fun loadNewer() {
        if (atNewest || loadingNewer || !ready) return
        loadingNewer = true
        viewModelScope.launch {
            val first = msgs.firstOrNull()?.id ?: 0
            val p = page(first, -40, 41).filter { it.id > first }
            if (p.isEmpty()) atNewest = true else set(p.map { Msg(it) } + msgs)
            loadingNewer = false
        }
    }

    private fun set(l: List<Msg>) {
        msgs = l.distinctBy { it.id }.sortedByDescending { it.id }
        items = buildItems(msgs, unreadAfter) { store.service(it.content, null) != null }
    }

    private fun edit(id: Long, f: (TdApi.Message) -> Unit) {
        val i = msgs.indexOfFirst { it.id == id }
        if (i < 0) return
        val m = msgs[i].m.fresh()
        f(m)
        if (pinned?.id == id) pinned = m
        set(msgs.toMutableList().also { it[i] = Msg(m, it[i].rev + 1) })
    }

    private fun mine(m: TdApi.Message) = m.chatId == chatId && m.schedulingState == null && (topicId == 0 || (m.topicId as? TdApi.MessageTopicForum)?.forumTopicId == topicId)

    private fun onUpdate(u: TdApi.Object) {
        when (u) {
            is TdApi.UpdateNewMessage -> if (mine(u.message)) {
                if (!u.message.isOutgoing) pending = null
                if (atNewest) set(listOf(Msg(u.message)) + msgs)
                if (u.message.isOutgoing) { unreadAfter = 0; scrollTo.tryEmit(0) }
            }
            is TdApi.UpdateMessageSendSucceeded -> if (mine(u.message)) set(msgs.filterNot { it.id == u.oldMessageId || it.id == u.message.id } + Msg(u.message, 1))
            is TdApi.UpdateMessageSendFailed -> if (mine(u.message)) {
                set(msgs.filterNot { it.id == u.oldMessageId || it.id == u.message.id } + Msg(u.message, 1))
                toasts.tryEmit(t(R.string.not_sent_x, u.error.message))
            }
            is TdApi.UpdateMessageContent -> if (u.chatId == chatId) edit(u.messageId) { uz.messa.app.ui.extra.EditHistory.onEdit(chatId, it.id, it.content, u.newContent); it.content = u.newContent }
            is TdApi.UpdateMessageEdited -> if (u.chatId == chatId) edit(u.messageId) { it.editDate = u.editDate; it.replyMarkup = u.replyMarkup }
            is TdApi.UpdateMessageInteractionInfo -> if (u.chatId == chatId) edit(u.messageId) { it.interactionInfo = u.interactionInfo }
            is TdApi.UpdateMessageIsPinned -> if (u.chatId == chatId) { edit(u.messageId) { it.isPinned = u.isPinned }; viewModelScope.launch { loadPinned() } }
            is TdApi.UpdateMessageContentOpened -> if (u.chatId == chatId) edit(u.messageId) { m ->
                (m.content as? TdApi.MessageVoiceNote)?.isListened = true
                (m.content as? TdApi.MessageVideoNote)?.isViewed = true
            }
            is TdApi.UpdateDeleteMessages -> if (u.chatId == chatId && u.isPermanent && !u.fromCache) {
                val ids = u.messageIds.toSet()
                if (msgs.any { it.id in ids }) set(msgs.filterNot { it.id in ids })
                selected = selected - ids
                if (replyTo?.id in ids) replyTo = null
                if (pinned?.id in ids) viewModelScope.launch { loadPinned() }
            }
            is TdApi.UpdatePendingMessage -> if (u.chatId == chatId && u.forumTopicId == topicId) {
                pending = u
                pendingJob?.cancel()
                pendingJob = viewModelScope.launch { delay(45_000); pending = null }
            }
            is TdApi.UpdateStopMessageDraft -> if (u.chatId == chatId && pending?.draftId == u.draftId && pending?.keepOnStop != true) pending = null
            is TdApi.UpdatePoll -> msgs.find { (it.m.content as? TdApi.MessagePoll)?.poll?.id == u.poll.id }?.let { x -> edit(x.id) { (it.content as TdApi.MessagePoll).poll = u.poll } }
            is TdApi.UpdateChatReplyMarkup -> if (u.chatId == chatId) viewModelScope.launch { loadKeyboard() }
            is TdApi.UpdateForumTopicInfo -> if (u.info.chatId == chatId && u.info.forumTopicId == topicId) topic = u.info
        }
    }

    private suspend fun loadPinned() {
        pinned = if (topicId == 0) td.tryOrNull(TdApi.GetChatPinnedMessage(chatId))
        else td.tryOrNull(TdApi.SearchChatMessages(chatId, topicRef, "", null, 0, 0, 1, TdApi.SearchMessagesFilterPinned()))?.messages?.firstOrNull()
    }

    private suspend fun loadKeyboard() {
        val id = chat?.replyMarkupMessageId ?: 0
        keyboard = if (id == 0L) null else td.tryOrNull(TdApi.GetMessage(chatId, id))?.replyMarkup as? TdApi.ReplyMarkupShowKeyboard
    }

    suspend fun thread(m: TdApi.Message): TdApi.MessageThreadInfo? = try { td.send(TdApi.GetMessageThread(m.chatId, m.id)) } catch (e: TdException) { fail(e); null }

    fun message(id: Long): TdApi.Message? = msgs.find { it.id == id }?.m
    private val viewed = HashSet<Long>()
    fun viewed(ids: List<Long>) {
        val fresh = ids.filter { viewed.add(it) }
        if (fresh.isNotEmpty()) td.post(TdApi.ViewMessages(chatId, fresh.toLongArray(), if (topicId != 0) TdApi.MessageSourceForumTopicHistory() else TdApi.MessageSourceChatHistory(), false))
    }

    private fun fail(e: TdException) { toasts.tryEmit(e.message.orEmpty()) }
    private fun run(f: suspend () -> Unit) = viewModelScope.launch { try { f() } catch (e: TdException) { fail(e) } }

    /** Custom emoji entity'lari saqlanadi, TDLib ofsetlarni o'zi siljitadi. */
    private suspend fun format(s: TdApi.FormattedText): TdApi.FormattedText = td.tryOrNull(TdApi.ParseMarkdown(s)) ?: s
    /** Teskarisi: tahrirlashda qalin/kursiv yo'qolmasligi uchun. */
    private suspend fun markdown(s: TdApi.FormattedText): TdApi.FormattedText = td.tryOrNull(TdApi.GetMarkdownText(s)) ?: s
    private fun replyRef(): TdApi.InputMessageReplyTo? = replyTo?.let { TdApi.InputMessageReplyToMessage(it.id, null, 0, "") }

    fun send(text: String) = send(plain(text.trim()))

    /** Keyingi yuborish uchun bir martalik sozlama (ovozsiz, rejalashtirilgan). */
    var nextOptions: TdApi.MessageSendOptions? = null
    private fun opts() = nextOptions.also { nextOptions = null }
    fun withOptions(silent: Boolean = false, at: Int = 0, online: Boolean = false, block: () -> Unit) {
        val sched: TdApi.MessageSchedulingState? = when { online -> TdApi.MessageSchedulingStateSendWhenOnline(); at > 0 -> TdApi.MessageSchedulingStateSendAtDate(at, 0); else -> null }
        nextOptions = TdApi.MessageSendOptions(null, silent, false, false, false, 0, false, sched, 0, 0, false)
        block()
        if (sched != null) { toasts.tryEmit(t(R.string.message_scheduled)); viewModelScope.launch { delay(600); loadScheduled() } }
        nextOptions = null
    }

    // ---- Rejalashtirilgan xabarlar ----
    var scheduled by mutableStateOf<List<TdApi.Message>>(emptyList()); private set
    fun loadScheduled() = viewModelScope.launch { scheduled = td.tryOrNull(TdApi.GetChatScheduledMessages(chatId))?.messages?.toList().orEmpty() }
    fun sendScheduledNow(m: TdApi.Message) = run { td.send(TdApi.EditMessageSchedulingState(chatId, m.id, null)); delay(400); loadScheduled() }
    fun reschedule(m: TdApi.Message, at: Int) = run { td.send(TdApi.EditMessageSchedulingState(chatId, m.id, TdApi.MessageSchedulingStateSendAtDate(at, 0))); loadScheduled() }
    fun deleteScheduled(m: TdApi.Message) = run { td.send(TdApi.DeleteMessages(chatId, longArrayOf(m.id), true)); loadScheduled() }

    fun sendContact(u: TdApi.User) = post(TdApi.InputMessageContact(TdApi.Contact(u.phoneNumber, u.firstName, u.lastName, "", u.id)))
    fun sendLiveLocation(lat: Double, lon: Double, period: Int) {
        val reply = replyRef(); replyTo = null
        run {
            val m = td.send(TdApi.SendMessage(chatId, topicRef, reply, opts(), null, TdApi.InputMessageLiveLocation(TdApi.LiveLocation(TdApi.Location(lat, lon, 0.0), period, 0, 0))))
            uz.messa.app.MessaApp.instance.live.track(m, period)
        }
    }

    fun send(text: TdApi.FormattedText) {
        val edit = editing
        if (edit != null) {
            if (text.text.isBlank() && edit.content is TdApi.MessageText) return
            editing = null
            run {
                val f = format(text)
                if (edit.content is TdApi.MessageText) td.send(TdApi.EditMessageText(chatId, edit.id, null, TdApi.InputMessageText(f, null, false)))
                else td.send(TdApi.EditMessageCaption(chatId, edit.id, null, f, false))
            }
            return
        }
        val files = attachments
        val reply = replyRef()
        val o = opts()
        attachments = emptyList(); replyTo = null
        if (files.isEmpty() && text.text.isBlank()) return
        run {
            val cap = if (text.text.isBlank()) null else format(text)
            if (files.isEmpty()) {
                // Telegram chegarasi 4096 belgi; uzun matn bo'laklarga bo'linadi
                val parts = cap!!.text.length.let { if (it <= 4096) listOf(cap) else cap.text.chunked(4096).map { p -> plain(p) } }
                parts.forEachIndexed { i, p -> td.send(TdApi.SendMessage(chatId, topicRef, if (i == 0) reply else null, o, null, TdApi.InputMessageText(p, null, true))) }
            } else {
                val contents = withContext(Dispatchers.IO) { files.mapIndexed { i, a -> content(a, if (i == 0) cap else null) } }
                // Hujjatlar va media bitta albomga aralashtirilmaydi
                val media = files.zip(contents)
                media.groupBy { it.first.kind == Kind.File }.values.forEach { g ->
                    g.chunked(10).forEach { ch ->
                        if (ch.size == 1) td.send(TdApi.SendMessage(chatId, topicRef, reply, o, null, ch[0].second))
                        else td.send(TdApi.SendMessageAlbum(chatId, topicRef, reply, o, ch.map { it.second }.toTypedArray()))
                    }
                }
            }
        }
    }

    private fun content(a: Attachment, cap: TdApi.FormattedText?): TdApi.InputMessageContent {
        val f = TdApi.InputFileLocal(a.file.path)
        return when (a.kind) {
            Kind.Photo -> {
                val p = preparePhoto(a.file)
                TdApi.InputMessagePhoto(TdApi.InputPhoto(TdApi.InputFileLocal(p.first.path), null, null, IntArray(0), p.second, p.third), cap, false, null, false)
            }
            Kind.Video -> {
                val v = videoInfo(a.file)
                TdApi.InputMessageVideo(TdApi.InputVideo(f, null, null, 0, IntArray(0), v.third, v.first, v.second, true), cap, false, null, false)
            }
            Kind.File -> TdApi.InputMessageDocument(TdApi.InputDocument(f, null, false), cap)
        }
    }

    fun sendVoice(r: Recording) = post(TdApi.InputMessageVoiceNote(TdApi.InputVoiceNote(TdApi.InputFileLocal(r.file.path), r.seconds, r.waveform), null, null))
    fun sendSticker(s: TdApi.Sticker) = post(TdApi.InputMessageSticker(TdApi.InputSticker(TdApi.InputFileId(s.sticker.id), null, s.width, s.height), s.emoji))
    fun sendGif(a: TdApi.Animation) = post(TdApi.InputMessageAnimation(TdApi.InputAnimation(TdApi.InputFileId(a.animation.id), null, IntArray(0), a.duration, a.width, a.height), null, false, false))
    fun sendVenue(v: TdApi.Venue) = post(TdApi.InputMessageVenue(v))
    fun sendLocation(lat: Double, lon: Double) = post(TdApi.InputMessageLocation(TdApi.Location(lat, lon, 0.0)))
    fun sendPoll(q: String, options: List<String>, anonymous: Boolean, multi: Boolean) = post(
        TdApi.InputMessagePoll(
            plain(q), options.map { TdApi.InputPollOption(plain(it), null) }.toTypedArray(), null, null, anonymous, multi, true, false, emptyArray(), false, false,
            TdApi.InputPollTypeRegular(false), 0, 0, false,
        ),
    )

    private fun post(c: TdApi.InputMessageContent) {
        val reply = replyRef()
        val o = opts()
        replyTo = null
        run { td.send(TdApi.SendMessage(chatId, topicRef, reply, o, null, c)) }
    }

    private var lastTyping = 0L
    fun typing(a: TdApi.ChatAction = TdApi.ChatActionTyping()) {
        val now = System.currentTimeMillis()
        if (now - lastTyping < 4000 && a is TdApi.ChatActionTyping) return
        lastTyping = now
        td.post(TdApi.SendChatAction(chatId, topicRef, "", a))
    }

    fun react(x: TdApi.Message, r: TdApi.ReactionType) = run {
        // Albomda reaksiyalar birinchi xabarga tegishli
        val m = if (x.mediaAlbumId == 0L) message(x.id) ?: x else msgs.lastOrNull { it.m.mediaAlbumId == x.mediaAlbumId }?.m ?: x
        val chosen = m.interactionInfo?.reactions?.reactions?.any { it.isChosen && sameReaction(it.type, r) } == true
        if (chosen) td.send(TdApi.RemoveMessageReaction(chatId, m.id, r)) else td.send(TdApi.AddMessageReaction(chatId, m.id, r, false, true))
    }

    fun delete(ids: Collection<Long>, revoke: Boolean) { selected = emptySet(); run { td.send(TdApi.DeleteMessages(chatId, ids.toLongArray(), revoke)) } }
    fun pin(m: TdApi.Message) = run { if (m.isPinned) td.send(TdApi.UnpinChatMessage(chatId, m.id)) else td.send(TdApi.PinChatMessage(chatId, m.id, false, false)) }
    fun vote(m: TdApi.Message, options: List<Int>) = run { td.send(TdApi.SetPollAnswer(chatId, m.id, options.toIntArray())) }
    fun opened(m: TdApi.Message) { td.post(TdApi.OpenMessageContent(chatId, m.id)) }
    fun join() = run {
        when (td.send(TdApi.JoinChat(chatId))) {
            is TdApi.ChatJoinResultRequestSent -> toasts.tryEmit(t(R.string.request_sent))
            is TdApi.ChatJoinResultDeclined -> toasts.tryEmit(t(R.string.request_declined))
            is TdApi.ChatJoinResultGuardBotApprovalRequired -> toasts.tryEmit(t(R.string.joining_requires_bot_approval))
            else -> Unit
        }
    }
    fun unblock(sender: TdApi.MessageSender) = run { td.send(TdApi.SetMessageSenderBlockList(sender, null)) }
    fun resend(m: TdApi.Message) = run { td.send(TdApi.ResendMessages(chatId, longArrayOf(m.id), null, 0)) }
    fun setTtl(sec: Int) = run { td.send(TdApi.SetChatMessageAutoDeleteTime(chatId, sec)) }
    fun clearHistory(revoke: Boolean) = run { td.send(TdApi.DeleteChatHistory(chatId, false, revoke)); reload() }
    fun transcribe(m: TdApi.Message) = run { td.send(TdApi.RecognizeSpeech(chatId, m.id)) }

    /** Ekran bajaradigan bot amallari (mini-ilova, parol, to'lov, tanlash). */
    val botEvents = MutableSharedFlow<uz.messa.app.ui.bot.BotEvent>(extraBufferCapacity = 8)
    var botInfo by mutableStateOf<TdApi.BotInfo?>(null); private set
    val botUserId: Long get() = chat?.let { c -> store.user(c)?.takeIf { it.type is TdApi.UserTypeBot }?.id } ?: 0L

    fun press(m: TdApi.Message, t: TdApi.InlineKeyboardButtonType, open: (Link) -> Unit) {
        val bot = if (m.viaBotUserId != 0L) m.viaBotUserId else (m.senderId as? TdApi.MessageSenderUser)?.userId ?: botUserId
        val username = store.users[bot]?.usernames?.activeUsernames?.firstOrNull().orEmpty()
        when (t) {
            is TdApi.InlineKeyboardButtonTypeUrl -> open(Link.Url(t.url))
            is TdApi.InlineKeyboardButtonTypeLoginUrl -> open(Link.Url(t.url))
            is TdApi.InlineKeyboardButtonTypeCopyText -> open(Link.Copy(t.text))
            is TdApi.InlineKeyboardButtonTypeUser -> open(Link.User(t.userId))
            is TdApi.InlineKeyboardButtonTypeWebApp -> botEvents.tryEmit(uz.messa.app.ui.bot.BotEvent.WebApp(bot, t.url))
            is TdApi.InlineKeyboardButtonTypeSwitchInline -> botEvents.tryEmit(uz.messa.app.ui.bot.BotEvent.InlineQuery("@$username ${t.query}"))
            is TdApi.InlineKeyboardButtonTypeCallbackWithPassword -> botEvents.tryEmit(uz.messa.app.ui.bot.BotEvent.Password(m.id, t.data))
            is TdApi.InlineKeyboardButtonTypeBuy -> botEvents.tryEmit(uz.messa.app.ui.bot.BotEvent.Pay(TdApi.InputInvoiceMessage(chatId, m.id)))
            is TdApi.InlineKeyboardButtonTypeDisabled -> Unit
            is TdApi.InlineKeyboardButtonTypeCallback -> answer(m.id, TdApi.CallbackQueryPayloadData(t.data), open)
            is TdApi.InlineKeyboardButtonTypeCallbackGame -> (m.content as? TdApi.MessageGame)?.let { answer(m.id, TdApi.CallbackQueryPayloadGame(it.game.shortName), open) }
            else -> toasts.tryEmit(t(R.string.this_button_type_is_not_supported_yet))
        }
    }

    fun answer(messageId: Long, payload: TdApi.CallbackQueryPayload, open: (Link) -> Unit) = run {
        val a = td.send(TdApi.GetCallbackQueryAnswer(chatId, messageId, payload))
        if (a.text.isNotEmpty()) toasts.tryEmit(a.text)
        if (a.url.isNotEmpty()) open(Link.Url(a.url))
    }

    /** Pastki (reply) klaviatura tugmasi. */
    fun keyboardPress(b: TdApi.KeyboardButton) {
        val source = TdApi.KeyboardButtonSourceMessage(chatId, chat?.replyMarkupMessageId ?: 0)
        when (val k = b.type) {
            is TdApi.KeyboardButtonTypeText -> send(b.text)
            is TdApi.KeyboardButtonTypeRequestPhoneNumber -> botEvents.tryEmit(uz.messa.app.ui.bot.BotEvent.SharePhone())
            is TdApi.KeyboardButtonTypeRequestLocation -> botEvents.tryEmit(uz.messa.app.ui.bot.BotEvent.Location)
            is TdApi.KeyboardButtonTypeRequestPoll -> botEvents.tryEmit(uz.messa.app.ui.bot.BotEvent.Poll)
            is TdApi.KeyboardButtonTypeRequestUsers -> botEvents.tryEmit(uz.messa.app.ui.bot.BotEvent.PickUsers(k, source))
            is TdApi.KeyboardButtonTypeRequestChat -> botEvents.tryEmit(uz.messa.app.ui.bot.BotEvent.PickChat(k, source))
            is TdApi.KeyboardButtonTypeWebApp -> botEvents.tryEmit(uz.messa.app.ui.bot.BotEvent.WebApp(botUserId, k.url, keyboard = true, buttonText = b.text))
            else -> toasts.tryEmit(t(R.string.this_button_type_is_not_supported_yet))
        }
    }

    fun sharePhone() = store.me?.let { me -> post(TdApi.InputMessageContact(TdApi.Contact(me.phoneNumber, me.firstName, me.lastName, "", me.id))) }
    fun shareUsers(e: uz.messa.app.ui.bot.BotEvent.PickUsers, ids: List<Long>) = run { td.send(TdApi.ShareUsersWithBot(e.source, e.button.id, ids.toLongArray(), false)) }
    fun shareChat(e: uz.messa.app.ui.bot.BotEvent.PickChat, id: Long) = run { td.send(TdApi.ShareChatWithBot(e.source, e.button.id, id, false)) }

    // ---- "@bot so'rov" inline rejimi ----
    var inline by mutableStateOf<TdApi.InlineQueryResults?>(null); private set
    private var inlineJob: Job? = null
    private val inlineBots = HashMap<String, Long>()
    private val inlineRe = Regex("""^@(\w{4,32})\s([\s\S]*)$""")

    fun inlineQuery(text: String) {
        inlineJob?.cancel()
        val m = inlineRe.find(text)
        if (m == null) { inline = null; return }
        val name = m.groupValues[1]; val q = m.groupValues[2]
        inlineJob = viewModelScope.launch {
            delay(300)
            val id = inlineBots[name] ?: run {
                val u = td.tryOrNull(TdApi.SearchPublicChat(name))?.let { store.user(it) }
                (if ((u?.type as? TdApi.UserTypeBot)?.isInline == true) u.id else 0L).also { inlineBots[name] = it }
            }
            inlineBotId = id
            inline = if (id == 0L) null else td.tryOrNull(TdApi.GetInlineQueryResults(id, chatId, null, q, ""))
        }
    }

    var inlineBotId = 0L; private set

    /** Natijalar ustidagi "botni boshlash" tugmasi: bot bilan shaxsiy chat ochiladi va /start parametr yuboriladi. */
    fun startInlineBot(parameter: String) = run {
        val c = td.send(TdApi.CreatePrivateChat(inlineBotId, false))
        td.send(TdApi.SendBotStartMessage(inlineBotId, c.id, parameter))
        botEvents.tryEmit(uz.messa.app.ui.bot.BotEvent.OpenChat(c.id))
    }

    fun sendInline(r: TdApi.InlineQueryResult) {
        val res = inline ?: return
        inline = null; inlineJob?.cancel()
        val reply = replyRef(); replyTo = null
        run { td.send(TdApi.SendInlineQueryResultMessage(chatId, topicRef, reply, null, res.inlineQueryId, uz.messa.app.ui.bot.resultId(r), false)) }
    }

    fun loadBotInfo() = viewModelScope.launch { if (botUserId != 0L) botInfo = td.tryOrNull(TdApi.GetUserFullInfo(botUserId))?.botInfo }

    /** Yuklangan xabarlardan, eskidan yangiga. */
    fun audioQueue(): List<Track> = msgs.reversed().mapNotNull { x -> (x.m.content as? TdApi.MessageAudio)?.let { Track.of(it.audio, "a${x.m.chatId}_${x.id}_") } }
    fun voiceQueue(from: Long): List<Track> = msgs.reversed().filter { it.id >= from }.mapNotNull { x -> (x.m.content as? TdApi.MessageVoiceNote)?.let { Track.of(it.voiceNote, "v${x.m.chatId}_${x.id}", store.senderName(x.m.senderId)) } }

    fun search(q: String, filter: TdApi.SearchMessagesFilter? = null, sender: TdApi.MessageSender? = null) {
        if (q.isBlank() && filter == null && sender == null) { searchIds = emptyList(); searchResults = emptyList(); return }
        run {
            val r = td.send(TdApi.SearchChatMessages(chatId, topicRef, q.trim(), sender, 0, 0, 100, filter)).messages.toList()
            searchResults = r; searchIds = r.map { it.id }
            searchIds.firstOrNull()?.let { jump(it, true) } ?: toasts.tryEmit(t(R.string.not_found))
        }
    }
    fun clearSearch() { searchIds = emptyList(); searchResults = emptyList() }

    fun saveDraft(f: TdApi.FormattedText) {
        if (editing != null) return
        val t = f.text
        if (savedDraft == null || t == savedDraft) return
        savedDraft = t
        val d = if (t.isEmpty() && replyTo == null) null else TdApi.DraftMessage(replyRef(), (System.currentTimeMillis() / 1000).toInt(), TdApi.DraftMessageContentText(f, null), 0, null)
        td.post(TdApi.SetChatDraftMessage(chatId, topicRef, d))
    }

    fun startEdit(m: TdApi.Message) { editing = m; replyTo = null; viewModelScope.launch { initialText = m.content.caption()?.let { markdown(it) } ?: plain("") } }

    override fun onCleared() { td.post(TdApi.CloseChat(chatId)) }
}

fun sameReaction(a: TdApi.ReactionType, b: TdApi.ReactionType) = when (a) {
    is TdApi.ReactionTypeEmoji -> b is TdApi.ReactionTypeEmoji && a.emoji == b.emoji
    is TdApi.ReactionTypeCustomEmoji -> b is TdApi.ReactionTypeCustomEmoji && a.customEmojiId == b.customEmojiId
    else -> a.javaClass == b.javaClass
}

/** Server HEIC va juda katta rasmlarni qabul qilmaydi: 2560px JPEG'ga o'giramiz, EXIF burilishini qo'llaymiz. */
fun preparePhoto(src: File): Triple<File, Int, Int> {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(src.path, o)
    val deg = runCatching { ExifInterface(src.path).rotationDegrees }.getOrDefault(0)
    val big = maxOf(o.outWidth, o.outHeight)
    if (o.outMimeType == "image/jpeg" && deg == 0 && big in 1..2560 && src.length() < 5_000_000) return Triple(src, o.outWidth, o.outHeight)
    var sample = 1
    while (big / (sample * 2) >= 2560) sample *= 2
    val bmp = BitmapFactory.decodeFile(src.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return Triple(src, o.outWidth.coerceAtLeast(0), o.outHeight.coerceAtLeast(0))
    val k = minOf(1f, 2560f / maxOf(bmp.width, bmp.height))
    val res = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postScale(k, k); postRotate(deg.toFloat()) }, true)
    val out = File(src.parentFile, "p_${System.nanoTime()}.jpg")
    out.outputStream().use { res.compress(Bitmap.CompressFormat.JPEG, 87, it) }
    return Triple(out, res.width, res.height)
}

/** (eni, bo'yi, davomiyligi) - burilish hisobga olingan. */
fun videoInfo(f: File): Triple<Int, Int, Int> = MediaMetadataRetriever().let { r ->
    try {
        r.setDataSource(f.path)
        fun int(k: Int) = r.extractMetadata(k)?.toIntOrNull() ?: 0
        val w = int(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH); val h = int(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
        val rot = int(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
        val d = (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0) / 1000
        if (rot == 90 || rot == 270) Triple(h, w, d.toInt()) else Triple(w, h, d.toInt())
    } catch (e: Exception) { Triple(0, 0, 0) } finally { r.release() }
}

suspend fun attach(context: Context, uri: Uri, forceFile: Boolean): Attachment? = withContext(Dispatchers.IO) {
    runCatching {
        val cr = context.contentResolver
        val mime = cr.getType(uri).orEmpty()
        val name = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "fayl"
        val safe = name.replace(Regex("[/\\\\\\u0000]"), "_").take(120)
        val dir = File(context.cacheDir, "up/${System.nanoTime()}").apply { mkdirs() }
        val f = File(dir, safe)
        cr.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
        val kind = when { forceFile -> Kind.File; mime.startsWith("video/") -> Kind.Video; mime.startsWith("image/") && mime != "image/gif" -> Kind.Photo; else -> Kind.File }
        Attachment(f, kind, safe)
    }.getOrNull()
}
