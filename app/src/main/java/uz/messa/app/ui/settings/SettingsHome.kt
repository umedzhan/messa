package uz.messa.app.ui.settings

import uz.messa.app.i18n.L
import uz.messa.app.i18n.t
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import uz.messa.app.ui.common.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.BuildConfig
import uz.messa.app.R
import uz.messa.app.data.ThemeMode
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.TdException
import uz.messa.app.td.name
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.NavModel
import uz.messa.app.ui.Route
import uz.messa.app.ui.auth.QrCode
import uz.messa.app.ui.common.AvatarImage
import uz.messa.app.ui.common.ChoiceSheet
import uz.messa.app.ui.common.EmptyState
import uz.messa.app.ui.common.Hue
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SegRow
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.common.UserAvatar
import uz.messa.app.ui.common.copyText
import uz.messa.app.ui.common.rememberMorph
import uz.messa.app.ui.common.searchColors
import uz.messa.app.ui.common.storeRevision
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.emoji.StatusEmoji
import uz.messa.app.ui.emoji.emojiId
import uz.messa.app.ui.profile.EmojiStatusSheet
import uz.messa.app.ui.profile.ProfileActions
import uz.messa.app.ui.profile.ProfileBackdrop
import uz.messa.app.ui.profile.onColor
import uz.messa.app.ui.profile.userLook
import uz.messa.app.ui.stories.copyToCache
import uz.messa.app.ui.theme.LocalSettings

/** "+998901234567" -> "+998 90 123 45 67" (mamlakat qoidasi bo'yicha). */
fun prettyPhone(raw: String): String {
    if (raw.isEmpty()) return ""
    val n = "+$raw"
    if (raw.length == 12 && raw.startsWith("998")) return "+998 ${raw.substring(3, 5)} ${raw.substring(5, 8)} ${raw.substring(8, 10)} ${raw.substring(10)}"
    return android.telephony.PhoneNumberUtils.formatNumber(n, "UZ") ?: n
}

private fun openSaved(context: Context, nav: NavModel) {
    val td = context.messa.td
    val me = context.messa.store.me ?: return
    td.post(TdApi.CreatePrivateChat(me.id, false)) { c -> if (c is TdApi.Chat) android.os.Handler(android.os.Looper.getMainLooper()).post { nav.openChat(c.id) } }
}

private fun openWeb(context: Context, url: String) {
    try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: android.content.ActivityNotFoundException) { context.copyText(url) }
}

/**
 * Sozlamalar bosh sahifasi. Tartibi Telegram iOS'niki: profil, hisoblar, "Profilim", tez o'tishlar, ilova sozlamalari,
 * Telegram xizmatlari, yordam. Qatorlar bir qatorli, joriy qiymat o'ngda.
 */
