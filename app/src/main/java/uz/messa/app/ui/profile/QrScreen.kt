package uz.messa.app.ui.profile

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.name
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.auth.QrCode
import uz.messa.app.ui.bot.giftColor
import uz.messa.app.ui.common.BackButton
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.LazyRow
import uz.messa.app.ui.common.UserAvatar
import uz.messa.app.ui.common.copyText
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.emoji.CustomEmoji
import uz.messa.app.ui.emoji.emojiId
import uz.messa.app.ui.media.StickerView
import uz.messa.app.ui.stories.ScrollTabs
import java.io.File
import kotlin.math.roundToInt

/** QR bezagi: fon ranglari, fondagi belgi rangi va o'rtadagi belgi (oddiy emoji, custom emoji yoki NFT sovg'a). */
class QrStyle(val key: String, val colors: List<Color>, val tint: Color, val emoji: String? = null, val custom: Long = 0, val gift: TdApi.UpgradedGift? = null)

/** Skaner ishonchli o'qishi uchun rang och kartada yetarlicha to'q bo'lguncha qoraytiriladi. */
fun qrInk(c: Color): Color {
    val h = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), h)
    var r = c
    while (r.luminance() > .1f) { h[2] *= .92f; r = Color.hsv(h[0], h[1], h[2]) }
    return r
}

private fun onBack(c: Color) = if (c.luminance() > .5f) Color.Black else Color.White

/** Telegram foni ranglari: bir rangli bo'lsa, gradient uchun to'qroq jufti qo'shiladi. */
fun fillColors(f: TdApi.BackgroundFill?): List<Color> = when (f) {
    is TdApi.BackgroundFillSolid -> listOf(giftColor(f.color), lerp(giftColor(f.color), Color.Black, .25f))
    is TdApi.BackgroundFillGradient -> listOf(giftColor(f.topColor), giftColor(f.bottomColor))
    is TdApi.BackgroundFillFreeformGradient -> f.colors.map(::giftColor)
    else -> emptyList()
}

private fun themeStyle(th: TdApi.EmojiChatTheme, dark: Boolean): QrStyle {
    val s = if (dark) th.darkSettings else th.lightSettings
    val t = s?.background?.type
    val bg = fillColors(when (t) { is TdApi.BackgroundTypeFill -> t.fill; is TdApi.BackgroundTypePattern -> t.fill; else -> null })
        .ifEmpty { fillColors(s?.outgoingMessageFill) }.ifEmpty { fillColors(TdApi.BackgroundFillSolid(s?.accentColor ?: 0x3390EC)) }
    // Och fonlarda QR oqarib ketmasin: urg'u rangi bilan to'yintiriladi
    val accent = giftColor(s?.accentColor ?: 0x3390EC)
    return QrStyle("t:${th.name}", bg.map { lerp(it, accent, .3f) }, onBack(bg.first()), emoji = th.name)
}

private fun giftStyle(g: TdApi.UpgradedGift) = g.backdrop.colors.let { QrStyle("g:${g.id}", listOf(giftColor(it.centerColor), giftColor(it.edgeColor)), giftColor(it.symbolColor), gift = g) }

