package uz.messa.app.ui.attach

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.td.Fmt
import uz.messa.app.ui.common.Ic

data class MediaItem(val uri: Uri, val video: Boolean, val seconds: Int, val album: String)

/** Qurilmadagi rasm va videolar. Ro'yxat faqat telefonda o'qiladi, hech qayerga yuborilmaydi. */
object MediaLib {
    /** Faqat ekran testlari uchun. */
    @androidx.annotation.VisibleForTesting internal var fake: List<Pair<MediaItem, ImageBitmap>>? = null

    val permissions: Array<String> = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    private fun has(c: Context, p: String) = ContextCompat.checkSelfPermission(c, p) == PackageManager.PERMISSION_GRANTED
    fun full(c: Context) = fake != null || has(c, permissions[0])
    fun any(c: Context) = fake != null || permissions.any { has(c, it) }

    suspend fun load(c: Context): List<MediaItem> = fake?.map { it.first } ?: withContext(Dispatchers.IO) {
        val f = MediaStore.Files.FileColumns._ID; val type = MediaStore.Files.FileColumns.MEDIA_TYPE
        val rich = Build.VERSION.SDK_INT >= 29
        val cols = if (rich) arrayOf(f, type, MediaStore.MediaColumns.DURATION, MediaStore.MediaColumns.BUCKET_DISPLAY_NAME) else arrayOf(f, type)
        runCatching {
            c.contentResolver.query(MediaStore.Files.getContentUri("external"), cols, "$type IN (${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE},${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO})", null, "${MediaStore.MediaColumns.DATE_ADDED} DESC, $f DESC")?.use { q ->
                buildList {
                    while (q.moveToNext() && size < 20_000) {
                        val video = q.getInt(1) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                        val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                        add(MediaItem(ContentUris.withAppendedId(base, q.getLong(0)), video, if (rich) (q.getLong(2) / 1000).toInt() else 0, if (rich) q.getString(3).orEmpty() else ""))
                    }
                }
            }
        }.getOrNull().orEmpty()
    }

    private val cache = object : LruCache<Uri, ImageBitmap>(24 * 1024) { override fun sizeOf(key: Uri, value: ImageBitmap) = value.width * value.height * 4 / 1024 }
    private val gate = Semaphore(4)
    fun cached(u: Uri): ImageBitmap? = fake?.firstOrNull { it.first.uri == u }?.second ?: cache.get(u)
    suspend fun thumb(c: Context, m: MediaItem): ImageBitmap? = cached(m.uri) ?: gate.withPermit {
        withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= 29) c.contentResolver.loadThumbnail(m.uri, Size(320, 320), null)
                else @Suppress("DEPRECATION") ContentUris.parseId(m.uri).let { id ->
                    if (m.video) MediaStore.Video.Thumbnails.getThumbnail(c.contentResolver, id, MediaStore.Video.Thumbnails.MINI_KIND, null)
                    else MediaStore.Images.Thumbnails.getThumbnail(c.contentResolver, id, MediaStore.Images.Thumbnails.MINI_KIND, null)
                }
            }.getOrNull()?.asImageBitmap()?.also { cache.put(m.uri, it) }
        }
    }
}

class MediaState {
    var all by mutableStateOf<List<MediaItem>?>(null)
    var album by mutableStateOf<String?>(null)
    var access by mutableStateOf(false)
    var full by mutableStateOf(false)
    val shown get() = all?.let { l -> album?.let { a -> l.filter { it.album == a } } ?: l }
    val albums get() = all.orEmpty().filter { it.album.isNotEmpty() }.groupingBy { it.album }.eachCount().entries.sortedByDescending { it.value }
}

/** Ruxsat va ro'yxat holati; ilovaga qaytganda (ruxsat o'zgargan yoki yangi rasm olingan) yangilanadi. */
@Composable
fun rememberMedia(): MediaState {
    val context = LocalContext.current
    val s = remember { MediaState().apply { access = MediaLib.any(context); full = MediaLib.full(context) } }
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { s.access = MediaLib.any(context); s.full = MediaLib.full(context); tick++ }
    LaunchedEffect(tick, s.access) { if (s.access) s.all = MediaLib.load(context) }
    return s
}

