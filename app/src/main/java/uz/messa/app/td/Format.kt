package uz.messa.app.td

import uz.messa.app.i18n.t
import uz.messa.app.R
import org.drinkless.tdlib.TdApi
import uz.messa.app.ui.rich.plain
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val MONTHS get() = listOf(t(R.string.january), t(R.string.february), t(R.string.march), t(R.string.april), t(R.string.may), t(R.string.june), t(R.string.july), t(R.string.august), t(R.string.september), t(R.string.october), t(R.string.november), t(R.string.december))
private val WEEK get() = listOf(t(R.string.sun), t(R.string.mon), t(R.string.tue), t(R.string.wed), t(R.string.thu), t(R.string.fri), t(R.string.sat))

object Fmt {
    fun time(unix: Int): String = SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(unix * 1000L))

    private fun cal(ms: Long) = Calendar.getInstance().apply { timeInMillis = ms }
    private fun dayDiff(unix: Int, now: Long): Int {
        fun midnight(c: Calendar) = c.apply { set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        return Math.round((midnight(cal(now)) - midnight(cal(unix * 1000L))) / 86_400_000.0).toInt()
    }

    /** Chatlar ro'yxati uchun qisqa vaqt. */
    fun short(unix: Int, now: Long = System.currentTimeMillis()): String {
        if (unix == 0) return ""
        val c = cal(unix * 1000L)
        return when (dayDiff(unix, now)) {
            0 -> time(unix)
            1 -> t(R.string.yesterday)
            in 2..6 -> WEEK[c.get(Calendar.DAY_OF_WEEK) - 1]
            else -> if (c.get(Calendar.YEAR) == cal(now).get(Calendar.YEAR)) "${c.get(Calendar.DAY_OF_MONTH)}-${MONTHS[c.get(Calendar.MONTH)].take(3)}"
            else SimpleDateFormat("dd.MM.yy", Locale.ROOT).format(Date(unix * 1000L))
        }
    }

    fun day(unix: Int, now: Long = System.currentTimeMillis()): String {
        val c = cal(unix * 1000L)
        return when (dayDiff(unix, now)) {
            0 -> t(R.string.today)
            1 -> t(R.string.yesterday)
            else -> "${c.get(Calendar.DAY_OF_MONTH)}-${MONTHS[c.get(Calendar.MONTH)]}" +
                if (c.get(Calendar.YEAR) == cal(now).get(Calendar.YEAR)) "" else " ${c.get(Calendar.YEAR)}"
        }
    }

    fun sameDay(a: Int, b: Int) = dayDiff(a, b * 1000L) == 0
    fun full(unix: Int): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(unix * 1000L))

    fun ago(unix: Int, now: Long = System.currentTimeMillis()): String {
        val s = (now / 1000 - unix).coerceAtLeast(0)
        return when {
            s < 60 -> t(R.string.just_now)
            s < 3600 -> t(R.string.x_min_ago, s / 60)
            s < 86400 -> t(R.string.x_h_ago, s / 3600)
            else -> short(unix, now)
        }
    }

    fun duration(sec: Int): String =
        if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, sec / 60 % 60, sec % 60) else "%d:%02d".format(sec / 60, sec % 60)

    fun size(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        bytes < 1024L * 1024 * 1024 -> String.format(Locale.ROOT, "%.1f MB", bytes / 1048576.0)
        else -> String.format(Locale.ROOT, "%.2f GB", bytes / 1073741824.0)
    }

    fun count(n: Int): String = when {
        n < 1000 -> "$n"
        n < 1_000_000 -> String.format(Locale.ROOT, "%.1f", n / 1000.0).removeSuffix(".0") + "K"
        else -> String.format(Locale.ROOT, "%.1f", n / 1_000_000.0).removeSuffix(".0") + "M"
    }

    fun ttl(sec: Int): String = when {
        sec <= 0 -> t(R.string.off)
        sec < 60 -> "$sec soniya"
        sec < 3600 -> "${sec / 60} daqiqa"
        sec < 86400 -> "${sec / 3600} soat"
        sec < 604800 -> "${sec / 86400} kun"
        sec < 2592000 -> "${sec / 604800} hafta"
        else -> "${sec / 2592000} oy"
    }

    fun status(u: TdApi.User?, now: Long = System.currentTimeMillis()): String = when {
        u == null -> ""
        u.type is TdApi.UserTypeBot -> t(R.string.bot)
        u.id == 777000L -> t(R.string.service_notifications)
        else -> when (val s = u.status) {
            is TdApi.UserStatusOnline -> t(R.string.online)
            is TdApi.UserStatusOffline -> {
                val d = dayDiff(s.wasOnline, now)
                when {
                    now / 1000 - s.wasOnline < 3600 -> t(R.string.last_seen_x_min_ago, ((now / 1000 - s.wasOnline) / 60).coerceAtLeast(1))
                    d == 0 -> t(R.string.last_seen_today_at_x, time(s.wasOnline))
                    d == 1 -> t(R.string.last_seen_yesterday_at_x, time(s.wasOnline))
                    else -> t(R.string.last_seen_x, day(s.wasOnline, now))
                }
            }
            is TdApi.UserStatusRecently -> t(R.string.last_seen_recently)
            is TdApi.UserStatusLastWeek -> t(R.string.last_seen_within_a_week)
            is TdApi.UserStatusLastMonth -> t(R.string.last_seen_within_a_month)
            else -> t(R.string.last_seen_a_long_time_ago)
        }
    }
}