/** Mening QR kodim, butun ekranda: bezakni almashtirish, havolani nusxalash va rasm qilib ulashish. */
@Composable
fun MyQrScreen() {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val me = app.store.me
    val c = MaterialTheme.colorScheme
    val dark = isDarkScheme()
    val username = me?.usernames?.activeUsernames?.firstOrNull()
    val link by produceState(username?.let { "https://t.me/$it" }.orEmpty()) { if (value.isEmpty()) value = app.td.tryOrNull(TdApi.GetUserLink())?.url.orEmpty() }

    val chatThemes by app.store.chatThemes.collectAsState()
    val gifts by produceState<List<TdApi.UpgradedGift>>(emptyList(), me?.id) {
        val id = me?.id ?: return@produceState
        value = app.td.tryOrNull(TdApi.GetReceivedGifts("", TdApi.MessageSenderUser(id), 0, false, false, true, true, true, false, false, false, false, "", 60))
            ?.gifts?.mapNotNull { (it.gift as? TdApi.SentGiftUpgraded)?.gift }?.distinctBy { it.id }.orEmpty()
    }
    val emojis by produceState<List<Long>>(emptyList(), me?.id) {
        val recent = app.td.tryOrNull(TdApi.GetRecentEmojiStatuses())?.emojiStatuses.orEmpty().map { it.emojiId() }
        val def = app.td.tryOrNull(TdApi.GetDefaultEmojiStatuses())?.customEmojiIds?.toList().orEmpty()
        value = (listOf(me?.emojiStatus.emojiId()) + recent + def).filter { it != 0L }.distinct().take(80)
    }
    val plain = remember(c) { QrStyle("", listOf(c.primary, c.tertiary), onBack(c.primary)) }
    val themes = remember(chatThemes, dark, plain) { listOf(plain) + chatThemes.map { themeStyle(it, dark) } }
    fun emojiStyle(id: Long) = QrStyle("e:$id", listOf(c.tertiary, c.primary), onBack(c.tertiary), custom = id)

    val prefs = remember { context.getSharedPreferences("qr", Context.MODE_PRIVATE) }
    var key by remember { mutableStateOf(prefs.getString("style", "").orEmpty()) }
    val style = when {
        key.startsWith("g:") -> gifts.firstOrNull { "g:${it.id}" == key }?.let(::giftStyle)
        key.startsWith("e:") -> key.drop(2).toLongOrNull()?.let(::emojiStyle)
        else -> themes.firstOrNull { it.key == key }
    } ?: plain
    fun pick(k: String) { if (k == key) return; haptic.performHapticFeedback(HapticFeedbackType.SegmentTick); key = k; prefs.edit().putString("style", k).apply() }
    var tab by remember { mutableIntStateOf(when (key.take(2)) { "g:" -> 1; "e:" -> 2; else -> 0 }) }

    val shot = rememberGraphicsLayer()
    var root by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var card by remember { mutableStateOf(Rect.Zero) }
    var panel by remember { mutableStateOf(0.dp) }
    var busy by remember { mutableStateOf(false) }
    fun share() = scope.launch {
        busy = true
        val m = with(density) { 56.dp.toPx() }
        val f = runCatching { saveQr(context, shot, card, m) }.onFailure { android.util.Log.w("Qr", "rasm saqlanmadi", it) }.getOrNull()
        busy = false
        if (f == null) context.toast(t(R.string.couldn_t_save)) else runCatching {
            val uri = FileProvider.getUriForFile(context, "uz.messa.app.files", f)
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TEXT, link).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
        }
    }

    val on = onBack(style.colors.first())
    StatusBarIcons(on.luminance() < .5f)
    Box(Modifier.fillMaxSize().onGloballyPositioned { root = it }) {
        // Ulashiladigan rasm shu qatlamdan olinadi: tugmalar va pastki panel unga kirmaydi
        Box(Modifier.fillMaxSize().drawWithContent { shot.record { this@drawWithContent.drawContent() }; drawLayer(shot) }) {
            QrBackdrop(style)
            BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp, bottom = panel), Alignment.Center) {
                val side = minOf(maxWidth - 112.dp, maxHeight - 210.dp).coerceIn(132.dp, 320.dp)
                QrCard(me, username, link, style, side) { co -> root?.takeIf { it.isAttached }?.let { card = it.localBoundingBoxOf(co, false) } }
            }
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides on) {
                BackButton { nav.back() }
                Text(t(R.string.qr_code), Modifier.padding(start = 8.dp), color = on, style = MaterialTheme.typography.titleLargeEmphasized)
            }
        }
        Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { panel = with(density) { it.height.toDp() } }, RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp), c.surfaceContainer) {
            Column(Modifier.navigationBarsPadding().padding(top = 16.dp, bottom = 12.dp), Arrangement.spacedBy(12.dp)) {
                ScrollTabs(listOf(t(R.string.theme), t(R.string.qr_nft), t(R.string.emoji)), tab) { tab = it }
                Box(Modifier.fillMaxWidth().height(88.dp), Alignment.Center) {
                    val pad = PaddingValues(horizontal = 16.dp); val gap = Arrangement.spacedBy(8.dp)
                    when (tab) {
                        0 -> LazyRow(contentPadding = pad, horizontalArrangement = gap) { items(themes, { it.key }) { s -> StyleTile(s, s.key == style.key) { pick(s.key) } } }
                        1 -> if (gifts.isEmpty()) Hint(t(R.string.qr_no_nft)) else LazyRow(contentPadding = pad, horizontalArrangement = gap) { items(gifts, { it.id }) { g -> val s = remember(g) { giftStyle(g) }; StyleTile(s, s.key == style.key) { pick(s.key) } } }
                        else -> if (emojis.isEmpty()) Hint(t(R.string.empty)) else LazyRow(contentPadding = pad, horizontalArrangement = gap) { items(emojis, { it }) { id -> val s = emojiStyle(id); StyleTile(s, s.key == style.key) { pick(s.key) } } }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton({ context.copyText(link); context.toast(t(R.string.link_copied)) }, ButtonDefaults.shapes(), Modifier.weight(1f).height(56.dp), enabled = link.isNotEmpty()) { Ic(R.drawable.ic_content_copy, null, Modifier.size(20.dp)); Text(t(R.string.copy), Modifier.padding(start = 8.dp), maxLines = 1) }
                    Button({ share() }, ButtonDefaults.shapes(), Modifier.weight(1f).height(56.dp), enabled = link.isNotEmpty() && !busy) { Ic(R.drawable.ic_share, null, Modifier.size(20.dp)); Text(t(R.string.share), Modifier.padding(start = 8.dp), maxLines = 1) }
                }
            }
        }
    }
}

