package uz.messa.app.ui.chats

import uz.messa.app.i18n.t
import uz.messa.app.R
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.MessaApp
import uz.messa.app.td.Fmt
import uz.messa.app.td.Store
import uz.messa.app.td.preview
import uz.messa.app.td.senderName
import uz.messa.app.td.service
import uz.messa.app.td.title
import uz.messa.app.td.typingText
import uz.messa.app.ui.emoji.EmojiSpan
import uz.messa.app.ui.emoji.emojiId
import uz.messa.app.ui.emoji.previewSpans
import uz.messa.app.ui.emoji.spans

enum class Sent { None, Pending, Failed, Sent, Read }

@Immutable
data class ChatRow(
    val id: Long, val title: String, val author: String?, val text: String, val time: String, val unread: Int, val markedUnread: Boolean, val mentions: Int,
    val reactions: Int, val muted: Boolean, val pinned: Boolean, val online: Boolean, val verified: Boolean, val secret: Boolean, val typing: Boolean,
    val draft: Boolean, val sent: Sent, val forum: Boolean, val story: Int, val photoId: Int,
    val spans: List<EmojiSpan> = emptyList(), val status: Long = 0,
)

/** story: 0 - yo'q, 1 - ko'rilgan, 2 - yangi. */
fun Store.row(c: TdApi.Chat, pinned: Boolean): ChatRow {
    val m = c.lastMessage
    val typing = typingText(c)
    val draft = (c.draftMessage?.content as? TdApi.DraftMessageContentText)?.text?.text?.takeIf { it.isNotBlank() }
    val group = c.type is TdApi.ChatTypeBasicGroup || (c.type as? TdApi.ChatTypeSupergroup)?.isChannel == false
    val service = m?.let { service(it.content, it.senderId) }
    val secretState = secret(c)?.state
    val text = typing ?: draft ?: service ?: preview(m?.content).ifEmpty {
        when (secretState) {
            is TdApi.SecretChatStatePending -> t(R.string.waiting_for_key_exchange_2)
            is TdApi.SecretChatStateReady -> t(R.string.secret_chat_is_ready)
            is TdApi.SecretChatStateClosed -> t(R.string.secret_chat_closed_2)
            else -> ""
        }
    }
    val spans = when { typing != null -> emptyList(); draft != null -> (c.draftMessage?.content as? TdApi.DraftMessageContentText)?.text.spans(); service != null -> emptyList(); else -> previewSpans(m?.content).second }
    val author = when {
        typing != null || service != null && draft == null -> null
        draft != null -> t(R.string.draft)
        m == null -> null
        m.isOutgoing && !isSelf(c) && !m.isChannelPost -> t(R.string.you)
        group -> senderName(m.senderId).substringBefore(' ').ifEmpty { null }
        else -> null
    }
    val u = user(c)
    val st = activeStories[c.id]
    return ChatRow(
        c.id, title(c), author, text.replace('\n', ' '), Fmt.short(m?.date ?: c.draftMessage?.date ?: 0), c.unreadCount, c.isMarkedAsUnread, c.unreadMentionCount, c.unreadReactionCount,
        isMuted(c), pinned, u?.status is TdApi.UserStatusOnline && !isSelf(c) && u.id != 777000L && u.type !is TdApi.UserTypeBot,
        u?.verificationStatus?.isVerified == true || supergroup(c)?.verificationStatus?.isVerified == true, c.type is TdApi.ChatTypeSecret, typing != null, draft != null && typing == null,
        when {
            m == null || !m.isOutgoing || draft != null || isSelf(c) || m.isChannelPost -> Sent.None
            m.sendingState is TdApi.MessageSendingStatePending -> Sent.Pending
            m.sendingState is TdApi.MessageSendingStateFailed -> Sent.Failed
            m.id <= c.lastReadOutboxMessageId -> Sent.Read
            else -> Sent.Sent
        },
        supergroup(c)?.isForum == true, if (st == null) 0 else if (st.stories.any { it.storyId > st.maxReadStoryId }) 2 else 1, c.photo?.small?.id ?: 0,
        spans, if (isSelf(c)) 0 else (c.emojiStatus ?: u?.emojiStatus).emojiId(),
    )
}

class ChatListModel(private val archive: Boolean, initial: TdApi.ChatList? = null) : ViewModel() {
    private val app = MessaApp.instance
    private val store = app.store
    val list = MutableStateFlow<TdApi.ChatList>(initial ?: if (archive) TdApi.ChatListArchive() else TdApi.ChatListMain())
    var loading by mutableStateOf(false); private set
    var selected by mutableStateOf(setOf<Long>())
    private var loadJob: Job? = null
    private val done = HashSet<String>()

