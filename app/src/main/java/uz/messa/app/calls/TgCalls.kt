package uz.messa.app.calls

import android.util.Log
import org.drinkless.tdlib.TdApi
import org.webrtc.VideoSink

/**
 * tgcalls (Telegram'ning WebRTC asosidagi qo'ng'iroq kutubxonasi) qobig'i.
 * Ovoz/kamera WebRTC'ning o'zida; signalizatsiya TDLib orqali (SendCallSignalingData / UpdateNewCallSignalingData).
 */
class TgCalls(
    private val onStateChange: (Int) -> Unit,
    private val onBars: (Int) -> Unit,
    private val onSignal: (ByteArray) -> Unit,
    private val onRemote: (audio: Int, video: Int) -> Unit,
) {
    private var handle = 0L
    @Volatile var debugLog = ""; private set

    fun start(ready: TdApi.CallStateReady, outgoing: Boolean, netType: Int, capture: Long, remoteSink: VideoSink?, logPath: String): Boolean {
        val servers = ready.servers.toList()
        val kinds = servers.map { s ->
            when (val t = s.type) {
                is TdApi.CallServerTypeTelegramReflector -> if (t.isTcp) 1 else 0
                is TdApi.CallServerTypeWebrtc -> 2 or (((if (t.supportsTurn) 1 else 0) or (if (t.supportsStun) 2 else 0)) shl 8)
                else -> 0
            }
        }
        handle = nativeStart(
            ready.protocol.libraryVersions.firstOrNull() ?: versions.first(), ready.encryptionKey, outgoing,
            servers.map { it.id }.toLongArray(), servers.map { it.ipAddress }.toTypedArray(), servers.map { it.ipv6Address }.toTypedArray(), servers.map { it.port }.toIntArray(),
            servers.map { (it.type as? TdApi.CallServerTypeWebrtc)?.username.orEmpty() }.toTypedArray(),
            servers.map { (it.type as? TdApi.CallServerTypeWebrtc)?.password.orEmpty() }.toTypedArray(),
            servers.map { (it.type as? TdApi.CallServerTypeTelegramReflector)?.peerTag ?: ByteArray(0) }.toTypedArray(),
            kinds.toIntArray(), ready.allowP2p, ready.protocol.maxLayer, netType, ready.customParameters, logPath, capture, remoteSink,
        )
        return handle != 0L
    }

    fun signaling(data: ByteArray) { if (handle != 0L) nativeSignaling(handle, data) }
    fun mute(m: Boolean) { if (handle != 0L) nativeMute(handle, m) }
    fun network(t: Int) { if (handle != 0L) nativeNetwork(handle, t) }
    fun setVideo(capture: Long) { if (handle != 0L) nativeSetVideo(handle, capture) }
    fun stop() { val h = handle; handle = 0; if (h != 0L) nativeStop(h) }

    // ---- JNI'dan (tgcalls oqimlarida) ----
    @Suppress("unused") fun onState(s: Int) = onStateChange(s)
    @Suppress("unused") fun onSignalBars(n: Int) = onBars(n)
    @Suppress("unused") fun onSignalingData(d: ByteArray) = onSignal(d)
    @Suppress("unused") fun onRemoteMedia(a: Int, v: Int) = onRemote(a, v)
    @Suppress("unused") fun onStopped(log: String) { debugLog = log }

    private external fun nativeStart(
        version: String, key: ByteArray, outgoing: Boolean, ids: LongArray, ipv4: Array<String>, ipv6: Array<String>, ports: IntArray,
        logins: Array<String>, passwords: Array<String>, tags: Array<ByteArray>, kinds: IntArray, p2p: Boolean, maxLayer: Int, netType: Int,
        customParameters: String, logPath: String, capture: Long, remoteSink: VideoSink?,
    ): Long
    private external fun nativeSignaling(h: Long, data: ByteArray)
    private external fun nativeMute(h: Long, m: Boolean)
    private external fun nativeNetwork(h: Long, t: Int)
    private external fun nativeSetVideo(h: Long, capture: Long)
    private external fun nativeStop(h: Long)

    companion object {
        // tgcalls State
        const val STATE_WAIT_INIT = 0; const val STATE_WAIT_INIT_ACK = 1; const val STATE_ESTABLISHED = 2; const val STATE_FAILED = 3; const val STATE_RECONNECTING = 4
        // NetworkType
        const val NET_UNKNOWN = 0; const val NET_LTE = 5; const val NET_WIFI = 6

        val loaded: Boolean by lazy {
            runCatching {
                val ctx = uz.messa.app.MessaApp.instance
                org.telegram.messenger.ApplicationLoader.applicationContext = ctx
                org.webrtc.ContextUtils.initialize(ctx)
                System.loadLibrary("tgcalls_messa")
                true
            }.onFailure { Log.e("TgCalls", "load", it) }.getOrDefault(false)
        }
        val versions: List<String> by lazy { if (loaded) nativeVersions().toList() else emptyList() }
        val maxLayer: Int by lazy { if (loaded) nativeMaxLayer() else 92 }

        fun protocol() = TdApi.CallProtocol(true, true, 65, maxLayer, versions.toTypedArray())

        @JvmStatic private external fun nativeVersions(): Array<String>
        @JvmStatic private external fun nativeMaxLayer(): Int
        @JvmStatic external fun nativeCreateCapture(localSink: VideoSink?, front: Boolean): Long
        @JvmStatic external fun nativeSwitchCamera(capture: Long, front: Boolean)
        @JvmStatic external fun nativeCaptureState(capture: Long, state: Int)
        @JvmStatic external fun nativeDestroyCapture(capture: Long)
    }
}