@Composable
private fun Hint(s: String) = Text(s, Modifier.padding(horizontal = 32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)

/** Belgining o'zi: emoji matni, custom emoji yoki sovg'a ([symbol] - sovg'aning naqshi, aks holda modeli). */
@Composable
private fun Mark(s: QrStyle, size: Dp, color: Color, symbol: Boolean = false, animate: Boolean = false) = Box(Modifier.size(size), Alignment.Center) {
    val g = s.gift
    when {
        g != null -> if (symbol) StickerView(g.symbol.sticker, Modifier.fillMaxSize(), animate = false, tint = color) else StickerView(g.model.sticker, Modifier.fillMaxSize(), animate = animate)
        s.custom != 0L -> CustomEmoji(s.custom, Modifier.fillMaxSize(), color, animate)
        s.emoji != null -> { val sp = with(LocalDensity.current) { (size * .8f).toSp() }; Text(s.emoji, fontSize = sp, lineHeight = sp, maxLines = 1) }
        else -> Ic(R.drawable.ic_send_fill, null, Modifier.fillMaxSize(.8f), color)
    }
}

/** Rang almashishi ravon o'tadigan gradient va uning ustida sekin suzadigan belgilar. */
@Composable
private fun QrBackdrop(s: QrStyle) {
    val l = s.colors
    val a by animateColorAsState(l.first(), tween(500), label = "a")
    val b by animateColorAsState(l[l.size / 2], tween(500), label = "b")
    val z by animateColorAsState(l.last(), tween(500), label = "z")
    val drift = rememberInfiniteTransition(label = "qr").animateFloat(0f, 1f, infiniteRepeatable(tween(26_000, easing = LinearEasing)), label = "drift")
    val layer = rememberGraphicsLayer()
    Canvas(Modifier.fillMaxSize()) { drawRect(Brush.linearGradient(listOf(a, b, z), Offset.Zero, Offset(size.width, size.height))) }
    // Belgi bir marta chiziladi, nusxalari qatlamdan ko'chiriladi
    Box(Modifier.drawWithContent { layer.alpha = .26f; layer.record { this@drawWithContent.drawContent() } }) { Mark(s, 34.dp, s.tint, symbol = true) }
    Canvas(Modifier.fillMaxSize()) {
        val px = 34.dp.toPx(); val step = 84.dp.toPx()
        val cols = (size.width / step).toInt() + 2; val rows = (size.height / step).toInt() + 4
        // Naqsh ikki qatorda takrorlanadi, shuning uchun aylanish joyi sezilmaydi
        for (j in 0 until rows) for (i in 0 until cols) {
            val odd = j and 1; val k = (i * 3 + odd * 2) % 4
            val x = (i - .25f + odd * .5f) * step; val y = (j - 2 * drift.value) * step - step / 2
            withTransform({ translate(x - px / 2, y - px / 2); rotate((k - 1.5f) * 14f, Offset(px / 2, px / 2)); scale(.72f + k * .14f, .72f + k * .14f, Offset(px / 2, px / 2)) }) { drawLayer(layer) }
        }
    }
}

@Composable
private fun QrCard(me: TdApi.User?, username: String?, link: String, s: QrStyle, side: Dp, placed: (LayoutCoordinates) -> Unit) {
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, spring(.62f, 220f)) }
    // Bezak almashganda nuqtalar o'rtadan chetga to'lqin bo'lib qayta chiqadi
    val wave = remember { Animatable(0f) }
    LaunchedEffect(s.key, link) { wave.snapTo(0f); wave.animateTo(1f, tween(750)) }
    val i1 by animateColorAsState(qrInk(s.colors.first()), tween(400), label = "ink1")
    val i2 by animateColorAsState(qrInk(s.colors.last()), tween(400), label = "ink2")
    val paper by animateColorAsState(lerp(Color.White, s.colors.first(), .07f), tween(400), label = "paper")
    val face = 76.dp
    Box(Modifier.graphicsLayer { val k = .8f + .2f * open.value; scaleX = k; scaleY = k; alpha = (open.value * 2).coerceIn(0f, 1f) }.onGloballyPositioned(placed), Alignment.TopCenter) {
        Column(Modifier.padding(top = face / 2).clip(RoundedCornerShape(44.dp)).background(paper).padding(horizontal = 28.dp).padding(top = face / 2 + 16.dp, bottom = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(side).semantics { contentDescription = link }, Alignment.Center) {
                if (link.isEmpty()) CircularWavyProgressIndicator(color = i1)
                else {
                    QrCode(link, Modifier.fillMaxSize(), hole = HOLE, brush = Brush.linearGradient(listOf(i1, i2)), reveal = { wave.value })
                    QrBadge(s, side * HOLE * .96f)
                }
            }
            Text(me?.name().orEmpty(), Modifier.padding(top = 16.dp).width(side), color = i1, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (username != null) "@$username" else t(R.string.qr_temporary), Modifier.width(side), color = i2.copy(alpha = .8f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(face).clip(MaterialShapes.Cookie9Sided.toShape()).background(paper), Alignment.Center) { UserAvatar(me, face - 8.dp, shape = MaterialShapes.Cookie9Sided.toShape()) }
    }
}

private const val HOLE = .28f

/** QR o'rtasidagi belgi: sekin aylanadigan shakl ustida emoji yoki sovg'a. */
@Composable
private fun QrBadge(s: QrStyle, size: Dp) {
    val turn = rememberInfiniteTransition(label = "badge").animateFloat(0f, 360f, infiniteRepeatable(tween(24_000, easing = LinearEasing)), label = "turn")
    AnimatedContent(s, Modifier.size(size), transitionSpec = { (scaleIn(spring(.55f, 380f), .4f) + fadeIn(tween(120))) togetherWith (scaleOut(tween(140), .6f) + fadeOut(tween(140))) }, contentAlignment = Alignment.Center, contentKey = { it.key }, label = "badge") { st ->
        Box(Modifier.size(size), Alignment.Center) {
            val shape = if (st.gift != null) MaterialShapes.Sunny.toShape() else MaterialShapes.Cookie12Sided.toShape()
            Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = turn.value }.clip(shape).background(Brush.linearGradient(listOf(st.colors.first(), st.colors.last()))))
            Mark(st, size * .62f, onBack(st.colors.first()), animate = true)
        }
    }
}

