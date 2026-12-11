package uz.messa.app.ui.common

import androidx.compose.ui.layout.layout
import uz.messa.app.i18n.t
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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

/** Shaxsiy chatlar doira; guruhlar, kanallar va botlar Material shakllarida. */
@Composable
fun avatarShape(chat: TdApi.Chat?): Shape = when (val t = chat?.type) {
    is TdApi.ChatTypeBasicGroup -> MaterialShapes.Cookie9Sided.toShape()
    is TdApi.ChatTypeSupergroup -> if (t.isChannel) MaterialShapes.Cookie12Sided.toShape()
    else if (MessaApp.instance.store.supergroups[t.supergroupId]?.isForum == true) MaterialShapes.Cookie4Sided.toShape() else MaterialShapes.Cookie9Sided.toShape()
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
fun ChatAvatar(chat: TdApi.Chat?, size: Dp, modifier: Modifier = Modifier, selected: Boolean = false, online: Boolean = false) {
    val store = MessaApp.instance.store
    val self = chat != null && store.isSelf(chat)
    Box(modifier.size(size)) {
        val shape = if (selected) MaterialShapes.Cookie4Sided.toShape() else avatarShape(chat)
        AvatarImage(
            if (self) null else chat?.photo?.small, if (self) null else chat?.photo?.minithumbnail, chat?.title.orEmpty(), chat?.id ?: 0, size, shape,
            icon = if (selected) R.drawable.ic_check else if (self) R.drawable.ic_bookmark_fill else null,
        )
        if (online && !selected) Box(
            Modifier.align(Alignment.BottomEnd).size(size * .28f).background(MaterialTheme.colorScheme.surface, CircleShape).padding(2.5.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
        )
    }
}

@Composable
fun UserAvatar(user: TdApi.User?, size: Dp, modifier: Modifier = Modifier, shape: Shape = CircleShape) =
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
        modifier.border(if (unread) 3.dp else 1.5.dp, if (unread) c.primary else c.outlineVariant, shape).padding(5.dp),
        Alignment.Center, content = content,
    )
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) = Box(modifier.fillMaxSize(), Alignment.Center) { ContainedLoadingIndicator() }

@Composable
fun EmptyState(@DrawableRes icon: Int, title: String, text: String? = null, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Box(Modifier.size(128.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(MaterialTheme.colorScheme.secondaryContainer), Alignment.Center) {
            Ic(icon, null, Modifier.size(56.dp), MaterialTheme.colorScheme.onSecondaryContainer)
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

/** Segmentlangan guruhning bitta qatori. */
class Row3(
    val title: String, val sub: String? = null, @DrawableRes val icon: Int? = null, val danger: Boolean = false,
    val checked: Boolean? = null, val value: String? = null, val onLong: (() -> Unit)? = null, val leading: (@Composable () -> Unit)? = null, val onClick: () -> Unit,
)

@Composable
fun SegmentedGroup(rows: List<Row3>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        rows.forEachIndexed { i, r -> SegRow(r, i, rows.size) }
    }
}

@Composable
fun SegRow(r: Row3, index: Int, count: Int, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val shapes = ListItemDefaults.segmentedShapes(index, count)
    val colors = ListItemDefaults.segmentedColors(containerColor = c.surfaceContainerHigh)
    val lead: (@Composable () -> Unit)? = r.leading ?: r.icon?.let { id ->
        {
            Box(
                Modifier.size(40.dp).clip(MaterialShapes.Cookie6Sided.toShape()).background(if (r.danger) c.errorContainer else c.secondaryContainer), Alignment.Center,
            ) { Ic(id, null, Modifier.size(22.dp), if (r.danger) c.onErrorContainer else c.onSecondaryContainer) }
        }
    }
    val trail: (@Composable () -> Unit)? = when {
        r.checked != null -> ({ Switch(r.checked, null) })
        r.value != null -> ({ Text(r.value, color = c.primary, style = MaterialTheme.typography.labelLargeEmphasized) })
        else -> null
    }
    val sub: (@Composable () -> Unit)? = r.sub?.let { { Text(it) } }
    val body: @Composable () -> Unit = { Text(r.title, color = if (r.danger) c.error else Color.Unspecified, style = MaterialTheme.typography.bodyLargeEmphasized) }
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
