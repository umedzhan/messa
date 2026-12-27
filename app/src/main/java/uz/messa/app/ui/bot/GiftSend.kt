package uz.messa.app.ui.bot

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import uz.messa.app.ui.common.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.TdException
import uz.messa.app.td.senderName
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.common.SenderAvatar
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.media.StickerView

private const val TEXT_MAX = 128

/** Sotuvda qolganmi: umumiy va shaxsiy chegaralar hamda auksion hisobga olinadi. */
fun TdApi.Gift.available(): Boolean = auctionInfo == null && overallLimits.let { it == null || it.totalCount == 0 || it.remainingCount > 0 } && userLimits.let { it == null || it.totalCount == 0 || it.remainingCount > 0 }

private sealed interface Choice {
    data class G(val gift: TdApi.Gift) : Choice
    data class P(val option: TdApi.PremiumGiftPaymentOption) : Choice
}

/** Sovg'a yuborish: Premium obuna yoki yulduzli sovg'a tanlanadi, keyin tilak va sozlamalar bilan yuboriladi. */
@Composable
fun GiftShopSheet(owner: TdApi.MessageSender, close: () -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val stars by app.store.stars.collectAsState()
    val user = (owner as? TdApi.MessageSenderUser)?.userId
    val self = user == app.store.selfId
    val sheet = rememberModalBottomSheetState(true)
    val accepts by produceState<TdApi.AcceptedGiftTypes?>(null) { if (user != null && !self) value = app.td.tryOrNull(TdApi.GetUserFullInfo(user))?.giftSettings?.acceptedGiftTypes }
    val gifts by produceState<List<TdApi.AvailableGift>?>(null) { value = app.td.tryOrNull(TdApi.GetAvailableGifts())?.gifts?.filter { it.gift.auctionInfo == null }?.sortedBy { !it.gift.available() }.orEmpty() }
    val premium by produceState<List<TdApi.PremiumGiftPaymentOption>>(emptyList()) { if (user != null && !self) value = app.td.tryOrNull(TdApi.GetPremiumGiftPaymentOptions())?.options?.sortedBy { it.monthCount }.orEmpty() }
    var pick by remember { mutableStateOf<Choice?>(null) }
    var pay by remember { mutableStateOf<TdApi.InputInvoice?>(null) }
    fun hide(then: () -> Unit = {}) { scope.launch { sheet.hide() }.invokeOnCompletion { close(); then() } }

    ModalBottomSheet(close, sheetState = sheet, contentWindowInsets = { WindowInsets(0) }) {
        AnimatedContent(pick, Modifier.fillMaxHeight(.94f), contentKey = { it == null }, label = "shop") { p ->
            if (p == null) Shop(owner, self, stars, gifts?.filter { a -> accepts.let { it == null || if (a.gift.overallLimits != null) it.limitedGifts else it.unlimitedGifts } }, premium.takeIf { accepts?.premiumSubscription != false }.orEmpty(), { hide { nav.go(Route.Stars) } }) { c ->
                if (c is Choice.G && c.gift.isPremium && app.store.me?.isPremium != true) hide { nav.go(Route.Premium) }
                else if (c is Choice.G && c.gift.nextSendDate > System.currentTimeMillis() / 1000) context.toast(t(R.string.gift_send_from, uz.messa.app.td.Fmt.full(c.gift.nextSendDate)))
                else pick = c
            } else Customize(p, owner, self, stars, { pick = null }, { pay = it }) { hide { context.toast(t(R.string.gift_sent)) } }
        }
    }
    pay?.let { inv -> PaymentSheet(inv) { r -> pay = null; if (r == "paid") hide() } }
}

