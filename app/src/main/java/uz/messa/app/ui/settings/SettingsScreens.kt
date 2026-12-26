package uz.messa.app.ui.settings

import uz.messa.app.i18n.t
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.BuildConfig
import uz.messa.app.R
import uz.messa.app.data.Palette
import uz.messa.app.data.Settings
import uz.messa.app.data.ThemeMode
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.TdException
import uz.messa.app.td.name
import uz.messa.app.td.senderName
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.common.BackButton
import uz.messa.app.ui.emoji.StatusEmoji
import uz.messa.app.ui.emoji.emojiId
import uz.messa.app.ui.common.EmptyState
import uz.messa.app.ui.common.Hue
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.LoadingBox
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SectionTitle
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.common.SenderAvatar
import uz.messa.app.ui.common.UserAvatar
import uz.messa.app.ui.common.copyText
import uz.messa.app.ui.common.storeRevision
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.stories.Connected
import uz.messa.app.ui.stories.copyToCache
import uz.messa.app.ui.theme.LocalSettings
import kotlin.math.roundToInt

@Composable
fun Page(title: String, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val nav = LocalNav.current
    val sb = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        Modifier.nestedScroll(sb.nestedScrollConnection),
        topBar = { LargeFlexibleTopAppBar({ uz.messa.app.ui.common.BigTitle(title) }, subtitle = subtitle?.let { { Text(it) } }, navigationIcon = { BackButton { nav.back() } }, scrollBehavior = sb) },
    ) { p -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(p).padding(top = 8.dp, bottom = 32.dp), content = content) }
}

private val SEEDS get() = listOf(0xFF6750A4, 0xFF0061A4, 0xFF006B5E, 0xFF386A20, 0xFF8B5000, 0xFFBA1A1A, 0xFF9C4068, 0xFF5B5F00).map { it.toInt() }

