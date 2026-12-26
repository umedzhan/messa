package uz.messa.app.ui.extra

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import org.json.JSONObject
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.TdException
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SectionTitle
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.common.SenderAvatar
import uz.messa.app.ui.common.copyText
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.settings.Page
import kotlin.math.abs

/** Kanal/guruh statistikasi: asosiy ko'rsatkichlar va grafiklar. */
@Composable
fun StatsScreen(chatId: Long) {
    val app = LocalContext.current.messa
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    var error by remember { mutableStateOf<String?>(null) }
    val stats by produceState<TdApi.ChatStatistics?>(null, chatId) { value = try { app.td.send(TdApi.GetChatStatistics(chatId, dark)) } catch (e: TdException) { error = e.message; null } }
    Page(t(R.string.statistics), app.store.chats[chatId]?.title) {
        val s = stats
        when {
            error != null -> Text(error!!, Modifier.padding(24.dp), color = MaterialTheme.colorScheme.error)
            s == null -> Box(Modifier.fillMaxWidth().height(200.dp), Alignment.Center) { LoadingIndicator() }
            s is TdApi.ChatStatisticsChannel -> {
                Overview(listOf(
                    t(R.string.stat_followers) to s.memberCount, t(R.string.stat_views_per_post) to s.meanMessageViewCount,
                    t(R.string.stat_shares_per_post) to s.meanMessageShareCount, t(R.string.stat_reactions_per_post) to s.meanMessageReactionCount,
                ), extra = t(R.string.stat_notifications_on) to "${"%.1f".format(s.enabledNotificationsPercentage)}%")
                Graph(chatId, t(R.string.stat_growth), s.memberCountGraph)
                Graph(chatId, t(R.string.stat_followers_graph), s.joinGraph)
                Graph(chatId, t(R.string.stat_views_by_hour), s.viewCountByHourGraph)
                Graph(chatId, t(R.string.stat_interactions), s.messageInteractionGraph)
                Graph(chatId, t(R.string.stat_languages), s.languageGraph)
            }
            s is TdApi.ChatStatisticsSupergroup -> {
                Overview(listOf(t(R.string.stat_members) to s.memberCount, t(R.string.stat_messages) to s.messageCount, t(R.string.stat_viewers) to s.viewerCount, t(R.string.stat_senders) to s.senderCount))
                Graph(chatId, t(R.string.stat_growth), s.memberCountGraph)
                Graph(chatId, t(R.string.stat_members_graph), s.joinGraph)
                Graph(chatId, t(R.string.stat_messages), s.messageContentGraph)
                Graph(chatId, t(R.string.stat_actions), s.actionGraph)
                if (s.topSenders.isNotEmpty()) {
                    SectionTitle(t(R.string.stat_top_senders))
                    SegmentedGroup(s.topSenders.take(10).map { x -> Row3(app.store.users[x.userId]?.let { "${it.firstName} ${it.lastName}".trim() } ?: "…", t(R.string.stat_sent_x, x.sentMessageCount), leading = { SenderAvatar(TdApi.MessageSenderUser(x.userId), 40.dp) }) {} })
                }
            }
        }
    }
}

@Composable
private fun Overview(items: List<Pair<String, TdApi.StatisticalValue>>, extra: Pair<String, String>? = null) {
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp), maxItemsInEachRow = 2) {
        items.forEach { (label, v) ->
            Surface(Modifier.weight(1f), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.padding(14.dp)) {
                    Text(Fmt.count(v.value.toInt()), style = MaterialTheme.typography.headlineSmallEmphasized)
                    val g = v.growthRatePercentage
                    if (v.previousValue != 0.0) Text("${if (g >= 0) "+" else ""}${"%.1f".format(g)}%", color = if (g >= 0) Color(0xFF2E9E57) else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                    Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        extra?.let { (label, v) ->
            Surface(Modifier.weight(1f), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.padding(14.dp)) { Text(v, style = MaterialTheme.typography.headlineSmallEmphasized); Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium) }
            }
        }
    }
}

private class Series(val name: String, val color: Color, val ys: List<Double>)

