package uz.messa.app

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
        repeat((ms / 100).toInt()) { rule.mainClock.advanceTimeBy(100); Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100)); Thread.sleep(25) }
    }

    private fun shot(name: String, dark: Boolean = false, tab: String? = null, route: Route? = null, compact: Boolean = false, look: Boolean = false, full: Boolean = false, act: () -> Unit = {}) {
        rule.mainClock.autoAdvance = false
        Fake.install()
        if (look) Fake.profileColor()
        if (full) Fake.fullProfile()
        val nav = NavModel()
        route?.let { nav.go(it) }
        val s = Settings(loaded = true, themeMode = if (dark) ThemeMode.Dark else ThemeMode.Light, dynamicColor = false, seed = 0xFF0061A4.toInt(), compactChat = compact)
        rule.setContent { MessaTheme(s) { Surface { CompositionLocalProvider(LocalNav provides nav) { MessaNav(nav) } } } }
        settle()
        if (tab != null) { rule.onAllNodes(hasText(tab))[0].performClick(); settle() }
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
    private fun player(name: String, dark: Boolean, playing: Boolean, art: Boolean = false) {
        rule.mainClock.autoAdvance = false
        Fake.install(); Fake.fullProfile()
        val q = Fake.tracks()
        if (art) {
            val b = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(b).drawPaint(android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 300f, 300f, 0xFFE0563B.toInt(), 0xFF5B1A3A.toInt(), android.graphics.Shader.TileMode.CLAMP) })
            @Suppress("UNCHECKED_CAST")
            (uz.messa.app.ui.media.Artwork::class.java.getDeclaredField("cache").apply { isAccessible = true }.get(null) as android.util.LruCache<Int, Any>).put(q[1].fileId, b.asImageBitmap() to ByteArray(0))
        }
        val st = uz.messa.app.ui.media.AudioState(q[1].key, playing, .4f, 85, title = q[1].title, artist = q[1].artist, track = q[1], index = 1, count = q.size, durationSec = q[1].duration, shuffle = true)
        val s = Settings(loaded = true, themeMode = if (dark) ThemeMode.Dark else ThemeMode.Light, dynamicColor = false, seed = 0xFF0061A4.toInt())
        rule.setContent { MessaTheme(s) { Surface { CompositionLocalProvider(LocalNav provides NavModel()) { uz.messa.app.ui.media.PlayerContent(st, q, MessaApp.instance.audio) {} } } } }
        settle()
        save(rule.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap(), name)
    }
    @Test fun player() = player("player", false, true)
    @Test fun playerDark() = player("player_dark", true, false)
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
    @Test fun passcode() = shot("passcode", route = Route.Passcode)
    @Test fun twoStep() = shot("twostep", route = Route.TwoStep)
    @Test fun autoDl() = shot("autodl", route = Route.AutoDownload)
    @Test fun wallpapers() = shot("wallpapers", route = Route.Wallpapers(2))
    @Test fun stars() = shot("stars", route = Route.Stars)
    @Test fun saved() = shot("saved", route = Route.Saved)
    @Test fun stickers() = shot("stickers", route = Route.MyStickers)
    @Test fun business() = shot("business", route = Route.Business)
}
