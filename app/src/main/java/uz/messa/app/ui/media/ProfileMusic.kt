package uz.messa.app.ui.media

import uz.messa.app.ui.common.LocalSectionColor
import uz.messa.app.ui.common.Ic
import uz.messa.app.td.Fmt
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.animateContentSize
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

/** Profildagi qo'shiqlar: sarlavha (ijro, aralash), bir xil enli qatorlar; o'z profilimda amallar "⋮" menyusida. */
@Composable
fun ProfileMusicSection(userId: Long, mine: Boolean) {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    val v by ProfileMusic.version.collectAsState()
    val s by app.audio.state.collectAsState()
    var all by remember { mutableStateOf(false) }
    val data by produceState<Pair<Int, List<Track>>?>(null, userId, v) {
        val r = app.td.tryOrNull(TdApi.GetUserProfileAudios(userId, 0, 100))
        value = r?.let { it.totalCount to it.audios.map { a -> Track.of(a, "p${userId}_${a.audio.id}") } }
    }
    val (total, tracks) = data ?: return
    if (tracks.isEmpty() && !mine) return
    if (tracks.isEmpty()) {
        val nav = uz.messa.app.ui.LocalNav.current
        Box(Modifier.padding(top = 12.dp)) { uz.messa.app.ui.common.SegmentedGroup(listOf(uz.messa.app.ui.common.Row3(t(R.string.profile_music_add), t(R.string.profile_music_empty), R.drawable.ic_music_note) { nav.go(uz.messa.app.ui.Route.Music) })) }
        return
    }
    // O'z profilimda qisqaroq: ostidagi tablar tez ko'rinsin
    val top = if (mine) 3 else 4
    val c = MaterialTheme.colorScheme
    val playingHere = tracks.any { it.key == s.key }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(t(R.string.profile_music), style = MaterialTheme.typography.titleMediumEmphasized, color = LocalSectionColor.current.takeOrElse { c.primary })
            if (tracks.isNotEmpty()) Text("$total · ${Fmt.duration(tracks.sumOf { it.duration })}", style = MaterialTheme.typography.labelMedium, color = LocalSectionColor.current.takeOrElse { c.onSurfaceVariant })
        }
        if (tracks.isNotEmpty()) {
            FilledTonalIconButton({ if (!s.shuffle) app.audio.toggleShuffle(); app.audio.toggle(tracks.random(), tracks) }, shapes = IconButtonDefaults.shapes()) { Ic(R.drawable.ic_shuffle, t(R.string.shuffle)) }
            FilledIconButton({ if (playingHere) app.audio.playPause() else { if (s.shuffle) app.audio.toggleShuffle(); app.audio.toggle(tracks.first(), tracks) } }, modifier = Modifier.padding(start = 4.dp).size(48.dp), shapes = IconButtonDefaults.shapes()) {
                Ic(if (playingHere && s.playing) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill, t(R.string.play))
            }
        }
    }
    val shown = if (all) tracks else tracks.take(top)
    val more = tracks.size > top
    Column(Modifier.padding(horizontal = 16.dp).animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()), Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        val n = shown.size + if (more) 1 else 0
        shown.forEachIndexed { i, tr ->
            TrackRow(tr, i, n, tr.key == s.key, s.playing, menu = if (!mine) null else ({
                var open by remember { mutableStateOf(false) }
                Box {
                    IcButton(R.drawable.ic_more_vert, t(R.string.menu), Modifier.size(40.dp)) { open = true }
                    DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.large) {
                        // SetProfileAudioPosition: qo'shiq berilgan qo'shiqdan keyin qo'yiladi (0 - eng boshiga)
                        if (i > 0) DropdownMenuItem({ Text(t(R.string.move_up)) }, { open = false; scope.launch { app.td.tryOrNull(TdApi.SetProfileAudioPosition(tr.fileId, if (i >= 2) shown[i - 2].fileId else 0)); ProfileMusic.version.value++ } }, leadingIcon = { Ic(R.drawable.ic_keyboard_arrow_up) })
                        if (i < tracks.lastIndex) DropdownMenuItem({ Text(t(R.string.move_down)) }, { open = false; scope.launch { app.td.tryOrNull(TdApi.SetProfileAudioPosition(tr.fileId, tracks[i + 1].fileId)); ProfileMusic.version.value++ } }, leadingIcon = { Ic(R.drawable.ic_keyboard_arrow_down) })
                        DropdownMenuItem({ Text(t(R.string.remove), color = c.error) }, { open = false; scope.launch { ProfileMusic.remove(context, tr.fileId) } }, leadingIcon = { Ic(R.drawable.ic_delete, null, tint = c.error) })
                    }
                }
            })) { app.audio.toggle(tr, tracks) }
        }
        if (more) SegmentedListItem(
            onClick = { all = !all }, shapes = ListItemDefaults.segmentedShapes(n - 1, n),
            leadingContent = { Box(Modifier.size(48.dp), Alignment.Center) { Ic(R.drawable.ic_keyboard_arrow_down, null, Modifier.graphicsLayer { rotationZ = if (all) 180f else 0f }, c.primary) } },
            colors = ListItemDefaults.segmentedColors(containerColor = c.surfaceContainerHigh),
        ) { Text(if (all) t(R.string.show_less) else t(R.string.show_all_n, tracks.size), color = c.primary, style = MaterialTheme.typography.titleSmallEmphasized) }
    }
}
