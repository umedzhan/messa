package uz.messa.app

import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.messa.app.td.Fmt
import uz.messa.app.td.Store
import uz.messa.app.td.Waveform
import uz.messa.app.td.preview
import uz.messa.app.td.service
import uz.messa.app.ui.chat.ChatItem
import uz.messa.app.ui.chat.Msg
import uz.messa.app.ui.chat.buildItems
import uz.messa.app.ui.chat.plain
import uz.messa.app.ui.chats.row
import uz.messa.app.ui.common.isEmojiOnly
import java.util.Calendar

class LogicTest {
    init { TestStrings.install() }

    private val noon = Calendar.getInstance().apply { set(2026, 10, 25, 12, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    private val base = (noon / 1000).toInt()

    private fun msg(id: Long, user: Long = 1, date: Int = base, out: Boolean = false, album: Long = 0, c: TdApi.MessageContent = TdApi.MessageText(plain("salom"), null, null)) =
        Msg(TdApi.Message().apply { this.id = id; senderId = TdApi.MessageSenderUser(user); this.date = date; isOutgoing = out; mediaAlbumId = album; content = c })

    @Test fun waveformRoundTrip() {
        val v = IntArray(100) { it * 7 % 32 }
        val p = Waveform.pack(v)
        assertEquals(63, p.size)
        assertArrayEquals(v, Waveform.unpack(p).copyOf(100))
        assertEquals(36, Waveform.resample(v, 36).size)
        assertEquals(31, Waveform.resample(intArrayOf(1, 31, 2), 1)[0])
        assertEquals(5, Waveform.resample(IntArray(0), 5).size)
    }

    @Test fun groupsBySender() {
        val items = buildItems(listOf(msg(4, 2), msg(3, 1), msg(2, 1), msg(1, 1)), 0) { false }
        val b = items.filterIsInstance<ChatItem.Bubble>()
        assertEquals(listOf(4L, 3L, 2L, 1L), b.map { it.msgs[0].id })
        assertTrue(b[0].first && b[0].last)
        assertTrue(b[1].last && !b[1].first)
        assertTrue(!b[2].last && !b[2].first)
        assertTrue(b[3].first && !b[3].last)
        assertTrue(items.last() is ChatItem.Day)
    }

    @Test fun albumsAreOneBubbleOldestFirst() {
        val items = buildItems(listOf(msg(5), msg(4, album = 9), msg(3, album = 9), msg(2, album = 9), msg(1)), 0) { false }
        val b = items.filterIsInstance<ChatItem.Bubble>()
        assertEquals(3, b.size)
        assertEquals(listOf(2L, 3L, 4L), b[1].msgs.map { it.id })
        assertEquals("m2", b[1].key)
    }

    @Test fun unreadMarkerOnce() {
        val items = buildItems(listOf(msg(4), msg(3), msg(2), msg(1)), 2) { false }
        assertEquals(1, items.count { it is ChatItem.Unread })
        assertEquals(2, items.indexOf(ChatItem.Unread)) // 4, 3, |, 2, 1
        assertEquals(0, buildItems(listOf(msg(2), msg(1)), 5) { false }.count { it is ChatItem.Unread })
        val hasOwn = buildItems(listOf(msg(4), msg(3, out = true), msg(2)), 2) { false }
        assertTrue(hasOwn.count { it is ChatItem.Unread } <= 1)
    }

    @Test fun daysSeparateAndKeysUnique() {
        val items = buildItems(listOf(msg(3, date = base), msg(2, date = base - 86400), msg(1, date = base - 2 * 86400)), 0) { false }
        assertEquals(3, items.count { it is ChatItem.Day })
        assertEquals(items.size, items.map { it.key }.toSet().size)
    }

    @Test fun emojiDetection() {
        assertEquals(1, isEmojiOnly("❤️"))
        assertEquals(1, isEmojiOnly("👨‍👩‍👧"))
        assertEquals(1, isEmojiOnly("🇺🇿"))
        assertEquals(2, isEmojiOnly("🇺🇿🇺🇸"))
        assertEquals(3, isEmojiOnly("😀😀😀"))
        assertEquals(1, isEmojiOnly("👍🏽"))
        assertEquals(0, isEmojiOnly("salom 😀"))
        assertEquals(0, isEmojiOnly(""))
    }

    @Test fun formatting() {
        assertEquals("12:00", Fmt.short(base, noon))
        assertEquals("Keça", Fmt.short(base - 86400, noon))
        assertEquals("Bugun", Fmt.day(base, noon))
        assertEquals("1:05", Fmt.duration(65))
        assertEquals("1:00:01", Fmt.duration(3601))
        assertEquals("1.5K", Fmt.count(1500))
        assertEquals("2K", Fmt.count(2000))
        assertEquals("1.5 MB", Fmt.size(1572864))
        assertEquals("1 hafta", Fmt.ttl(604800))
        assertTrue(Fmt.sameDay(base, base + 3600))
        assertFalse(Fmt.sameDay(base, base + 86400))
    }

    @Test fun storeAppliesUpdates() {
        val s = Store()
        val chat = TdApi.Chat().apply { id = 7; type = TdApi.ChatTypePrivate(3); title = "Ali"; positions = emptyArray(); notificationSettings = TdApi.ChatNotificationSettings().apply { useDefaultMuteFor = true } }
        s.apply(TdApi.UpdateNewChat(chat))
        s.apply(TdApi.UpdateChatPosition(7, TdApi.ChatPosition(TdApi.ChatListMain(), 5, false, null)))
        assertEquals(1, chat.positions.size)
        s.apply(TdApi.UpdateChatPosition(7, TdApi.ChatPosition(TdApi.ChatListMain(), 9, true, null)))
        assertEquals(9L, chat.positions.single().order)
        s.apply(TdApi.UpdateChatPosition(7, TdApi.ChatPosition(TdApi.ChatListMain(), 0, false, null)))
        assertEquals(0, chat.positions.size)
        assertFalse(s.isMuted(chat))
        s.apply(TdApi.UpdateScopeNotificationSettings(TdApi.NotificationSettingsScopePrivateChats(), TdApi.ScopeNotificationSettings().apply { muteFor = 100 }))
        assertTrue(s.isMuted(chat))
        val st = TdApi.ChatActiveStories(7, TdApi.StoryListMain(), 1, true, 3, arrayOf(TdApi.StoryInfo(4, 0, false, false)))
        s.apply(TdApi.UpdateChatActiveStories(st))
        assertEquals(2, s.row(chat, false).story)
        s.apply(TdApi.UpdateChatActiveStories(TdApi.ChatActiveStories(7, null, 0, true, 4, emptyArray())))
        assertEquals(0, s.row(chat, false).story)
    }

    @Test fun allLanguagesHaveSameKeysAndPlaceholders() {
        fun read(d: String) = Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""").findAll(java.io.File("src/main/res/$d/strings.xml").readText()).associate { it.groupValues[1] to it.groupValues[2] }
        val uz = read("values"); val en = read("values-en"); val tg = read("values-tg")
        assertEquals(uz.keys, en.keys); assertEquals(uz.keys, tg.keys)
        fun ph(s: String) = Regex("""%\d\${'$'}s""").findAll(s).map { it.value }.toSet()
        uz.forEach { (k, v) -> assertEquals(k, ph(v), ph(en.getValue(k))); assertEquals(k, ph(v), ph(tg.getValue(k))) }
        // Yangi alifbo: eski digraflar va apostrofli o'/g' qolmasligi kerak (brend so'zlardan tashqari)
        val old = Regex("""\b\w*(?:[oOgG]\\?['‘ʻ’]|sh|ch)\w*""")
        val allowed = setOf("hash", "Rich", "my.telegram.org")
        uz.forEach { (k, v) -> old.findAll(v.replace(Regex("""%\d\${'$'}s"""), " ")).map { it.value }.filterNot { w -> allowed.any { w.contains(it) } }.toList().let { assertTrue("$k: $it", it.isEmpty()) } }
    }

    @Test fun rowAndServiceTexts() {
        val s = Store()
        assertEquals("salom", s.preview(TdApi.MessageText(plain("salom"), null, null)))
        assertEquals(null, s.service(TdApi.MessageText(plain("x"), null, null), null))
        assertEquals("«A» yaratildi", s.service(TdApi.MessageSupergroupChatCreate("A"), null))
        assertEquals("Qöllab-quvvatlanmaydigan xabar", s.preview(TdApi.MessageUnsupported()))
    }

    @Test fun settingsSearchIgnoresAlphabet() {
        fun f(s: String) = uz.messa.app.ui.settings.foldText(s)
        assertEquals(f("O'chirish"), f("Öçiriş"))
        assertEquals("tugilgan kun", f("Tuğilgan kun"))
        assertEquals("+998 90 123 45 67", uz.messa.app.ui.settings.prettyPhone("998901234567"))
    }
}
