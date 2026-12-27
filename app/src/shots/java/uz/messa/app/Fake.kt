package uz.messa.app

import org.drinkless.tdlib.TdApi
import uz.messa.app.td.Td

/** Ekran rasmlari uchun to'qima ma'lumot. TDLib ishga tushmaydi, tarmoqqa chiqilmaydi. */
object Fake {
    private val now = (System.currentTimeMillis() / 1000).toInt()
    const val ME = 1L
    const val GROUP = -1001L
    const val CHANNEL = -1002L
    private val app get() = MessaApp.instance

    fun emit(u: TdApi.Object) {
        app.store.apply(u)
        @Suppress("UNCHECKED_CAST")
        val f = Td::class.java.getDeclaredField("_updates").apply { isAccessible = true }.get(app.td) as kotlinx.coroutines.flow.MutableSharedFlow<TdApi.Object>
        f.tryEmit(u)
    }

    fun text(s: String, vararg e: TdApi.TextEntity) = TdApi.MessageText().apply { text = TdApi.FormattedText(s, arrayOf(*e)) }

    fun msg(chat: Long, id: Long, from: Long, s: TdApi.MessageContent, ago: Int, f: TdApi.Message.() -> Unit = {}) = TdApi.Message().apply {
        this.id = id; chatId = chat; senderId = if (from < 0) TdApi.MessageSenderChat(from) else TdApi.MessageSenderUser(from)
        isOutgoing = from == ME; isChannelPost = chat == CHANNEL; date = now - ago; content = s
        senderTag = ""; authorSignature = ""; summaryLanguageCode = ""; unreadReactions = emptyArray(); f()
    }

    private fun user(id: Long, name: String, online: Boolean = false, uname: String? = null) = emit(TdApi.UpdateUser(TdApi.User().apply {
        this.id = id; firstName = name.substringBefore(' '); lastName = name.substringAfter(' ', ""); phoneNumber = "99890123450$id"; type = TdApi.UserTypeRegular(); haveAccess = true; isContact = true; languageCode = ""
        status = if (online) TdApi.UserStatusOnline(now + 900) else TdApi.UserStatusOffline(now - 4000); profileAccentColorId = -1
        usernames = uname?.let { TdApi.Usernames(arrayOf(it), emptyArray(), it, emptyArray(), "") }
    }))

    private fun chat(id: Long, t: TdApi.ChatType, title: String, last: TdApi.Message?, unread: Int = 0, pin: Boolean = false, muted: Boolean = false, order: Long = (last?.date ?: now).toLong(), f: TdApi.Chat.() -> Unit = {}) =
        emit(TdApi.UpdateNewChat(TdApi.Chat().apply {
            this.id = id; type = t; this.title = title; lastMessage = last; unreadCount = unread; clientData = ""; profileAccentColorId = -1
            chatLists = arrayOf(TdApi.ChatListMain()); positions = arrayOf(TdApi.ChatPosition(TdApi.ChatListMain(), if (pin) order + 1_000_000_000L else order, pin, null))
            notificationSettings = TdApi.ChatNotificationSettings().apply { useDefaultMuteFor = !muted; muteFor = if (muted) Int.MAX_VALUE else 0 }
            permissions = TdApi.ChatPermissions().apply { javaClass.fields.filter { it.type == Boolean::class.java }.forEach { it.setBoolean(this, true) } }
            availableReactions = TdApi.ChatAvailableReactionsAll(11); videoChat = TdApi.VideoChat(); lastReadOutboxMessageId = 1000L; canBeReported = true; f()
        }))

    private fun sg(id: Long, channel: Boolean, members: Int, status: TdApi.ChatMemberStatus, uname: String? = null) = emit(TdApi.UpdateSupergroup(TdApi.Supergroup().apply {
        this.id = id; isChannel = channel; memberCount = members; this.status = status; usernames = uname?.let { TdApi.Usernames(arrayOf(it), emptyArray(), it, emptyArray(), "") }
    }))

