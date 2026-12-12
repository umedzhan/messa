package uz.messa.app.ui.bot

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.draw.alpha
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.copyText
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.TdException
import uz.messa.app.td.senderName
import uz.messa.app.ui.common.SectionTitle
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.media.StickerView

/** Profildagi olingan sovg'alar. [mine] - o'z profilim: yashirilganlar ham ko'rinadi, boshqarish va sotib olish mumkin. */
@Composable
fun GiftsRow(owner: TdApi.MessageSender, mine: Boolean = false, grid: Boolean = false) {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    var shop by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<TdApi.ReceivedGift?>(null) }
    var sell by remember { mutableStateOf<TdApi.ReceivedGift?>(null) }
    val gifts by produceState<List<TdApi.ReceivedGift>?>(null, owner, version) {
        value = app.td.tryOrNull(TdApi.GetReceivedGifts("", owner, 0, false, false, false, false, false, false, false, false, false, "", 60))?.gifts?.toList().orEmpty()
    }
    val l = gifts ?: return
    if (l.isEmpty() && !mine && !grid) return
    fun run(f: TdApi.Function<*>, ok: String? = null) = scope.launch { try { app.td.send(f); ok?.let { context.toast(it) }; version++ } catch (e: TdException) { context.toast(e.message.orEmpty()) } }
    @Composable fun ShopTile(m: Modifier) {
            Column(m.height(120.dp).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.primaryContainer).clickable { shop = true }.padding(8.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Ic(R.drawable.ic_add, null, Modifier.size(32.dp), MaterialTheme.colorScheme.onPrimaryContainer)
                Text(t(R.string.buy_gift), style = MaterialTheme.typography.labelMediumEmphasized, color = MaterialTheme.colorScheme.onPrimaryContainer, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
    }
    @Composable fun Tile(g: TdApi.ReceivedGift, m: Modifier) {
            Box(m.height(120.dp).clip(MaterialTheme.shapes.large).clickable { open = g }) {
                when (val s = g.gift) {
                    is TdApi.SentGiftRegular -> Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(8.dp).alpha(if (mine && !g.isSaved) .5f else 1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        s.gift.sticker?.let { StickerView(it, Modifier.size(64.dp)) }
                        Text("⭐ ${s.gift.starCount}", style = MaterialTheme.typography.labelMediumEmphasized)
                        g.senderId?.let { Text(app.store.senderName(it).substringBefore(' '), style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    }
                    is TdApi.SentGiftUpgraded -> Box(Modifier.fillMaxSize().alpha(if (mine && !g.isSaved) .5f else 1f)) {
                        uz.messa.app.ui.profile.UpgradedGiftArt(s.gift, Modifier.fillMaxSize())
                        Text("#${s.gift.number}", Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp), style = MaterialTheme.typography.labelSmallEmphasized, color = androidx.compose.ui.graphics.Color(0xFF000000.toInt() or s.gift.backdrop.colors.textColor))
                    }
                }
                if (g.isPinned) Ic(R.drawable.ic_push_pin_fill, null, Modifier.align(Alignment.TopStart).padding(6.dp).size(14.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                if (mine && !g.isSaved) Ic(R.drawable.ic_visibility_off, t(R.string.hidden_from_profile), Modifier.align(Alignment.TopEnd).padding(6.dp).size(16.dp), MaterialTheme.colorScheme.onSurfaceVariant)
            }
    }
    if (grid) {
        // Profil tablarida: 3 ustunli to'r
        val cells: List<TdApi.ReceivedGift?> = (if (mine) listOf<TdApi.ReceivedGift?>(null) else emptyList()) + l
        if (cells.isEmpty()) Text(t(R.string.empty), Modifier.fillMaxWidth().padding(24.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            cells.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { g -> if (g == null) ShopTile(Modifier.weight(1f)) else Tile(g, Modifier.weight(1f)) }
                    repeat(3 - row.size) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
                }
            }
        }
    } else {
        SectionTitle(if (l.isEmpty()) t(R.string.gift_short) else t(R.string.gifts_n, l.size))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (mine) item("shop") { ShopTile(Modifier.width(96.dp)) }
            items(l, { it.receivedGiftId.ifEmpty { it.date.toString() + it.hashCode() } }) { g -> Tile(g, Modifier.width(96.dp)) }
        }
    }
    if (shop) GiftShopSheet(owner) { shop = false; version++ }
    var transfer by remember { mutableStateOf<TdApi.ReceivedGift?>(null) }
    var upgrade by remember { mutableStateOf<Pair<TdApi.ReceivedGift, Long>?>(null) }
    open?.let { g ->
        ModalBottomSheet({ open = null }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val up = (g.gift as? TdApi.SentGiftUpgraded)?.gift
                if (up != null) {
                    uz.messa.app.ui.profile.UpgradedGiftArt(up, Modifier.size(180.dp).clip(MaterialTheme.shapes.extraLarge), animate = true)
                    Text(up.title, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headlineSmallEmphasized)
                    Text(t(R.string.nft_number, up.number, up.totalUpgradedCount, up.maxUpgradedCount), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(16.dp), Arrangement.spacedBy(8.dp)) {
                        @Composable fun attr(k: String, v: String, r: String) = Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(k, Modifier.width(96.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                            Text(v, Modifier.weight(1f), style = MaterialTheme.typography.bodyMediumEmphasized)
                            Text(r, Modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        val owner2 = up.ownerId?.let { app.store.senderName(it) } ?: up.ownerName
                        if (owner2.isNotEmpty()) Row { Text(t(R.string.gift_owner), Modifier.width(96.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium); Text(owner2, style = MaterialTheme.typography.bodyMediumEmphasized) }
                        attr(t(R.string.nft_model), up.model.name, uz.messa.app.ui.profile.rarity(up.model.rarity))
                        attr(t(R.string.nft_backdrop), up.backdrop.name, uz.messa.app.ui.profile.rarity(up.backdrop.rarity))
                        attr(t(R.string.nft_symbol), up.symbol.name, uz.messa.app.ui.profile.rarity(up.symbol.rarity))
                    }
                    if (up.name.isNotEmpty()) TextButton({ context.copyText("https://t.me/nft/${up.name}") }, ButtonDefaults.shapes()) { Ic(R.drawable.ic_link, null, Modifier.size(18.dp)); Text("t.me/nft/${up.name}", Modifier.padding(start = 6.dp)) }
                } else {
                    (g.gift as? TdApi.SentGiftRegular)?.gift?.sticker?.let { StickerView(it, Modifier.size(120.dp)) }
                }
                Text(g.senderId?.let { t(R.string.gift_from, app.store.senderName(it)) } ?: t(R.string.gift_short), Modifier.padding(top = 8.dp), style = if (up == null) MaterialTheme.typography.titleLargeEmphasized else MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                if (g.text.text.isNotEmpty()) Text(g.text.text, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text(uz.messa.app.td.Fmt.full(g.date), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (mine && g.receivedGiftId.isNotEmpty()) {
                    Spacer(Modifier.height(20.dp))
                    @Composable fun action(icon: Int, text: String, primary: Boolean = false, onClick: () -> Unit) =
                        if (primary) Button(onClick, ButtonDefaults.shapes(), Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp)) { Ic(icon, null, Modifier.size(20.dp)); Text(text, Modifier.padding(start = 8.dp)) }
                        else FilledTonalButton(onClick, ButtonDefaults.shapes(), Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp)) { Ic(icon, null, Modifier.size(20.dp)); Text(text, Modifier.padding(start = 8.dp)) }
                    if (up != null) action(R.drawable.ic_mood, t(R.string.wear_gift), primary = true) {
                        open = null
                        run(TdApi.SetEmojiStatus(TdApi.EmojiStatus(TdApi.EmojiStatusTypeUpgradedGift(up.id, up.title, up.name, up.model.sticker.customEmojiOrZero(), up.symbol.sticker.customEmojiOrZero(), up.backdrop.colors), 0)), t(R.string.status_set))
                    }
                    if (g.canBeUpgraded) action(R.drawable.ic_auto_awesome, t(R.string.upgrade_gift), primary = up == null) {
                        val x = g; open = null
                        scope.launch {
                            val price = if (x.prepaidUpgradeStarCount > 0) 0L else (x.gift as? TdApi.SentGiftRegular)?.gift?.let { app.td.tryOrNull(TdApi.GetGiftUpgradePreview(it.id))?.prices?.firstOrNull()?.starCount } ?: 0L
                            upgrade = x to price
                        }
                    }
                    action(if (g.isSaved) R.drawable.ic_visibility_off else R.drawable.ic_visibility, if (g.isSaved) t(R.string.hide_from_profile) else t(R.string.show_on_profile)) { val x = g; open = null; run(TdApi.ToggleGiftIsSaved(x.receivedGiftId, !x.isSaved)) }
                    if (g.isSaved) action(R.drawable.ic_push_pin, if (g.isPinned) t(R.string.unpin) else t(R.string.pin)) {
                        val x = g; open = null
                        val pinned = l.filter { it.isPinned }.map { it.receivedGiftId }
                        run(TdApi.SetPinnedGifts(owner, (if (x.isPinned) pinned - x.receivedGiftId else (listOf(x.receivedGiftId) + pinned).take(6)).toTypedArray()))
                    }
                    if (g.canBeTransferred) action(R.drawable.ic_forward, if (g.transferStarCount > 0) t(R.string.transfer_gift_for, g.transferStarCount) else t(R.string.transfer_gift)) { transfer = g; open = null }
                    if (g.sellStarCount > 0) OutlinedButton({ sell = g; open = null }, ButtonDefaults.shapes(), Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp)) { Text(t(R.string.sell_gift_for, g.sellStarCount)) }
                }
            }
        }
    }
    sell?.let { g ->
        AlertDialog(
            { sell = null }, title = { Text(t(R.string.sell_gift_for, g.sellStarCount)) }, text = { Text(t(R.string.sell_gift_text)) },
            confirmButton = { Button({ sell = null; run(TdApi.SellGift("", g.receivedGiftId), t(R.string.done)) }, ButtonDefaults.shapes()) { Text(t(R.string.confirm)) } },
            dismissButton = { TextButton({ sell = null }, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
        )
    }
    upgrade?.let { (g, price) ->
        AlertDialog(
            { upgrade = null }, icon = { Ic(R.drawable.ic_auto_awesome) }, title = { Text(t(R.string.upgrade_gift)) },
            text = { Text(if (price > 0) t(R.string.upgrade_gift_text_price, price) else t(R.string.upgrade_gift_text)) },
            confirmButton = { Button({ upgrade = null; run(TdApi.UpgradeGift("", g.receivedGiftId, true, price), t(R.string.done)) }, ButtonDefaults.shapes()) { Text(if (price > 0) "⭐ $price" else t(R.string.confirm)) } },
            dismissButton = { TextButton({ upgrade = null }, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
        )
    }
    transfer?.let { g ->
        ChatPickerDialog(t(R.string.transfer_gift), 1, { c -> c.type is TdApi.ChatTypePrivate && app.store.user(c)?.type is TdApi.UserTypeRegular && !app.store.isSelf(c) }, { transfer = null }) { picked ->
            transfer = null
            picked.firstOrNull()?.let { c -> run(TdApi.TransferGift("", g.receivedGiftId, TdApi.MessageSenderUser(uz.messa.app.td.Store.userId(c)), g.transferStarCount), t(R.string.done)) }
        }
    }
}

private fun TdApi.Sticker.customEmojiOrZero(): Long = (fullType as? TdApi.StickerFullTypeCustomEmoji)?.customEmojiId ?: 0L

/** Sovg'a do'koni: Stars bilan yuborish. */
@Composable
fun GiftShopSheet(owner: TdApi.MessageSender, close: () -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    val stars by app.store.stars.collectAsState()
    val gifts by produceState<List<TdApi.AvailableGift>?>(null) { value = app.td.tryOrNull(TdApi.GetAvailableGifts())?.gifts?.toList().orEmpty() }
    var pick by remember { mutableStateOf<TdApi.Gift?>(null) }
    ModalBottomSheet(close) {
        Text(t(R.string.send_gift), Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.headlineSmallEmphasized)
        Text(t(R.string.stars_balance, stars), Modifier.padding(horizontal = 24.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        val l = gifts
        if (l == null) Box(Modifier.fillMaxWidth().height(240.dp), Alignment.Center) { LoadingIndicator() }
        else LazyVerticalGrid(GridCells.Adaptive(104.dp), Modifier.fillMaxWidth().height(460.dp).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(l, { it.gift.id }) { a ->
                Column(Modifier.clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable { pick = a.gift }.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f)) { a.gift.sticker?.let { StickerView(it, Modifier.fillMaxSize(), animate = false) } }
                    Text("⭐ ${a.gift.starCount}", style = MaterialTheme.typography.labelLargeEmphasized, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
    pick?.let { g ->
        var text by remember { mutableStateOf("") }
        var hidden by remember { mutableStateOf(false) }
        AlertDialog(
            { pick = null }, title = { Text(t(R.string.send_gift_for, g.starCount)) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    g.sticker?.let { StickerView(it, Modifier.size(96.dp)) }
                    OutlinedTextField(text, { text = it.take(128) }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text(t(R.string.caption)) }, shape = MaterialTheme.shapes.large)
                    Row(Modifier.clickable { hidden = !hidden }, verticalAlignment = Alignment.CenterVertically) { Checkbox(hidden, { hidden = it }); Text(t(R.string.hide_my_name)) }
                    if (stars < g.starCount) Text(t(R.string.not_enough_stars), color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                Button({
                    val gift = g; pick = null
                    scope.launch { try { app.td.send(TdApi.SendGift(gift.id, owner, TdApi.FormattedText(text, emptyArray()), hidden, false)); context.toast(t(R.string.sent)); close() } catch (e: TdException) { context.toast(e.message.orEmpty()) } }
                }, ButtonDefaults.shapes(), enabled = stars >= g.starCount) { Text(t(R.string.send)) }
            },
            dismissButton = { TextButton({ pick = null }, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
        )
    }
}

@Composable
fun GiftMessageView(c: TdApi.MessageGift, sender: String) {
    Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        c.gift.sticker?.let { StickerView(it, Modifier.size(120.dp)) }
        Text(t(R.string.gift_from, sender), style = MaterialTheme.typography.titleSmallEmphasized)
        Text("⭐ ${c.gift.starCount}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        if (c.text.text.isNotEmpty()) Text(c.text.text, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
    }
}
