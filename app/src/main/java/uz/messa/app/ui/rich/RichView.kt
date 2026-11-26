package uz.messa.app.ui.rich

import uz.messa.app.i18n.t
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.TdException
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.chat.AudioCard
import uz.messa.app.ui.chat.DocumentView
import uz.messa.app.ui.chat.PlaceView
import uz.messa.app.ui.chat.PlayBadge
import uz.messa.app.ui.chat.VoiceCard
import uz.messa.app.ui.common.AvatarImage
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.Link
import uz.messa.app.ui.common.RichColors
import uz.messa.app.ui.common.TdImage
import uz.messa.app.ui.common.copyText
import uz.messa.app.ui.common.path
import uz.messa.app.ui.common.rememberTdFile
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.emoji.emojiContent
import uz.messa.app.ui.media.LoopVideo
import uz.messa.app.ui.media.Track
import uz.messa.app.ui.theme.LocalSettings

/** Blok amallari: havola va bot tugmalari. */
class RichActions(val link: (Link) -> Unit, val button: (TdApi.InlineKeyboardButtonType) -> Unit)

@Composable
fun RichMessageView(m: TdApi.Message, message: TdApi.RichMessage, a: RichActions, color: Color) {
    val td = LocalContext.current.messa.td
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var full by remember(m.id, message) { mutableStateOf<TdApi.RichMessage?>(null) }
    var busy by remember { mutableStateOf(false) }
    val shown = full ?: message
    Column(Modifier.fillMaxWidth().animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()), Arrangement.spacedBy(8.dp)) {
        shown.blocks.forEach { Block(it, a, color, 0) }
        if (!shown.isFull) FilledTonalButton({
            if (!busy) { busy = true; scope.launch { try { full = td.send(TdApi.GetFullRichMessage(m.chatId, m.id)) } catch (e: TdException) { context.toast(e.message.orEmpty()) }; busy = false } }
        }, ButtonDefaults.shapes(), Modifier.fillMaxWidth().padding(horizontal = 8.dp)) { if (busy) LoadingIndicator(Modifier.size(24.dp)) else Text(t(R.string.show_in_full)) }
    }
}

@Composable
fun RichTextView(t: TdApi.RichText?, a: RichActions, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, align: TextAlign? = null) {
    if (t == null) return
    val c = MaterialTheme.colorScheme
    val scale = LocalSettings.current.textScale
    var revealed by remember(t) { mutableStateOf(false) }
    val (text, maps) = remember(t, revealed, c) {
        val b = RichBuilder(RichColors(c.primary, c.onSurface.copy(alpha = .08f), c.onSurfaceVariant.copy(alpha = .35f), c.onSurfaceVariant), c.tertiaryContainer, c.primaryContainer, revealed, { if (it == Link.Spoiler) revealed = true else a.link(it) }, { a.button(it.type) })
        b.build(t) to Triple(b.emojis.toMap(), b.icons.toMap(), b.maths.toMap())
    }
    val emojis = maps.first
    val icons = maps.second
    val density = androidx.compose.ui.platform.LocalDensity.current
    val fontPx = with(density) { (style.fontSize * scale).toPx() }
    val mathColor = if (color != Color.Unspecified) color else c.onSurface
    val mathInline = remember(maps.third, fontPx, mathColor) { maps.third.mapValues { (_, src) ->
        val d = latexDrawable(src, fontPx, mathColor, false)
        if (d == null) androidx.compose.foundation.text.InlineTextContent(androidx.compose.ui.text.Placeholder((src.length * .55f).em, 1.2.em, androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter)) { Text(prettyMath(src), color = mathColor, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, maxLines = 1) }
        else androidx.compose.foundation.text.InlineTextContent(androidx.compose.ui.text.Placeholder((d.intrinsicWidth / fontPx).em, (d.intrinsicHeight / fontPx).coerceAtLeast(1f).em, androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter)) { DrawableBox(d) }
    } }
    if (text.isEmpty()) return
    val inline = emojiContent(emojis.values, color) + icons.mapValues { (_, ic) ->
        val w = if (ic.width > 0 && ic.height > 0) ic.width.toFloat() / ic.height else 1f
        androidx.compose.foundation.text.InlineTextContent(androidx.compose.ui.text.Placeholder((1.2f * w).em, 1.2.em, androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter)) { TdImage(ic.document.document, ic.document.minithumbnail, Modifier.fillMaxSize(), androidx.compose.ui.layout.ContentScale.Fit) }
    } + mathInline
    Text(text, modifier, color, style = style.copy(fontSize = style.fontSize * scale, lineHeight = style.lineHeight * scale), textAlign = align, inlineContent = inline)
}