@Composable
fun SettingsScreen(pad: PaddingValues) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    storeRevision()
    val me = app.store.me
    val s = LocalSettings.current
    var emoji by remember { mutableStateOf(false) }
    var lang by remember { mutableStateOf(false) }
    var qr by remember { mutableStateOf(false) }
    var gift by remember { mutableStateOf(false) }
    var giftTo by remember { mutableStateOf<Long?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    BackHandler(searching) { searching = false }
    val folders by app.store.folders.collectAsState()
    val stars by app.store.stars.collectAsState()
    val accounts by app.td.accounts.collectAsState()
    val current by app.td.current.collectAsState()
    val sessions by produceState<Int?>(null, me?.id) { value = app.td.tryOrNull(TdApi.GetActiveSessions())?.sessions?.size }
    val used by produceState<Long?>(null, me?.id) { value = app.td.tryOrNull(TdApi.GetStorageStatisticsFast())?.let { it.filesSize + it.databaseSize } }
    val scroll = rememberScrollState()
    val sb = TopAppBarDefaults.pinnedScrollBehavior()
    // Karta ichidagi ism ko'rinmay qolganda u panelga ko'chadi
    val limit = with(LocalDensity.current) { 150.dp.roundToPx() }
    val collapsed by remember(limit) { derivedStateOf { scroll.value > limit } }

    if (gift) uz.messa.app.ui.bot.ChatPickerDialog(t(R.string.gift_choose_user), 1, { uz.messa.app.ui.bot.giftable(app.store, it) }, { gift = false }, t(R.string.next)) { l -> gift = false; giftTo = l.firstOrNull()?.let { uz.messa.app.td.Store.userId(it) } }
    giftTo?.let { id -> uz.messa.app.ui.bot.GiftShopSheet(TdApi.MessageSenderUser(id)) { giftTo = null } }
    Box(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
        Scaffold(
            Modifier.nestedScroll(sb.nestedScrollConnection), contentWindowInsets = WindowInsets(0),
            topBar = {
                TopAppBar(
                    {
                        AnimatedContent(collapsed && me != null, label = "title", transitionSpec = { (fadeIn() + slideInVertically { it / 2 }).togetherWith(fadeOut() + slideOutVertically { -it / 2 }) }) { small ->
                            if (small) Row(verticalAlignment = Alignment.CenterVertically) {
                                UserAvatar(me, 36.dp)
                                Text(me?.name().orEmpty(), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            } else Text(t(R.string.settings), style = MaterialTheme.typography.headlineSmallEmphasized, color = MaterialTheme.colorScheme.primary)
                        }
                    },
                    actions = {
                        IcButton(R.drawable.ic_qr_code_2, t(R.string.qr_code)) { qr = true }
                        IcButton(R.drawable.ic_search, t(R.string.search)) { searching = true }
                        IcButton(R.drawable.ic_edit, t(R.string.edit)) { nav.go(Route.EditProfile) }
                    },
                    scrollBehavior = sb,
                )
            },
        ) { p ->
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(p).padding(top = 4.dp, bottom = 24.dp), Arrangement.spacedBy(16.dp)) {
                ProfileCard(me, { emoji = true }) { nav.go(Route.MyProfile) }

                val others = accounts.filter { it.index != current }
                SegmentedGroup(
                    others.map { a ->
                        Row3(a.name.ifEmpty { t(R.string.account_n, a.index + 1) }, prettyPhone(a.phone).ifEmpty { null }, leading = { AvatarImage(null, null, a.name.ifEmpty { "${a.index + 1}" }, a.userId, 40.dp) }) { app.td.switch(a.index) }
                    } + if (accounts.size < 5) listOf(Row3(t(R.string.add_account), icon = R.drawable.ic_person_add, hue = Hue.Blue) { app.td.addAccount() }) else emptyList(),
                )

                SegmentedGroup(listOf(Row3(t(R.string.my_profile), icon = R.drawable.ic_person_fill, hue = Hue.Red) { nav.go(Route.MyProfile) }))

                SegmentedGroup(
                    listOf(
                        Row3(t(R.string.saved_messages), icon = R.drawable.ic_bookmark_fill, hue = Hue.Blue) { openSaved(context, nav) },
                        Row3(t(R.string.calls), icon = R.drawable.ic_call, hue = Hue.Green) { nav.go(Route.Calls) },
                        Row3(t(R.string.devices), icon = R.drawable.ic_devices, hue = Hue.Orange, value = sessions?.toString()) { nav.go(Route.Devices) },
                        Row3(t(R.string.chat_folders), icon = R.drawable.ic_folder, hue = Hue.Cyan, value = folders.size.takeIf { it > 0 }?.toString()) { nav.go(Route.Folders) },
                    ),
                )

                SegmentedGroup(
                    listOf(
                        Row3(t(R.string.notifications), icon = R.drawable.ic_notifications_fill, hue = Hue.Red) { nav.go(Route.Notifications) },
                        Row3(t(R.string.privacy_security), icon = R.drawable.ic_lock_fill, hue = Hue.Grey) { nav.go(Route.Privacy) },
                        Row3(t(R.string.data_storage), icon = R.drawable.ic_storage, hue = Hue.Green, value = used?.let { Fmt.size(it) }) { nav.go(Route.StorageUse) },
                        Row3(t(R.string.appearance), icon = R.drawable.ic_palette, hue = Hue.Cyan, value = when (s.themeMode) { ThemeMode.System -> t(R.string.system); ThemeMode.Light -> t(R.string.light); ThemeMode.Dark -> t(R.string.dark) }) { nav.go(Route.Appearance) },
                        Row3(t(R.string.language), icon = R.drawable.ic_translate, hue = Hue.Purple, value = languageName(context)) { lang = true },
                    ),
                )

                SegmentedGroup(
                    listOf(
                        Row3(t(R.string.music), icon = R.drawable.ic_music_note, hue = Hue.Pink) { nav.go(Route.Music) },
                        Row3(t(R.string.my_stickers), icon = R.drawable.ic_sticker, hue = Hue.Orange) { nav.go(Route.MyStickers) },
                        Row3(t(R.string.saved_tags_and_chats), icon = R.drawable.ic_tag, hue = Hue.Blue) { nav.go(Route.Saved) },
                        Row3(t(R.string.story_archive), icon = R.drawable.ic_amp_stories, hue = Hue.Purple) { nav.go(Route.StoryArchive(app.store.selfId, true)) },
                        Row3(t(R.string.archived_chats), icon = R.drawable.ic_archive, hue = Hue.Grey) { nav.go(Route.Archive) },
                    ),
                )

                SegmentedGroup(
                    listOf(
                        Row3("Telegram Premium", icon = R.drawable.ic_workspace_premium, hue = Hue.Purple, value = if (app.store.me?.isPremium == true) t(R.string.on) else null) { nav.go(Route.Premium) },
                        Row3(t(R.string.stars), icon = R.drawable.ic_star_fill, hue = Hue.Yellow, value = stars.takeIf { it > 0 }?.let { Fmt.count(it.toInt()) }) { nav.go(Route.Stars) },
                        Row3("Telegram Business", icon = R.drawable.ic_campaign_fill, hue = Hue.Pink) { nav.go(Route.Business) },
                        Row3(t(R.string.send_gift), icon = R.drawable.ic_card_giftcard, hue = Hue.Green) { gift = true },
                    ),
                )

                SegmentedGroup(
                    listOf(
                        Row3("Telegram FAQ", icon = R.drawable.ic_comment, hue = Hue.Cyan) { openWeb(context, FAQ) },
                        Row3(t(R.string.about), icon = R.drawable.ic_info, hue = Hue.Grey, value = BuildConfig.VERSION_NAME) { nav.go(Route.About) },
                    ),
                )
            }
        }
        AnimatedVisibility(searching, enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) + slideInVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 12 }, exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())) {
            SettingsSearch({ lang = true }, { emoji = true }) { searching = false }
        }
    }
    if (emoji) EmojiStatusSheet(me?.emojiStatus) { emoji = false }
    if (qr) MyQrSheet { qr = false }
    if (lang) ChoiceSheet(t(R.string.language), L.languages.map { it.second ?: t(R.string.system) }, L.languages.indexOfFirst { it.first == L.lang(context) }, { lang = false }) { i ->
        val tag = L.languages[i].first
        if (tag != L.lang(context)) { L.set(context.applicationContext, tag); (context as? android.app.Activity)?.recreate() }
    }
}

