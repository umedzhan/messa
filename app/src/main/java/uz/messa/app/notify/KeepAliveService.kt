package uz.messa.app.notify

import uz.messa.app.i18n.t
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import uz.messa.app.MainActivity
import uz.messa.app.R

/** Firebase'siz xabar olish uchun TDLib ulanishini ushlab turadi (sozlamalarda o'chiriladi). */
class KeepAliveService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = NotificationCompat.Builder(this, Notifier.CH_SVC).setSmallIcon(R.drawable.ic_send_fill).setContentTitle(t(R.string.messa_connected))
            .setContentText(t(R.string.waiting_for_new_messages)).setOngoing(true).setSilent(true)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build()
        try {
            ServiceCompat.startForeground(this, 1, n, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING else 0)
        } catch (e: Exception) { Log.w("KeepAlive", e); stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    companion object {
        fun set(context: Context, on: Boolean) {
            val i = Intent(context, KeepAliveService::class.java)
            runCatching { if (on) ContextCompat.startForegroundService(context, i) else context.stopService(i) }
        }
    }
}
