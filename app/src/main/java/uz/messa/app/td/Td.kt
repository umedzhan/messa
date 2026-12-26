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

    // ---- Bir nechta hisob: har biri o'z baza papkasida, bir vaqtda bittasi faol ----
    private val accPrefs = context.getSharedPreferences("accounts", Context.MODE_PRIVATE)
    /** Hisob raqamlari va saqlangan ko'rinish ma'lumoti (ism, telefon). */
    data class Account(val index: Int, val name: String, val phone: String, val userId: Long)
    private val _accounts = MutableStateFlow(loadAccounts())
    val accounts = _accounts.asStateFlow()
    private val _current = MutableStateFlow(accPrefs.getInt("current", 0))
    val current = _current.asStateFlow()
    @Volatile private var switchTo: Int? = null
    @Volatile private var loggingOut = false

    private fun loadAccounts(): List<Account> = (accPrefs.getString("list", "0") ?: "0").split(',').filter { it.isNotEmpty() }.map { it.toInt() }.map { i ->
        Account(i, accPrefs.getString("name$i", "").orEmpty(), accPrefs.getString("phone$i", "").orEmpty(), accPrefs.getLong("uid$i", 0))
    }
    private fun saveAccounts(l: List<Int>) { accPrefs.edit().putString("list", l.joinToString(",")).commit(); _accounts.value = loadAccounts() }

    /** Faol hisob foydalanuvchisi ma'lumotini ro'yxat uchun eslab qolish. */
    private fun remember(u: TdApi.User) {
        val i = _current.value
        accPrefs.edit().putString("name$i", "${u.firstName} ${u.lastName}".trim()).putString("phone$i", u.phoneNumber).putLong("uid$i", u.id).apply()
        _accounts.value = loadAccounts()
    }

    fun addAccount() {
        val l = _accounts.value.map { it.index }
        val next = (l.maxOrNull() ?: 0) + 1
        saveAccounts(l + next)
        switch(next)
    }

    fun switch(index: Int) {
        if (index == _current.value || client == null) return
        switchTo = index
        post(TdApi.Close())
    }

    /** Kirilmagan (qo'shilayotgan) hisobni bekor qilish. */
    fun cancelAdding() {
        val cur = _current.value
        val other = _accounts.value.map { it.index }.firstOrNull { it != cur } ?: return
        saveAccounts(_accounts.value.map { it.index } - cur)
        switchTo = other; dropAfterClose = cur
        post(TdApi.Close())
    }
    @Volatile private var dropAfterClose: Int? = null

    private fun dbDir(i: Int) = File(context.filesDir, if (i == 0) "td" else "td_$i")
    private fun mediaDir(i: Int) = File(context.filesDir, if (i == 0) "media" else "media_$i")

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
                // Faqat kirilgan hisobdan chiqish hisobni o'chiradi (QR rejimidagi LogOut emas)
                is TdApi.AuthorizationStateLoggingOut -> loggingOut = _auth.value is TdApi.AuthorizationStateReady
                is TdApi.AuthorizationStateClosed -> {
                    store.clear()
                    val cur = _current.value
                    var next = switchTo
                    if (loggingOut) {
                        // Chiqilgan hisob ro'yxatdan olinadi, boshqasi bo'lsa unga o'tiladi
                        uz.messa.app.security.DbKey.forget(context, cur)
                        val rest = _accounts.value.map { it.index } - cur
                        if (rest.isNotEmpty()) { saveAccounts(rest); next = rest.first(); dbDir(cur).deleteRecursively(); mediaDir(cur).deleteRecursively() }
                        accPrefs.edit().remove("name$cur").remove("phone$cur").remove("uid$cur").apply()
                    }
                    dropAfterClose?.let { d -> dbDir(d).deleteRecursively(); mediaDir(d).deleteRecursively(); uz.messa.app.security.DbKey.forget(context, d); dropAfterClose = null }
                    loggingOut = false; switchTo = null
                    if (next != null) { _current.value = next; accPrefs.edit().putInt("current", next).commit() }
                    _accounts.value = loadAccounts()
                    create()
                    return
                }
                is TdApi.AuthorizationStateReady, is TdApi.AuthorizationStateWaitPhoneNumber -> encryptIfNeeded()
                else -> Unit
            }
            _auth.value = obj.authorizationState
        }
        store.apply(obj)
        uz.messa.app.ui.extra.EditHistory.onUpdate(obj)
        if (obj is TdApi.UpdateUser && obj.user.id == store.selfId) remember(obj.user)
        if (obj is TdApi.UpdateOption && obj.name == "my_id") store.me?.let(::remember)
        _updates.tryEmit(obj)
    }

    @Volatile private var keyRetry = false

    private fun sendParameters() {
        val acc = _current.value
        val dir = dbDir(acc).apply { mkdirs() }
        val enc = uz.messa.app.security.DbKey.applied(context, acc)
        val key = if (enc) uz.messa.app.security.DbKey.get(context, acc) ?: ByteArray(0) else ByteArray(0)
        post(
            TdApi.SetTdlibParameters(
                false, dir.path, mediaDir(acc).path,
                key, true, true, true, true, apiId, apiHash,
                Locale.getDefault().toLanguageTag(), "${Build.MANUFACTURER} ${Build.MODEL}",
                "Android ${Build.VERSION.RELEASE}", uz.messa.app.BuildConfig.VERSION_NAME,
            ),
        ) {
            if (it is TdApi.Error) {
                // Kalit mos kelmadi (shifrlash yarim yo'lda uzilgan bo'lishi mumkin): ikkinchi variant bilan qayta urinish.
                // Baza hech qachon o'chirilmaydi.
                if (it.code == 401 && !keyRetry) { keyRetry = true; uz.messa.app.security.DbKey.setApplied(context, acc, !enc); sendParameters() }
                else _authError.value = it.message
            } else keyRetry = false
        }
        // TDLib bildirishnoma guruhlari faqat shu parametr > 0 bo'lganda keladi
        post(TdApi.SetOption("notification_group_count_max", TdApi.OptionValueInteger(20)))
        post(TdApi.SetOption("notification_group_size_max", TdApi.OptionValueInteger(8)))
    }

    /** Eski (shifrlanmagan) baza Keystore kaliti bilan shifrlanadi; bir marta. */
    private fun encryptIfNeeded() {
        val acc = _current.value
        if (uz.messa.app.security.DbKey.applied(context, acc)) return
        val key = uz.messa.app.security.DbKey.get(context, acc) ?: return
        post(TdApi.SetDatabaseEncryptionKey(key)) { if (it is TdApi.Ok && _current.value == acc) uz.messa.app.security.DbKey.setApplied(context, acc, true) }
    }

    private val _authError = MutableStateFlow<String?>(null)
    val authError = _authError.asStateFlow()

    /** Faqat ekran testlari uchun: TDLib ishlamayotganda soxta javob. */
    @androidx.annotation.VisibleForTesting internal var stub: ((TdApi.Function<*>) -> TdApi.Object?)? = null

    fun post(fn: TdApi.Function<*>, cb: ((TdApi.Object) -> Unit)? = null) {
        val c = client
        if (c == null) cb?.invoke(stub?.invoke(fn) ?: TdApi.Error(400, "TDLib ishga tushmagan"))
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