@Composable
fun AppearanceScreen() {
    val app = LocalContext.current.messa
    val nav = LocalNav.current
    val s = LocalSettings.current
    fun set(f: (Settings) -> Settings) { app.prefs.update(f) }
    Page(t(R.string.appearance)) {
        // Jonli namuna
        Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(4.dp)) {
                val r = s.bubbleRadius.dp
                val st = MaterialTheme.typography.bodyLarge.let { it.copy(fontSize = it.fontSize * s.textScale, lineHeight = it.lineHeight * s.textScale) }
                Surface(shape = RoundedCornerShape(r, r, r, 6.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) { Text(t(R.string.how_do_you_like_the_new_design), Modifier.padding(14.dp, 10.dp), style = st) }
                Surface(Modifier.align(Alignment.End), shape = RoundedCornerShape(r, r, 6.dp, r), color = MaterialTheme.colorScheme.primaryContainer) { Text(t(R.string.very_lively), Modifier.padding(14.dp, 10.dp), style = st) }
            }
        }
        SectionTitle(t(R.string.theme))
        Connected(listOf(t(R.string.system), t(R.string.light), t(R.string.dark)), s.themeMode.ordinal) { i -> set { it.copy(themeMode = ThemeMode.entries[i]) } }
        SectionTitle(t(R.string.color))
        if (Build.VERSION.SDK_INT >= 31) SegmentedGroup(listOf(Row3(t(R.string.use_wallpaper_colors), t(R.string.material_you_dynamic_colors), R.drawable.ic_palette, checked = s.dynamicColor) { set { it.copy(dynamicColor = !it.dynamicColor) } }))
        if (!s.dynamicColor || Build.VERSION.SDK_INT < 31) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp), Arrangement.SpaceBetween) {
                SEEDS.forEach { c -> Box(Modifier.size(38.dp).clip(if (s.seed == c) MaterialShapes.Cookie9Sided.toShape() else MaterialShapes.Circle.toShape()).background(Color(c)).clickable { set { it.copy(seed = c) } }, Alignment.Center) { if (s.seed == c) Ic(R.drawable.ic_check, null, tint = Color.White) } }
            }
            var open by remember { mutableStateOf(false) }
            val names = mapOf(Palette.Expressive to "Expressive", Palette.Vibrant to t(R.string.vibrant), Palette.TonalSpot to t(R.string.calm), Palette.Fidelity to t(R.string.faithful))
            Box(Modifier.padding(horizontal = 16.dp)) {
                SplitButtonLayout(
                    { SplitButtonDefaults.TonalLeadingButton({ set { it.copy(palette = Palette.entries[(it.palette.ordinal + 1) % Palette.entries.size]) } }) { Ic(R.drawable.ic_auto_awesome, null, Modifier.size(SplitButtonDefaults.LeadingIconSize)); Spacer(Modifier.width(8.dp)); Text(t(R.string.palette_x, names[s.palette])) } },
                    { SplitButtonDefaults.TonalTrailingButton(open, { open = it }) { Ic(if (open) R.drawable.ic_keyboard_arrow_up else R.drawable.ic_keyboard_arrow_down, t(R.string.choose)) } },
                )
                DropdownMenuPopup(open, { open = false }) {
                    DropdownMenuGroup(MenuDefaults.groupShapes()) {
                        Palette.entries.forEachIndexed { i, p ->
                            SelectableDropdownMenuItem(
                                s.palette == p, { set { it.copy(palette = p) }; open = false }, { Text(names.getValue(p)) }, MenuDefaults.itemShape(i, Palette.entries.size),
                                selectedLeadingIcon = { Ic(R.drawable.ic_check, null, Modifier.size(MenuDefaults.LeadingIconSize)) },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            SliderRow(t(R.string.contrast), s.contrast, 0f..1f, { "${(it * 100).roundToInt()}%" }) { v -> set { it.copy(contrast = v) } }
        }
        SectionTitle(t(R.string.shape_and_font))
        SliderRow(t(R.string.font_roundness), s.roundFont, 0f..100f, { "${it.roundToInt()}" }, 0, 3) { v -> set { it.copy(roundFont = v) } }
        SliderRow(t(R.string.message_text), s.textScale, .85f..1.5f, { "${(it * 100).roundToInt()}%" }, 1, 3) { v -> set { it.copy(textScale = v) } }
        SliderRow(t(R.string.bubble_corners), s.bubbleRadius, 6f..28f, { "${it.roundToInt()} dp" }, 2, 3) { v -> set { it.copy(bubbleRadius = v) } }
        SectionTitle(t(R.string.behavior))
        SegmentedGroup(
            listOf(
                Row3(t(R.string.expressive_motion), t(R.string.springy_animations), R.drawable.ic_animation, checked = s.expressiveMotion) { set { it.copy(expressiveMotion = !it.expressiveMotion) } },
                Row3(t(R.string.autoplay_gifs_and_videos), icon = R.drawable.ic_gif_box, checked = s.autoplay) { set { it.copy(autoplay = !it.autoplay) } },
                Row3(t(R.string.send_with_enter), icon = R.drawable.ic_keyboard, checked = s.sendOnEnter) { set { it.copy(sendOnEnter = !it.sendOnEnter) } },
                Row3(t(R.string.compact_chat), t(R.string.compact_chat_sub), R.drawable.ic_view_agenda, checked = s.compactChat) { set { it.copy(compactChat = !it.compactChat) } },
                Row3(t(R.string.chat_wallpaper), t(R.string.chat_wallpaper_sub), R.drawable.ic_image) { nav.go(Route.Wallpapers(0)) },
            ),
        )
        SectionTitle(t(R.string.app_icon))
        AppIconPicker()
    }
}

@Composable
private fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, label: (Float) -> String, index: Int = 0, count: Int = 1, onDone: (Float) -> Unit) {
    var v by remember(value) { mutableFloatStateOf(value) }
    val o = 20.dp; val n = 4.dp
    val shape = RoundedCornerShape(if (index == 0) o else n, if (index == 0) o else n, if (index == count - 1) o else n, if (index == count - 1) o else n)
    Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = if (index == count - 1) 0.dp else 2.dp), shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHigh) { Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
        Row { Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLargeEmphasized); Text(label(v), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLargeEmphasized) }
        Slider(v, { v = it }, valueRange = range, onValueChangeFinished = { onDone(v) })
    } }
}

