package uz.messa.app.ui.profile

import uz.messa.app.i18n.t
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.UserAvatar
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.TdException
import uz.messa.app.td.name
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.common.BackButton
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.Row3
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

private enum class MyTab { STORIES, ARCHIVE, GIFTS }

/** O'z profilim. Tartib Telegram iOS'dagidek: rasm va ism, tez amallar, ma'lumot, musiqa, so'ng yopishqoq tablar. */
@Composable
fun MyProfileScreen() {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    storeRevision()
    val me = app.store.me ?: return
    var sheet by remember { mutableStateOf(false) }
    var qr by remember { mutableStateOf(false) }
    var birth by remember { mutableStateOf(false) }
    var infoV by remember { mutableIntStateOf(0) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val cur = MyTab.entries[tab]
    val info by produceState<TdApi.UserFullInfo?>(null, me.id, infoV) { value = app.td.tryOrNull(TdApi.GetUserFullInfo(me.id)) }
    val storyRev by app.store.storyRevision.collectAsState()
    val posted by produceState<List<TdApi.Story>?>(null, me.id, storyRev) { value = app.td.tryOrNull(TdApi.GetChatPostedToChatPageStories(me.id, 0, 60))?.stories?.toList().orEmpty() }
    val archived by produceState<List<TdApi.Story>?>(null, me.id, storyRev, cur == MyTab.ARCHIVE) { if (cur == MyTab.ARCHIVE) value = app.td.tryOrNull(TdApi.GetChatArchivedStories(me.id, 0, 60))?.stories?.toList().orEmpty() }
    val status = me.emojiStatus
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u: Uri? ->
        if (u != null) scope.launch { copyToCache(context, u)?.let { f -> try { app.td.send(TdApi.SetProfilePhoto(TdApi.InputChatPhotoStatic(TdApi.InputFileLocal(f.path)), false)); context.toast(t(R.string.photo_updated)) } catch (e: TdException) { context.toast(e.message.orEmpty()) } } }
    }
    val pickStory = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u: Uri? ->
        if (u != null) scope.launch { val video = context.contentResolver.getType(u)?.startsWith("video") == true; copyToCache(context, u)?.let { nav.go(Route.StoryPost(it.path, video)) } }
    }
    val addStory = { pickStory.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
    val sb = TopAppBarDefaults.pinnedScrollBehavior()
    val list = rememberLazyListState()
    val limit = with(LocalDensity.current) { 170.dp.roundToPx() }
    val collapsed by remember(limit) { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > limit } }
    val c = MaterialTheme.colorScheme
    val look = userLook(me)
    val onLook = look?.onColor()
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    ProfileScreenBackground(look, topInset + 64.dp + 8.dp + 72.dp, { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else 5000f }) {
        Scaffold(
            Modifier.nestedScroll(sb.nestedScrollConnection),
            containerColor = if (look != null) Color.Transparent else c.background,
            topBar = {
                val bar = if (!collapsed) Color.Transparent else look?.colors?.first() ?: c.surfaceContainer
                val on = onLook ?: c.onSurface
                TopAppBar(
                    {
                        AnimatedVisibility(collapsed, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
                            Row(verticalAlignment = Alignment.CenterVertically) { UserAvatar(me, 36.dp); Text(me.name(), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    },
                    navigationIcon = { BackButton { nav.back() } },
                    actions = {
                        IcButton(R.drawable.ic_qr_code_2, t(R.string.qr_code)) { qr = true }
                        IcButton(R.drawable.ic_edit, t(R.string.edit)) { nav.go(Route.EditProfile) }
                    },
                    scrollBehavior = sb,
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = bar, scrolledContainerColor = bar, navigationIconContentColor = on, actionIconContentColor = on, titleContentColor = on),
                )
            },
        ) { pad ->
            LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 48.dp)) {
                item("head") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val press = remember { MutableInteractionSource() }
                        val pressed by press.collectIsPressedAsState()
                        UserAvatar(
                            me, 144.dp, shape = rememberMorph(MaterialShapes.Cookie9Sided, MaterialShapes.Cookie12Sided, pressed),
                            modifier = Modifier.clickable(press, null) {
                                if (me.profilePhoto == null) pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                else scope.launch { app.td.tryOrNull(TdApi.CreatePrivateChat(me.id, false))?.let { nav.go(Route.ProfilePhotos(it.id)) } }
                            },
                        )
                        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(me.name(), Modifier.weight(1f, false), style = MaterialTheme.typography.headlineMediumEmphasized, textAlign = TextAlign.Center, color = onLook ?: Color.Unspecified, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val id = status.emojiId()
                            if (id != 0L) Box(Modifier.padding(start = 8.dp).size(if (status?.type is TdApi.EmojiStatusTypeUpgradedGift) 40.dp else 32.dp).clip(MaterialTheme.shapes.medium).clickable { sheet = true }) { CustomEmoji(id, Modifier.fillMaxSize(), onLook ?: c.primary) }
                        }
                        Text(t(R.string.online), color = onLook?.copy(alpha = .85f) ?: c.primary, style = MaterialTheme.typography.bodyLarge)
                        if (status != null && status.expirationDate > 0) Text(t(R.string.status_until_x, Fmt.full(status.expirationDate)), Modifier.padding(top = 2.dp), style = MaterialTheme.typography.labelMedium, color = onLook?.copy(alpha = .7f) ?: c.onSurfaceVariant)
                    }
                }
                item("actions") {
                    ProfileActions(
                        onLook, Modifier.padding(horizontal = 16.dp),
                        Triple(t(R.string.status_short), R.drawable.ic_mood) { sheet = true }, Triple(t(R.string.color), R.drawable.ic_palette) { nav.go(Route.ProfileColor) },
                        Triple(t(R.string.photo_short), R.drawable.ic_photo_camera) { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        Triple(t(R.string.story_2), R.drawable.ic_amp_stories, addStory),
                    )
                }
                item("info") {
                    val rows = buildList {
                        val phone = uz.messa.app.ui.settings.prettyPhone(me.phoneNumber)
                        if (phone.isNotEmpty()) add(Row3(phone, t(R.string.phone), R.drawable.ic_call) { context.copyText("+${me.phoneNumber}") })
                        me.usernames?.activeUsernames?.firstOrNull()?.let { u -> add(Row3("@$u", t(R.string.username), R.drawable.ic_alternate_email) { context.copyText("https://t.me/$u") }) }
                        info?.birthdate?.let { b -> add(Row3("%02d.%02d".format(b.day, b.month) + if (b.year > 0) ".${b.year}" else "", t(R.string.birthday), R.drawable.ic_calendar_month) { birth = true }) }
                        // Bo'sh maydonlar qator egallamaydi; faqat bio uchun bitta taklif, qolgani "Tahrirlash"da
                        info?.let { i ->
                            val bio = i.bio?.text.orEmpty()
                            if (bio.isEmpty()) add(Row3(t(R.string.write_about_yourself), icon = R.drawable.ic_edit) { nav.go(Route.EditProfile) }) else add(Row3(bio, t(R.string.bio), R.drawable.ic_info, onLong = { context.copyText(bio) }) { nav.go(Route.EditProfile) })
                        }
                    }
                    Box(Modifier.padding(top = 16.dp)) { SegmentedGroup(rows) }
                }
                item("music") { Column(Modifier.fillMaxWidth()) { uz.messa.app.ui.media.ProfileMusicSection(me.id, true) } }
                stickyHeader("tabs") {
                    ProfileTabsBar(list, collapsed, look, pad.calculateTopPadding()) { Connected(listOf(t(R.string.stories), t(R.string.archive), t(R.string.gifts)), tab) { tab = it } }
                }
                if (cur == MyTab.GIFTS) item("gifts") { uz.messa.app.ui.bot.GiftsRow(TdApi.MessageSenderUser(me.id), mine = true, grid = true) }
                else {
                    val l = if (cur == MyTab.STORIES) posted else archived
                    if (l == null) item("load") { Box(Modifier.fillMaxWidth().height(160.dp), Alignment.Center) { LoadingIndicator() } }
                    else if (l.isEmpty()) item("empty") {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
                            Text(t(if (cur == MyTab.STORIES) R.string.my_stories_empty else R.string.my_archive_empty), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge, color = onLook?.copy(alpha = .85f) ?: c.onSurfaceVariant)
                            Button(addStory, ButtonDefaults.shapes(), Modifier.height(48.dp)) { Ic(R.drawable.ic_add, null, Modifier.size(20.dp)); Text(t(R.string.add_story), Modifier.padding(start = 8.dp)) }
                        }
                    } else {
                        items(l.chunked(3), { "s_${cur}_${it.first().id}" }) { row ->
                            Row(Modifier.padding(horizontal = 16.dp, vertical = 3.dp), Arrangement.spacedBy(6.dp)) {
                                row.forEach { s -> StoryTile(s, Modifier.weight(1f)) { nav.go(Route.StoryViewer(me.id, l.map { it.id }, l.indexOf(s))) } }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        if (l.size >= 60) item("all") { TextButton({ nav.go(Route.StoryArchive(me.id, cur == MyTab.ARCHIVE)) }, ButtonDefaults.shapes(), Modifier.fillMaxWidth().padding(16.dp)) { Text(t(R.string.all)) } }
                    }
                }
            }
        }
    }
    if (sheet) EmojiStatusSheet(status) { sheet = false }
    if (qr) uz.messa.app.ui.settings.MyQrSheet { qr = false }
    if (birth) BirthdateDialog(info?.birthdate, { birth = false }) { d ->
        birth = false
        scope.launch { try { app.td.send(TdApi.SetBirthdate(d)); infoV++ } catch (e: TdException) { context.toast(e.message.orEmpty()) } }
    }
}

