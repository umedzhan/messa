package uz.messa.app.ui.extra

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.MessaApp
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.TdException
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SectionTitle
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.common.TdImage
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.settings.Page
import uz.messa.app.ui.theme.LocalSettings
import uz.messa.app.ui.theme.MessaTheme
import uz.messa.app.data.ThemeMode
import kotlin.math.cos
import kotlin.math.sin

private fun argb(c: Int) = Color(0xFF000000.toInt() or c)

/** Telegram fon to'ldirishini Compose cho'tkasiga aylantiradi. */
fun fillBrush(f: TdApi.BackgroundFill?): Brush? = when (f) {
    is TdApi.BackgroundFillSolid -> Brush.linearGradient(listOf(argb(f.color), argb(f.color)))
    is TdApi.BackgroundFillGradient -> {
        val a = Math.toRadians(f.rotationAngle.toDouble())
        val dx = sin(a).toFloat(); val dy = -cos(a).toFloat()
        Brush.linearGradient(listOf(argb(f.topColor), argb(f.bottomColor)), androidx.compose.ui.geometry.Offset(500f - dx * 500f, 500f - dy * 500f), androidx.compose.ui.geometry.Offset(500f + dx * 500f, 500f + dy * 500f))
    }
    // Erkin gradient (3-4 nuqta) diagonal gradient bilan taqriban chiziladi
    is TdApi.BackgroundFillFreeformGradient -> Brush.linearGradient(f.colors.map(::argb))
    else -> null
}

private fun fillOf(t: TdApi.BackgroundType?): TdApi.BackgroundFill? = when (t) { is TdApi.BackgroundTypeFill -> t.fill; is TdApi.BackgroundTypePattern -> t.fill; else -> null }

/** Fon chizish: rasm (xira bo'lishi mumkin), naqsh (rang + naqsh rasmi) yoki to'ldirish. */
@Composable
fun BackgroundView(b: TdApi.Background?, type: TdApi.BackgroundType? = b?.type, modifier: Modifier = Modifier, dimming: Int = 0) {
    Box(modifier) {
        fillBrush(fillOf(type))?.let { Box(Modifier.fillMaxSize().background(it)) }
        val doc = b?.document
        when (type) {
            is TdApi.BackgroundTypeWallpaper -> if (doc != null) TdImage(doc.document, doc.minithumbnail, if (type.isBlurred) Modifier.fillMaxSize().blur(16.dp) else Modifier.fillMaxSize())
            // Naqsh fayli TGV (gzip SVG) - Android uni ochmaydi; PNG ko'rinishi bo'lsa shuni xira ustma-ust qo'yamiz
            is TdApi.BackgroundTypePattern -> doc?.thumbnail?.takeIf { it.format is TdApi.ThumbnailFormatPng || it.format is TdApi.ThumbnailFormatJpeg }?.let { th ->
                TdImage(th.file, null, Modifier.fillMaxSize(), filter = androidx.compose.ui.graphics.ColorFilter.tint(Color.Black.copy(alpha = (kotlin.math.abs(type.intensity) / 100f) * .35f), androidx.compose.ui.graphics.BlendMode.SrcIn))
            }
            else -> Unit
        }
        if (dimming > 0) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dimming / 100f)))
    }
}

@Composable
private fun darkNow(): Boolean = when (LocalSettings.current.themeMode) { ThemeMode.System -> isSystemInDarkTheme(); ThemeMode.Dark -> true; else -> false }

/** Chat mavzusi (emoji mavzu) sozlamalari, joriy yorug'/qorong'i rejimga mos. */
@Composable
fun chatThemeSettings(chat: TdApi.Chat?): TdApi.ThemeSettings? {
    val themes by MessaApp.instance.store.chatThemes.collectAsState()
    val dark = darkNow()
    val name = when (val th = chat?.theme) { is TdApi.ChatThemeEmoji -> th.name; else -> null } ?: return (chat?.theme as? TdApi.ChatThemeGift)?.giftTheme?.let { if (dark) it.darkSettings else it.lightSettings }
    return themes.firstOrNull { it.name == name }?.let { if (dark) it.darkSettings else it.lightSettings }
}

