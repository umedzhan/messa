package uz.messa.app.ui.bot

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import uz.messa.app.ui.common.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.Store
import uz.messa.app.td.TdException
import uz.messa.app.td.senderName
import uz.messa.app.td.title
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.common.SenderAvatar
import uz.messa.app.ui.common.copyText
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.emoji.EmojiText
import uz.messa.app.ui.media.StickerView
import uz.messa.app.ui.profile.UpgradedGiftArt
import uz.messa.app.ui.profile.rarity

/** Sovg'aning yagona ko'rinishi: profildan, chat xabaridan yoki t.me/nft havolasidan ochiladi. [mine] - boshqarish huquqi bor. */
class GiftInfo(
    val gift: TdApi.Gift?, val nft: TdApi.UpgradedGift?, val id: String = "", val sender: TdApi.MessageSender? = null, val receiver: TdApi.MessageSender? = null,
    val text: TdApi.FormattedText? = null, val date: Int = 0, val mine: Boolean = false, val outgoing: Boolean = false, val isPrivate: Boolean = false, val isSaved: Boolean = true, val isPinned: Boolean = false,
    val canUpgrade: Boolean = false, val canTransfer: Boolean = false, val sell: Long = 0, val prepaid: Long = 0, val transferStars: Long = 0, val transferDate: Int = 0, val note: String? = null,
) {
    companion object {
        fun of(g: TdApi.ReceivedGift, owner: TdApi.MessageSender?, mine: Boolean) = GiftInfo(
            (g.gift as? TdApi.SentGiftRegular)?.gift, (g.gift as? TdApi.SentGiftUpgraded)?.gift, g.receivedGiftId, g.senderId, owner, g.text, g.date, mine, false, g.isPrivate, g.isSaved, g.isPinned,
            g.canBeUpgraded, g.canBeTransferred, g.sellStarCount, g.prepaidUpgradeStarCount, g.transferStarCount, g.nextTransferDate, if (g.wasRefunded) t(R.string.gift_refunded) else null,
        )

        /** Sovg'a xabari; boshqa turdagi xabar uchun null. */
        fun of(m: TdApi.Message, self: Long): GiftInfo? = when (val c = m.content) {
            is TdApi.MessageGift -> {
                val mine = !m.isOutgoing && c.receivedGiftId.isNotEmpty() && (c.receiverId == null || Store.senderId(c.receiverId) == self) && !c.wasConverted && !c.wasUpgraded && !c.wasRefunded
                GiftInfo(c.gift, null, c.receivedGiftId, c.senderId ?: m.senderId, c.receiverId, c.text, m.date, mine, m.isOutgoing, c.isPrivate, c.isSaved, false, c.canBeUpgraded, false, c.sellStarCount, c.prepaidUpgradeStarCount,
                    note = when { c.wasRefunded -> t(R.string.gift_refunded); c.wasConverted -> t(R.string.gift_converted, c.sellStarCount); c.wasUpgraded -> t(R.string.gift_was_upgraded); else -> null })
            }
            is TdApi.MessageUpgradedGift -> {
                val mine = !m.isOutgoing && c.receivedGiftId.isNotEmpty() && !c.wasTransferred && (c.receiverId == null || Store.senderId(c.receiverId) == self)
                GiftInfo(null, c.gift, c.receivedGiftId, c.senderId ?: m.senderId, c.receiverId, c.text, m.date, mine, m.isOutgoing, c.isPrivate, c.isSaved, false, false, c.canBeTransferred, 0, 0, c.transferStarCount, c.nextTransferDate,
                    if (c.wasTransferred) t(R.string.gift_was_transferred) else null)
            }
            else -> null
        }
    }
}

class InfoRow(val label: String, val value: String, val badge: String? = null, val who: TdApi.MessageSender? = null, val onClick: (() -> Unit)? = null)

