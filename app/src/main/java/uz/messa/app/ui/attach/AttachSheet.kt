package uz.messa.app.ui.attach

import uz.messa.app.ui.common.sideScroll
import uz.messa.app.ui.common.edgeSwipe
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import uz.messa.app.ui.common.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.chat.Attachment
import uz.messa.app.ui.chat.ChatModel
import uz.messa.app.ui.chat.Kind
import uz.messa.app.ui.chat.PollForm
import uz.messa.app.ui.chat.attach
import uz.messa.app.ui.chat.plain
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.common.UserAvatar
import uz.messa.app.ui.common.searchColors
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.media.LoopVideo
import java.io.File

private enum class Tab(val label: Int, val icon: Int) {
    Gallery(R.string.gallery, R.drawable.ic_image), Files(R.string.file, R.drawable.ic_draft), Place(R.string.location_2, R.drawable.ic_location_on),
    Poll(R.string.poll, R.drawable.ic_poll), Contact(R.string.contact, R.drawable.ic_person), Note(R.string.round_video, R.drawable.ic_videocam), Rich(R.string.rich_message_2, R.drawable.ic_auto_awesome), Gift(R.string.gift_short, R.drawable.ic_card_giftcard),
}

/** Kamera ilovasi bilan suratga olish; natija keshdagi fayl. */
@Composable
fun rememberCamera(done: (File) -> Unit): () -> Unit {
    val context = LocalContext.current
    var path by rememberSaveable { mutableStateOf("") }
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) done(File(path)) }
    fun shoot() {
        val f = File(context.cacheDir, "cam/${System.currentTimeMillis()}.jpg").apply { parentFile?.mkdirs() }
        path = f.path
        runCatching { cam.launch(FileProvider.getUriForFile(context, "uz.messa.app.files", f)) }.onFailure { context.toast(t(R.string.no_camera_found)) }
    }
    // Manifestda CAMERA e'lon qilingani uchun ruxsatsiz kamera ilovasini ochib bo'lmaydi
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) shoot() else context.toast(t(R.string.camera_permission_denied)) }
    return { if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) shoot() else ask.launch(android.Manifest.permission.CAMERA) }
}

