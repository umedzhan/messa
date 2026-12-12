package uz.messa.app.calls

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.MainActivity
import uz.messa.app.MessaApp
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.td.TdException

/** Video chat (guruh qo'ng'irog'i) holati - UI uchun. */
data class GroupUi(
    val chatId: Long,
    val call: TdApi.GroupCall,
    val participants: List<TdApi.GroupCallParticipant> = emptyList(),
    val muted: Boolean = true,
    val canUnmute: Boolean = true,
    val connected: Boolean = false,
    val speaking: Set<Int> = emptySet(),
    val speaker: Boolean = true,
    val error: String? = null,
)

/**
 * Guruh qo'ng'iroqlari: tgcalls GroupInstanceCustomImpl (faqat ovoz).
 * Oqim: native join payload -> TDLib JoinVideoChat -> javob native'ga -> RTC ulanadi.
 */
class GroupCalls private constructor() {
    private var handle = 0L
    private val td get() = MessaApp.instance.td
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var updates: Job? = null
    private var ssrc = 0
    private val audio by lazy { MessaApp.instance.getSystemService(AudioManager::class.java) }
    private val _state = MutableStateFlow<GroupUi?>(null)
    val state: StateFlow<GroupUi?> = _state.asStateFlow()

    // JNI callback'lari (WebRTC oqimlarida chaqiriladi)
    @Suppress("unused") fun onNetwork(connected: Boolean) { scope.launch { _state.value = _state.value?.copy(connected = connected) } }
    @Suppress("unused") fun onJoinPayload(json: String, audioSsrc: Int) { ssrc = audioSsrc; scope.launch { sendJoin(json) } }
    @Suppress("unused") fun onLevels(ssrcs: IntArray, levels: FloatArray, voice: BooleanArray) {
        val set = HashSet<Int>()
        for (i in ssrcs.indices) if (levels[i] > .05f && voice[i]) set += if (ssrcs[i] == 0) ssrc else ssrcs[i]
        scope.launch {
            val s = _state.value ?: return@launch
            if (set != s.speaking) {
                // O'z gapirish holatimiz TDLib'ga ham (boshqalarga indikator uchun)
                val me = ssrc in set
                if (me != (ssrc in s.speaking)) td.post(TdApi.SetGroupCallParticipantIsSpeaking(s.call.id, ssrc, me)) {}
                _state.value = s.copy(speaking = set)
            }
        }
    }

    private external fun nativeGroupStart(logPath: String): Long
    private external fun nativeGroupJoined(h: Long, response: String)
    private external fun nativeGroupMute(h: Long, m: Boolean)
    private external fun nativeGroupVolume(h: Long, ssrc: Int, v: Double)
    private external fun nativeGroupRemoveSsrcs(h: Long, ssrcs: IntArray)
    private external fun nativeGroupStop(h: Long)

    /** Chatdagi video chatga qo'shiladi; yo'q bo'lsa va ruxsat bo'lsa - yaratadi. */
    fun join(chatId: Long) {
        val cur = _state.value
        if (cur != null) { if (cur.chatId == chatId) return; leave() }
        if (!TgCalls.loaded) { _state.value = null; return }
        scope.launch {
            try {
                val chat = td.send(TdApi.GetChat(chatId))
                var id = chat.videoChat?.groupCallId ?: 0
                if (id == 0) id = td.send(TdApi.CreateVideoChat(chatId, "", 0, false)).id
                val call = td.send(TdApi.GetGroupCall(id))
                _state.value = GroupUi(chatId, call)
                listen(id)
                GroupCallService.start(MessaApp.instance)
                audio.mode = AudioManager.MODE_IN_COMMUNICATION
                setSpeaker(true)
                handle = nativeGroupStart(java.io.File(MessaApp.instance.cacheDir, "group_call.log").absolutePath)
            } catch (e: TdException) {
                Log.w("GroupCalls", "join", e)
                _state.value = _state.value?.copy(error = e.message) ?: GroupUi(chatId, TdApi.GroupCall().apply { title = "" }, error = e.message)
                teardown(keepError = true)
            }
        }
    }

    private suspend fun sendJoin(json: String) {
        val s = _state.value ?: return
        try {
            val res = td.send(TdApi.JoinVideoChat(s.call.id, null, TdApi.GroupCallJoinParameters(ssrc, json, true, false), ""))
            if (handle != 0L) nativeGroupJoined(handle, res.text)
            td.tryOrNull(TdApi.LoadGroupCallParticipants(s.call.id, 100))
        } catch (e: TdException) {
            _state.value = s.copy(error = e.message)
            leave()
        }
    }

    private fun listen(id: Int) {
        updates?.cancel()
        updates = scope.launch {
            td.updates.collect { u ->
                val s = _state.value ?: return@collect
                when (u) {
                    is TdApi.UpdateGroupCall -> if (u.groupCall.id == id) {
                        _state.value = s.copy(call = u.groupCall)
                        if (!u.groupCall.isActive) leave()
                        else if (u.groupCall.needRejoin && handle != 0L) {
                            // Server qayta qo'shilishni so'radi: yangi payload bilan
                            nativeGroupStop(handle); handle = nativeGroupStart(java.io.File(MessaApp.instance.cacheDir, "group_call.log").absolutePath)
                        }
                    }
                    is TdApi.UpdateGroupCallParticipant -> if (u.groupCallId == id) {
                        val p = u.participant
                        val list = s.participants.filterNot { same(it.participantId, p.participantId) }
                        val gone = p.order.isEmpty()
                        if (gone && !p.isCurrentUser && p.audioSourceId != 0 && handle != 0L) nativeGroupRemoveSsrcs(handle, intArrayOf(p.audioSourceId))
                        var next = s.copy(participants = (if (gone) list else list + p).sortedByDescending { it.order })
                        if (p.isCurrentUser && !gone) {
                            next = next.copy(canUnmute = p.canUnmuteSelf)
                            // Admin o'chirib qo'ygan bo'lsa mikrofon ham o'chadi
                            if (p.isMutedForAllUsers && !p.canUnmuteSelf && !next.muted && handle != 0L) { nativeGroupMute(handle, true); next = next.copy(muted = true) }
                        }
                        _state.value = next
                    }
                }
            }
        }
    }

