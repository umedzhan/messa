package uz.messa.app.td

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.drinkless.tdlib.TdApi
import java.util.concurrent.ConcurrentHashMap

data class TypingKey(val chatId: Long, val topicId: Int)
data class Typing(val sender: TdApi.MessageSender, val action: TdApi.ChatAction)

/** TDLib yuborgan ob'ektlarning xotiradagi nusxasi. Yozish faqat TDLib oqimidan. */
class Store {
    val users = ConcurrentHashMap<Long, TdApi.User>()
    val chats = ConcurrentHashMap<Long, TdApi.Chat>()
    val supergroups = ConcurrentHashMap<Long, TdApi.Supergroup>()
    val basicGroups = ConcurrentHashMap<Long, TdApi.BasicGroup>()
    val secretChats = ConcurrentHashMap<Int, TdApi.SecretChat>()
    val activeStories = ConcurrentHashMap<Long, TdApi.ChatActiveStories>()
    val onlineCounts = ConcurrentHashMap<Long, Int>()
    private val files = ConcurrentHashMap<Int, MutableStateFlow<TdApi.File>>()
    private val scopes = ConcurrentHashMap<Class<*>, TdApi.ScopeNotificationSettings>()

    /** Har qanday chat/foydalanuvchi o'zgarishida ortadi; UI shu orqali qayta hisoblaydi. */
    val revision = MutableStateFlow(0L)
    val storyRevision = MutableStateFlow(0L)
    val folders = MutableStateFlow<List<TdApi.ChatFolderInfo>>(emptyList())
    val mainListPosition = MutableStateFlow(0)
    val connection = MutableStateFlow<TdApi.ConnectionState>(TdApi.ConnectionStateConnecting())
    val typing = MutableStateFlow<Map<TypingKey, List<Typing>>>(emptyMap())
    val unread = MutableStateFlow<Map<String, Int>>(emptyMap())
    val accentColors = MutableStateFlow<Map<Int, TdApi.AccentColor>>(emptyMap())
    val accentIds = MutableStateFlow<List<Int>>(emptyList())
    val profileColors = MutableStateFlow<Map<Int, TdApi.ProfileAccentColor>>(emptyMap())
    val profileIds = MutableStateFlow<List<Int>>(emptyList())
    val myId = MutableStateFlow(0L)
    val storiesStealthUntil = MutableStateFlow(0)
    val stars = MutableStateFlow(0L)
    /** Standart chat foni (yorug'/qorong'i) va emoji mavzulari. */
    val defaultBg = MutableStateFlow<Pair<TdApi.Background?, TdApi.Background?>>(null to null)
    val chatThemes = MutableStateFlow<List<TdApi.EmojiChatTheme>>(emptyList())
    val savedTags = MutableStateFlow<List<TdApi.SavedMessagesTag>>(emptyList())

    /** Sessiya davomida o`zgarmaydi, kompozitsiyada o`qish xavfsiz. */
    val selfId: Long get() = myId.value
    val me: TdApi.User? get() = users[myId.value]

    fun file(f: TdApi.File): StateFlow<TdApi.File> = files.getOrPut(f.id) { MutableStateFlow(f) }

    fun clear() {
        listOf(users, chats, supergroups, basicGroups, secretChats, activeStories, onlineCounts, files, scopes).forEach { it.clear() }
        folders.value = emptyList(); typing.value = emptyMap(); unread.value = emptyMap(); myId.value = 0
        bump(); bumpStories()
    }

    private fun bump() { revision.value++ }
    private fun bumpStories() { storyRevision.value++ }
    private inline fun chat(id: Long, f: (TdApi.Chat) -> Unit) { chats[id]?.let { synchronized(it) { f(it) }; bump() } }