/** Profil ostidagi tez amallar: ikonka ustida, nomi ostida. [on] - rangli fon ustidagi matn rangi (null - oddiy fon). */
@Composable
fun ProfileActions(on: Color?, modifier: Modifier, vararg items: Triple<String, Int, () -> Unit>) =
    ButtonGroup({}, modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { (label, icon, f) ->
            customItem({
                val src = remember { MutableInteractionSource() }
                FilledTonalIconButton(
                    f, IconButtonDefaults.shapes(), Modifier.weight(1f).height(60.dp).animateWidth(src), interactionSource = src,
                    colors = if (on != null) IconButtonDefaults.filledTonalIconButtonColors(containerColor = on.copy(alpha = .14f), contentColor = on) else IconButtonDefaults.filledTonalIconButtonColors(),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Ic(icon, null, Modifier.size(22.dp))
                        Text(label, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.labelMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }, {})
        }
    }

/** Yopishqoq tablar ("tabs" kalitli stickyHeader ichida): ro'yxat shaffof panel ostidan boshlangani uchun yopishganda panel tagiga suriladi. */
@Composable
fun ProfileTabsBar(list: LazyListState, collapsed: Boolean, look: ProfileLook?, top: Dp, content: @Composable () -> Unit) {
    val bar = look?.colors?.first() ?: MaterialTheme.colorScheme.surfaceContainer
    val topPx = with(LocalDensity.current) { top.roundToPx() }
    val stuck by remember(topPx) { derivedStateOf { list.layoutInfo.let { i -> i.visibleItemsInfo.firstOrNull { it.key == "tabs" }?.let { it.offset - i.viewportStartOffset < topPx } == true } } }
    val bg by animateColorAsState(if (collapsed && stuck) bar else bar.copy(alpha = 0f), label = "tabs")
    // zIndex: panel ostiga yetgan, lekin ro'yxat hali "yopishgan" demagan oraliqda keyingi qatorlar tablarni yopib qo'ymasin
    Box(Modifier.zIndex(1f).offset {
        val info = list.layoutInfo
        val it = info.visibleItemsInfo.firstOrNull { i -> i.key == "tabs" }
        IntOffset(0, if (it == null) 0 else (topPx - (it.offset - info.viewportStartOffset)).coerceIn(0, topPx))
    }.fillMaxWidth().background(bg).padding(vertical = 8.dp)) { content() }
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
