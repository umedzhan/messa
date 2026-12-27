package uz.messa.app.ui.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import uz.messa.app.ui.common.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.TdException
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.TdImage
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.media.StickerView

/** Stiker to'plami so'rovi: id yoki nom (t.me/addstickers/...) bo'yicha. */
sealed interface SetRequest { data class Id(val id: Long) : SetRequest; data class Name(val name: String) : SetRequest }

/** Ilova bo'ylab ochiladigan to'plam oynasi (MessaNav'da). */
@Composable
fun StickerSetHost() {
    val app = LocalContext.current.messa
    val nft by app.nft.collectAsState()
    nft?.let { g -> uz.messa.app.ui.bot.GiftSheet(remember(g) { uz.messa.app.ui.bot.GiftInfo(null, g) }) { app.nft.value = null } }
    val req by app.stickerSet.collectAsState()
    req?.let { r -> StickerSetSheet(r, null) { app.stickerSet.value = null } }
}

/** To'plam: ko'rib chiqish, qo'shish/olib tashlash; [send] berilsa stikerni yuborish ham mumkin. */
@Composable
fun StickerSetSheet(req: SetRequest, send: ((TdApi.Sticker) -> Unit)?, close: () -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    val set by produceState<TdApi.StickerSet?>(null, req, version) {
        value = when (req) { is SetRequest.Id -> app.td.tryOrNull(TdApi.GetStickerSet(req.id)); is SetRequest.Name -> app.td.tryOrNull(TdApi.SearchStickerSet(req.name, false)) }
        if (value == null) { context.toast(t(R.string.sticker_set_not_found)); close() }
    }
    ModalBottomSheet(close) {
        val s = set
        if (s == null) Box(Modifier.fillMaxWidth().height(280.dp), Alignment.Center) { LoadingIndicator() }
        else Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Text(s.title, Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.titleLargeEmphasized)
            Text(t(if (s.stickerType is TdApi.StickerTypeCustomEmoji) R.string.n_emoji else R.string.n_stickers, s.stickers.size), Modifier.padding(horizontal = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            val emoji = s.stickerType is TdApi.StickerTypeCustomEmoji
            LazyVerticalGrid(GridCells.Adaptive(if (emoji) 52.dp else 84.dp), Modifier.fillMaxWidth().height(380.dp).padding(horizontal = 12.dp, vertical = 8.dp)) {
                items(s.stickers.toList(), { it.sticker.id }) { st ->
                    Box(Modifier.aspectRatio(1f).clip(MaterialTheme.shapes.large).clickable(send != null) { send?.invoke(st); close() }.padding(6.dp)) {
                        StickerView(st, Modifier.fillMaxSize(), animate = true, tint = if (s.needsRepainting) MaterialTheme.colorScheme.primary else null, px = if (emoji) 100 else 256)
                    }
                }
            }
            val h = ButtonDefaults.MediumContainerHeight
            val installed = s.isInstalled && !s.isArchived
            val action: () -> Unit = {
                scope.launch {
                    try { app.td.send(TdApi.ChangeStickerSet(s.id, !installed, false)); context.toast(if (installed) t(R.string.sticker_set_removed) else t(R.string.sticker_set_added)); version++ } catch (e: TdException) { context.toast(e.message.orEmpty()) }
                }
            }
            if (installed) FilledTonalButton(action, ButtonDefaults.shapesFor(h), Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(h)) { Text(t(R.string.remove_sticker_set), style = ButtonDefaults.textStyleFor(h)) }
            else Button(action, ButtonDefaults.shapesFor(h), Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(h)) { Text(t(R.string.add_sticker_set, s.stickers.size), style = ButtonDefaults.textStyleFor(h)) }
        }
    }
}

/** Panel ichidagi qidiruv maydoni. */
@Composable
fun PanelSearch(q: String, hint: String, change: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Ic(R.drawable.ic_search, null, Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.weight(1f).padding(start = 10.dp)) {
            if (q.isEmpty()) Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            BasicTextField(q, change, Modifier.fillMaxWidth(), singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface), cursorBrush = SolidColor(MaterialTheme.colorScheme.primary))
        }
        if (q.isNotEmpty()) Box(Modifier.clip(CircleShape).clickable { change("") }) { Ic(R.drawable.ic_close, null, Modifier.size(20.dp)) }
    }
}

