package uz.messa.app.ui.common

import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.layout.layout
import uz.messa.app.i18n.t
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import com.materialkolor.hct.Hct
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import coil3.compose.AsyncImage
import org.drinkless.tdlib.TdApi
import uz.messa.app.MessaApp
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.Store
import uz.messa.app.ui.theme.accentPair
import java.io.File

@Composable
fun Ic(@DrawableRes id: Int, desc: String? = null, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) =
    Icon(painterResource(id), desc, modifier, tint)

/** Bosilganda shakli morf bo'ladigan ikonka tugmasi. */
@Composable
fun IcButton(@DrawableRes id: Int, desc: String, modifier: Modifier = Modifier, enabled: Boolean = true, tint: Color = LocalContentColor.current, onClick: () -> Unit) =
    IconButton(onClick = onClick, shapes = IconButtonDefaults.shapes(), modifier = modifier, enabled = enabled) { Ic(id, desc, tint = tint) }

@Composable
fun BackButton(onClick: () -> Unit) = IcButton(R.drawable.ic_arrow_back, t(R.string.back), onClick = onClick)

/** Ikki Material shakl orasidagi morf. */
class MorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress)
        path.transform(Matrix().apply { scale(size.width, size.height) })
        return Outline.Generic(path)
    }
}

@Composable
fun rememberMorph(a: RoundedPolygon, b: RoundedPolygon, active: Boolean): Shape {
    val morph = remember(a, b) { Morph(a.normalized(), b.normalized()) }
    val p by animateFloatAsState(if (active) 1f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "morph")
    return remember(morph, p) { MorphShape(morph, p.coerceIn(0f, 1f)) }
}

/** TDLib faylini kuzatadi va kerak bo'lsa yuklaydi. */
@Composable
fun rememberTdFile(file: TdApi.File?, download: Boolean = true, priority: Int = 16): TdApi.File? {
    if (file == null) return null
    val app = LocalContext.current.messa
    val flow = remember(file.id) { app.store.file(file) }
    val f by flow.collectAsState()
    LaunchedEffect(file.id, download) {
        if (download && !f.local.isDownloadingCompleted && !f.local.isDownloadingActive && f.local.canBeDownloaded)
            app.td.post(TdApi.DownloadFile(file.id, priority, 0, 0, false))
    }
    return f
}

val TdApi.File.path: String? get() = local.path.takeIf { local.isDownloadingCompleted && it.isNotEmpty() }
val TdApi.File.total: Long get() = if (size > 0) size else expectedSize
val TdApi.File.progress: Float
    get() = when {
        total <= 0 -> 0f
        remote.isUploadingActive -> remote.uploadedSize.toFloat() / total
        else -> local.downloadedSize.toFloat() / total
    }.coerceIn(0f, 1f)

@Composable
fun TdImage(
    file: TdApi.File?, mini: TdApi.Minithumbnail?, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Crop,
    desc: String? = null, download: Boolean = true, priority: Int = 16, filter: androidx.compose.ui.graphics.ColorFilter? = null,
) {
    val f = rememberTdFile(file, download, priority)
    val path = f?.path
    Box(modifier) {
        if (mini != null) {
            val bmp = remember(mini) { BitmapFactory.decodeByteArray(mini.data, 0, mini.data.size)?.asImageBitmap() }
            if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = scale)
        }
        if (path != null) AsyncImage(File(path), desc, Modifier.fillMaxSize(), contentScale = scale, colorFilter = filter)
    }
}

/** Profil sahifalari va tepadagi hikoyalar qatorida hammaning rasmi shu bitta gul shaklida. */
val Flower: RoundedPolygon get() = MaterialShapes.Cookie9Sided

private fun isBot(u: TdApi.User?) = u?.type is TdApi.UserTypeBot