@Composable
private fun Caption(c: TdApi.PageBlockCaption?, a: RichActions) {
    if (c == null) return
    val col = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.padding(horizontal = 12.dp)) {
        RichTextView(c.text, a, MaterialTheme.typography.bodySmall, Modifier.padding(top = 4.dp), col)
        RichTextView(c.credit, a, MaterialTheme.typography.labelSmall, color = col)
    }
}

@Composable
private fun Blocks(b: Array<TdApi.PageBlock>, a: RichActions, color: Color, depth: Int) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { b.forEach { Block(it, a, color, depth) } }

@Composable
fun Block(b: TdApi.PageBlock, a: RichActions, color: Color, depth: Int) {
    if (depth > 12) return
    val t = MaterialTheme.typography
    val c = MaterialTheme.colorScheme
    val pad = Modifier.padding(horizontal = if (depth == 0) 12.dp else 0.dp)
    val context = LocalContext.current
    when (b) {
        is TdApi.PageBlockTitle -> RichTextView(b.title, a, t.headlineMediumEmphasized, pad, color)
        is TdApi.PageBlockSubtitle -> RichTextView(b.subtitle, a, t.titleMedium, pad, c.onSurfaceVariant)
        is TdApi.PageBlockAuthorDate -> Row(pad) { RichTextView(b.author, a, t.labelLarge, color = c.onSurfaceVariant); if (b.publishDate > 0) Text("  ·  ${Fmt.day(b.publishDate)}", style = t.labelLarge, color = c.onSurfaceVariant) }
        is TdApi.PageBlockHeader -> RichTextView(b.header, a, t.headlineSmallEmphasized, pad, color)
        is TdApi.PageBlockSubheader -> RichTextView(b.subheader, a, t.titleLargeEmphasized, pad, color)
        is TdApi.PageBlockSectionHeading -> RichTextView(b.text, a, when (b.size) { 1 -> t.headlineMediumEmphasized; 2 -> t.headlineSmallEmphasized; 3 -> t.titleLargeEmphasized; 4 -> t.titleMediumEmphasized; 5 -> t.titleSmallEmphasized; else -> t.labelLargeEmphasized }, pad.padding(top = if (b.size < 4) 4.dp else 0.dp), color)
        is TdApi.PageBlockKicker -> RichTextView(b.kicker, a, t.labelLargeEmphasized, pad, c.primary)
        is TdApi.PageBlockParagraph -> RichTextView(b.text, a, t.bodyLarge, pad, color)
        is TdApi.PageBlockFooter -> RichTextView(b.footer, a, t.bodySmall, pad, c.onSurfaceVariant)
        is TdApi.PageBlockThinking -> Thinking(b, a, pad)
        is TdApi.PageBlockDivider -> HorizontalDivider(pad.padding(vertical = 4.dp))
        is TdApi.PageBlockPreformatted -> CodeBlock(b, pad)
        is TdApi.PageBlockMathematicalExpression -> Surface({ context.copyText(b.expression) }, pad.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = c.surfaceContainerHighest.copy(alpha = .6f)) {
            LatexBlock(b.expression, if (color != Color.Unspecified) color else c.onSurface, t.titleMedium.fontSize, t.titleMedium, Modifier.padding(14.dp))
        }
        is TdApi.PageBlockList -> Column(pad, Arrangement.spacedBy(4.dp)) {
            b.items.forEach { i ->
                Row {
                    if (i.hasCheckbox) Ic(if (i.isChecked) R.drawable.ic_check_circle_fill else R.drawable.ic_radio_button_unchecked, null, Modifier.padding(top = 2.dp).size(20.dp), if (i.isChecked) c.primary else c.onSurfaceVariant)
                    else Text(i.label.ifEmpty { "•" }, Modifier.widthIn(min = 20.dp), color = c.primary, style = t.bodyLargeEmphasized)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) { Blocks(i.blocks, a, color, depth + 1) }
                }
            }
        }
        is TdApi.PageBlockBlockQuote -> Quote(pad, c.primary) { Blocks(b.blocks, a, color, depth + 1); RichTextView(b.credit, a, t.labelMedium, color = c.onSurfaceVariant) }
        is TdApi.PageBlockExpandableBlockQuote -> {
            var open by rememberSaveable { mutableStateOf(false) }
            Quote(pad.clip(RoundedCornerShape(12.dp)).clickable { open = !open }, c.primary) {
                Box(Modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()).heightIn(max = if (open) Dp.Infinity else 84.dp).clip(RoundedCornerShape(0.dp))) { Blocks(b.blocks, a, color, depth + 1) }
                Ic(if (open) R.drawable.ic_keyboard_arrow_up else R.drawable.ic_keyboard_arrow_down, if (open) t(R.string.collapse) else t(R.string.expand), Modifier.align(Alignment.End).size(20.dp), c.primary)
                RichTextView(b.credit, a, t.labelMedium, color = c.onSurfaceVariant)
            }
        }
        is TdApi.PageBlockPullQuote -> Column(pad.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            RichTextView(b.text, a, t.titleLargeEmphasized, color = c.tertiary, align = TextAlign.Center)
            RichTextView(b.credit, a, t.labelLarge, color = c.onSurfaceVariant, align = TextAlign.Center)
        }
        is TdApi.PageBlockPhoto -> { Photo(b.photo, b.hasSpoiler, b.url, a); Caption(b.caption, a) }
        is TdApi.PageBlockVideo -> { VideoTile(b.video, b.hasSpoiler); Caption(b.caption, a) }
        is TdApi.PageBlockAnimation -> { Gif(b.animation); Caption(b.caption, a) }
        is TdApi.PageBlockAudio -> { AudioCard(Track.of(b.audio, "r")); Caption(b.caption, a) }
        is TdApi.PageBlockVoiceNote -> { VoiceCard("r${b.voiceNote.voice.id}", b.voiceNote, t(R.string.voice_message_2), false) {}; Caption(b.caption, a) }
        is TdApi.PageBlockDocument -> { DocumentView(b.document.document, b.document.fileName, b.document.mimeType, b.document.thumbnail?.file, b.document.minithumbnail); Caption(b.caption, a) }
        is TdApi.PageBlockCover -> Block(b.cover, a, color, depth)
        is TdApi.PageBlockCollage -> {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { b.blocks.toList().chunked(2).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { r.forEach { MediaTile(it, a, Modifier.weight(1f).aspectRatio(if (r.size == 1) 1.6f else 1f)) } } } }
            Caption(b.caption, a)
        }
        is TdApi.PageBlockSlideshow -> {
            val st = rememberCarouselState { b.blocks.size }
            HorizontalMultiBrowseCarousel(st, 220.dp, Modifier.fillMaxWidth().height(220.dp), itemSpacing = 6.dp, contentPadding = PaddingValues(horizontal = 4.dp)) { i -> MediaTile(b.blocks[i], a, Modifier.fillMaxSize().maskClip(MaterialTheme.shapes.extraLarge)) }
            Caption(b.caption, a)
        }
        is TdApi.PageBlockTable -> Table(b, a, color, pad)
        is TdApi.PageBlockDetails -> {
            var open by rememberSaveable { mutableStateOf(b.isOpen) }
            val rot by animateFloatAsState(if (open) 180f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "details")
            Surface(pad.fillMaxWidth().let { it }, shape = RoundedCornerShape(16.dp), color = c.surfaceContainerHighest.copy(alpha = .5f)) {
                Column {
                    Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) { RichTextView(b.header, a, t.titleSmallEmphasized, Modifier.weight(1f), color); Ic(R.drawable.ic_keyboard_arrow_down, if (open) t(R.string.collapse) else t(R.string.expand), Modifier.rotate(rot)) }
                    AnimatedVisibility(open) { Box(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) { Blocks(b.blocks, a, color, depth + 1) } }
                }
            }
        }
        is TdApi.PageBlockEmbedded -> Surface({ a.link(Link.Url(b.url)) }, pad.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = c.surfaceContainerHighest.copy(alpha = .6f)) {
            Column {
                b.posterPhoto?.let { p -> Box(Modifier.fillMaxWidth().aspectRatio(16f / 9), Alignment.Center) { TdImage(p.sizes.lastOrNull()?.photo, p.minithumbnail, Modifier.fillMaxSize()); PlayBadge() } }
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_link, null, tint = c.primary); Text(b.url.ifEmpty { t(R.string.embedded_page) }, Modifier.padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        is TdApi.PageBlockEmbeddedPost -> Quote(pad, c.tertiary) {
            Text("${b.author}${if (b.date > 0) " · ${Fmt.day(b.date)}" else ""}", style = t.labelLargeEmphasized, color = c.tertiary)
            Blocks(b.blocks, a, color, depth + 1)
            if (b.url.isNotEmpty()) Text(t(R.string.open_source), Modifier.clickable { a.link(Link.Url(b.url)) }, color = c.primary, style = t.labelLarge)
        }
        is TdApi.PageBlockChatLink -> Surface({ a.link(Link.Mention(b.username)) }, pad.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = c.secondaryContainer) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                AvatarImage(b.photo?.small, b.photo?.minithumbnail, b.title, b.accentColorId.toLong(), 44.dp, MaterialShapes.Cookie9Sided.toShape())
                Column(Modifier.padding(start = 12.dp)) { Text(b.title, style = t.titleSmallEmphasized); Text("@${b.username}", style = t.labelMedium) }
            }
        }
        is TdApi.PageBlockRelatedArticles -> Column(pad, Arrangement.spacedBy(4.dp)) {
            RichTextView(b.header, a, t.titleMediumEmphasized, color = color)
            b.articles.forEach { x ->
                Surface({ a.link(Link.Url(x.url)) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = c.surfaceContainerHighest.copy(alpha = .6f)) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        x.photo?.let { p -> TdImage(p.sizes.firstOrNull()?.photo, p.minithumbnail, Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))); Spacer(Modifier.width(10.dp)) }
                        Column { Text(x.title, style = t.titleSmallEmphasized, maxLines = 2); Text(x.description, style = t.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
        is TdApi.PageBlockMap -> { PlaceView(b.location, t(R.string.location_2), null); Caption(b.caption, a) }
        is TdApi.PageBlockButtonRow -> Row(pad.fillMaxWidth(), Arrangement.spacedBy(6.dp, when (b.align) { is TdApi.PageBlockHorizontalAlignmentCenter -> Alignment.CenterHorizontally; is TdApi.PageBlockHorizontalAlignmentRight -> Alignment.End; else -> Alignment.Start })) { b.buttons.forEach { BlockButton(it, a, Modifier.weight(1f, false)) } }
        is TdApi.PageBlockAnchor -> Unit
        else -> Text(t(R.string.unsupported_block), pad, style = t.labelMedium, color = c.onSurfaceVariant)
    }
}

@Composable
private fun BlockButton(b: TdApi.InlineButton, a: RichActions, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val colors = when (b.style) {
        is TdApi.ButtonStylePrimary -> ButtonDefaults.buttonColors()
        is TdApi.ButtonStyleDanger -> ButtonDefaults.buttonColors(c.error, c.onError)
        is TdApi.ButtonStyleSuccess -> ButtonDefaults.buttonColors(c.tertiary, c.onTertiary)
        is TdApi.ButtonStyleLink -> ButtonDefaults.buttonColors(Color.Transparent, c.primary)
        else -> ButtonDefaults.filledTonalButtonColors()
    }
    Button({ a.button(b.type) }, ButtonDefaults.shapes(), modifier, enabled = b.type !is TdApi.InlineKeyboardButtonTypeDisabled, colors = colors) { RichTextView(b.text, a, MaterialTheme.typography.labelLarge, align = TextAlign.Center) }
}

@Composable
private fun Quote(modifier: Modifier, color: Color, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = color.copy(alpha = .1f)) {
        Row(Modifier.height(IntrinsicSize.Min)) { Box(Modifier.width(4.dp).fillMaxHeight().background(color)); Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp).weight(1f), Arrangement.spacedBy(4.dp), content = content) }
    }
}

