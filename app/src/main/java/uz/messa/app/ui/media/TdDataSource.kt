package uz.messa.app.ui.media

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.runBlocking
import org.drinkless.tdlib.TdApi
import uz.messa.app.MessaApp
import java.io.IOException
import java.io.InterruptedIOException
import java.io.RandomAccessFile

fun tdUri(fileId: Int): Uri = Uri.parse("td://file/$fileId")

/** TDLib fayli to'liq yuklanmasdan ijro etish: kerakli bo'lak yuklanishini kutib o'qiydi. */
@OptIn(UnstableApi::class)
class TdDataSource : BaseDataSource(true) {
    private val td = MessaApp.instance.td
    private var spec: DataSpec? = null
    private var id = 0
    private var raf: RandomAccessFile? = null
    private var pos = 0L
    private var left = 0L
    private var ready = 0L

    private fun <T : TdApi.Object> call(f: TdApi.Function<T>): T = try { runBlocking { td.send(f) } } catch (e: InterruptedException) { throw InterruptedIOException() } catch (e: Exception) { if (e is InterruptedIOException) throw e; throw IOException(e) }

    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec
        transferInitializing(dataSpec)
        id = dataSpec.uri.lastPathSegment!!.toInt()
        pos = dataSpec.position
        val f = call(TdApi.GetFile(id))
        val total = if (f.size > 0) f.size else f.expectedSize
        left = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.length else (total - pos).coerceAtLeast(0)
        if (f.local.isDownloadingCompleted) ready = total else { ready = pos; request() }
        transferStarted(dataSpec)
        return left
    }

    private fun request() { td.post(TdApi.DownloadFile(id, 32, pos, 0, false)) }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (left == 0L) return C.RESULT_END_OF_INPUT
        var waits = 0
        while (ready <= pos) {
            val n = call(TdApi.GetFileDownloadedPrefixSize(id, pos)).size
            if (n > 0) { ready = pos + n; break }
            try { Thread.sleep(40) } catch (e: InterruptedException) { Thread.currentThread().interrupt(); throw InterruptedIOException() }
            // Yuklash boshqa joyga ko'chgan yoki to'xtagan bo'lsa qayta so'raymiz
            if (++waits % 50 == 0) request()
            if (waits > 1500) throw IOException("Fayl yuklanmadi")
        }
        val r = raf ?: RandomAccessFile(call(TdApi.GetFile(id)).local.path, "r").also { raf = it }
        r.seek(pos)
        val n = r.read(buffer, offset, minOf(length.toLong(), left, ready - pos).toInt())
        if (n < 0) {
            // Yuklash tugaganda TDLib faylni ko'chiradi - yangi yo'ldan qayta ochamiz
            raf?.close(); raf = null
            if (call(TdApi.GetFile(id)).local.isDownloadingCompleted && left > 0) return 0
            throw IOException("Kutilmagan fayl oxiri")
        }
        pos += n; left -= n
        bytesTransferred(n)
        return n
    }

    override fun getUri(): Uri? = spec?.uri
    override fun close() { val was = spec != null; runCatching { raf?.close() }; raf = null; spec = null; if (was) transferEnded() }

    class Factory : DataSource.Factory { override fun createDataSource(): DataSource = TdDataSource() }
}
