@file:androidx.annotation.OptIn(androidx.camera.video.ExperimentalPersistentRecording::class)

package uz.messa.app.ui.chat

import android.annotation.SuppressLint
import android.content.Context
import android.util.Rational
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import org.drinkless.tdlib.TdApi
import uz.messa.app.messa
import java.io.File

const val NOTE_MAX_SEC = 60

/** Dumaloq video yozuvchi: 1:1 ko'rish oynasi bilan kvadrat kesim, 60 soniyagacha. */
class NoteCamera(private val context: Context) {
    val view = PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
    private val capture = VideoCapture.withOutput(Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.SD, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD))).build())
    private val preview = Preview.Builder().build()
    private var rec: Recording? = null
    private var file: File? = null
    private var send = false
    private var onDone: ((File?, Int) -> Unit)? = null
    var front by mutableStateOf(true)
    var recording by mutableStateOf(false); private set
    var sec by mutableIntStateOf(0); private set

    fun bind(owner: LifecycleOwner, onError: () -> Unit) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val p = future.get()
            preview.surfaceProvider = view.surfaceProvider
            val group = UseCaseGroup.Builder().setViewPort(ViewPort.Builder(Rational(1, 1), view.display?.rotation ?: android.view.Surface.ROTATION_0).build()).addUseCase(preview).addUseCase(capture).build()
            runCatching { p.unbindAll(); p.bindToLifecycle(owner, if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA, group) }.onFailure { onError() }
        }, ContextCompat.getMainExecutor(context))
    }

    @SuppressLint("MissingPermission")
    fun start(done: (File?, Int) -> Unit) {
        if (recording) return
        val f = File(context.cacheDir, "cam/note_${System.currentTimeMillis()}.mp4").apply { parentFile?.mkdirs() }
        file = f; send = false; sec = 0; onDone = done; recording = true
        context.messa.audio.pause()
        rec = capture.output.prepareRecording(context, FileOutputOptions.Builder(f).build()).withAudioEnabled().asPersistentRecording()
            .start(ContextCompat.getMainExecutor(context)) { e ->
                if (e is VideoRecordEvent.Status) { sec = (e.recordingStats.recordedDurationNanos / 1_000_000_000).toInt(); if (sec >= NOTE_MAX_SEC) finish(true) }
                if (e is VideoRecordEvent.Finalize) {
                    recording = false
                    val ok = send && !e.hasError() && f.length() > 0
                    if (!ok) f.delete()
                    onDone?.invoke(if (ok) f else null, sec)
                    onDone = null
                }
            }
    }

    /** [send] false bo'lsa fayl o'chiriladi. */
    fun finish(send: Boolean) { this.send = send; rec?.stop(); rec = null }

    fun release() { finish(false); runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() } }

    companion object {
        fun content(f: File, chatId: Long, topicId: Int): TdApi.SendMessage {
            val (w, h, d) = videoInfo(f)
            return TdApi.SendMessage(
                chatId, if (topicId != 0) TdApi.MessageTopicForum(topicId) else null, null, null, null,
                TdApi.InputMessageVideoNote(TdApi.InputVideoNote(TdApi.InputFileLocal(f.path), null, d.coerceIn(1, NOTE_MAX_SEC), minOf(w, h).coerceIn(1, 640)), null),
            )
        }
    }
}

@Composable
fun NoteCameraCircle(cam: NoteCamera, size: Dp) {
    Box(Modifier.size(size), Alignment.Center) {
        val p by animateFloatAsState(cam.sec / NOTE_MAX_SEC.toFloat(), label = "rec")
        if (cam.recording) CircularWavyProgressIndicator({ p }, Modifier.size(size), color = MaterialTheme.colorScheme.error)
        AndroidView({ cam.view }, Modifier.size(size * .92f).clip(CircleShape))
    }
}
