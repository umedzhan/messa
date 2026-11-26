package uz.messa.app.ui.media

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import uz.messa.app.td.Waveform
import java.io.File
import kotlin.math.log10

data class Recording(val file: File, val seconds: Int, val waveform: ByteArray)

class VoiceRecorder(private val context: Context) {
    private var rec: MediaRecorder? = null
    private var file: File? = null
    private var startAt = 0L
    private val levels = ArrayList<Int>()

    fun start(): Boolean = try {
        val opus = Build.VERSION.SDK_INT >= 29
        val f = File(context.cacheDir, "voice_${System.currentTimeMillis()}.${if (opus) "ogg" else "m4a"}")
        @Suppress("DEPRECATION")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        if (opus) { r.setOutputFormat(MediaRecorder.OutputFormat.OGG); r.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS) }
        else { r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4); r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC) }
        r.setAudioSamplingRate(48000); r.setAudioEncodingBitRate(32000); r.setAudioChannels(1)
        r.setOutputFile(f.path); r.prepare(); r.start()
        rec = r; file = f; startAt = SystemClock.elapsedRealtime(); levels.clear()
        true
    } catch (e: Exception) { cancel(); false }

    /** 0..1 oralig'idagi joriy balandlik. */
    fun level(): Float {
        val a = runCatching { rec?.maxAmplitude ?: 0 }.getOrDefault(0)
        val v = if (a <= 0) 0f else ((20 * log10(a / 32767f) + 45) / 45).coerceIn(0f, 1f)
        levels += (v * 31).toInt()
        return v
    }

    val elapsed: Int get() = if (rec == null) 0 else ((SystemClock.elapsedRealtime() - startAt) / 1000).toInt()

    fun stop(): Recording? {
        val sec = elapsed
        val ok = runCatching { rec?.stop() }.isSuccess
        rec?.release(); rec = null
        val f = file ?: return null
        file = null
        if (!ok || sec < 1) { f.delete(); return null }
        return Recording(f, sec, Waveform.pack(Waveform.resample(levels.toIntArray(), 100)))
    }

    fun cancel() { runCatching { rec?.stop() }; rec?.release(); rec = null; file?.delete(); file = null }
}
