package uz.messa.app.ui.extra

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import uz.messa.app.ui.common.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.Store
import uz.messa.app.td.TdException
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.bot.ChatPickerDialog
import uz.messa.app.ui.bot.GiftShopSheet
import uz.messa.app.ui.bot.PREMIUM
import uz.messa.app.ui.bot.PaymentSheet
import uz.messa.app.ui.bot.giftable
import uz.messa.app.ui.bot.price
import uz.messa.app.ui.common.Hue
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.Note
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SectionTitle
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.emoji.EmojiText
import uz.messa.app.ui.media.LoopVideo
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class Perk(val icon: Int, val hue: Hue, val title: Int, val text: Int)

/** Premium imkoniyati ta'rifi; notanish (yangi) tur uchun null - ro'yxatdan tushib qoladi. */
fun perk(f: TdApi.PremiumFeature): Perk? = when (f) {
    is TdApi.PremiumFeatureIncreasedLimits -> Perk(R.drawable.ic_trending_up, Hue.Red, R.string.pr_limits, R.string.pr_limits_text)
    is TdApi.PremiumFeatureUpgradedStories -> Perk(R.drawable.ic_amp_stories, Hue.Orange, R.string.pr_stories, R.string.pr_stories_text)
    is TdApi.PremiumFeatureIncreasedUploadFileSize -> Perk(R.drawable.ic_draft, Hue.Orange, R.string.pr_upload, R.string.pr_upload_text)
    is TdApi.PremiumFeatureImprovedDownloadSpeed -> Perk(R.drawable.ic_speed, Hue.Yellow, R.string.pr_speed, R.string.pr_speed_text)
    is TdApi.PremiumFeatureVoiceRecognition -> Perk(R.drawable.ic_mic, Hue.Pink, R.string.pr_voice, R.string.pr_voice_text)
    is TdApi.PremiumFeatureDisabledAds -> Perk(R.drawable.ic_block, Hue.Red, R.string.pr_ads, R.string.pr_ads_text)
    is TdApi.PremiumFeatureUniqueReactions -> Perk(R.drawable.ic_favorite, Hue.Pink, R.string.pr_reactions, R.string.pr_reactions_text)
    is TdApi.PremiumFeatureUniqueStickers -> Perk(R.drawable.ic_sticker, Hue.Purple, R.string.pr_stickers, R.string.pr_stickers_text)
    is TdApi.PremiumFeatureCustomEmoji -> Perk(R.drawable.ic_emoji_emotions, Hue.Yellow, R.string.pr_emoji, R.string.pr_emoji_text)
    is TdApi.PremiumFeatureAdvancedChatManagement -> Perk(R.drawable.ic_folder, Hue.Purple, R.string.pr_chats, R.string.pr_chats_text)
    is TdApi.PremiumFeatureProfileBadge -> Perk(R.drawable.ic_star, Hue.Purple, R.string.pr_badge, R.string.pr_badge_text)
    is TdApi.PremiumFeatureEmojiStatus -> Perk(R.drawable.ic_mood, Hue.Purple, R.string.pr_status, R.string.pr_status_text)
    is TdApi.PremiumFeatureAnimatedProfilePhoto -> Perk(R.drawable.ic_animation, Hue.Blue, R.string.pr_avatar, R.string.pr_avatar_text)
    is TdApi.PremiumFeatureForumTopicIcon -> Perk(R.drawable.ic_topic, Hue.Blue, R.string.pr_topics, R.string.pr_topics_text)
    is TdApi.PremiumFeatureRealTimeChatTranslation -> Perk(R.drawable.ic_translate, Hue.Blue, R.string.pr_translate, R.string.pr_translate_text)
    is TdApi.PremiumFeatureChatBoost -> Perk(R.drawable.ic_bolt, Hue.Cyan, R.string.pr_boost, R.string.pr_boost_text)
    is TdApi.PremiumFeatureAccentColor -> Perk(R.drawable.ic_palette, Hue.Cyan, R.string.pr_color, R.string.pr_color_text)
    is TdApi.PremiumFeatureBackgroundForBoth -> Perk(R.drawable.ic_image, Hue.Cyan, R.string.pr_wallpaper, R.string.pr_wallpaper_text)
    is TdApi.PremiumFeatureSavedMessagesTags -> Perk(R.drawable.ic_tag, Hue.Green, R.string.pr_tags, R.string.pr_tags_text)
    is TdApi.PremiumFeatureMessagePrivacy -> Perk(R.drawable.ic_lock, Hue.Green, R.string.pr_privacy, R.string.pr_privacy_text)
    is TdApi.PremiumFeatureLastSeenTimes -> Perk(R.drawable.ic_schedule, Hue.Green, R.string.pr_seen, R.string.pr_seen_text)
    is TdApi.PremiumFeatureBusiness -> Perk(R.drawable.ic_campaign, Hue.Orange, R.string.pr_business, R.string.pr_business_text)
    is TdApi.PremiumFeatureMessageEffects -> Perk(R.drawable.ic_auto_awesome, Hue.Pink, R.string.pr_effects, R.string.pr_effects_text)
    is TdApi.PremiumFeatureChecklists -> Perk(R.drawable.ic_checklist, Hue.Green, R.string.pr_checklists, R.string.pr_checklists_text)
    is TdApi.PremiumFeaturePaidMessages -> Perk(R.drawable.ic_stars_2, Hue.Yellow, R.string.pr_paid, R.string.pr_paid_text)
    is TdApi.PremiumFeatureProtectPrivateChatContent -> Perk(R.drawable.ic_shield, Hue.Blue, R.string.pr_protect, R.string.pr_protect_text)
    is TdApi.PremiumFeatureTextComposition -> Perk(R.drawable.ic_edit, Hue.Purple, R.string.pr_compose, R.string.pr_compose_text)
    is TdApi.PremiumFeatureRichMessages -> Perk(R.drawable.ic_text_fields, Hue.Red, R.string.pr_rich, R.string.pr_rich_text)
    // Ilova belgilari Messa'da hammaga ochiq
    else -> null
}

