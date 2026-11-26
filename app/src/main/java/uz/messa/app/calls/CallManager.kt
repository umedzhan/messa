package uz.messa.app.calls

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.td.Td
import uz.messa.app.td.TdException

/** UI uchun qo'ng'iroq holati. */
data class CallUi(
    val call: TdApi.Call,
    val voip: Int = 0,              // TgCalls.STATE_*
    val bars: Int = 4,
    val emojis: List<String> = emptyList(),
    val muted: Boolean = false,
    val speaker: Boolean = false,
    val startedAt: Long = 0,        // ulangan payt (ms), 0 - hali yo'q
    val error: String? = null,
    val video: Boolean = false,     // o'z kameram yoniqmi
    val frontCamera: Boolean = true,
    val remoteVideo: Boolean = false,
    val remoteMuted: Boolean = false,
)

/**
 * Telegram ovozli qo'ng'iroqlari: TDLib signalizatsiyasi (UpdateCall) + libtgvoip ovozi.
 * Bir vaqtda bitta qo'ng'iroq.
 */
class CallManager(private val context: Context, private val td: Td, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow<CallUi?>(null)
    val state = _state.asStateFlow()
    private var voip: TgCalls? = null
    private var capture = 0L
    /** Video kadrlar UI'ga: o'z kameram va suhbatdosh. */
    val localSink = org.telegram.messenger.voip.VoIPService.ProxyVideoSink()
    val remoteSink = org.telegram.messenger.voip.VoIPService.ProxyVideoSink()
    private val audio by lazy { context.getSystemService(AudioManager::class.java) }
    private var ringtone: android.media.Ringtone? = null
    private var tone: ToneGenerator? = null
    private var clearJob: Job? = null
    private var debugLog = ""

    val supported get() = TgCalls.loaded

    init {
        scope.launch {
            td.updates.collect { u ->
                if (u is TdApi.UpdateCall) onCall(u.call)
                if (u is TdApi.UpdateNewCallSignalingData && u.callId == _state.value?.call?.id) voip?.signaling(u.data)
            }
        }
    }

    suspend fun call(userId: Long, video: Boolean = false): String? {
        if (_state.value?.call?.state.let { it != null && it !is TdApi.CallStateDiscarded && it !is TdApi.CallStateError }) return "busy"
        if (!supported) return "unsupported"
        if (video) startCamera()
        return try { td.send(TdApi.CreateCall(userId, TgCalls.protocol(), video)); null } catch (e: TdException) { stopCamera(); e.message }
    }

    fun accept() { val c = _state.value?.call ?: return; stopRinging(); scope.launch { try { td.send(TdApi.AcceptCall(c.id, TgCalls.protocol())) } catch (e: TdException) { fail(e.message) } } }

    /** Kamerani yoqish/o'chirish (qo'ng'iroq davomida ham). */
    fun toggleVideo() {
        val s = _state.value ?: return
        if (s.video) { if (capture != 0L) TgCalls.nativeCaptureState(capture, 1); _state.value = s.copy(video = false) }
        else {
            if (capture == 0L) startCamera() else TgCalls.nativeCaptureState(capture, 2)
            voip?.setVideo(capture)
            _state.value = _state.value?.copy(video = true)
        }
    }

    fun switchCamera() {
        val s = _state.value ?: return
        if (capture != 0L) TgCalls.nativeSwitchCamera(capture, !s.frontCamera)
        _state.value = s.copy(frontCamera = !s.frontCamera)
    }

    private fun startCamera() {
        if (!supported || capture != 0L) return
        capture = TgCalls.nativeCreateCapture(localSink, true)
        if (capture != 0L) TgCalls.nativeCaptureState(capture, 2)
        _state.value = _state.value?.copy(video = capture != 0L)
    }

    private fun stopCamera() { if (capture != 0L) { TgCalls.nativeDestroyCapture(capture); capture = 0 } }

    fun hangup() {
        val s = _state.value ?: return
        val dur = if (s.startedAt > 0) ((System.currentTimeMillis() - s.startedAt) / 1000).toInt() else 0
        td.post(TdApi.DiscardCall(s.call.id, false, "", dur, false, 0))
        teardown()
    }

    fun mute() { val s = _state.value ?: return; voip?.mute(!s.muted); _state.value = s.copy(muted = !s.muted) }

    fun speaker() {
        val s = _state.value ?: return
        val on = !s.speaker
        if (Build.VERSION.SDK_INT >= 31) {
            if (on) audio.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }?.let { audio.setCommunicationDevice(it) } else audio.clearCommunicationDevice()
        } else @Suppress("DEPRECATION") { audio.isSpeakerphoneOn = on }
        _state.value = s.copy(speaker = on)
    }

    private fun onCall(c: TdApi.Call) {
        val prev = _state.value
        if (prev != null && prev.call.id != c.id) {
            // Boshqa qo'ng'iroq ketayotganda kelgan - band
            if (!c.isOutgoing && c.state is TdApi.CallStatePending) td.post(TdApi.DiscardCall(c.id, false, "", 0, false, 0))
            if (prev.call.state !is TdApi.CallStateDiscarded && prev.call.state !is TdApi.CallStateError) return
        }
        clearJob?.cancel()
        _state.value = (if (prev?.call?.id == c.id) prev.copy(call = c) else CallUi(c, video = capture != 0L))
        when (val st = c.state) {
            is TdApi.CallStatePending -> {
                CallService.start(context)
                if (!c.isOutgoing) startRinging() else if (st.isReceived) startRingback()
            }
            is TdApi.CallStateExchangingKeys -> { stopRinging() }
            is TdApi.CallStateReady -> {
                stopRinging()
                _state.value = _state.value?.copy(emojis = st.emojis.toList())
                if (voip == null) startVoip(c, st)
            }
            is TdApi.CallStateHangingUp -> Unit
            is TdApi.CallStateDiscarded -> {
                val s = _state.value
                if (st.needDebugInformation && debugLog.isNotEmpty()) td.post(TdApi.SendCallDebugInformation(TdApi.InputCallDiscarded(c.id), debugLog))
                teardown(keep = true)
                // Yakuniy holat bir oz ko'rinib turadi
                clearJob = scope.launch { delay(1800); if (_state.value?.call?.id == s?.call?.id) _state.value = null }
            }
            is TdApi.CallStateError -> { fail(st.error.message); }
        }
    }

    private fun startVoip(c: TdApi.Call, st: TdApi.CallStateReady) {
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        // Video qo'ng'iroqda karnay odatda yoqiq
        if (c.isVideo && _state.value?.speaker == false) speaker()
        val v = TgCalls(
            { s ->
                _state.value = _state.value?.let { u -> u.copy(voip = s, startedAt = if (s == TgCalls.STATE_ESTABLISHED && u.startedAt == 0L) System.currentTimeMillis() else u.startedAt) }
                if (s == TgCalls.STATE_FAILED) scope.launch { fail("connection") }
            },
            { b -> _state.value = _state.value?.copy(bars = b) },
            { data -> td.post(TdApi.SendCallSignalingData(c.id, data)) },
            { a, vid -> _state.value = _state.value?.copy(remoteMuted = a == 0, remoteVideo = vid == 2) },
        )
        voip = v
        val log = java.io.File(context.cacheDir, "calls").apply { mkdirs() }.resolve("call_${c.id}.log").path
        try { if (!v.start(st, c.isOutgoing, netType(), capture, remoteSink, log)) fail("start") } catch (e: Throwable) { Log.e("Call", "voip", e); fail(e.message) }
    }

    private fun fail(msg: String?) {
        val s = _state.value ?: return
        td.post(TdApi.DiscardCall(s.call.id, true, "", 0, false, 0))
        _state.value = s.copy(error = msg ?: "error")
        teardown(keep = true)
        clearJob = scope.launch { delay(2500); if (_state.value?.call?.id == s.call.id) _state.value = null }
    }

    private fun teardown(keep: Boolean = false) {
        stopRinging()
        voip?.let { v -> runCatching { v.stop() }; scope.launch { delay(1500); debugLog = v.debugLog } }
        voip = null
        stopCamera()
        runCatching { if (Build.VERSION.SDK_INT >= 31) audio.clearCommunicationDevice() else @Suppress("DEPRECATION") { audio.isSpeakerphoneOn = false }; audio.mode = AudioManager.MODE_NORMAL }
        CallService.stop(context)
        if (!keep) _state.value = null
    }

    private fun startRinging() {
        if (audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) ringtone = runCatching { RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))?.apply { if (Build.VERSION.SDK_INT >= 28) isLooping = true; play() } }.getOrNull()
        if (audio.ringerMode != AudioManager.RINGER_MODE_SILENT) runCatching { context.getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 1200), 0)) }
    }

    private fun startRingback() {
        if (tone == null) tone = runCatching { ToneGenerator(AudioManager.STREAM_VOICE_CALL, 70).apply { startTone(ToneGenerator.TONE_SUP_RINGTONE) } }.getOrNull()
    }

    private fun stopRinging() {
        runCatching { ringtone?.stop() }; ringtone = null
        runCatching { tone?.stopTone(); tone?.release() }; tone = null
        runCatching { context.getSystemService(Vibrator::class.java).cancel() }
    }

    private fun netType(): Int {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return TgCalls.NET_UNKNOWN
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> TgCalls.NET_WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> TgCalls.NET_LTE
            else -> TgCalls.NET_UNKNOWN
        }
    }
}