@Composable
private fun StyleTile(s: QrStyle, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val r by androidx.compose.animation.core.animateDpAsState(if (selected) 36.dp else 20.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "r")
    val shape = RoundedCornerShape(r.coerceAtLeast(0.dp))
    val label = s.gift?.let { "${it.title} #${it.number}" } ?: s.emoji ?: t(if (s.custom != 0L) R.string.emoji else R.string.theme)
    Box(
        Modifier.size(72.dp, 88.dp).clip(shape).background(Brush.linearGradient(listOf(s.colors.first(), s.colors.last()))).then(if (selected) Modifier.border(4.dp, c.primary, shape).padding(4.dp).border(3.dp, c.surfaceContainer, RoundedCornerShape((r - 4.dp).coerceAtLeast(0.dp))) else Modifier)
            .clickable(onClick = onClick).semantics { contentDescription = label; this.selected = selected }, Alignment.Center,
    ) { Mark(s, 38.dp, onBack(s.colors.first())) }
}

/** Kartani atrofidagi fon bilan qirqib, PNG qilib saqlaydi. */
private suspend fun saveQr(context: Context, layer: GraphicsLayer, card: Rect, margin: Float): File {
    val b = layer.toImageBitmap().asAndroidBitmap()
    return withContext(Dispatchers.IO) {
        val soft = b.copy(Bitmap.Config.ARGB_8888, false)
        val top = (card.top - margin).roundToInt().coerceIn(0, soft.height - 1); val bottom = (card.bottom + margin).roundToInt().coerceIn(top + 1, soft.height)
        val dir = File(context.cacheDir, "cam").apply { mkdirs() }
        File(dir, "messa_qr.png").also { f -> f.outputStream().use { Bitmap.createBitmap(soft, 0, top, soft.width, bottom - top).compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
}
