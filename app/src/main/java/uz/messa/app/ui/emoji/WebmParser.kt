package uz.messa.app.ui.emoji

import java.io.IOException

class WebmFrame(val timeUs: Long, val color: ByteArray, val alpha: ByteArray?)
class WebmClip(val width: Int, val height: Int, val frames: List<WebmFrame>)

/**
 * Telegram video-stiker/emoji uchun yetarli WebM (EBML) o'qigich.
 * Alfa-kanal alohida VP9 oqimi sifatida BlockAdditional (id=1) ichida keladi, MediaExtractor uni bermaydi.
 */
object WebmParser {
    private const val SEGMENT = 0x18538067L; private const val INFO = 0x1549A966L; private const val SCALE = 0x2AD7B1L
    private const val TRACKS = 0x1654AE6BL; private const val TRACK = 0xAEL; private const val VIDEO = 0xE0L; private const val W = 0xB0L; private const val H = 0xBAL
    private const val CLUSTER = 0x1F43B675L; private const val TIME = 0xE7L; private const val SIMPLE = 0xA3L
    private const val GROUP = 0xA0L; private const val BLOCK = 0xA1L; private const val ADDS = 0x75A1L; private const val MORE = 0xA6L; private const val ADD_ID = 0xEEL; private const val ADD = 0xA5L

    fun parse(d: ByteArray): WebmClip {
        var scale = 1_000_000L; var w = 0; var h = 0; var cluster = 0L
        val out = ArrayList<WebmFrame>()

        fun uint(p: Int, n: Int): Long { var v = 0L; for (i in p until p + n) v = v shl 8 or (d[i].toLong() and 0xFF); return v }
        fun each(from: Int, to: Int, f: (id: Long, start: Int, end: Int) -> Unit) {
            var p = from
            while (p < to) {
                val lead = d[p].toInt() and 0xFF
                if (lead == 0) return
                val idLen = Integer.numberOfLeadingZeros(lead) - 24 + 1
                if (idLen > 4 || p + idLen >= to) return
                val id = uint(p, idLen); p += idLen
                val s0 = d[p].toInt() and 0xFF
                if (s0 == 0) return
                val sLen = Integer.numberOfLeadingZeros(s0) - 24 + 1
                if (p + sLen > to) return
                var size = (s0 and (0xFF shr sLen)).toLong()
                var unknown = size == (0xFF shr sLen).toLong()
                for (i in 1 until sLen) { val b = d[p + i].toLong() and 0xFF; size = size shl 8 or b; if (b != 0xFFL) unknown = false }
                p += sLen
                val end = if (unknown || size > to - p) to else p + size.toInt()
                f(id, p, end)
                p = end
            }
        }
        fun block(s: Int, e: Int, alpha: ByteArray?) {
            val t0 = d[s].toInt() and 0xFF
            val tl = Integer.numberOfLeadingZeros(t0) - 24 + 1
            if (s + tl + 3 >= e) return
            val rel = uint(s + tl, 2).toInt().toShort().toInt()
            out += WebmFrame((cluster + rel) * scale / 1000, d.copyOfRange(s + tl + 3, e), alpha)
        }
        fun element(id: Long, s: Int, e: Int) {
            when (id) {
                SEGMENT, TRACKS, TRACK, VIDEO, INFO, CLUSTER -> each(s, e, ::element)
                SCALE -> scale = uint(s, e - s)
                W -> w = uint(s, e - s).toInt()
                H -> h = uint(s, e - s).toInt()
                TIME -> cluster = uint(s, e - s)
                SIMPLE -> block(s, e, null)
                GROUP -> {
                    var bs = -1; var be = 0; var alpha: ByteArray? = null
                    each(s, e) { i, a, b ->
                        if (i == BLOCK) { bs = a; be = b }
                        else if (i == ADDS) each(a, b) { j, c, f ->
                            if (j == MORE) { var addId = 1L; var data: ByteArray? = null; each(c, f) { k, x, y -> if (k == ADD_ID) addId = uint(x, y - x) else if (k == ADD) data = d.copyOfRange(x, y) }; if (addId == 1L) alpha = data }
                        }
                    }
                    if (bs >= 0) block(bs, be, alpha)
                }
            }
        }
        each(0, d.size, ::element)
        if (out.isEmpty() || w <= 0 || h <= 0) throw IOException("WebM o'qilmadi")
        return WebmClip(w, h, out)
    }
}