@Composable
fun NotificationsScreen() {
    val app = LocalContext.current.messa
    val s = LocalSettings.current
    val scope = rememberCoroutineScope()
    val scopes = listOf(Triple(t(R.string.private_chats), R.drawable.ic_person, TdApi.NotificationSettingsScopePrivateChats()), Triple(t(R.string.groups), R.drawable.ic_group, TdApi.NotificationSettingsScopeGroupChats()), Triple(t(R.string.channels), R.drawable.ic_campaign, TdApi.NotificationSettingsScopeChannelChats()))
    var v by remember { mutableIntStateOf(0) }
    val cur by produceState<List<TdApi.ScopeNotificationSettings?>>(emptyList(), v) { value = scopes.map { app.td.tryOrNull(TdApi.GetScopeNotificationSettings(it.third)) } }
    fun set(i: Int, f: (TdApi.ScopeNotificationSettings) -> Unit) { val x = cur.getOrNull(i) ?: return; f(x); scope.launch { app.td.tryOrNull(TdApi.SetScopeNotificationSettings(scopes[i].third, x)); v++ } }
    Page(t(R.string.notifications)) {
        SectionTitle(t(R.string.messages))
        SegmentedGroup(scopes.mapIndexed { i, (t, ic, _) -> Row3(t, if ((cur.getOrNull(i)?.muteFor ?: 0) > 0) t(R.string.off_2) else t(R.string.on), ic, checked = (cur.getOrNull(i)?.muteFor ?: 0) == 0) { set(i) { x -> x.muteFor = if (x.muteFor > 0) 0 else Int.MAX_VALUE } } })
        SectionTitle(t(R.string.show_message_text))
        SegmentedGroup(scopes.mapIndexed { i, (t, ic, _) -> Row3(t, icon = ic, checked = cur.getOrNull(i)?.showPreview == true) { set(i) { x -> x.showPreview = !x.showPreview } } })
        SectionTitle(t(R.string.stories))
        SegmentedGroup(listOf(Row3(t(R.string.story_notifications), icon = R.drawable.ic_amp_stories, checked = cur.getOrNull(0)?.let { !it.useDefaultMuteStories && !it.muteStories } == true) { set(0) { x -> val on = !x.useDefaultMuteStories && !x.muteStories; x.useDefaultMuteStories = false; x.muteStories = on } }))
        SectionTitle(t(R.string.background_mode))
        SegmentedGroup(listOf(Row3(t(R.string.stay_connected), t(R.string.no_firebase_a_background_service_is_need), R.drawable.ic_notifications_active, checked = s.keepAlive) { app.prefs.update { it.copy(keepAlive = !it.keepAlive) } }))
    }
}