/** Chat foni: chatga xos fon > chat mavzusi foni > standart fon. */
@Composable
fun ChatWallpaper(chat: TdApi.Chat?, modifier: Modifier = Modifier) {
    val dark = darkNow()
    val def by MessaApp.instance.store.defaultBg.collectAsState()
    val themeBg = chatThemeSettings(chat)?.background
    val own = chat?.background
    val b = own?.background ?: themeBg ?: if (dark) def.second else def.first
    if (b != null) BackgroundView(b, modifier = modifier.fillMaxSize(), dimming = if (dark) own?.darkThemeDimming ?: 0 else 0)
}

/** Chat mavzusi tanlangan bo'lsa, chat ekrani shu urg'u rangida chiziladi. */
@Composable
fun ChatThemed(chatId: Long, content: @Composable () -> Unit) {
    val app = LocalContext.current.messa
    val rev by app.store.revision.collectAsState()
    val chat = remember(rev, chatId) { app.store.chats[chatId] }
    val accent = chatThemeSettings(chat)?.accentColor
    val s = LocalSettings.current
    if (accent == null || accent == 0) content() else MessaTheme(s.copy(seed = 0xFF000000.toInt() or accent, dynamicColor = false), content)
}

private val solidColors = listOf(0xDBDDBB, 0xE6CCD8, 0xB4D3E0, 0xC9E3B8, 0xF2D4A9, 0xD3C7EA, 0x1F2A36, 0x2B2330, 0x23302A, 0x101010)

