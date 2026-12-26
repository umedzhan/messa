@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package uz.messa.app.ui.chat

import uz.messa.app.ui.common.mediaSize
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.text.font.FontFamily
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.copyText
import androidx.compose.ui.graphics.graphicsLayer
import uz.messa.app.i18n.t
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import org.drinkless.tdlib.TdApi
import uz.messa.app.MessaApp
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.Store
import uz.messa.app.td.Waveform
import uz.messa.app.td.caption
import uz.messa.app.td.name
import uz.messa.app.td.preview
import uz.messa.app.td.senderName
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.Link
import uz.messa.app.ui.common.RichColors
import uz.messa.app.ui.common.TdImage
import uz.messa.app.ui.common.UserAvatar
import uz.messa.app.ui.common.isEmojiOnly
import uz.messa.app.ui.common.path
import uz.messa.app.ui.common.progress
import uz.messa.app.ui.common.rememberTdFile
import uz.messa.app.ui.common.richText
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.common.total
import uz.messa.app.ui.emoji.CustomEmoji
import uz.messa.app.ui.emoji.EmojiSpan
import uz.messa.app.ui.emoji.EmojiText
import uz.messa.app.ui.emoji.emojiContent
import uz.messa.app.ui.emoji.previewSpans
import uz.messa.app.ui.emoji.spans
import uz.messa.app.ui.media.LoopVideo
import uz.messa.app.ui.media.rememberVideoPlayer
import uz.messa.app.ui.media.StickerView
import uz.messa.app.ui.media.Track
import uz.messa.app.ui.rich.RichActions
import uz.messa.app.ui.rich.RichMessageView
import uz.messa.app.ui.theme.LocalSettings
import uz.messa.app.ui.theme.accentText
import java.io.File

class BubbleActions(val model: ChatModel, val link: (Link) -> Unit, val openMedia: (TdApi.Message) -> Unit) {
    /** Qo'ng'iroq xabarini bosganda qayta qo'ng'iroq. */
    var callBack: ((Long) -> Unit)? = null
}

/** Fonsiz (pufaksiz) ko'rsatiladigan tur. */
/** Xabarning oxirgi qatori qayerda tugashi: vaqt shu qatorga sig'sa, alohida qator ochilmaydi. O'lchash paytida yoziladi. */
class Tail { var text = -1f; var reactions = -1 }
val LocalTail = androidx.compose.runtime.staticCompositionLocalOf<Tail?> { null }

/** Pufak tarkibi oddiy matn (yoki izoh) bilan tugaydimi - havola kartasi, kod va iqtibos bundan mustasno. */
private fun endsWithText(msgs: List<Msg>): Boolean {
    val c = msgs.last().m.content
    if (c is TdApi.MessageText && c.linkPreview != null && !c.linkPreview!!.showAboveText) return false
    val t = (if (msgs.size > 1) msgs.firstNotNullOfOrNull { x -> x.m.content.caption()?.takeIf { it.text.isNotEmpty() } } else c.caption()) ?: return false
    return c !is TdApi.MessagePaidMedia && t.text.isNotBlank() && t.entities.none(::isBlock)
}

/** Pufak: [content] ostida o'ng burchakda [meta] (vaqt, belgilar); oxirgi qatorda joy bo'lsa - o'sha qatorda. */
@Composable
fun TailLayout(msgs: List<Msg>, modifier: Modifier, meta: @Composable () -> Unit, content: @Composable () -> Unit) {
    val tail = remember { Tail() }
    val reactions = msgs.last().m.interactionInfo?.reactions?.reactions?.isNotEmpty() == true
    val text = !reactions && remember(msgs) { endsWithText(msgs) }
    androidx.compose.ui.layout.Layout({
        Column { androidx.compose.runtime.CompositionLocalProvider(LocalTail provides tail, content = content) }
        Box { meta() }
    }, modifier) { ms, cs ->
        val body = ms[0].measure(cs.copy(minHeight = 0))
        val m = ms[1].measure(androidx.compose.ui.unit.Constraints(maxWidth = cs.maxWidth))
        val end = when {
            reactions && tail.reactions >= 0 -> tail.reactions
            text && tail.text >= 0 -> kotlin.math.ceil(tail.text).toInt() + 12.dp.roundToPx()
            else -> -1
        }
        val inline = end >= 0 && end + m.width <= cs.maxWidth
        val w = maxOf(body.width, if (inline) end + m.width else m.width, cs.minWidth)
        val h = if (inline) maxOf(body.height, m.height) else body.height + m.height
        layout(w, h) { body.placeRelative(0, 0); m.placeRelative(w - m.width, h - m.height) }
    }
}

/**
 * O'z pufagi ichidagi ranglar: urg'u ranglari primaryContainer ustida o'qilmaydi (ayniqsa tungi rejimda),
 * shuning uchun havola, vaqt, tugma va belgilar pufak matni rangidan olinadi.
 */
fun ownBubble(c: androidx.compose.material3.ColorScheme): androidx.compose.material3.ColorScheme {
    val on = c.onPrimaryContainer
    return c.copy(
        primary = on, onPrimary = c.primaryContainer, secondary = on, tertiary = on, onTertiary = c.primaryContainer, onSurface = on, onSurfaceVariant = on.copy(alpha = .75f),
        surfaceContainerHighest = on.copy(alpha = .1f).compositeOver(c.primaryContainer), secondaryContainer = on.copy(alpha = .16f).compositeOver(c.primaryContainer), onSecondaryContainer = on,
    )
}

fun bare(c: TdApi.MessageContent): Boolean = c is TdApi.MessageSticker || c is TdApi.MessageAnimatedEmoji || c is TdApi.MessageVideoNote || c is TdApi.MessageDice ||
    c is TdApi.MessageText && c.linkPreview == null && isEmojiOnly(c.text.text) in 1..3

fun openFile(context: Context, path: String, mime: String?) {
    try {
        val uri = FileProvider.getUriForFile(context, "uz.messa.app.files", File(path))
        val type = mime?.ifEmpty { null } ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(File(path).extension.lowercase()) ?: "*/*"
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    } catch (e: ActivityNotFoundException) { context.toast(t(R.string.no_app_can_open_this_file)) } catch (e: IllegalArgumentException) { context.toast(t(R.string.couldn_t_open_the_file)) }
}

private val LATEX = setOf("latex", "tex", "math", "katex")

