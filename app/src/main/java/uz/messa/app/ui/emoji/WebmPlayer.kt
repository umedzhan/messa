package uz.messa.app.ui.emoji

import android.graphics.Bitmap
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Alfa-kanalli VP9 (video-stiker va video-emoji). Bitta fayl nechta joyda ko'rinsa ham bitta dekoder ishlaydi. */
object WebmPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val pool = Dispatchers.Default.limitedParallelism(3)
    // Stikerlar ko'rinib turguncha dekoderni band qiladi, emojilar esa bir marta dekodlanadi - navbatlari alohida
    private val stickerSlots = Semaphore(3)
    private val emojiSlots = Semaphore(2)
    private val flows = ConcurrentHashMap<String, SharedFlow<ImageBitmap>>()
    private class Clip(val frames: List<ImageBitmap>, val stepMs: Long, val bytes: Int)
    private val small = object : LruCache<String, Clip>(32 * 1024 * 1024) { override fun sizeOf(k: String, v: Clip) = v.bytes }

    /** [px] - chiqish tomoni. 112 dan kichiklari bir marta dekodlanib, xotirada saqlanadi. */
    fun play(path: String, px: Int): SharedFlow<ImageBitmap> = flows.getOrPut("$px|$path") {
        flow { run(path, px) }.catch { Log.w("Webm", it) }.flowOn(pool).shareIn(scope, SharingStarted.WhileSubscribed(1500, 0), 1)
    }

    private suspend fun FlowCollector<ImageBitmap>.run(path: String, px: Int) {
        val key = "$px|$path"
        val keep = px <= 112
        var clip = small[key]
        if (clip == null) {
            val data = WebmParser.parse(File(path).readBytes())
            val step = if (data.frames.size > 1) ((data.frames.last().timeUs - data.frames.first().timeUs) / 1000 / (data.frames.size - 1)).coerceIn(10, 200) else 100L
            // 60 fps manbada har ikkinchi kadr chiziladi
            val skip = if (step < 25) 2 else 1
            (if (keep) emojiSlots else stickerSlots).withPermit {
                if (keep) {
                    // Kutmasdan to'liq dekodlanadi: slot animatsiya davomida band turmasligi kerak
                    val list = ArrayList<ImageBitmap>()
                    decode(data, px, skip, 1) { b -> list += b.asImageBitmap(); if (list.size == 1) emit(list[0]) }
                    if (list.isEmpty()) return
                    Log.i("Webm", "${data.width}x${data.height} -> ${px}px, ${list.size} kadr")
                    clip = Clip(list, step * skip, list.sumOf { it.width * it.height * 4 }).also { small.put(key, it) }
                } else {
                    var logged = false
                    while (true) {
                    var n = 0
                    var next = System.nanoTime()
                    decode(data, px, skip, 3) { b -> n++; emit(b.asImageBitmap()); next += step * skip * 1_000_000; val wait = (next - System.nanoTime()) / 1_000_000; if (wait > 0) delay(wait) else next = System.nanoTime() }
                    if (n == 0) return
                    if (!logged) { logged = true; Log.i("Webm", "${data.width}x${data.height} oqim, $n kadr") }
                    }
                }
            }
        }
        val c = clip ?: return
        while (true) c.frames.forEach { emit(it); delay(c.stepMs) }
    }

    private fun newCodec(w: Int, h: Int): MediaCodec {
        val fmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_VP9, w, h).apply { setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible) }
        // Apparat dekoderlar soni cheklangan va kichik o'lchamni rad etishi mumkin - dasturiysi afzal
        val soft = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.firstOrNull { i -> !i.isEncoder && (i.name.startsWith("c2.android.") || i.name.startsWith("OMX.google.")) && i.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_VP9, true) } }
        val c = if (soft != null) MediaCodec.createByCodecName(soft.name) else MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_VP9)
        return try { c.configure(fmt, null, null, 0); c.start(); c } catch (e: Exception) { c.release(); throw e }
    }

    private class Stream(val codec: MediaCodec, val packets: List<ByteArray>) {
        private var fed = 0
        private val info = MediaCodec.BufferInfo()
        /** [index] kadr tayyor bo'lguncha ishlaydi; null - oqim tugadi. */
        inline fun <T> frame(use: (Image) -> T): T? {
            var idle = 0
            while (idle < 400) {
                if (fed <= packets.size) {
                    val i = codec.dequeueInputBuffer(0)
                    if (i >= 0) {
                        if (fed == packets.size) codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        else { val p = packets[fed]; codec.getInputBuffer(i)!!.put(p); codec.queueInputBuffer(i, 0, p.size, fed * 1000L, 0) }
                        fed++
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 5000)
                if (o >= 0) {
                    val end = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    val img = if (info.size > 0) codec.getOutputImage(o) else null
                    val r = if (img != null) use(img) else null
                    codec.releaseOutputBuffer(o, false)
                    if (r != null) return r
                    if (end) return null
                } else if (o == MediaCodec.INFO_TRY_AGAIN_LATER) idle++
            }
            return null
        }
    }

    /** Yuv'dan kerakli o'lchamga keltirilgan nusxa. */
    private class Planes(val size: Int) { val y = ByteArray(size * size); val u = ByteArray(size * size); val v = ByteArray(size * size) }

    private fun grab(img: Image, out: Planes, px: Int, py: Int, chroma: Boolean): Boolean {
        val r = img.cropRect
        val w = r.width(); val h = r.height()
        val yp = img.planes[0]; val yb = yp.buffer; val yr = yp.rowStride; val ys = yp.pixelStride
        for (j in 0 until py) {
            val sy0 = r.top + j * h / py; val sy1 = maxOf(sy0, r.top + (j + 1) * h / py - 1)
            for (i in 0 until px) {
                val sx0 = r.left + i * w / px; val sx1 = maxOf(sx0, r.left + (i + 1) * w / px - 1)
                // 4 nuqta o'rtachasi: kichraytirishda qirralar silliq bo'ladi
                val a = (yb[sy0 * yr + sx0 * ys].toInt() and 255) + (yb[sy0 * yr + sx1 * ys].toInt() and 255) + (yb[sy1 * yr + sx0 * ys].toInt() and 255) + (yb[sy1 * yr + sx1 * ys].toInt() and 255)
                out.y[j * px + i] = (a + 2 shr 2).toByte()
            }
        }
        if (chroma) {
            val up = img.planes[1]; val vp = img.planes[2]
            for (j in 0 until py) { val sy = (r.top + (j * 2 + 1) * h / (2 * py)) / 2; for (i in 0 until px) { val sx = (r.left + (i * 2 + 1) * w / (2 * px)) / 2; out.u[j * px + i] = up.buffer[sy * up.rowStride + sx * up.pixelStride]; out.v[j * px + i] = vp.buffer[sy * vp.rowStride + sx * vp.pixelStride] } }
        }
        return true
    }

    /** Alfa Y tekisligida to'liq (0..255) yoki cheklangan (16..235) diapazonda keladi; Telegram to'liqdan foydalanadi. */
    private fun compose(c: Planes, a: Planes?, n: Int, out: IntArray) {
        for (k in 0 until n) {
            val al = if (a == null) 255 else a.y[k].toInt() and 255
            if (al == 0) { out[k] = 0; continue }
            val y = 298 * ((c.y[k].toInt() and 255) - 16)
            val u = (c.u[k].toInt() and 255) - 128; val v = (c.v[k].toInt() and 255) - 128
            val r = (y + 409 * v + 128 shr 8).coerceIn(0, 255); val g = (y - 100 * u - 208 * v + 128 shr 8).coerceIn(0, 255); val b = (y + 516 * u + 128 shr 8).coerceIn(0, 255)
            out[k] = al shl 24 or (r shl 16) or (g shl 8) or b
        }
    }

    /** [buffers] - aylanma bitmaplar soni (1 bo'lsa har kadr uchun yangisi, keshga mos). */
    private suspend fun decode(clip: WebmClip, side: Int, skip: Int, buffers: Int, onFrame: suspend (Bitmap) -> Unit) {
        val px: Int; val py: Int
        if (clip.width >= clip.height) { px = minOf(side, clip.width); py = maxOf(1, px * clip.height / clip.width) } else { py = minOf(side, clip.height); px = maxOf(1, py * clip.width / clip.height) }
        val hasAlpha = clip.frames.all { it.alpha != null }
        var cc: MediaCodec? = null; var ac: MediaCodec? = null
        try {
            cc = newCodec(clip.width, clip.height)
            val color = Stream(cc, clip.frames.map { it.color })
            val alpha = if (hasAlpha) Stream(newCodec(clip.width, clip.height).also { ac = it }, clip.frames.map { it.alpha!! }) else null
            val side2 = maxOf(px, py)
            val cp = Planes(side2); val ap = if (hasAlpha) Planes(side2) else null
            val argb = IntArray(px * py)
            val ring = if (buffers > 1) List(buffers) { Bitmap.createBitmap(px, py, Bitmap.Config.ARGB_8888) } else emptyList()
            var n = 0; var shown = 0
            while (true) {
                currentCoroutineContext().ensureActive()
                val draw = n % skip == 0
                color.frame { if (draw) grab(it, cp, px, py, true) else true } ?: break
                alpha?.let { s -> s.frame { if (draw) grab(it, ap!!, px, py, false) else true } } ?: if (hasAlpha) break else true
                n++
                if (!draw) continue
                compose(cp, ap, px * py, argb)
                val bmp = if (ring.isEmpty()) Bitmap.createBitmap(px, py, Bitmap.Config.ARGB_8888) else ring[shown++ % ring.size]
                bmp.setPixels(argb, 0, px, 0, 0, px, py)
                onFrame(bmp)
            }
        } finally { listOf(cc, ac).forEach { c -> c?.let { runCatching { it.stop() }; it.release() } } }
    }
}
