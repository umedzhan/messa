package uz.messa.app.ui.profile

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import uz.messa.app.ui.emoji.active
import uz.messa.app.messa
import uz.messa.app.td.TdException
import uz.messa.app.td.name
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.common.BackButton
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.SectionTitle
import uz.messa.app.ui.common.UserAvatar
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.emoji.CustomEmoji
import uz.messa.app.ui.media.StickerView

/** Profil sarlavhasi foni: gradient ranglar (markazdan chetga), naqsh (custom emoji) va status belgisi rangi. */
data class ProfileLook(val colors: List<Color>, val pattern: Long, val patternColor: Color, val badge: Color)

private fun argb(c: Int) = Color(0xFF000000.toInt() or c)

@Composable
fun isDarkScheme() = MaterialTheme.colorScheme.background.luminance() < .5f

/** Rangning to'yinganligi va yorqinligini siljitadi. */
private fun Color.shiftHsv(sat: Float, value: Float): Color {
    val h = FloatArray(3)
    android.graphics.Color.colorToHSV(toArgb(), h)
    return Color.hsv(h[0], (h[1] + sat).coerceIn(0f, 1f), (h[2] + value).coerceIn(0f, 1f))
}

/** Fondagi naqsh rangi fonning o'z rangidan olinadi: to'qroq, juda qorong'i fonda esa ochroq. */
private fun patternOn(c: Color) = c.shiftHsv(.5f, if (c.red * .2126f + c.green * .7152f + c.blue * .0722f < .2f) .28f else -.28f)

/**
 * Profil rangi va naqshi; null - oddiy ko'rinish. TDLib ranglarni chetdan markazga beradi, bizda birinchisi markaz.
 * upgradedGiftColors bu yerga kirmaydi: u faqat ism, javob va havola ranglari uchun.
 */
@Composable
fun profileLook(colorId: Int, pattern: Long): ProfileLook? {
    val dark = isDarkScheme()
    val c = MaterialTheme.colorScheme
    val all by LocalContext.current.messa.store.profileColors.collectAsState()
    if (colorId < 0) return if (pattern != 0L) ProfileLook(listOf(c.primaryContainer, c.secondaryContainer), pattern, c.primary, c.primary) else null
    val p = all[colorId] ?: return null
    val set = if (dark) p.darkThemeColors else p.lightThemeColors
    val bg = set.backgroundColors.map(::argb).ifEmpty { set.paletteColors.map(::argb) }.ifEmpty { return null }
    return ProfileLook(bg.reversed(), pattern, patternOn(bg.first()), lerp(set.storyColors.firstOrNull()?.let(::argb) ?: Color.White, Color.White, .25f))
}

/** Status sifatida taqilgan NFT sovg'a: uning fon gradienti va belgisi profil foni bo'ladi. */
fun nftLook(status: TdApi.EmojiStatus?): ProfileLook? {
    val g = status.active()?.type as? TdApi.EmojiStatusTypeUpgradedGift ?: return null
    val b = g.backdropColors
    return ProfileLook(listOf(argb(b.centerColor), argb(b.edgeColor)), g.symbolCustomEmojiId, argb(b.symbolColor), lerp(argb(b.textColor), Color.White, .25f))
}

@Composable
fun userLook(u: TdApi.User?) = u?.let { nftLook(it.emojiStatus) ?: profileLook(it.profileAccentColorId, it.profileBackgroundCustomEmojiId) }

@Composable
fun chatLook(c: TdApi.Chat?) = c?.let { nftLook(it.emojiStatus) ?: profileLook(it.profileAccentColorId, it.profileBackgroundCustomEmojiId) }

/** Fondagi naqsh: markaz (avatar) atrofida aylanma joylashgan emojilar, chetga borgan sari kichrayib xiralashadi. */
private val PATTERN = listOf(
    // x, y (markazga nisbatan, dp), o'lcham, shaffoflik
    floatArrayOf(-120f, -40f, 30f, .55f), floatArrayOf(120f, -40f, 30f, .55f), floatArrayOf(-100f, 50f, 26f, .5f), floatArrayOf(100f, 50f, 26f, .5f),
    floatArrayOf(0f, -110f, 26f, .45f), floatArrayOf(-165f, 15f, 22f, .38f), floatArrayOf(165f, 15f, 22f, .38f), floatArrayOf(-70f, -100f, 22f, .38f),
    floatArrayOf(70f, -100f, 22f, .38f), floatArrayOf(-55f, 105f, 20f, .32f), floatArrayOf(55f, 105f, 20f, .32f), floatArrayOf(-170f, -80f, 18f, .25f),
    floatArrayOf(170f, -80f, 18f, .25f), floatArrayOf(-160f, 95f, 18f, .22f), floatArrayOf(160f, 95f, 18f, .22f),
)