@Composable
private fun Thinking(b: TdApi.PageBlockThinking, a: RichActions, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) { LoadingIndicator(Modifier.size(28.dp)); Spacer(Modifier.width(8.dp)); RichTextView(b.text, a, MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
private fun CodeBlock(b: TdApi.PageBlockPreformatted, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val code = remember(b) { b.text.plain() }
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = c.inverseSurface, contentColor = c.inverseOnSurface) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) { Text(b.language.ifEmpty { t(R.string.code_2) }, Modifier.weight(1f), style = MaterialTheme.typography.labelMediumEmphasized, color = c.inversePrimary); IcButton(R.drawable.ic_content_copy, t(R.string.copy), Modifier.size(40.dp), tint = c.inverseOnSurface) { context.copyText(code) } }
            Text(code, Modifier.horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, bottom = 12.dp), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium, softWrap = false)
        }
    }
}

private fun ratio(w: Int, h: Int) = if (w <= 0 || h <= 0) 1.4f else (w.toFloat() / h).coerceIn(.6f, 2.2f)

@Composable
private fun Photo(p: TdApi.Photo?, spoiler: Boolean, url: String, a: RichActions, modifier: Modifier? = null) {
    val nav = LocalNav.current
    val s = p?.sizes?.lastOrNull() ?: return
    var hidden by remember(p) { mutableStateOf(spoiler) }
    Box((modifier ?: Modifier.fillMaxWidth().heightIn(max = 420.dp).aspectRatio(ratio(s.width, s.height)).clip(RoundedCornerShape(16.dp))).background(MaterialTheme.colorScheme.surfaceVariant).clickable { if (hidden) hidden = false else if (url.isNotEmpty()) a.link(Link.Url(url)) else nav.go(Route.FileView(s.photo.id, false)) }, Alignment.Center) {
        TdImage(s.photo, p.minithumbnail, if (hidden) Modifier.fillMaxSize().blur(28.dp) else Modifier.fillMaxSize(), priority = 24)
        if (hidden) Ic(R.drawable.ic_visibility_off, t(R.string.show), Modifier.size(36.dp), Color.White)
    }
}