/** Fon tanlash. chatId = 0 - barcha chatlar uchun standart fon. */
@Composable
fun WallpapersScreen(chatId: Long) {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    val dark = darkNow()
    val list by produceState<List<TdApi.Background>?>(null, dark) { value = app.td.tryOrNull(TdApi.GetInstalledBackgrounds(dark))?.backgrounds?.toList().orEmpty() }
    val def by app.store.defaultBg.collectAsState()
    val rev by app.store.revision.collectAsState()
    val chat = remember(rev) { app.store.chats[chatId] }
    val current = if (chatId != 0L) chat?.background?.background else if (dark) def.second else def.first
    fun set(input: TdApi.InputBackground?, type: TdApi.BackgroundType?) = scope.launch {
        try {
            if (chatId == 0L) app.td.send(TdApi.SetDefaultBackground(input, type, dark))
            else app.td.send(TdApi.SetChatBackground(chatId, input, type, if (dark) 20 else 0, true))
            context.toast(t(R.string.wallpaper_set))
        } catch (e: TdException) { context.toast(e.message.orEmpty()) }
    }
    Page(t(R.string.chat_wallpaper), if (chatId != 0L) chat?.title else t(R.string.all_chats)) {
        SegmentedGroup(listOf(Row3(t(R.string.reset_wallpaper), icon = R.drawable.ic_refresh) {
            scope.launch {
                try { if (chatId == 0L) app.td.send(TdApi.RemoveInstalledBackground((if (dark) def.second else def.first)?.id ?: 0)) else app.td.send(TdApi.DeleteChatBackground(chatId, false)) } catch (_: TdException) {}
                if (chatId == 0L) app.td.tryOrNull(TdApi.ResetInstalledBackgrounds())
            }
        }))
        SectionTitle(t(R.string.colors))
        LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(solidColors) { c ->
                Box(Modifier.size(56.dp).clip(CircleShape).background(argb(c)).clickable { set(null, TdApi.BackgroundTypeFill(TdApi.BackgroundFillSolid(c))) })
            }
        }
        SectionTitle(t(R.string.wallpapers))
        val l = list
        if (l == null) { Box(Modifier.fillMaxWidth().height(160.dp), Alignment.Center) { LoadingIndicator() }; return@Page }
        l.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
                row.forEach { b ->
                    val sel = current?.id == b.id
                    BackgroundView(b, modifier = Modifier.weight(1f).aspectRatio(.62f).clip(RoundedCornerShape(16.dp))
                        .then(if (sel) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)) else Modifier)
                        .clickable { set(TdApi.InputBackgroundRemote(b.id), b.type) })
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Chat mavzusini tanlash (ikkala tomonga ko'rinadi). */
@Composable
fun ChatThemeSheet(chatId: Long, wallpaper: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    val themes by app.store.chatThemes.collectAsState()
    val dark = darkNow()
    val cur = (app.store.chats[chatId]?.theme as? TdApi.ChatThemeEmoji)?.name
    ModalBottomSheet(close) {
        Text(t(R.string.chat_theme), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLargeEmphasized)
        LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                ThemeTile(null, cur == null, "✕") { scope.launch { try { app.td.send(TdApi.SetChatTheme(chatId, null)); close() } catch (e: TdException) { context.toast(e.message.orEmpty()) } } }
            }
            items(themes, { it.name }) { th ->
                ThemeTile(if (dark) th.darkSettings else th.lightSettings, cur == th.name, th.name) {
                    scope.launch { try { app.td.send(TdApi.SetChatTheme(chatId, TdApi.InputChatThemeEmoji(th.name))); close() } catch (e: TdException) { context.toast(e.message.orEmpty()) } }
                }
            }
        }
        SegmentedGroup(listOf(Row3(t(R.string.chat_wallpaper), icon = R.drawable.ic_image) { close(); wallpaper() }))
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ThemeTile(s: TdApi.ThemeSettings?, selected: Boolean, label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(Modifier.size(84.dp, 120.dp).clip(shape).then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(onClick = onClick)) {
        if (s != null) {
            BackgroundView(s.background, modifier = Modifier.fillMaxSize())
            Column(Modifier.fillMaxSize().padding(8.dp), Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
                Box(Modifier.size(44.dp, 14.dp).clip(CircleShape).background(Color.White.copy(alpha = .9f)))
                Box(Modifier.align(Alignment.End).size(44.dp, 14.dp).clip(CircleShape).background(fillBrush(s.outgoingMessageFill) ?: Brush.linearGradient(listOf(argb(s.accentColor), argb(s.accentColor)))))
            }
        }
        Text(label, Modifier.align(Alignment.BottomCenter).padding(4.dp), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    }
}

/**
 * Avto-yuklash: tarmoq turiga (Wi-Fi / mobil / rouming) qarab Telegram'ning past/o'rta/yuqori to'plamlaridan biri.
 * Tanlov serverga ham yuboriladi (SetAutoDownloadSettings), ilova esa media yuklashda shu chegaralarni qo'llaydi.
 */
object AutoDl {
    enum class Net { Wifi, Mobile, Roaming }
    enum class Kind { Photo, Video, File }
    val presets = MutableStateFlow<TdApi.AutoDownloadSettingsPresets?>(null)
    /** Har tarmoq uchun: 0 - o'chiq, 1 - past, 2 - o'rta, 3 - yuqori. */
    val levels = MutableStateFlow(load())
    private fun sp() = MessaApp.instance.getSharedPreferences("autodl", Context.MODE_PRIVATE)
    private fun load(): Map<Net, Int> = runCatching { Net.entries.associateWith { sp().getInt(it.name, when (it) { Net.Wifi -> 3; Net.Mobile -> 2; Net.Roaming -> 1 }) } }.getOrElse { mapOf(Net.Wifi to 3, Net.Mobile to 2, Net.Roaming to 1) }

    fun ensure() {
        if (presets.value != null) return
        MessaApp.instance.td.post(TdApi.GetAutoDownloadSettingsPresets()) { r -> if (r is TdApi.AutoDownloadSettingsPresets) presets.value = r }
    }

    fun set(net: Net, level: Int) {
        sp().edit().putInt(net.name, level).apply()
        levels.value = levels.value + (net to level)
        settingsFor(level)?.let { s ->
            val type: TdApi.NetworkType = when (net) { Net.Wifi -> TdApi.NetworkTypeWiFi(); Net.Mobile -> TdApi.NetworkTypeMobile(); Net.Roaming -> TdApi.NetworkTypeMobileRoaming() }
            MessaApp.instance.td.post(TdApi.SetAutoDownloadSettings(s, type)) {}
        }
    }

    fun settingsFor(level: Int): TdApi.AutoDownloadSettings? = presets.value?.let { p -> when (level) { 1 -> p.low; 2 -> p.medium; 3 -> p.high; else -> null } }

    fun network(): Net {
        val cm = MessaApp.instance.getSystemService(ConnectivityManager::class.java) ?: return Net.Wifi
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return Net.Wifi
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Net.Wifi
            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING) -> Net.Roaming
            else -> Net.Mobile
        }
    }

    /** Fayl avtomatik yuklanadimi. To'plamlar hali kelmagan bo'lsa - ruxsat (eski xatti-harakat). */
    fun allow(kind: Kind, size: Long): Boolean {
        ensure()
        val level = levels.value[network()] ?: 2
        if (level == 0) return false
        val s = settingsFor(level) ?: return true
        if (!s.isAutoDownloadEnabled) return false
        val max = when (kind) { Kind.Photo -> s.maxPhotoFileSize.toLong(); Kind.Video -> s.maxVideoFileSize; Kind.File -> s.maxOtherFileSize }
        return size in 1..max || (size == 0L && kind == Kind.Photo)
    }
}

