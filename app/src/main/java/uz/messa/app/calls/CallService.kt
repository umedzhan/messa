package uz.messa.app.calls

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.MainActivity
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa

/** Qo'ng'iroq davomida ilova jarayonini tirik saqlaydi va tizim qo'ng'iroq bildirishnomasini ko'rsatadi. */
class CallService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = messa
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, t(R.string.calls), NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); enableVibration(false) })
        fun post(s: CallUi?) {
            val n = build(s ?: return)
            val active = s.call.state !is TdApi.CallStatePending || s.call.isOutgoing
            // Mikrofon turi faqat suhbat boshlanganda (fondan mikrofonli xizmat taqiqlangan)
            val type = if (active && Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or (if (s.video) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA else 0)
                else if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL else 0
            runCatching { ServiceCompat.startForeground(this, ID, n, type) }.onFailure { runCatching { ServiceCompat.startForeground(this, ID, n, if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL else 0) } }
        }
        post(app.calls.state.value)
        if (job == null) job = scope.launch { app.calls.state.collect { s -> if (s == null) stopSelf() else post(s) } }
        return START_NOT_STICKY
    }

    private fun build(s: CallUi): Notification {
        val app = messa
        val u = app.store.users[s.call.userId]
        val name = u?.let { "${it.firstName} ${it.lastName}".trim() }.orEmpty().ifEmpty { "Telegram" }
        val person = Person.Builder().setName(name).setImportant(true).build()
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java).setAction(ACTION_OPEN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        val hang = PendingIntent.getBroadcast(this, 2, Intent(this, CallReceiver::class.java).setAction(ACTION_HANGUP), PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(this, CH).setSmallIcon(R.drawable.ic_call).setOngoing(true).setContentIntent(open).setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        val incoming = !s.call.isOutgoing && s.call.state is TdApi.CallStatePending
        if (incoming) {
            val answer = PendingIntent.getActivity(this, 3, Intent(this, MainActivity::class.java).setAction(ACTION_ACCEPT).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
            b.setStyle(NotificationCompat.CallStyle.forIncomingCall(person, hang, answer).setIsVideo(s.call.isVideo)).setFullScreenIntent(open, true).setContentText(if (s.call.isVideo) t(R.string.incoming_video_call) else t(R.string.incoming_call))
        } else {
            b.setStyle(NotificationCompat.CallStyle.forOngoingCall(person, hang)).setContentText(callStatus(s))
            if (s.startedAt > 0) b.setUsesChronometer(true).setWhen(s.startedAt)
        }
        return b.build()
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    companion object {
        const val CH = "calls"
        const val ID = 77
        const val ACTION_OPEN = "call_open"
        const val ACTION_ACCEPT = "call_accept"
        const val ACTION_HANGUP = "call_hangup"
        fun start(c: Context) = runCatching { ContextCompat.startForegroundService(c, Intent(c, CallService::class.java)) }
        fun stop(c: Context) = runCatching { c.stopService(Intent(c, CallService::class.java)) }
    }
}

class CallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == CallService.ACTION_HANGUP) context.messa.calls.hangup()
    }
}

/** Holat matni (bildirishnoma va ekran uchun). */
fun callStatus(s: CallUi): String = when {
    s.error != null -> t(R.string.call_failed)
    s.call.state is TdApi.CallStateDiscarded -> when ((s.call.state as TdApi.CallStateDiscarded).reason) {
        is TdApi.CallDiscardReasonDeclined -> t(R.string.call_declined)
        is TdApi.CallDiscardReasonMissed -> if (s.call.isOutgoing) t(R.string.call_no_answer) else t(R.string.call_missed)
        is TdApi.CallDiscardReasonDisconnected -> t(R.string.call_disconnected)
        else -> t(R.string.call_ended)
    }
    s.call.state is TdApi.CallStateHangingUp -> t(R.string.call_ended)
    s.call.state is TdApi.CallStatePending -> if (!s.call.isOutgoing) t(R.string.incoming_call) else if ((s.call.state as TdApi.CallStatePending).isReceived) t(R.string.call_ringing) else t(R.string.call_requesting)
    s.call.state is TdApi.CallStateExchangingKeys -> t(R.string.call_exchanging_keys)
    s.voip == TgCalls.STATE_RECONNECTING -> t(R.string.call_reconnecting)
    s.voip == TgCalls.STATE_ESTABLISHED -> t(R.string.call_in_progress)
    else -> t(R.string.call_connecting)
}