/** Ro'yxatlarda shakl turini bildiradi: odamlar doira; botlar, guruhlar va kanallar Material shakllarida. */
@Composable
fun avatarShape(chat: TdApi.Chat?): Shape = when (val t = chat?.type) {
    is TdApi.ChatTypeBasicGroup -> MaterialShapes.Cookie9Sided.toShape()
    is TdApi.ChatTypeSupergroup -> if (t.isChannel) MaterialShapes.Cookie12Sided.toShape()
    else if (MessaApp.instance.store.supergroups[t.supergroupId]?.isForum == true) MaterialShapes.Cookie4Sided.toShape() else MaterialShapes.Cookie9Sided.toShape()
    is TdApi.ChatTypePrivate -> if (isBot(MessaApp.instance.store.users[t.userId])) MaterialShapes.Cookie6Sided.toShape() else CircleShape
    else -> CircleShape
}

@Composable
fun AvatarImage(photo: TdApi.File?, mini: TdApi.Minithumbnail?, title: String, id: Long, size: Dp, shape: Shape = CircleShape, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null) {
    val (bg, fg) = accentPair(id)
    Box(modifier.size(size).clip(shape).background(bg), Alignment.Center) {
        when {
            icon != null -> Ic(icon, null, Modifier.size(size * .5f), fg)
            photo != null -> TdImage(photo, mini, Modifier.fillMaxSize(), priority = 8)
            else -> Text(initials(title), color = fg, style = MaterialTheme.typography.titleMediumEmphasized, fontSize = (size.value * .36f).sp, lineHeight = (size.value * .4f).sp)
        }
    }
}

fun initials(title: String): String = title.trim().split(' ').filter { it.isNotEmpty() }.take(2)
    .joinToString("") { String(Character.toChars(it.codePointAt(0))) }.uppercase()

@Composable
fun ChatAvatar(chat: TdApi.Chat?, size: Dp, modifier: Modifier = Modifier, selected: Boolean = false, online: Boolean = false, shape: Shape? = null) {
    val store = MessaApp.instance.store
    val self = chat != null && store.isSelf(chat)
    Box(modifier.size(size)) {
        val form = if (selected) MaterialShapes.Cookie4Sided.toShape() else shape ?: avatarShape(chat)
        AvatarImage(
            if (self) null else chat?.photo?.small, if (self) null else chat?.photo?.minithumbnail, chat?.title.orEmpty(), chat?.id ?: 0, size, form,
            icon = if (selected) R.drawable.ic_check else if (self) R.drawable.ic_bookmark_fill else null,
        )
        if (online && !selected) OnlineDot(size, Modifier.align(Alignment.BottomEnd))
    }
}

/** "Onlayn" nuqtasi; [size] - avatar o'lchami. */
@Composable
fun OnlineDot(size: Dp, modifier: Modifier = Modifier) =
    Box(modifier.size(size * .28f).background(MaterialTheme.colorScheme.surface, CircleShape).padding(2.5.dp).background(MaterialTheme.colorScheme.primary, CircleShape))

/** Katta sarlavhali sahifalar nomi: hamma joyda bir xil qalinlikda. */
@Composable
fun BigTitle(text: String) = Text(text, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)

/** Pastki panel bo'limlari sarlavhasi: Chatlar bilan bir xil balandlik va shrift, tepada bo'sh joy qoldirmaydi. */
@Composable
fun TabTopBar(title: String, sb: androidx.compose.material3.TopAppBarScrollBehavior?, subtitle: String? = null, actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {}) =
    androidx.compose.material3.TopAppBar(
        {
            Column {
                Text(title, style = MaterialTheme.typography.headlineSmallEmphasized, color = MaterialTheme.colorScheme.primary)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        actions = actions, scrollBehavior = sb,
    )

/** Sahifa boshidagi yoki guruh ostidagi izoh: kartalar chetiga tekislanadi. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)

/** To'ldirilgan qidiruv maydoni ranglari (hoshiyasiz). */
@Composable
fun searchColors() = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
)

@Composable
fun UserAvatar(user: TdApi.User?, size: Dp, modifier: Modifier = Modifier, shape: Shape = if (isBot(user)) MaterialShapes.Cookie6Sided.toShape() else CircleShape) =
    AvatarImage(user?.profilePhoto?.small, user?.profilePhoto?.minithumbnail, listOfNotNull(user?.firstName, user?.lastName).joinToString(" "), user?.id ?: 0, size, shape, modifier)

@Composable
fun SenderAvatar(sender: TdApi.MessageSender?, size: Dp, modifier: Modifier = Modifier) {
    val store = MessaApp.instance.store
    when (sender) {
        is TdApi.MessageSenderUser -> UserAvatar(store.users[sender.userId], size, modifier)
        is TdApi.MessageSenderChat -> ChatAvatar(store.chats[sender.chatId], size, modifier)
        else -> Spacer(modifier.size(size))
    }
}

/** Hikoya halqasi: ko'rilmaganlarida qalin gradient o'rniga mavzu rangi, shakli avatar bilan bir xil. */
@Composable
fun StoryRing(unread: Boolean, shape: Shape = CircleShape, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        // Modifier.border gulsimon shaklda chetida iz qoldiradi, shuning uchun kontur o'zimiz chiziladi
        modifier.drawWithCache {
            val w = (if (unread) 3.dp else 1.5.dp).toPx()
            val line = shape.createOutline(Size(size.width - w, size.height - w), layoutDirection, this)
            val color = if (unread) c.primary else c.outlineVariant
            onDrawBehind { translate(w / 2, w / 2) { drawOutline(line, color, style = Stroke(w)) } }
        }.padding(5.5.dp),
        Alignment.Center, content = content,
    )
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) = Box(modifier.fillMaxSize(), Alignment.Center) { ContainedLoadingIndicator() }

