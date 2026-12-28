package uz.messa.app

import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.messa.app.ui.media.VideoMemory

class VideoTest {
    @Test fun remembersOnlyTheMiddle() {
        assertTrue(VideoMemory.keep(40_000, 90_000))
        assertFalse("boshi", VideoMemory.keep(3_000, 90_000)); assertFalse("oxiri", VideoMemory.keep(88_000, 90_000)); assertFalse("qisqa", VideoMemory.keep(10_000, 20_000))
        VideoMemory.save("a", 40_000, 90_000); assertEquals(40_000L, VideoMemory["a"])
        // Oxirigacha ko'rilgan video keyingi safar boshidan boshlanadi
        VideoMemory.save("a", 89_000, 90_000); assertEquals(0L, VideoMemory["a"])
    }
}