@Composable
private fun Shop(owner: TdApi.MessageSender, self: Boolean, stars: Long, gifts: List<TdApi.AvailableGift>?, premium: List<TdApi.PremiumGiftPaymentOption>, balance: () -> Unit, pick: (Choice) -> Unit) {
    val c = MaterialTheme.colorScheme
    val store = LocalContext.current.messa.store
    var filter by rememberSaveable { mutableStateOf(0L) }
    val all = gifts.orEmpty()
    // 0 - hammasi, -1 - cheklangan, -2 - tug'ilgan kun, musbat son - narxi
    val prices = remember(all) { all.filter { it.gift.available() }.map { it.gift.starCount }.distinct().sorted().take(8) }
    val shown = remember(all, filter) { when (filter) { 0L -> all; -1L -> all.filter { it.gift.overallLimits != null }; -2L -> all.filter { it.gift.isForBirthday }; else -> all.filter { it.gift.starCount == filter } } }
    LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item(span = { GridItemSpan(3) }) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                SenderAvatar(owner, 80.dp)
                Text(if (self) t(R.string.gift_for_me) else t(R.string.gift_for, store.senderName(owner)), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
                Row(Modifier.padding(top = 8.dp).clip(CircleShape).background(c.tertiaryContainer).clickable(onClick = balance).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t(R.string.stars_balance, stars), color = c.onTertiaryContainer, style = MaterialTheme.typography.labelLargeEmphasized)
                }
            }
        }
        if (premium.isNotEmpty()) {
            item(span = { GridItemSpan(3) }) { Head(t(R.string.gift_premium), t(R.string.gift_premium_text)) }
            items(premium, { "p${it.monthCount}${it.currency}" }) { o ->
                Column(Modifier.clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(PREMIUM)).clickable { pick(Choice.P(o)) }.padding(horizontal = 6.dp, vertical = 14.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val s = o.sticker
                    if (s != null) StickerView(s, Modifier.size(64.dp), animate = false) else Ic(R.drawable.ic_star_fill, null, Modifier.padding(8.dp).size(48.dp), Color.White)
                    Text(t(R.string.premium_months, o.monthCount), Modifier.padding(top = 4.dp), color = Color.White, style = MaterialTheme.typography.titleSmallEmphasized)
                    Text(if (o.discountPercentage > 0) "−${o.discountPercentage}%" else "", color = Color.White.copy(alpha = .85f), style = MaterialTheme.typography.labelMedium)
                    Text(if (o.starCount > 0) "⭐ ${o.starCount}" else price(o.currency, o.amount), Modifier.padding(top = 6.dp).clip(CircleShape).background(Color.White.copy(alpha = .22f)).padding(horizontal = 10.dp, vertical = 4.dp), color = Color.White, style = MaterialTheme.typography.labelMediumEmphasized, maxLines = 1)
                }
            }
        }
        item(span = { GridItemSpan(3) }) { Head(t(R.string.gift_stars), if (self) t(R.string.gift_stars_self_text) else t(R.string.gift_stars_text)) }
        if (all.isNotEmpty()) item(span = { GridItemSpan(3) }) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                @Composable fun chip(v: Long, label: String) = FilterChip(filter == v, { filter = v }, { Text(label) }, shape = CircleShape)
                chip(0, t(R.string.all))
                if (all.any { it.gift.overallLimits != null }) chip(-1, t(R.string.gift_limited))
                if (all.any { it.gift.isForBirthday }) chip(-2, t(R.string.birthday))
                prices.forEach { chip(it, "⭐ $it") }
            }
        }
        if (gifts == null) item(span = { GridItemSpan(3) }) { Box(Modifier.fillMaxWidth().height(200.dp), Alignment.Center) { LoadingIndicator() } }
        else if (shown.isEmpty()) item(span = { GridItemSpan(3) }) { Text(t(R.string.gift_none), Modifier.fillMaxWidth().padding(32.dp), textAlign = TextAlign.Center, color = c.onSurfaceVariant) }
        items(shown, { it.gift.id }) { a ->
            val g = a.gift; val ok = g.available()
            Box(Modifier.clip(RoundedCornerShape(24.dp)).background(c.surfaceContainerHigh).clickable(ok) { pick(Choice.G(g)) }) {
                Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp).alpha(if (ok) 1f else .45f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(80.dp).aspectRatio(1f)) { g.sticker?.let { StickerView(it, Modifier.fillMaxSize(), animate = false) } }
                    Text("⭐ ${g.starCount}", Modifier.padding(top = 6.dp).clip(CircleShape).background(c.primaryContainer).padding(horizontal = 12.dp, vertical = 5.dp), color = c.onPrimaryContainer, style = MaterialTheme.typography.labelLargeEmphasized)
                }
                val mark = when { !ok -> t(R.string.gift_sold_out) to c.error; g.isPremium -> "Premium" to Color(0xFF8A5BE8); g.overallLimits != null -> t(R.string.gift_limited) to c.tertiary; else -> null }
                if (mark != null) Text(mark.first, Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(bottomStart = 12.dp)).background(mark.second).padding(horizontal = 8.dp, vertical = 2.dp), color = if (g.isPremium && ok) Color.White else if (!ok) c.onError else c.onTertiary, style = MaterialTheme.typography.labelSmallEmphasized, maxLines = 1)
            }
        }
    }
}