private fun isBlock(e: TdApi.TextEntity) = e.type is TdApi.TextEntityTypePre || e.type is TdApi.TextEntityTypePreCode || e.type is TdApi.TextEntityTypeBlockQuote || e.type is TdApi.TextEntityTypeExpandableBlockQuote

/** Bo'lak boshidagi va oxiridagi bo'sh qatorlarni olib tashlaydi (blok atrofidagi \n lar). */
private fun trimLines(t: TdApi.FormattedText): TdApi.FormattedText {
    var a = 0; var b = t.text.length
    while (a < b && t.text[a] == '\n') a++
    while (b > a && t.text[b - 1] == '\n') b--
    return if (a == 0 && b == t.text.length) t else sliceText(t, a, b)
}

/** Ichki matn: blok entity'lari olib tashlangan holda. */
private fun inlineOnly(t: TdApi.FormattedText) = TdApi.FormattedText(t.text, t.entities.filterNot(::isBlock).toTypedArray())

@Composable
fun FormattedTextView(t: TdApi.FormattedText, onLink: (Link) -> Unit, modifier: Modifier = Modifier, color: Color = Color.Unspecified, size: Int = 0) {
    // Kod bloklari, iqtiboslar va ```latex``` formulalari alohida blok bo'lib chiziladi; qolgani - oddiy matn
    val blocks = remember(t) {
        val out = ArrayList<TdApi.TextEntity>()
        t.entities.filter(::isBlock).sortedBy { it.offset }.forEach { e -> if (out.lastOrNull()?.let { e.offset < it.offset + it.length } != true) out += e }
        out
    }
    if (blocks.isEmpty()) { InlineText(t, onLink, modifier, color, size); return }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        var pos = 0
        val tc = if (color != Color.Unspecified) color else MaterialTheme.colorScheme.onSurface
        for (e in blocks) {
            if (e.offset > pos) trimLines(sliceText(t, pos, e.offset)).takeIf { it.text.isNotBlank() }?.let { InlineText(inlineOnly(it), onLink, color = color, size = size) }
            val part = sliceText(t, e.offset, e.offset + e.length)
            when (val k = e.type) {
                is TdApi.TextEntityTypePreCode -> if (k.language.lowercase() in LATEX) uz.messa.app.ui.rich.LatexBlock(part.text.trim(), tc, MaterialTheme.typography.bodyLarge.fontSize, MaterialTheme.typography.bodyLarge, Modifier.padding(vertical = 4.dp))
                    else CodeView(part.text.trim('\n'), k.language, tc)
                is TdApi.TextEntityTypePre -> CodeView(part.text.trim('\n'), "", tc)
                else -> QuoteView(inlineOnly(trimLines(part)), e.type is TdApi.TextEntityTypeExpandableBlockQuote, onLink, color, size)
            }
            pos = e.offset + e.length
        }
        if (pos < t.text.length) trimLines(sliceText(t, pos, t.text.length)).takeIf { it.text.isNotBlank() }?.let { InlineText(inlineOnly(it), onLink, color = color, size = size) }
    }
}

/** Kod bloki: til nomi, nusxalash tugmasi, monospace va gorizontal aylantirish. */
@Composable
private fun CodeView(code: String, language: String, tc: Color) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = tc.copy(alpha = .08f), contentColor = tc) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(language.ifEmpty { t(R.string.code_2) }, Modifier.weight(1f), style = MaterialTheme.typography.labelMediumEmphasized, color = c.primary)
                IcButton(R.drawable.ic_content_copy, t(R.string.copy), Modifier.size(36.dp), tint = tc.copy(alpha = .7f)) { context.copyText(code); context.toast(t(R.string.copied)) }
            }
            Text(code, Modifier.horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 10.dp), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium, softWrap = false)
        }
    }
}

/** Iqtibos: chap chiziq va fon; yig'iladigan iqtibos 3 qatordan keyin bosib ochiladi. */
@Composable
private fun QuoteView(t: TdApi.FormattedText, expandable: Boolean, onLink: (Link) -> Unit, color: Color, size: Int) {
    val c = MaterialTheme.colorScheme
    var open by remember(t) { mutableStateOf(!expandable) }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), color = c.primary.copy(alpha = .1f)) {
        Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min).then(if (expandable) Modifier.clickable { open = !open } else Modifier)) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(c.primary))
            Box(Modifier.weight(1f).padding(start = 10.dp, end = if (expandable) 30.dp else 10.dp, top = 6.dp, bottom = 6.dp).animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
                InlineText(t, onLink, if (open) Modifier else Modifier.heightIn(max = 72.dp).clipToBounds(), color, size)
            }
            if (expandable) Ic(R.drawable.ic_expand_more, null, Modifier.padding(top = 6.dp, end = 6.dp).size(20.dp).graphicsLayer { rotationZ = if (open) 180f else 0f }, c.primary)
        }
    }
}

@Composable
private fun InlineText(t: TdApi.FormattedText, onLink: (Link) -> Unit, modifier: Modifier = Modifier, color: Color = Color.Unspecified, size: Int = 0) {
    val c = MaterialTheme.colorScheme
    var revealed by remember(t) { mutableStateOf(false) }
    val s = LocalSettings.current
    val rich = remember(t, revealed, c) {
        // O'z pufagida havola rangi matn bilan bir xil - tagiga chiziladi
        richText(t, RichColors(c.primary, c.onSurface.copy(alpha = .08f), c.onSurfaceVariant.copy(alpha = .35f), c.onSurfaceVariant, c.primary == color), revealed) { if (it == Link.Spoiler) revealed = true else onLink(it) }
    }
    val st = MaterialTheme.typography.bodyLarge
    val ids = remember(t) { t.spans().map { it.id } }
    val tail = LocalTail.current
    Text(rich, modifier, onTextLayout = { l -> tail?.text = l.getLineRight(l.lineCount - 1) }, color = color, style = if (size > 0) st.copy(fontSize = size.sp, lineHeight = (size * 1.4f).sp) else st.copy(fontSize = st.fontSize * s.textScale, lineHeight = st.lineHeight * s.textScale), inlineContent = emojiContent(ids, color))
}

/** Matn bo'lagi: entity'lar siljitiladi va kesiladi. */
fun sliceText(t: TdApi.FormattedText, from: Int, to: Int): TdApi.FormattedText = TdApi.FormattedText(
    t.text.substring(from, to),
    t.entities.mapNotNull { e ->
        val s = maxOf(e.offset, from); val en = minOf(e.offset + e.length, to)
        if (en <= s) null else TdApi.TextEntity(s - from, en - s, e.type)
    }.toTypedArray(),
)

