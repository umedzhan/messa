package uz.messa.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.graphics.asImageBitmap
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

    /** README rasmlari: matnlar ekran tilida bo'ladi ([WORDS]). */
    var docs = false
    private fun w(s: String) = if (docs) WORDS[app.resources.configuration.locales[0].language]?.get(s) ?: s else s

    fun text(s: String, vararg e: TdApi.TextEntity) = TdApi.MessageText().apply { text = TdApi.FormattedText(w(s), arrayOf(*e)) }

    fun msg(chat: Long, id: Long, from: Long, s: TdApi.MessageContent, ago: Int, f: TdApi.Message.() -> Unit = {}) = TdApi.Message().apply {
        this.id = id; chatId = chat; senderId = if (from < 0) TdApi.MessageSenderChat(from) else TdApi.MessageSenderUser(from)
        isOutgoing = from == ME; isChannelPost = chat == CHANNEL; date = now - ago; content = s
        senderTag = ""; authorSignature = ""; summaryLanguageCode = ""; unreadReactions = emptyArray(); f()
    }

    private fun user(id: Long, name: String, online: Boolean = false, uname: String? = null) = emit(TdApi.UpdateUser(TdApi.User().apply {
        this.id = id; firstName = w(name).substringBefore(' '); lastName = w(name).substringAfter(' ', ""); phoneNumber = "99890123450$id"; type = TdApi.UserTypeRegular(); haveAccess = true; isContact = true; languageCode = ""
        status = if (online) TdApi.UserStatusOnline(now + 900) else TdApi.UserStatusOffline(now - 4000); profileAccentColorId = -1
        usernames = uname?.let { TdApi.Usernames(arrayOf(it), emptyArray(), it, emptyArray(), "") }
    }))

    private fun chat(id: Long, t: TdApi.ChatType, title: String, last: TdApi.Message?, unread: Int = 0, pin: Boolean = false, muted: Boolean = false, order: Long = (last?.date ?: now).toLong(), f: TdApi.Chat.() -> Unit = {}) =
        emit(TdApi.UpdateNewChat(TdApi.Chat().apply {
            this.id = id; type = t; this.title = w(title); lastMessage = last; unreadCount = unread; clientData = ""; profileAccentColorId = -1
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
        emit(TdApi.UpdateChatFolders(listOf("Oila", "Ish", "Kanallar").mapIndexed { i, n -> TdApi.ChatFolderInfo().apply { id = i + 2; name = TdApi.ChatFolderName(TdApi.FormattedText(w(n), emptyArray()), false); icon = TdApi.ChatFolderIcon("Custom"); colorId = -1 } }.toTypedArray(), 0, false))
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
        fun audio(i: Int, t: String, p: String) = TdApi.Audio().apply { title = w(t); performer = w(p); duration = 180 + i * 17; fileName = "$t.mp3"; mimeType = "audio/mpeg"; audio = TdApi.File(500 + i, 4_000_000, 4_000_000, TdApi.LocalFile("", true, false, false, false, 0, 0, 0), TdApi.RemoteFile("a$i", "a$i", false, true, 4_000_000)) }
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

    /** Galereya, xarita va joylashuv: hammasi shu yerda chizilgan soxta ma'lumot. */
    fun gallery() {
        val hues = listOf(20f, 200f, 130f, 280f, 45f, 340f, 170f, 230f)
        uz.messa.app.ui.attach.MediaLib.fake = List(40) { i ->
            val b = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
            Canvas(b).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 200f, 200f, Color.HSVToColor(floatArrayOf(hues[i % 8], .5f, .9f)), Color.HSVToColor(floatArrayOf(hues[(i + 3) % 8], .7f, .5f)), Shader.TileMode.CLAMP) })
            uz.messa.app.ui.attach.MediaItem(android.net.Uri.parse("content://fake/$i"), i % 5 == 3, 14 + i, if (i % 3 == 0) "Camera" else "Telegram") to b.asImageBitmap()
        }
    }

    /** Kanal lentasi; [reload] har safar tarix boshidan so'ralganda chaqiriladi. */
    fun feed(reload: () -> Unit) {
        app.td.stub = { f -> if (f is TdApi.GetChatHistory) {
            if (f.fromMessageId == 0L) reload()
            TdApi.Messages(12, if (f.fromMessageId == 0L) Array(12) { i -> msg(f.chatId, 5000L - i, f.chatId, text("Yangilik ${i + 1}. Ertaga poytaxtda havo ochiq bo'ladi, harorat 14 darajagacha ko'tariladi."), 600 * (i + 1)) { interactionInfo = react("👍" to 12) } } else emptyArray())
        } else null }
    }

    fun places() {
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION)
        val lm = app.getSystemService(android.location.LocationManager::class.java)
        org.robolectric.Shadows.shadowOf(lm).apply { setProviderEnabled("gps", true); setLastKnownLocation("gps", android.location.Location("gps").apply { latitude = 41.3111; longitude = 69.2797; accuracy = 12f; time = System.currentTimeMillis() }) }
        val old = app.td.stub
        app.td.stub = { f -> when (f) {
            is TdApi.GetMapThumbnailFile -> {
                val b = Bitmap.createBitmap(f.width * 2, f.height * 2, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFFF2EFE9.toInt())
                val road = Paint().apply { color = Color.WHITE; strokeWidth = 22f }; val park = Paint().apply { color = 0xFFC8E6B8.toInt() }
                c.drawRect(60f, 60f, 300f, 260f, park); for (i in 0..8) { c.drawLine(i * 170f, 0f, i * 170f + 60, b.height.toFloat(), road); c.drawLine(0f, i * 150f, b.width.toFloat(), i * 150f - 40, road) }
                val out = java.io.File(app.cacheDir, "map${f.width}x${f.height}.png"); out.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
                TdApi.File(900, 1, 1, TdApi.LocalFile(out.path, true, false, false, true, 0, 1, 1), TdApi.RemoteFile("m", "m", false, true, 1))
            }
            is TdApi.SearchPublicChat -> TdApi.Chat().apply { id = 99; type = TdApi.ChatTypePrivate(99) }
            is TdApi.GetInlineQueryResults -> TdApi.InlineQueryResults().apply { results = listOf("Amir Temur xiyoboni" to "Markaz", "Choyxona" to "Navoiy ko'chasi, 12", "Kitob dunyosi" to "Buyuk Turon, 4").map { (n, a) -> TdApi.InlineQueryResultVenue(n, TdApi.Venue(f.userLocation, n, a, "foursquare", n, ""), null) }.toTypedArray() }
            else -> old?.invoke(f)
        } }
    }

    fun place(c: Long) = emit(TdApi.UpdateNewMessage(msg(c, 60, 2, TdApi.MessageVenue(TdApi.Venue(TdApi.Location(41.3111, 69.2797, 0.0), "Amir Temur xiyoboni", "Toshkent, markaz", "foursquare", "1", "")), 100)))

    /** Soxta stiker: rangli yulduz yoki gul (tarmoqsiz chiziladi). */
    private fun sticker(id: Int, color: Int, points: Int = 5): TdApi.Sticker {
        val b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val path = android.graphics.Path()
        for (i in 0 until points * 2) { val r = if (i % 2 == 0) 118f else 60f; val a = Math.PI * i / points - Math.PI / 2; val x = 128 + r * Math.cos(a).toFloat(); val y = 128 + r * Math.sin(a).toFloat(); if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
        path.close()
        Canvas(b).apply { drawPath(path, Paint().apply { this.color = color; isAntiAlias = true }); drawCircle(128f, 128f, 26f, Paint().apply { this.color = 0x66FFFFFF; isAntiAlias = true }) }
        val f = java.io.File(app.cacheDir, "st$id.png"); f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return TdApi.Sticker(id.toLong(), 0, 256, 256, "⭐", TdApi.StickerFormatWebp(), TdApi.StickerFullTypeRegular(), null, TdApi.File(7000 + id, 1, 1, TdApi.LocalFile(f.path, true, false, false, true, 0, 1, 1), TdApi.RemoteFile("s$id", "s$id", false, true, 1)))
    }
    private val COLORS = intArrayOf(0xFFE4572E.toInt(), 0xFF2E86AB.toInt(), 0xFFF2B134.toInt(), 0xFF6A4C93.toInt(), 0xFF3BB273.toInt(), 0xFFD81E5B.toInt())
    private fun gift(i: Int, limited: Boolean = false, left: Int = 40, f: TdApi.Gift.() -> Unit = {}) = TdApi.Gift().apply {
        id = 100L + i; sticker = sticker(i, COLORS[i % 6], 4 + i % 5); starCount = longArrayOf(15, 25, 50, 100, 500, 1000)[i % 6]; if (limited) { overallLimits = TdApi.GiftPurchaseLimits(5000, left); upgradeStarCount = 250 }; f()
    }
    private fun rarity(n: Int) = TdApi.UpgradedGiftAttributeRarityPerMille(n)
    private fun drop(i: Int) = TdApi.UpgradedGiftBackdrop(i, listOf("Feruza", "Tun", "Anor")[i % 3], listOf(TdApi.UpgradedGiftBackdropColors(0x5CB8B2, 0x1F6F78, 0x0B3C40, 0xC5F0EC), TdApi.UpgradedGiftBackdropColors(0x6C7BD9, 0x2B2D6E, 0x14153F, 0xCDD2FF), TdApi.UpgradedGiftBackdropColors(0xE0705F, 0x8C2338, 0x4A0E1C, 0xFFD9D2))[i % 3], rarity(12))
    fun nft() = TdApi.UpgradedGift().apply {
        id = 9; title = "Yulduzli gul"; name = "StarFlower-1204"; number = 1204; totalUpgradedCount = 3120; maxUpgradedCount = 5000; ownerId = TdApi.MessageSenderUser(ME); ownerName = ""; ownerAddress = ""
        model = TdApi.UpgradedGiftModel("Lola", sticker(50, 0xFFF2B134.toInt(), 8), rarity(5), false); symbol = TdApi.UpgradedGiftSymbol("Barg", sticker(51, Color.WHITE, 4), rarity(8)); backdrop = drop(0)
        originalDetails = TdApi.UpgradedGiftOriginalDetails(TdApi.MessageSenderUser(2), TdApi.MessageSenderUser(ME), TdApi.FormattedText("Bayram bilan!", emptyArray()), now - 900000); valueCurrency = "USD"; valueAmount = 1450
    }
    private fun received(i: Int, g: TdApi.SentGift, f: TdApi.ReceivedGift.() -> Unit = {}) = TdApi.ReceivedGift().apply { receivedGiftId = "g$i"; senderId = TdApi.MessageSenderUser(2); text = TdApi.FormattedText(if (i == 1) "Tug'ilgan kuning bilan! Hamisha shunday quvnoq bo'l" else "", emptyArray()); isSaved = true; date = now - i * 90000; gift = g; prepaidUpgradeHash = ""; collectionIds = IntArray(0); f() }

    /** Sovg'alar, do'kon va Premium: hech narsa haqiqatan yuborilmaydi, [sent] ga yoziladi. */
    val sent = ArrayList<TdApi.Function<*>>()
    fun gifts(stars: Long = 1200) {
        sent.clear()
        emit(TdApi.UpdateOwnedStarCount(TdApi.StarAmount(stars, 0)))
        app.td.stub = { f -> when (f) {
            is TdApi.GetReceivedGifts -> TdApi.ReceivedGifts(3, arrayOf(
                received(1, TdApi.SentGiftRegular(gift(1, true))) { canBeUpgraded = true; sellStarCount = 20 }, received(2, TdApi.SentGiftUpgraded(nft())) { canBeTransferred = true; transferStarCount = 25 }, received(3, TdApi.SentGiftRegular(gift(3)))), true, "")
            is TdApi.GetAvailableGifts -> TdApi.AvailableGifts(Array(14) { i -> TdApi.AvailableGift(gift(i, i % 4 == 1, if (i == 5) 0 else 40) { isPremium = i == 9; isForBirthday = i == 2 }, 0, 0, "") })
            is TdApi.GetPremiumGiftPaymentOptions -> TdApi.PremiumGiftPaymentOptions(arrayOf(3 to 1000L, 6 to 1500L, 12 to 2500L).mapIndexed { i, (m, st) -> TdApi.PremiumGiftPaymentOption("USD", 1199L * m / 3, st, i * 12, m, "", sticker(60 + i, Color.WHITE, 5)) }.toTypedArray())
            is TdApi.GetGiftUpgradePreview -> TdApi.GiftUpgradePreview(Array(4) { TdApi.UpgradedGiftModel(listOf("Lola", "Atirgul", "Nargis", "Binafsha")[it], sticker(70 + it, COLORS[it], 6 + it), rarity(10), false) }, Array(2) { TdApi.UpgradedGiftSymbol(listOf("Barg", "Yulduz")[it], sticker(80 + it, Color.WHITE, 4 + it), rarity(10)) }, Array(3) { drop(it) }, arrayOf(TdApi.GiftUpgradePrice(0, 250)), emptyArray())
            is TdApi.UpgradeGift -> { sent += f; TdApi.UpgradeGiftResult(nft(), "g1", true, true, 25, 0, 0, 0, 0) }
            is TdApi.SendGift, is TdApi.GiftPremiumWithStars, is TdApi.SendMessage -> { sent += f; TdApi.Ok() }
            is TdApi.GetPremiumState -> TdApi.PremiumState(TdApi.FormattedText("", emptyArray()), arrayOf(1 to 499L, 12 to 3599L).map { (m, a) -> TdApi.PremiumStatePaymentOption(TdApi.PremiumPaymentOption("USD", a, if (m == 12) 40 else 0, m, "", null), false, false, "") }.toTypedArray(), emptyArray(), emptyArray())
            is TdApi.GetPremiumFeatures -> TdApi.PremiumFeatures(arrayOf(TdApi.PremiumFeatureIncreasedLimits(), TdApi.PremiumFeatureUpgradedStories(), TdApi.PremiumFeatureIncreasedUploadFileSize(), TdApi.PremiumFeatureImprovedDownloadSpeed(), TdApi.PremiumFeatureVoiceRecognition(), TdApi.PremiumFeatureDisabledAds(), TdApi.PremiumFeatureAppIcons(), TdApi.PremiumFeatureRichMessages()), arrayOf(TdApi.PremiumLimit(TdApi.PremiumLimitTypeSupergroupCount(), 500, 1000), TdApi.PremiumLimit(TdApi.PremiumLimitTypePinnedChatCount(), 5, 10)), null)
            else -> null
        } }
    }
    /** QR oynasi: chat mavzulari, NFT sovg'a va emojilar. */
    fun qr() {
        gifts(); val base = app.td.stub!!
        fun s(accent: Int, vararg bg: Int) = TdApi.ThemeSettings().apply { accentColor = accent; background = TdApi.Background().apply { type = TdApi.BackgroundTypeFill(TdApi.BackgroundFillFreeformGradient(bg)) } }
        emit(TdApi.UpdateEmojiChatThemes(arrayOf(
            TdApi.EmojiChatTheme("🏠", s(0x71A74C, 0xDBDDBB, 0x6BA587, 0xD5D88D, 0x88B884), s(0x4C9A6B, 0x1E3A2B, 0x2C5B45, 0x18302A)),
            TdApi.EmojiChatTheme("🐥", s(0xE8952F, 0xFFF1C6, 0xFFD27A, 0xFFE7A0), s(0xE8952F, 0x4A3413, 0x7A5420, 0x35250E)), TdApi.EmojiChatTheme("💜", s(0x7D5CE0, 0xD9C8FF, 0xF3C6F1, 0xC4D3FF), s(0x9A7CFF, 0x2A1D55, 0x4B2F86, 0x1E1640)))))
        app.td.stub = { f -> when (f) {
            is TdApi.GetDefaultEmojiStatuses -> TdApi.EmojiStatusCustomEmojis(longArrayOf(301, 302, 303, 304))
            is TdApi.GetCustomEmojiStickers -> TdApi.Stickers(f.customEmojiIds.map { id -> sticker(id.toInt(), COLORS[(id % 6).toInt()], 5 + (id % 4).toInt()).apply { fullType = TdApi.StickerFullTypeCustomEmoji(id, false) } }.toTypedArray())
            else -> base(f)
        } }
    }
    fun giftMessages(c: Long) {
        emit(TdApi.UpdateNewMessage(msg(c, 70, 2, TdApi.MessageGift().apply { gift = gift(1, true); receivedGiftId = "g1"; text = TdApi.FormattedText("Bayram muborak!", emptyArray()); canBeUpgraded = true; upgradedReceivedGiftId = ""; prepaidUpgradeHash = "" }, 200)))
        emit(TdApi.UpdateNewMessage(msg(c, 71, 2, TdApi.MessageUpgradedGift().apply { gift = nft(); receivedGiftId = "g2"; text = TdApi.FormattedText("", emptyArray()); canBeTransferred = true }, 100)))
    }
    const val ABOUT = "Poytaxt va viloyatlardagi eng muhim voqealar, ob-havo va tadbirlar. Har kuni ertalab soat 8 da qisqa xulosa.\n\nReklama: @yangiliklar_reklama\nSayt: example.com\n\nMualliflar jamoasi har bir xabarni ikki manbadan tekshiradi. Xato ko'rsangiz, yozib yuboring, albatta tuzatamiz."
    fun about() { app.td.stub = { f -> when (f) {
        is TdApi.GetSupergroupFullInfo -> TdApi.SupergroupFullInfo().apply { description = ABOUT; canSendGift = true }
        is TdApi.GetTextEntities -> TdApi.TextEntities(arrayOf(TdApi.TextEntity(ABOUT.indexOf("@"), 20, TdApi.TextEntityTypeMention()), TdApi.TextEntity(ABOUT.indexOf("example.com"), 11, TdApi.TextEntityTypeUrl())))
        else -> null
    } } }

    fun photo(w: Int, h: Int): String {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(b).apply { drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, h.toFloat(), 0xFFFF9E6B.toInt(), 0xFF3B5BA5.toInt(), Shader.TileMode.CLAMP) }); drawCircle(w * .7f, h * .35f, h * .14f, Paint().apply { color = 0xFFFFF1C2.toInt() }) }
        return java.io.File(app.cacheDir, "p$w.jpg").also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) } }.path
    }

    fun tracks() = (app.td.stub!!(TdApi.GetUserProfileAudios()) as TdApi.Audios).audios.map { uz.messa.app.ui.media.Track.of(it, "t") }
    fun buttons(s: String) = TdApi.ReplyMarkupInlineKeyboard().apply { rows = arrayOf(arrayOf(TdApi.InlineKeyboardButton().apply { text = s; type = TdApi.InlineKeyboardButtonTypeCallback(ByteArray(0)) })) }
    fun reaction(e: String, n: Int) = react(e to n)

    private fun custom(id: Int, color: Int, points: Int, repaint: Boolean) { uz.messa.app.ui.emoji.CustomEmojis.cache[id.toLong()] = sticker(id, color, points).apply { fullType = TdApi.StickerFullTypeCustomEmoji(id.toLong(), repaint) } }
    /** Profil rangi ustiga: ism uchun boshqa NFT ranglari (fonga ta'sir qilmasligi kerak) va status. */
    fun status(nft: Boolean, expired: Boolean = false) {
        custom(301, Color.WHITE, 4, true); custom(302, 0xFFF2B134.toInt(), 8, false); custom(303, Color.WHITE, 5, true)
        profileColor()
        val type = if (nft) TdApi.EmojiStatusTypeUpgradedGift(9, "Yulduzli gul", "StarFlower-1204", 302, 301, drop(1).colors) else TdApi.EmojiStatusTypeCustomEmoji(303)
        val st = TdApi.EmojiStatus(type, if (expired) now - 60 else 0)
        val g = TdApi.UpgradedGiftColors(5, 302, 301, 0xD81E5B, intArrayOf(0xD81E5B), 0xD81E5B, intArrayOf(0xD81E5B))
        emit(TdApi.UpdateUser(app.store.me!!.apply { profileBackgroundCustomEmojiId = 301; upgradedGiftColors = g; emojiStatus = st }))
        emit(TdApi.UpdateChatAccentColors(CHANNEL, 0, 0, g, 3, 301)); emit(TdApi.UpdateChatEmojiStatus(CHANNEL, st))
    }
    /** Odam tanlash, maxfiylik istisnolari va a'zolar. */
    fun people() {
        app.td.stub = { f -> when (f) {
            is TdApi.GetContacts -> TdApi.Users(5, longArrayOf(2, 3, 4, 5, 6))
            is TdApi.GetUserPrivacySettingRules -> TdApi.UserPrivacySettingRules(if (f.setting is TdApi.UserPrivacySettingShowBio) arrayOf(TdApi.UserPrivacySettingRuleAllowAll())
                else arrayOf(TdApi.UserPrivacySettingRuleAllowUsers(longArrayOf(2, 5)), TdApi.UserPrivacySettingRuleRestrictUsers(longArrayOf(3)), TdApi.UserPrivacySettingRuleAllowChatMembers(longArrayOf(GROUP)), TdApi.UserPrivacySettingRuleAllowContacts(), TdApi.UserPrivacySettingRuleRestrictAll()))
            is TdApi.SearchChatMembers -> TdApi.ChatMembers(2, arrayOf(TdApi.ChatMember(TdApi.MessageSenderUser(ME), "", 0, 0, TdApi.ChatMemberStatusCreator(false, true)), TdApi.ChatMember(TdApi.MessageSenderUser(4), "", 0, 0, TdApi.ChatMemberStatusMember(0))))
            is TdApi.AddChatMembers -> { sent += f; TdApi.FailedToAddMembers(arrayOf(TdApi.FailedToAddMember(5, false, false), TdApi.FailedToAddMember(6, true, true))) }
            is TdApi.SetUserPrivacySettingRules -> { sent += f; TdApi.Ok() }
            else -> null
        } }
    }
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

    private fun code(before: String, code: String, after: String) = text("$before\n$code\n$after", TdApi.TextEntity(before.length + 1, code.length, TdApi.TextEntityTypePreCode("kotlin")))

    fun history(c: Long) {
        val l = if (c == GROUP) listOf(
            msg(c, 10, 3, text("Assalomu alaykum hammaga!"), 90000), msg(c, 11, 3, text("Shanba kuni o'yin bor, stadion 18:00 dan band qilingan"), 89950) { interactionInfo = react("👍" to 12, "🔥" to 4) },
            msg(c, 12, 4, text("Men boraman. Ukam ham kelsa bo'ladimi?"), 3600), msg(c, 13, ME, text("Albatta, kelsin"), 3500) { replyTo = reply(c, 12, "Men boraman. Ukam ham kelsa bo'ladimi?", TdApi.MessageOriginUser(4)) },
            msg(c, 14, ME, text("Formalarni men olib boraman"), 3480), msg(c, 15, 5, text("Zo'r 👏"), 1200), msg(c, 16, 3, text("Kim keladi? Bizga yana ikki kishi kerak bo'lyapti"), 600),
        ) else listOf(
            msg(c, 20, 2, text("Salom! Loyiha qanday ketyapti?"), 90000), msg(c, 21, ME, text("Salom, yaxshi. Bugun dizaynni tugatdim"), 89000),
            msg(c, 22, ME, code(w("Kod misoli:"), "fun main() = println(\"salom\")", w("Qarab chiqsang, izohlaringni kutaman")), 88900) { interactionInfo = react("❤" to 1) },
            msg(c, 23, 2, text("Ajoyib, hoziroq ko'raman"), 3000) { replyTo = reply(c, 21, "Salom, yaxshi. Bugun dizaynni tugatdim", TdApi.MessageOriginUser(ME)) },
            msg(c, 24, 2, text("Menga ranglar juda yoqdi. Faqat tugmalar orasidagi masofani biroz kengaytirsak, o'qish osonroq bo'lardi deb o'ylayman."), 2900),
            msg(c, 25, ME, w("Kelishdik, maket: example.com/maket").let { text(it, TdApi.TextEntity(it.length - 17, 17, TdApi.TextEntityTypeUrl())) }, 300), msg(c, 26, 2, text("Yaxshi, ertaga soat 10 da ko'rishamiz"), 120),
        )
        l.forEach { emit(TdApi.UpdateNewMessage(it)) }
    }
}
