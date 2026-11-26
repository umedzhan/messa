package uz.messa.app.td

import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

class TdException(val code: Int, message: String) : Exception(message)

/**
 * TDLib bilan yagona aloqa nuqtasi. Yangilanishlar TDLib oqimida avval [Store]ga qo'llanadi,
 * keyin [updates] orqali tarqatiladi - shu sabab obunachilar doim yangilangan holatni ko'radi.
 */
class Td(private val context: Context, private val store: Store) {
    private val _auth = MutableStateFlow<TdApi.AuthorizationState?>(null)
    val auth = _auth.asStateFlow()

    private val _updates = MutableSharedFlow<TdApi.Object>(extraBufferCapacity = Int.MAX_VALUE)
    val updates = _updates.asSharedFlow()

    @Volatile private var client: Client? = null
    @Volatile private var apiId = 0
    @Volatile private var apiHash = ""

    fun start(apiId: Int, apiHash: String) {
        if (client != null) return
        this.apiId = apiId
        this.apiHash = apiHash
        loadLibs
        runCatching { Client.execute(TdApi.SetLogVerbosityLevel(1)) }
        create()
    }

    private fun create() {
        client = Client.create(::onUpdate, { Log.e(TAG, "update", it) }, { Log.e(TAG, "result", it) })
    }

    private fun onUpdate(obj: TdApi.Object) {
        if (obj is TdApi.UpdateAuthorizationState) {
            when (obj.authorizationState) {
                is TdApi.AuthorizationStateWaitTdlibParameters -> sendParameters()
                is TdApi.AuthorizationStateClosed -> {
                    store.clear()
                    create()
                    return
                }
                else -> Unit
            }
            _auth.value = obj.authorizationState
        }
        store.apply(obj)
        _updates.tryEmit(obj)
    }

    private fun sendParameters() {
        val dir = File(context.filesDir, "td").apply { mkdirs() }
        post(
            TdApi.SetTdlibParameters(
                false, dir.path, File(context.filesDir, "media").path,
                ByteArray(0), true, true, true, true, apiId, apiHash,
                Locale.getDefault().toLanguageTag(), "${Build.MANUFACTURER} ${Build.MODEL}",
                "Android ${Build.VERSION.RELEASE}", uz.messa.app.BuildConfig.VERSION_NAME,
            ),
        ) { if (it is TdApi.Error) _authError.value = it.message }
        // TDLib bildirishnoma guruhlari faqat shu parametr > 0 bo'lganda keladi
        post(TdApi.SetOption("notification_group_count_max", TdApi.OptionValueInteger(20)))
        post(TdApi.SetOption("notification_group_size_max", TdApi.OptionValueInteger(8)))
    }

    private val _authError = MutableStateFlow<String?>(null)
    val authError = _authError.asStateFlow()

    fun post(fn: TdApi.Function<*>, cb: ((TdApi.Object) -> Unit)? = null) {
        val c = client
        if (c == null) cb?.invoke(TdApi.Error(400, "TDLib ishga tushmagan"))
        else c.send(fn, { r ->
            if (r is TdApi.Error && cb == null && r.code != 404) Log.w(TAG, "${fn.javaClass.simpleName}: ${r.code} ${r.message}")
            cb?.invoke(r)
        })
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun <T : TdApi.Object> send(fn: TdApi.Function<T>): T = suspendCancellableCoroutine { k ->
        post(fn) { r ->
            if (!k.isActive) return@post
            if (r is TdApi.Error) k.resumeWith(Result.failure(TdException(r.code, r.message))) else k.resume(r as T)
        }
    }

    /** Xato bo'lsa null: foydalanuvchiga ko'rsatish shart bo'lmagan so'rovlar uchun. */
    suspend fun <T : TdApi.Object> tryOrNull(fn: TdApi.Function<T>): T? =
        try { send(fn) } catch (e: TdException) { Log.w(TAG, "${fn.javaClass.simpleName}: ${e.code} ${e.message}"); null }

    companion object {
        private const val TAG = "Td"
        private val loadLibs by lazy {
            listOf("c++_shared", "cryptox", "sslx", "tdjni").forEach(System::loadLibrary)
        }
    }
}
