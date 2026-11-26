@file:androidx.annotation.OptIn(androidx.camera.video.ExperimentalPersistentRecording::class)

package uz.messa.app.ui.chat

import uz.messa.app.i18n.t
import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.util.Rational
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.toast
import java.io.File

private const val MAX_SEC = 60

/** Dumaloq video xabar: kvadrat kesimda yoziladi, Telegram talabi bo'yicha 60 soniyagacha. */
@SuppressLint("MissingPermission")
@Composable
fun VideoNoteScreen(r: Route.VideoNote) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val owner = LocalLifecycleOwner.current
    var granted by remember {
        mutableStateOf(listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO).all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED })
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { m -> granted = m.values.all { it }; if (!granted) { context.toast(t(R.string.camera_and_microphone_permissions_are_ne)); nav.back() } }
    LaunchedEffect(Unit) { if (!granted) ask.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) }
    val cam = remember { NoteCamera(context) }
    if (granted) DisposableEffect(cam.front) { cam.bind(owner) { context.toast(t(R.string.couldn_t_open_the_camera)) }; onDispose { } }
    DisposableEffect(Unit) { onDispose { cam.release() } }
    fun start() = cam.start { f, _ -> if (f != null) app.td.post(NoteCamera.content(f, r.chatId, r.topicId)) else context.toast(t(R.string.video_wasn_t_recorded)); nav.back() }
    fun finish(ok: Boolean) { if (cam.recording) cam.finish(ok) else nav.back() }
    val sec = cam.sec
    val recording = if (cam.recording) Unit else null
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .92f))) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (recording == null) t(R.string.round_video) else Fmt.duration(sec), style = MaterialTheme.typography.headlineSmallEmphasized, color = if (recording == null) Color.White else MaterialTheme.colorScheme.error)
                Spacer(Modifier.weight(1f))
                NoteCameraCircle(cam, 320.dp)
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                    FilledTonalIconButton({ finish(false) }, IconButtonDefaults.shapes(), Modifier.size(64.dp)) { Ic(R.drawable.ic_close, t(R.string.cancel_2)) }
                    FilledIconButton(
                        { if (recording == null) start() else finish(true) }, IconButtonDefaults.shapes(shape = if (recording == null) CircleShape else MaterialShapes.Square.toShape(), pressedShape = MaterialShapes.Cookie9Sided.toShape()),
                        Modifier.size(88.dp), enabled = granted, colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.error),
                    ) { Ic(if (recording == null) R.drawable.ic_videocam else R.drawable.ic_send_fill, if (recording == null) t(R.string.write) else t(R.string.send), Modifier.size(36.dp)) }
                    FilledTonalIconButton({ cam.front = !cam.front }, IconButtonDefaults.shapes(), Modifier.size(64.dp)) { Ic(R.drawable.ic_swap_horiz, t(R.string.switch_camera)) }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