@Composable
private fun VideoTile(v: TdApi.Video?, spoiler: Boolean, modifier: Modifier? = null) {
    val nav = LocalNav.current
    if (v == null) return
    Box((modifier ?: Modifier.fillMaxWidth().heightIn(max = 420.dp).aspectRatio(ratio(v.width, v.height)).clip(RoundedCornerShape(16.dp))).background(MaterialTheme.colorScheme.surfaceVariant).clickable { nav.go(Route.FileView(v.video.id, true)) }, Alignment.Center) {
        TdImage(v.thumbnail?.file, v.minithumbnail, if (spoiler) Modifier.fillMaxSize().blur(28.dp) else Modifier.fillMaxSize())
        PlayBadge()
    }
}

@Composable
private fun Gif(g: TdApi.Animation?, modifier: Modifier? = null) {
    if (g == null) return
    val f = rememberTdFile(g.animation, LocalSettings.current.autoplay)
    val path = f?.path
    Box((modifier ?: Modifier.fillMaxWidth().heightIn(max = 360.dp).aspectRatio(ratio(g.width, g.height)).clip(RoundedCornerShape(16.dp))).background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (path != null && g.mimeType.startsWith("video")) LoopVideo(path, Modifier.fillMaxSize()) else TdImage(g.thumbnail?.file?.takeIf { g.thumbnail?.format !is TdApi.ThumbnailFormatMpeg4 }, g.minithumbnail, Modifier.fillMaxSize())
    }
}

