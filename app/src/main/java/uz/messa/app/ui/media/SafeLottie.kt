package uz.messa.app.ui.media

import android.util.JsonReader
import android.util.JsonToken
import org.json.JSONObject
import java.io.StringReader

/**
 * Lottie ichki kompozitsiya (ty = 0) ko'rsatgan qism faylda bor-yo'qligini tekshirmaydi: qism yo'q bo'lsa chizish paytida
 * NullPointerException, qism o'zini o'zi chaqirsa cheksiz takrorlanish bo'ladi va butun ilova yopiladi. Stikerni istalgan
 * odam yuborishi mumkin, shuning uchun yo'q qismlar o'rniga bo'sh qism qo'shiladi; o'zini chaqiradigan animatsiya ochilmaydi (null).
 */
fun safeLottie(json: String): String? {
    // Kalit - qism nomi ("" - asosiy qatlamlar), qiymat - u ishlatadigan qismlar (null - nomi yozilmagan)
    val uses = HashMap<String?, MutableList<String?>>()
    try {
        JsonReader(StringReader(json)).use { r ->
            r.isLenient = true
            r.each { k ->
                when (k) {
                    "layers" -> r.layers(uses.getOrPut("") { ArrayList() })
                    "assets" -> r.list {
                        var id: String? = null; val refs = ArrayList<String?>(); var image = false
                        r.each { a -> when (a) { "id" -> id = r.text(); "layers" -> r.layers(refs); "p" -> image = r.text() != null; else -> r.skipValue() } }
                        if (!image) uses[id] = refs
                    }
                    else -> r.skipValue()
                }
            }
        }
    } catch (_: Exception) { return json } // buzuq JSON'ni Lottie'ning o'zi rad etadi
    val missing = uses.values.flatten().toSet() - uses.keys
    val done = HashSet<String?>(); val path = HashSet<String?>()
    fun loops(id: String?): Boolean {
        if (id in done) return false
        if (!path.add(id)) return true
        val bad = uses[id].orEmpty().any(::loops)
        path -= id; done += id
        return bad
    }
    if (loops("")) return null
    if (missing.isEmpty()) return json
    val extra = missing.joinToString(",") { if (it == null) """{"layers":[]}""" else """{"id":${JSONObject.quote(it)},"layers":[]}""" }
    // Takroriy "assets" kaliti: Lottie ikkalasini ham o'qib, bitta ro'yxatga qo'shadi
    return json.replaceFirst("{", "{\"assets\":[" + extra + "],")
}

private inline fun JsonReader.each(f: (String) -> Unit) { beginObject(); while (hasNext()) f(nextName()); endObject() }
private inline fun JsonReader.list(f: () -> Unit) { beginArray(); while (hasNext()) f(); endArray() }
private fun JsonReader.text(): String? = if (peek() == JsonToken.STRING || peek() == JsonToken.NUMBER) nextString() else { skipValue(); null }

private fun JsonReader.layers(out: MutableList<String?>) = list {
    var type: String? = null; var ref: String? = null
    each { k -> when (k) { "ty" -> type = text(); "refId" -> ref = text(); else -> skipValue() } }
    if (type == "0") out += ref
}