@Composable
fun ContentView(msgs: List<Msg>, a: BubbleActions, onText: Color) {
    val m = msgs.last().m
    if (msgs.size > 1) { AlbumView(msgs, a); CaptionView(msgs.firstNotNullOfOrNull { x -> x.m.content.caption()?.takeIf { it.text.isNotEmpty() } }, a, onText); return }
    when (val c = m.content) {
        is TdApi.MessageText -> {
            val n = if (c.linkPreview == null) isEmojiOnly(c.text.text) else 0
            if (n in 1..3) FormattedTextView(c.text, a.link, color = onText, size = when (n) { 1 -> 64; 2 -> 52; else -> 44 })
            else {
                val above = c.linkPreview?.showAboveText == true
                if (above) LinkPreviewView(c.linkPreview!!, a)
                FormattedTextView(c.text, a.link, Modifier.padding(horizontal = 12.dp), onText)
                if (!above) c.linkPreview?.let { LinkPreviewView(it, a) }
            }
        }
        is TdApi.MessagePhoto -> { MediaBox(m, c.photo.sizes.lastOrNull(), c.photo.minithumbnail, c.hasSpoiler || c.isSecret, a); CaptionView(c.caption, a, onText) }
        is TdApi.MessageVideo -> { VideoBox(m, c, a); CaptionView(c.caption, a, onText) }
        is TdApi.MessageAnimation -> { GifBox(m, c, a); CaptionView(c.caption, a, onText) }
        is TdApi.MessageSticker -> StickerView(c.sticker, Modifier.size(176.dp).clickable(c.sticker.setId != 0L) { MessaApp.instance.stickerSet.value = uz.messa.app.ui.chat.SetRequest.Id(c.sticker.setId) })
        is TdApi.MessageAnimatedEmoji -> c.animatedEmoji.sticker?.let { StickerView(it, Modifier.size(128.dp).clickable { MessaApp.instance.td.post(TdApi.ClickAnimatedEmojiMessage(m.chatId, m.id)) }) } ?: Text(c.emoji, fontSize = 64.sp, lineHeight = 76.sp)
        is TdApi.MessageDice -> Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(c.emoji, fontSize = 72.sp, lineHeight = 84.sp); if (c.value > 0) Text("${c.value}", style = MaterialTheme.typography.titleLargeEmphasized) }
        is TdApi.MessageVideoNote -> VideoNoteView(m, c, a)
        is TdApi.MessageVoiceNote -> { VoiceView(m, c, a); CaptionView(c.caption, a, onText) }
        is TdApi.MessageAudio -> { AudioView(m, c, a); CaptionView(c.caption, a, onText) }
        is TdApi.MessageDocument -> { DocumentView(c.document.document, c.document.fileName, c.document.mimeType, c.document.thumbnail?.file, c.document.minithumbnail); CaptionView(c.caption, a, onText) }
        is TdApi.MessageLocation -> PlaceView(c.location, t(R.string.location_2), null)
        is TdApi.MessageLiveLocation -> Column {
            val live = c.expiresIn > 0
            PlaceView(c.location.location, t(R.string.live_location), if (live) t(R.string.live_left, Fmt.duration(c.expiresIn)) else t(R.string.live_ended))
            if (live && m.isOutgoing) androidx.compose.material3.TextButton({ MessaApp.instance.live.stop(m.chatId, m.id) }, ButtonDefaults.shapes(), Modifier.padding(horizontal = 4.dp)) { Text(t(R.string.stop_sharing), color = MaterialTheme.colorScheme.error) }
        }
        is TdApi.MessageVenue -> PlaceView(c.venue.location, c.venue.title, c.venue.address)
        is TdApi.MessageContact -> ContactView(c.contact)
        is TdApi.MessagePoll -> PollView(m, c, a)
        is TdApi.MessageGiveaway -> uz.messa.app.ui.extra.GiveawayCard(m, c)
        is TdApi.MessageStory -> StoryCard(c)
        is TdApi.MessageRichMessage -> RichMessageView(m, c.message, RichActions(a.link) { t -> a.model.press(m, t) { x -> a.link(x) } }, onText)
        is TdApi.MessageInvoice -> uz.messa.app.ui.bot.InvoiceView(m, c) { inv -> a.model.botEvents.tryEmit(uz.messa.app.ui.bot.BotEvent.Pay(inv)) }
        is TdApi.MessageGift -> uz.messa.app.ui.bot.GiftMessageView(c, a.model.store.senderName(c.senderId ?: m.senderId))
        is TdApi.MessageChecklist -> Column(Modifier.padding(horizontal = 12.dp), Arrangement.spacedBy(6.dp)) {
            EmojiText(c.list.title, style = MaterialTheme.typography.titleMediumEmphasized)
            c.list.tasks.forEach { t -> Row(verticalAlignment = Alignment.CenterVertically) { Ic(if (t.completedBy != null) R.drawable.ic_check_circle_fill else R.drawable.ic_radio_button_unchecked, null, Modifier.size(20.dp), MaterialTheme.colorScheme.primary); EmojiText(t.text, Modifier.padding(start = 8.dp)) } }
        }
        is TdApi.MessageExpiredPhoto, is TdApi.MessageExpiredVideo, is TdApi.MessageExpiredVideoNote, is TdApi.MessageExpiredVoiceNote ->
            Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_hourglass_bottom, null, Modifier.size(20.dp)); Text(a.model.store.preview(c), Modifier.padding(start = 8.dp)) }
        is TdApi.MessageCall -> Row(Modifier.padding(horizontal = 12.dp).clickable(!c.isVideo) { (a.model.chat?.let { a.model.store.user(it) })?.let { u -> a.callBack?.invoke(u.id) } }, verticalAlignment = Alignment.CenterVertically) { Ic(if (c.isVideo) R.drawable.ic_videocam else R.drawable.ic_call, null, Modifier.size(24.dp), MaterialTheme.colorScheme.primary); Text(a.model.store.preview(c).removePrefix("📞 "), Modifier.padding(start = 8.dp)) }
        else -> Text(a.model.store.preview(c), Modifier.padding(horizontal = 12.dp), color = onText, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun CaptionView(t: TdApi.FormattedText?, a: BubbleActions, color: Color) { if (t != null && t.text.isNotEmpty()) FormattedTextView(t, a.link, Modifier.padding(horizontal = 12.dp).padding(top = 6.dp), color) }

private fun ratio(w: Int, h: Int) = if (w <= 0 || h <= 0) 1f else (w.toFloat() / h).coerceIn(.6f, 1.9f)

/** Yuklash/yuborish jarayoni: to'lqinli halqa ichida bekor qilish tugmasi. */
@Composable
fun FileProgress(f: TdApi.File, m: TdApi.Message?, modifier: Modifier = Modifier) {
    val app = LocalContext.current.messa
    val p by animateFloatAsState(f.progress, label = "file")
    Box(modifier.size(56.dp).background(MaterialTheme.colorScheme.surface.copy(alpha = .8f), CircleShape), Alignment.Center) {
        CircularWavyProgressIndicator({ p }, Modifier.size(50.dp))
        Box(
            Modifier.size(40.dp).clip(CircleShape).clickable {
                if (f.remote.isUploadingActive && m != null) app.td.post(TdApi.DeleteMessages(m.chatId, longArrayOf(m.id), true)) else app.td.post(TdApi.CancelDownloadFile(f.id, false))
            },
            Alignment.Center,
        ) { Ic(R.drawable.ic_close, t(R.string.cancel_2), Modifier.size(22.dp)) }
    }
}

val TdApi.File.busy: Boolean get() = local.isDownloadingActive || remote.isUploadingActive

@Composable
private fun MediaBox(m: TdApi.Message, size: TdApi.PhotoSize?, mini: TdApi.Minithumbnail?, spoiler: Boolean, a: BubbleActions, modifier: Modifier? = null) {
    if (size == null) return
    var hidden by remember(m.id) { mutableStateOf(spoiler) }
    // Avto-yuklash sozlamasi: chegaradan katta rasm bosilganda yuklanadi
    val auto = remember(size.photo.id) { m.isOutgoing || uz.messa.app.ui.extra.AutoDl.allow(uz.messa.app.ui.extra.AutoDl.Kind.Photo, size.photo.size.takeIf { it > 0 } ?: size.photo.expectedSize) }
    var manual by remember(m.id) { mutableStateOf(false) }
    val f = rememberTdFile(size.photo, download = auto || manual, priority = 24)
    val waiting = !auto && !manual && f?.path == null
    Box((modifier ?: Modifier.mediaSize(ratio(size.width, size.height), 420.dp)).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable { if (hidden) hidden = false else if (waiting) manual = true else a.openMedia(m) }, Alignment.Center) {
        TdImage(size.photo, mini, if (hidden) Modifier.fillMaxSize().blur(28.dp) else Modifier.fillMaxSize(), download = auto || manual, priority = 24)
        if (hidden) Ic(R.drawable.ic_visibility_off, t(R.string.show), Modifier.size(40.dp), Color.White)
        else if (f != null && f.busy) FileProgress(f, m)
        else if (waiting) Box(Modifier.size(52.dp).clip(CircleShape).background(Color.Black.copy(alpha = .5f)), Alignment.Center) { Ic(R.drawable.ic_download, t(R.string.download), Modifier.size(28.dp), Color.White) }
    }
}

@Composable
private fun VideoBox(m: TdApi.Message, c: TdApi.MessageVideo, a: BubbleActions, modifier: Modifier? = null) {
    val v = c.video
    val f = rememberTdFile(v.video, download = false)
    var hidden by remember(m.id) { mutableStateOf(c.hasSpoiler || c.isSecret) }
    Box((modifier ?: Modifier.mediaSize(ratio(v.width, v.height), 420.dp)).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable { if (hidden) hidden = false else a.openMedia(m) }, Alignment.Center) {
        val still = c.cover?.sizes?.lastOrNull()?.photo ?: v.thumbnail?.file
        TdImage(still, v.minithumbnail, if (hidden) Modifier.fillMaxSize().blur(28.dp) else Modifier.fillMaxSize())
        if (f != null && f.busy) FileProgress(f, m) else PlayBadge()
        MediaLabel("${Fmt.duration(v.duration)}${if (f?.path == null) " · ${Fmt.size(v.video.total)}" else ""}", Modifier.align(Alignment.TopStart))
    }
}

@Composable
fun PlayBadge() = Box(Modifier.size(56.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) { Ic(R.drawable.ic_play_arrow_fill, t(R.string.play), Modifier.size(32.dp), MaterialTheme.colorScheme.onPrimaryContainer) }

@Composable
private fun MediaLabel(t: String, modifier: Modifier) = Text(t, modifier.padding(8.dp).background(Color.Black.copy(alpha = .55f), CircleShape).padding(horizontal = 8.dp, vertical = 2.dp), color = Color.White, style = MaterialTheme.typography.labelSmallEmphasized)

@Composable
private fun GifBox(m: TdApi.Message, c: TdApi.MessageAnimation, a: BubbleActions) {
    val g = c.animation
    val auto = LocalSettings.current.autoplay
    var play by remember(m.id) { mutableStateOf(auto && (m.isOutgoing || uz.messa.app.ui.extra.AutoDl.allow(uz.messa.app.ui.extra.AutoDl.Kind.Video, g.animation.size.takeIf { it > 0 } ?: g.animation.expectedSize))) }
    val f = rememberTdFile(g.animation, download = play)
    Box(Modifier.mediaSize(ratio(g.width, g.height), 360.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable { if (!play) play = true else a.openMedia(m) }, Alignment.Center) {
        val path = f?.path
        if (path != null && play && g.mimeType.startsWith("video")) LoopVideo(path, Modifier.fillMaxSize())
        else TdImage(if (g.mimeType == "image/gif" && path != null) g.animation else g.thumbnail?.file?.takeIf { g.thumbnail?.format !is TdApi.ThumbnailFormatMpeg4 }, g.minithumbnail, Modifier.fillMaxSize())
        if (f != null && f.busy) FileProgress(f, m) else if (!play) PlayBadge()
        MediaLabel("GIF", Modifier.align(Alignment.TopStart))
    }
}

/** Chatda bir vaqtda faqat bitta dumaloq video ovoz bilan o'ynaydi. */
object NotePlayback { var current by mutableStateOf<String?>(null) }

@Composable
private fun VideoNoteView(m: TdApi.Message, c: TdApi.MessageVideoNote, a: BubbleActions) {
    val n = c.videoNote
    val key = "n${m.chatId}_${m.id}"
    val active = NotePlayback.current == key
    val f = rememberTdFile(n.video, priority = if (active) 32 else 16)
    val path = f?.path
    val size by androidx.compose.animation.core.animateDpAsState(if (active) 300.dp else 220.dp, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "note")
    val shape = uz.messa.app.ui.common.rememberMorph(MaterialShapes.Cookie12Sided, MaterialShapes.Circle, active)
    Box(Modifier.size(size), Alignment.Center) {
        Box(
            Modifier.size(size - 12.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant).clickable {
                if (active) NotePlayback.current = null else { NotePlayback.current = key; a.model.opened(m) }
            },
            Alignment.Center,
        ) {
            if (active && path != null) {
                val p = rememberVideoPlayer(path, loop = false, muted = false)
                var progress by remember { mutableStateOf(0f) }
                LaunchedEffect(p) {
                    while (true) {
                        if (p.duration > 0) progress = (p.currentPosition.toFloat() / p.duration).coerceIn(0f, 1f)
                        if (p.playbackState == androidx.media3.common.Player.STATE_ENDED) { NotePlayback.current = null; break }
                        kotlinx.coroutines.delay(50)
                    }
                }
                androidx.media3.ui.compose.ContentFrame(p, Modifier.fillMaxSize(), androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW, androidx.compose.ui.layout.ContentScale.Crop, shutter = {})
                androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (NotePlayback.current == key) NotePlayback.current = null } }
                CircularWavyProgressIndicator({ progress }, Modifier.size(size), color = MaterialTheme.colorScheme.primary, trackColor = Color.Transparent)
            } else if (path != null && LocalSettings.current.autoplay) LoopVideo(path, Modifier.fillMaxSize())
            else TdImage(n.thumbnail?.file, n.minithumbnail, Modifier.fillMaxSize())
            if (f != null && f.busy) FileProgress(f, m)
            if (!active) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).background(Color.Black.copy(alpha = .55f), CircleShape).padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Ic(if (c.isViewed || m.isOutgoing) R.drawable.ic_volume_off else R.drawable.ic_volume_up, null, Modifier.size(14.dp), Color.White)
                Text(Fmt.duration(n.duration), Modifier.padding(start = 4.dp), color = Color.White, style = MaterialTheme.typography.labelSmallEmphasized)
            }
        }
    }
}