/** Biriktirish varag'i: galereya darhol ochiladi, bo'limlar pastdagi suzuvchi panelda. */
@Composable
fun AttachSheet(model: ChatModel, close: () -> Unit) {
    val context = LocalContext.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    val sheet = rememberModalBottomSheetState()
    val media = rememberMedia()
    var tab by rememberSaveable { mutableStateOf(Tab.Gallery) }
    var picked by remember { mutableStateOf(listOf<MediaItem>()) }
    var caption by rememberSaveable { mutableStateOf("") }
    var asFile by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val giftTo = model.chat?.takeIf { uz.messa.app.ui.bot.giftable(model.store, it) }?.let { uz.messa.app.td.Store.userId(it) }
    var preview by remember { mutableStateOf<MediaItem?>(null) }
    fun hide(then: () -> Unit = {}) { scope.launch { sheet.hide() }.invokeOnCompletion { close(); then() } }
    /** Tizim tanlovi va kamera natijasi maydonga qo'shiladi: izohni o'sha yerda yozish mumkin. */
    fun add(uris: List<Uri>, file: Boolean) {
        scope.launch {
            busy = true
            val l = uris.mapNotNull { attach(context, it, file) }
            if (l.size < uris.size) context.toast(t(R.string.some_files_couldn_t_be_read))
            model.attachments += l; hide()
        }
    }
    fun send() {
        if (busy) return
        scope.launch {
            busy = true
            val l = picked.mapNotNull { attach(context, it.uri, asFile) }
            busy = false
            if (l.size < picked.size) context.toast(t(R.string.some_files_couldn_t_be_read))
            if (l.isEmpty()) return@launch
            model.attachments += l; model.send(plain(caption.trim())); hide()
        }
    }
    fun toggle(m: MediaItem) { picked = if (m in picked) picked - m else if (picked.size >= 100) picked else picked + m }
    val system = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { if (it.isNotEmpty()) add(it, false) }
    val raw = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { if (it.isNotEmpty()) add(it, true) }
    val docs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { if (it.isNotEmpty()) add(it, true) }
    val visual = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
    val camera = rememberCamera { model.attachments += Attachment(it, Kind.Photo, "rasm.jpg"); hide() }
    val half = LocalWindowInfo.current.containerSize.height / 2
    ModalBottomSheet(close, sheetState = sheet, contentWindowInsets = { WindowInsets(0) }) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Header(tab, media, picked.size, asFile, { asFile = !asFile }, { picked = emptyList() }) { system.launch(visual) }
                AnimatedContent(tab, Modifier.weight(1f), label = "attach") { now ->
                    val bottom = 140.dp
                    when (now) {
                        Tab.Gallery -> MediaGrid(media, picked, bottom, camera = camera, system = { system.launch(visual) }, open = { preview = it }, toggle = ::toggle)
                        Tab.Files -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            SegmentedGroup(listOf(
                                Row3(t(R.string.choose_file), t(R.string.choose_file_text), R.drawable.ic_folder) { docs.launch(arrayOf("*/*")) },
                                Row3(t(R.string.media_uncompressed), t(R.string.media_uncompressed_text), R.drawable.ic_image) { raw.launch(visual) },
                            ))
                        }
                        Tab.Place -> LocationPane(model, bottom) { hide() }
                        Tab.Poll -> PollForm(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = bottom)) { q, o, a, mu -> model.sendPoll(q, o, a, mu); hide() }
                        Tab.Contact -> Contacts(bottom) { model.sendContact(it); hide() }
                        else -> Box(Modifier.fillMaxSize())
                    }
                }
            }
            // Varaq yarim ochiq bo'lsa ham panel ekran pastida ko'rinib turadi
            Box(
                Modifier.align(Alignment.BottomCenter).offset { IntOffset(0, -(runCatching { sheet.requireOffset() }.getOrDefault(0f)).toInt().coerceIn(0, half)) }
                    .navigationBarsPadding().imePadding().padding(12.dp), Alignment.BottomCenter,
            ) {
                AnimatedContent(tab == Tab.Gallery && picked.isNotEmpty(), label = "bar") { sending ->
                    if (sending) SendBar(caption, picked.size, busy, { caption = it }, { scope.launch { sheet.expand() } }, ::send)
                    else Surface(shape = CircleShape, color = c.primaryContainer, shadowElevation = 6.dp) {
                        Row(Modifier.sideScroll().padding(6.dp), Arrangement.spacedBy(2.dp)) {
                            Tab.entries.filter { it != Tab.Gift || giftTo != null }.forEach { x ->
                                val sel = x == tab
                                val view = remember { BringIntoViewRequester() }
                                LaunchedEffect(sel) { if (sel) view.bringIntoView() }
                                Column(
                                    Modifier.bringIntoViewRequester(view).clip(CircleShape).background(if (sel) c.primary else Color.Transparent).clickable {
                                        when (x) {
                                            Tab.Note -> hide { nav.go(Route.VideoNote(model.chatId, model.topicId)) }
                                            Tab.Rich -> hide { nav.go(Route.RichEditor(model.chatId, model.topicId)) }
                                            Tab.Gift -> hide { giftTo?.let { model.botEvents.tryEmit(uz.messa.app.ui.bot.BotEvent.Gift(it)) } }
                                            else -> { tab = x; if (x != Tab.Gallery && x != Tab.Files) scope.launch { sheet.expand() } }
                                        }
                                    }.widthIn(min = 68.dp).padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Ic(x.icon, null, Modifier.size(24.dp), if (sel) c.onPrimary else c.onPrimaryContainer)
                                    Text(t(x.label), Modifier.padding(top = 2.dp), style = MaterialTheme.typography.labelMedium, color = if (sel) c.onPrimary else c.onPrimaryContainer, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
            if (busy) LoadingIndicator(Modifier.align(Alignment.TopCenter).padding(top = 80.dp))
        }
    }
    preview?.let { m -> MediaPreview(media.shown.orEmpty(), m, picked, ::toggle) { preview = null } }
}

@Composable
private fun Header(tab: Tab, media: MediaState, count: Int, asFile: Boolean, setFile: () -> Unit, clear: () -> Unit, system: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 12.dp, end = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (tab == Tab.Gallery) {
            Box(Modifier.weight(1f)) {
                TextButton({ menu = true }, ButtonDefaults.shapes(), enabled = media.albums.size > 1, colors = ButtonDefaults.textButtonColors(contentColor = c.onSurface, disabledContentColor = c.onSurface)) {
                    Text(media.album ?: t(R.string.recents), Modifier.weight(1f, false), style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (media.albums.size > 1) Ic(R.drawable.ic_expand_more, null)
                }
                DropdownMenuPopup(menu, { menu = false }) {
                    DropdownMenuGroup(MenuDefaults.groupShapes()) {
                        DropdownMenuItem({ Text(t(R.string.recents)) }, { media.album = null; menu = false }, trailingIcon = { Text("${media.all.orEmpty().size}") })
                        media.albums.take(12).forEach { (n, k) -> DropdownMenuItem({ Text(n, maxLines = 1, overflow = TextOverflow.Ellipsis) }, { media.album = n; menu = false }, trailingIcon = { Text("$k") }) }
                    }
                }
            }
            if (count > 0) {
                ToggleButton(asFile, { setFile() }) { Text(t(R.string.as_file)) }
                IcButton(R.drawable.ic_close, t(R.string.cancel), onClick = clear)
            } else IcButton(R.drawable.ic_library_photo, t(R.string.system_gallery), onClick = system)
        } else Text(t(tab.label), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.titleLargeEmphasized)
    }
}

@Composable
private fun SendBar(caption: String, count: Int, busy: Boolean, set: (String) -> Unit, focused: () -> Unit, send: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Surface(Modifier.weight(1f), shape = RoundedCornerShape(30.dp), color = c.surfaceContainerHighest, shadowElevation = 6.dp) {
            BasicTextField(
                caption, set, Modifier.fillMaxWidth().heightIn(min = 60.dp).onFocusChanged { if (it.isFocused) focused() }.padding(horizontal = 22.dp, vertical = 18.dp),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface), maxLines = 5, cursorBrush = SolidColor(c.primary),
                decorationBox = { f -> Box { if (caption.isEmpty()) Text(t(R.string.add_a_caption), color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge); f() } },
            )
        }
        Box(Modifier.padding(start = 8.dp)) {
            FilledIconButton(send, IconButtonDefaults.shapes(), Modifier.size(60.dp), enabled = !busy) { Ic(R.drawable.ic_send_fill, t(R.string.send), Modifier.size(26.dp)) }
            Badge(Modifier.align(Alignment.TopEnd), containerColor = c.tertiary, contentColor = c.onTertiary) { Text("$count") }
        }
    }
}

@Composable
private fun Contacts(bottom: Dp, pick: (TdApi.User) -> Unit) {
    val store = LocalContext.current.messa.store
    var q by remember { mutableStateOf("") }
    val all = remember { store.users.values.filter { it.isContact && it.phoneNumber.isNotEmpty() }.sortedBy { "${it.firstName} ${it.lastName}".lowercase() } }
    val l = all.filter { q.isBlank() || "${it.firstName} ${it.lastName}".contains(q.trim(), true) || it.phoneNumber.contains(q.trim().removePrefix("+")) }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp), placeholder = { Text(t(R.string.search)) }, leadingIcon = { Ic(R.drawable.ic_search) }, singleLine = true, shape = CircleShape, colors = searchColors())
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottom), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            itemsIndexed(l, { _, u -> u.id }) { i, u ->
                SegmentedListItem(
                    { pick(u) }, ListItemDefaults.segmentedShapes(i, l.size), leadingContent = { UserAvatar(u, 44.dp) }, supportingContent = { Text("+${u.phoneNumber.removePrefix("+")}") },
                    colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                ) { Text("${u.firstName} ${u.lastName}".trim(), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

/** To'liq ekranda ko'rish: yonga suriladi, belgini bosib tanlanadi. */
@Composable
private fun MediaPreview(list: List<MediaItem>, start: MediaItem, picked: List<MediaItem>, toggle: (MediaItem) -> Unit, close: () -> Unit) {
    val pager = rememberPagerState(list.indexOf(start).coerceAtLeast(0)) { list.size }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize().edgeSwipe(pager), key = { list[it].uri.toString() }) { i ->
                val m = list[i]
                if (m.video && i == pager.settledPage) LoopVideo(m.uri.toString(), Modifier.fillMaxSize(), ContentScale.Fit)
                else AsyncImage(m.uri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
            val m = list.getOrNull(pager.currentPage) ?: return@Box
            Row(Modifier.fillMaxWidth().padding(top = 40.dp, start = 8.dp, end = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                IcButton(R.drawable.ic_arrow_back, t(R.string.back), tint = Color.White, onClick = close)
                Box(Modifier.size(56.dp).clip(CircleShape).clickable { toggle(m) }, Alignment.Center) { PickMark(picked.indexOf(m)) }
            }
            Button({ if (m !in picked) toggle(m); close() }, ButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight), Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp).fillMaxWidth().height(ButtonDefaults.MediumContainerHeight)) { Text(t(R.string.done)) }
        }
    }
}
