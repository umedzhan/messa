package uz.messa.app.ui.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import java.io.ByteArrayOutputStream

/**
 * TDLib faqat kichik eskiz beradi; to'liq muqova audio faylning ichida (ID3 APIC / MP4 covr).
 * Fayl boshidagi yetarli qismi yuklangan bo'lsa ham o'qib ko'riladi (oqimli ijroda).
 */
object Artwork {
    private val cache = object : LruCache<Int, Pair<ImageBitmap, ByteArray>>(24 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: Pair<ImageBitmap, ByteArray>) = value.first.width * value.first.height * 4 + value.second.size
    }
    private val missing = HashSet<Int>()

    fun cached(fileId: Int): Pair<ImageBitmap, ByteArray>? = cache[fileId]

    fun usable(f: TdApi.File) = f.local.path.isNotEmpty() && (f.local.isDownloadingCompleted || f.local.downloadPrefixLen() > 768 * 1024)
    private fun TdApi.LocalFile.downloadPrefixLen() = if (downloadOffset == 0L) downloadedPrefixSize else 0L

    suspend fun load(f: TdApi.File): Pair<ImageBitmap, ByteArray>? = withContext(Dispatchers.IO) {
        cache[f.id]?.let { return@withContext it }
        if (!usable(f) || (f.id in missing && !f.local.isDownloadingCompleted)) return@withContext null
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(f.local.path)
            val raw = r.embeddedPicture ?: run { if (f.local.isDownloadingCompleted) missing += f.id; return@withContext null }
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(raw, 0, raw.size, o)
            var s = 1
            while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= 1024) s *= 2
            val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = s }) ?: return@withContext null
            // Bildirishnoma uchun ixcham JPEG
            val small = if (maxOf(bmp.width, bmp.height) > 512) Bitmap.createScaledBitmap(bmp, 512 * bmp.width / maxOf(bmp.width, bmp.height), 512 * bmp.height / maxOf(bmp.width, bmp.height), true) else bmp
            val jpeg = ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
            (bmp.asImageBitmap() to jpeg).also { cache.put(f.id, it) }
        } catch (e: Exception) { null } finally { r.release() }
    }
}