    private fun same(a: TdApi.MessageSender, b: TdApi.MessageSender) = when {
        a is TdApi.MessageSenderUser && b is TdApi.MessageSenderUser -> a.userId == b.userId
        a is TdApi.MessageSenderChat && b is TdApi.MessageSenderChat -> a.chatId == b.chatId
        else -> false
    }

    fun toggleMute() {
        val s = _state.value ?: return
        if (s.muted && !s.canUnmute) return
        val m = !s.muted
        if (handle != 0L) nativeGroupMute(handle, m)
        s.participants.firstOrNull { it.isCurrentUser }?.let { me -> td.post(TdApi.ToggleGroupCallParticipantIsMuted(s.call.id, me.participantId, m)) {} }
        _state.value = s.copy(muted = m)
    }

    fun toggleSpeaker() { val s = _state.value ?: return; setSpeaker(!s.speaker); _state.value = s.copy(speaker = !s.speaker) }

    private fun setSpeaker(on: Boolean) = runCatching {
        if (Build.VERSION.SDK_INT >= 31) {
            if (on) audio.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }?.let { audio.setCommunicationDevice(it) } else audio.clearCommunicationDevice()
        } else @Suppress("DEPRECATION") { audio.isSpeakerphoneOn = on }
    }

    fun setVolume(p: TdApi.GroupCallParticipant, v: Double) { if (handle != 0L && p.audioSourceId != 0) nativeGroupVolume(handle, p.audioSourceId, v) }

    fun leave() {
        val s = _state.value
        if (s != null && s.call.id != 0) td.post(TdApi.LeaveGroupCall(s.call.id)) {}
        teardown(keepError = false)
    }

    /** Video chatni hamma uchun tugatadi (faqat boshqaruvchi). */
    fun end() {
        val s = _state.value ?: return
        td.post(TdApi.EndGroupCall(s.call.id)) {}
        teardown(keepError = false)
    }

    private fun teardown(keepError: Boolean) {
        updates?.cancel(); updates = null
        if (handle != 0L) { val h = handle; handle = 0; runCatching { nativeGroupStop(h) } }
        runCatching { if (Build.VERSION.SDK_INT >= 31) audio.clearCommunicationDevice() else @Suppress("DEPRECATION") { audio.isSpeakerphoneOn = false }; audio.mode = AudioManager.MODE_NORMAL }
        GroupCallService.stop(MessaApp.instance)
        if (!keepError) _state.value = null
        else scope.launch { kotlinx.coroutines.delay(2500); if (_state.value?.error != null) _state.value = null }
    }

    companion object {
        val instance by lazy { GroupCalls() }
    }
}

/** Guruh qo'ng'irog'i davomida jarayonni tirik saqlaydi (mikrofon foreground servisi). */
class GroupCallService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_LEAVE) { GroupCalls.instance.leave(); stopSelf(); return START_NOT_STICKY }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, t(R.string.video_chat), NotificationManager.IMPORTANCE_LOW))
        fun post(s: GroupUi) {
            val type = if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL else 0
            runCatching { ServiceCompat.startForeground(this, ID, build(s), type) }
        }
        GroupCalls.instance.state.value?.let(::post)
        if (job == null) job = scope.launch { GroupCalls.instance.state.collect { s -> if (s == null) stopSelf() else post(s) } }
        return START_NOT_STICKY
    }

    private fun build(s: GroupUi): Notification {
        val title = MessaApp.instance.store.chats[s.chatId]?.title.orEmpty()
        val open = PendingIntent.getActivity(this, 11, Intent(this, MainActivity::class.java).setAction(ACTION_OPEN).putExtra("chatId", s.chatId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        val leave = PendingIntent.getService(this, 12, Intent(this, GroupCallService::class.java).setAction(ACTION_LEAVE), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CH).setSmallIcon(R.drawable.ic_groups).setOngoing(true).setContentIntent(open)
            .setContentTitle(t(R.string.video_chat)).setContentText(title + if (s.muted) " · " + t(R.string.muted) else "")
            .setCategory(NotificationCompat.CATEGORY_CALL).addAction(0, t(R.string.leave), leave).build()
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    private fun CoroutineScope.cancel() = (coroutineContext[Job])?.cancel()

    companion object {
        private const val CH = "group_calls"
        private const val ID = 7702
        const val ACTION_OPEN = "group_call_open"
        const val ACTION_LEAVE = "group_call_leave"
        fun start(c: Context) = runCatching { ContextCompat.startForegroundService(c, Intent(c, GroupCallService::class.java)) }
        fun stop(c: Context) = runCatching { c.stopService(Intent(c, GroupCallService::class.java)) }
    }
}