@Composable
fun AutoDownloadScreen() {
    AutoDl.ensure()
    val levels by AutoDl.levels.collectAsState()
    val presets by AutoDl.presets.collectAsState()
    var edit by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<AutoDl.Net?>(null) }
    val names = listOf(t(R.string.off), t(R.string.preset_low), t(R.string.preset_medium), t(R.string.preset_high))
    val nets = listOf(AutoDl.Net.Wifi to (t(R.string.on_wifi) to R.drawable.ic_language), AutoDl.Net.Mobile to (t(R.string.on_mobile) to R.drawable.ic_call), AutoDl.Net.Roaming to (t(R.string.on_roaming) to R.drawable.ic_public))
    Page(t(R.string.auto_download)) {
        Text(t(R.string.auto_download_about), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        SegmentedGroup(nets.map { (n, p) -> Row3(p.first, describe(AutoDl.settingsFor(levels[n] ?: 0)), p.second, value = names[levels[n] ?: 0]) { edit = n } })
        if (presets == null) Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { LoadingIndicator() }
    }
    edit?.let { n ->
        androidx.compose.material3.AlertDialog(
            { edit = null }, icon = { Ic(R.drawable.ic_download) }, title = { Text(nets.first { it.first == n }.second.first) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    names.forEachIndexed { i, label ->
                        Surface({ AutoDl.set(n, i); edit = null }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = if (levels[n] == i) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent) {
                            Column(Modifier.padding(14.dp)) { Text(label, style = MaterialTheme.typography.bodyLargeEmphasized); describe(AutoDl.settingsFor(i))?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                        }
                    }
                }
            },
            confirmButton = { androidx.compose.material3.TextButton({ edit = null }) { Text(t(R.string.close)) } },
        )
    }
}

private fun describe(s: TdApi.AutoDownloadSettings?): String? = s?.let {
    t(R.string.autodl_limits, uz.messa.app.td.Fmt.size(it.maxPhotoFileSize.toLong()), uz.messa.app.td.Fmt.size(it.maxVideoFileSize), uz.messa.app.td.Fmt.size(it.maxOtherFileSize))
}