fun TdApi.User.name(): String = when {
    type is TdApi.UserTypeDeleted -> t(R.string.deleted_account)
    else -> "$firstName $lastName".trim().ifEmpty { usernames?.activeUsernames?.firstOrNull() ?: t(R.string.user) }
}

fun Store.senderName(s: TdApi.MessageSender?): String = when (s) {
    is TdApi.MessageSenderUser -> users[s.userId]?.name().orEmpty()
    is TdApi.MessageSenderChat -> chats[s.chatId]?.title.orEmpty()
    else -> ""
}

fun Store.title(chat: TdApi.Chat): String = when {
    isSelf(chat) -> t(R.string.saved_messages)
    else -> chat.title.ifEmpty { user(chat)?.name() ?: t(R.string.chat) }
}

fun Store.subtitle(chat: TdApi.Chat): String {
    if (isSelf(chat)) return t(R.string.personal_cloud)
    return when (val t = chat.type) {
        is TdApi.ChatTypePrivate -> Fmt.status(users[t.userId])
        is TdApi.ChatTypeSecret -> when (secretChats[t.secretChatId]?.state) {
            is TdApi.SecretChatStatePending -> t(R.string.waiting_for_key_exchange)
            is TdApi.SecretChatStateClosed -> t(R.string.secret_chat_closed)
            else -> Fmt.status(users[t.userId])
        }
        is TdApi.ChatTypeBasicGroup -> members(basicGroups[t.basicGroupId]?.memberCount ?: 0, chat.id, false)
        is TdApi.ChatTypeSupergroup -> members(supergroups[t.supergroupId]?.memberCount ?: 0, chat.id, t.isChannel)
        else -> ""
    }
}

private fun Store.members(n: Int, chatId: Long, channel: Boolean): String {
    if (n == 0) return if (channel) t(R.string.channel) else t(R.string.group)
    val online = onlineCounts[chatId] ?: 0
    val count = Fmt.count(n)
    val base = if (channel) t(R.string.x_subscribers, count) else t(R.string.x_members, count)
    return base + if (online > 1 && !channel) t(R.string.x_online, Fmt.count(online)) else ""
}

fun Store.typingText(chat: TdApi.Chat, topicId: Int = 0): String? {
    val list = typing.value[TypingKey(chat.id, topicId)].orEmpty().ifEmpty { return null }
    val act = when (list[0].action) {
        is TdApi.ChatActionRecordingVoiceNote -> t(R.string.recording_voice)
        is TdApi.ChatActionUploadingPhoto -> t(R.string.sending_a_photo)
        is TdApi.ChatActionRecordingVideo, is TdApi.ChatActionUploadingVideo -> t(R.string.sending_a_video)
        is TdApi.ChatActionUploadingDocument -> t(R.string.sending_a_file)
        is TdApi.ChatActionChoosingSticker -> t(R.string.choosing_a_sticker)
        is TdApi.ChatActionRecordingVideoNote, is TdApi.ChatActionUploadingVideoNote -> t(R.string.recording_a_video_message)
        else -> t(R.string.typing)
    }
    return when {
        chat.type is TdApi.ChatTypePrivate || chat.type is TdApi.ChatTypeSecret -> "$act…"
        list.size == 1 -> "${senderName(list[0].sender).substringBefore(' ')} $act…"
        else -> t(R.string.x_people_are_typing, list.size)
    }
}