/** [centerY] - avatar markazining yuqoridan masofasi; [shift] - aylantirishda naqsh siljishi (px). */
@Composable
fun ProfileBackdrop(look: ProfileLook, modifier: Modifier, centerY: Dp = 120.dp, shift: () -> Float = { 0f }) {
    BoxWithConstraints(modifier) {
        val mw = maxWidth
        val density = androidx.compose.ui.platform.LocalDensity.current
        val wPx = constraints.maxWidth.toFloat(); val hPx = constraints.maxHeight.toFloat()
        val cy = with(density) { centerY.toPx() }
        // Gradient markazi avatarda, butun ekranga yoyiladi; oxirgi rang pastgacha davom etadi
        Box(Modifier.fillMaxSize().background(if (look.colors.size > 1) Brush.radialGradient(look.colors, androidx.compose.ui.geometry.Offset(wPx / 2, cy), maxOf(wPx, hPx * .75f, 600f)) else androidx.compose.ui.graphics.SolidColor(look.colors[0])))
        if (look.pattern != 0L) Box(Modifier.fillMaxSize().graphicsLayer { translationY = -shift() }) {
            PATTERN.forEach { (x, y, s, a) ->
                Box(Modifier.offset(mw / 2 + x.dp - (s / 2).dp, centerY + y.dp - (s / 2).dp).size(s.dp).alpha(a)) { CustomEmoji(look.pattern, Modifier.fillMaxSize(), look.patternColor, animate = false) }
            }
        }
    }
}

/** Profil sahifasi foni butun ekran bo'ylab; ustidagi sarlavha va bo'lim nomlari [onColor] rangida. */
@Composable
fun ProfileScreenBackground(look: ProfileLook?, centerY: Dp, shift: () -> Float, content: @Composable () -> Unit) {
    StatusBarIcons(look?.onColor()?.let { it.luminance() < .5f })
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (look != null) ProfileBackdrop(look, Modifier.fillMaxSize(), centerY, shift)
        androidx.compose.runtime.CompositionLocalProvider(uz.messa.app.ui.common.LocalSectionColor provides (look?.onColor() ?: Color.Unspecified)) { content() }
    }
}

/** Holat paneli belgilari fonga mos: true - och fon uchun qora belgilar, null - o'zgarmaydi. Chiqishda avvalgisi qaytadi. */
@Composable
fun StatusBarIcons(lightIcons: Boolean?) {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(lightIcons) {
        val w = (view.context as? android.app.Activity)?.window
        val ctl = w?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        val before = ctl?.isAppearanceLightStatusBars
        if (lightIcons != null) ctl?.isAppearanceLightStatusBars = lightIcons
        onDispose { if (before != null) ctl.isAppearanceLightStatusBars = before }
    }
}

/** Fon ustidagi matn rangi. */
fun ProfileLook.onColor(): Color = if (colors.first().luminance() > .55f) Color(0xFF1B1B1F) else Color.White

/** NFT (yangilangan) sovg'a: fon gradienti, naqsh (symbol) va model stikeri. */
@Composable
fun UpgradedGiftArt(g: TdApi.UpgradedGift, modifier: Modifier, animate: Boolean = false, model: Boolean = true) {
    val b = g.backdrop.colors
    Box(modifier.background(Brush.radialGradient(listOf(argb(b.centerColor), argb(b.edgeColor)))), Alignment.Center) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val s = maxWidth / 6
            listOf(.15f to .18f, .85f to .18f, .08f to .6f, .92f to .6f, .3f to .9f, .7f to .9f).forEach { (x, y) ->
                Box(Modifier.offset(maxWidth * x - s / 2, maxHeight * y - s / 2).size(s).alpha(.5f)) { StickerView(g.symbol.sticker, Modifier.fillMaxSize(), animate = false, tint = argb(b.symbolColor)) }
            }
        }
        if (model) StickerView(g.model.sticker, Modifier.fillMaxSize(.7f), animate = animate)
    }
}

fun rarity(r: TdApi.UpgradedGiftAttributeRarity): String = when (r) {
    is TdApi.UpgradedGiftAttributeRarityPerMille -> if (r.perMille == 0) "<0.1%" else "${r.perMille / 10.0}%".replace(".0%", "%")
    is TdApi.UpgradedGiftAttributeRarityUncommon -> t(R.string.rarity_uncommon)
    is TdApi.UpgradedGiftAttributeRarityRare -> t(R.string.rarity_rare)
    is TdApi.UpgradedGiftAttributeRarityEpic -> t(R.string.rarity_epic)
    is TdApi.UpgradedGiftAttributeRarityLegendary -> t(R.string.rarity_legendary)
    else -> ""
}

