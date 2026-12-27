package uz.messa.app.ui.media

import uz.messa.app.ui.common.edgeSwipe
import uz.messa.app.i18n.t
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.media3.common.Player
import androidx.media3.ui.compose.ContentFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.caption
import uz.messa.app.td.senderName
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.common.BackButton
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.LoadingBox
import uz.messa.app.ui.common.TdImage
import uz.messa.app.ui.common.path
import uz.messa.app.ui.common.progress
import uz.messa.app.ui.common.rememberTdFile
import uz.messa.app.ui.common.toast
import java.io.File
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableIntStateOf
import uz.messa.app.td.Store
import uz.messa.app.td.TdException
import uz.messa.app.td.title
import androidx.compose.foundation.layout.height

/** Profil rasmlari: foydalanuvchining barcha rasmlari (yoki guruh/kanal rasm tarixi), video-avatarlar ham. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun ProfilePhotosScreen(chatId: Long) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val chat = app.store.chats[chatId]
    val userId = chat?.takeIf { it.type is TdApi.ChatTypePrivate || it.type is TdApi.ChatTypeSecret }?.let { Store.userId(it) } ?: 0L
    val mine = userId != 0L && userId == app.store.selfId
    var version by remember { mutableIntStateOf(0) }
    val photos by produceState<List<Pair<TdApi.ChatPhoto, Int>>?>(null, chatId, version) {
        value = if (userId != 0L) app.td.tryOrNull(TdApi.GetUserProfilePhotos(userId, 0, 100))?.photos?.map { it to it.addedDate }.orEmpty()
        else {
            // Guruh/kanal: rasm o'zgartirilgan xizmat xabarlaridan tarix
            val hist = app.td.tryOrNull(TdApi.SearchChatMessages(chatId, null, "", null, 0, 0, 100, TdApi.SearchMessagesFilterChatPhoto()))?.messages
                ?.mapNotNull { m -> (m.content as? TdApi.MessageChatChangePhoto)?.photo?.let { it to m.date } }.orEmpty()
            hist.ifEmpty {
                val full = when (val t = chat?.type) {
                    is TdApi.ChatTypeSupergroup -> app.td.tryOrNull(TdApi.GetSupergroupFullInfo(t.supergroupId))?.photo
                    is TdApi.ChatTypeBasicGroup -> app.td.tryOrNull(TdApi.GetBasicGroupFullInfo(t.basicGroupId))?.photo
                    else -> null
                }
                listOfNotNull(full?.let { it to it.addedDate })
            }
        }
    }
    var ask by remember { mutableStateOf<TdApi.ChatPhoto?>(null) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            val l = photos
            when {
                l == null -> LoadingBox()
                l.isEmpty() -> { Text(t(R.string.no_photos), Modifier.align(Alignment.Center)); Box(Modifier.statusBarsPadding()) { BackButton { nav.back() } } }
                else -> {
                    val state = rememberPagerState { l.size }
                    var ui by remember { mutableStateOf(true) }
                    var zoomed by remember { mutableStateOf(false) }
                    HorizontalPager(state, Modifier.fillMaxSize().edgeSwipe(state), userScrollEnabled = !zoomed, key = { l[it].first.id }) { i ->
                        val p = l[i].first
                        val anim = p.animation
                        if (anim != null && i == state.currentPage) {
                            val f = rememberTdFile(anim.file, priority = 32)
                            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { ui = !ui } }, Alignment.Center) {
                                TdImage(p.sizes.lastOrNull()?.photo, p.minithumbnail, Modifier.fillMaxSize(), ContentScale.Fit)
                                f?.path?.let { path ->
                                    val pl = rememberVideoPlayer(path, loop = true, muted = true)
                                    ContentFrame(pl, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                }
                            }
                        } else ZoomImage(p.sizes.lastOrNull()?.photo, p.minithumbnail, { zoomed = it }) { ui = !ui }
                    }
                    // Sahifa ko'rsatkichi (yuqorida chiziqchalar)
                    AnimatedVisibility(ui, Modifier.align(Alignment.TopCenter)) {
                        Column(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = .45f)).statusBarsPadding()) {
                            if (l.size > 1) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.spacedBy(4.dp)) {
                                l.indices.take(30).forEach { i -> Box(Modifier.weight(1f).height(3.dp).background(Color.White.copy(alpha = if (i == state.currentPage) 1f else .35f), MaterialTheme.shapes.small)) }
                            }
                            val (p, date) = l[state.currentPage]
                            Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                BackButton { nav.back() }
                                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                    Text(chat?.let { app.store.title(it) }.orEmpty(), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1)
                                    Text("${if (date > 0) Fmt.full(date) else ""}${if (l.size > 1) " · ${state.currentPage + 1}/${l.size}" else ""}", style = MaterialTheme.typography.labelMedium)
                                }
                                IcButton(R.drawable.ic_file_save, t(R.string.save)) {
                                    scope.launch {
                                        val f = p.sizes.lastOrNull()?.photo ?: return@launch
                                        val path = app.store.file(f).value.path ?: app.td.tryOrNull(TdApi.DownloadFile(f.id, 32, 0, 0, true))?.local?.path
                                        context.toast(if (path != null && save(context, path, false)) t(R.string.saved_to_gallery) else t(R.string.couldn_t_save))
                                    }
                                }
                                if (mine) {
                                    if (state.currentPage > 0) IcButton(R.drawable.ic_check_circle, t(R.string.set_as_main)) {
                                        scope.launch { try { app.td.send(TdApi.SetProfilePhoto(TdApi.InputChatPhotoPrevious(p.id), false)); context.toast(t(R.string.photo_updated)); version++ } catch (e: TdException) { context.toast(e.message.orEmpty()) } }
                                    }
                                    IcButton(R.drawable.ic_delete, t(R.string.delete)) { ask = p }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    ask?.let { p ->
        AlertDialog(
            { ask = null }, title = { Text(t(R.string.delete_photo_q)) },
            confirmButton = { TextButton({ ask = null; scope.launch { try { app.td.send(TdApi.DeleteProfilePhoto(p.id)); version++ } catch (e: TdException) { context.toast(e.message.orEmpty()) } } }, ButtonDefaults.shapes()) { Text(t(R.string.delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton({ ask = null }, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
        )
    }
}