/** Stiker qidiruvi: emoji/kalit so'z bo'yicha stikerlar va mos to'plamlar; bo'sh bo'lsa - trenddagilar. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StickerSearch(q: String, model: ChatModel, openSet: (Long) -> Unit) {
    val app = LocalContext.current.messa
    val found by produceState<Pair<List<TdApi.Sticker>, List<TdApi.StickerSetInfo>>?>(null, q) {
        value = null
        delay(if (q.isEmpty()) 0 else 350)
        value = if (q.isBlank()) emptyList<TdApi.Sticker>() to app.td.tryOrNull(TdApi.GetTrendingStickerSets(TdApi.StickerTypeRegular(), 0, 30))?.sets?.toList().orEmpty()
        else {
            val emoji = q.codePointAt(0) > 0x2000
            val st = app.td.tryOrNull(TdApi.SearchStickers(TdApi.StickerTypeRegular(), if (emoji) q else "", if (emoji) "" else q, emptyArray(), 0, 60))?.stickers?.toList().orEmpty()
            st to app.td.tryOrNull(TdApi.SearchStickerSets(TdApi.StickerTypeRegular(), q))?.sets?.toList().orEmpty()
        }
    }
    val f = found
    if (f == null) Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingIndicator() }
    else LazyVerticalGrid(GridCells.Adaptive(76.dp), Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        items(f.first, { "s" + it.sticker.id }) { s ->
            Box(Modifier.aspectRatio(1f).clip(MaterialTheme.shapes.large).combinedClickable(onLongClick = { openSet(s.setId) }) { model.sendSticker(s) }.padding(6.dp)) { StickerView(s, Modifier.fillMaxSize(), animate = false) }
        }
        if (f.second.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Text(if (q.isBlank()) t(R.string.trending_stickers) else t(R.string.sticker_sets), Modifier.padding(8.dp), style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary) }
        f.second.forEach { set ->
            item(span = { GridItemSpan(maxLineSpan) }, key = "h" + set.id) {
                Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { openSet(set.id) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(set.title, style = MaterialTheme.typography.bodyLargeEmphasized, maxLines = 1)
                        Text(t(R.string.n_stickers, set.size), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (set.isInstalled) Ic(R.drawable.ic_check, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
            items(set.covers.take(5).toList(), { "c${set.id}_${it.sticker.id}" }) { s ->
                Box(Modifier.aspectRatio(1f).padding(6.dp).clickable { model.sendSticker(s) }) { StickerView(s, Modifier.fillMaxSize(), animate = false) }
            }
        }
    }
}

/** GIF qidiruvi @gif inline boti orqali. */
@Composable
fun GifSearch(q: String, model: ChatModel) {
    val app = LocalContext.current.messa
    val gifs by produceState<List<TdApi.Animation>?>(null, q) {
        value = null; delay(350)
        val bot = app.td.tryOrNull(TdApi.SearchPublicChat("gif"))?.let { app.store.user(it)?.id } ?: run { value = emptyList(); return@produceState }
        value = app.td.tryOrNull(TdApi.GetInlineQueryResults(bot, model.chatId, null, q, ""))?.results?.mapNotNull { (it as? TdApi.InlineQueryResultAnimation)?.animation }.orEmpty()
    }
    val g = gifs
    when {
        g == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingIndicator() }
        g.isEmpty() -> Box(Modifier.fillMaxSize(), Alignment.Center) { Text(t(R.string.not_found), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        else -> LazyVerticalGrid(GridCells.Adaptive(120.dp), Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items(g, { it.animation.id }) { x -> TdImage(x.thumbnail?.file?.takeIf { x.thumbnail?.format !is TdApi.ThumbnailFormatMpeg4 }, x.minithumbnail, Modifier.aspectRatio(1.2f).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceVariant).clickable { model.sendGif(x) }) }
        }
    }
}

