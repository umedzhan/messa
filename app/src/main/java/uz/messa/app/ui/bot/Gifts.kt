package uz.messa.app.ui.bot

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.draw.alpha
import uz.messa.app.ui.common.Ic
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.senderName
import uz.messa.app.ui.common.SectionTitle
import uz.messa.app.ui.media.StickerView

/** Profildagi olingan sovg'alar. [mine] - o'z profilim: yashirilganlar ham ko'rinadi, boshqarish va sotib olish mumkin. */
@Composable
fun GiftsRow(owner: TdApi.MessageSender, mine: Boolean = false, grid: Boolean = false) {
    val context = LocalContext.current
    val app = context.messa
    var version by remember { mutableIntStateOf(0) }
    var shop by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<TdApi.ReceivedGift?>(null) }
    val gifts by produceState<List<TdApi.ReceivedGift>?>(null, owner, version) {
        value = app.td.tryOrNull(TdApi.GetReceivedGifts("", owner, 0, false, false, false, false, false, false, false, false, false, "", 60))?.gifts?.toList().orEmpty()
    }
    val l = gifts ?: return
    if (l.isEmpty() && !mine && !grid) return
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
    open?.let { g -> GiftSheet(remember(g) { GiftInfo.of(g, owner, mine) }, owner, if (mine) l.filter { it.isPinned }.map { it.receivedGiftId } else null, { version++ }) { open = null } }
}

internal fun TdApi.Sticker.customEmojiOrZero(): Long = (fullType as? TdApi.StickerFullTypeCustomEmoji)?.customEmojiId ?: 0L