@Composable
private fun AlbumView(msgs: List<Msg>, a: BubbleActions) {
    val media = msgs.filter { it.m.content is TdApi.MessagePhoto || it.m.content is TdApi.MessageVideo }
    if (media.isEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            msgs.forEach { x ->
                when (val c = x.m.content) {
                    is TdApi.MessageDocument -> DocumentView(c.document.document, c.document.fileName, c.document.mimeType, c.document.thumbnail?.file, c.document.minithumbnail)
                    is TdApi.MessageAudio -> AudioView(x.m, c, a)
                    else -> Text(a.model.store.preview(c), Modifier.padding(horizontal = 12.dp))
                }
            }
        }
        return
    }
    // 2 -> bitta qator; toq sonda birinchisi keng
    val rows = buildList {
        var l = media
        if (l.size % 2 == 1) { add(l.take(1)); l = l.drop(1) }
        addAll(if (media.size > 6) l.chunked(3).let { if (l.size % 3 == 0) it else l.chunked(2) } else l.chunked(2))
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        rows.forEach { r ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(3.dp)) {
                r.forEach { x ->
                    val mod = Modifier.weight(1f).aspectRatio(if (r.size == 1) 1.6f else 1f)
                    when (val c = x.m.content) {
                        is TdApi.MessagePhoto -> MediaBox(x.m, c.photo.sizes.lastOrNull(), c.photo.minithumbnail, c.hasSpoiler, a, mod)
                        is TdApi.MessageVideo -> VideoBox(x.m, c, a, mod)
                    }
                }
            }
        }
    }
}