val PREMIUM = listOf(Color(0xFF5B8DEF), Color(0xFF8A5BE8), Color(0xFFD9578F))

@Composable
private fun Head(title: String, text: String) = Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Text(title, style = MaterialTheme.typography.titleLargeEmphasized)
    Text(text, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
}

/** Ikkinchi qadam: chatda qanday ko'rinishi, tilak, maxfiylik va yangilash to'lovi. */
@Composable
private fun Customize(p: Choice, owner: TdApi.MessageSender, self: Boolean, stars: Long, back: () -> Unit, pay: (TdApi.InputInvoice) -> Unit, sent: () -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    var text by rememberSaveable { mutableStateOf("") }
    var hidden by rememberSaveable { mutableStateOf(false) }
    var upgrade by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    BackHandler { if (!busy) back() }
    val name = app.store.senderName(owner)
    val g = (p as? Choice.G)?.gift; val o = (p as? Choice.P)?.option
    val total = if (g != null) g.starCount + (if (upgrade) g.upgradeStarCount else 0) else o!!.starCount
    val card = total == 0L && o != null
    fun send() {
        if (busy) return
        val msg = TdApi.FormattedText(text.trim(), emptyArray())
        val user = (owner as? TdApi.MessageSenderUser)?.userId ?: 0
        if (card) { pay(TdApi.InputInvoiceTelegram(TdApi.TelegramPaymentPurposePremiumGift(o!!.currency, o.amount, user, o.monthCount, msg))); return }
        busy = true
        scope.launch {
            try {
                if (g != null) app.td.send(TdApi.SendGift(g.id, owner, msg, hidden, upgrade)) else app.td.send(TdApi.GiftPremiumWithStars(user, total, o!!.monthCount, msg))
                sent()
            } catch (e: TdException) { context.toast(e.message.orEmpty()); busy = false }
        }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IcButton(R.drawable.ic_arrow_back, t(R.string.back), onClick = { if (!busy) back() })
            Text(if (o != null) t(R.string.gift_premium) else t(R.string.send_gift), Modifier.padding(start = 4.dp), style = MaterialTheme.typography.titleLargeEmphasized)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(listOf(c.primaryContainer, c.tertiaryContainer))).padding(20.dp), Alignment.Center) {
                GiftCard(
                    g?.sticker ?: o?.sticker, if (hidden) t(R.string.gift_anonymous) else t(R.string.gift_from, app.store.senderName(TdApi.MessageSenderUser(app.store.selfId))),
                    TdApi.FormattedText(text.trim(), emptyArray()), if (o != null) "Telegram Premium · " + t(R.string.premium_months, o.monthCount) else null,
                    if (g?.overallLimits != null) t(R.string.gift_limited) else null, t(R.string.gift_view), c.surface to c.onSurface,
                )
            }
            OutlinedTextField(text, { text = it.take(TEXT_MAX) }, Modifier.fillMaxWidth(), label = { Text(t(R.string.gift_message)) }, supportingText = { Text("${text.length} / $TEXT_MAX") }, shape = RoundedCornerShape(24.dp), maxLines = 4)
            if (g != null) SegmentedGroup(buildList {
                add(Row3(t(R.string.hide_my_name), if (self) t(R.string.gift_hide_self_text) else t(R.string.gift_hide_text, name), R.drawable.ic_visibility_off, checked = hidden) { hidden = !hidden })
                if (g.upgradeStarCount > 0 && !self) add(Row3(t(R.string.gift_pay_upgrade, g.upgradeStarCount), t(R.string.gift_pay_upgrade_text, name), R.drawable.ic_auto_awesome, checked = upgrade) { upgrade = !upgrade })
            }, Modifier.outdent())
        }
        Column(Modifier.navigationBarsPadding().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val low = !card && stars < total
            if (low) Text(t(R.string.not_enough_stars) + " · " + t(R.string.stars_balance, stars), Modifier.padding(bottom = 8.dp), color = c.error, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            Button({ send() }, ButtonDefaults.shapes(), Modifier.fillMaxWidth().height(56.dp), enabled = !busy && !low) {
                if (busy) LoadingIndicator() else Text(if (card) t(R.string.gift_send_price, price(o!!.currency, o.amount)) else t(R.string.gift_send_price, "⭐ $total"), style = MaterialTheme.typography.titleMediumEmphasized)
            }
        }
    }
}
