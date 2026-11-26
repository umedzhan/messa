package uz.messa.app.td

/** Telegram ovoz to'lqini: ketma-ket 5 bitli qiymatlar (0..31). */
object Waveform {
    fun unpack(data: ByteArray): IntArray {
        val n = data.size * 8 / 5
        return IntArray(n) { i ->
            val bit = i * 5
            val byte = bit / 8
            val shift = bit % 8
            val v = (data[byte].toInt() and 0xFF) or (if (byte + 1 < data.size) (data[byte + 1].toInt() and 0xFF) shl 8 else 0)
            v shr shift and 0x1F
        }
    }

    fun pack(values: IntArray): ByteArray {
        val out = ByteArray((values.size * 5 + 7) / 8)
        values.forEachIndexed { i, raw ->
            val v = raw.coerceIn(0, 31)
            val bit = i * 5
            val shifted = v shl (bit % 8)
            out[bit / 8] = (out[bit / 8].toInt() or (shifted and 0xFF)).toByte()
            if (shifted > 0xFF) out[bit / 8 + 1] = (out[bit / 8 + 1].toInt() or (shifted shr 8)).toByte()
        }
        return out
    }

    /** Amplitudalarni [bars] ta ustunga keltiradi. */
    fun resample(src: IntArray, bars: Int): IntArray {
        if (src.isEmpty()) return IntArray(bars)
        return IntArray(bars) { i ->
            val from = i * src.size / bars
            val to = maxOf(from + 1, (i + 1) * src.size / bars)
            (from until minOf(to, src.size)).maxOfOrNull { src[it] } ?: 0
        }
    }
}