/** Telegram grafik JSON'i: columns ([["x",...],["y0",...]]), names, colors. */
private fun parseGraph(json: String): Pair<List<Long>, List<Series>>? = runCatching {
    val o = JSONObject(json)
    val cols = o.getJSONArray("columns")
    val names = o.optJSONObject("names"); val colors = o.optJSONObject("colors")
    var xs = emptyList<Long>(); val ys = ArrayList<Series>()
    for (i in 0 until cols.length()) {
        val c = cols.getJSONArray(i); val id = c.getString(0)
        val vals = (1 until c.length()).map { c.getDouble(it) }
        if (id == "x") xs = vals.map { it.toLong() }
        else ys += Series(names?.optString(id) ?: id, runCatching { Color(android.graphics.Color.parseColor(colors?.optString(id)?.substringAfterLast('#')?.let { "#$it" } ?: "#888888")) }.getOrDefault(Color.Gray), vals)
    }
    xs to ys
}.getOrNull()

@Composable
private fun Graph(chatId: Long, title: String, g: TdApi.StatisticalGraph?) {
    val app = LocalContext.current.messa
    if (g == null || g is TdApi.StatisticalGraphError) return
    val data by produceState<TdApi.StatisticalGraph?>(g.takeIf { it is TdApi.StatisticalGraphData }, g) {
        if (g is TdApi.StatisticalGraphAsync) value = app.td.tryOrNull(TdApi.GetStatisticalGraph(chatId, g.token, 0))
    }
    val d = data as? TdApi.StatisticalGraphData ?: return
    val parsed = remember(d) { parseGraph(d.jsonData) } ?: return
    val (xs, series) = parsed
    if (xs.size < 2 || series.isEmpty()) return
    SectionTitle(title)
    Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(12.dp)) {
            val grid = MaterialTheme.colorScheme.outlineVariant
            Canvas(Modifier.fillMaxWidth().height(180.dp)) {
                val max = series.maxOf { s -> s.ys.maxOrNull() ?: 0.0 }.takeIf { it > 0 } ?: 1.0
                val min = series.minOf { s -> s.ys.minOrNull() ?: 0.0 }.coerceAtMost(0.0)
                val span = (max - min).takeIf { abs(it) > 1e-9 } ?: 1.0
                for (k in 0..3) { val y = size.height * k / 3f; drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f) }
                series.forEach { s ->
                    val p = Path()
                    s.ys.forEachIndexed { i, v ->
                        val x = size.width * i / (s.ys.size - 1).coerceAtLeast(1)
                        val y = (size.height * (1 - (v - min) / span)).toFloat()
                        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                    }
                    drawPath(p, s.color, style = Stroke(5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween) {
                val f = java.text.SimpleDateFormat("d MMM", androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
                Text(f.format(java.util.Date(xs.first())), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(f.format(java.util.Date(xs.last())), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(12.dp)) {
                series.forEach { s -> Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(10.dp).clip(CircleShape).background(s.color)); Text(" ${s.name}", style = MaterialTheme.typography.labelMedium) } }
            }
        }
    }
}

/** Boost holati: daraja, keyingi darajagacha, boost qiluvchilar, havola, boost qilish va oldindan to'langan giveaway'lar. */
@Composable
fun BoostsScreen(chatId: Long) {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    var v by remember { mutableIntStateOf(0) }
    val status by produceState<TdApi.ChatBoostStatus?>(null, chatId, v) { value = app.td.tryOrNull(TdApi.GetChatBoostStatus(chatId)) }
    val boosts by produceState<List<TdApi.ChatBoost>>(emptyList(), chatId, v) { value = app.td.tryOrNull(TdApi.GetChatBoosts(chatId, false, "", 50))?.boosts?.toList().orEmpty() }
    var launch by remember { mutableStateOf<TdApi.PrepaidGiveaway?>(null) }
    Page(t(R.string.boosts), app.store.chats[chatId]?.title) {
        val s = status
        if (s == null) { Box(Modifier.fillMaxWidth().height(200.dp), Alignment.Center) { LoadingIndicator() }; return@Page }
        Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primaryContainer) {
            Column(Modifier.padding(20.dp)) {
                Text(t(R.string.boost_level_x, s.level), style = MaterialTheme.typography.headlineSmallEmphasized)
                val have = s.boostCount - s.currentLevelBoostCount
                val need = (s.nextLevelBoostCount - s.currentLevelBoostCount).coerceAtLeast(1)
                Spacer(Modifier.height(12.dp))
                LinearWavyProgressIndicator({ if (s.nextLevelBoostCount == 0) 1f else (have.toFloat() / need).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text(if (s.nextLevelBoostCount == 0) t(R.string.boost_max_level) else t(R.string.boost_x_of_y, s.boostCount, s.nextLevelBoostCount))
                Text(t(R.string.boost_premium_members, s.premiumMemberCount, "%.1f".format(s.premiumMemberPercentage)), style = MaterialTheme.typography.labelMedium)
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Button({
                scope.launch {
                    try {
                        val slots = app.td.send(TdApi.GetAvailableChatBoostSlots()).slots
                        val free = slots.filter { it.currentlyBoostedChatId != chatId && it.cooldownUntilDate < System.currentTimeMillis() / 1000 }
                        if (free.isEmpty()) context.toast(t(R.string.boost_no_slots)) else { app.td.send(TdApi.BoostChat(chatId, intArrayOf(free.first().slotId))); context.toast(t(R.string.boosted)); v++ }
                    } catch (e: TdException) { context.toast(e.message.orEmpty()) }
                }
            }, modifier = Modifier.weight(1f), shapes = ButtonDefaults.shapes()) { Ic(R.drawable.ic_trending_up, null, Modifier.size(18.dp)); Text("  " + t(R.string.boost)) }
            androidx.compose.material3.FilledTonalButton({ context.copyText(s.boostUrl); context.toast(t(R.string.link_copied)) }, modifier = Modifier.weight(1f), shapes = ButtonDefaults.shapes()) { Ic(R.drawable.ic_link, null, Modifier.size(18.dp)); Text("  " + t(R.string.copy_link)) }
        }
        if (s.prepaidGiveaways.isNotEmpty()) {
            SectionTitle(t(R.string.prepaid_giveaways))
            SegmentedGroup(s.prepaidGiveaways.map { g -> Row3(prizeText(g.prize, g.winnerCount), t(R.string.boosts_x, g.boostCount), R.drawable.ic_auto_awesome) { launch = g } })
        }
        SectionTitle(t(R.string.boosters_x, boosts.size))
        if (boosts.isEmpty()) Text(t(R.string.empty), Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        else SegmentedGroup(boosts.map { b ->
            val who = (b.source as? TdApi.ChatBoostSourcePremium)?.userId ?: (b.source as? TdApi.ChatBoostSourceGiftCode)?.userId ?: (b.source as? TdApi.ChatBoostSourceGiveaway)?.userId ?: 0L
            Row3(app.store.users[who]?.let { "${it.firstName} ${it.lastName}".trim() } ?: t(R.string.giveaway), t(R.string.boost_until_x, Fmt.full(b.expirationDate)), value = if (b.count > 1) "×${b.count}" else null,
                leading = { if (who != 0L) SenderAvatar(TdApi.MessageSenderUser(who), 40.dp) else Ic(R.drawable.ic_auto_awesome) }) {}
        })
    }
    launch?.let { g -> LaunchGiveawayDialog(chatId, g) { launch = null; v++ } }
}

fun prizeText(p: TdApi.GiveawayPrize, winners: Int): String = when (p) {
    is TdApi.GiveawayPrizePremium -> t(R.string.giveaway_premium_x, winners, p.monthCount)
    is TdApi.GiveawayPrizeStars -> t(R.string.giveaway_stars_x, p.starCount, winners)
    else -> t(R.string.giveaway)
}

@Composable
private fun LaunchGiveawayDialog(chatId: Long, g: TdApi.PrepaidGiveaway, close: () -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    var days by remember { mutableIntStateOf(3) }
    var onlyNew by remember { mutableStateOf(false) }
    var showWinners by remember { mutableStateOf(true) }
    AlertDialog(
        close, icon = { Ic(R.drawable.ic_auto_awesome) }, title = { Text(t(R.string.launch_giveaway)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(prizeText(g.prize, g.winnerCount), style = MaterialTheme.typography.titleMediumEmphasized)
                Text(t(R.string.giveaway_ends_in))
                uz.messa.app.ui.stories.Connected(listOf("1", "3", "7").map { t(R.string.x_days, it.toInt()) }, listOf(1, 3, 7).indexOf(days)) { days = listOf(1, 3, 7)[it] }
                Row(verticalAlignment = Alignment.CenterVertically) { androidx.compose.material3.Checkbox(onlyNew, { onlyNew = it }); Text(t(R.string.only_new_members)) }
                Row(verticalAlignment = Alignment.CenterVertically) { androidx.compose.material3.Checkbox(showWinners, { showWinners = it }); Text(t(R.string.show_winners)) }
            }
        },
        confirmButton = {
            Button({
                val p = TdApi.GiveawayParameters(chatId, LongArray(0), (System.currentTimeMillis() / 1000).toInt() + days * 86400, onlyNew, showWinners, emptyArray(), "")
                val stars = (g.prize as? TdApi.GiveawayPrizeStars)?.starCount ?: 0L
                scope.launch { try { app.td.send(TdApi.LaunchPrepaidGiveaway(g.id, p, g.winnerCount, stars)); context.toast(t(R.string.giveaway_started)); close() } catch (e: TdException) { context.toast(e.message.orEmpty()) } }
            }, shapes = ButtonDefaults.shapes()) { Text(t(R.string.start)) }
        },
        dismissButton = { TextButton(close, shapes = ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}

/** Chatdagi giveaway xabari kartasi; bosilganda holati (ishtirok, g'oliblar) ko'rsatiladi. */
@Composable
fun GiveawayCard(m: TdApi.Message, c: TdApi.MessageGiveaway) {
    val app = LocalContext.current.messa
    var info by remember { mutableStateOf(false) }
    Surface({ info = true }, Modifier.padding(horizontal = 8.dp).width(280.dp), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.tertiaryContainer) {
        Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            c.sticker?.let { uz.messa.app.ui.media.StickerView(it, Modifier.size(96.dp)) } ?: Ic(R.drawable.ic_auto_awesome, null, Modifier.size(56.dp))
            Text(t(R.string.giveaway), style = MaterialTheme.typography.titleMediumEmphasized)
            Text(prizeText(c.prize, c.winnerCount), style = MaterialTheme.typography.bodyMedium)
            Text(t(R.string.giveaway_winners_on, Fmt.full(c.parameters.winnersSelectionDate)), style = MaterialTheme.typography.labelMedium)
            if (c.parameters.prizeDescription.isNotEmpty()) Text(c.parameters.prizeDescription, style = MaterialTheme.typography.labelMedium)
        }
    }
    if (info) {
        val gi by produceState<TdApi.GiveawayInfo?>(null) { value = app.td.tryOrNull(TdApi.GetGiveawayInfo(m.chatId, m.id)) }
        AlertDialog(
            { info = false }, icon = { Ic(R.drawable.ic_auto_awesome) }, title = { Text(t(R.string.giveaway)) },
            text = {
                when (val g = gi) {
                    null -> LoadingIndicator()
                    is TdApi.GiveawayInfoOngoing -> Text(when (val st = g.status) {
                        is TdApi.GiveawayParticipantStatusParticipating -> t(R.string.giveaway_participating)
                        is TdApi.GiveawayParticipantStatusEligible -> t(R.string.giveaway_eligible)
                        is TdApi.GiveawayParticipantStatusAlreadyWasMember -> t(R.string.giveaway_was_member)
                        is TdApi.GiveawayParticipantStatusAdministrator -> t(R.string.giveaway_admin)
                        is TdApi.GiveawayParticipantStatusDisallowedCountry -> t(R.string.giveaway_country)
                        else -> st.toString()
                    } + if (g.isEnded) "\n" + t(R.string.giveaway_ended) else "")
                    is TdApi.GiveawayInfoCompleted -> Text(buildString {
                        append(t(R.string.giveaway_completed_x, g.winnerCount))
                        if (g.isWinner) append("\n" + t(R.string.giveaway_you_won))
                        if (g.giftCode.isNotEmpty()) append("\n" + t(R.string.gift_code_x, g.giftCode))
                        if (g.wonStarCount > 0) append("\n⭐ ${g.wonStarCount}")
                    })
                    else -> Unit
                }
            },
            confirmButton = { TextButton({ info = false }, shapes = ButtonDefaults.shapes()) { Text(t(R.string.close)) } },
        )
    }
}
