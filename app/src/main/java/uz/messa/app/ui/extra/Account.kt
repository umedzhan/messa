package uz.messa.app.ui.extra

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.TdException
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.common.ChatAvatar
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SectionTitle
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.common.SenderAvatar
import uz.messa.app.ui.common.TdImage
import uz.messa.app.ui.common.copyText
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.emoji.PreviewText
import uz.messa.app.ui.settings.Page
import uz.messa.app.ui.stories.Connected
import java.io.File

// ---------------------------------------------------------------- Stars

private fun camel(s: String) = s.replace(Regex("([a-z])([A-Z])"), "$1 $2")

private fun starTypeTitle(ty: TdApi.StarTransactionType): String = when (ty) {
    is TdApi.StarTransactionTypeGooglePlayDeposit, is TdApi.StarTransactionTypeAppStoreDeposit, is TdApi.StarTransactionTypeFragmentDeposit, is TdApi.StarTransactionTypePremiumBotDeposit -> t(R.string.stars_topup)
    is TdApi.StarTransactionTypeGiveawayDeposit -> t(R.string.giveaway)
    is TdApi.StarTransactionTypeFragmentWithdrawal -> t(R.string.stars_withdrawal)
    is TdApi.StarTransactionTypeGiftPurchase, is TdApi.StarTransactionTypeGiftUpgradePurchase -> t(R.string.stars_gift_sent)
    is TdApi.StarTransactionTypeGiftSale -> t(R.string.stars_gift_sold)
    is TdApi.StarTransactionTypeGiftUpgrade -> t(R.string.stars_gift_upgrade)
    is TdApi.StarTransactionTypeGiftTransfer -> t(R.string.stars_gift_transfer)
    is TdApi.StarTransactionTypeChannelPaidReactionSend, is TdApi.StarTransactionTypeChannelPaidReactionReceive -> t(R.string.stars_reaction)
    is TdApi.StarTransactionTypeBotInvoicePurchase, is TdApi.StarTransactionTypeBotInvoiceSale -> t(R.string.stars_bot_payment)
    is TdApi.StarTransactionTypeBotPaidMediaPurchase, is TdApi.StarTransactionTypeChannelPaidMediaPurchase, is TdApi.StarTransactionTypeBotPaidMediaSale, is TdApi.StarTransactionTypeChannelPaidMediaSale -> t(R.string.stars_paid_media)
    is TdApi.StarTransactionTypeBotSubscriptionPurchase, is TdApi.StarTransactionTypeChannelSubscriptionPurchase, is TdApi.StarTransactionTypeBotSubscriptionSale, is TdApi.StarTransactionTypeChannelSubscriptionSale -> t(R.string.stars_subscription)
    is TdApi.StarTransactionTypePaidMessageSend, is TdApi.StarTransactionTypePaidMessageReceive -> t(R.string.stars_paid_message)
    is TdApi.StarTransactionTypePremiumPurchase -> "Telegram Premium"
    else -> camel(ty.javaClass.simpleName.removePrefix("StarTransactionType"))
}

/** Tranzaksiya turidagi qarshi tomon (userId yoki chatId maydoni) - TdApi maydonlari JNI uchun saqlanadi. */
private fun counterpart(ty: TdApi.StarTransactionType): TdApi.MessageSender? {
    runCatching { ty.javaClass.getField("userId").getLong(ty) }.getOrNull()?.takeIf { it != 0L }?.let { return TdApi.MessageSenderUser(it) }
    runCatching { ty.javaClass.getField("chatId").getLong(ty) }.getOrNull()?.takeIf { it != 0L }?.let { return TdApi.MessageSenderChat(it) }
    return null
}