fun TdApi.MessageContent.caption(): TdApi.FormattedText? = when (this) {
    is TdApi.MessageText -> text
    is TdApi.MessagePhoto -> caption
    is TdApi.MessageVideo -> caption
    is TdApi.MessageAnimation -> caption
    is TdApi.MessageAudio -> caption
    is TdApi.MessageDocument -> caption
    is TdApi.MessageVoiceNote -> caption
    is TdApi.MessagePaidMedia -> caption
    else -> null
}

private fun cap(prefix: String, c: TdApi.FormattedText?) = if (c == null || c.text.isEmpty()) prefix else "$prefix · ${c.text}"

/** Nusxalash uchun matn. */
fun TdApi.MessageContent.copyable(): String? = (caption()?.text ?: (this as? TdApi.MessageRichMessage)?.message?.plain())?.ifEmpty { null }

/** Ro'yxat, javob va bildirishnomalar uchun bir qatorli matn. */
fun Store.preview(c: TdApi.MessageContent?): String = when (c) {
    null -> ""
    is TdApi.MessageText -> c.text.text
    is TdApi.MessageRichMessage -> c.message.plain().ifBlank { t(R.string.rich_message) }
    is TdApi.MessagePhoto -> cap(t(R.string.photo), c.caption)
    is TdApi.MessageVideo -> cap(t(R.string.video), c.caption)
    is TdApi.MessageAnimation -> cap("GIF", c.caption)
    is TdApi.MessageAudio -> cap("🎵 " + listOf(c.audio.performer, c.audio.title).filter { it.isNotEmpty() }.joinToString(" – ").ifEmpty { c.audio.fileName }, c.caption)
    is TdApi.MessageDocument -> cap("📎 ${c.document.fileName}", c.caption)
    is TdApi.MessageVoiceNote -> cap(t(R.string.voice_message), c.caption)
    is TdApi.MessageVideoNote -> t(R.string.video_message)
    is TdApi.MessageSticker -> t(R.string.x_sticker, c.sticker.emoji)
    is TdApi.MessageAnimatedEmoji -> c.emoji
    is TdApi.MessageDice -> c.emoji
    is TdApi.MessageLocation, is TdApi.MessageLiveLocation -> t(R.string.location)
    is TdApi.MessageVenue -> "📍 ${c.venue.title}"
    is TdApi.MessageContact -> "👤 ${c.contact.firstName} ${c.contact.lastName}".trim()
    is TdApi.MessagePoll -> "📊 ${c.poll.question.text}"
    is TdApi.MessageStory -> t(R.string.story)
    is TdApi.MessageInvoice -> "🧾 ${c.productInfo.title}"
    is TdApi.MessageGame -> "🎮 ${c.game.title}"
    is TdApi.MessagePaidMedia -> cap(t(R.string.paid_media), c.caption)
    is TdApi.MessageExpiredPhoto -> t(R.string.photo_has_expired)
    is TdApi.MessageExpiredVideo, is TdApi.MessageExpiredVideoNote -> t(R.string.video_has_expired)
    is TdApi.MessageExpiredVoiceNote -> t(R.string.voice_message_has_expired)
    is TdApi.MessageCall -> if (c.discardReason is TdApi.CallDiscardReasonMissed) t(R.string.missed_call) else t(R.string.call) + if (c.duration > 0) " (${Fmt.duration(c.duration)})" else ""
    else -> service(c, null) ?: t(R.string.unsupported_message)
}

