package uz.messa.app

/** Yig'ishda XOR niqob bilan yashirilgan Telegram API kalitlari. */
object ApiKeys {
    val id: Int get() = BuildConfig.TG_API_ID_X xor BuildConfig.TG_API_ID_M
    val hash: String by lazy {
        val x = unhex(BuildConfig.TG_API_HASH_X); val m = unhex(BuildConfig.TG_API_HASH_M)
        String(ByteArray(x.size) { (x[it].toInt() xor m[it % m.size].toInt()).toByte() })
    }
    private fun unhex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}