@Composable
fun StarsScreen() {
    val app = LocalContext.current.messa
    val balance by app.store.stars.collectAsState()
    var dir by remember { mutableIntStateOf(0) }
    val items = remember(dir) { mutableStateListOf<TdApi.StarTransaction>() }
    var next by remember(dir) { mutableStateOf<String?>("") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun more() {
        val off = next ?: return
        if (loading) return
        loading = true
        scope.launch {
            val d: TdApi.TransactionDirection? = when (dir) { 1 -> TdApi.TransactionDirectionIncoming(); 2 -> TdApi.TransactionDirectionOutgoing(); else -> null }
            val r = app.td.tryOrNull(TdApi.GetStarTransactions(TdApi.MessageSenderUser(app.store.selfId), "", d, off, 30))
            if (r != null) { items += r.transactions; app.store.stars.value = r.starAmount.starCount; next = r.nextOffset.ifEmpty { null } } else next = null
            loading = false
        }
    }
    LaunchedEffect(dir) { more() }
    Page(t(R.string.stars)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Ic(R.drawable.ic_star_fill, null, Modifier.size(56.dp), Color(0xFFFFB300))
            Text(Fmt.count(balance.toInt()), style = MaterialTheme.typography.displaySmallEmphasized)
            Text(t(R.string.your_balance), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Connected(listOf(t(R.string.all), t(R.string.incoming), t(R.string.outgoing)), dir) { dir = it }
        Spacer(Modifier.height(12.dp))
        if (items.isEmpty() && !loading) uz.messa.app.ui.common.EmptyState(R.drawable.ic_history, t(R.string.stars_no_transactions), modifier = Modifier.height(340.dp))
        SegmentedGroup(items.map { tx ->
            val n = tx.starAmount.starCount
            val who = counterpart(tx.type)
            Row3(starTypeTitle(tx.type), Fmt.full(tx.date) + if (tx.isRefund) " · " + t(R.string.refund) else "", value = (if (n > 0) "+" else "") + n + " ⭐",
                leading = { if (who != null) SenderAvatar(who, 40.dp) else Ic(R.drawable.ic_star, null, Modifier.size(40.dp).padding(8.dp)) }) {}
        })
        if (next != null) Box(Modifier.fillMaxWidth().padding(12.dp), Alignment.Center) {
            if (loading) LoadingIndicator() else TextButton(::more, shapes = ButtonDefaults.shapes()) { Text(t(R.string.load_more)) }
        }
    }
}

// ---------------------------------------------------------------- Saved Messages: teglar va mavzular

@Composable
fun SavedScreen() {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val tags by app.store.savedTags.collectAsState()
    val topics = remember { mutableStateListOf<TdApi.SavedMessagesTopic>() }
    var tab by remember { mutableIntStateOf(0) }
    var tag by remember { mutableStateOf<TdApi.SavedMessagesTag?>(null) }
    var topic by remember { mutableStateOf<TdApi.SavedMessagesTopic?>(null) }
    var rename by remember { mutableStateOf<TdApi.SavedMessagesTag?>(null) }
    val selfChat by produceState(0L) { value = app.td.tryOrNull(TdApi.CreatePrivateChat(app.store.selfId, true))?.id ?: 0L }
    LaunchedEffect(Unit) {
        app.td.tryOrNull(TdApi.GetSavedMessagesTags(0))?.let { app.store.savedTags.value = it.tags.toList() }
        launch {
            app.td.updates.filterIsInstance<TdApi.UpdateSavedMessagesTopic>().collect { u ->
                val i = topics.indexOfFirst { it.id == u.topic.id }
                if (i >= 0) topics[i] = u.topic else topics += u.topic
                topics.sortByDescending { it.order }
            }
        }
        app.td.tryOrNull(TdApi.LoadSavedMessagesTopics(100))
    }
    val results by produceState<List<TdApi.Message>?>(null, tag, topic) {
        value = null
        value = when {
            tag != null -> app.td.tryOrNull(TdApi.SearchSavedMessages(0, tag!!.tag, "", 0, 0, 100))?.messages?.toList()
            topic != null -> app.td.tryOrNull(TdApi.GetSavedMessagesTopicHistory(topic!!.id, 0, 0, 100))?.messages?.toList()
            else -> emptyList()
        }
    }
    val title = tag?.let { it.label.ifEmpty { (it.tag as? TdApi.ReactionTypeEmoji)?.emoji.orEmpty() } } ?: topic?.let { topicTitle(it) } ?: t(R.string.saved_messages)
    androidx.activity.compose.BackHandler(tag != null || topic != null) { tag = null; topic = null }
    Page(title) {
        if (tag == null && topic == null) {
            Connected(listOf(t(R.string.saved_tags), t(R.string.saved_chats)), tab) { tab = it }
            Spacer(Modifier.height(8.dp))
            if (tab == 0) {
                if (tags.isEmpty()) uz.messa.app.ui.common.EmptyState(R.drawable.ic_tag, t(R.string.empty), t(R.string.saved_tags_about), Modifier.height(400.dp))
                else uz.messa.app.ui.common.Note(t(R.string.saved_tags_about))
                SegmentedGroup(tags.map { g ->
                    val emoji = (g.tag as? TdApi.ReactionTypeEmoji)?.emoji ?: "★"
                    Row3(g.label.ifEmpty { t(R.string.no_label) }, t(R.string.x_messages, g.count), value = emoji, onLong = { rename = g }) { tag = g }
                })
            } else if (topics.isEmpty()) uz.messa.app.ui.common.EmptyState(R.drawable.ic_bookmark, t(R.string.empty), modifier = Modifier.height(400.dp))
            else SegmentedGroup(topics.map { tp -> Row3(topicTitle(tp), tp.lastMessage?.let { Fmt.full(it.date) }, leading = { (tp.type as? TdApi.SavedMessagesTopicTypeSavedFromChat)?.let { ChatAvatar(app.store.chats[it.chatId], 40.dp) } ?: Ic(R.drawable.ic_bookmark) }) { topic = tp } })
        } else {
            val r = results
            if (r == null) Box(Modifier.fillMaxWidth().height(160.dp), Alignment.Center) { LoadingIndicator() }
            else if (r.isEmpty()) uz.messa.app.ui.common.EmptyState(R.drawable.ic_bookmark, t(R.string.empty), modifier = Modifier.height(400.dp))
            else SegmentedGroup(r.map { m -> Row3(Fmt.full(m.date), leading = { PreviewText(m.content, Modifier.fillMaxWidth(.85f), maxLines = 2) }) { if (selfChat != 0L) nav.openChat(selfChat, messageId = m.id) } })
            if (tag != null) TextButton({ rename = tag }, modifier = Modifier.padding(16.dp), shapes = ButtonDefaults.shapes()) { Text(t(R.string.rename_tag)) }
        }
    }
    rename?.let { g ->
        var label by remember(g) { mutableStateOf(g.label) }
        AlertDialog(
            { rename = null }, icon = { Ic(R.drawable.ic_tag) }, title = { Text(t(R.string.rename_tag)) },
            text = { OutlinedTextField(label, { label = it.take(12) }, singleLine = true, shape = MaterialTheme.shapes.large, label = { Text(t(R.string.tag_name)) }) },
            confirmButton = { Button({ val tg = g.tag; rename = null; scope.launch { try { app.td.send(TdApi.SetSavedMessagesTagLabel(tg, label.trim())); app.td.tryOrNull(TdApi.GetSavedMessagesTags(0))?.let { app.store.savedTags.value = it.tags.toList() } } catch (e: TdException) { context.toast(e.message.orEmpty()) } } }, shapes = ButtonDefaults.shapes()) { Text(t(R.string.save)) } },
            dismissButton = { TextButton({ rename = null }, shapes = ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
        )
    }
}

private fun topicTitle(tp: TdApi.SavedMessagesTopic): String = when (val ty = tp.type) {
    is TdApi.SavedMessagesTopicTypeMyNotes -> t(R.string.my_notes)
    is TdApi.SavedMessagesTopicTypeAuthorHidden -> t(R.string.author_hidden)
    is TdApi.SavedMessagesTopicTypeSavedFromChat -> uz.messa.app.MessaApp.instance.store.chats[ty.chatId]?.title ?: "…"
    else -> "…"
}

// ---------------------------------------------------------------- O'z stiker to'plami

/** Rasmni Telegram talabiga moslaydi: WebP, eng uzun tomoni 512px, 512KB dan kichik. */
private suspend fun toSticker(context: android.content.Context, uri: Uri): File? = withContext(Dispatchers.IO) {
    runCatching {
        val src = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return@runCatching null
        val k = 512f / maxOf(src.width, src.height)
        val bmp = Bitmap.createScaledBitmap(src, (src.width * k).toInt().coerceAtLeast(1), (src.height * k).toInt().coerceAtLeast(1), true)
        val out = File(context.cacheDir, "up/sticker_${System.nanoTime()}.webp").apply { parentFile?.mkdirs() }
        var q = 95
        do {
            out.outputStream().use { o -> @Suppress("DEPRECATION") bmp.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, q, o) }
            q -= 15
        } while (out.length() > 500_000 && q > 20)
        out
    }.getOrNull()
}

@Composable
fun MyStickersScreen() {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    var v by remember { mutableIntStateOf(0) }
    val sets by produceState<List<TdApi.StickerSetInfo>?>(null, v) { value = app.td.tryOrNull(TdApi.GetOwnedStickerSets(0, 100))?.sets?.toList().orEmpty() }
    var create by remember { mutableStateOf(false) }
    var addTo by remember { mutableStateOf<TdApi.StickerSetInfo?>(null) }
    var busy by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("🙂") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val target = addTo; val name = title.trim(); val em = emoji.ifBlank { "🙂" }
        busy = true
        scope.launch {
            try {
                val files = uris.mapNotNull { toSticker(context, it) }
                if (files.isEmpty()) throw TdException(400, t(R.string.couldn_t_read_image))
                val stickers = files.map { TdApi.NewSticker(TdApi.InputFileLocal(it.absolutePath), TdApi.StickerFormatWebp(), em, null, emptyArray()) }
                if (target == null) app.td.send(TdApi.CreateNewStickerSet(app.store.selfId, name, "", TdApi.StickerTypeRegular(), false, stickers.toTypedArray(), "Messa"))
                else stickers.forEach { app.td.send(TdApi.AddStickerToSet(app.store.selfId, target.name, it)) }
                context.toast(t(R.string.done)); v++
            } catch (e: TdException) { context.toast(e.message.orEmpty()) }
            busy = false; create = false; addTo = null
        }
    }
    Page(t(R.string.my_stickers)) {
        uz.messa.app.ui.common.Note(t(R.string.my_stickers_about))
        Button({ addTo = null; title = ""; create = true }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), shapes = ButtonDefaults.shapes(), enabled = !busy) {
            if (busy) LoadingIndicator(Modifier.size(24.dp)) else { Ic(R.drawable.ic_add, null, Modifier.size(20.dp)); Text("  " + t(R.string.new_sticker_set)) }
        }
        val l = sets
        if (l == null) { Box(Modifier.fillMaxWidth().height(160.dp), Alignment.Center) { LoadingIndicator() }; return@Page }
        if (l.isEmpty()) uz.messa.app.ui.common.EmptyState(R.drawable.ic_sticker, t(R.string.empty), modifier = Modifier.height(400.dp))
        else {
            SectionTitle(t(R.string.my_sets))
            SegmentedGroup(l.map { s ->
                Row3(s.title, t(R.string.x_stickers, s.size), leading = {
                    (s.thumbnail?.file ?: s.covers.firstOrNull()?.thumbnail?.file)?.let { TdImage(it, null, Modifier.size(40.dp).clip(MaterialTheme.shapes.medium), androidx.compose.ui.layout.ContentScale.Fit) } ?: Ic(R.drawable.ic_sticker)
                }, onLong = { context.copyText("https://t.me/addstickers/${s.name}"); context.toast(t(R.string.link_copied)) }) { addTo = s; create = true }
            })
        }
    }
    if (create) AlertDialog(
        { create = false }, icon = { Ic(R.drawable.ic_sticker) }, title = { Text(addTo?.title ?: t(R.string.new_sticker_set)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (addTo == null) OutlinedTextField(title, { title = it.take(64) }, singleLine = true, shape = MaterialTheme.shapes.large, label = { Text(t(R.string.set_title)) })
                OutlinedTextField(emoji, { emoji = it.take(8) }, singleLine = true, shape = MaterialTheme.shapes.large, label = { Text(t(R.string.sticker_emoji)) })
                Text(t(R.string.pick_sticker_images), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { Button({ create = false; pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, shapes = ButtonDefaults.shapes(), enabled = addTo != null || title.isNotBlank()) { Text(t(R.string.choose_images)) } },
        dismissButton = { TextButton({ create = false }, shapes = ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}

// ---------------------------------------------------------------- Telegram Business

private val days by lazy { java.text.DateFormatSymbols.getInstance().shortWeekdays.let { w -> listOf(w[2], w[3], w[4], w[5], w[6], w[7], w[1]) } }

@Composable
fun BusinessScreen() {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    var v by remember { mutableIntStateOf(0) }
    val full by produceState<TdApi.UserFullInfo?>(null, v) { value = app.td.tryOrNull(TdApi.GetUserFullInfo(app.store.selfId)) }
    val links by produceState<List<TdApi.BusinessChatLink>>(emptyList(), v) { value = app.td.tryOrNull(TdApi.GetBusinessChatLinks())?.links?.toList().orEmpty() }
    var dialog by remember { mutableStateOf("") }
    val premium = app.store.me?.isPremium == true
    fun run(f: TdApi.Function<*>) = scope.launch { try { app.td.send(f); context.toast(t(R.string.saved)); v++ } catch (e: TdException) { context.toast(e.message.orEmpty()) } }
    Page("Telegram Business") {
        if (!premium) Surface(Modifier.fillMaxWidth().padding(16.dp), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.tertiaryContainer) { Text(t(R.string.business_needs_premium), Modifier.padding(16.dp)) }
        val b = full?.businessInfo
        if (full == null) { Box(Modifier.fillMaxWidth().height(160.dp), Alignment.Center) { LoadingIndicator() }; return@Page }
        SegmentedGroup(listOf(
            Row3(t(R.string.business_location), b?.location?.address?.ifEmpty { null } ?: t(R.string.not_set), R.drawable.ic_location_on) { dialog = "loc" },
            Row3(t(R.string.business_hours), b?.openingHours?.let { hoursText(it) } ?: t(R.string.not_set), R.drawable.ic_schedule) { dialog = "hours" },
            Row3(t(R.string.greeting_message), if (b?.greetingMessageSettings != null) t(R.string.on) else t(R.string.off), R.drawable.ic_mood) { dialog = "greet" },
            Row3(t(R.string.away_message), if (b?.awayMessageSettings != null) t(R.string.on) else t(R.string.off), R.drawable.ic_timer) { dialog = "away" },
            Row3(t(R.string.business_intro), b?.startPage?.title?.ifEmpty { null } ?: t(R.string.not_set), R.drawable.ic_info) { dialog = "intro" },
        ))
        SectionTitle(t(R.string.chat_links))
        SegmentedGroup(links.map { l -> Row3(l.title.ifEmpty { l.link }, l.text.text.ifEmpty { null }, R.drawable.ic_link, value = if (l.viewCount > 0) "${l.viewCount}" else null, onLong = { run(TdApi.DeleteBusinessChatLink(l.link)) }) { context.copyText(l.link); context.toast(t(R.string.link_copied)) } }
            + Row3(t(R.string.create_link), icon = R.drawable.ic_add) { dialog = "link" })
        uz.messa.app.ui.common.Note(t(R.string.chat_links_about))
    }
    val b = full?.businessInfo
    when (dialog) {
        "loc" -> TextDialog(t(R.string.business_location), b?.location?.address.orEmpty(), t(R.string.address), clearable = b?.location != null, close = { dialog = "" }) { s -> run(TdApi.SetBusinessLocation(if (s.isBlank()) null else TdApi.BusinessLocation(null, s.trim()))) }
        "hours" -> HoursDialog(b?.openingHours, { dialog = "" }) { run(TdApi.SetBusinessOpeningHours(it)) }
        "link" -> TextDialog(t(R.string.create_link), "", t(R.string.prefilled_message), close = { dialog = "" }) { s -> run(TdApi.CreateBusinessChatLink(TdApi.InputBusinessChatLink(TdApi.FormattedText(s, emptyArray()), ""))) }
        "intro" -> TextDialog(t(R.string.business_intro), b?.startPage?.message.orEmpty(), t(R.string.intro_text), clearable = b?.startPage != null, close = { dialog = "" }) { s ->
            run(TdApi.SetBusinessStartPage(if (s.isBlank()) null else TdApi.InputBusinessStartPage(s.lines().first().take(32), s.lines().drop(1).joinToString("\n").ifBlank { s }.take(70), null)))
        }
        "greet", "away" -> {
            val greet = dialog == "greet"
            val on = if (greet) b?.greetingMessageSettings != null else b?.awayMessageSettings != null
            TextDialog(if (greet) t(R.string.greeting_message) else t(R.string.away_message), "", t(R.string.message_text), clearable = on, close = { dialog = "" }) { s ->
                scope.launch {
                    try {
                        if (s.isBlank()) {
                            if (greet) app.td.send(TdApi.SetBusinessGreetingMessageSettings(null)) else app.td.send(TdApi.SetBusinessAwayMessageSettings(null))
                        } else {
                            // Xabar tezkor javob yorlig'i ("hello"/"away") sifatida saqlanadi, sozlama shu yorliqqa ishora qiladi
                            val name = if (greet) "hello" else "away"
                            val id = shortcutId(app, name, s.trim())
                            val rec = TdApi.BusinessRecipients(LongArray(0), LongArray(0), true, true, true, true, false)
                            if (greet) app.td.send(TdApi.SetBusinessGreetingMessageSettings(TdApi.BusinessGreetingMessageSettings(id, rec, 7)))
                            else app.td.send(TdApi.SetBusinessAwayMessageSettings(TdApi.BusinessAwayMessageSettings(id, rec, TdApi.BusinessAwayMessageScheduleOutsideOfOpeningHours(), false)))
                        }
                        context.toast(t(R.string.saved)); v++
                    } catch (e: TdException) { context.toast(e.message.orEmpty()) }
                }
            }
        }
    }
}

/** Tezkor javob yorlig'ini yaratadi (eski xabarlari o'chiriladi) va id'sini qaytaradi. */
private suspend fun shortcutId(app: uz.messa.app.MessaApp, name: String, text: String): Int {
    val seen = HashMap<String, TdApi.QuickReplyShortcut>()
    val job = kotlinx.coroutines.CoroutineScope(Dispatchers.Default).launch { app.td.updates.filterIsInstance<TdApi.UpdateQuickReplyShortcut>().collect { synchronized(seen) { seen[it.shortcut.name] = it.shortcut } } }
    try {
        app.td.tryOrNull(TdApi.LoadQuickReplyShortcuts())
        kotlinx.coroutines.delay(400)
        synchronized(seen) { seen[name] }?.let { old -> app.td.tryOrNull(TdApi.DeleteQuickReplyShortcut(old.id)); synchronized(seen) { seen.remove(name) } }
        app.td.send(TdApi.AddQuickReplyShortcutMessage(name, 0, TdApi.InputMessageText(TdApi.FormattedText(text, emptyArray()), null, false)))
        return withTimeoutOrNull(5000) { while (true) { synchronized(seen) { seen[name] }?.let { return@withTimeoutOrNull it.id }; kotlinx.coroutines.delay(100) }; @Suppress("UNREACHABLE_CODE") 0 } ?: throw TdException(400, t(R.string.try_again))
    } finally { job.cancel() }
}

private fun hm(m: Int) = "%02d:%02d".format((m / 60) % 24, m % 60)

private fun hoursText(h: TdApi.BusinessOpeningHours): String {
    if (h.openingHours.isEmpty()) return t(R.string.closed)
    if (h.openingHours.size == 1 && h.openingHours[0].endMinute - h.openingHours[0].startMinute >= 7 * 1440) return t(R.string.open_24_7)
    val f = h.openingHours.first()
    return "${days[(f.startMinute / 1440) % 7]} ${hm(f.startMinute)}–${hm(f.endMinute)}" + if (h.openingHours.size > 1) " +${h.openingHours.size - 1}" else ""
}

@Composable
private fun HoursDialog(cur: TdApi.BusinessOpeningHours?, close: () -> Unit, save: (TdApi.BusinessOpeningHours?) -> Unit) {
    // Oddiy muharrir: tanlangan kunlar uchun bir xil ish vaqti yoki 24/7
    val first = cur?.openingHours?.firstOrNull()
    var from by remember { mutableStateOf(first?.let { hm(it.startMinute) } ?: "09:00") }
    var to by remember { mutableStateOf(first?.let { hm(it.endMinute) } ?: "18:00") }
    val on = remember { mutableStateListOf(*(0..6).map { d -> cur?.openingHours?.any { it.startMinute / 1440 == d } ?: (d < 5) }.toTypedArray()) }
    var allDay by remember { mutableStateOf(cur?.openingHours?.singleOrNull()?.let { it.endMinute - it.startMinute >= 7 * 1440 } == true) }
    fun parse(s: String): Int? = s.split(":").takeIf { it.size == 2 }?.let { (h, m) -> h.toIntOrNull()?.let { hh -> m.toIntOrNull()?.let { mm -> (hh * 60 + mm).takeIf { hh in 0..24 && mm in 0..59 } } } }
    AlertDialog(
        close, icon = { Ic(R.drawable.ic_schedule) }, title = { Text(t(R.string.business_hours)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { androidx.compose.material3.Checkbox(allDay, { allDay = it }); Text(t(R.string.open_24_7)) }
                if (!allDay) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        days.forEachIndexed { i, d -> androidx.compose.material3.FilterChip(on[i], { on[i] = !on[i] }, { Text(d.take(2)) }) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(from, { from = it.take(5) }, Modifier.weight(1f), label = { Text(t(R.string.from)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        OutlinedTextField(to, { to = it.take(5) }, Modifier.weight(1f), label = { Text(t(R.string.to)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    }
                }
            }
        },
        confirmButton = {
            Button({
                val tz = java.util.TimeZone.getDefault().id
                val iv = if (allDay) listOf(TdApi.BusinessOpeningHoursInterval(0, 7 * 1440)) else {
                    val a = parse(from) ?: 540; val b = parse(to) ?: 1080
                    (0..6).filter { on[it] }.map { d -> TdApi.BusinessOpeningHoursInterval(d * 1440 + a, d * 1440 + if (b > a) b else b + 1440) }
                }
                close(); save(TdApi.BusinessOpeningHours(tz, iv.toTypedArray()))
            }, shapes = ButtonDefaults.shapes()) { Text(t(R.string.save)) }
        },
        dismissButton = { Row { if (cur != null) TextButton({ close(); save(null) }, shapes = ButtonDefaults.shapes()) { Text(t(R.string.remove)) }; TextButton(close, shapes = ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } } },
    )
}

@Composable
private fun TextDialog(title: String, initial: String, label: String, clearable: Boolean = false, close: () -> Unit, save: (String) -> Unit) {
    var s by remember { mutableStateOf(initial) }
    AlertDialog(
        close, title = { Text(title) },
        text = { OutlinedTextField(s, { s = it.take(1024) }, Modifier.fillMaxWidth(), label = { Text(label) }, shape = MaterialTheme.shapes.large, minLines = 2) },
        confirmButton = { Button({ close(); save(s) }, shapes = ButtonDefaults.shapes(), enabled = s.isNotBlank()) { Text(t(R.string.save)) } },
        dismissButton = { Row { if (clearable) TextButton({ close(); save("") }, shapes = ButtonDefaults.shapes()) { Text(t(R.string.turn_off)) }; TextButton(close, shapes = ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } } },
    )
}
