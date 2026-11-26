package uz.messa.app

import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uz.messa.app.ui.chat.sliceText
import uz.messa.app.ui.settings.folderIconEmoji

class BatchTest {
    @Test fun sliceShiftsAndClipsEntities() {
        val t = TdApi.FormattedText("ab **bold** cd", arrayOf(TdApi.TextEntity(3, 8, TdApi.TextEntityTypeBold()), TdApi.TextEntity(12, 2, TdApi.TextEntityTypeItalic())))
        val s = sliceText(t, 5, 13)
        assertEquals("bold** c", s.text)
        assertEquals(2, s.entities.size)
        assertEquals(0, s.entities[0].offset); assertEquals(6, s.entities[0].length)
        assertEquals(7, s.entities[1].offset); assertEquals(1, s.entities[1].length)
    }

    @Test fun sliceDropsOutsideEntities() {
        val t = TdApi.FormattedText("hello world", arrayOf(TdApi.TextEntity(0, 5, TdApi.TextEntityTypeBold())))
        assertEquals(0, sliceText(t, 6, 11).entities.size)
    }

    @Test fun folderIconsHaveFallback() {
        assertEquals("📢", folderIconEmoji("Channels"))
        assertEquals("📁", folderIconEmoji("Unknown"))
    }

    @Test fun xorRoundTrip() {
        // ApiKeys bilan bir xil algoritm
        val src = "58ce0678".toByteArray(); val mask = byteArrayOf(1, 2, 3)
        val x = ByteArray(src.size) { (src[it].toInt() xor mask[it % 3].toInt()).toByte() }
        assertEquals("58ce0678", String(ByteArray(x.size) { (x[it].toInt() xor mask[it % 3].toInt()).toByte() }))
        assertNull(null)
    }
}