@Composable
fun PrivacyScreen() {
    val app = LocalContext.current.messa
    val context = LocalContext.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    // Tartib Telegram iOS'dagidek
    val items = listOf(
        Triple(t(R.string.phone_number), R.drawable.ic_call, TdApi.UserPrivacySettingShowPhoneNumber() as TdApi.UserPrivacySetting), Triple(t(R.string.last_seen), R.drawable.ic_schedule, TdApi.UserPrivacySettingShowStatus()),
        Triple(t(R.string.profile_photo), R.drawable.ic_image, TdApi.UserPrivacySettingShowProfilePhoto()), Triple(t(R.string.bio), R.drawable.ic_info, TdApi.UserPrivacySettingShowBio()),
        Triple(t(R.string.birthday), R.drawable.ic_calendar_month, TdApi.UserPrivacySettingShowBirthdate()),
        Triple(t(R.string.forwarded_messages), R.drawable.ic_forward, TdApi.UserPrivacySettingShowLinkInForwardedMessages()), Triple(t(R.string.calls), R.drawable.ic_phone_in_talk, TdApi.UserPrivacySettingAllowCalls()),
        Triple(t(R.string.voice_messages), R.drawable.ic_mic, TdApi.UserPrivacySettingAllowPrivateVoiceAndVideoNoteMessages()), Triple(t(R.string.adding_to_groups), R.drawable.ic_group_add, TdApi.UserPrivacySettingAllowChatInvites()),
    )
    var v by remember { mutableIntStateOf(0) }
    val rules by produceState<List<TdApi.UserPrivacySettingRules?>>(emptyList(), v) { value = items.map { app.td.tryOrNull(TdApi.GetUserPrivacySettingRules(it.third)) } }
    var edit by remember { mutableIntStateOf(-1) }
    fun base(r: TdApi.UserPrivacySettingRules?): Int = when { r == null -> -1; r.rules.any { it is TdApi.UserPrivacySettingRuleAllowAll } -> 0; r.rules.any { it is TdApi.UserPrivacySettingRuleAllowContacts } -> 1; else -> 2 }
    val names = listOf(t(R.string.everybody), t(R.string.my_contacts), t(R.string.nobody))
    val blocked by produceState<Int?>(null) { value = app.td.tryOrNull(TdApi.GetBlockedMessageSenders(TdApi.BlockListMain(), 0, 1))?.totalCount }
    val twoStep by produceState<Boolean?>(null) { value = app.td.tryOrNull(TdApi.GetPasswordState())?.hasPassword }
    Page(t(R.string.privacy_security)) {
        SegmentedGroup(listOf(
            Row3(t(R.string.blocked_users), icon = R.drawable.ic_block, hue = Hue.Red, value = blocked?.toString()) { nav.go(Route.Blocked) },
            Row3(t(R.string.two_step), icon = R.drawable.ic_key, hue = Hue.Orange, value = twoStep?.let { if (it) t(R.string.on) else t(R.string.off) }) { nav.go(Route.TwoStep) },
            Row3(t(R.string.passcode_lock), icon = R.drawable.ic_lock_fill, hue = Hue.Green, value = if (LocalSettings.current.passcode.isNotEmpty()) t(R.string.on) else t(R.string.off)) { nav.go(Route.Passcode) },
        ))
        SectionTitle(t(R.string.who_can_see))
        SegmentedGroup(items.mapIndexed { i, (t, ic, _) -> Row3(t, icon = ic, hue = Hue.Grey, value = names.getOrNull(base(rules.getOrNull(i)))) { edit = i } })
    }
    if (edit >= 0) {
        val i = edit
        uz.messa.app.ui.common.ChoiceSheet(items[i].first, names, base(rules.getOrNull(i)), { edit = -1 }, t(R.string.who_can_see)) { k ->
            // Istisno qoidalari (aniq foydalanuvchi/guruhlar) saqlab qolinadi
            val keep = rules.getOrNull(i)?.rules.orEmpty().filter { it !is TdApi.UserPrivacySettingRuleAllowAll && it !is TdApi.UserPrivacySettingRuleAllowContacts && it !is TdApi.UserPrivacySettingRuleRestrictAll && it !is TdApi.UserPrivacySettingRuleRestrictContacts }
            val b: List<TdApi.UserPrivacySettingRule> = when (k) { 0 -> listOf(TdApi.UserPrivacySettingRuleAllowAll()); 1 -> listOf(TdApi.UserPrivacySettingRuleAllowContacts(), TdApi.UserPrivacySettingRuleRestrictAll()); else -> listOf(TdApi.UserPrivacySettingRuleRestrictAll()) }
            scope.launch { try { app.td.send(TdApi.SetUserPrivacySettingRules(items[i].third, TdApi.UserPrivacySettingRules((keep + b).toTypedArray()))) } catch (e: TdException) { context.toast(e.message.orEmpty()) }; v++ }
        }
    }
}