private fun limitName(t: TdApi.PremiumLimitType): Int? = when (t) {
    is TdApi.PremiumLimitTypeSupergroupCount -> R.string.pl_groups
    is TdApi.PremiumLimitTypePinnedChatCount -> R.string.pl_pinned
    is TdApi.PremiumLimitTypeCreatedPublicChatCount -> R.string.pl_public
    is TdApi.PremiumLimitTypeSavedAnimationCount -> R.string.pl_gifs
    is TdApi.PremiumLimitTypeFavoriteStickerCount -> R.string.pl_stickers
    is TdApi.PremiumLimitTypeBioLength -> R.string.pl_bio
    is TdApi.PremiumLimitTypeCaptionLength -> R.string.pl_caption
    is TdApi.PremiumLimitTypeChatFolderCount -> R.string.pl_folders
    is TdApi.PremiumLimitTypeChatFolderChosenChatCount -> R.string.pl_folder_chats
    else -> null
}

@Composable
fun PremiumScreen() {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val mine = app.store.me?.isPremium == true
    var error by remember { mutableStateOf<String?>(null) }
    val state by produceState<TdApi.PremiumState?>(null) { value = app.td.tryOrNull(TdApi.GetPremiumState()) }
    val info by produceState<TdApi.PremiumFeatures?>(null) { try { value = app.td.send(TdApi.GetPremiumFeatures(TdApi.PremiumSourceSettings())) } catch (e: TdException) { error = e.message } }
    val options = remember(state) { state?.paymentOptions?.filter { !it.isCurrent }?.sortedByDescending { it.paymentOption.monthCount }.orEmpty() }
    var chosen by remember(options) { mutableStateOf(options.firstOrNull()) }
    var pay by remember { mutableStateOf<TdApi.InputInvoice?>(null) }
    var open by remember { mutableStateOf<TdApi.PremiumFeature?>(null) }
    var pick by remember { mutableStateOf(false) }
    var gift by remember { mutableStateOf<Long?>(null) }

    /** To'lov Telegram bergan havola orqali: hisob-faktura shu yerda, @PremiumBot esa chatda ochiladi. */
    fun buy() {
        app.td.post(TdApi.ClickPremiumSubscriptionButton())
        scope.launch {
            try {
                when (val l = chosen?.paymentOption?.paymentLink ?: info?.paymentLink) {
                    is TdApi.InternalLinkTypeInvoice -> pay = TdApi.InputInvoiceName(l.invoiceName)
                    is TdApi.InternalLinkTypeBotStart -> {
                        val c = app.td.send(TdApi.SearchPublicChat(l.botUsername))
                        if (l.autostart) app.td.send(TdApi.SendBotStartMessage(Store.userId(c), c.id, l.startParameter))
                        nav.openChat(c.id)
                    }
                    else -> nav.openChat(app.td.send(TdApi.SearchPublicChat("PremiumBot")).id)
                }
            } catch (e: TdException) { context.toast(e.message.orEmpty()) }
        }
    }
    val c = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    val away by remember { androidx.compose.runtime.derivedStateOf { scroll.value > 500 } }
    val showBuy = !mine || options.any { it.isUpgrade }
    Surface(Modifier.fillMaxSize(), color = c.surface) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = if (showBuy) 120.dp else 32.dp)) {
                Hero(mine, state?.state)
                if (showBuy && options.isNotEmpty()) {
                    Column(Modifier.padding(16.dp).clip(MaterialTheme.shapes.extraLarge), Arrangement.spacedBy(2.dp)) { options.forEach { o -> Plan(o, options, o == chosen) { chosen = o } } }
                }
                SegmentedGroup(listOf(Row3(t(R.string.premium_gift_friend), t(R.string.premium_gift_friend_text), R.drawable.ic_card_giftcard, hue = Hue.Pink) { pick = true }), Modifier.padding(top = if (showBuy && options.isNotEmpty()) 0.dp else 16.dp))
                val i = info
                when {
                    i != null -> {
                        val feats = i.features.mapNotNull { f -> perk(f)?.let { f to it } }
                        SectionTitle(t(R.string.premium_whats_inside))
                        SegmentedGroup(feats.map { (f, p) -> Row3(t(p.title), t(p.text), p.icon, hue = p.hue) { open = f; app.td.post(TdApi.ViewPremiumFeature(f)) } })
                        val limits = i.limits.mapNotNull { l -> limitName(l.type)?.let { it to l } }
                        if (limits.isNotEmpty()) { SectionTitle(t(R.string.pr_limits)); Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) { limits.forEach { (n, l) -> Limit(t(n), l) } } }
                        Note(t(R.string.premium_note), Modifier.padding(top = 16.dp))
                    }
                    error != null -> Note(error.orEmpty(), Modifier.padding(top = 16.dp))
                    else -> Box(Modifier.fillMaxWidth().height(200.dp), Alignment.Center) { LoadingIndicator() }
                }
            }
            // Surilganda tugma qatorlar ustida yo'qolib qolmasligi uchun sarlavhali panel chiqadi
            if (away) Surface(Modifier.fillMaxWidth(), color = c.surfaceContainer) {
                Row(Modifier.statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) { IcButton(R.drawable.ic_arrow_back, t(R.string.back)) { nav.back() }; Text("Telegram Premium", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleLargeEmphasized) }
            } else Box(Modifier.statusBarsPadding().padding(8.dp).clip(CircleShape).background(Color.Black.copy(alpha = .18f))) { IcButton(R.drawable.ic_arrow_back, t(R.string.back), tint = Color.White) { nav.back() } }
            if (showBuy) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(0f to Color.Transparent, .4f to c.surface)).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 16.dp)) {
                Button(
                    ::buy, ButtonDefaults.shapes(), Modifier.fillMaxWidth().height(60.dp), enabled = state != null || info != null,
                    colors = ButtonDefaults.buttonColors(containerColor = PREMIUM[1], contentColor = Color.White),
                ) {
                    val o = chosen?.paymentOption
                    Text(if (o != null && o.amount > 0) t(R.string.premium_subscribe_for, price(o.currency, o.amount)) else t(R.string.premium_subscribe), style = MaterialTheme.typography.titleMediumEmphasized)
                }
            }
        }
    }
    open?.let { f ->
        val p = perk(f) ?: return@let
        val video = state?.animations?.firstOrNull { it.feature.javaClass == f.javaClass }?.animation
        ModalBottomSheet({ open = null }) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                if (video != null) LoopVideo(uz.messa.app.ui.media.tdUri(video.animation.id).toString(), Modifier.fillMaxWidth(.7f).aspectRatio((video.width.toFloat() / video.height.coerceAtLeast(1)).coerceIn(.6f, 1.8f)).clip(RoundedCornerShape(28.dp)))
                else Box(Modifier.size(112.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(Brush.linearGradient(PREMIUM)), Alignment.Center) { Ic(p.icon, null, Modifier.size(52.dp), Color.White) }
                Text(t(p.title), style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
                Text(t(p.text), color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            }
        }
    }
    pay?.let { inv -> PaymentSheet(inv) { pay = null } }
    if (pick) ChatPickerDialog(t(R.string.gift_choose_user), 1, { giftable(app.store, it) }, { pick = false }, t(R.string.next)) { l -> pick = false; gift = l.firstOrNull()?.let { Store.userId(it) } }
    gift?.let { id -> GiftShopSheet(TdApi.MessageSenderUser(id)) { gift = null } }
}