/** Ikki ustunli jadval: qatorlar orasi ajratilgan, chetki burchaklar yumaloq. */
@Composable
fun InfoTable(rows: List<InfoRow>, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge), Arrangement.spacedBy(2.dp)) {
    val c = MaterialTheme.colorScheme
    rows.forEach { r ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(c.surfaceContainerHigh).let { m -> r.onClick?.let { m.clickable(onClick = it) } ?: m }.heightIn(min = 48.dp).padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(r.label, Modifier.width(104.dp), color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            if (r.who != null) SenderAvatar(r.who, 24.dp, Modifier.padding(end = 0.dp))
            Text(r.value, Modifier.weight(1f).padding(start = if (r.who != null) 8.dp else 0.dp), color = if (r.onClick != null) c.primary else Color.Unspecified, style = MaterialTheme.typography.bodyMediumEmphasized)
            if (!r.badge.isNullOrEmpty()) Text(r.badge, Modifier.padding(start = 8.dp).clip(CircleShape).background(c.primaryContainer).padding(horizontal = 10.dp, vertical = 3.dp), color = c.onPrimaryContainer, style = MaterialTheme.typography.labelMediumEmphasized)
        }
    }
}

/**
 * Sovg'a oynasi. [pins] - profilda qadalganlar (faqat o'z profilidan ochilganda), [changed] - ro'yxatni yangilash kerak.
 */
