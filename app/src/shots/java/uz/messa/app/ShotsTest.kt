package uz.messa.app

import android.graphics.Bitmap
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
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
    @Test fun settingsQr() = shot("settings_qr", tab = str(R.string.settings)) { desc(R.string.qr_code) }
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
    @Test fun chat() = shot("chat", route = Route.Chat(2)) { Fake.history(2) }
    @Test fun chatDark() = shot("chat_dark", true, route = Route.Chat(2)) { Fake.history(2) }
    @Test fun group() = shot("group", route = Route.Chat(Fake.GROUP)) { Fake.history(Fake.GROUP) }
    @Test fun compact() = shot("compact", route = Route.Chat(Fake.GROUP), compact = true) { Fake.history(Fake.GROUP) }
    @Test fun profile() = shot("profile", route = Route.Profile(2))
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
