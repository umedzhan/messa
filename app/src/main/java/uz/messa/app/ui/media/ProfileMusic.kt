package uz.messa.app.ui.media

import uz.messa.app.ui.common.rememberMorph
import uz.messa.app.ui.chat.PopupMenu
import uz.messa.app.ui.Route
import uz.messa.app.ui.LocalNav
import kotlinx.coroutines.CoroutineScope
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Surface
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.basicMarquee
import uz.messa.app.ui.common.Ic
import uz.messa.app.td.Fmt
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.MessaApp
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.TdException
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.toast

/** Profil musiqalari (Telegram "profildagi qo'shiqlar") bo'yicha umumiy holat. */
object ProfileMusic {
    /** O'zgarganda profillardagi ro'yxat qayta yuklanadi. */
    val version = MutableStateFlow(0)

    suspend fun isOnProfile(t: Track): Boolean = !t.voice && MessaApp.instance.td.tryOrNull(TdApi.IsProfileAudio(t.fileId)) != null

    suspend fun add(context: Context, t: Track) {
        val td = MessaApp.instance.td
        try {
            val remote = t.file.remote?.id.orEmpty()
            val input = if (remote.isNotEmpty()) TdApi.InputFileRemote(remote) else TdApi.InputFileId(t.fileId)
            td.send(TdApi.AddProfileAudio(TdApi.InputAudio(input, null, t.duration, t.title, t.artist)))
            context.toast(t(R.string.added_to_profile)); version.value++
        } catch (e: TdException) { context.toast(e.message.orEmpty()) }
    }

    suspend fun remove(context: Context, fileId: Int) {
        try { MessaApp.instance.td.send(TdApi.RemoveProfileAudio(fileId)); context.toast(t(R.string.removed_from_profile)); version.value++ }
        catch (e: TdException) { context.toast(e.message.orEmpty()) }
    }
}

/**
 * Profildagi qo'shiqlar, Telegram iOS'dagidek: tugmalar ostida bitta ixcham qator (hozirgi yoki birinchi qo'shiq).
 * Bosilsa to'liq ro'yxat varaqda ochiladi. [on] - rangli profil fonidagi matn rangi.
 */
@Composable
fun ProfileMusicBar(userId: Long, mine: Boolean, on: Color?) {
    val app = LocalContext.current.messa
    val v by ProfileMusic.version.collectAsState()
    val s by app.audio.state.collectAsState()
    var open by remember { mutableStateOf(false) }
    val data by produceState<Pair<Int, List<Track>>?>(null, userId, v) {
        val r = app.td.tryOrNull(TdApi.GetUserProfileAudios(userId, 0, 100))
        value = r?.let { it.totalCount to it.audios.map { a -> Track.of(a, "p${userId}_${a.audio.id}") } }
    }
    val (total, tracks) = data ?: return
    if (tracks.isEmpty() && !mine) return
    val c = MaterialTheme.colorScheme
    val here = tracks.find { it.key == s.key }
    val cur = here ?: tracks.firstOrNull()
    val playing = here != null && s.playing
    val fg = on ?: c.onSurface
    Surface({ open = true }, Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp), shape = CircleShape, color = on?.copy(alpha = .14f) ?: c.surfaceContainerHigh, contentColor = fg) {
        Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(cur, 44.dp, rememberMorph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided, playing), playing)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(cur?.title ?: t(R.string.profile_music_add), if (playing) Modifier.basicMarquee() else Modifier, style = MaterialTheme.typography.titleSmallEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (cur != null) Text(listOfNotNull(cur.artist.ifEmpty { null }, if (total > 1) t(R.string.songs_n, total) else null).joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = .75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (cur != null) FilledTonalIconButton(
                { app.audio.toggle(cur, tracks) }, IconButtonDefaults.shapes(), Modifier.size(44.dp),
                colors = if (on != null) IconButtonDefaults.filledTonalIconButtonColors(on.copy(alpha = .18f), on) else IconButtonDefaults.filledTonalIconButtonColors(),
            ) { Ic(if (playing) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill, t(R.string.play)) }
        }
    }
    if (open) ProfileMusicSheet(tracks, total, mine) { open = false }
}

@Composable
private fun ProfileMusicSheet(tracks: List<Track>, total: Int, mine: Boolean, close: () -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val s by app.audio.state.collectAsState()
    val c = MaterialTheme.colorScheme
    val here = tracks.any { it.key == s.key }
    ModalBottomSheet(close) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t(R.string.profile_music), style = MaterialTheme.typography.headlineSmallEmphasized)
                if (tracks.isNotEmpty()) Text("${t(R.string.songs_n, total)} · ${Fmt.duration(tracks.sumOf { it.duration })}", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            }
            if (tracks.isNotEmpty()) {
                FilledTonalIconButton({ if (!s.shuffle) app.audio.toggleShuffle(); app.audio.toggle(tracks.random(), tracks) }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(48.dp)) { Ic(R.drawable.ic_shuffle, t(R.string.shuffle)) }
                FilledIconButton({ if (here) app.audio.playPause() else { if (s.shuffle) app.audio.toggleShuffle(); app.audio.toggle(tracks.first(), tracks) } }, modifier = Modifier.padding(start = 6.dp).size(56.dp), shapes = IconButtonDefaults.shapes()) {
                    Ic(if (here && s.playing) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill, t(R.string.play), Modifier.size(28.dp))
                }
            }
        }
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            itemsIndexed(tracks, { _, x -> x.key }) { i, tr ->
                TrackRow(tr, i, tracks.size, tr.key == s.key, s.playing, menu = if (!mine) null else ({ TrackMenu(tr, i, tracks, scope) })) { app.audio.toggle(tr, tracks) }
            }
            if (mine) item("add") {
                Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                    Text(t(R.string.profile_music_empty), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
                    FilledTonalButton({ close(); nav.go(Route.Music) }, ButtonDefaults.shapes(), Modifier.fillMaxWidth().height(56.dp)) { Ic(R.drawable.ic_library_music, null, Modifier.size(20.dp)); Text(t(R.string.library), Modifier.padding(start = 8.dp)) }
                }
            }
        }
    }
}

@Composable
private fun TrackMenu(tr: Track, i: Int, tracks: List<Track>, scope: CoroutineScope) {
    val context = LocalContext.current
    val td = context.messa.td
    var open by remember { mutableStateOf(false) }
    // SetProfileAudioPosition: qo'shiq berilgan qo'shiqdan keyin qo'yiladi (0 - eng boshiga)
    fun move(after: Int) { scope.launch { td.tryOrNull(TdApi.SetProfileAudioPosition(tr.fileId, after)); ProfileMusic.version.value++ } }
    Box {
        IcButton(R.drawable.ic_more_vert, t(R.string.menu), Modifier.size(40.dp)) { open = true }
        PopupMenu(open, { open = false }, listOf(buildList {
            if (i > 0) add(Triple(t(R.string.move_up), R.drawable.ic_keyboard_arrow_up) { move(if (i >= 2) tracks[i - 2].fileId else 0) })
            if (i < tracks.lastIndex) add(Triple(t(R.string.move_down), R.drawable.ic_keyboard_arrow_down) { move(tracks[i + 1].fileId) })
            add(Triple(t(R.string.remove), R.drawable.ic_delete) { scope.launch { ProfileMusic.remove(context, tr.fileId) }; Unit })
        }))
    }
}