    fun install() {
        app.td.stub = null
        emit(TdApi.UpdateOption("my_id", TdApi.OptionValueInteger(ME)))
        emit(TdApi.UpdateConnectionState(TdApi.ConnectionStateReady()))
        user(1, "Jasur Aliyev", true, "jasur"); user(2, "Dilnoza Karimova", true, "dilnoza"); user(3, "Sardor", false); user(4, "Madina Yusupova"); user(5, "Bobur Toshmatov", true); user(6, "Kamola")
        sg(1, false, 128, TdApi.ChatMemberStatusCreator(false, true)); sg(2, true, 48200, TdApi.ChatMemberStatusMember(), "yangiliklar")
        emit(TdApi.UpdateChatFolders(listOf("Oila", "Ish", "Kanallar").mapIndexed { i, n -> TdApi.ChatFolderInfo().apply { id = i + 2; name = TdApi.ChatFolderName(TdApi.FormattedText(n, emptyArray()), false); icon = TdApi.ChatFolderIcon("Custom"); colorId = -1 } }.toTypedArray(), 0, false))
        emit(TdApi.UpdateUnreadChatCount(TdApi.ChatListMain(), 9, 5, 4, 0, 0)); emit(TdApi.UpdateUnreadChatCount(TdApi.ChatListFolder(3), 3, 2, 2, 0, 0))
        chat(1, TdApi.ChatTypePrivate(1), "Jasur Aliyev", msg(1, 90, ME, text("Bozorlik: non, sut, tuxum"), 90000))
        chat(2, TdApi.ChatTypePrivate(2), "Dilnoza Karimova", msg(2, 900, 2, text("Yaxshi, ertaga soat 10 da ko'rishamiz"), 120), 2, true)
        chat(GROUP, TdApi.ChatTypeSupergroup(1, false), "Mahalla futbol jamoasi", msg(GROUP, 901, 3, text("Kim keladi? Bizga yana ikki kishi kerak bo'lyapti"), 600), 14, true)
        chat(CHANNEL, TdApi.ChatTypeSupergroup(2, true), "Kun yangiliklari", msg(CHANNEL, 902, CHANNEL, text("Ertaga poytaxtda havo ochiq bo'ladi, harorat 6 darajagacha ko'tariladi"), 1500), 128, muted = true)
        chat(5, TdApi.ChatTypePrivate(5), "Bobur Toshmatov", msg(5, 903, ME, text("Hujjatlarni pochtangga yubordim"), 3000))
        chat(4, TdApi.ChatTypePrivate(4), "Madina Yusupova", msg(4, 1904, ME, text("Rahmat!"), 9000))
        chat(3, TdApi.ChatTypePrivate(3), "Sardor", msg(3, 905, 3, text("Rasmlar juda zo'r chiqibdi 🔥"), 88000), 1)
        chat(6, TdApi.ChatTypePrivate(6), "Kamola", msg(6, 906, 6, text("Tug'ilgan kuning bilan!"), 180000))
        chat(7, TdApi.ChatTypeBasicGroup(7), "Sinfdoshlar 2014", msg(7, 907, 4, text("Yig'ilish shanba kuni"), 260000), muted = true)
        user(8, "Ob-havo Bot", false, "obhavo_bot"); emit(TdApi.UpdateUser(app.store.users[8L]!!.apply { type = TdApi.UserTypeBot() }))
        chat(8, TdApi.ChatTypePrivate(8), "Ob-havo Bot", msg(8, 908, 8, text("Bugun havo ochiq"), 1800))
        listOf(2L to 0, 5L to 0, 3L to 9, 6L to 9).forEachIndexed { i, (id, read) -> emit(TdApi.UpdateChatActiveStories(TdApi.ChatActiveStories().apply { chatId = id; list = TdApi.StoryListMain(); order = 100L - i; maxReadStoryId = read; stories = arrayOf(TdApi.StoryInfo().apply { storyId = 1; date = now - 100 }) })) }
    }

    /** To'ldirilgan profil: bio, tug'ilgan kun, musiqa, hikoyalar. */
    fun fullProfile() {
        fun audio(i: Int, t: String, p: String) = TdApi.Audio().apply { title = t; performer = p; duration = 180 + i * 17; fileName = "$t.mp3"; mimeType = "audio/mpeg"; audio = TdApi.File(500 + i, 4_000_000, 4_000_000, TdApi.LocalFile("", true, false, false, false, 0, 0, 0), TdApi.RemoteFile("a$i", "a$i", false, true, 4_000_000)) }
        fun story(i: Int) = TdApi.Story().apply { id = i; posterChatId = ME; date = now - i * 9000; content = if (i % 2 == 0) TdApi.StoryContentUnsupported() else TdApi.StoryContentVideo(TdApi.StoryVideo().apply { duration = 7.0 + i }, null); interactionInfo = TdApi.StoryInteractionInfo(120 * i, 0, 0, LongArray(0)) }
        app.td.stub = { f -> when (f) {
            is TdApi.GetUserFullInfo -> TdApi.UserFullInfo().apply { bio = TdApi.FormattedText("Dizayner. Choy, kitob va uzoq sayrlar", emptyArray()); birthdate = TdApi.Birthdate(5, 3, 2000) }
            is TdApi.GetUserProfileAudios -> TdApi.Audios(5, arrayOf(audio(1, "Yomg'ir", "Shahzoda"), audio(2, "Sog'inch", "Ulug'bek"), audio(3, "Night Drive", "Aurora"), audio(4, "Bahor", "Sevara"), audio(5, "Yo'l", "Botir")))
            is TdApi.GetChatPostedToChatPageStories -> TdApi.Stories(24, Array(24) { story(it + 1) }, intArrayOf())
            is TdApi.GetStory -> story(f.storyId).apply { content = TdApi.StoryContentPhoto(TdApi.Photo(false, null, emptyArray())); canGetInteractions = true; interactionInfo = TdApi.StoryInteractionInfo(42, 0, 3, longArrayOf(2, 4, 5)) }
            is TdApi.GetStoryInteractions -> TdApi.StoryInteractions(5, 0, 3, Array(5) { i -> TdApi.StoryInteraction(TdApi.MessageSenderUser(i + 2L), now - 700 * (i + 1), null, TdApi.StoryInteractionTypeView(listOf("❤", "🔥", "❤").getOrNull(i)?.let { TdApi.ReactionTypeEmoji(it) })) }, "")
            else -> null
        } }
    }