@Composable
private fun MediaTile(b: TdApi.PageBlock, a: RichActions, modifier: Modifier) {
    when (b) {
        is TdApi.PageBlockPhoto -> Photo(b.photo, b.hasSpoiler, b.url, a, modifier)
        is TdApi.PageBlockVideo -> VideoTile(b.video, b.hasSpoiler, modifier)
        is TdApi.PageBlockAnimation -> Gif(b.animation, modifier)
        else -> Box(modifier) { Block(b, a, Color.Unspecified, 1) }
    }
}

/** Katak joylashuvi: colspan/rowspan hisobga olingan (qator, ustun). Sof funksiya - testda tekshiriladi. */
fun placeCells(rows: List<List<Pair<Int, Int>>>): Pair<List<Pair<Int, Int>>, Int> {
    val busy = HashSet<Pair<Int, Int>>()
    val pos = ArrayList<Pair<Int, Int>>()
    var cols = 0
    rows.forEachIndexed { r, cells ->
        var c = 0
        cells.forEach { (cs, rs) ->
            while ((r to c) in busy) c++
            pos += r to c
            for (y in r until minOf(rows.size, r + rs)) for (x in c until c + cs) busy += y to x
            c += cs
            cols = maxOf(cols, c)
        }
    }
    return pos to cols
}