private const val FAQ = "https://telegram.org/faq"

@Composable
private fun languageName(context: Context) = L.languages.first { it.first == L.lang(context) }.second ?: t(R.string.system)

/** Markazlashgan profil kartasi; profil rangi yoki NFT status bo'lsa - o'sha fonda. */
@Composable
private fun ProfileCard(me: TdApi.User?, status: () -> Unit, open: () -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    val look = userLook(me)
    val on = look?.onColor() ?: c.onPrimaryContainer
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u: Uri? ->
        if (u != null) scope.launch { copyToCache(context, u)?.let { f -> try { app.td.send(TdApi.SetProfilePhoto(TdApi.InputChatPhotoStatic(TdApi.InputFileLocal(f.path)), false)); context.toast(t(R.string.photo_updated)) } catch (e: TdException) { context.toast(e.message.orEmpty()) } } }
    }
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    Surface(open, Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = MaterialTheme.shapes.extraLarge, color = if (look != null) look.colors.last() else c.primaryContainer, contentColor = on, interactionSource = press) {
        Box {
            if (look != null) ProfileBackdrop(look, Modifier.matchParentSize(), 76.dp)
            Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 24.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                UserAvatar(me, 104.dp, shape = rememberMorph(MaterialShapes.Cookie9Sided, MaterialShapes.Cookie12Sided, pressed))
                Row(Modifier.padding(top = 14.dp, start = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(me?.name().orEmpty(), Modifier.weight(1f, false), style = MaterialTheme.typography.headlineSmallEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val id = me?.emojiStatus.emojiId()
                    if (id != 0L) StatusEmoji(id, Modifier.padding(start = 6.dp).size(26.dp), look?.badge ?: c.primary)
                }
                val line = listOfNotNull(me?.phoneNumber?.let(::prettyPhone)?.ifEmpty { null }, me?.usernames?.activeUsernames?.firstOrNull()?.let { "@$it" }).joinToString("  ·  ")
                Text(line, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium, color = on.copy(alpha = .8f), textAlign = TextAlign.Center, maxLines = 2)
                Spacer(Modifier.height(16.dp))
                ProfileActions(
                    on, Modifier,
                    Triple(t(R.string.status_short), R.drawable.ic_mood, status), Triple(t(R.string.color), R.drawable.ic_palette) { nav.go(Route.ProfileColor) },
                    Triple(t(R.string.photo_short), R.drawable.ic_photo_camera) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                )
            }
        }
    }
}