    fun tracks() = (app.td.stub!!(TdApi.GetUserProfileAudios()) as TdApi.Audios).audios.map { uz.messa.app.ui.media.Track.of(it, "t") }
    fun buttons(s: String) = TdApi.ReplyMarkupInlineKeyboard().apply { rows = arrayOf(arrayOf(TdApi.InlineKeyboardButton().apply { text = s; type = TdApi.InlineKeyboardButtonTypeCallback(ByteArray(0)) })) }
    fun reaction(e: String, n: Int) = react(e to n)

    fun profileColor() {
        val c = TdApi.ProfileAccentColors(intArrayOf(0x3E6B8F), intArrayOf(0x2F5D86, 0x4F8F8B), intArrayOf(0x3E6B8F, 0x4F8F8B))
        emit(TdApi.UpdateProfileAccentColors(arrayOf(TdApi.ProfileAccentColor(3, c, c, 0, 0)), intArrayOf(3)))
        emit(TdApi.UpdateUser(app.store.me!!.apply { profileAccentColorId = 3 }))
    }

    private fun reply(chat: Long, id: Long, q: String, who: TdApi.MessageOrigin?) = TdApi.MessageReplyToMessage().apply { chatId = chat; messageId = id; origin = who; content = text(q); pollOptionId = "" }
    private fun react(vararg r: Pair<String, Int>, mine: Int = 0) = TdApi.MessageInteractionInfo().apply {
        reactions = TdApi.MessageReactions().apply { reactions = r.mapIndexed { i, (e, n) -> TdApi.MessageReaction().apply { type = TdApi.ReactionTypeEmoji(e); totalCount = n; isChosen = i == mine; recentSenderIds = emptyArray() } }.toTypedArray(); paidReactors = emptyArray() }
    }

    fun long(c: Long) {
        val s = "Menga ranglar juda yoqdi. Faqat tugmalar orasidagi masofani biroz kengaytirsak, o'qish ancha osonroq bo'lardi deb o'ylayman."
        val other = if (c == CHANNEL) CHANNEL else if (c == GROUP) 3L else 2L
        emit(TdApi.UpdateNewMessage(msg(c, 50, other, text(s), 500) { interactionInfo = react("👍" to 12, "🔥" to 4); replyMarkup = buttons("Batafsil") }))
        emit(TdApi.UpdateNewMessage(msg(c, 51, if (c == CHANNEL) CHANNEL else ME, text(s), 300)))
    }

    fun history(c: Long) {
        val l = if (c == GROUP) listOf(
            msg(c, 10, 3, text("Assalomu alaykum hammaga!"), 90000), msg(c, 11, 3, text("Shanba kuni o'yin bor, stadion 18:00 dan band qilingan"), 89950) { interactionInfo = react("👍" to 12, "🔥" to 4) },
            msg(c, 12, 4, text("Men boraman. Ukam ham kelsa bo'ladimi?"), 3600), msg(c, 13, ME, text("Albatta, kelsin"), 3500) { replyTo = reply(c, 12, "Men boraman. Ukam ham kelsa bo'ladimi?", TdApi.MessageOriginUser(4)) },
            msg(c, 14, ME, text("Formalarni men olib boraman"), 3480), msg(c, 15, 5, text("Zo'r 👏"), 1200), msg(c, 16, 3, text("Kim keladi? Bizga yana ikki kishi kerak bo'lyapti"), 600),
        ) else listOf(
            msg(c, 20, 2, text("Salom! Loyiha qanday ketyapti?"), 90000), msg(c, 21, ME, text("Salom, yaxshi. Bugun dizaynni tugatdim"), 89000),
            msg(c, 22, ME, text("Kod misoli:\nfun main() = println(\"salom\")\nQarab chiqsang, izohlaringni kutaman", TdApi.TextEntity(12, 29, TdApi.TextEntityTypePreCode("kotlin"))), 88900) { interactionInfo = react("❤" to 1) },
            msg(c, 23, 2, text("Ajoyib, hoziroq ko'raman"), 3000) { replyTo = reply(c, 21, "Salom, yaxshi. Bugun dizaynni tugatdim", TdApi.MessageOriginUser(ME)) },
            msg(c, 24, 2, text("Menga ranglar juda yoqdi. Faqat tugmalar orasidagi masofani biroz kengaytirsak, o'qish osonroq bo'lardi deb o'ylayman."), 2900),
            msg(c, 25, ME, text("Kelishdik, maket: example.com/maket", TdApi.TextEntity(18, 17, TdApi.TextEntityTypeUrl())), 300), msg(c, 26, 2, text("Yaxshi, ertaga soat 10 da ko'rishamiz"), 120),
        )
        l.forEach { emit(TdApi.UpdateNewMessage(it)) }
    }
}
