package uz.messa.app

import androidx.compose.ui.geometry.Offset
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.messa.app.ui.profile.Crop
import uz.messa.app.ui.settings.PrivacyState

class PeopleTest {
    private val names = listOf("Hamma", "Kontaktlar", "Hech kim")

    @Test fun rulesRoundTrip() {
        val s = PrivacyState(1, setOf(5, -100), setOf(7, -200), true, listOf(TdApi.UserPrivacySettingRuleAllowBots()))
        val back = PrivacyState.of(s.rules())
        assertEquals(s.copy(other = emptyList()), back.copy(other = emptyList()))
        assertEquals(1, back.other.size)
        for (b in 0..2) assertEquals(b, PrivacyState.of(PrivacyState(b).rules()).base)
    }

    /** Birinchi mos qoida ishlaydi: aniq odam guruhdan, taqiqlangan guruh ruxsatdan oldin turadi. */
    @Test fun peopleBeforeGroups() {
        val r = PrivacyState(0, setOf(5, -100), setOf(7, -200)).rules().rules.map { it.javaClass.simpleName.removePrefix("UserPrivacySettingRule") }
        assertEquals(listOf("AllowUsers", "RestrictUsers", "RestrictChatMembers", "AllowChatMembers", "AllowAll"), r)
    }

    @Test fun onePlaceOnly() {
        val s = PrivacyState(1, allow = setOf(5, 6)).denying(listOf(6L, 8L))
        assertEquals(setOf(5L), s.allow); assertEquals(setOf(6L, 8L), s.deny)
        assertEquals(setOf(6L), s.allowing(listOf(6L)).allow); assertEquals(setOf(8L), s.allowing(listOf(6L)).deny)
    }

    @Test fun labels() {
        assertEquals("Kontaktlar (+2, −1)", PrivacyState(1, setOf(1, 2), setOf(3)).label(names))
        assertEquals("Hamma (−1)", PrivacyState(0, setOf(1, 2), setOf(3)).label(names))
        assertEquals("Hech kim", PrivacyState(2, deny = setOf(3)).label(names))
    }

    @Test fun cropStaysFilled() {
        var c = Crop(1000, 500)
        c = c.moved(Offset(9f, 9f), 1f, Offset.Zero)
        assertEquals(.5f, c.pan.x, .001f); assertEquals(0f, c.pan.y, .001f)
        // Burilganda uzun tomon vertikal bo'ladi
        c = c.turned()
        assertEquals(0f, c.pan.x, .001f); assertEquals(.5f, c.pan.y, .001f)
        assertEquals(1f, c.moved(Offset.Zero, .1f, Offset.Zero).zoom, 0f)
        assertEquals(Crop.MAX, c.moved(Offset.Zero, 99f, Offset.Zero).zoom, 0f)
    }

    @Test fun zoomKeepsPoint() {
        val at = Offset(.2f, -.1f); val a = Crop(800, 800, 2f); val b = a.moved(Offset.Zero, 1.5f, at)
        // Barmoq ostidagi rasm nuqtasi: (at - pan) / zoom o'zgarmaydi
        assertEquals((at.x - a.pan.x) / a.zoom, (at.x - b.pan.x) / b.zoom, .001f); assertEquals((at.y - a.pan.y) / a.zoom, (at.y - b.pan.y) / b.zoom, .001f)
    }

    @Test fun outputSize() {
        assertEquals(1280, Crop(4000, 3000).side()); assertEquals(640, Crop(300, 300).side()); assertTrue(Crop(2000, 2000, 2f).side() == 1000)
    }
}