/** Profil ko'rinishi: profil rangi, fon naqshi, ism rangi va NFT ranglari. */
@Composable
fun ProfileColorScreen() {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val me = app.store.me ?: return
    val profileIds by app.store.profileIds.collectAsState()
    val profileColors by app.store.profileColors.collectAsState()
    val accentIds by app.store.accentIds.collectAsState()
    val accents by app.store.accentColors.collectAsState()
    val dark = isDarkScheme()
    var tab by remember { mutableIntStateOf(0) }
    var profileId by remember { mutableIntStateOf(me.profileAccentColorId) }
    var profileEmoji by remember { mutableLongStateOf(me.profileBackgroundCustomEmojiId) }
    var accentId by remember { mutableIntStateOf(me.accentColorId) }
    var accentEmoji by remember { mutableLongStateOf(me.backgroundCustomEmojiId) }
    var giftColors by remember { mutableStateOf(me.upgradedGiftColors) }
    var busy by remember { mutableStateOf(false) }
    val emojis by produceState<List<TdApi.Sticker>>(emptyList()) { value = app.td.tryOrNull(TdApi.GetDefaultBackgroundCustomEmojiStickers())?.stickers?.toList().orEmpty() }
    // NFT ranglari: o'zimdagi yangilangan sovg'alar
    val nft by produceState<List<TdApi.UpgradedGift>>(emptyList()) {
        value = app.td.tryOrNull(TdApi.GetReceivedGifts("", TdApi.MessageSenderUser(me.id), 0, false, false, true, true, true, false, true, false, false, "", 100))?.gifts
            ?.mapNotNull { (it.gift as? TdApi.SentGiftUpgraded)?.gift }?.filter { it.colors != null }.orEmpty()
    }
    fun save() {
        busy = true
        scope.launch {
            try {
                if (profileId != me.profileAccentColorId || profileEmoji != me.profileBackgroundCustomEmojiId) app.td.send(TdApi.SetProfileAccentColor(profileId, profileEmoji))
                val gift = giftColors
                if (gift != null) { if (gift.id != me.upgradedGiftColors?.id) app.td.send(TdApi.SetUpgradedGiftColors(gift.id)) }
                // Oddiy rang NFT ranglarining o'rnini bosadi
                else if (me.upgradedGiftColors != null || accentId != me.accentColorId || accentEmoji != me.backgroundCustomEmojiId) app.td.send(TdApi.SetAccentColor(accentId, accentEmoji))
                context.toast(t(R.string.saved)); nav.back()
            } catch (e: TdException) { context.toast(if (e.message.orEmpty().contains("PREMIUM")) t(R.string.premium_required) else e.message.orEmpty()) }
            busy = false
        }
    }
    val look = nftLook(me.emojiStatus) ?: profileLook(profileId, profileEmoji)
    Scaffold(topBar = { TopAppBar({ Text(t(R.string.profile_look)) }, navigationIcon = { BackButton { nav.back() } }) }) { p ->
        LazyVerticalGrid(GridCells.Adaptive(56.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = p.calculateTopPadding(), bottom = 120.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                // Ko'rinish namunasi
                Box(Modifier.fillMaxWidth().height(220.dp).clip(MaterialTheme.shapes.extraLarge).background(MaterialTheme.colorScheme.surfaceContainer)) {
                    if (tab == 0) {
                        look?.let { ProfileBackdrop(it, Modifier.fillMaxSize(), 80.dp) }
                        Column(Modifier.fillMaxWidth().padding(top = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            UserAvatar(me, 88.dp)
                            Text(me.name(), Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleLargeEmphasized, color = look?.onColor() ?: MaterialTheme.colorScheme.onSurface)
                            Text(t(R.string.online), style = MaterialTheme.typography.bodyMedium, color = (look?.onColor() ?: MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = .8f))
                        }
                    } else {
                        val ac = giftColors?.let { argb(if (dark) it.darkThemeAccentColor else it.lightThemeAccentColor) } ?: accents[accentId]?.let { argb((if (dark) it.darkThemeColors else it.lightThemeColors).first()) } ?: MaterialTheme.colorScheme.primary
                        Column(Modifier.align(Alignment.Center).fillMaxWidth().padding(24.dp).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(12.dp)) {
                            Text(me.name(), style = MaterialTheme.typography.titleSmallEmphasized, color = ac)
                            Box(Modifier.padding(top = 6.dp).fillMaxWidth().clip(MaterialTheme.shapes.small).background(ac.copy(alpha = .15f)).padding(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(3.dp, 32.dp).background(ac))
                                    Column(Modifier.padding(start = 8.dp).weight(1f)) { Text(me.name(), color = ac, style = MaterialTheme.typography.labelLargeEmphasized); Text(t(R.string.reply_preview_sample), style = MaterialTheme.typography.bodySmall) }
                                    val mark = giftColors?.symbolCustomEmojiId ?: accentEmoji
                                    if (mark != 0L) CustomEmoji(mark, Modifier.size(24.dp).alpha(.5f), ac, animate = false)
                                }
                            }
                        }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                    listOf(t(R.string.profile), t(R.string.name_color)).forEachIndexed { i, s ->
                        ToggleButton(tab == i, { tab = i }, Modifier.weight(1f), shapes = when (i) { 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes(); else -> ButtonGroupDefaults.connectedTrailingButtonShapes() }) { Text(s) }
                    }
                }
            }
            if (!me.isPremium) item(span = { GridItemSpan(maxLineSpan) }) { Text(t(R.string.profile_look_premium_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (tab == 0) {
                item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(t(R.string.color), Modifier.padding(0.dp)) }
                item("none") { Swatch(listOf(MaterialTheme.colorScheme.surfaceVariant), profileId == -1, R.drawable.ic_close) { profileId = -1 } }
                items(profileIds, { "p$it" }) { id ->
                    val set = profileColors[id]?.let { if (dark) it.darkThemeColors else it.lightThemeColors }
                    Swatch(set?.paletteColors?.map(::argb).orEmpty(), profileId == id) { profileId = id }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(t(R.string.background_pattern), Modifier.padding(0.dp)) }
                item("pnone") { EmojiCell(0L, profileEmoji == 0L) { profileEmoji = 0 } }
                items(emojis, { "pe${it.id}" }) { s -> val id = (s.fullType as? TdApi.StickerFullTypeCustomEmoji)?.customEmojiId ?: 0L; EmojiCell(id, profileEmoji == id) { profileEmoji = id } }
            } else {
                item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(t(R.string.color), Modifier.padding(0.dp)) }
                items(accentIds, { "a$it" }) { id ->
                    val l = accents[id]?.let { if (dark) it.darkThemeColors else it.lightThemeColors }?.map(::argb).orEmpty()
                    Swatch(l, accentId == id && giftColors == null) { accentId = id; giftColors = null }
                }
                if (nft.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(t(R.string.nft_colors), Modifier.padding(0.dp)) }
                    items(nft, { "g${it.id}" }) { g ->
                        val col = g.colors!!
                        Box(Modifier.aspectRatio(1f).clip(CircleShape).border(if (giftColors?.id == col.id) 3.dp else 0.dp, MaterialTheme.colorScheme.primary, CircleShape).clickable { giftColors = col }) {
                            UpgradedGiftArt(g, Modifier.fillMaxSize())
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(t(R.string.background_pattern), Modifier.padding(0.dp)) }
                item("anone") { EmojiCell(0L, accentEmoji == 0L && giftColors == null) { accentEmoji = 0; giftColors = null } }
                items(emojis, { "ae${it.id}" }) { s -> val id = (s.fullType as? TdApi.StickerFullTypeCustomEmoji)?.customEmojiId ?: 0L; EmojiCell(id, accentEmoji == id && giftColors == null) { accentEmoji = id; giftColors = null } }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                val h = ButtonDefaults.MediumContainerHeight
                Button(::save, ButtonDefaults.shapesFor(h), Modifier.fillMaxWidth().padding(top = 12.dp).height(h), enabled = !busy) { Text(t(R.string.save), style = ButtonDefaults.textStyleFor(h)) }
            }
        }
    }
}

@Composable
private fun Swatch(colors: List<Color>, selected: Boolean, icon: Int? = null, onClick: () -> Unit) {
    val ring by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, label = "ring")
    Box(Modifier.aspectRatio(1f).border(3.dp, ring, CircleShape).padding(5.dp).clip(CircleShape).clickable(onClick = onClick), Alignment.Center) {
        when (colors.size) {
            0 -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
            1 -> Box(Modifier.fillMaxSize().background(colors[0]))
            else -> Row(Modifier.fillMaxSize()) { colors.take(3).forEach { Box(Modifier.weight(1f).fillMaxSize().background(it)) } }
        }
        if (icon != null) Ic(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmojiCell(id: Long, selected: Boolean, onClick: () -> Unit) {
    Box(Modifier.aspectRatio(1f).clip(MaterialTheme.shapes.medium).background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh).clickable(onClick = onClick).padding(10.dp), Alignment.Center) {
        if (id == 0L) Ic(R.drawable.ic_close, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) else CustomEmoji(id, Modifier.fillMaxSize(), MaterialTheme.colorScheme.primary, animate = false)
    }
}