    fun apply(u: TdApi.Object) {
        when (u) {
            is TdApi.UpdateUser -> { users[u.user.id] = u.user; bump() }
            is TdApi.UpdateUserStatus -> { users[u.userId]?.status = u.status; bump() }
            is TdApi.UpdateBasicGroup -> { basicGroups[u.basicGroup.id] = u.basicGroup; bump() }
            is TdApi.UpdateSupergroup -> { supergroups[u.supergroup.id] = u.supergroup; bump() }
            is TdApi.UpdateSecretChat -> { secretChats[u.secretChat.id] = u.secretChat; bump() }
            is TdApi.UpdateNewChat -> { chats[u.chat.id] = u.chat; bump() }
            is TdApi.UpdateChatTitle -> chat(u.chatId) { it.title = u.title }
            is TdApi.UpdateChatPhoto -> chat(u.chatId) { it.photo = u.photo }
            is TdApi.UpdateChatPermissions -> chat(u.chatId) { it.permissions = u.permissions }
            is TdApi.UpdateChatLastMessage -> chat(u.chatId) { it.lastMessage = u.lastMessage; it.positions = u.positions }
            is TdApi.UpdateChatPosition -> chat(u.chatId) { c ->
                val rest = c.positions.filterNot { same(it.list, u.position.list) }
                c.positions = (if (u.position.order != 0L) rest + u.position else rest).toTypedArray()
            }
            is TdApi.UpdateChatReadInbox -> chat(u.chatId) { it.lastReadInboxMessageId = u.lastReadInboxMessageId; it.unreadCount = u.unreadCount }
            is TdApi.UpdateChatReadOutbox -> chat(u.chatId) { it.lastReadOutboxMessageId = u.lastReadOutboxMessageId }
            is TdApi.UpdateChatActionBar -> chat(u.chatId) { it.actionBar = u.actionBar }
            is TdApi.UpdateChatAvailableReactions -> chat(u.chatId) { it.availableReactions = u.availableReactions }
            is TdApi.UpdateChatDraftMessage -> chat(u.chatId) { it.draftMessage = u.draftMessage; it.positions = u.positions }
            is TdApi.UpdateChatEmojiStatus -> chat(u.chatId) { it.emojiStatus = u.emojiStatus }
            is TdApi.UpdateChatMessageAutoDeleteTime -> chat(u.chatId) { it.messageAutoDeleteTime = u.messageAutoDeleteTime }
            is TdApi.UpdateChatNotificationSettings -> chat(u.chatId) { it.notificationSettings = u.notificationSettings }
            is TdApi.UpdateChatReplyMarkup -> chat(u.chatId) { it.replyMarkupMessageId = u.replyMarkupMessage?.id ?: 0 }
            is TdApi.UpdateChatUnreadMentionCount -> chat(u.chatId) { it.unreadMentionCount = u.unreadMentionCount }
            is TdApi.UpdateMessageMentionRead -> chat(u.chatId) { it.unreadMentionCount = u.unreadMentionCount }
            is TdApi.UpdateChatUnreadReactionCount -> chat(u.chatId) { it.unreadReactionCount = u.unreadReactionCount }
            is TdApi.UpdateChatIsMarkedAsUnread -> chat(u.chatId) { it.isMarkedAsUnread = u.isMarkedAsUnread }
            is TdApi.UpdateChatViewAsTopics -> chat(u.chatId) { it.viewAsTopics = u.viewAsTopics }
            is TdApi.UpdateChatBlockList -> chat(u.chatId) { it.blockList = u.blockList }
            is TdApi.UpdateChatHasProtectedContent -> chat(u.chatId) { it.hasProtectedContent = u.hasProtectedContent }
            is TdApi.UpdateChatBackground -> chat(u.chatId) { it.background = u.background }
            is TdApi.UpdateChatTheme -> chat(u.chatId) { it.theme = u.theme }
            is TdApi.UpdateChatVideoChat -> chat(u.chatId) { it.videoChat = u.videoChat }
            is TdApi.UpdateDefaultBackground -> defaultBg.value = if (u.forDarkTheme) defaultBg.value.first to u.background else u.background to defaultBg.value.second
            is TdApi.UpdateEmojiChatThemes -> chatThemes.value = u.chatThemes.toList()
            is TdApi.UpdateSavedMessagesTags -> if (u.savedMessagesTopicId == 0L) savedTags.value = u.tags.tags.toList()
            is TdApi.UpdateChatAccentColors -> chat(u.chatId) { it.accentColorId = u.accentColorId; it.backgroundCustomEmojiId = u.backgroundCustomEmojiId; it.upgradedGiftColors = u.upgradedGiftColors; it.profileAccentColorId = u.profileAccentColorId; it.profileBackgroundCustomEmojiId = u.profileBackgroundCustomEmojiId }
            is TdApi.UpdateChatFolders -> { folders.value = u.chatFolders.toList(); mainListPosition.value = u.mainChatListPosition }
            is TdApi.UpdateChatOnlineMemberCount -> { onlineCounts[u.chatId] = u.onlineMemberCount; bump() }
            is TdApi.UpdateFile -> files.getOrPut(u.file.id) { MutableStateFlow(u.file) }.value = u.file
            is TdApi.UpdateConnectionState -> connection.value = u.state
            is TdApi.UpdateScopeNotificationSettings -> { scopes[u.scope.javaClass] = u.notificationSettings; bump() }
            is TdApi.UpdateOption -> if (u.name == "my_id") myId.value = (u.value as? TdApi.OptionValueInteger)?.value ?: 0
            is TdApi.UpdateAccentColors -> { accentColors.value = u.colors.associateBy { it.id }; accentIds.value = u.availableAccentColorIds.toList() }
            is TdApi.UpdateProfileAccentColors -> { profileColors.value = u.colors.associateBy { it.id }; profileIds.value = u.availableAccentColorIds.toList(); bump() }
            is TdApi.UpdateUnreadChatCount -> unread.value = unread.value + (listKey(u.chatList) to u.unreadUnmutedCount)
            is TdApi.UpdateChatActiveStories -> {
                if (u.activeStories.stories.isEmpty()) activeStories.remove(u.activeStories.chatId)
                else activeStories[u.activeStories.chatId] = u.activeStories
                bumpStories()
            }
            is TdApi.UpdateStory, is TdApi.UpdateStoryDeleted, is TdApi.UpdateStoryPostSucceeded -> bumpStories()
            is TdApi.UpdateOwnedStarCount -> stars.value = u.starAmount.starCount
            is TdApi.UpdateStoryStealthMode -> storiesStealthUntil.value = u.activeUntilDate
            is TdApi.UpdateChatAction -> {
                val key = TypingKey(u.chatId, (u.topicId as? TdApi.MessageTopicForum)?.forumTopicId ?: 0)
                val rest = typing.value[key].orEmpty().filterNot { senderId(it.sender) == senderId(u.senderId) }
                val next = if (u.action is TdApi.ChatActionCancel) rest else rest + Typing(u.senderId, u.action)
                typing.value = if (next.isEmpty()) typing.value - key else typing.value + (key to next)
            }
        }
    }