@Composable
fun EmptyState(@DrawableRes icon: Int, title: String, text: String? = null, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Box(Modifier.size(128.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) {
            Ic(icon, null, Modifier.size(56.dp), MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.height(24.dp))
        Text(title, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
        if (text != null) {
            Spacer(Modifier.height(8.dp))
            Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        if (action != null) { Spacer(Modifier.height(24.dp)); action() }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp), color = LocalSectionColor.current.takeOrElse { MaterialTheme.colorScheme.primary }, style = MaterialTheme.typography.titleSmallEmphasized)

/** Bo'lim nomlari rangi (rangli profil fonida o'zgaradi). */
val LocalSectionColor = androidx.compose.runtime.compositionLocalOf { Color.Unspecified }

/** Qator ikonkasi fonining rangi: bo'limlarni ajratish uchun. */
enum class Tone { Primary, Secondary, Tertiary }

/** Sozlamalar ikonkalarining o'z ranglari; mavzu rangiga ozgina yaqinlashtiriladi, shuning uchun har palitrada yarashadi. */
enum class Hue(val deg: Double) { Red(25.0), Orange(55.0), Yellow(85.0), Green(145.0), Cyan(215.0), Blue(262.0), Purple(305.0), Pink(350.0), Grey(-1.0) }

@Composable
fun hueColors(h: Hue): Pair<Color, Color> {
    val c = MaterialTheme.colorScheme
    val dark = c.surface.luminance() < .5f
    return remember(h, c.primary, dark) {
        val src = Hct.fromInt(c.primary.toArgb()).hue
        val d = ((src - h.deg + 540) % 360) - 180
        val hue = if (h == Hue.Grey) src else (h.deg + d.coerceIn(-12.0, 12.0) * .8 + 360) % 360
        val chroma = if (h == Hue.Grey) 18.0 else 44.0
        fun tone(t: Double) = Color(Hct.from(hue, chroma, t).toInt())
        if (dark) tone(36.0) to tone(92.0) else tone(80.0) to tone(22.0)
    }
}

/**
 * Pastdan chiqadigan varaq. Material varag'i status bar joyini surilishga qarab qisqartiradi: baland varaqning bo'yi
 * barmoq ostida o'zgarib, u qaltiraydi. Bu yerda joy oldindan ajratiladi va surilganda o'zgarmaydi.
 */
@Composable
fun ModalBottomSheet(
    onDismissRequest: () -> Unit, modifier: Modifier = Modifier,
    sheetState: androidx.compose.material3.SheetState = androidx.compose.material3.rememberModalBottomSheetState(),
    sheetGesturesEnabled: Boolean = true, dragHandle: @Composable (() -> Unit)? = { androidx.compose.material3.BottomSheetDefaults.DragHandle() },
    contentWindowInsets: @Composable () -> androidx.compose.foundation.layout.WindowInsets = { androidx.compose.material3.BottomSheetDefaults.modalWindowInsets.only(androidx.compose.foundation.layout.WindowInsetsSides.Bottom) },
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val top = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest, Modifier.padding(top = top).then(modifier), sheetState,
        sheetGesturesEnabled = sheetGesturesEnabled, dragHandle = dragHandle, contentWindowInsets = contentWindowInsets,
    ) { FixHonorBackInDialog(); content() }
}

/**
 * O'ng chetdan chapga surish tizimda "orqaga" degani: gorizontal qator yoki sahifani surganda ekran yopilib ketardi.
 * Shu elementning o'ng cheti tizimdan olinadi. Android bir chetda jami 200dp gacha ruxsat beradi, [band] shundan ulush.
 * [left] - chap chetdan olinadigan balandlik (qatorlari ikkala chetdan suriladigan ro'yxat uchun).
 */
@Composable
fun Modifier.edgeSwipe(state: androidx.compose.foundation.gestures.ScrollableState, band: androidx.compose.ui.unit.Dp = 200.dp, left: androidx.compose.ui.unit.Dp = 0.dp): Modifier {
    val can by remember(state) { androidx.compose.runtime.derivedStateOf { state.canScrollForward || state.canScrollBackward } }
    if (!can && left == 0.dp) return this
    val density = androidx.compose.ui.platform.LocalDensity.current
    val edge = with(density) { 40.dp.toPx() }; val b = with(density) { band.toPx() }
    fun strip(c: androidx.compose.ui.layout.LayoutCoordinates, b: Float, right: Boolean): androidx.compose.ui.geometry.Rect {
        val w = c.size.width.toFloat(); val h = c.size.height.toFloat()
        val top = if (h <= b) 0f else (h * .62f - b / 2).coerceIn(0f, h - b)
        return androidx.compose.ui.geometry.Rect(if (right) (w - edge).coerceAtLeast(0f) else 0f, top, if (right) w else minOf(w, edge), minOf(h, top + b))
    }
    val l = with(density) { left.toPx() }
    val m = systemGestureExclusion { strip(it, b, true) }
    return if (l > 0f) m.systemGestureExclusion { strip(it, l, false) } else m
}

/** Gorizontal aylanadigan qator, o'ng chetidan ham suriladi ([edgeSwipe]). */
@Composable
fun Modifier.sideScroll(state: androidx.compose.foundation.ScrollState = androidx.compose.foundation.rememberScrollState()): Modifier = edgeSwipe(state).horizontalScroll(state)

/** Material LazyRow, o'ng chetidan ham suriladi ([edgeSwipe]). */
@Composable
fun LazyRow(
    modifier: Modifier = Modifier, state: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
    contentPadding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(0.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start, verticalAlignment: Alignment.Vertical = Alignment.Top,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) = androidx.compose.foundation.lazy.LazyRow(modifier.edgeSwipe(state), state, contentPadding, horizontalArrangement = horizontalArrangement, verticalAlignment = verticalAlignment, content = content)

/** Bitta variantni tanlash varag'i: bosilishi bilan tanlanadi va yopiladi. */
@Composable
fun ChoiceSheet(title: String, options: List<String>, selected: Int, close: () -> Unit, note: String? = null, pick: (Int) -> Unit) {
    val state = androidx.compose.material3.rememberModalBottomSheetState(true)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    ModalBottomSheet(close, sheetState = state) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp), Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            Text(title, Modifier.padding(start = 8.dp, end = 8.dp, bottom = if (note == null) 14.dp else 4.dp), style = MaterialTheme.typography.headlineSmallEmphasized)
            if (note != null) Text(note, Modifier.padding(start = 8.dp, end = 8.dp, bottom = 14.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            options.forEachIndexed { i, o ->
                SegmentedListItem(
                    selected = i == selected, onClick = { scope.launch { state.hide(); close(); pick(i) } }, shapes = ListItemDefaults.segmentedShapes(i, options.size), modifier = Modifier.fillMaxWidth(),
                    leadingContent = { androidx.compose.material3.RadioButton(i == selected, null) }, colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                ) { Text(o, style = MaterialTheme.typography.bodyLargeEmphasized) }
            }
        }
    }
}

/** Segmentlangan guruhning bitta qatori. */
class Row3(
    val title: String, val sub: String? = null, @DrawableRes val icon: Int? = null, val danger: Boolean = false,
    val checked: Boolean? = null, val value: String? = null, val onLong: (() -> Unit)? = null, val leading: (@Composable () -> Unit)? = null, val hue: Hue? = null,
    /** Sarlavha o'rniga o'z tarkibi (masalan yig'iladigan tavsif). */
    val body: (@Composable () -> Unit)? = null, val onClick: () -> Unit,
)

@Composable
fun SegmentedGroup(rows: List<Row3>, modifier: Modifier = Modifier, tone: Tone = Tone.Primary) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        rows.forEachIndexed { i, r -> SegRow(r, i, rows.size, tone = tone) }
    }
}

