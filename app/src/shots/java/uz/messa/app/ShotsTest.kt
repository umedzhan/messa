package uz.messa.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.platform.testTag
import org.drinkless.tdlib.TdApi
import android.graphics.Bitmap
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uz.messa.app.data.Settings
import uz.messa.app.data.ThemeMode
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.MessaNav
import uz.messa.app.ui.NavModel
import uz.messa.app.ui.Route
import uz.messa.app.ui.theme.MessaTheme
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "uz-w392dp-h850dp-xhdpi")
class ShotsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun settle(ms: Long = 1500) {
        // Ketma-ket testlarda Compose'ning umumiy kuzatuvchisi eski looper'da qoladi: holat o'zgarishini o'zimiz yetkazamiz
        repeat((ms / 100).toInt()) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(100); Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100)); Thread.sleep(25) }
    }

    private fun shot(name: String, dark: Boolean = false, tab: String? = null, route: Route? = null, compact: Boolean = false, look: Boolean = false, full: Boolean = false, pin: String = "", floating: Boolean = false, pre: () -> Unit = {}, act: () -> Unit = {}) {
        rule.mainClock.autoAdvance = false
        Fake.install()
        if (look) Fake.profileColor()
        if (full) Fake.fullProfile()
        pre()
        val nav = NavModel()
        route?.let { nav.go(it) }
        val s = Settings(loaded = true, themeMode = if (dark) ThemeMode.Dark else ThemeMode.Light, dynamicColor = false, seed = 0xFF0061A4.toInt(), compactChat = compact, passcode = pin, floatingBar = floating)
        rule.setContent { MessaTheme(s) { Surface { CompositionLocalProvider(LocalNav provides nav) { MessaNav(nav) } } } }
        settle()
        if (tab != null) { rule.onAllNodes(hasText(tab))[0].performClick(); settle(); rule.onAllNodes(hasText(tab) and androidx.compose.ui.test.isSelected())[0].assertExists() }
        act(); settle(800)
        val b = rule.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap()
        save(b, name)
        // Varaq va dialoglar alohida oyna: captureToImage ularni ko'rmaydi, oynaning o'zidan chizamiz
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView?.let { v ->
            val d = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(d).let { c -> c.drawColor(android.graphics.Color.GRAY); v.draw(c) }
            save(d, name + "_sheet")
        }
    }

    private fun save(b: Bitmap, name: String) = File("build/shots").apply { mkdirs() }.resolve("$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun str(id: Int) = uz.messa.app.i18n.t(id)

    @Test fun chats() = shot("chats")
    @Test fun chatsDark() = shot("chats_dark", true)
    @Test fun news() = shot("news", tab = str(R.string.news))
    @Test fun contacts() = shot("contacts", tab = str(R.string.contacts))
    @Test fun settings() = shot("settings", tab = str(R.string.settings))
    @Test fun settingsDark() = shot("settings_dark", true, tab = str(R.string.settings))
    private fun swipe() { rule.onAllNodes(isRoot())[0].performTouchInput { swipeUp(height * .8f, height * .15f, 400) }; settle() }
    private fun drag(dp: Float) { rule.onAllNodes(isRoot())[0].performTouchInput { swipeUp(height * .8f, height * .8f - dp * density - viewConfiguration.touchSlop, 1500) }; settle() }
    private fun desc(id: Int) { rule.onAllNodes(hasContentDescription(str(id))).let { it[it.fetchSemanticsNodes().size - 1] }.performClick(); settle() }
    @Test fun settingsEnd() = shot("settings_end", tab = str(R.string.settings)) { swipe(); swipe() }
    @Test fun settingsLook() = shot("settings_look", true, tab = str(R.string.settings), look = true)
    @Test fun settingsSearch() = shot("settings_search", tab = str(R.string.settings)) { desc(R.string.search); rule.onAllNodes(hasSetTextAction())[0].performTextInput("rasm"); settle() }
    @Test fun settingsQr() = shot("settings_qr", tab = str(R.string.settings)) { desc(R.string.qr_code) }.also {
        // Yumaloq nuqtalar va o'rtadagi rasm bilan ham o'qilishi kerak
        val b = android.graphics.BitmapFactory.decodeFile("build/shots/settings_qr_sheet.png")
        val px = IntArray(b.width * b.height).also { p -> b.getPixels(p, 0, b.width, 0, 0, b.width, b.height) }
        val img = com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(com.google.zxing.RGBLuminanceSource(b.width, b.height, px)))
        org.junit.Assert.assertEquals("https://t.me/jasur", com.google.zxing.qrcode.QRCodeReader().decode(img, mapOf(com.google.zxing.DecodeHintType.TRY_HARDER to true)).text)
    }
    @Test fun settingsLang() = shot("settings_lang", tab = str(R.string.settings)) { swipe(); rule.onNode(hasText(str(R.string.language))).performClick(); settle() }
    @Test fun myProfile() = shot("my_profile", route = Route.MyProfile)
    @Test fun myProfileFull() = shot("my_profile_full", route = Route.MyProfile, full = true)
    @Test fun myProfileLook() = shot("my_profile_look", true, route = Route.MyProfile, look = true, full = true)
    @Test fun myProfileEnd() = shot("my_profile_end", route = Route.MyProfile, full = true) { swipe(); swipe() }
    @Test fun myProfileStuck1() = shot("my_profile_stuck1", true, route = Route.MyProfile, look = true, full = true) { swipe(); drag(170f) }
    @Test fun myProfileStuck2() = shot("my_profile_stuck2", true, route = Route.MyProfile, look = true, full = true) { swipe(); drag(210f) }
    @Test fun myProfileStuck3() = shot("my_profile_stuck3", route = Route.MyProfile, full = true) { swipe(); swipe(); swipe() }
    @Test fun myProfileLookEnd() = shot("my_profile_look_end", true, route = Route.MyProfile, look = true, full = true) { swipe() }
    @Test fun settingsStorage() = shot("settings_storage", route = Route.StorageUse)
    @Test fun settingsEdit() = shot("settings_edit", route = Route.EditProfile)
    /** Xabar ochiq turganda reaksiya va bot tugmasi darhol yangilanishi shart. */
    @Test fun realtime() = shot("realtime", route = Route.Chat(2)) {
        Fake.history(2); settle()
        Fake.emit(TdApi.UpdateMessageEdited(2, 26, 1, Fake.buttons("Eski tugma"))); Fake.emit(TdApi.UpdateMessageInteractionInfo(2, 26, Fake.reaction("🎉", 7))); settle()
        rule.onNode(hasText("Eski tugma")).assertExists(); rule.onNode(hasText("🎉")).assertExists()
        Fake.emit(TdApi.UpdateMessageEdited(2, 26, 2, Fake.buttons("Yangi tugma"))); Fake.emit(TdApi.UpdateMessageInteractionInfo(2, 26, Fake.reaction("🏆", 8))); settle()
        rule.onNode(hasText("Yangi tugma")).assertExists(); rule.onNode(hasText("Eski tugma")).assertDoesNotExist(); rule.onNode(hasText("🏆")).assertExists(); rule.onNode(hasText("🎉")).assertDoesNotExist()
    }
    @Test fun story() = shot("story", route = Route.StoryViewer(1, listOf(1, 2), 0), full = true) { drag(120f) }
    @Test fun myMusic() = shot("my_music", route = Route.MyProfile, full = true) { rule.onNode(hasText("Yomg'ir")).performClick(); settle() }
    @Test fun playerArt() = player("player_art", true, true, true)
    private fun player(name: String, dark: Boolean, playing: Boolean, art: Boolean = false, pos: Float = .4f) {
        rule.mainClock.autoAdvance = false
        Fake.install(); Fake.fullProfile()
        val q = Fake.tracks()
        if (art) {
            val b = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(b).drawPaint(android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 300f, 300f, 0xFFE0563B.toInt(), 0xFF5B1A3A.toInt(), android.graphics.Shader.TileMode.CLAMP) })
            @Suppress("UNCHECKED_CAST")
            (uz.messa.app.ui.media.Artwork::class.java.getDeclaredField("cache").apply { isAccessible = true }.get(null) as android.util.LruCache<Int, Any>).put(q[1].fileId, b.asImageBitmap() to ByteArray(0))
        }
        val st = uz.messa.app.ui.media.AudioState(q[1].key, playing, pos, (q[1].duration * pos).toInt(), title = q[1].title, artist = q[1].artist, track = q[1], index = 1, count = q.size, durationSec = q[1].duration, shuffle = true)
        val s = Settings(loaded = true, themeMode = if (dark) ThemeMode.Dark else ThemeMode.Light, dynamicColor = false, seed = 0xFF0061A4.toInt())
        rule.setContent { MessaTheme(s) { Surface { CompositionLocalProvider(LocalNav provides NavModel()) { uz.messa.app.ui.media.PlayerContent(st, q, MessaApp.instance.audio) {} } } } }
        settle()
        save(rule.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap(), name)
    }
    @Test fun player() = player("player", false, true)
    @Test fun playerStart() = player("player_start", true, true, true, 0f)
    @Test fun playerEarly() = player("player_early", true, true, true, .03f)
    @Test fun playerLate() = player("player_late", true, true, true, .9f)
    @Test fun playerAlmost() = player("player_almost", true, true, true, .985f)
    @Test fun playerEnd() = player("player_end", true, true, true, 1f)
    @Test fun playerDark() = player("player_dark", true, false)
    private fun attach(tab: Int? = null) { desc(R.string.attach); tab?.let { rule.onAllNodes(hasText(str(it))).let { n -> n[n.fetchSemanticsNodes().size - 1] }.performClick(); settle() } }
    @Test fun attachGallery() = shot("attach_gallery", route = Route.Chat(2)) { Fake.gallery(); attach() }
    @Test fun attachPicked() = shot("attach_picked", true, route = Route.Chat(2)) {
        Fake.gallery(); attach()
        rule.onAllNodes(isRoot()).let { it[it.fetchSemanticsNodes().size - 1] }.performTouchInput { listOf(.62f, .95f).forEach { x -> down(androidx.compose.ui.geometry.Offset(width * x, height * .625f)); up() } }; settle()
    }
    @Test fun attachPlace() = shot("attach_place", route = Route.Chat(2)) { Fake.places(); attach(R.string.location_2) }
    @Test fun attachPlaceDark() = shot("attach_place_dark", true, route = Route.Chat(2)) { Fake.places(); attach(R.string.location_2) }
    @Test fun attachFiles() = shot("attach_files", route = Route.Chat(2)) { Fake.gallery(); attach(R.string.file) }
    @Test fun attachPoll() = shot("attach_poll", route = Route.Chat(2)) { Fake.gallery(); attach(R.string.poll) }
    @Test fun attachContact() = shot("attach_contact", route = Route.Chat(2)) { Fake.gallery(); attach(R.string.contact) }
    @Test fun venue() = shot("venue", route = Route.Chat(2)) { Fake.places(); Fake.place(2); settle() }
    @Test fun birthday() = shot("birthday", route = Route.EditProfile, full = true) { rule.onNode(hasText(str(R.string.birthday))).performClick(); settle() }
    @Test fun storyPick() = shot("story_pick") { Fake.gallery(); desc(R.string.add_story) }
    @Test fun storyWide() = shot("story_wide", route = Route.StoryPost(Fake.photo(1600, 1000), false))
    @Test fun storyShare() = shot("story_share", route = Route.StoryPost(Fake.photo(1080, 1900), false)) { rule.onNode(hasText(str(R.string.next))).performClick(); settle() }
    @Test fun storyText() = shot("story_text", route = Route.StoryPost(Fake.photo(1080, 1900), false)) {
        desc(R.string.add_text); rule.onAllNodes(hasSetTextAction()).let { it[it.fetchSemanticsNodes().size - 1] }.performTextInput("Salom!"); settle()
        rule.onNode(hasText(str(R.string.done))).performClick(); settle(); rule.onNode(hasText("Salom!")).assertExists(); desc(R.string.draw)
    }
    /** Saqlanadigan rasm: 1080x1920, keng rasm kesilmaydi, foni bo'sh qolmaydi. */
    @Test fun storyRender() {
        Fake.install()
        val s = uz.messa.app.ui.stories.StoryCanvas(uz.messa.app.ui.stories.loadUpright(File(Fake.photo(1600, 1000)))!!)
        s.add(uz.messa.app.ui.stories.Overlay("Salom", androidx.compose.ui.graphics.Color.White, false, true).apply { y = .15f; rot = 12f })
        s.add(uz.messa.app.ui.stories.StrokeItem(listOf(androidx.compose.ui.geometry.Offset(.2f, .8f), androidx.compose.ui.geometry.Offset(.8f, .85f)), androidx.compose.ui.graphics.Color.Red, .02f))
        val b = android.graphics.BitmapFactory.decodeFile(s.render(File("build/shots/story_render.jpg")).path)
        org.junit.Assert.assertEquals(1080 to 1920, b.width to b.height); org.junit.Assert.assertEquals(s.fit, s.scale)
        val p = b.getPixel(540, 1580); org.junit.Assert.assertTrue(android.graphics.Color.red(p) > 180 && android.graphics.Color.blue(p) < 90)
    }
    /** Tepaga surib qaytganda yangilash chiqmaydi; eng tepadan tortilganda chiqadi. */
    @Test fun newsRefresh() = shot("news_scrolled", tab = str(R.string.news)) {
        val n = java.util.concurrent.atomic.AtomicInteger()
        Fake.feed { n.incrementAndGet() }
        rule.onNode(hasText(str(R.string.following_feed))).performClick(); settle(); org.junit.Assert.assertTrue(n.get() > 0); n.set(0)
        fun pull(up: Float, down: Float) { rule.onAllNodes(isRoot())[0].performTouchInput { down(androidx.compose.ui.geometry.Offset(width / 2f, height * .6f)); repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(0f, -up / 10)); advanceEventTime(16) }; repeat(20) { moveBy(androidx.compose.ui.geometry.Offset(0f, down / 20)); advanceEventTime(16) }; up() }; settle() }
        pull(120f, 1100f); org.junit.Assert.assertEquals(0, n.get())
        pull(0f, 1000f); org.junit.Assert.assertTrue(n.get() > 0)
        rule.onAllNodes(isRoot())[0].performTouchInput { swipeUp(height * .7f, height * .7f - 120 * density, 1500) }; settle()
    }
    // Haqiqiy telefon eni: 360dp
    @Config(qualifiers = "uz-w360dp-h800dp-xhdpi") @Test fun wideChat() = shot("wide_chat", route = Route.Chat(2)) { Fake.long(2) }
    @Config(qualifiers = "uz-w360dp-h800dp-xhdpi") @Test fun wideGroup() = shot("wide_group", route = Route.Chat(Fake.GROUP)) { Fake.long(Fake.GROUP) }
    @Config(qualifiers = "uz-w360dp-h800dp-xhdpi") @Test fun wideChannel() = shot("wide_channel", route = Route.Chat(Fake.CHANNEL)) { Fake.long(Fake.CHANNEL) }
    @Test fun chat() = shot("chat", route = Route.Chat(2)) { Fake.history(2) }
    @Test fun chatDark() = shot("chat_dark", true, route = Route.Chat(2)) { Fake.history(2) }
    @Test fun group() = shot("group", route = Route.Chat(Fake.GROUP)) { Fake.history(Fake.GROUP) }
    @Test fun compact() = shot("compact", route = Route.Chat(Fake.GROUP), compact = true) { Fake.history(Fake.GROUP) }
    @Test fun profile() = shot("profile", route = Route.Profile(2))
    @Test fun botProfile() = shot("profile_bot", route = Route.Profile(8))
    @Test fun channelProfile() = shot("profile_channel", route = Route.Profile(Fake.CHANNEL))
    @Test fun groupProfile() = shot("profile_group", route = Route.Profile(Fake.GROUP))
    @Test fun appearance() = shot("appearance", route = Route.Appearance)
    @Test fun privacy() = shot("privacy", route = Route.Privacy)
    private fun type(pin: String) { pin.forEach { d -> rule.onAllNodes(hasText("$d")).let { n -> n[n.fetchSemanticsNodes().size - 1] }.performClick(); settle(300) } }
    @Test fun pinTyping() = shot("pin_typing", route = Route.Passcode) { rule.onNode(hasText(str(R.string.off))).performClick(); settle(); type("120") }
    /** Yangi parol, noto'g'ri takror (xato matni chiqadi va qayta teriladi), keyin to'g'ri takror. */
    @Test fun pinWrong() = shot("pin_wrong", true, route = Route.Passcode) {
        rule.onNode(hasText(str(R.string.off))).performClick(); settle()
        type("1234"); settle(); rule.onNode(hasText(str(R.string.repeat_passcode))).assertExists()
        type("1235"); settle(); rule.onNode(hasText(str(R.string.passcodes_differ))).assertExists()
        type("1"); settle(); rule.onNode(hasText(str(R.string.passcodes_differ))).assertDoesNotExist(); type("234"); settle()
        rule.onNode(hasText(str(R.string.repeat_passcode))).assertDoesNotExist()
    }
    @Test fun pinError() = shot("pin_error", true, route = Route.Passcode) { rule.onNode(hasText(str(R.string.off))).performClick(); settle(); type("1234"); settle(); type("1235") }
    @Test fun barChats() = shot("bar_chats", floating = true)
    @Test fun barChatsDark() = shot("bar_chats_dark", true, floating = true)
    @Test fun barNews() = shot("bar_news", floating = true, tab = str(R.string.news))
    @Test fun barContacts() = shot("bar_contacts", floating = true, tab = str(R.string.contacts))
    @Test fun barSelect() = shot("bar_select", floating = true) { rule.onAllNodes(hasText("Bobur Toshmatov"))[0].performTouchInput { longClick() }; settle(); rule.onNode(hasTestTag("floating_bar")).assertDoesNotExist() }
    /** Tor ekran va katta yozuvda ham panel ekrandan chiqmaydi. */
    @Config(qualifiers = "uz-w320dp-h700dp-xhdpi", fontScale = 1.5f)
    @Test fun barNarrow() = shot("bar_narrow", floating = true, tab = str(R.string.settings)) { val b = rule.onNode(hasTestTag("floating_bar")).fetchSemanticsNode().boundsInRoot; org.junit.Assert.assertTrue("$b", b.left >= 0f && b.right <= 640f) }
    /** Sozlamalarning oxirgi qatori suzuvchi panel ustida qoladi. */
    @Test fun barSettingsEnd() = shot("bar_settings_end", floating = true, tab = str(R.string.settings)) {
        repeat(3) { swipe() }
        val row = rule.onNode(hasText(str(R.string.about))).fetchSemanticsNode().boundsInRoot
        val bar = rule.onNode(hasTestTag("floating_bar")).fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue("$row $bar", row.bottom <= bar.top)
    }
    @Test fun barSetting() = shot("bar_setting", route = Route.Appearance) { swipe(); rule.onNode(hasText(str(R.string.floating_bar))).assertExists() }

    private val backs get() = rule.activity.onBackPressedDispatcher
    private fun ev(p: Float, edge: Int = androidx.activity.BackEventCompat.EDGE_LEFT) = androidx.activity.BackEventCompat(p * 700f, 800f, p, edge)
    /** Haqiqiy barmoq kabi 0 dan boshlab asta suradi. */
    private fun pull(p: Float) { rule.runOnUiThread { backs.dispatchOnBackStarted(ev(0f)) }; settle(100); for (k in 1..5) { rule.runOnUiThread { backs.dispatchOnBackProgressed(ev(p * k / 5)) }; settle(100) } }
    private val inChats get() = rule.onAllNodes(hasText("Dilnoza Karimova")).fetchSemanticsNodes().isNotEmpty()
    private val inSettings get() = rule.onAllNodes(hasText(str(R.string.data_storage))).fetchSemanticsNodes().isNotEmpty()
    /** Orqaga surilayotganda ikkala sahifa ham ko'rinadi: Chatlar chapdan kiryapti, Sozlamalar o'ngga ketyapti; panelda belgilar yarim yongan. */
    @Test fun tabBackHalf() = shot("tab_back_half", tab = str(R.string.settings)) { org.junit.Assert.assertFalse(inChats); pull(.5f); settle(300); org.junit.Assert.assertTrue("chatlar $inChats sozlamalar $inSettings", inChats && inSettings) }
    @Test fun tabBackPeek() = shot("tab_back_peek", tab = str(R.string.settings)) { pull(.2f); settle(300) }
    /** Yangiliklar Chatlarning chapida: u chapga ketadi, Chatlar o'ngdan kiradi. */
    @Test fun tabBackNews() = shot("tab_back_news", tab = str(R.string.news), floating = true) { pull(.3f); settle(300); org.junit.Assert.assertTrue(rule.onAllNodes(hasText("Dilnoza Karimova"))[0].fetchSemanticsNode().positionInRoot.x > 300f) }
    /** Panel tartibi: Yangiliklar, Chatlar, Kontaktlar, Sozlamalar; ilova Chatlardan ochiladi. */
    @Test fun tabOrder() = shot("tab_order") {
        org.junit.Assert.assertTrue(inChats)
        val x = listOf(R.string.news, R.string.chats, R.string.contacts, R.string.settings).map { id -> rule.onAllNodes(hasText(str(id)) and androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Selected))[0].fetchSemanticsNode().boundsInRoot.left }
        org.junit.Assert.assertEquals(x.sorted(), x)
    }
    @Test fun tabBackHalfBar() = shot("tab_back_half_bar", true, floating = true, tab = str(R.string.contacts)) { pull(.35f); settle(300) }
    @Test fun tabBackDone() = shot("tab_back_done", tab = str(R.string.settings)) { pull(.5f); settle(200); rule.runOnUiThread { backs.onBackPressed() }; settle(); org.junit.Assert.assertTrue("chatlar=$inChats sozlamalar=$inSettings", inChats && !inSettings) }
    @Test fun tabBackNewsDone() = shot("tab_back_news_done", tab = str(R.string.news), floating = true) { pull(.4f); settle(200); rule.runOnUiThread { backs.onBackPressed() }; settle(); org.junit.Assert.assertTrue(inChats); rule.onNode(hasText(str(R.string.chats)) and androidx.compose.ui.test.isSelected()).assertExists() }
    @Test fun tabBackCancel() = shot("tab_back_cancel", tab = str(R.string.settings)) {
        pull(.5f); settle(200); rule.runOnUiThread { backs.dispatchOnBackCancelled() }; settle(); org.junit.Assert.assertTrue(!inChats && inSettings)
        // Bekor qilingandan keyin yana ishlaydi
        pull(.3f); settle(200); org.junit.Assert.assertTrue(inChats); rule.runOnUiThread { backs.dispatchOnBackCancelled() }; settle()
    }
    /** So'nish tugamasdan boshqa bo'lim bosilsa - o'sha bo'lim qoladi. */
    @Test fun tabBackTap() = shot("tab_back_tap", tab = str(R.string.settings)) {
        pull(.3f); settle(200); rule.runOnUiThread { backs.onBackPressed() }; settle(100)
        rule.onAllNodes(hasText(str(R.string.contacts)))[0].performClick(); settle(); org.junit.Assert.assertTrue(!inSettings && !inChats)
    }
    private val land get() = uz.messa.app.ui.Landing
    private fun frames(name: String, vararg at: Long) { var was = 0L; for (x in at) { settle(x - was); was = x; save(rule.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap(), "${name}_$x") } }
    private fun draw() { rule.onAllNodes(isRoot())[0].captureToImage() }
    private fun back() = rule.runOnUiThread { backs.onBackPressed() }
    private fun tapRow() = rule.onAllNodes(hasText("Mahalla futbol jamoasi"))[0].performClick()
    /** Parvozdan keyin hech bir element yashirin qolmaydi. */
    private fun allShown() = org.junit.Assert.assertEquals("", land.nodes.filter { it.hidden }.joinToString { "${it.key} ${it.part} page=${it.page} attached=${it.at?.isAttached}" })
    /** Qator bosilganda o'zi kattalashib chatga aylanadi, orqaga qaytganda yana qatorga. */
    @Test fun landOpenClose() = shot("land_done", pre = { Fake.history(Fake.GROUP) }) {
        tapRow(); frames("land_open", 100, 200, 300); settle(); org.junit.Assert.assertFalse(inChats); allShown()
        back(); frames("land_close", 100, 200, 300); settle(); org.junit.Assert.assertTrue(inChats); allShown()
    }
    /** Ochilish tugamasdan qaytilsa ham o'sha qatorga yopiladi: yon tomonga chiqib ketmaydi. */
    @Test fun landQuickBack() = shot("land_quick") {
        for (wait in listOf(100L, 200L, 300L, 500L, 900L)) {
            tapRow(); settle(wait); draw(); back(); settle(100); draw(); frames("land_quick_$wait", 100)
            org.junit.Assert.assertNotNull("$wait", land.mode); settle(); org.junit.Assert.assertTrue("$wait", inChats); draw(); allShown()
        }
    }
    /** Barmoq bilan: barmoq ekranda turganda faqat kichrayadi, qo'yib yuborilganda qatorga aylanadi; bekor qilinsa chat joyida qoladi. */
    @Test fun landPull() = shot("land_pull", true, route = Route.Chat(Fake.GROUP), floating = true, pre = { Fake.history(Fake.GROUP) }) {
        pull(.3f); frames("land_pull", 200); rule.runOnUiThread { backs.dispatchOnBackProgressed(ev(.55f)) }; frames("land_pull_more", 200)
        org.junit.Assert.assertEquals("barmoq bilan bir xil", .55f, land.drawn, .03f); org.junit.Assert.assertEquals(0f, land.down, .001f)
        rule.runOnUiThread { backs.dispatchOnBackCancelled() }; frames("land_cancel", 200, 400, 600); settle(); org.junit.Assert.assertFalse(inChats); allShown()
        pull(.3f); draw(); back(); frames("land_pull_go", 200); org.junit.Assert.assertTrue("qo'yib yuborilgach davom etadi: ${land.down}", land.down > .05f && land.down < .99f)
        frames("land_pull_go_on", 200); settle(); org.junit.Assert.assertTrue(inChats); allShown()
    }
    /** Kichik pleyer kattalashib ochiladi va yana kichik pleyerga yopiladi: muqova uchib o'tadi. Pastga tortish ham shunday. */
    @Suppress("UNCHECKED_CAST")
    @Test fun landPlayer() {
        val flow = uz.messa.app.ui.media.AudioPlayer::class.java.getDeclaredField("_state").apply { isAccessible = true }.get(MessaApp.instance.audio) as kotlinx.coroutines.flow.MutableStateFlow<uz.messa.app.ui.media.AudioState>
        shot("land_player", pre = {
            Fake.fullProfile(); val q = Fake.tracks()
            flow.value = uz.messa.app.ui.media.AudioState(q[1].key, true, .4f, 80, title = q[1].title, artist = q[1].artist, track = q[1], index = 1, count = q.size, durationSec = q[1].duration)
        }) {
            rule.onAllNodes(hasText(flow.value.title))[0].performClick(); frames("land_player_open", 100, 200, 300); settle(); org.junit.Assert.assertFalse(inChats); allShown()
            back(); frames("land_player_close", 100, 200, 300); settle(); org.junit.Assert.assertTrue(inChats); allShown()
            rule.onAllNodes(hasText(flow.value.title))[0].performClick(); settle()
            val root = rule.onAllNodes(isRoot())[0]
            root.performTouchInput { down(androidx.compose.ui.geometry.Offset(width * .5f, 300f)) }
            for (k in 1..12) { root.performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, 40f)) }; settle(100); draw() }
            frames("land_player_drag", 100); org.junit.Assert.assertEquals("sahifa barmoq ostida", 480f / 1700f, land.drawn, .05f)
            root.performTouchInput { up() }; frames("land_player_drop", 100, 300); settle(); org.junit.Assert.assertTrue(inChats); allShown()
        }
        flow.value = uz.messa.app.ui.media.AudioState()
    }
    /** Oddiy sahifa ham barmoq qo'yib yuborilganda birdan yo'qolmay, chiqib ketguncha ko'rinib turadi. */
    @Test fun releaseKeepsPage() = shot("release_page", route = Route.Privacy) {
        pull(.3f); rule.runOnUiThread { backs.onBackPressed() }; frames("release_page", 200)
        rule.onAllNodes(hasText(str(R.string.blocked_users)))[0].assertExists(); settle(); org.junit.Assert.assertTrue(inChats); rule.onNode(hasText(str(R.string.blocked_users))).assertDoesNotExist()
    }
    /** Ro'yxatda ko'rinmaydigan chat o'z joyida kichrayib so'nadi. */
    @Test fun landNoRow() = shot("land_norow", route = Route.Chat(987654L)) { back(); frames("land_norow", 200); settle(); org.junit.Assert.assertTrue(inChats) }
    private fun tick(ms: Long) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(ms); Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms)); Thread.sleep(4) }
    /** Qo'nish paytida birorta kadrda ham qator yo'qolib-paydo bo'lmaydi: kadrma-kadr solishtiriladi. */
    private fun smooth(name: String, y0: Int, h: Int) {
        val seen = ArrayList<Triple<Int, Float, Bitmap>>()
        repeat(60) { i -> tick(16); val b = rule.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap(); if (land.down > .99f) seen += Triple(i * 16, land.down, Bitmap.createBitmap(b, 0, y0, b.width, h)) }
        val end = seen.last().third
        fun diff(a: Bitmap): Float { var n = 0; var all = 0; for (x in 0 until a.width step 4) for (y in 0 until a.height step 4) { all++; val p = a.getPixel(x, y); val q = end.getPixel(x, y); if (listOf(0, 8, 16).any { kotlin.math.abs((p shr it and 255) - (q shr it and 255)) > 40 }) n++ }; return n * 100f / all }
        val near = seen.filter { it.second > .999f }
        near.take(7).forEach { save(it.third, "${name}_${it.first}") }
        val worst = near.maxOf { diff(it.third) }
        org.junit.Assert.assertTrue("eng katta farq $worst% : " + near.take(12).map { "${it.first}:${diff(it.third)}" }, worst < 4f)
    }
    @Test fun landNoBlinkPop() = shot("land_end") { tapRow(); settle(); back(); smooth("land_end", 420, 340) }
    @Test fun landNoBlinkPull() = shot("land_end_pull", true) { tapRow(); settle(); pull(.3f); draw(); back(); smooth("land_end_pull", 420, 340) }
    /** Hikoyalar qatori yig'ilgan bo'lsa, chatdan qaytganda ham yig'ilgan turadi. */
    @Test fun landKeepsScroll() = shot("land_scroll") {
        drag(150f); val y = rule.onAllNodes(hasText("Bobur Toshmatov"))[0].fetchSemanticsNode().positionInRoot.y
        rule.onAllNodes(hasText("Bobur Toshmatov"))[0].performClick(); settle(); back(); settle()
        org.junit.Assert.assertEquals(y, rule.onAllNodes(hasText("Bobur Toshmatov"))[0].fetchSemanticsNode().positionInRoot.y, 1f)
    }
    /** README rasmlari (docs/screenshots): faqat DOCS=1 bilan chiziladi. */
    private fun doc(f: () -> Unit) { org.junit.Assume.assumeTrue(System.getenv("DOCS") != null); Fake.docs = true; try { f() } finally { Fake.docs = false } }
    @Config(qualifiers = "en-w392dp-h850dp-xhdpi") @Test fun docEnChats() = doc { shot("doc_en_chats", floating = true) }
    @Config(qualifiers = "en-w392dp-h850dp-xhdpi") @Test fun docEnChat() = doc { shot("doc_en_chat", route = Route.Chat(2)) { Fake.history(2) } }
    @Config(qualifiers = "en-w392dp-h850dp-xhdpi") @Test fun docEnGroup() = doc { shot("doc_en_group", true, route = Route.Chat(Fake.GROUP)) { Fake.history(Fake.GROUP) } }
    @Config(qualifiers = "en-w392dp-h850dp-xhdpi") @Test fun docEnPlayer() = doc { player("doc_en_player", true, true, true) }
    @Config(qualifiers = "en-w392dp-h850dp-xhdpi") @Test fun docEnLook() = doc { shot("doc_en_look", route = Route.Appearance) }
    @Config(qualifiers = "tg-w392dp-h850dp-xhdpi") @Test fun docTgChats() = doc { shot("doc_tg_chats", floating = true) }
    @Config(qualifiers = "tg-w392dp-h850dp-xhdpi") @Test fun docTgChat() = doc { shot("doc_tg_chat", route = Route.Chat(2)) { Fake.history(2) } }
    @Config(qualifiers = "tg-w392dp-h850dp-xhdpi") @Test fun docTgGroup() = doc { shot("doc_tg_group", true, route = Route.Chat(Fake.GROUP)) { Fake.history(Fake.GROUP) } }
    @Config(qualifiers = "tg-w392dp-h850dp-xhdpi") @Test fun docTgPlayer() = doc { player("doc_tg_player", true, true, true) }
    @Config(qualifiers = "tg-w392dp-h850dp-xhdpi") @Test fun docTgLook() = doc { shot("doc_tg_look", route = Route.Appearance) }
    private val lock get() = uz.messa.app.ui.extra.AppLock
    /** PIN bo'lsa tepadagi tugma darhol qulflaydi, PIN bo'lmasa tugma yo'q. */
    @Test fun lockButton() = shot("lock_button", pin = lock.hash("1234"), pre = { lock.locked.value = false }) {
        org.junit.Assert.assertFalse(lock.locked.value); desc(R.string.lock_now); org.junit.Assert.assertTrue(lock.locked.value)
    }
    @Test fun lockButtonHidden() = shot("lock_none") { rule.onNode(hasContentDescription(str(R.string.lock_now))).assertDoesNotExist() }
    /** Aloqa kutilayotganda uzun matn tugmalarni siqib chiqarmaydi (tor ekran, uzun matn). */
    @Config(qualifiers = "en-w320dp-h700dp-xhdpi")
    @Test fun lockButtonNarrow() = shot("lock_narrow", pin = lock.hash("1234"), pre = { uz.messa.app.MessaApp.instance.store.connection.value = TdApi.ConnectionStateWaitingForNetwork() }) {
        for (d in listOf(R.string.lock_now, R.string.search)) org.junit.Assert.assertEquals(48f * rule.density.density, rule.onNode(hasContentDescription(str(d))).fetchSemanticsNode().size.width.toFloat(), 1f)
    }
    @Test fun passcode() = shot("passcode", route = Route.Passcode)
    @Test fun twoStep() = shot("twostep", route = Route.TwoStep)
    @Test fun autoDl() = shot("autodl", route = Route.AutoDownload)
    @Test fun wallpapers() = shot("wallpapers", route = Route.Wallpapers(2))
    @Test fun stars() = shot("stars", route = Route.Stars)
    @Test fun saved() = shot("saved", route = Route.Saved)
    @Test fun stickers() = shot("stickers", route = Route.MyStickers)
    @Test fun business() = shot("business", route = Route.Business)

    private fun click(s: String) { rule.onAllNodes(hasText(s)).let { it[it.fetchSemanticsNodes().size - 1] }.performClick(); settle() }
    private fun about(name: String, dark: Boolean, open: Boolean) {
        rule.mainClock.autoAdvance = false; Fake.install(); Fake.about()
        val nav = NavModel().apply { go(Route.Profile(Fake.CHANNEL)) }
        val s = Settings(loaded = true, themeMode = if (dark) ThemeMode.Dark else ThemeMode.Light, dynamicColor = false, seed = 0xFF0061A4.toInt())
        rule.setContent { MessaTheme(s) { Surface { CompositionLocalProvider(LocalNav provides nav) { MessaNav(nav) } } } }
        settle()
        rule.onNode(hasText(str(R.string.see_more), true), true).assertExists()
        if (open) { rule.onNode(hasText(str(R.string.see_more)), true).performClick(); settle(); rule.onNode(hasText(str(R.string.see_less)), true).assertExists(); rule.onNode(hasText(str(R.string.see_more)), true).assertDoesNotExist() }
        save(rule.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap(), name)
    }
    @Test fun aboutClosed() = about("about_closed", false, false)
    @Test fun aboutOpen() = about("about_open", true, true)
    private fun sheetFor(name: String, dark: Boolean = false, act: () -> Unit = {}, body: @androidx.compose.runtime.Composable () -> Unit) {
        rule.mainClock.autoAdvance = false; Fake.install(); Fake.gifts()
        val s = Settings(loaded = true, themeMode = if (dark) ThemeMode.Dark else ThemeMode.Light, dynamicColor = false, seed = 0xFF0061A4.toInt())
        rule.setContent { MessaTheme(s) { Surface { CompositionLocalProvider(LocalNav provides NavModel()) { body() } } } }
        settle(2500); act()
        val v = org.robolectric.shadows.ShadowDialog.getLatestDialog()!!.window!!.decorView
        val d = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(d).let { c -> c.drawColor(android.graphics.Color.GRAY); v.draw(c) }; save(d, name)
    }
    private fun got(i: Int): uz.messa.app.ui.bot.GiftInfo { val l = (MessaApp.instance.td.stub!!(TdApi.GetReceivedGifts()) as TdApi.ReceivedGifts).gifts; return uz.messa.app.ui.bot.GiftInfo.of(l[i], TdApi.MessageSenderUser(1), true) }
    private fun tap(id: Int) { rule.onAllNodes(hasText(str(id), true)).let { n -> n[n.fetchSemanticsNodes().size - 1] }.performClick(); settle(2500) }
    private fun tap(s: String) { rule.onAllNodes(hasText(s)).let { n -> n[n.fetchSemanticsNodes().size - 1] }.performClick(); settle(600) }
    @Test fun ppPrivacy() = shot("pp_privacy", route = Route.Privacy, pre = { Fake.people() })
    @Test fun ppRule() = shot("pp_rule", route = Route.PrivacyRule(uz.messa.app.ui.settings.PrivacyKind.Invites), pre = { Fake.people() })
    @Test fun ppRulePick() = shot("pp_rule_pick", true, route = Route.PrivacyRule(uz.messa.app.ui.settings.PrivacyKind.Photo), pre = { Fake.people() }) {
        tap(R.string.never_allow); tap("Madina Yusupova")
    }
    /** Istisno tanlanib saqlansa, TDLib'ga to'g'ri qoida ketadi. */
    @Test fun ppRuleSave() = shot("pp_rule_save", route = Route.PrivacyRule(uz.messa.app.ui.settings.PrivacyKind.Photo), pre = { Fake.people(); Fake.sent.clear() }) {
        tap(R.string.never_allow); tap("Madina Yusupova"); rule.onNode(hasText(str(R.string.save), true)).performClick(); settle(2500)
        val r = uz.messa.app.ui.settings.PrivacyState.of((Fake.sent.last() as TdApi.SetUserPrivacySettingRules).rules)
        org.junit.Assert.assertEquals(setOf(3L, 4L), r.deny); org.junit.Assert.assertEquals(setOf(2L, 5L, Fake.GROUP), r.allow); org.junit.Assert.assertEquals(1, r.base)
    }
    @Test fun ppMembers() = shot("pp_members", route = Route.ChatMembers(Fake.GROUP, 0), pre = { Fake.people() }) { desc(R.string.add); settle(2000); tap("Bobur Toshmatov"); tap("Kamola") }
    @Test fun ppFailed() = shot("pp_failed", route = Route.ChatMembers(Fake.GROUP, 0), pre = { Fake.people(); Fake.sent.clear() }) {
        desc(R.string.add); settle(2000); tap("Bobur Toshmatov"); tap("Kamola"); rule.onNode(hasText(str(R.string.add) + " · 2")).performClick(); settle(3000)
        org.junit.Assert.assertArrayEquals(longArrayOf(5, 6), (Fake.sent.last() as TdApi.AddChatMembers).userIds)
        rule.onNode(hasText(str(R.string.not_added_title))).assertExists()
    }
    @Test fun ppGroup() = shot("pp_group", route = Route.NewGroup(false), pre = { Fake.people() })
    @Test fun ppCrop() {
        rule.mainClock.autoAdvance = false
        Fake.install()
        val b = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(b).apply { drawPaint(android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 1200f, 800f, 0xFFE0A03B.toInt(), 0xFF2B6E8F.toInt(), android.graphics.Shader.TileMode.CLAMP) }); drawCircle(600f, 400f, 180f, android.graphics.Paint().apply { color = -1 }) }
        rule.setContent { MessaTheme(Settings(loaded = true, dynamicColor = false)) { uz.messa.app.ui.profile.CropPane(b, {}) {} } }
        settle(); save(rule.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap(), "pp_crop")
        // Tayyor rasm: markazdagi oq doira markazda qoladi, burchak bo'sh emas
        val f = kotlinx.coroutines.runBlocking { uz.messa.app.ui.profile.render(MessaApp.instance, b, uz.messa.app.ui.profile.Crop(1200, 800, 1.5f, turn = 1, flip = true)) }
        val o = android.graphics.BitmapFactory.decodeFile(f.path)
        org.junit.Assert.assertEquals(640, o.width); org.junit.Assert.assertEquals(640, o.height)
        org.junit.Assert.assertTrue(android.graphics.Color.blue(o.getPixel(320, 320)) > 245); org.junit.Assert.assertTrue(android.graphics.Color.blue(o.getPixel(3, 3)) < 230)
    }
    private fun video(name: String, s: uz.messa.app.ui.media.VideoUi, ui: Boolean = true, drag: Float? = null, skip: Int = 0, fast: Boolean = false) {
        rule.mainClock.autoAdvance = false
        Fake.install()
        rule.setContent { MessaTheme(Settings(loaded = true, dynamicColor = false)) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF6A8F7A))) {
            uz.messa.app.ui.media.VideoOverlay(s, ui, drag, skip, fast, "Bugungi öyindan eng yaxşi lahzalar. Tölan yozuv kanalda, havolasi pastda qoldirildi, albatta köring", true, {}, {}, {}, {}, {}, {}, {}, {})
        } } }
        settle(800); save(rule.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap(), name)
    }
    private val vid = uz.messa.app.ui.media.VideoUi(playing = true, pos = 83_000, dur = 245_000, buffered = 150_000)
    @Test fun vpPlay() = video("vp_play", vid)
    @Test fun vpWait() = video("vp_wait", vid.copy(playing = false, waiting = true, muted = true, speed = 1.5f))
    @Test fun vpDrag() = video("vp_drag", vid, drag = .72f)
    @Test fun vpSkip() = video("vp_skip", vid, ui = false, skip = 20, fast = true)
    @Test fun vpEnd() = video("vp_end", vid.copy(playing = false, ended = true, pos = 245_000, buffered = 245_000))
    @Test fun vpFail() = video("vp_fail", vid.copy(playing = false, failed = true))
    /** QR oynasi rasmidan kodni skanerdek o'qiymiz: bezak o'qilishiga xalaqit bermasin. */
    private fun qr(name: String, style: String, dark: Boolean = false) {
        MessaApp.instance.getSharedPreferences("qr", 0).edit().putString("style", style).commit()
        shot(name, dark, route = Route.MyQr, pre = { Fake.qr() }) { settle(1200) }
        scan(android.graphics.BitmapFactory.decodeFile("build/shots/$name.png"))
    }
    private fun scan(b: Bitmap) {
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        val r = com.google.zxing.qrcode.QRCodeReader().decode(com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(com.google.zxing.RGBLuminanceSource(b.width, b.height, px))), mapOf(com.google.zxing.DecodeHintType.TRY_HARDER to true))
        org.junit.Assert.assertEquals("https://t.me/jasur", r.text)
    }
    /** Bezak bosilsa eslab qolinadi; ulashilgan rasmda kod o'qiladi va pastki panel yo'q. */
    @Test fun qrShare() {
        MessaApp.instance.getSharedPreferences("qr", 0).edit().clear().commit()
        val f = java.io.File(MessaApp.instance.cacheDir, "cam/messa_qr.png").apply { delete() }
        shot("qr_share_screen", route = Route.MyQr, pre = { Fake.qr() }) {
            settle(1000); rule.onNode(androidx.compose.ui.test.hasContentDescription("🐥")).performClick(); settle(1500)
            org.junit.Assert.assertEquals("t:🐥", MessaApp.instance.getSharedPreferences("qr", 0).getString("style", ""))
            // Test muhiti faqat rasm so'ralganda chizadi: ulashishdan oldin kadr chizilgan bo'lsin
            rule.onAllNodes(isRoot())[0].captureToImage()
            tap(str(R.string.share)); settle(2500)
        }
        org.junit.Assert.assertTrue("rasm saqlanmadi: ${org.robolectric.shadows.ShadowLog.getLogsForTag("Qr").map { android.util.Log.getStackTraceString(it.throwable).take(900) }}", f.exists())
        val b = android.graphics.BitmapFactory.decodeFile(f.path); save(b, "qr_shared"); scan(b)
        org.junit.Assert.assertTrue("panel ham tushgan: ${b.width}x${b.height}", b.height < 1300)
    }
    @Test fun qrPlain() = qr("qr_plain", "")
    @Test fun qrPlainDark() = qr("qr_plain_dark", "", true)
    @Test fun qrTheme() = qr("qr_theme", "t:🐥")
    @Test fun qrThemeDark() = qr("qr_theme_dark", "t:💜", true)
    @Test fun qrGift() = qr("qr_gift", "g:9")
    @Test fun qrEmoji() = qr("qr_emoji", "e:302")
    /** Haqiqiy oyna: bosish, ikki marta bosish, ozgina va ko'p surish. */
    @Test fun vpScreen() {
        rule.mainClock.autoAdvance = false
        Fake.install()
        val f = TdApi.File(910, 1, 1, TdApi.LocalFile("/yoq.mp4", true, false, false, true, 0, 1, 1), TdApi.RemoteFile("v", "v", false, true, 1))
        val m = Fake.msg(2, 77, 2, TdApi.MessageVideo().apply { video = TdApi.Video(120, 1280, 720, "", "video/mp4", false, true, null, null, f); caption = TdApi.FormattedText("Izoh", emptyArray()) }, 60)
        MessaApp.instance.td.stub = { q -> when (q) { is TdApi.GetMessage -> m; is TdApi.SearchChatMessages -> TdApi.FoundChatMessages(1, arrayOf(m), 0); is TdApi.GetFile -> f; else -> null } }
        val nav = NavModel().apply { go(Route.Media(2, 77)) }
        rule.setContent { MessaTheme(Settings(loaded = true, dynamicColor = false)) { CompositionLocalProvider(LocalNav provides nav) { MessaNav(nav) } } }
        settle()
        rule.onNode(hasText("Izoh")).assertExists(); save(rule.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap(), "vp_screen")
        fun box() = rule.onAllNodes(isRoot())[0]
        fun pull(k: Float) { box().performTouchInput { down(androidx.compose.ui.geometry.Offset(width * .5f, height * .25f)) }; repeat(10) { box().performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, height * k / 10), 40) }; rule.mainClock.advanceTimeByFrame() }; box().performTouchInput { advanceEventTime(300); up() }; settle(900) }
        // Sarlavha faqat tepaga, izoh faqat pastga siljiydi, yon tomonga qimirlamaydi
        fun at(s: String) = rule.onAllNodes(hasText(s)).fetchSemanticsNodes().firstOrNull()?.positionInRoot
        val name = "Dilnoza Karimova"; val h0 = at(name)!!; val c0 = at("Izoh")!!
        box().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * .5f, height * .25f)) }
        val hs = mutableListOf<androidx.compose.ui.geometry.Offset>(); val cs = mutableListOf<androidx.compose.ui.geometry.Offset>()
        repeat(60) { rule.mainClock.advanceTimeByFrame(); at(name)?.let { hs += it }; at("Izoh")?.let { cs += it } }
        org.junit.Assert.assertTrue("sarlavha: $hs", hs.all { it.x == h0.x && it.y <= h0.y } && hs.any { it.y < h0.y - 10 })
        org.junit.Assert.assertTrue("izoh: $cs", cs.all { it.x == c0.x && it.y >= c0.y } && cs.any { it.y > c0.y + 10 })
        settle(900)
        rule.onNode(hasText("Izoh")).assertDoesNotExist()
        box().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * .5f, height * .25f)) }; settle(900)
        rule.onNode(hasText("Izoh")).assertExists()
        pull(.08f); org.junit.Assert.assertEquals("ozgina surish yopmaydi", 2, nav.stack.size)
        pull(.4f); org.junit.Assert.assertEquals("surib yopilmadi", 1, nav.stack.size)
    }
    /** Chat qatori: surib ushlab turilganda joyida qoladi, to'xtab qo'yib yuborilganda otilib ketmaydi. */
    @Test fun swipeHold() {
        rule.mainClock.autoAdvance = false
        Fake.install()
        var ran = 0
        val act = { listOf(uz.messa.app.ui.chats.SwipeAction("A", R.drawable.ic_delete, androidx.compose.ui.graphics.Color.Red, androidx.compose.ui.graphics.Color.White) { ran++ }, uz.messa.app.ui.chats.SwipeAction("B", R.drawable.ic_archive, androidx.compose.ui.graphics.Color.Blue, androidx.compose.ui.graphics.Color.White) { ran += 10 }) }
        rule.setContent { MessaTheme(Settings(loaded = true, dynamicColor = false)) { uz.messa.app.ui.chats.SwipeActions(1, true, act(), act()) { androidx.compose.material3.Text("QATOR", androidx.compose.ui.Modifier.fillMaxWidth().height(72.dp).testTag("row")) } } }
        settle(300)
        val row = rule.onNodeWithTag("row", useUnmergedTree = true); val box = rule.onAllNodes(isRoot())[0]
        fun x() = row.fetchSemanticsNode().positionInRoot.x
        fun frames(n: Int) = List(n) { rule.mainClock.advanceTimeByFrame(); x() }
        val right = rule.activity.window.decorView.width - 20f
        fun swipe(dx: Float) { box.performTouchInput { down(androidx.compose.ui.geometry.Offset(if (dx > 0) 20f else right, 60f)) }; repeat(6) { box.performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(dx / 6, 0f), 16) }; frames(1) } }
        for (dir in listOf(1f, -1f)) {
            // Tez, lekin qisqa surib, to'xtab turish: qator qimirlamaydi, qo'yib yuborilganda joyiga qaytadi
            swipe(60f * dir); val held = x()
            org.junit.Assert.assertTrue("surilmadi: $held", held * dir > 20)
            org.junit.Assert.assertTrue(frames(40).all { it == held })
            box.performTouchInput { advanceEventTime(400); up() }
            val path = frames(60)
            org.junit.Assert.assertTrue("otilib ketdi: $path", path.all { it * dir <= held * dir + 1 }); org.junit.Assert.assertEquals(0f, path.last(), .5f)
            // Animatsiya paytida qayta ushlansa ham joyida turadi
            swipe(300f * dir); box.performTouchInput { up() }; frames(3); swipe(-40f * dir); val again = x()
            org.junit.Assert.assertTrue("animatsiya talashdi", frames(30).all { it == again })
            box.performTouchInput { advanceEventTime(400); up() }; frames(80)
            box.performTouchInput { click(androidx.compose.ui.geometry.Offset(if (dir > 0) right - 40 else 60f, 60f)) }; frames(80)
            org.junit.Assert.assertEquals(0f, x(), .5f)
        }
        org.junit.Assert.assertEquals(0, ran)
    }
    /** Boshqa chat surilsa, oldin ochilgani joyiga qaytadi, yangisi ochiq qoladi. */
    @Test fun folderOneOpen() {
        rule.mainClock.autoAdvance = false
        Fake.install()
        rule.setContent { MessaTheme(Settings(loaded = true, dynamicColor = false)) { val nav = androidx.compose.runtime.remember { NavModel() }; CompositionLocalProvider(LocalNav provides nav) { MessaNav(nav) } } }
        settle()
        val box = rule.onAllNodes(isRoot())[0]
        fun node(s: String) = rule.onAllNodes(hasText(s, true)).fetchSemanticsNodes().first()
        fun x(s: String) = node(s).positionInRoot.x
        fun swipe(s: String, dir: Int) { val y = node(s).boundsInRoot.center.y; box.performTouchInput { down(androidx.compose.ui.geometry.Offset(if (dir < 0) width - 20f else 20f, y)) }; repeat(20) { box.performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(dir * 12f, 0f), 30) }; rule.mainClock.advanceTimeByFrame() }; box.performTouchInput { advanceEventTime(200); up() }; settle(1200) }
        val a = "Bobur Toshmatov"; val b = "Madina Yusupova"; val x0 = x(a)
        swipe(a, -1); save(box.captureToImage().asAndroidBitmap(), "one_open"); org.junit.Assert.assertTrue("ochilmadi x0=$x0 x=${x(a)} hammasi=${rule.onAllNodes(hasText(a, true)).fetchSemanticsNodes().map { it.boundsInRoot }} eni=${box.fetchSemanticsNode().size}", x(a) < x0 - 50)
        swipe(b, 1); org.junit.Assert.assertEquals("oldingisi yopilmadi", x0, x(a), .5f); org.junit.Assert.assertTrue("yangisi ochilmadi", x(b) > x0 + 50)
        swipe(a, -1); org.junit.Assert.assertEquals(x0, x(b), .5f); org.junit.Assert.assertTrue(x(a) < x0 - 50)
    }
    /** Chatlar oynasi: [start] ulushdan boshlab surish, har qadamdan keyin papka almashmaganini tekshirish. */
    private fun folderStays(start: Float, dir: Int, hold: Long) {
        rule.mainClock.autoAdvance = false
        Fake.install()
        rule.setContent { MessaTheme(Settings(loaded = true, dynamicColor = false)) { CompositionLocalProvider(LocalNav provides NavModel()) { MessaNav(androidx.compose.runtime.remember { NavModel() }) } } }
        settle()
        val box = rule.onAllNodes(isRoot())[0]
        // Sahifa siljisa, u bilan birga suriladigan qo'shni (surilmagan) qatordan ko'rinadi
        fun other() = rule.onAllNodes(hasText("Madina Yusupova", true)).fetchSemanticsNodes().firstOrNull()?.positionInRoot?.x
        val y = rule.onAllNodes(hasText("Bobur Toshmatov", true)).fetchSemanticsNodes().first().boundsInRoot.center.y
        val x0 = other()!!; val seen = mutableListOf<Float?>()
        fun step(dx: Float, dy: Float) { box.performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(dx, dy), 16) }; rule.mainClock.advanceTimeByFrame(); seen += other() }
        box.performTouchInput { down(androidx.compose.ui.geometry.Offset(width * start, y)) }
        if (hold > 0) settle(hold)
        repeat(8) { step(dir * 14f, 0f) }
        // Ushlab turish: barmoq faqat tik titraydi, keyin yana yonga ketadi
        repeat(12) { step(0f, if (it % 2 == 0) 3f else -3f) }
        repeat(20) { step(dir * 14f, 0f) }
        box.performTouchInput { up() }; repeat(60) { rule.mainClock.advanceTimeByFrame(); seen += other() }
        org.junit.Assert.assertTrue("papka siljidi: $x0 -> ${seen.distinct()}", seen.all { it == x0 })
    }
    @Test fun folderHoldLeft() = folderStays(.94f, -1, 0)
    @Test fun folderHoldRight() = folderStays(.05f, 1, 0)
    /** Chekkadan tashqarida surilsa, qator joyida qoladi va jild almashadi. */
    @Test fun folderFromMiddle() {
        val e = runCatching { folderStays(.88f, -1, 0) }.exceptionOrNull()
        org.junit.Assert.assertTrue("jild almashmadi", e is AssertionError && "papka siljidi" in e.message.orEmpty())
    }
    @Test fun folderSelect() = folderStays(.5f, -1, 900)
    @Test fun lookColor() = shot("look_color", route = Route.MyProfile, pre = { Fake.status(false) })
    @Test fun lookNft() = shot("look_nft", true, route = Route.MyProfile, pre = { Fake.status(true) })
    @Test fun lookExpired() = shot("look_expired", route = Route.MyProfile, pre = { Fake.status(true, true) })
    @Test fun lookSettings() = shot("look_settings", tab = str(R.string.settings), pre = { Fake.status(true) })
    @Test fun lookChannel() = shot("look_channel", true, route = Route.Profile(Fake.CHANNEL), pre = { Fake.status(false) })
    @Test fun lookPick() = shot("look_pick", route = Route.ProfileColor, pre = { Fake.status(false) }) { rule.onNode(hasText(str(R.string.name_color))).performClick(); settle() }
    /** Baland oyna barmoq bilan birga silliq tushishi kerak: status bar joyi surilishga qarab o'zgarsa, oyna qaltiraydi. */
    @Test fun giftDrag() {
        rule.mainClock.autoAdvance = false
        Fake.install(); Fake.gifts()
        rule.setContent { MessaTheme(Settings(loaded = true, dynamicColor = false)) { Surface { CompositionLocalProvider(LocalNav provides NavModel()) { val g = androidx.compose.runtime.remember { got(1) }; uz.messa.app.ui.bot.GiftSheet(g, TdApi.MessageSenderUser(1), emptyList()) {} } } } }
        settle(2500)
        val bars = androidx.core.view.WindowInsetsCompat.Builder().setInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars(), androidx.core.graphics.Insets.of(0, 120, 0, 0)).build()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()!!.window!!.decorView
        listOf(rule.activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0), dialog).forEach { androidx.core.view.ViewCompat.dispatchApplyWindowInsets(it, bars) }
        settle()
        val name = { rule.onAllNodes(hasText("Yulduzli gul", true))[0] }
        val y = ArrayList<Float>()
        fun top() { y += name().fetchSemanticsNode().positionOnScreen.y }
        top()
        name().performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(0f, viewConfiguration.touchSlop + 1)) }
        repeat(30) { name().performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, 8f)) }; repeat(2) { rule.mainClock.advanceTimeByFrame(); top() } }
        org.junit.Assert.assertTrue("status bar ustiga chiqib ketdi: $y", y.first() >= 660)
        org.junit.Assert.assertTrue("orqaga sakradi: $y", y.zipWithNext().all { (a, b) -> b >= a - 1 })
        org.junit.Assert.assertTrue("barmoqdan ortda qoldi: $y", y.last() - y.first() > 200)
    }
    /** Gorizontal qatorlarning o'ng cheti tizim "orqaga" harakatidan olingan bo'lishi kerak. */
    @Test fun edgeRows() = shot("edge_rows", route = Route.Profile(2)) {
        fun views(v: android.view.View): List<android.view.View> = listOf(v) + ((v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).flatMap { views(g.getChildAt(it)) } } ?: emptyList())
        val root = rule.activity.window.decorView
        val r = views(root).flatMap { it.systemGestureExclusionRects }
        org.junit.Assert.assertTrue("o'ng chet band emas: $r, eni ${root.width}", r.any { it.right >= root.width - 8 && it.left > root.width / 2 && it.height() > 40 })
    }
    @Test fun giftRegular() = sheetFor("gift_regular") { val g = androidx.compose.runtime.remember { got(0) }; uz.messa.app.ui.bot.GiftSheet(g, TdApi.MessageSenderUser(1), emptyList()) {} }
    @Test fun giftNft() = sheetFor("gift_nft") { val g = androidx.compose.runtime.remember { got(1) }; uz.messa.app.ui.bot.GiftSheet(g, TdApi.MessageSenderUser(1), emptyList()) {} }
    /** Yangilash: variantlar aylanadi, tasdiqdan keyin NFT oynasi ochiladi. */
    @Test fun giftUpgrade() = sheetFor("gift_upgrade", true, { click(str(R.string.upgrade_gift)); rule.onNode(hasText(str(R.string.gift_make_unique))).assertExists() }) { val g = androidx.compose.runtime.remember { got(0) }; uz.messa.app.ui.bot.GiftSheet(g, TdApi.MessageSenderUser(1), emptyList()) {} }
    @Test fun giftUpgraded() = sheetFor("gift_upgraded", true, {
        click(str(R.string.upgrade_gift)); click(uz.messa.app.i18n.t(R.string.gift_upgrade_for, 250L)); settle(3500)
        rule.onNode(hasText("Yulduzli gul")).assertExists(); org.junit.Assert.assertEquals(250L, (Fake.sent.single() as TdApi.UpgradeGift).starCount)
    }) { val g = androidx.compose.runtime.remember { got(0) }; uz.messa.app.ui.bot.GiftSheet(g, TdApi.MessageSenderUser(1), emptyList()) {} }
    @Test fun giftShop() = sheetFor("gift_shop") { uz.messa.app.ui.bot.GiftShopSheet(TdApi.MessageSenderUser(2)) {} }
    @Test fun giftSend() = sheetFor("gift_send", act = {
        rule.onAllNodes(hasText("⭐ 25"))[1].performClick(); settle()
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("Omad!"); settle(); click(uz.messa.app.i18n.t(R.string.gift_pay_upgrade, 250L))
    }) { uz.messa.app.ui.bot.GiftShopSheet(TdApi.MessageSenderUser(2)) {} }
    @Test fun giftSendDone() = sheetFor("gift_send_done", act = {
        rule.onAllNodes(hasText("⭐ 25"))[1].performClick(); settle(); rule.onAllNodes(hasSetTextAction())[0].performTextInput("Omad!"); click(uz.messa.app.i18n.t(R.string.gift_send_price, "⭐ 25"))
        val g = Fake.sent.single() as TdApi.SendGift
        org.junit.Assert.assertEquals("Omad!", g.text.text); org.junit.Assert.assertFalse(g.isPrivate); org.junit.Assert.assertFalse(g.payForUpgrade); org.junit.Assert.assertEquals(2L, (g.ownerId as TdApi.MessageSenderUser).userId)
    }) { uz.messa.app.ui.bot.GiftShopSheet(TdApi.MessageSenderUser(2)) {} }
    @Test fun giftPremiumSend() = sheetFor("gift_premium_send", act = { rule.onAllNodes(hasText("⭐ 1000"))[0].performClick(); settle(); click(uz.messa.app.i18n.t(R.string.gift_send_price, "⭐ 1000")); org.junit.Assert.assertEquals(3, (Fake.sent.single() as TdApi.GiftPremiumWithStars).monthCount) }) { uz.messa.app.ui.bot.GiftShopSheet(TdApi.MessageSenderUser(2)) {} }
    @Test fun giftChat() = shot("gift_chat", route = Route.Chat(2)) { Fake.gifts(); Fake.giftMessages(2); settle() }
    private fun premium(name: String, dark: Boolean, n: Int) { MessaApp.instance.td.stub = null; shotWith(name, dark, Route.Premium, { Fake.gifts() }) { repeat(n) { swipe() } } }
    private fun shotWith(name: String, dark: Boolean, route: Route, before: () -> Unit, act: () -> Unit) {
        rule.mainClock.autoAdvance = false; Fake.install(); before()
        val nav = NavModel().apply { go(route) }
        val s = Settings(loaded = true, themeMode = if (dark) ThemeMode.Dark else ThemeMode.Light, dynamicColor = false, seed = 0xFF0061A4.toInt())
        rule.setContent { MessaTheme(s) { Surface { CompositionLocalProvider(LocalNav provides nav) { MessaNav(nav) } } } }
        settle(); act(); settle(500)
        save(rule.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap(), name)
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView?.let { v -> val d = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); android.graphics.Canvas(d).let { c -> c.drawColor(android.graphics.Color.GRAY); v.draw(c) }; save(d, name + "_sheet") }
    }
    @Test fun premiumTop() = premium("premium_top", false, 0)
    @Test fun premiumEnd() = premium("premium_end", true, 2)
    private val rich = Route.RichEditor(2, 0)
    private val sample = "# Yig'ilish\n\nErtaga **soat 10** da, *kech qolmang*. ||Sovg'a bor||\n\n- [x] Zal\n- [ ] Choy\n\n> Savollar bo'lsa yozing\n\n| Nomi | Soni |\n|---|---:|\n| Stul | 12 |\n"
    @Test fun richEmpty() = shot("rich_empty", route = rich)
    @Test fun richWrite() = shot("rich_write", route = rich) { rule.onAllNodes(hasSetTextAction())[0].performTextInput(sample); settle() }
    @Test fun richPreview() = shot("rich_preview", true, route = rich) { rule.onAllNodes(hasSetTextAction())[0].performTextInput(sample); settle(); click(str(R.string.appearance)) }
    @Test fun richBlocks() = shot("rich_blocks", route = rich) { desc(R.string.rich_add_block) }
    @Test fun richTable() = shot("rich_table", route = rich) { desc(R.string.rich_add_block); click(str(R.string.table)) }
    /** Premium talab qilinsa oddiy xabarga o'tish taklif etiladi va formatlash saqlanadi. */
    @Test fun richPlain() = shotWith("rich_plain", false, rich, {
        Fake.gifts(); val old = MessaApp.instance.td.stub!!
        MessaApp.instance.td.stub = { f -> if (f is TdApi.SendMessage && f.inputMessageContent is TdApi.InputMessageRichMessage) TdApi.Error(400, "PREMIUM_ACCOUNT_REQUIRED") else old(f) }
    }) {
        rule.onAllNodes(hasSetTextAction())[0].performTextInput(sample); settle(); desc(R.string.send)
        rule.onNode(hasText(str(R.string.telegram_premium_is_required_to_send_ric))).assertExists(); click(str(R.string.rich_send_plain))
        val t = ((Fake.sent.single() as TdApi.SendMessage).inputMessageContent as TdApi.InputMessageText).text
        org.junit.Assert.assertTrue(t.text.startsWith("Yig'ilish\n\nErtaga soat 10 da, kech qolmang.")); org.junit.Assert.assertTrue(t.entities.any { it.type is TdApi.TextEntityTypeSpoiler }); org.junit.Assert.assertTrue("☑ Zal" in t.text)
    }
}