    fun scope(chat: TdApi.Chat): TdApi.ScopeNotificationSettings? = scopes[
        when (val t = chat.type) {
            is TdApi.ChatTypePrivate, is TdApi.ChatTypeSecret -> TdApi.NotificationSettingsScopePrivateChats::class.java
            is TdApi.ChatTypeSupergroup -> if (t.isChannel) TdApi.NotificationSettingsScopeChannelChats::class.java else TdApi.NotificationSettingsScopeGroupChats::class.java
            else -> TdApi.NotificationSettingsScopeGroupChats::class.java
        },
    ]

    fun isMuted(chat: TdApi.Chat): Boolean {
        val s = chat.notificationSettings
        return (if (s.useDefaultMuteFor) scope(chat)?.muteFor ?: 0 else s.muteFor) > 0
    }

    fun user(chat: TdApi.Chat): TdApi.User? = users[userId(chat)]
    fun supergroup(chat: TdApi.Chat): TdApi.Supergroup? = (chat.type as? TdApi.ChatTypeSupergroup)?.let { supergroups[it.supergroupId] }
    fun secret(chat: TdApi.Chat): TdApi.SecretChat? = (chat.type as? TdApi.ChatTypeSecret)?.let { secretChats[it.secretChatId] }
    fun isSelf(chat: TdApi.Chat) = userId(chat) == myId.value && chat.type is TdApi.ChatTypePrivate

    companion object {
        fun same(a: TdApi.ChatList, b: TdApi.ChatList) = listKey(a) == listKey(b)
        fun listKey(l: TdApi.ChatList?) = when (l) {
            is TdApi.ChatListArchive -> "archive"
            is TdApi.ChatListFolder -> "f${l.chatFolderId}"
            else -> "main"
        }
        fun senderId(s: TdApi.MessageSender?): Long = when (s) {
            is TdApi.MessageSenderUser -> s.userId
            is TdApi.MessageSenderChat -> s.chatId
            else -> 0
        }
        fun userId(chat: TdApi.Chat): Long = when (val t = chat.type) {
            is TdApi.ChatTypePrivate -> t.userId
            is TdApi.ChatTypeSecret -> t.userId
            else -> 0
        }
    }
}