@Composable
fun DocumentView(file: TdApi.File, name: String, mime: String, thumb: TdApi.File?, mini: TdApi.Minithumbnail?) {
    val app = LocalContext.current.messa
    val context = LocalContext.current
    val f = rememberTdFile(file, download = false) ?: return
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable {
            when { f.path != null -> openFile(context, f.path!!, mime); f.local.isDownloadingActive -> app.td.post(TdApi.CancelDownloadFile(f.id, false)); else -> app.td.post(TdApi.DownloadFile(f.id, 20, 0, 0, false)) }
        }.padding(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).clip(MaterialShapes.Cookie4Sided.toShape()).background(c.primary), Alignment.Center) {
            if (thumb != null) TdImage(thumb, mini, Modifier.fillMaxSize())
            if (f.busy) { val p by animateFloatAsState(f.progress, label = "doc"); CircularWavyProgressIndicator({ p }, Modifier.size(40.dp), color = c.onPrimary, trackColor = c.onPrimary.copy(alpha = .3f)) }
            else if (thumb == null || f.path == null) Ic(if (f.path != null) R.drawable.ic_draft else R.drawable.ic_download, null, tint = c.onPrimary)
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(name.ifEmpty { "fayl" }, style = MaterialTheme.typography.titleSmallEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (f.busy) "${Fmt.size((f.total * f.progress).toLong())} / ${Fmt.size(f.total)}" else Fmt.size(f.total), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
        }
    }
}