/** Mening QR kodim: t.me havolasi (username bo'lmasa - Telegram beradigan vaqtinchalik havola). */
@Composable
fun MyQrSheet(close: () -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val me = app.store.me
    val name = me?.usernames?.activeUsernames?.firstOrNull()
    val link by produceState(name?.let { "https://t.me/$it" }.orEmpty()) { if (value.isEmpty()) value = app.td.tryOrNull(TdApi.GetUserLink())?.url.orEmpty() }
    val c = MaterialTheme.colorScheme
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Skaner yaxshi o'qishi uchun: tungi rejimda ham och fon, to'q kod
            Surface(shape = MaterialTheme.shapes.extraLarge, color = c.primaryFixed, contentColor = c.onPrimaryFixed) {
                Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center) {
                        QrCode(link, Modifier.size(248.dp), c.onPrimaryFixed, hole = .27f)
                        UserAvatar(me, 58.dp, shape = rememberMorph(MaterialShapes.Cookie9Sided, MaterialShapes.Cookie9Sided, false))
                    }
                    Text(me?.name().orEmpty(), Modifier.padding(top = 20.dp), style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (name != null) Text("@$name", Modifier.padding(top = 2.dp), style = MaterialTheme.typography.titleMedium, color = c.onPrimaryFixedVariant)
                }
            }
            Text(t(R.string.qr_about), Modifier.padding(vertical = 16.dp), color = c.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({ context.copyText(link); context.toast(t(R.string.link_copied)) }, ButtonDefaults.shapes(), Modifier.weight(1f).height(56.dp), enabled = link.isNotEmpty()) { Ic(R.drawable.ic_content_copy, null, Modifier.size(20.dp)); Text(t(R.string.copy), Modifier.padding(start = 8.dp), maxLines = 1) }
                Button({ context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link), null)) }, ButtonDefaults.shapes(), Modifier.weight(1f).height(56.dp), enabled = link.isNotEmpty()) { Ic(R.drawable.ic_share, null, Modifier.size(20.dp)); Text(t(R.string.share), Modifier.padding(start = 8.dp), maxLines = 1) }
            }
        }
    }
}

