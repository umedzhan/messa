package uz.messa.app

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.data.Prefs
import uz.messa.app.notify.Notifier
import uz.messa.app.td.Store
import uz.messa.app.td.Td
import uz.messa.app.ui.media.AudioPlayer

class MessaApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    lateinit var store: Store; private set
    lateinit var td: Td; private set
    lateinit var prefs: Prefs; private set
    lateinit var audio: AudioPlayer; private set
    lateinit var notifier: Notifier; private set
    lateinit var live: uz.messa.app.location.LiveLocation; private set
    lateinit var calls: uz.messa.app.calls.CallManager; private set
    /** Mini-ilova "switch inline" so'rovi: yozish maydoniga qo'yiladi. */
    val botInline = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    /** Ochiladigan stiker to'plami (xabardagi stiker yoki t.me/addstickers havolasi). */
    /** t.me/nft havolasidan ochilgan sovg'a. */
    val nft = kotlinx.coroutines.flow.MutableStateFlow<org.drinkless.tdlib.TdApi.UpgradedGift?>(null)
    val stickerSet = kotlinx.coroutines.flow.MutableStateFlow<uz.messa.app.ui.chat.SetRequest?>(null)

    override fun onCreate() {
        super.onCreate()
        instance = this
        uz.messa.app.i18n.L.init(this)
        store = Store()
        td = Td(this, store)
        prefs = Prefs(this, scope)
        audio = AudioPlayer(this)
        notifier = Notifier(this)
        live = uz.messa.app.location.LiveLocation(this, td, scope)
        calls = uz.messa.app.calls.CallManager(this, td, scope)
        scope.launch {
            val s = prefs.settings.first { it.loaded }
            startTd(if (ApiKeys.id != 0) ApiKeys.id else s.apiId, ApiKeys.hash.ifEmpty { s.apiHash })
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(notifier)
        notifier.start(scope)
        watchNetwork()
        // Oldingi ishga tushirishdan qolgan faol jonli joylashuvlar
        scope.launch { store.myId.first { it != 0L }; delay(3000); live.start() }
    }

    /** Tez-tez keladigan yangilanishlar UI'ni har kadrda qayta chizdirmasligi uchun. */
    val uiRevision by lazy { store.revision.transform { emit(it); delay(200) }.stateIn(scope, SharingStarted.Eagerly, 0L) }

    private fun watchNetwork() = getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { td.post(TdApi.SetNetworkType(TdApi.NetworkTypeOther())) {} }
        override fun onLost(network: Network) { td.post(TdApi.SetNetworkType(TdApi.NetworkTypeNone())) {} }
    })

    fun startTd(id: Int, hash: String) { if (id != 0 && hash.isNotEmpty()) td.start(id, hash) }

    companion object { lateinit var instance: MessaApp; private set }
}

val Context.messa: MessaApp get() = applicationContext as MessaApp
