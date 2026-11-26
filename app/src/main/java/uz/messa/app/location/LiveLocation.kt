package uz.messa.app.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.td.Td

/**
 * Jonli joylashuv: yuborilgan jonli xabarlar (chat, xabar, tugash vaqti) eslab qolinadi va
 * muddati tugaguncha joylashuv o'zgarganda yangilanadi. Ro'yxat qayta ishga tushirishda saqlanadi.
 */
class LiveLocation(private val context: Context, private val td: Td, private val scope: CoroutineScope) {
    private data class Item(val chatId: Long, var messageId: Long, val until: Long)
    private val items = mutableListOf<Item>()
    private val prefs by lazy { context.getSharedPreferences("live_location", Context.MODE_PRIVATE) }
    private var job: Job? = null
    @Volatile private var last: Location? = null
    private val lm by lazy { context.getSystemService(LocationManager::class.java) }
    private val listener = LocationListener { last = it }

    init {
        prefs.getString("items", "")!!.split(';').filter { it.isNotEmpty() }.forEach { s ->
            val p = s.split(','); if (p.size == 3) items += Item(p[0].toLong(), p[1].toLong(), p[2].toLong())
        }
        // Vaqtinchalik id serverdagi id ga almashadi
        scope.launch {
            td.updates.collect { u ->
                if (u is TdApi.UpdateMessageSendSucceeded && u.message.content is TdApi.MessageLiveLocation) synchronized(items) {
                    items.firstOrNull { it.chatId == u.message.chatId && it.messageId == u.oldMessageId }?.let { it.messageId = u.message.id; save() }
                }
            }
        }
    }

    private fun save() = prefs.edit().putString("items", items.joinToString(";") { "${it.chatId},${it.messageId},${it.until}" }).apply()

    fun track(m: TdApi.Message, period: Int) {
        synchronized(items) { items += Item(m.chatId, m.id, System.currentTimeMillis() / 1000 + period); save() }
        start()
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (job?.isActive == true || synchronized(items) { items.isEmpty() }) return
        runCatching {
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter { lm.isProviderEnabled(it) }.forEach {
                lm.requestLocationUpdates(it, 15_000L, 10f, listener, Looper.getMainLooper())
            }
        }
        job = scope.launch {
            var sent: Location? = null
            while (true) {
                val now = System.currentTimeMillis() / 1000
                val active = synchronized(items) { items.removeAll { it.until <= now }; save(); items.toList() }
                if (active.isEmpty()) break
                val l = last
                if (l != null && (sent == null || sent.distanceTo(l) > 15f || l.time - sent.time > 120_000)) {
                    active.forEach { m ->
                        val r = td.tryOrNull(TdApi.EditMessageLiveLocation(m.chatId, m.messageId, null, TdApi.LiveLocation(TdApi.Location(l.latitude, l.longitude, l.accuracy.toDouble()), 0, if (l.hasBearing()) l.bearing.toInt().coerceIn(1, 360) else 0, 0)))
                        // Foydalanuvchi boshqa joydan to'xtatgan bo'lsa
                        if (r == null || (r.content as? TdApi.MessageLiveLocation)?.expiresIn == 0) synchronized(items) { items.remove(m); save() }
                    }
                    sent = l
                }
                delay(30_000)
            }
            runCatching { lm.removeUpdates(listener) }
        }
    }

    fun stop(chatId: Long, messageId: Long) {
        synchronized(items) { items.removeAll { it.chatId == chatId && it.messageId == messageId }; save() }
        td.post(TdApi.EditMessageLiveLocation(chatId, messageId, null, null))
    }
}
