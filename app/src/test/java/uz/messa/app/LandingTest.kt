package uz.messa.app

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.navigationevent.NavigationEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.messa.app.ui.Landing
import uz.messa.app.ui.Route

class LandingTest {
    private val page = Size(1000f, 2000f)
    private val row = Rect(30f, 700f, 970f, 850f)
    private fun at(t: Float, kind: Landing.Kind, held: Float = 0f, spot: Rect? = row, edge: Int = NavigationEvent.EDGE_LEFT) = Landing.frame(t, held, page, spot, 30f, Landing.Mode("a", kind, edge), 2f)
    private fun same(a: Rect, b: Rect) { assertEquals(a.left, b.left, .1f); assertEquals(a.top, b.top, .1f); assertEquals(a.right, b.right, .1f); assertEquals(a.bottom, b.bottom, .1f) }

    @Test fun fullToElement() {
        for (k in Landing.Kind.entries) {
            at(0f, k).let { same(Rect(0f, 0f, 1000f, 2000f), it.rect); assertEquals(0f, it.corner, .01f); assertEquals(0f, it.down, .001f) }
            at(1f, k).let { same(row, it.rect); assertEquals(30f, it.corner, .01f); assertEquals(1f, it.down, .001f); assertEquals(1f, it.alpha, 0f) }
        }
    }

    /** Barmoq ekranda turganda sahifa elementga aylanmaydi, faqat kichrayib surilgan tomonga og'adi. */
    @Test fun fingerOnlyPeeks() {
        for (p in listOf(.1f, .5f, .9f)) assertEquals(0f, at(p, Landing.Kind.Back, held = p).down, .001f)
        assertTrue(at(.5f, Landing.Kind.Back, .5f).rect.center.x > 500f); assertTrue(at(.5f, Landing.Kind.Back, .5f, edge = NavigationEvent.EDGE_RIGHT).rect.center.x < 500f)
        assertEquals("pastga tortilsa barmoq ostida", 800f, at(.4f, Landing.Kind.Back, .4f, edge = NavigationEvent.EDGE_NONE).rect.top, .1f)
    }

    /** Qo'yib yuborilgan paytda sakramaydi. */
    @Test fun noJumpOnRelease() { val a = at(.3f, Landing.Kind.Back, .3f).rect; val b = at(.301f, Landing.Kind.Back, .3f).rect; assertEquals(a.top, b.top, 3f); assertEquals(a.height, b.height, 6f) }

    @Test fun noElementFadesInPlace() { at(1f, Landing.Kind.Close, spot = null).let { assertEquals(0f, it.alpha, .001f); assertEquals(500f, it.rect.center.x, .1f); assertEquals(1000f, it.rect.center.y, .1f) } }

    @Test fun whichPages() {
        assertEquals(listOf("chat5"), Landing.keys(Route.Chat(5))); assertEquals(listOf("post5_9", "chat5"), Landing.keys(Route.Chat(5, messageId = 9)))
        assertEquals(listOf("topic5_2"), Landing.keys(Route.Chat(5, topicId = 2))); assertEquals(listOf("player"), Landing.keys(Route.Player)); assertTrue(Landing.keys(Route.Privacy).isEmpty() && Landing.keys(null).isEmpty())
    }
}