/** Qidiruv uchun: yangi va eski o'zbek alifbosidagi yozuvlar bir xil ko'riladi (ş = sh, ç = ch, ö = o'). */
fun foldText(s: String): String = s.lowercase().replace("ş", "sh").replace("ç", "ch").replace("ö", "o").replace("ğ", "g").replace("ñ", "ng").filter { it != '\'' && it != '’' && it != 'ʻ' && it != '`' }

private class Found(val title: String, val path: String?, val icon: Int, val hue: Hue, val go: () -> Unit)

@Composable
private fun SettingsSearch(language: () -> Unit, status: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val nav = LocalNav.current
    var q by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val all = buildList {
        fun at(r: Route): () -> Unit = { nav.go(r) }
        val profile = t(R.string.my_profile); val privacy = t(R.string.privacy_security); val data = t(R.string.data_storage); val look = t(R.string.appearance)
        fun put(title: Int, path: String?, icon: Int, hue: Hue, go: () -> Unit) { add(Found(t(title), path, icon, hue, go)) }
        put(R.string.my_profile, null, R.drawable.ic_person_fill, Hue.Red, at(Route.MyProfile))
        put(R.string.first_name, profile, R.drawable.ic_edit, Hue.Red, at(Route.EditProfile)); put(R.string.username, profile, R.drawable.ic_alternate_email, Hue.Red, at(Route.EditProfile))
        put(R.string.bio, profile, R.drawable.ic_info, Hue.Red, at(Route.EditProfile)); put(R.string.birthday, profile, R.drawable.ic_calendar_month, Hue.Red, at(Route.EditProfile))
        put(R.string.emoji_status, profile, R.drawable.ic_mood, Hue.Red, status); put(R.string.profile_look, profile, R.drawable.ic_palette, Hue.Red, at(Route.ProfileColor))
        put(R.string.log_out, profile, R.drawable.ic_logout, Hue.Red, at(Route.EditProfile))
        put(R.string.saved_messages, null, R.drawable.ic_bookmark_fill, Hue.Blue) { openSaved(context, nav) }
        put(R.string.saved_tags_and_chats, null, R.drawable.ic_tag, Hue.Blue, at(Route.Saved)); put(R.string.calls, null, R.drawable.ic_call, Hue.Green, at(Route.Calls))
        put(R.string.devices, null, R.drawable.ic_devices, Hue.Orange, at(Route.Devices)); put(R.string.chat_folders, null, R.drawable.ic_folder, Hue.Cyan, at(Route.Folders))
        put(R.string.notifications, null, R.drawable.ic_notifications_fill, Hue.Red, at(Route.Notifications))
        put(R.string.show_message_text, t(R.string.notifications), R.drawable.ic_visibility, Hue.Red, at(Route.Notifications)); put(R.string.background_mode, t(R.string.notifications), R.drawable.ic_notifications_active, Hue.Red, at(Route.Notifications))
        put(R.string.privacy_security, null, R.drawable.ic_lock_fill, Hue.Grey, at(Route.Privacy))
        put(R.string.blocked_users, privacy, R.drawable.ic_block, Hue.Grey, at(Route.Blocked)); put(R.string.passcode_lock, privacy, R.drawable.ic_lock, Hue.Grey, at(Route.Passcode)); put(R.string.two_step, privacy, R.drawable.ic_key, Hue.Grey, at(Route.TwoStep))
        listOf(R.string.phone_number to R.drawable.ic_call, R.string.last_seen to R.drawable.ic_schedule, R.string.profile_photo to R.drawable.ic_image, R.string.forwarded_messages to R.drawable.ic_forward, R.string.voice_messages to R.drawable.ic_mic, R.string.adding_to_groups to R.drawable.ic_group_add)
            .forEach { (s, i) -> put(s, privacy, i, Hue.Grey, at(Route.Privacy)) }
        put(R.string.data_storage, null, R.drawable.ic_storage, Hue.Green, at(Route.StorageUse)); put(R.string.clear_cache, data, R.drawable.ic_delete, Hue.Green, at(Route.StorageUse))
        put(R.string.auto_download, data, R.drawable.ic_download, Hue.Green, at(Route.AutoDownload)); put(R.string.proxy_title, data, R.drawable.ic_language, Hue.Green, at(Route.Proxy))
        put(R.string.appearance, null, R.drawable.ic_palette, Hue.Cyan, at(Route.Appearance))
        listOf(R.string.theme to R.drawable.ic_dark_mode, R.string.color to R.drawable.ic_palette, R.string.message_text to R.drawable.ic_format_size, R.string.bubble_corners to R.drawable.ic_rounded_corner, R.string.compact_chat to R.drawable.ic_view_agenda, R.string.send_with_enter to R.drawable.ic_keyboard, R.string.autoplay_gifs_and_videos to R.drawable.ic_gif_box, R.string.app_icon to R.drawable.ic_auto_awesome)
            .forEach { (s, i) -> put(s, look, i, Hue.Cyan, at(Route.Appearance)) }
        put(R.string.chat_wallpaper, look, R.drawable.ic_image, Hue.Cyan, at(Route.Wallpapers(0))); put(R.string.language, null, R.drawable.ic_translate, Hue.Purple, language)
        put(R.string.music, null, R.drawable.ic_music_note, Hue.Pink, at(Route.Music)); put(R.string.my_stickers, null, R.drawable.ic_sticker, Hue.Orange, at(Route.MyStickers))
        put(R.string.story_archive, null, R.drawable.ic_amp_stories, Hue.Purple, at(Route.StoryArchive(context.messa.store.selfId, true))); put(R.string.archived_chats, null, R.drawable.ic_archive, Hue.Grey, at(Route.Archive))
        put(R.string.stars, null, R.drawable.ic_star_fill, Hue.Yellow, at(Route.Stars)); add(Found("Telegram Premium", null, R.drawable.ic_workspace_premium, Hue.Purple, at(Route.Premium))); add(Found("Telegram Business", null, R.drawable.ic_campaign_fill, Hue.Pink, at(Route.Business)))
        add(Found("Telegram FAQ", null, R.drawable.ic_comment, Hue.Cyan) { openWeb(context, FAQ) }); put(R.string.about, null, R.drawable.ic_info, Hue.Grey, at(Route.About))
    }
    val key = foldText(q.trim())
    val shown = if (key.isEmpty()) all else all.filter { foldText(it.title).contains(key) || it.path?.let { p -> foldText(p).contains(key) } == true }.sortedByDescending { foldText(it.title).contains(key) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.statusBarsPadding().imePadding()) {
            OutlinedTextField(
                q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).focusRequester(focus), placeholder = { Text(t(R.string.search_settings)) }, singleLine = true, shape = CircleShape, colors = searchColors(),
                leadingIcon = { IcButton(R.drawable.ic_arrow_back, t(R.string.close), onClick = close) },
                trailingIcon = if (q.isEmpty()) null else ({ IcButton(R.drawable.ic_close, t(R.string.clear)) { q = "" } }),
            )
            if (shown.isEmpty()) EmptyState(R.drawable.ic_search, t(R.string.nothing_found), t(R.string.no_results_for_x, q.trim()))
            else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                itemsIndexed(shown, { _, f -> f.title + "|" + f.path }) { i, f -> SegRow(Row3(f.title, f.path, f.icon, hue = f.hue) { close(); f.go() }, i, shown.size, Modifier.animateItem()) }
            }
        }
    }
}

/** Hisobdan chiqish: tasdiq bilan. */
@Composable
fun LogOutDialog(close: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        close, icon = { Ic(R.drawable.ic_logout) }, title = { Text(t(R.string.log_out_of_your_account)) }, text = { Text(t(R.string.all_secret_chats_and_downloaded_files_wi)) },
        confirmButton = {
            Button({ close(); context.messa.td.post(TdApi.LogOut()) { if (it is TdApi.Error) android.os.Handler(android.os.Looper.getMainLooper()).post { context.toast(it.message) } } }, ButtonDefaults.shapes(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)) { Text(t(R.string.log_out)) }
        },
        dismissButton = { TextButton(close, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}