    /** null - hali birinchi yuklash tugamagan. */
    val rows = combine(store.revision.transform { emit(it); delay(90) }, list, store.typing, store.storyRevision) { _, l, _, _ ->
        store.chats.values.mapNotNull { c ->
            val p = synchronized(c) { c.positions.find { Store.same(it.list, l) && it.order != 0L } } ?: return@mapNotNull null
            p to c
        }.sortedWith(compareByDescending<Pair<TdApi.ChatPosition, TdApi.Chat>> { it.first.order }.thenByDescending { it.second.id }).map { (p, c) -> store.row(c, p.isPinned) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    init {
        select(list.value)
        if (!archive && list.value is TdApi.ChatListMain) { app.td.post(TdApi.LoadActiveStories(TdApi.StoryListMain())); app.td.post(TdApi.LoadChats(TdApi.ChatListArchive(), 20)) }
    }

    fun select(l: TdApi.ChatList) { list.value = l; selected = emptySet(); loadMore() }

    fun loadMore() {
        val l = list.value
        if (Store.listKey(l) in done) return
        if (loadJob?.isActive == true) loadJob?.cancel()
        loadJob = viewModelScope.launch {
            loading = true
            val me = coroutineContext[Job]
            try { app.td.send(TdApi.LoadChats(l, 40)) } catch (e: uz.messa.app.td.TdException) { if (e.code == 404) done += Store.listKey(l) } finally { if (loadJob === me || loadJob == null) loading = false }
        }
    }

    fun toggle(id: Long) { selected = if (id in selected) selected - id else selected + id }

    private inline fun each(f: (TdApi.Chat) -> Unit) { selected.mapNotNull { store.chats[it] }.forEach(f); selected = emptySet() }

    fun pin() { val l = list.value; each { c -> app.td.post(TdApi.ToggleChatIsPinned(l, c.id, c.positions.none { Store.same(it.list, l) && it.isPinned })) } }
    fun mute() = each { setMuted(it, !store.isMuted(it)) }
    fun read() = each { markRead(it, it.unreadCount > 0 || it.isMarkedAsUnread) }
    fun archiveToggle() = each { c -> archive(c.id) }
    fun archive(id: Long) = app.td.post(TdApi.AddChatToList(id, if (archive) TdApi.ChatListMain() else TdApi.ChatListArchive()))
    val isArchive get() = archive
    fun togglePin(id: Long) { val l = list.value; store.chats[id]?.let { c -> app.td.post(TdApi.ToggleChatIsPinned(l, c.id, c.positions.none { Store.same(it.list, l) && it.isPinned })) } }
    fun toggleRead(id: Long) { store.chats[id]?.let { markRead(it, it.unreadCount > 0 || it.isMarkedAsUnread) } }
    fun delete(revoke: Boolean) = each { c -> deleteChat(c, revoke) }

    private fun markRead(c: TdApi.Chat, read: Boolean) {
        if (read) {
            c.lastMessage?.let { app.td.post(TdApi.ViewMessages(c.id, longArrayOf(it.id), TdApi.MessageSourceChatList(), true)) }
            app.td.post(TdApi.ToggleChatIsMarkedAsUnread(c.id, false))
        } else app.td.post(TdApi.ToggleChatIsMarkedAsUnread(c.id, true))
    }
}

fun setMuted(c: TdApi.Chat, muted: Boolean, seconds: Int = Int.MAX_VALUE) {
    val s = c.notificationSettings
    MessaApp.instance.td.post(
        TdApi.SetChatNotificationSettings(
            c.id,
            TdApi.ChatNotificationSettings(
                false, if (muted) seconds else 0, s.useDefaultSound, s.soundId, s.useDefaultShowPreview, s.showPreview, s.useDefaultMuteStories, s.muteStories,
                s.useDefaultStorySound, s.storySoundId, s.useDefaultShowStoryPoster, s.showStoryPoster, s.useDefaultDisablePinnedMessageNotifications,
                s.disablePinnedMessageNotifications, s.useDefaultDisableMentionNotifications, s.disableMentionNotifications,
            ),
        ),
    )
}

fun deleteChat(c: TdApi.Chat, revoke: Boolean) {
    val td = MessaApp.instance.td
    when (val t = c.type) {
        is TdApi.ChatTypeSecret -> td.post(TdApi.CloseSecretChat(t.secretChatId)) { td.post(TdApi.DeleteChatHistory(c.id, true, revoke)) }
        is TdApi.ChatTypePrivate -> td.post(TdApi.DeleteChatHistory(c.id, true, revoke))
        is TdApi.ChatTypeBasicGroup -> td.post(TdApi.LeaveChat(c.id)) { td.post(TdApi.DeleteChatHistory(c.id, true, false)) }
        else -> td.post(TdApi.LeaveChat(c.id))
    }
}

data class SearchResult(val local: List<Long> = emptyList(), val global: List<Long> = emptyList(), val messages: List<TdApi.Message> = emptyList(), val busy: Boolean = false)

class SearchModel : ViewModel() {
    private val td = MessaApp.instance.td
    var result by mutableStateOf(SearchResult()); private set
    private var job: Job? = null

    fun query(q: String) {
        job?.cancel()
        val s = q.trim()
        job = viewModelScope.launch {
            if (s.isEmpty()) {
                result = SearchResult(local = td.tryOrNull(TdApi.SearchRecentlyFoundChats("", null, 20))?.chatIds?.toList().orEmpty())
                return@launch
            }
            delay(250)
            result = result.copy(busy = true)
            val local = td.tryOrNull(TdApi.SearchChats(s, null, 20))?.chatIds?.toList().orEmpty()
            val contacts = td.tryOrNull(TdApi.SearchContacts(s, 20))?.userIds?.toList().orEmpty().mapNotNull { td.tryOrNull(TdApi.CreatePrivateChat(it, false))?.id }
            result = SearchResult(local = (local + contacts).distinct(), busy = true)
            val global = if (s.length >= 4) td.tryOrNull(TdApi.SearchPublicChats(s, null))?.chatIds?.toList().orEmpty() else emptyList()
            result = result.copy(global = global - result.local.toSet())
            val msgs = td.tryOrNull(TdApi.SearchMessages(null, s, "", 30, null, null, 0, 0))?.messages?.toList().orEmpty()
            result = result.copy(messages = msgs, busy = false)
        }
    }
}