@Composable
private fun VoiceView(m: TdApi.Message, c: TdApi.MessageVoiceNote, a: BubbleActions) {
    val key = "v${m.chatId}_${m.id}"
    Column {
        VoiceCard(key, c.voiceNote, MessaApp.instance.store.senderName(m.senderId), !c.isListened && !m.isOutgoing, { a.model.voiceQueue(m.id) }) { if (!m.isOutgoing && !c.isListened) a.model.opened(m) }
        (c.voiceNote.speechRecognitionResult as? TdApi.SpeechRecognitionResultText)?.let { Text(it.text, Modifier.padding(horizontal = 12.dp, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
fun VoiceCard(key: String, v: TdApi.VoiceNote, title: String, dot: Boolean, queue: () -> List<Track> = { emptyList() }, onPlay: () -> Unit) {
    val app = LocalContext.current.messa
    val f = rememberTdFile(v.voice)
    val st by app.audio.state.collectAsState()
    val active = st.key == key
    val bars = remember(v) { Waveform.resample(Waveform.unpack(v.waveform), 36) }
    val col = MaterialTheme.colorScheme
    Row(Modifier.width(280.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilledIconButton({ val t = Track.of(v, key, title); app.audio.toggle(t, queue().ifEmpty { listOf(t) }); onPlay() }, IconButtonDefaults.shapes(), Modifier.size(48.dp)) {
            if (f != null && f.remote.isUploadingActive || active && st.buffering) CircularWavyProgressIndicator(Modifier.size(32.dp), color = col.onPrimary)
            else Ic(if (active && st.playing) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill, t(R.string.play))
        }
        Column(Modifier.padding(start = 10.dp).weight(1f)) {
            Canvas(Modifier.fillMaxWidth().height(32.dp).pointerInput(active) { detectTapGestures { o -> if (active) app.audio.seek(o.x / size.width) } }) {
                val w = size.width / bars.size
                bars.forEachIndexed { i, x ->
                    val h = (size.height * (x / 31f)).coerceAtLeast(4.dp.toPx())
                    val played = active && i / bars.size.toFloat() < st.position
                    drawRoundRect(if (played) col.primary else col.primary.copy(alpha = .35f), Offset(i * w, (size.height - h) / 2), Size(w * .62f, h), CornerRadius(w))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Fmt.duration(if (active) st.positionSec else v.duration), style = MaterialTheme.typography.labelMedium, color = col.onSurfaceVariant)
                if (dot) Box(Modifier.padding(start = 6.dp).size(7.dp).background(col.primary, CircleShape))
                Spacer(Modifier.weight(1f))
                if (active) Text("${st.speed.toString().removeSuffix(".0")}x", Modifier.clip(CircleShape).background(col.secondaryContainer).clickable { app.audio.cycleSpeed() }.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmallEmphasized, color = col.onSecondaryContainer)
            }
        }
    }
}

@Composable
private fun AudioView(m: TdApi.Message, c: TdApi.MessageAudio, a: BubbleActions) = AudioCard(Track.of(c.audio, "a${m.chatId}_${m.id}_")) { a.model.audioQueue() }

/** Yuklab bo'lmasdan ham ijro etiladi (oqimli). */
@Composable
fun AudioCard(t: Track, queue: () -> List<Track> = { emptyList() }) {
    val app = LocalContext.current.messa
    val f = rememberTdFile(t.file, download = false) ?: return
    val st by app.audio.state.collectAsState()
    val active = st.key == t.key
    val col = MaterialTheme.colorScheme
    Row(Modifier.width(300.dp).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(56.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(col.tertiaryContainer).clickable { app.audio.toggle(t, queue().ifEmpty { listOf(t) }) }, Alignment.Center) {
            t.cover?.let { TdImage(it, t.mini, Modifier.fillMaxSize()) }
            if (f.remote.isUploadingActive) { val p = f.progress; CircularWavyProgressIndicator({ p }, Modifier.size(40.dp)) }
            else if (active && st.buffering) CircularWavyProgressIndicator(Modifier.size(40.dp))
            else Box(if (t.cover != null) Modifier.size(34.dp).background(Color.Black.copy(alpha = .45f), CircleShape) else Modifier, Alignment.Center) { Ic(if (active && st.playing) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill, t(R.string.play), tint = if (t.cover != null) Color.White else col.onTertiaryContainer) }
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(t.title, style = MaterialTheme.typography.titleSmallEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (active) LinearWavyProgressIndicator({ st.position }, Modifier.fillMaxWidth().padding(vertical = 4.dp), amplitude = { if (st.playing) 1f else 0f })
            Text(listOf(t.artist, if (active) "${Fmt.duration(st.positionSec)} / ${Fmt.duration(t.duration)}" else Fmt.duration(t.duration), if (f.local.isDownloadingActive) "${(f.progress * 100).toInt()}%" else "").filter { it.isNotEmpty() }.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = col.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun PlaceView(l: TdApi.Location, title: String, address: String?) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${l.latitude},${l.longitude}?q=${l.latitude},${l.longitude}"))) }.onFailure { context.toast(t(R.string.no_maps_app_found)) }
        }.padding(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(MaterialShapes.Pill.toShape()).background(c.tertiaryContainer), Alignment.Center) { Ic(R.drawable.ic_location_on, null, tint = c.onTertiaryContainer) }
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmallEmphasized)
            Text(address?.ifEmpty { null } ?: "%.5f, %.5f".format(java.util.Locale.ROOT, l.latitude, l.longitude), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
        }
    }
}

@Composable
private fun ContactView(ct: TdApi.Contact) {
    val nav = LocalNav.current
    val app = LocalContext.current.messa
    Column(Modifier.padding(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            UserAvatar(app.store.users[ct.userId], 48.dp)
            Column(Modifier.padding(start = 12.dp)) {
                Text("${ct.firstName} ${ct.lastName}".trim(), style = MaterialTheme.typography.titleSmallEmphasized)
                Text("+${ct.phoneNumber.removePrefix("+")}", style = MaterialTheme.typography.labelMedium)
            }
        }
        if (ct.userId != 0L) FilledTonalButton({ app.td.post(TdApi.CreatePrivateChat(ct.userId, false)) { if (it is TdApi.Chat) android.os.Handler(android.os.Looper.getMainLooper()).post { nav.openChat(it.id) } } }, ButtonDefaults.shapes(), Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(t(R.string.write)) }
    }
}

@Composable
private fun PollView(m: TdApi.Message, c: TdApi.MessagePoll, a: BubbleActions) {
    val p = c.poll
    val col = MaterialTheme.colorScheme
    var picks by remember(p.id) { mutableStateOf(setOf<Int>()) }
    val voted = p.options.any { it.isChosen }
    val results = voted || p.isClosed
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.spacedBy(6.dp)) {
        EmojiText(p.question, style = MaterialTheme.typography.titleMediumEmphasized)
        Text((if (p.type is TdApi.PollTypeQuiz) t(R.string.quiz) else if (p.isAnonymous) t(R.string.anonymous_poll) else t(R.string.public_poll)) + if (p.isClosed) t(R.string.closed_2) else "", style = MaterialTheme.typography.labelMedium, color = col.onSurfaceVariant)
        p.options.forEachIndexed { i, o ->
            val f by animateFloatAsState(if (results) o.votePercentage / 100f else 0f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "poll")
            val correct = (p.type as? TdApi.PollTypeQuiz)?.correctOptionIds?.contains(i) == true
            Surface(
                { if (!results) { if (p.allowsMultipleAnswers) picks = if (i in picks) picks - i else picks + i else a.model.vote(m, listOf(i)) } else if (voted && p.allowsRevoting && !p.isClosed) a.model.vote(m, emptyList()) },
                shape = RoundedCornerShape(16.dp), color = if (o.isChosen || i in picks) col.secondaryContainer else col.surfaceContainerHighest.copy(alpha = .6f), modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (o.isChosen || i in picks || results && correct) Ic(R.drawable.ic_check_circle_fill, null, Modifier.size(20.dp).padding(end = 2.dp), if (results && o.isChosen && p.type is TdApi.PollTypeQuiz && !correct) col.error else col.primary)
                        EmojiText(o.text, Modifier.weight(1f).padding(start = 4.dp), MaterialTheme.typography.bodyMedium)
                        if (results) Text("${o.votePercentage}%", style = MaterialTheme.typography.labelLargeEmphasized)
                    }
                    if (results) LinearWavyProgressIndicator({ f.coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(top = 4.dp), color = if (o.isChosen) col.primary else col.secondary, waveSpeed = 0.dp)
                }
            }
        }
        if (!results && p.allowsMultipleAnswers) Button({ a.model.vote(m, picks.toList()); picks = emptySet() }, ButtonDefaults.shapes(), Modifier.fillMaxWidth(), enabled = picks.isNotEmpty()) { Text(t(R.string.vote)) }
        Text("${p.totalVoterCount} ovoz", style = MaterialTheme.typography.labelMedium, color = col.onSurfaceVariant)
    }
}

@Composable
private fun StoryCard(c: TdApi.MessageStory) {
    val nav = LocalNav.current
    val app = LocalContext.current.messa
    val story by produceState<TdApi.Story?>(null, c.storyId) { value = app.td.tryOrNull(TdApi.GetStory(c.storyPosterChatId, c.storyId, false)) }
    Box(Modifier.width(200.dp).aspectRatio(.6f).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable { nav.go(Route.StoryViewer(c.storyPosterChatId, listOf(c.storyId))) }, Alignment.Center) {
        when (val s = story?.content) {
            is TdApi.StoryContentPhoto -> TdImage(s.photo.sizes.lastOrNull()?.photo, s.photo.minithumbnail, Modifier.fillMaxSize())
            is TdApi.StoryContentVideo -> { TdImage(s.video.thumbnail?.file, s.video.minithumbnail, Modifier.fillMaxSize()); PlayBadge() }
            else -> Text(t(R.string.story_unavailable), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun LinkPreviewView(p: TdApi.LinkPreview, a: BubbleActions) {
    val c = MaterialTheme.colorScheme
    val photo = when (val t = p.type) {
        is TdApi.LinkPreviewTypePhoto -> t.photo
        is TdApi.LinkPreviewTypeArticle -> t.photo
        is TdApi.LinkPreviewTypeApp -> t.photo
        is TdApi.LinkPreviewTypeWebApp -> t.photo
        is TdApi.LinkPreviewTypeEmbeddedVideoPlayer -> t.thumbnail
        is TdApi.LinkPreviewTypeEmbeddedAudioPlayer -> t.thumbnail
        is TdApi.LinkPreviewTypeEmbeddedAnimationPlayer -> t.thumbnail
        is TdApi.LinkPreviewTypeVideo -> t.cover
        else -> null
    }
    val size = photo?.sizes?.lastOrNull()
    Surface({ a.link(Link.Url(p.url)) }, Modifier.padding(horizontal = 8.dp, vertical = 6.dp).fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = c.surfaceContainerHighest.copy(alpha = .55f)) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(c.primary))
            Column(Modifier.padding(10.dp).weight(1f)) {
                if (p.siteName.isNotEmpty()) Text(p.siteName, style = MaterialTheme.typography.labelLargeEmphasized, color = c.primary, maxLines = 1)
                if (p.title.isNotEmpty()) Text(p.title, style = MaterialTheme.typography.titleSmallEmphasized, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (p.description.text.isNotEmpty()) EmojiText(p.description, style = MaterialTheme.typography.bodyMedium, maxLines = 5)
                if (size != null && (p.showLargeMedia || p.hasLargeMedia)) TdImage(size.photo, photo.minithumbnail, Modifier.padding(top = 6.dp).fillMaxWidth().aspectRatio(ratio(size.width, size.height)).clip(RoundedCornerShape(12.dp)))
            }
            if (size != null && !(p.showLargeMedia || p.hasLargeMedia)) TdImage(size.photo, photo.minithumbnail, Modifier.padding(10.dp).size(56.dp).clip(RoundedCornerShape(12.dp)))
        }
    }
}

@Composable
fun ReactionGlyph(t: TdApi.ReactionType, size: Int = 18) {
    when (t) {
        is TdApi.ReactionTypeEmoji -> Text(t.emoji, fontSize = size.sp, lineHeight = (size + 4).sp)
        is TdApi.ReactionTypeCustomEmoji -> CustomEmoji(t.customEmojiId, Modifier.size((size + 4).dp))
        else -> Ic(R.drawable.ic_stars_2, null, Modifier.size((size + 4).dp), MaterialTheme.colorScheme.tertiary)
    }
}

@Composable
fun ReactionsRow(m: TdApi.Message, a: BubbleActions, modifier: Modifier = Modifier) {
    val list = m.interactionInfo?.reactions?.reactions.orEmpty()
    if (list.isEmpty()) return
    val c = MaterialTheme.colorScheme
    val tail = LocalTail.current
    val report = Modifier.layout { m, cs -> val p = m.measure(cs); tail?.reactions = p.width; layout(p.width, p.height) { p.place(0, 0) } }
    FlowRow(report.then(modifier), Arrangement.spacedBy(4.dp), Arrangement.spacedBy(4.dp)) {
        list.forEach { r ->
            val corner by animateFloatAsState(if (r.isChosen) 10f else 18f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "reaction")
            Surface({ a.model.react(m, r.type) }, shape = RoundedCornerShape(corner.coerceAtLeast(0f).dp), color = if (r.isChosen) c.primary else c.surfaceContainerHighest, contentColor = if (r.isChosen) c.onPrimary else c.onSurface) {
                Row(Modifier.padding(horizontal = 9.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    ReactionGlyph(r.type)
                    Text(Fmt.count(r.totalCount), Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelMediumEmphasized)
                }
            }
        }
    }
}

@Composable
fun ReplyBlock(title: String, text: String, color: Color, modifier: Modifier = Modifier, spans: List<EmojiSpan> = emptyList(), onClick: () -> Unit) {
    Surface(onClick, modifier, shape = RoundedCornerShape(12.dp), color = color.copy(alpha = .12f)) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(color))
            Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                Text(title, style = MaterialTheme.typography.labelLargeEmphasized, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                EmojiText(text, spans, style = MaterialTheme.typography.bodySmall, maxLines = 2)
            }
        }
    }
}

@Composable
fun ReplyView(m: TdApi.Message, a: BubbleActions, modifier: Modifier) {
    val app = LocalContext.current.messa
    val nav = LocalNav.current
    when (val r = m.replyTo) {
        is TdApi.MessageReplyToMessage -> {
            // Forum mavzusidagi "boshlovchi xabar"ga texnik javob ko'rsatilmaydi
            val local = remember(r.messageId) { a.model.message(r.messageId) }
            val src by produceState(local, r.messageId) { if (value == null && r.messageId != 0L) value = app.td.tryOrNull(TdApi.GetRepliedMessage(m.chatId, m.id)) }
            if (src?.content is TdApi.MessageForumTopicCreated) return
            val origin = r.origin
            val who = when {
                origin is TdApi.MessageOriginUser -> app.store.users[origin.senderUserId]?.name().orEmpty()
                origin is TdApi.MessageOriginHiddenUser -> origin.senderName
                origin is TdApi.MessageOriginChat -> app.store.chats[origin.senderChatId]?.title.orEmpty()
                origin is TdApi.MessageOriginChannel -> app.store.chats[origin.chatId]?.title.orEmpty()
                else -> app.store.senderName(src?.senderId)
            }
            val q = r.quote?.text
            val (pt, ps) = if (q != null) q.text to q.spans() else app.store.previewSpans(src?.content ?: r.content)
            ReplyBlock(who.ifEmpty { t(R.string.reply) }, pt.ifEmpty { t(R.string.message_unavailable) }, accentText(Store.senderId(src?.senderId)), modifier, ps) {
                if (r.chatId == m.chatId || r.chatId == 0L) { if (r.messageId != 0L) a.model.jump(r.messageId, true) } else nav.openChat(r.chatId, 0, r.messageId)
            }
        }
        is TdApi.MessageReplyToStory -> ReplyBlock(app.store.chats[r.storyPosterChatId]?.title.orEmpty(), t(R.string.story), MaterialTheme.colorScheme.tertiary, modifier) { nav.go(Route.StoryViewer(r.storyPosterChatId, listOf(r.storyId))) }
        else -> Unit
    }
}

@Composable
fun ForwardView(m: TdApi.Message, modifier: Modifier) {
    val f = m.forwardInfo ?: return
    val store = MessaApp.instance.store
    val nav = LocalNav.current
    val (name, target) = when (val o = f.origin) {
        is TdApi.MessageOriginUser -> store.users[o.senderUserId]?.name().orEmpty() to null
        is TdApi.MessageOriginHiddenUser -> o.senderName to null
        is TdApi.MessageOriginChat -> store.chats[o.senderChatId]?.title.orEmpty() to (o.senderChatId to 0L)
        is TdApi.MessageOriginChannel -> store.chats[o.chatId]?.title.orEmpty() to (o.chatId to o.messageId)
        else -> "" to null
    }
    Row(modifier.clip(CircleShape).clickable(target != null) { target?.let { nav.openChat(it.first, 0, it.second) } }, verticalAlignment = Alignment.CenterVertically) {
        Ic(R.drawable.ic_forward, null, Modifier.size(16.dp), MaterialTheme.colorScheme.tertiary)
        Text(name.ifEmpty { t(R.string.forwarded) }, Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelLargeEmphasized, color = MaterialTheme.colorScheme.tertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun InlineKeyboard(m: TdApi.Message, a: BubbleActions) {
    val k = m.replyMarkup as? TdApi.ReplyMarkupInlineKeyboard ?: return
    uz.messa.app.ui.bot.InlineRows(k.rows, Modifier.padding(top = 3.dp).widthIn(max = 340.dp)) { tp -> a.model.press(m, tp) { a.link(it) } }
}

@Composable
fun MetaRow(m: TdApi.Message, lastReadOutbox: Long, onImage: Boolean, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val tint = if (onImage) Color.White else c.onSurfaceVariant
    Row(if (onImage) modifier.background(Color.Black.copy(alpha = .5f), CircleShape).padding(horizontal = 7.dp, vertical = 2.dp) else modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (m.isPinned) Ic(R.drawable.ic_push_pin_fill, t(R.string.pinned), Modifier.size(13.dp), tint)
        if (m.selfDestructType != null || m.autoDeleteIn > 0) Ic(R.drawable.ic_timer, t(R.string.timer), Modifier.size(13.dp), tint)
        m.interactionInfo?.viewCount?.takeIf { it > 0 && m.isChannelPost }?.let { Ic(R.drawable.ic_visibility, null, Modifier.size(13.dp), tint); Text(Fmt.count(it), style = MaterialTheme.typography.labelSmall, color = tint) }
        if (m.authorSignature.isNotEmpty()) Text(m.authorSignature, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
        if (m.editDate > 0) Ic(R.drawable.ic_edit, t(R.string.edited_2), Modifier.size(12.dp).alpha(.8f), tint)
        Text(Fmt.time(m.date), style = MaterialTheme.typography.labelSmall, color = tint)
        if (m.isOutgoing && !m.isChannelPost) when {
            m.sendingState is TdApi.MessageSendingStatePending -> Ic(R.drawable.ic_schedule, t(R.string.sending), Modifier.size(14.dp), tint)
            m.sendingState is TdApi.MessageSendingStateFailed -> Ic(R.drawable.ic_error, t(R.string.not_sent), Modifier.size(15.dp), c.error)
            m.id <= lastReadOutbox -> Ic(R.drawable.ic_done_all, t(R.string.read), Modifier.size(15.dp), if (onImage) Color.White else c.primary)
            else -> Ic(R.drawable.ic_check, t(R.string.sent_2), Modifier.size(15.dp), tint)
        }
    }
}
