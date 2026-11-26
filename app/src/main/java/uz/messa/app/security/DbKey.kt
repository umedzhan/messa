package uz.messa.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * TDLib bazasi kaliti: tasodifiy 32 bayt, Android Keystore'dagi AES-GCM kalit bilan shifrlanib saqlanadi.
 * Keystore kaliti qurilmadan chiqmaydi, shuning uchun baza fayllari nusxalansa ham ochilmaydi.
 */
object DbKey {
    private const val ALIAS = "messa_db"
    private fun prefs(c: Context) = c.getSharedPreferences("dbkey", Context.MODE_PRIVATE)

    private fun master(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }

    /** Hisob [account] uchun kalit; yo'q bo'lsa yaratiladi. Xato bo'lsa null (shifrlashsiz ishlaydi). */
    fun get(c: Context, account: Int): ByteArray? = runCatching {
        val p = prefs(c)
        val stored = p.getString("k$account", null)
        if (stored != null) {
            val raw = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, master(), GCMParameterSpec(128, raw, 0, 12)) }
            cipher.doFinal(raw, 12, raw.size - 12)
        } else {
            val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, master()) }
            val out = cipher.iv + cipher.doFinal(key)
            p.edit().putString("k$account", Base64.encodeToString(out, Base64.NO_WRAP)).commit()
            key
        }
    }.getOrNull()

    /** Baza shu kalit bilan shifrlanganmi. */
    fun applied(c: Context, account: Int) = prefs(c).getBoolean("on$account", false)
    fun setApplied(c: Context, account: Int, v: Boolean) = prefs(c).edit().putBoolean("on$account", v).commit()
    fun forget(c: Context, account: Int) = prefs(c).edit().remove("k$account").remove("on$account").commit()
}
