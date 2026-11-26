package uz.messa.app.i18n

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import java.util.Locale

/** Ilova tili: "" - tizim tili, aks holda "uz", "tg", "en". Resurslarda standart (values/) - o'zbekcha (yangi lotin). */
object L {
    val languages = listOf("" to null, "uz" to "Özbekça", "tg" to "Тоҷикӣ", "en" to "English")
    @Volatile var res: Resources? = null
    /** Faqat JVM testlari uchun: Android resurslarisiz satr qaytaradi. */
    @Volatile var lookup: ((Int, Array<out Any?>) -> String)? = null

    // Activity yaratilishidan oldin kerak, shuning uchun DataStore emas - sinxron SharedPreferences
    fun lang(c: Context): String = c.getSharedPreferences("lang", Context.MODE_PRIVATE).getString("lang", "").orEmpty()

    fun wrap(base: Context): Context {
        val tag = lang(base)
        if (tag.isEmpty()) return base
        val conf = Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
        return base.createConfigurationContext(conf)
    }

    fun init(app: Context) { res = wrap(app).resources }

    fun set(app: Context, tag: String) {
        app.getSharedPreferences("lang", Context.MODE_PRIVATE).edit().putString("lang", tag).commit()
        init(app)
    }
}

fun t(@StringRes id: Int, vararg a: Any?): String {
    L.lookup?.let { return it(id, a) }
    val r = L.res ?: uz.messa.app.MessaApp.instance.resources
    return if (a.isEmpty()) r.getString(id) else r.getString(id, *a)
}
