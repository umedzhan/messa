package uz.messa.app.ui.profile

import uz.messa.app.i18n.t
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.TdException
import uz.messa.app.td.name
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.common.AvatarImage
import uz.messa.app.ui.common.BackButton
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SectionTitle
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.common.copyText
import uz.messa.app.ui.common.rememberMorph
import uz.messa.app.ui.common.storeRevision
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.emoji.CustomEmoji
import uz.messa.app.ui.emoji.emojiId
import uz.messa.app.ui.stories.Connected
import uz.messa.app.ui.stories.StoryTile
import uz.messa.app.ui.stories.copyToCache

@Composable
fun MyProfileScreen() {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    storeRevision()
    val me = app.store.me ?: return
    var sheet by remember { mutableStateOf(false) }
    var spin by remember { mutableStateOf(false) }
    var birth by remember { mutableStateOf(false) }
    var infoV by remember { mutableIntStateOf(0) }
    val info by produceState<TdApi.UserFullInfo?>(null, me.id, infoV) { value = app.td.tryOrNull(TdApi.GetUserFullInfo(me.id)) }
    val stories by produceState<List<TdApi.Story>>(emptyList(), me.id) { value = app.td.tryOrNull(TdApi.GetChatPostedToChatPageStories(me.id, 0, 30))?.stories?.toList().orEmpty() }
    val status = me.emojiStatus
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u: Uri? ->
        if (u != null) scope.launch { copyToCache(context, u)?.let { f -> try { app.td.send(TdApi.SetProfilePhoto(TdApi.InputChatPhotoStatic(TdApi.InputFileLocal(f.path)), false)); context.toast(t(R.string.photo_updated)) } catch (e: TdException) { context.toast(e.message.orEmpty()) } } }
    }
    val sb = TopAppBarDefaults.pinnedScrollBehavior()
    val scroll = rememberScrollState()
    val collapsed by remember { androidx.compose.runtime.derivedStateOf { scroll.value > 520 } }
    val look = userLook(me)
    val onLook = look?.onColor()
    val topInset = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    ProfileScreenBackground(look, topInset + 64.dp + 16.dp + 84.dp, { scroll.value.toFloat() }) {
    Scaffold(
        Modifier.nestedScroll(sb.nestedScrollConnection),
        containerColor = if (look != null) Color.Transparent else MaterialTheme.colorScheme.background,
        topBar = { TopAppBar({ androidx.compose.animation.AnimatedVisibility(collapsed) { Row(verticalAlignment = Alignment.CenterVertically) { uz.messa.app.ui.common.UserAvatar(me, 36.dp); Text(me.name(), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1) } } }, navigationIcon = { BackButton { nav.back() } }, actions = { TextButton({ nav.go(Route.EditProfile) }, ButtonDefaults.shapes()) { Text(t(R.string.edit)) } }, scrollBehavior = sb, colors = if (look != null) TopAppBarDefaults.topAppBarColors(containerColor = if (collapsed) look.colors.first() else Color.Transparent, scrolledContainerColor = if (collapsed) look.colors.first() else Color.Transparent, subtitleContentColor = onLook!!.copy(alpha = .8f), navigationIconContentColor = onLook!!, actionIconContentColor = onLook, titleContentColor = onLook) else TopAppBarDefaults.topAppBarColors(containerColor = if (collapsed) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent, scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer)) },
    ) { p ->
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(top = p.calculateTopPadding(), bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val shape = rememberMorph(MaterialShapes.Cookie9Sided, MaterialShapes.Cookie12Sided, spin)
                    val rot by animateFloatAsState(if (spin) 60f else 0f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "rot")
                    Box(contentAlignment = Alignment.BottomEnd) {
                        Box(Modifier.size(168.dp).rotate(rot).clip(shape).clickable { if (me.profilePhoto != null) scope.launch { app.td.tryOrNull(TdApi.CreatePrivateChat(me.id, false))?.let { nav.go(Route.ProfilePhotos(it.id)) } } else spin = !spin }) { AvatarImage(me.profilePhoto?.big, me.profilePhoto?.minithumbnail, me.name(), me.id, 168.dp, androidx.compose.ui.graphics.RectangleShape, Modifier.rotate(-rot)) }
                        Box(Modifier.size(52.dp).clip(MaterialShapes.Cookie6Sided.toShape()).background(MaterialTheme.colorScheme.tertiary).clickable { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Alignment.Center) { Ic(R.drawable.ic_photo_camera, t(R.string.change_photo), tint = MaterialTheme.colorScheme.onTertiary) }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(me.name(), style = MaterialTheme.typography.headlineMediumEmphasized, textAlign = TextAlign.Center, color = onLook ?: Color.Unspecified)
                        val id = status.emojiId()
                        if (id != 0L) Box(Modifier.padding(start = 8.dp).size(if (status?.type is TdApi.EmojiStatusTypeUpgradedGift) 44.dp else 34.dp).clip(MaterialTheme.shapes.medium).clickable { sheet = true }) { CustomEmoji(id, Modifier.fillMaxSize(), MaterialTheme.colorScheme.primary) }
                    }
                    Text(if (me.isPremium) "Telegram Premium" else t(R.string.online), color = onLook?.copy(alpha = .85f) ?: MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge)
                }
            }
            Spacer(Modifier.height(20.dp))
            ButtonGroup({}, Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                customItem({
                    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    Button({ sheet = true }, ButtonDefaults.shapes(), Modifier.weight(1f).height(56.dp).animateWidth(src), interactionSource = src) { Ic(R.drawable.ic_mood, null, Modifier.size(20.dp)); Text(if (status == null) t(R.string.set_status) else t(R.string.change_status), Modifier.padding(start = 8.dp), maxLines = 1) }
                }, {})
                customItem({
                    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    FilledTonalButton({ nav.go(Route.StoryArchive(me.id, true)) }, ButtonDefaults.shapes(), Modifier.weight(1f).height(56.dp).animateWidth(src), interactionSource = src, colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest, contentColor = MaterialTheme.colorScheme.primary), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) { Ic(R.drawable.ic_amp_stories, null, Modifier.size(20.dp)); Text(t(R.string.stories), Modifier.padding(start = 8.dp)) }
                }, {})
            }
            if (status != null && status.expirationDate > 0) Text(t(R.string.status_until_x, Fmt.full(status.expirationDate)), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SectionTitle(t(R.string.info), Modifier.fillMaxWidth())
            SegmentedGroup(
                buildList {
                    add(Row3("+${me.phoneNumber}", t(R.string.phone), R.drawable.ic_call) { context.copyText("+${me.phoneNumber}") })
                    me.usernames?.activeUsernames?.firstOrNull()?.let { u -> add(Row3("@$u", t(R.string.username_copy_link), R.drawable.ic_alternate_email) { context.copyText("https://t.me/$u") }) }
                    add(Row3(info?.bio?.text?.ifEmpty { null } ?: t(R.string.write_about_yourself), t(R.string.bio), R.drawable.ic_info) { nav.go(Route.EditProfile) })
                    add(Row3(t(R.string.profile_look), t(R.string.profile_look_sub), R.drawable.ic_palette) { nav.go(Route.ProfileColor) })
                    val b = info?.birthdate
                    add(Row3(b?.let { "${it.day}.${"%02d".format(it.month)}${if (it.year > 0) ".${it.year}" else ""}" } ?: t(R.string.add_birthday), t(R.string.birthday), R.drawable.ic_calendar_month) { if (info != null) birth = true })
                },
            )
            Column(Modifier.fillMaxWidth()) { uz.messa.app.ui.media.ProfileMusicSection(me.id, true) }
            Column(Modifier.fillMaxWidth()) { uz.messa.app.ui.bot.GiftsRow(TdApi.MessageSenderUser(me.id), mine = true) }
            if (stories.isNotEmpty()) {
                SectionTitle(t(R.string.stories_on_profile), Modifier.fillMaxWidth())
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(stories, { _, s -> s.id }) { i, s -> StoryTile(s, Modifier.width(112.dp)) { nav.go(Route.StoryViewer(me.id, stories.map { it.id }, i)) } }
                }
            }
        }
    }
    }
    if (sheet) EmojiStatusSheet(status) { sheet = false }
    if (birth) BirthdateDialog(info?.birthdate, { birth = false }) { d ->
        birth = false
        scope.launch { try { app.td.send(TdApi.SetBirthdate(d)); infoV++ } catch (e: TdException) { context.toast(e.message.orEmpty()) } }
    }
}