@Composable
fun GiftSheet(info: GiftInfo, owner: TdApi.MessageSender? = null, pins: List<String>? = null, changed: () -> Unit = {}, close: () -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val sheet = rememberModalBottomSheetState(true)
    var g by remember(info) { mutableStateOf(info) }
    var step by remember { mutableStateOf("") }
    var to by remember { mutableStateOf<TdApi.Chat?>(null) }
    fun hide(then: () -> Unit = {}) { scope.launch { sheet.hide() }.invokeOnCompletion { close(); then() } }
    fun run(f: TdApi.Function<*>, ok: String? = null) { scope.launch { try { app.td.send(f); ok?.let { context.toast(it) }; changed(); hide() } catch (e: TdException) { context.toast(e.message.orEmpty()) } } }
    fun profile(s: TdApi.MessageSender) { hide { nav.go(Route.Profile(Store.senderId(s))) } }
    /** Foydalanuvchi bilan chat hali ochilmagan bo'lishi mumkin - avval yaratiladi. */
    fun open(s: TdApi.MessageSender) { scope.launch { if (s is TdApi.MessageSenderUser) app.td.tryOrNull(TdApi.CreatePrivateChat(s.userId, false)); profile(s) } }
    fun link() = "https://t.me/nft/${g.nft?.name}"

    ModalBottomSheet(close, sheetState = sheet, dragHandle = null, contentWindowInsets = { WindowInsets(0) }) {
        AnimatedContent(step == "upgrade", label = "gift") { up ->
            if (up) UpgradePane(g, { step = "" }) { g = it; step = ""; changed() }
            else Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
                val nft = g.nft
                if (nft != null) NftHeader(nft, g.mine, { hide() }, { step = "transfer" }.takeIf { g.mine && g.canTransfer }, {
                    run(TdApi.SetEmojiStatus(TdApi.EmojiStatus(TdApi.EmojiStatusTypeUpgradedGift(nft.id, nft.title, nft.name, nft.model.sticker.customEmojiOrZero(), nft.symbol.sticker.customEmojiOrZero(), nft.backdrop.colors), 0)), t(R.string.status_set))
                }, { step = "share" }, { context.copyText(link()) })
                else GiftHeader(g) { hide() }
                Column(Modifier.padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
                    g.note?.let { Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, MaterialTheme.colorScheme.tertiaryContainer) { Text(it, Modifier.padding(16.dp, 12.dp), style = MaterialTheme.typography.bodyMedium) } }
                    if (nft != null) NftTable(nft, ::open) else InfoTable(buildList {
                        g.sender?.let { s -> add(InfoRow(t(R.string.gift_sender), app.store.senderName(s), who = s) { open(s) }) } ?: add(InfoRow(t(R.string.gift_sender), t(R.string.gift_sender_hidden)))
                        g.receiver?.let { s -> add(InfoRow(t(R.string.gift_receiver), app.store.senderName(s), who = s) { open(s) }) }
                        if (g.date > 0) add(InfoRow(t(R.string.gift_date), Fmt.full(g.date)))
                        g.gift?.let { x ->
                            add(InfoRow(t(R.string.gift_value), "⭐ ${x.starCount}"))
                            x.overallLimits?.takeIf { it.totalCount > 0 }?.let { l -> add(InfoRow(t(R.string.gift_available), t(R.string.gift_left_of, Fmt.count(l.remainingCount), Fmt.count(l.totalCount)))) }
                        }
                        if (g.mine) add(InfoRow(t(R.string.gift_visibility), if (g.isSaved) t(R.string.gift_visible) else t(R.string.hidden_from_profile)))
                    })
                    if (g.mine && g.id.isNotEmpty()) {
                        if (g.canUpgrade) Button({ step = "upgrade" }, ButtonDefaults.shapes(), Modifier.fillMaxWidth().height(56.dp)) {
                            Ic(R.drawable.ic_auto_awesome, null, Modifier.size(20.dp)); Text(if (g.prepaid > 0) t(R.string.upgrade_gift_free) else t(R.string.upgrade_gift), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMediumEmphasized)
                        }
                        SegmentedGroup(buildList {
                            add(Row3(if (g.isSaved) t(R.string.hide_from_profile) else t(R.string.show_on_profile), icon = if (g.isSaved) R.drawable.ic_visibility_off else R.drawable.ic_visibility) { run(TdApi.ToggleGiftIsSaved(g.id, !g.isSaved), t(R.string.done)) })
                            if (g.isSaved && pins != null && owner != null) add(Row3(if (g.isPinned) t(R.string.unpin) else t(R.string.pin), icon = R.drawable.ic_push_pin) {
                                run(TdApi.SetPinnedGifts(owner, (if (g.isPinned) pins - g.id else (listOf(g.id) + pins).take(6)).toTypedArray()))
                            })
                            if (g.sell > 0) add(Row3(t(R.string.sell_gift_for, g.sell), icon = R.drawable.ic_star, danger = true) { step = "sell" })
                        }, Modifier.outdent())
                        if (nft != null && !g.canTransfer && g.transferDate > System.currentTimeMillis() / 1000) Text(t(R.string.gift_transfer_from, Fmt.full(g.transferDate)), Modifier.padding(horizontal = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    when (step) {
        "sell" -> Confirm(t(R.string.sell_gift_for, g.sell), t(R.string.sell_gift_text), t(R.string.confirm), { step = "" }) { step = ""; run(TdApi.SellGift("", g.id), t(R.string.done)) }
        "share" -> ChatPickerDialog(t(R.string.share), 10, { canPost(app.store, it) }, { step = "" }) { l ->
            step = ""
            scope.launch {
                try { l.forEach { c -> app.td.send(TdApi.SendMessage(c.id, null, null, null, null, TdApi.InputMessageText(TdApi.FormattedText(link(), emptyArray()), null, false))) }; context.toast(t(R.string.sent)) } catch (e: TdException) { context.toast(e.message.orEmpty()) }
            }
        }
        "transfer" -> ChatPickerDialog(t(R.string.transfer_gift), 1, { giftable(app.store, it) }, { step = "" }, t(R.string.next)) { l -> to = l.firstOrNull(); step = if (to != null) "transferAsk" else "" }
        "transferAsk" -> to?.let { c ->
            Confirm(t(R.string.transfer_gift), t(R.string.transfer_gift_ask, g.nft?.let { "${it.title} #${it.number}" }.orEmpty(), app.store.title(c)), if (g.transferStars > 0) "⭐ ${g.transferStars}" else t(R.string.confirm), { step = "" }) {
                step = ""; run(TdApi.TransferGift("", g.id, TdApi.MessageSenderUser(Store.userId(c)), g.transferStars), t(R.string.done))
            }
        }
    }
}

/** Matn yozsa bo'ladigan chat: kanalda faqat admin. */
private fun canPost(store: Store, c: TdApi.Chat): Boolean {
    val sg = store.supergroup(c)
    val admin = sg?.status.let { it is TdApi.ChatMemberStatusCreator || it is TdApi.ChatMemberStatusAdministrator }
    return if (sg?.isChannel == true) admin else admin || c.permissions?.canSendBasicMessages != false
}

/** Sovg'a olishi mumkin bo'lgan suhbatdosh: oddiy odam, o'zim emas. */
fun giftable(store: Store, c: TdApi.Chat) = c.type is TdApi.ChatTypePrivate && store.user(c)?.type is TdApi.UserTypeRegular && !store.isSelf(c)

/** SegmentedGroup o'zi 16dp chekinadi; varaqda jadval bilan bir chiziqda turishi uchun qaytariladi. */
internal fun Modifier.outdent() = layout { m, c ->
    val d = 16.dp.roundToPx()
    val p = m.measure(c.copy(maxWidth = c.maxWidth + d * 2, minWidth = 0))
    layout(c.maxWidth, p.height) { p.place(-d, 0) }
}

@Composable
private fun Confirm(title: String, text: String, ok: String, close: () -> Unit, done: () -> Unit) = AlertDialog(
    close, title = { Text(title) }, text = { Text(text) },
    confirmButton = { Button(done, ButtonDefaults.shapes()) { Text(ok) } }, dismissButton = { TextButton(close, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
)

@Composable
private fun NftTable(n: TdApi.UpgradedGift, open: (TdApi.MessageSender) -> Unit) {
    val store = LocalContext.current.messa.store
    InfoTable(buildList {
        val o = n.ownerId
        if (o != null) add(InfoRow(t(R.string.gift_owner), store.senderName(o), who = o) { open(o) })
        else (n.ownerName.orEmpty().ifEmpty { n.ownerAddress.orEmpty().let { if (it.length > 16) it.take(8) + "…" + it.takeLast(6) else it } }).takeIf { it.isNotEmpty() }?.let { add(InfoRow(t(R.string.gift_owner), it)) }
        add(InfoRow(t(R.string.nft_model), n.model.name, rarity(n.model.rarity)))
        add(InfoRow(t(R.string.nft_backdrop), n.backdrop.name, rarity(n.backdrop.rarity)))
        add(InfoRow(t(R.string.nft_symbol), n.symbol.name, rarity(n.symbol.rarity)))
        add(InfoRow(t(R.string.nft_issued), t(R.string.gift_left_of, Fmt.count(n.totalUpgradedCount), Fmt.count(n.maxUpgradedCount))))
        if (n.valueAmount > 0 && !n.valueCurrency.isNullOrEmpty()) add(InfoRow(t(R.string.gift_value), "≈ " + price(n.valueCurrency, n.valueAmount)))
    })
    n.originalDetails?.let { d ->
        val who = d.senderId?.let { store.senderName(it) }; val to = store.senderName(d.receiverId)
        val s = if (who != null) t(R.string.nft_original_from, who, to, Fmt.full(d.date)) else t(R.string.nft_original, to, Fmt.full(d.date))
        Text(s + d.text?.text?.takeIf { it.isNotEmpty() }?.let { "\n«$it»" }.orEmpty(), Modifier.fillMaxWidth().padding(horizontal = 16.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

/** NFT tepasi: jonli sahna, nomi, raqami va tezkor amallar. */
@Composable
private fun NftHeader(n: TdApi.UpgradedGift, mine: Boolean, close: () -> Unit, transfer: (() -> Unit)?, wear: () -> Unit, share: () -> Unit, copy: () -> Unit) {
    val fg = Color.White; val sub = giftColor(n.backdrop.colors.textColor)
    NftStage(n.model.sticker, n.symbol.sticker, n.backdrop.colors, Modifier.fillMaxWidth().aspectRatio(.92f), centerY = .36f) {
        Box(Modifier.align(Alignment.TopEnd).padding(12.dp).clip(CircleShape).background(Color.Black.copy(alpha = .18f))) { IcButton(R.drawable.ic_close, t(R.string.close), tint = fg, onClick = close) }
        Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp).padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(n.title, color = fg, style = MaterialTheme.typography.headlineMediumEmphasized, textAlign = TextAlign.Center)
            Text(t(R.string.nft_collectible, n.number), color = sub, style = MaterialTheme.typography.titleMedium)
            Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp)) {
                @Composable fun act(icon: Int, label: String, f: () -> Unit) = Column(
                    Modifier.weight(1f).clip(MaterialTheme.shapes.large).background(Color.White.copy(alpha = .16f)).clickable(onClick = f).padding(vertical = 10.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally,
                ) { Ic(icon, null, Modifier.size(24.dp), fg); Text(label, Modifier.padding(top = 2.dp), color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMediumEmphasized) }
                if (transfer != null) act(R.drawable.ic_forward, t(R.string.gift_transfer_short), transfer)
                if (mine) act(R.drawable.ic_mood, t(R.string.gift_wear_short), wear)
                if (!n.name.isNullOrEmpty()) { act(R.drawable.ic_share, t(R.string.share), share); act(R.drawable.ic_link, t(R.string.link), copy) }
            }
        }
    }
}

/** Oddiy sovg'a tepasi: prujinali stiker, kimdan ekani va tilak. */
@Composable
private fun GiftHeader(g: GiftInfo, close: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val store = LocalContext.current.messa.store
    val bg = g.gift?.background
    val fg = if (bg != null) giftColor(bg.textColor) else c.onSurface
    val brush = if (bg != null) Brush.radialGradient(listOf(giftColor(bg.centerColor), giftColor(bg.edgeColor))) else Brush.verticalGradient(listOf(c.primaryContainer, c.surfaceContainerLow))
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(.5f, 160f)) }
    Box(Modifier.fillMaxWidth().background(brush)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 32.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            g.gift?.sticker?.let { StickerView(it, Modifier.size(168.dp).graphicsLayer { scaleX = .3f + .7f * pop.value; scaleY = scaleX; translationY = (1f - pop.value) * 60.dp.toPx(); alpha = (pop.value * 2).coerceIn(0f, 1f) }, px = 512) }
            val title = when {
                g.outgoing -> t(R.string.gift_you_sent)
                g.sender != null -> t(R.string.gift_from, store.senderName(g.sender))
                else -> t(R.string.gift_anonymous)
            }
            Text(title, Modifier.padding(top = 12.dp), color = fg, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
            g.text?.takeIf { it.text.isNotEmpty() }?.let { x ->
                Surface(Modifier.padding(top = 12.dp), RoundedCornerShape(24.dp), c.surface.copy(alpha = .7f), c.onSurface) { EmojiText(x, Modifier.padding(16.dp, 10.dp), style = MaterialTheme.typography.bodyLarge) }
            }
            if (g.isPrivate) Text(t(R.string.gift_private_note), Modifier.padding(top = 8.dp), color = if (bg != null) fg else c.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
        Box(Modifier.align(Alignment.TopEnd).padding(12.dp).clip(CircleShape).background(c.surface.copy(alpha = .5f))) { IcButton(R.drawable.ic_close, t(R.string.close), onClick = close) }
    }
}

/** NFT'ga aylantirish: variantlar almashib turadi, tasdiqlangach baraban aylanib haqiqiy natijada to'xtaydi. */
@Composable
private fun UpgradePane(g: GiftInfo, back: () -> Unit, done: (GiftInfo) -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    val stars by app.store.stars.collectAsState()
    val x = g.gift ?: return
    var error by remember { mutableStateOf<String?>(null) }
    val p by produceState<TdApi.GiftUpgradePreview?>(null) { try { value = app.td.send(TdApi.GetGiftUpgradePreview(x.id)) } catch (e: TdException) { error = e.message } }
    var i by remember { mutableIntStateOf(0) }
    var keep by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var speed by remember { mutableStateOf(1_800L) }
    LaunchedEffect(p) { if (p != null) while (true) { delay(speed); i++ } }
    val prev = p
    if (prev == null || prev.models.isEmpty() || prev.symbols.isEmpty() || prev.backdrops.isEmpty()) {
        Box(Modifier.fillMaxWidth().height(320.dp), Alignment.Center) {
            if (error == null && prev == null) LoadingIndicator() else Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(error ?: t(R.string.gift_upgrade_unavailable), Modifier.padding(24.dp), textAlign = TextAlign.Center); TextButton(back, ButtonDefaults.shapes()) { Text(t(R.string.back)) } }
        }
        return
    }
    val price = if (g.prepaid > 0) 0L else prev.prices.lastOrNull { it.date <= System.currentTimeMillis() / 1000 }?.starCount ?: prev.prices.firstOrNull()?.starCount ?: x.upgradeStarCount
    fun go() {
        if (busy) return
        busy = true
        scope.launch {
            try {
                speed = 110
                val r = app.td.send(TdApi.UpgradeGift("", g.id, keep, price))
                // Baraban sekinlashib, natijaga kelib to'xtaydi
                for (d in listOf(700L to 110L, 500L to 200L, 700L to 360L)) { speed = d.second; delay(d.first) }
                done(GiftInfo(null, r.gift, r.receivedGiftId, g.sender, g.receiver, g.text, g.date, true, isSaved = r.isSaved, canTransfer = r.canBeTransferred, transferStars = r.transferStarCount, transferDate = r.nextTransferDate))
            } catch (e: TdException) { context.toast(e.message.orEmpty()); speed = 1_800; busy = false }
        }
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        val m = prev.models[i % prev.models.size]; val b = prev.backdrops[(i * 7) % prev.backdrops.size]; val s = prev.symbols[(i * 3) % prev.symbols.size]
        NftStage(m.sticker, s.sticker, b.colors, Modifier.fillMaxWidth().aspectRatio(1.05f), centerY = .38f) {
            if (!busy) Box(Modifier.align(Alignment.TopStart).padding(12.dp).clip(CircleShape).background(Color.Black.copy(alpha = .18f))) { IcButton(R.drawable.ic_arrow_back, t(R.string.back), tint = Color.White, onClick = back) }
            Column(Modifier.align(Alignment.BottomCenter).padding(24.dp, 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (busy) t(R.string.gift_upgrading) else t(R.string.gift_make_unique), color = Color.White, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
                Text("${m.name} · ${b.name} · ${s.name}", color = giftColor(b.colors.textColor), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Column(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(14.dp)) {
                Perk(R.drawable.ic_auto_awesome, t(R.string.gift_perk_unique), t(R.string.gift_perk_unique_text))
                Perk(R.drawable.ic_forward, t(R.string.gift_perk_transfer), t(R.string.gift_perk_transfer_text))
                Perk(R.drawable.ic_mood, t(R.string.gift_perk_wear), t(R.string.gift_perk_wear_text))
            }
            SegmentedGroup(listOf(Row3(t(R.string.gift_keep_details), t(R.string.gift_keep_details_text), checked = keep) { if (!busy) keep = !keep }), Modifier.outdent())
            Button({ go() }, ButtonDefaults.shapes(), Modifier.fillMaxWidth().height(56.dp), enabled = !busy && stars >= price) {
                if (busy) LoadingIndicator() else Text(if (price > 0) t(R.string.gift_upgrade_for, price) else t(R.string.upgrade_gift_free), style = MaterialTheme.typography.titleMediumEmphasized)
            }
            if (stars < price) Text(t(R.string.not_enough_stars), Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Perk(icon: Int, title: String, text: String) = Row {
    Ic(icon, null, Modifier.padding(top = 2.dp).size(24.dp), MaterialTheme.colorScheme.primary)
    Column(Modifier.padding(start = 16.dp)) { Text(title, style = MaterialTheme.typography.titleMediumEmphasized); Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
}

fun isGift(c: TdApi.MessageContent) = c is TdApi.MessageGift || c is TdApi.MessageUpgradedGift || c is TdApi.MessageGiftedPremium

/** Chatdagi sovg'a kartasi; bosilganda sovg'a oynasi ochiladi. */
@Composable
fun GiftBubble(m: TdApi.Message) {
    val store = LocalContext.current.messa.store
    val nav = LocalNav.current
    var open by remember(m.id) { mutableStateOf(false) }
    val info = remember(m) { GiftInfo.of(m, store.selfId) }
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), Alignment.Center) {
        val nft = info?.nft
        if (nft != null) Box(Modifier.width(264.dp).clip(RoundedCornerShape(28.dp)).clickable { open = true }) {
            UpgradedGiftArt(nft, Modifier.matchParentSize(), model = false)
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                StickerView(nft.model.sticker, Modifier.size(128.dp))
                Text(if (m.isOutgoing) t(R.string.gift_you_sent) else t(R.string.gift_from, store.senderName(info.sender)), Modifier.padding(top = 8.dp), color = giftColor(nft.backdrop.colors.textColor), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                Text("${nft.title} #${nft.number}", color = Color.White, style = MaterialTheme.typography.titleLargeEmphasized, textAlign = TextAlign.Center)
                Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(2.dp)) {
                    listOf(t(R.string.nft_model) to nft.model.name, t(R.string.nft_backdrop) to nft.backdrop.name, t(R.string.nft_symbol) to nft.symbol.name).forEach { (k, v) ->
                        Row { Text(k, Modifier.width(72.dp), color = giftColor(nft.backdrop.colors.textColor), style = MaterialTheme.typography.bodySmall); Text(v, color = Color.White, style = MaterialTheme.typography.bodySmallEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
                Text(t(R.string.gift_view), Modifier.padding(top = 12.dp).clip(CircleShape).background(Color.White.copy(alpha = .2f)).padding(horizontal = 20.dp, vertical = 8.dp), color = Color.White, style = MaterialTheme.typography.labelLargeEmphasized)
            }
        } else GiftCard(
            sticker = info?.gift?.sticker ?: (m.content as? TdApi.MessageGiftedPremium)?.sticker,
            title = if (m.isOutgoing) t(R.string.gift_you_sent) else t(R.string.gift_from, store.senderName(info?.sender ?: m.senderId)),
            text = info?.text ?: (m.content as? TdApi.MessageGiftedPremium)?.text, badge = when { info?.gift?.overallLimits != null -> t(R.string.gift_limited); else -> null },
            sub = (m.content as? TdApi.MessageGiftedPremium)?.let { t(R.string.premium_months, it.monthCount) } ?: info?.note ?: info?.gift?.let { "⭐ ${it.starCount}" },
            action = if (info?.mine == true && info.canUpgrade) t(R.string.upgrade_gift) else t(R.string.gift_view), colors = c.surfaceContainerHigh to c.onSurface,
        ) { if (info != null) open = true else nav.go(Route.Premium) }
    }
    if (open && info != null) GiftSheet(info) { open = false }
}

/** Oddiy sovg'a kartasi: chatda va yuborishdan oldingi ko'rinishda bir xil. */
@Composable
fun GiftCard(sticker: TdApi.Sticker?, title: String, text: TdApi.FormattedText?, sub: String?, badge: String?, action: String?, colors: Pair<Color, Color>, onClick: (() -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.widthIn(max = 264.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(colors.first).let { m -> onClick?.let { m.clickable(onClick = it) } ?: m }) {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (sticker != null) StickerView(sticker, Modifier.size(120.dp)) else Ic(R.drawable.ic_card_giftcard, null, Modifier.padding(12.dp).size(72.dp), c.primary)
            Text(title, Modifier.padding(top = 8.dp), color = colors.second, style = MaterialTheme.typography.titleMediumEmphasized, textAlign = TextAlign.Center)
            if (sub != null) Text(sub, color = c.primary, style = MaterialTheme.typography.labelLargeEmphasized, textAlign = TextAlign.Center)
            if (text != null && text.text.isNotEmpty()) EmojiText(text, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center), color = colors.second)
            if (action != null) Text(action, Modifier.padding(top = 12.dp).clip(CircleShape).background(c.primaryContainer).padding(horizontal = 20.dp, vertical = 8.dp), color = c.onPrimaryContainer, style = MaterialTheme.typography.labelLargeEmphasized)
        }
        if (badge != null) Text(badge, Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(bottomStart = 16.dp)).background(c.tertiary).padding(horizontal = 12.dp, vertical = 4.dp), color = c.onTertiary, style = MaterialTheme.typography.labelSmallEmphasized)
    }
}
