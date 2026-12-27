package uz.messa.app.ui.emoji

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.MessaApp
import uz.messa.app.td.caption
import uz.messa.app.td.preview
import uz.messa.app.ui.media.StickerView

@Immutable
data class EmojiSpan(val offset: Int, val length: Int, val id: Long) { val end get() = offset + length }

fun TdApi.FormattedText?.spans(): List<EmojiSpan> = this?.entities.orEmpty().mapNotNull { e -> (e.type as? TdApi.TextEntityTypeCustomEmoji)?.let { EmojiSpan(e.offset, e.length, it.customEmojiId) } }

/** Bir kadrda so'ralgan barcha id'lar bitta so'rovga yig'iladi (TDLib chegarasi 200). */
object CustomEmojis {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val cache = mutableStateMapOf<Long, TdApi.Sticker>()
    private val asked = HashSet<Long>()
    private val queue = LinkedHashSet<Long>()
    private var pending = false

    fun request(id: Long) {
        if (id == 0L || id in cache || !asked.add(id)) return
        queue += id
        if (pending) return
        pending = true
        scope.launch {
            delay(40)
            pending = false
            while (queue.isNotEmpty()) {
                val part = queue.take(200); queue.removeAll(part.toSet())
                val r = MessaApp.instance.td.tryOrNull(TdApi.GetCustomEmojiStickers(part.toLongArray()))
                if (r == null) asked.removeAll(part.toSet())
                else {
                    r.stickers.forEach { s -> (s.fullType as? TdApi.StickerFullTypeCustomEmoji)?.let { cache[it.customEmojiId] = s } }
                    android.util.Log.i("CEmoji", "so'raldi ${part.size}, keldi ${r.stickers.size}: " + r.stickers.groupBy { it.format.javaClass.simpleName.removePrefix("StickerFormat") + (if (it.thumbnail == null) "-thumbsiz" else "") }.mapValues { it.value.size })
                }
            }
        }
    }
}

/** Lenta aylantirilayotganda jonli emojilar to'xtatiladi. */
val LocalEmojiAnimate = androidx.compose.runtime.compositionLocalOf { true }

@Composable
fun CustomEmoji(id: Long, modifier: Modifier, color: Color = LocalContentColor.current, animate: Boolean = true) {
    val play = animate && LocalEmojiAnimate.current
    val s = CustomEmojis.cache[id]
    LaunchedEffect(id) { CustomEmojis.request(id) }
    if (s == null) { Spacer(modifier); return }
    // Fon rangli emojilar uchun ham avval matnli belgisi
    val repaint = (s.fullType as? TdApi.StickerFullTypeCustomEmoji)?.needsRepainting == true
    StickerView(s, modifier, play, tint = if (repaint) color else null, px = 100)
}

fun emojiKey(id: Long) = "ce:$id"

/** Matn o'rniga qo'yiladigan jonli emojilar; juda ko'p bo'lsa harakatsiz. */
@Composable
fun emojiContent(ids: Collection<Long>, color: Color): Map<String, InlineTextContent> {
    val set = ids.toSet()
    val c = color.takeOrElse { LocalContentColor.current }
    return remember(set, c) { set.associate { id -> emojiKey(id) to InlineTextContent(Placeholder(1.3.em, 1.3.em, PlaceholderVerticalAlign.TextCenter)) { CustomEmoji(id, Modifier.fillMaxSize(), c, set.size <= 24) } } }
}

/** [spans] joylarini inline emoji bilan almashtirib qo'shadi; belgilar soni o'zgarmaydi. */
fun AnnotatedString.Builder.appendWithEmoji(text: String, spans: List<EmojiSpan>) {
    var p = 0
    for (s in spans.sortedBy { it.offset }) {
        if (s.offset < p || s.length <= 0 || s.end > text.length) continue
        append(text.substring(p, s.offset))
        appendInlineContent(emojiKey(s.id), text.substring(s.offset, s.end))
        p = s.end
    }
    append(text.substring(p))
}

@Composable
fun EmojiText(text: String, spans: List<EmojiSpan>, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current, color: Color = Color.Unspecified, maxLines: Int = Int.MAX_VALUE, prefix: AnnotatedString? = null) {
    val t = remember(text, spans, prefix) { buildAnnotatedString { if (prefix != null) append(prefix); appendWithEmoji(text, spans) } }
    Text(t, modifier, color, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis, inlineContent = emojiContent(spans.map { it.id }, color))
}

@Composable
fun EmojiText(t: TdApi.FormattedText, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current, color: Color = Color.Unspecified, maxLines: Int = Int.MAX_VALUE) =
    EmojiText(t.text, remember(t) { t.spans() }, modifier, style, color, maxLines)

/** Bir qatorli ko'rinish: izoh matn oxirida turgani uchun ofset siljitiladi. */
fun uz.messa.app.td.Store.previewSpans(c: TdApi.MessageContent?): Pair<String, List<EmojiSpan>> {
    val p = preview(c).replace('\n', ' ')
    val cap = c?.caption() ?: return p to emptyList()
    val shift = p.length - cap.text.length
    return p to if (shift < 0) emptyList() else cap.spans().map { it.copy(offset = it.offset + shift) }
}

@Composable
fun PreviewText(c: TdApi.MessageContent?, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodySmall, maxLines: Int = 1, empty: String = "") {
    val (t, s) = remember(c) { MessaApp.instance.store.previewSpans(c) }
    EmojiText(t.ifEmpty { empty }, if (t.isEmpty()) emptyList() else s, modifier, style, maxLines = maxLines)
}

/** Muddati o'tgan status ko'rsatilmaydi. */
fun TdApi.EmojiStatus?.active(): TdApi.EmojiStatus? = this?.takeIf { it.expirationDate == 0 || it.expirationDate > System.currentTimeMillis() / 1000 }

fun TdApi.EmojiStatus?.emojiId(): Long = when (val t = active()?.type) { is TdApi.EmojiStatusTypeCustomEmoji -> t.customEmojiId; is TdApi.EmojiStatusTypeUpgradedGift -> t.modelCustomEmojiId; else -> 0 }

@Composable
fun StatusEmoji(id: Long, modifier: Modifier, color: Color = MaterialTheme.colorScheme.primary) { if (id != 0L) Box(modifier) { CustomEmoji(id, Modifier.fillMaxSize(), color) } }