/** Tug'ilgan kun: sana tanlash, yilni ko'rsatmaslik va o'chirish. Kim ko'rishi - Maxfiylik sozlamalarida. */
@Composable
fun BirthdateDialog(current: TdApi.Birthdate?, close: () -> Unit, save: (TdApi.Birthdate?) -> Unit) {
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val now = java.util.Calendar.getInstance(utc)
    val init = current?.let { b -> java.util.Calendar.getInstance(utc).apply { clear(); set(if (b.year > 0) b.year else 2000, b.month - 1, b.day) }.timeInMillis }
    val state = androidx.compose.material3.rememberDatePickerState(init, yearRange = 1900..now.get(java.util.Calendar.YEAR), selectableDates = object : androidx.compose.material3.SelectableDates {
        override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= now.timeInMillis
    })
    var year by remember { mutableStateOf(current?.year?.let { it > 0 } ?: true) }
    androidx.compose.material3.DatePickerDialog(
        close,
        confirmButton = {
            Button({
                val c = java.util.Calendar.getInstance(utc).apply { timeInMillis = state.selectedDateMillis ?: return@Button }
                save(TdApi.Birthdate(c.get(java.util.Calendar.DAY_OF_MONTH), c.get(java.util.Calendar.MONTH) + 1, if (year) c.get(java.util.Calendar.YEAR) else 0))
            }, ButtonDefaults.shapes(), enabled = state.selectedDateMillis != null) { Text(t(R.string.save)) }
        },
        dismissButton = {
            Row {
                if (current != null) TextButton({ save(null) }, ButtonDefaults.shapes()) { Text(t(R.string.remove), color = MaterialTheme.colorScheme.error) }
                TextButton(close, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) }
            }
        },
    ) {
        androidx.compose.material3.DatePicker(state, title = { Text(t(R.string.birthday), Modifier.padding(start = 24.dp, top = 16.dp)) })
        Row(Modifier.fillMaxWidth().clickable { year = !year }.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Checkbox(year, { year = it }); Text(t(R.string.show_birth_year))
        }
    }
}