/** Tepadagi yulduz: sekin buriladi, atrofida uchqunlar suzadi. */
@Composable
private fun Hero(mine: Boolean, state: TdApi.FormattedText?) {
    val loop = rememberInfiniteTransition(label = "hero")
    val turn = loop.animateFloat(0f, 1f, infiniteRepeatable(tween(24_000, easing = LinearEasing)), label = "turn")
    val pulse = loop.animateFloat(0f, 1f, infiniteRepeatable(tween(2_200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp)).background(Brush.linearGradient(PREMIUM)), Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val o = Offset(size.width / 2, size.height * .42f)
            repeat(26) { i ->
                val d = ((i * .37f + turn.value * (2 + i % 3)) % 1f)
                val a = i * 2.399f + turn.value * .6f * PI.toFloat()
                val r = size.width * (.16f + .42f * d)
                drawCircle(Color.White.copy(alpha = (1f - d) * .55f * (d * 6).coerceAtMost(1f)), (1.5f + i % 4) * density * (1f - d * .5f), Offset(o.x + r * cos(a), o.y + r * sin(a) * .8f))
            }
        }
        Column(Modifier.statusBarsPadding().padding(horizontal = 24.dp).padding(top = 48.dp, bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(132.dp), Alignment.Center) {
                Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = turn.value * 360f; scaleX = .94f + .06f * pulse.value; scaleY = scaleX }.clip(MaterialShapes.Cookie9Sided.toShape()).background(Color.White.copy(alpha = .22f)))
                Ic(R.drawable.ic_star_fill, null, Modifier.size(84.dp).graphicsLayer { rotationZ = -6f + 12f * pulse.value; scaleX = 1f + .06f * pulse.value; scaleY = scaleX }, Color.White)
            }
            Text("Telegram Premium", Modifier.padding(top = 12.dp), color = Color.White, style = MaterialTheme.typography.headlineMediumEmphasized)
            val s = state?.takeIf { it.text.isNotEmpty() }
            if (mine && s != null) EmojiText(s, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center), color = Color.White.copy(alpha = .9f))
            else Text(if (mine) t(R.string.premium_active) else t(R.string.premium_intro), Modifier.padding(top = 4.dp), color = Color.White.copy(alpha = .9f), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Plan(o: TdApi.PremiumStatePaymentOption, all: List<TdApi.PremiumStatePaymentOption>, on: Boolean, click: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val p = o.paymentOption
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (on) c.secondaryContainer else c.surfaceContainerHigh).clickable(onClick = click).padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(on, click)
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (p.monthCount == 12) t(R.string.premium_year) else t(R.string.premium_months, p.monthCount), style = MaterialTheme.typography.titleMediumEmphasized)
                if (p.discountPercentage > 0) Text("−${p.discountPercentage}%", Modifier.padding(start = 8.dp).clip(CircleShape).background(PREMIUM[1]).padding(horizontal = 8.dp, vertical = 2.dp), color = Color.White, style = MaterialTheme.typography.labelMediumEmphasized)
            }
            if (p.monthCount > 1) Text(t(R.string.premium_per_month, price(p.currency, p.amount / p.monthCount)), color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        Text(price(p.currency, p.amount), style = MaterialTheme.typography.titleMediumEmphasized)
    }
}

/** Chegara taqqosi: oddiy va Premium. */
@Composable
private fun Limit(name: String, l: TdApi.PremiumLimit) = Column {
    val c = MaterialTheme.colorScheme
    Text(name, Modifier.padding(start = 4.dp, bottom = 6.dp), style = MaterialTheme.typography.bodyLargeEmphasized)
    Row(Modifier.fillMaxWidth().height(40.dp).clip(CircleShape)) {
        Row(Modifier.weight(1f).height(40.dp).background(c.surfaceContainerHighest).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { Text(t(R.string.premium_free), Modifier.weight(1f), color = c.onSurfaceVariant, style = MaterialTheme.typography.labelLarge); Text(Fmt.count(l.defaultValue), style = MaterialTheme.typography.labelLargeEmphasized) }
        Row(Modifier.weight(1.2f).height(40.dp).background(Brush.horizontalGradient(PREMIUM)).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { Text("Premium", Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.labelLargeEmphasized); Text(Fmt.count(l.premiumValue), color = Color.White, style = MaterialTheme.typography.labelLargeEmphasized) }
    }
}