@Composable
fun BlockedScreen() {
    val app = LocalContext.current.messa
    val scope = rememberCoroutineScope()
    var v by remember { mutableIntStateOf(0) }
    val list by produceState<List<TdApi.MessageSender>?>(null, v) { value = app.td.tryOrNull(TdApi.GetBlockedMessageSenders(TdApi.BlockListMain(), 0, 100))?.senders?.toList().orEmpty() }
    Page(t(R.string.blocked_users), list?.let { t(R.string.x_items, it.size) }) {
        val l = list
        when {
            l == null -> Box(Modifier.fillMaxWidth().height(200.dp), Alignment.Center) { LoadingIndicator() }
            l.isEmpty() -> EmptyState(R.drawable.ic_block, t(R.string.nobody_is_blocked), modifier = Modifier.height(400.dp))
            else -> SegmentedGroup(l.map { s -> Row3(app.store.senderName(s), t(R.string.tap_to_unblock), leading = { SenderAvatar(s, 44.dp) }) { scope.launch { app.td.tryOrNull(TdApi.SetMessageSenderBlockList(s, null)); v++ } } })
        }
    }
}

@Composable
fun DevicesScreen() {
    val app = LocalContext.current.messa
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var v by remember { mutableIntStateOf(0) }
    var kill by remember { mutableStateOf<TdApi.Session?>(null) }
    var all by remember { mutableStateOf(false) }
    val list by produceState<List<TdApi.Session>?>(null, v) { value = app.td.tryOrNull(TdApi.GetActiveSessions())?.sessions?.toList().orEmpty() }
    fun run(f: TdApi.Function<*>) = scope.launch { try { app.td.send(f) } catch (e: TdException) { context.toast(e.message.orEmpty()) }; v++ }
    fun row(s: TdApi.Session, click: () -> Unit): Row3 { val seen = if (s.isCurrent) t(R.string.online) else Fmt.ago(s.lastActiveDate); return Row3("${s.applicationName} ${s.applicationVersion}", "${s.deviceModel}, ${s.platform} ${s.systemVersion}\n${s.location} · $seen", R.drawable.ic_devices, onClick = click) }
    Page(t(R.string.devices), list?.let { t(R.string.x_sessions, it.size) }) {
        val l = list
        if (l == null) { Box(Modifier.fillMaxWidth().height(200.dp), Alignment.Center) { LoadingIndicator() }; return@Page }
        SectionTitle(t(R.string.this_device))
        SegmentedGroup(l.filter { it.isCurrent }.map { row(it) {} })
        val rest = l.filterNot { it.isCurrent }
        if (rest.isNotEmpty()) {
            SectionTitle(t(R.string.other_sessions))
            SegmentedGroup(rest.map { s -> row(s) { kill = s } })
            Spacer(Modifier.height(16.dp))
            SegmentedGroup(listOf(Row3(t(R.string.terminate_all_other_sessions), icon = R.drawable.ic_logout, danger = true) { all = true }))
        }
    }
    if (kill != null || all) AlertDialog(
        { kill = null; all = false }, icon = { Ic(R.drawable.ic_logout) }, title = { Text(if (all) t(R.string.terminate_all) else t(R.string.terminate_session)) }, text = { kill?.let { Text("${it.applicationName}, ${it.deviceModel}") } },
        confirmButton = { Button({ kill?.let { run(TdApi.TerminateSession(it.id)) } ?: run(TdApi.TerminateAllOtherSessions()); kill = null; all = false }, ButtonDefaults.shapes()) { Text(t(R.string.terminate)) } },
        dismissButton = { TextButton({ kill = null; all = false }, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}

@Composable
fun StorageScreen() {
    val app = LocalContext.current.messa
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var v by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val st by produceState<TdApi.StorageStatisticsFast?>(null, v) { value = app.td.tryOrNull(TdApi.GetStorageStatisticsFast()) }
    val strokePx = with(androidx.compose.ui.platform.LocalDensity.current) { 14.dp.toPx() }
    Page(t(R.string.data_storage)) {
        val s = st
        if (s == null) Box(Modifier.fillMaxWidth().height(200.dp), Alignment.Center) { LoadingIndicator() }
        else {
            val total = s.filesSize + s.databaseSize
            Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), Alignment.Center) {
                val stroke = androidx.compose.ui.graphics.drawscope.Stroke(strokePx, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                CircularWavyProgressIndicator({ if (total > 0) s.filesSize.toFloat() / total else 0f }, Modifier.size(200.dp), stroke = stroke, trackStroke = stroke, wavelength = 48.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(Fmt.size(total), style = MaterialTheme.typography.headlineMediumEmphasized); Text(t(R.string.total), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            SegmentedGroup(listOf(Row3(t(R.string.media_files), t(R.string.x_items, s.fileCount), R.drawable.ic_image, value = Fmt.size(s.filesSize)) {}, Row3(t(R.string.database), icon = R.drawable.ic_storage, value = Fmt.size(s.databaseSize)) {}))
            val h = ButtonDefaults.MediumContainerHeight
            Button({
                busy = true
                scope.launch {
                    try { app.td.send(TdApi.OptimizeStorage(0, 0, 0, 0, emptyArray(), LongArray(0), LongArray(0), false, 0)); java.io.File(context.cacheDir, "up").deleteRecursively(); context.toast(t(R.string.cache_cleared)) } catch (e: TdException) { context.toast(e.message.orEmpty()) }
                    busy = false; v++
                }
            }, ButtonDefaults.shapesFor(h), Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 8.dp).height(h), enabled = !busy) { if (busy) LoadingIndicator() else Text(t(R.string.clear_cache), style = ButtonDefaults.textStyleFor(h)) }
            uz.messa.app.ui.common.Note(t(R.string.media_stays_in_the_telegram_cloud_and_is))
        }
        SegmentedGroup(listOf(
            Row3(t(R.string.auto_download), icon = R.drawable.ic_download, hue = Hue.Green) { nav.go(Route.AutoDownload) },
            Row3(t(R.string.proxy_title), t(R.string.proxy_sub), R.drawable.ic_language, hue = Hue.Blue) { nav.go(Route.Proxy) },
        ))
    }
}

@Composable
fun EditProfileScreen() {
    val app = LocalContext.current.messa
    val context = LocalContext.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    storeRevision()
    val me = app.store.me
    if (me == null) { LoadingBox(); return }
    var first by rememberSaveable { mutableStateOf(me.firstName) }
    var last by rememberSaveable { mutableStateOf(me.lastName) }
    var user by rememberSaveable { mutableStateOf(me.usernames?.editableUsername.orEmpty()) }
    val full by produceState<TdApi.UserFullInfo?>(null) { value = app.td.tryOrNull(TdApi.GetUserFullInfo(me.id)) }
    val origBio = full?.bio?.text ?: if (full == null) null else ""
    var birth by remember { mutableStateOf<TdApi.Birthdate?>(null) }
    var birthChanged by remember { mutableStateOf(false) }
    var birthDialog by remember { mutableStateOf(false) }
    var out by remember { mutableStateOf(false) }
    val shownBirth = if (birthChanged) birth else full?.birthdate
    var bio by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u: Uri? ->
        if (u != null) scope.launch { copyToCache(context, u)?.let { f -> try { app.td.send(TdApi.SetProfilePhoto(TdApi.InputChatPhotoStatic(TdApi.InputFileLocal(f.path)), false)); context.toast(t(R.string.photo_updated)) } catch (e: TdException) { context.toast(e.message.orEmpty()) } } }
    }
    Page(t(R.string.profile)) {
        Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) {
            Box(Modifier.clickable { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                UserAvatar(me, 132.dp, shape = MaterialShapes.Cookie9Sided.toShape())
                Box(Modifier.align(Alignment.BottomEnd).size(44.dp).clip(MaterialShapes.Cookie6Sided.toShape()).background(MaterialTheme.colorScheme.tertiary), Alignment.Center) { Ic(R.drawable.ic_photo_camera, t(R.string.change_photo), tint = MaterialTheme.colorScheme.onTertiary) }
            }
        }
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(first, { first = it.take(64) }, Modifier.fillMaxWidth(), label = { Text(t(R.string.first_name)) }, singleLine = true, shape = MaterialTheme.shapes.large)
            OutlinedTextField(last, { last = it.take(64) }, Modifier.fillMaxWidth(), label = { Text(t(R.string.last_name)) }, singleLine = true, shape = MaterialTheme.shapes.large)
            OutlinedTextField(user, { user = it.filter { c -> c.isLetterOrDigit() || c == '_' }.take(32) }, Modifier.fillMaxWidth(), label = { Text(t(R.string.username)) }, prefix = { Text("@") }, singleLine = true, shape = MaterialTheme.shapes.large)
            OutlinedTextField(bio ?: origBio.orEmpty(), { bio = it.take(if (me.isPremium) 140 else 70) }, Modifier.fillMaxWidth(), label = { Text(t(R.string.bio)) }, shape = MaterialTheme.shapes.large, enabled = origBio != null)
            OutlinedTextField(
                shownBirth?.let { "${it.day}.${"%02d".format(it.month)}${if (it.year > 0) ".${it.year}" else ""}" }.orEmpty(), {}, Modifier.fillMaxWidth(), readOnly = true, enabled = full != null,
                label = { Text(t(R.string.birthday)) }, placeholder = { Text(t(R.string.add_birthday)) }, leadingIcon = { Ic(R.drawable.ic_calendar_month) }, shape = MaterialTheme.shapes.large,
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }.also { src ->
                    androidx.compose.runtime.LaunchedEffect(src) { src.interactions.collect { if (it is androidx.compose.foundation.interaction.PressInteraction.Release) birthDialog = true } }
                },
            )
            val h = ButtonDefaults.MediumContainerHeight
            Button({
                busy = true
                scope.launch {
                    try {
                        if (first.trim() != me.firstName || last.trim() != me.lastName) app.td.send(TdApi.SetName(first.trim(), last.trim()))
                        if (user != me.usernames?.editableUsername.orEmpty()) app.td.send(TdApi.SetUsername(user))
                        bio?.let { if (it != origBio) app.td.send(TdApi.SetBio(it.trim())) }
                        if (birthChanged) app.td.send(TdApi.SetBirthdate(birth))
                        nav.back()
                    } catch (e: TdException) {
                        context.toast(when { e.message!!.contains("USERNAME_OCCUPIED") -> t(R.string.this_username_is_taken); e.message!!.contains("USERNAME_INVALID") -> t(R.string.invalid_username_at_least_5_characters); else -> e.message.orEmpty() })
                    }
                    busy = false
                }
            }, ButtonDefaults.shapesFor(h), Modifier.fillMaxWidth().height(h), enabled = first.isNotBlank() && !busy) { if (busy) LoadingIndicator() else Text(t(R.string.save), style = ButtonDefaults.textStyleFor(h)) }
        }
        Spacer(Modifier.height(24.dp))
        SegmentedGroup(listOf(Row3(t(R.string.log_out), icon = R.drawable.ic_logout, danger = true) { out = true }))
    }
    if (out) LogOutDialog { out = false }
    if (birthDialog) uz.messa.app.ui.profile.BirthdateDialog(shownBirth, { birthDialog = false }) { birth = it; birthChanged = true; birthDialog = false }
}

@Composable
fun AboutScreen() {
    val context = LocalContext.current
    val td by produceState("…") { value = (context.messa.td.tryOrNull(TdApi.GetOption("version")) as? TdApi.OptionValueString)?.value ?: "?" }
    Page(t(R.string.about)) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(128.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(MaterialTheme.colorScheme.primary), Alignment.Center) { Ic(R.drawable.ic_send_fill, null, Modifier.size(60.dp), MaterialTheme.colorScheme.onPrimary) }
            Text("Messa", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.displayMediumEmphasized)
            Text(t(R.string.unofficial_telegram_client), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        SegmentedGroup(
            listOf(
                Row3(t(R.string.version), icon = R.drawable.ic_info, value = BuildConfig.VERSION_NAME) { context.copyText(BuildConfig.VERSION_NAME) }, Row3("TDLib", "tdlib/td 1b9efe8 · TGX-Android yig'masi", R.drawable.ic_storage, value = td) {},
                Row3(t(R.string.design), "Material 3 Expressive 1.5.0 · Google Sans Flex (OFL)", R.drawable.ic_palette) {},
            ),
        )
    }
}