private val DURATIONS get() = listOf(0 to t(R.string.forever), 3600 to t(R.string.n_1_hour), 8 * 3600 to t(R.string.n_8_hours), 86400 to t(R.string.n_1_day), 7 * 86400 to t(R.string.n_1_week))

@Composable
fun EmojiStatusSheet(current: TdApi.EmojiStatus?, close: () -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    var dur by remember { mutableIntStateOf(0) }
    var set by remember { mutableStateOf(0L) }
    val sets by produceState<List<TdApi.StickerSetInfo>>(emptyList()) { value = app.td.tryOrNull(TdApi.GetInstalledStickerSets(TdApi.StickerTypeCustomEmoji()))?.sets?.toList().orEmpty() }
    val ids by produceState<List<Long>?>(null, set) {
        value = null
        value = if (set == 0L) {
            val recent = app.td.tryOrNull(TdApi.GetRecentEmojiStatuses())?.emojiStatuses.orEmpty().map { it.emojiId() }
            val def = app.td.tryOrNull(TdApi.GetDefaultEmojiStatuses())?.customEmojiIds?.toList().orEmpty()
            (recent + def).filter { it != 0L }.distinct()
        } else app.td.tryOrNull(TdApi.GetStickerSet(set))?.stickers?.mapNotNull { (it.fullType as? TdApi.StickerFullTypeCustomEmoji)?.customEmojiId }.orEmpty()
    }
    fun apply(id: Long?) = scope.launch {
        try {
            val exp = if (DURATIONS[dur].first == 0) 0 else (System.currentTimeMillis() / 1000).toInt() + DURATIONS[dur].first
            app.td.send(TdApi.SetEmojiStatus(id?.let { TdApi.EmojiStatus(TdApi.EmojiStatusTypeCustomEmoji(it), exp) }))
            close()
        } catch (e: TdException) { context.toast(if (e.message.orEmpty().contains("PREMIUM")) t(R.string.emoji_status_is_for_telegram_premium_onl) else e.message.orEmpty()) }
    }
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(true)) {
        Column(Modifier.fillMaxWidth()) {
            Text(t(R.string.emoji_status), Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.headlineSmallEmphasized)
            Text(if (app.store.me?.isPremium == true) t(R.string.shown_next_to_your_name_everywhere) else t(R.string.telegram_premium_is_required_to_set_a_st), Modifier.padding(horizontal = 24.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Connected(DURATIONS.map { it.second }, dur) { dur = it }
            LazyRow(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { Chip(set == 0L, { set = 0 }) { Ic(R.drawable.ic_history) } }
                items(sets, { it.id }) { s -> Chip(set == s.id, { set = s.id }) { s.covers.firstOrNull()?.let { uz.messa.app.ui.media.StickerView(it, Modifier.size(30.dp), animate = false, tint = if (s.needsRepainting) MaterialTheme.colorScheme.primary else null, px = 100) } } }
            }
            val l = ids
            LazyVerticalGrid(GridCells.Adaptive(56.dp), Modifier.fillMaxWidth().height(380.dp).padding(horizontal = 12.dp)) {
                if (current != null) item(span = { GridItemSpan(maxLineSpan) }) { OutlinedButton({ apply(null) }, ButtonDefaults.shapes(), Modifier.fillMaxWidth().padding(4.dp)) { Ic(R.drawable.ic_close, null, Modifier.size(18.dp)); Text(t(R.string.remove_status), Modifier.padding(start = 8.dp)) } }
                if (l == null) item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.fillMaxWidth().height(200.dp), Alignment.Center) { LoadingIndicator() } }
                else items(l, { it }) { id ->
                    val sel = current.emojiId() == id
                    Box(Modifier.aspectRatio(1f).padding(3.dp).clip(if (sel) MaterialShapes.Cookie9Sided.toShape() else MaterialTheme.shapes.large).background(if (sel) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent).clickable { apply(id) }.padding(8.dp)) { CustomEmoji(id, Modifier.fillMaxSize(), MaterialTheme.colorScheme.primary) }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Chip(sel: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.size(44.dp).clip(if (sel) MaterialShapes.Cookie4Sided.toShape() else MaterialTheme.shapes.large).background(if (sel) c.secondaryContainer else Color.Transparent).clickable(onClick = onClick), Alignment.Center) { content() }
}