/** Xizmat xabari bo'lsa matnini, aks holda null qaytaradi. */
fun Store.service(c: TdApi.MessageContent, sender: TdApi.MessageSender?): String? {
    val who = senderName(sender).ifEmpty { "" }.let { if (it.isEmpty()) "" else "$it " }
    fun names(ids: LongArray) = ids.joinToString { users[it]?.name() ?: "…" }
    return when (c) {
        is TdApi.MessageBasicGroupChatCreate -> t(R.string.xcreated_the_group_x, who, c.title)
        is TdApi.MessageSupergroupChatCreate -> t(R.string.x_was_created, c.title)
        is TdApi.MessageChatChangeTitle -> t(R.string.xchanged_the_name_to_x, who, c.title)
        is TdApi.MessageChatChangePhoto -> t(R.string.xupdated_the_photo, who)
        is TdApi.MessageChatDeletePhoto -> t(R.string.xremoved_the_photo, who)
        is TdApi.MessageChatAddMembers -> if (c.memberUserIds.size == 1 && c.memberUserIds[0] == senderIdOf(sender)) t(R.string.xjoined_the_group, who) else t(R.string.xadded_x, who, names(c.memberUserIds))
        is TdApi.MessageChatJoinByLink -> t(R.string.xjoined_via_invite_link, who)
        is TdApi.MessageChatJoinByRequest -> t(R.string.xwas_accepted_to_the_group, who)
        is TdApi.MessageChatDeleteMember -> if (c.userId == senderIdOf(sender)) t(R.string.xleft_the_group, who) else users[c.userId]?.name().orEmpty().let { nm -> t(R.string.xremoved_x, who, nm) }
        is TdApi.MessageChatUpgradeTo, is TdApi.MessageChatUpgradeFrom -> t(R.string.the_group_was_upgraded_to_a_supergroup)
        is TdApi.MessagePinMessage -> t(R.string.xpinned_a_message, who)
        is TdApi.MessageScreenshotTaken -> t(R.string.xtook_a_screenshot, who)
        is TdApi.MessageChatSetMessageAutoDeleteTime -> if (c.messageAutoDeleteTime > 0) t(R.string.xset_auto_delete_to_x, who, Fmt.ttl(c.messageAutoDeleteTime)) else t(R.string.xdisabled_auto_delete, who)
        is TdApi.MessageChatSetBackground -> t(R.string.xchanged_the_background, who)
        is TdApi.MessageChatSetTheme -> t(R.string.xchanged_the_theme, who)
        is TdApi.MessageChatBoost -> t(R.string.xboosted_the_group, who)
        is TdApi.MessageForumTopicCreated -> t(R.string.xcreated_the_topic_x, who, c.name)
        is TdApi.MessageForumTopicEdited -> t(R.string.xedited_the_topic, who) + if (c.name.isNotEmpty()) ": «${c.name}»" else ""
        is TdApi.MessageForumTopicIsClosedToggled -> if (c.isClosed) t(R.string.xclosed_the_topic, who) else t(R.string.xreopened_the_topic, who)
        is TdApi.MessageForumTopicIsHiddenToggled -> if (c.isHidden) t(R.string.topic_hidden) else t(R.string.topic_shown)
        is TdApi.MessageContactRegistered -> t(R.string.xjoined_telegram, who)
        is TdApi.MessageCustomServiceAction -> c.text
        is TdApi.MessageVideoChatStarted -> t(R.string.video_chat_started)
        is TdApi.MessageVideoChatEnded -> t(R.string.video_chat_ended_x, Fmt.duration(c.duration))
        is TdApi.MessageVideoChatScheduled -> t(R.string.video_chat_scheduled_for_x, Fmt.full(c.startDate))
        is TdApi.MessageInviteVideoChatParticipants -> t(R.string.xinvited_to_the_video_chat, who)
        is TdApi.MessageSuggestProfilePhoto -> t(R.string.xsuggested_a_profile_photo, who)
        is TdApi.MessageBotWriteAccessAllowed -> t(R.string.bot_is_allowed_to_write)
        is TdApi.MessageGiftedPremium, is TdApi.MessagePremiumGiftCode -> t(R.string.telegram_premium_gift)
        is TdApi.MessageGift, is TdApi.MessageUpgradedGift -> t(R.string.gift)
        is TdApi.MessagePaymentSuccessful -> t(R.string.payment_completed)
        is TdApi.MessageGameScore -> t(R.string.xscored_x_in_the_game, who, c.score)
        is TdApi.MessageProximityAlertTriggered -> t(R.string.proximity_alert)
        is TdApi.MessageChatOwnerChanged -> t(R.string.the_group_owner_changed)
        else -> null
    }
}

private fun senderIdOf(s: TdApi.MessageSender?) = Store.senderId(s)