@Composable
fun SegRow(r: Row3, index: Int, count: Int, modifier: Modifier = Modifier, tone: Tone = Tone.Primary) {
    val c = MaterialTheme.colorScheme
    val shapes = ListItemDefaults.segmentedShapes(index, count)
    val colors = ListItemDefaults.segmentedColors(containerColor = c.surfaceContainerHigh)
    val (ibg, ifg) = when {
        r.danger -> c.errorContainer to c.onErrorContainer
        r.hue != null -> hueColors(r.hue)
        tone == Tone.Secondary -> c.secondaryFixedDim to c.onSecondaryFixed
        tone == Tone.Tertiary -> c.tertiaryContainer to c.onTertiaryContainer
        else -> c.primaryContainer to c.onPrimaryContainer
    }
    val lead: (@Composable () -> Unit)? = r.leading ?: r.icon?.let { id ->
        {
            Box(
                Modifier.size(40.dp).clip(MaterialShapes.Cookie6Sided.toShape()).background(ibg), Alignment.Center,
            ) { Ic(id, null, Modifier.size(22.dp), ifg) }
        }
    }
    val trail: (@Composable () -> Unit)? = when {
        r.checked != null -> ({ Switch(r.checked, null) })
        r.value != null -> ({ Text(r.value, color = if (r.hue != null) c.onSurfaceVariant else c.primary, style = MaterialTheme.typography.labelLargeEmphasized, maxLines = 1) })
        else -> null
    }
    val sub: (@Composable () -> Unit)? = r.sub?.let { { Text(it) } }
    val body: @Composable () -> Unit = r.body ?: { Text(r.title, color = if (r.danger) c.error else Color.Unspecified, style = MaterialTheme.typography.bodyLargeEmphasized) }
    if (r.checked != null) SegmentedListItem(
        checked = r.checked, onCheckedChange = { r.onClick() }, shapes = shapes, modifier = modifier, leadingContent = lead, trailingContent = trail, supportingContent = sub,
        colors = colors, content = body,
    ) else SegmentedListItem(
        onClick = r.onClick, shapes = shapes, modifier = modifier, leadingContent = lead, trailingContent = trail, supportingContent = sub,
        onLongClick = r.onLong, colors = colors, content = body,
    )
}

/** Chat/foydalanuvchi o'zgarishlariga qayta kompozitsiya uchun obuna. */
@Composable
fun storeRevision(): Long = LocalContext.current.messa.uiRevision.collectAsState().value

@Composable
fun store(): Store = LocalContext.current.messa.store


/**
 * Media o'lchami: kenglik to'liq, balandlik kenglik/[ratio], lekin [max] dan oshmaydi (ortig'i kesiladi).
 * fillMaxWidth().heightIn(max).aspectRatio() bunday holatda chegaradan katta o'lchaydi va rasm qo'shni matn ustiga chiqib ketadi.
 */
fun Modifier.mediaSize(ratio: Float, max: androidx.compose.ui.unit.Dp = 420.dp): Modifier = this.then(androidx.compose.ui.Modifier.layout { m, c ->
    val w = if (c.hasBoundedWidth) c.maxWidth else 280.dp.roundToPx()
    val h = (w / ratio).toInt().coerceAtMost(max.roundToPx()).coerceIn(c.minHeight, if (c.hasBoundedHeight) c.maxHeight else Int.MAX_VALUE)
    val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
    layout(w, h) { p.place(0, 0) }
})
