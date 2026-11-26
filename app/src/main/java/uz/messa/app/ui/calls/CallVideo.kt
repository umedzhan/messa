package uz.messa.app.ui.calls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import org.telegram.messenger.voip.VideoCapturerDevice
import org.telegram.messenger.voip.VoIPService
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.TextureViewRenderer

/** WebRTC kadrlari uchun umumiy EGL konteksti (kamera va dekoderlar bilan bir xil). */
fun eglContext(): EglBase.Context {
    if (VideoCapturerDevice.eglBase == null) VideoCapturerDevice.eglBase = EglBase.create(null, EglBase.CONFIG_PLAIN)
    return VideoCapturerDevice.eglBase.eglBaseContext
}

/** [sink] dan kelayotgan video kadrlarni ko'rsatish. */
@Composable
fun CallVideoView(sink: VoIPService.ProxyVideoSink, modifier: Modifier, mirror: Boolean = false, fill: Boolean = true) {
    val holder = remember { arrayOfNulls<TextureViewRenderer>(1) }
    AndroidView(
        factory = { ctx ->
            TextureViewRenderer(ctx).apply {
                init(eglContext(), null)
                setScalingType(if (fill) RendererCommon.ScalingType.SCALE_ASPECT_FILL else RendererCommon.ScalingType.SCALE_ASPECT_FIT)
                setEnableHardwareScaler(true)
                holder[0] = this
                sink.addTarget(this)
            }
        },
        modifier = modifier,
        update = { it.setMirror(mirror) },
    )
    DisposableEffect(Unit) {
        onDispose { holder[0]?.let { sink.removeTarget(it); it.release() } }
    }
}
