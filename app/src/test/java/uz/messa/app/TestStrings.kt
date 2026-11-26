package uz.messa.app

import uz.messa.app.i18n.L
import java.io.File

/** JVM testlarida Android resurslari yo'q: [L.lookup] values/strings.xml'dan o'qiydi. */
object TestStrings {
    fun install(dir: String = "values") {
        val xml = File("src/main/res/$dir/strings.xml").readText()
        val map = Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""").findAll(xml).associate { it.groupValues[1] to it.groupValues[2].replace("\\'", "'").replace("\\\"", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&") }
        val ids = R.string::class.java.fields.associate { it.getInt(null) to it.name }
        L.lookup = { id, a -> val s = map.getValue(ids.getValue(id)); if (a.isEmpty()) s else String.format(s, *a) }
    }
}
