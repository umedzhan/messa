package uz.messa.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.messa.app.ui.attach.MapState
import uz.messa.app.ui.attach.Mercator
import uz.messa.app.ui.common.daysIn

class PlacesTest {
    @Test fun mercatorRoundTrip() = listOf(41.3111 to 69.2797, -33.86 to 151.2, 0.0 to 0.0, 64.1 to -21.9).forEach { (la, lo) ->
        assertEquals(la, Mercator.lat(Mercator.y(la)), 1e-7); assertEquals(lo, Mercator.lon(Mercator.x(lo)), 1e-9)
    }

    @Test fun draggingMovesCenterTheOtherWay() {
        val m = MapState(41.3111, 69.2797, 16f)
        m.drag(100f, 100f, 1f) // o'ngga va pastga tortildi: markaz g'arb va shimolga ketadi
        assertTrue(m.moved); assertTrue(m.lon < 69.2797); assertTrue(m.lat > 41.3111)
        // 16-masshtabda 100dp, Toshkent kengligida taxminan 180 m
        val metres = (69.2797 - m.lon) * 111_320 * Math.cos(Math.toRadians(41.3111)); assertEquals(179.0, metres, 3.0)
        m.drag(0f, 0f, 100f); assertEquals(19f, m.zoom)
    }

    @Test fun days() {
        assertEquals(29, daysIn(2, 2024)); assertEquals(28, daysIn(2, 2023)); assertEquals(28, daysIn(2, 1900)); assertEquals(29, daysIn(2, 2000)); assertEquals(29, daysIn(2, 0))
        assertEquals(30, daysIn(4, 2020)); assertEquals(31, daysIn(12, 2020))
    }
}