@Composable
private fun Table(b: TdApi.PageBlockTable, a: RichActions, color: Color, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val t = MaterialTheme.typography
    val cells = remember(b) { b.cells.flatMap { it.toList() } }
    val (pos, cols) = remember(b) { placeCells(b.cells.map { r -> r.map { it.colspan.coerceAtLeast(1) to it.rowspan.coerceAtLeast(1) } }) }
    val rows = b.cells.size
    if (cells.isEmpty()) return
    Column(modifier) {
        RichTextView(b.caption, a, t.titleSmallEmphasized, Modifier.padding(bottom = 6.dp), color)
        Box(Modifier.clip(RoundedCornerShape(12.dp)).then(if (b.isBordered) Modifier.border(1.dp, c.outlineVariant, RoundedCornerShape(12.dp)) else Modifier).horizontalScroll(rememberScrollState())) {
            Layout(content = {
                cells.forEachIndexed { i, x ->
                    val bg = if (x.isHeader) c.secondaryContainer else if (b.isStriped && pos[i].first % 2 == 1) c.surfaceContainerHighest.copy(alpha = .6f) else Color.Transparent
                    Box(
                        Modifier.background(bg).then(if (b.isBordered) Modifier.border(.5.dp, c.outlineVariant) else Modifier).padding(horizontal = 10.dp, vertical = if (b.isCompact) 4.dp else 8.dp),
                        when (x.align) { is TdApi.PageBlockHorizontalAlignmentCenter -> Alignment.Center; is TdApi.PageBlockHorizontalAlignmentRight -> Alignment.CenterEnd; else -> Alignment.CenterStart },
                    ) { RichTextView(x.text, a, if (x.isHeader) t.labelLargeEmphasized else t.bodyMedium, color = if (x.isHeader) c.onSecondaryContainer else color) }
                }
            }) { ms, _ ->
                val max = 220.dp.roundToPx()
                val w = IntArray(cols) { 40.dp.roundToPx() }
                ms.forEachIndexed { i, m -> if (cells[i].colspan <= 1) { val k = pos[i].second; w[k] = maxOf(w[k], minOf(max, m.maxIntrinsicWidth(Constraints.Infinity))) } }
                ms.forEachIndexed { i, m ->
                    val cs = cells[i].colspan.coerceAtLeast(1)
                    if (cs > 1) { val k = pos[i].second; val have = (k until k + cs).sumOf { w[it] }; val need = minOf(max * cs, m.maxIntrinsicWidth(Constraints.Infinity)); if (need > have) w[k + cs - 1] += need - have }
                }
                fun cw(i: Int): Int { val k = pos[i].second; return (k until k + cells[i].colspan.coerceAtLeast(1)).sumOf { w[it] } }
                val h = IntArray(rows)
                ms.forEachIndexed { i, m -> if (cells[i].rowspan <= 1) h[pos[i].first] = maxOf(h[pos[i].first], m.minIntrinsicHeight(cw(i))) }
                ms.forEachIndexed { i, m ->
                    val rs = cells[i].rowspan.coerceAtLeast(1)
                    if (rs > 1) { val r = pos[i].first; val end = minOf(rows, r + rs); val have = (r until end).sumOf { h[it] }; val need = m.minIntrinsicHeight(cw(i)); if (need > have) h[end - 1] += need - have }
                }
                val placed: List<Placeable> = ms.mapIndexed { i, m -> val r = pos[i].first; val hh = (r until minOf(rows, r + cells[i].rowspan.coerceAtLeast(1))).sumOf { h[it] }; m.measure(Constraints.fixed(cw(i), hh)) }
                layout(w.sum(), h.sum()) { placed.forEachIndexed { i, p -> val (r, k) = pos[i]; p.place((0 until k).sumOf { w[it] }, (0 until r).sumOf { h[it] }) } }
            }
        }
    }
}