/** Hamma reaksiyalar: oddiy emojilar va (Premium bo'lsa) custom emoji. */
@Composable
fun ReactionPickerSheet(m: TdApi.Message, model: ChatModel, close: () -> Unit) {
    val app = LocalContext.current.messa
    val premium = app.store.me?.isPremium == true
    var q by remember { mutableStateOf("") }
    val avail by produceState<TdApi.AvailableReactions?>(null, m.id) { value = app.td.tryOrNull(TdApi.GetMessageAvailableReactions(m.chatId, m.id, 16)) }
    val custom by produceState<List<TdApi.Sticker>>(emptyList(), avail?.allowCustomEmoji, q) {
        if (avail?.allowCustomEmoji != true || !premium) { value = emptyList(); return@produceState }
        delay(if (q.isEmpty()) 0 else 300)
        value = if (q.isBlank()) app.td.tryOrNull(TdApi.GetInstalledStickerSets(TdApi.StickerTypeCustomEmoji()))?.sets?.flatMap { it.covers.toList() }.orEmpty() +
            (app.td.tryOrNull(TdApi.GetInstalledStickerSets(TdApi.StickerTypeCustomEmoji()))?.sets?.take(6)?.mapNotNull { app.td.tryOrNull(TdApi.GetStickerSet(it.id))?.stickers?.toList() }?.flatten().orEmpty())
        else app.td.tryOrNull(TdApi.SearchStickers(TdApi.StickerTypeCustomEmoji(), if (q.codePointAt(0) > 0x2000) q else "", if (q.codePointAt(0) > 0x2000) "" else q, emptyArray(), 0, 100))?.stickers?.toList().orEmpty()
    }
    ModalBottomSheet(close) {
        val a = avail
        PanelSearch(q, t(R.string.search_emoji)) { q = it }
        if (a == null) Box(Modifier.fillMaxWidth().height(300.dp), Alignment.Center) { LoadingIndicator() }
        else LazyVerticalGrid(GridCells.Adaptive(48.dp), Modifier.fillMaxWidth().height(440.dp).padding(horizontal = 12.dp)) {
            val plain = (a.topReactions + a.recentReactions + a.popularReactions).distinctBy { r -> key(r.type) }
            if (q.isBlank()) items(plain, { "r" + key(it.type) }) { r ->
                val locked = r.needsPremium && !premium
                Box(Modifier.aspectRatio(1f).clip(MaterialTheme.shapes.medium).clickable(!locked) { close(); model.react(m, r.type) }.alpha(if (locked) .35f else 1f), Alignment.Center) { ReactionGlyph(r.type, 30) }
            }
            if (custom.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { Text(t(R.string.custom_emoji), Modifier.padding(8.dp), style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary) }
                items(custom.distinctBy { it.sticker.id }, { "c" + it.sticker.id }) { s ->
                    val id = (s.fullType as? TdApi.StickerFullTypeCustomEmoji)?.customEmojiId ?: 0L
                    Box(Modifier.aspectRatio(1f).clip(MaterialTheme.shapes.medium).clickable(id != 0L) { close(); model.react(m, TdApi.ReactionTypeCustomEmoji(id)) }.padding(6.dp)) {
                        StickerView(s, Modifier.fillMaxSize(), animate = false, tint = if ((s.fullType as? TdApi.StickerFullTypeCustomEmoji)?.needsRepainting == true) MaterialTheme.colorScheme.primary else null, px = 100)
                    }
                }
            } else if (a.allowCustomEmoji && !premium) item(span = { GridItemSpan(maxLineSpan) }) {
                Text(t(R.string.custom_reactions_premium), Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun key(t: TdApi.ReactionType) = when (t) { is TdApi.ReactionTypeEmoji -> t.emoji; is TdApi.ReactionTypeCustomEmoji -> t.customEmojiId.toString(); else -> "paid" }