/** iOS tartibidagi to'r: birinchi katak - kamera, keyin eng yangi rasm va videolar. */
@Composable
fun MediaGrid(
    s: MediaState, picked: List<MediaItem>, bottom: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, multi: Boolean = true,
    camera: () -> Unit, system: () -> Unit, open: (MediaItem) -> Unit, toggle: (MediaItem) -> Unit,
) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { s.access = MediaLib.any(context); s.full = MediaLib.full(context) }
    // Foydalanuvchi "boshqa so'ralmasin"ni tanlagan bo'lsa oyna chiqmaydi: tizim galereyasi tugmasi baribir ishlaydi
    LazyVerticalGrid(GridCells.Adaptive(108.dp), modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = bottom), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (s.access && !s.full) item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.padding(bottom = 6.dp).clip(MaterialTheme.shapes.large).background(c.surfaceContainerHigh).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t(R.string.media_access_part), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                TextButton({ ask.launch(MediaLib.permissions) }, ButtonDefaults.shapes()) { Text(t(R.string.manage)) }
            }
        }
        item("camera") {
            Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(c.primaryContainer).clickable(onClick = camera), Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Ic(R.drawable.ic_photo_camera, null, Modifier.size(32.dp), c.onPrimaryContainer)
                    Text(t(R.string.camera), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMediumEmphasized, color = c.onPrimaryContainer)
                }
            }
        }
        if (!s.access) item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth().padding(24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                Box(Modifier.size(88.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(c.secondaryContainer), Alignment.Center) { Ic(R.drawable.ic_image, null, Modifier.size(40.dp), c.onSecondaryContainer) }
                Text(t(R.string.media_access), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                Button({ ask.launch(MediaLib.permissions) }, ButtonDefaults.shapes()) { Text(t(R.string.allow_access)) }
                FilledTonalButton(system, ButtonDefaults.shapes()) { Text(t(R.string.system_gallery)) }
            }
        } else items(s.shown.orEmpty(), { it.uri.toString() }) { m -> Tile(m, picked.indexOf(m), multi, { open(m) }) { toggle(m) } }
    }
}

@Composable
private fun Tile(m: MediaItem, index: Int, multi: Boolean, open: () -> Unit, toggle: () -> Unit) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    var bmp by remember(m.uri) { mutableStateOf(MediaLib.cached(m.uri)) }
    LaunchedEffect(m.uri) { if (bmp == null) bmp = MediaLib.thumb(context, m) }
    val sel = index >= 0
    val scale by animateFloatAsState(if (sel) .86f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "tile")
    Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(if (sel) c.primaryContainer else c.surfaceContainerHighest).clickable(onClick = open)) {
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(if (sel) 14.dp else 4.dp))) {
            bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        if (m.video) Row(Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(CircleShape).background(Color.Black.copy(alpha = .55f)).padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Ic(R.drawable.ic_play_arrow_fill, null, Modifier.size(12.dp), Color.White)
            if (m.seconds > 0) Text(Fmt.duration(m.seconds), Modifier.padding(start = 2.dp), style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
        if (multi) Box(Modifier.align(Alignment.TopEnd).size(44.dp).clickable(onClick = toggle), Alignment.Center) { PickMark(index) }
    }
}

/** Tanlash belgisi: tartib raqami yoki bo'sh halqa. */
@Composable
fun PickMark(index: Int) {
    val c = MaterialTheme.colorScheme
    val sel = index >= 0
    Box(
        Modifier.size(26.dp).clip(if (sel) MaterialShapes.Cookie9Sided.toShape() else CircleShape).background(if (sel) c.primary else Color.Black.copy(alpha = .25f))
            .then(if (sel) Modifier else Modifier.border(1.5.dp, Color.White, CircleShape)), Alignment.Center,
    ) { if (sel) Text("${index + 1}", style = MaterialTheme.typography.labelMediumEmphasized, color = c.onPrimary) }
}
