package uz.messa.app.ui.media

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import uz.messa.app.ui.common.SectionTitle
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

/** Profildagi qo'shiqlar ro'yxati; o'z profilimda tartiblash va olib tashlash ham bor. */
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
    SectionTitle(if (tracks.isEmpty()) t(R.string.profile_music) else t(R.string.profile_music_n, total))
    if (tracks.isEmpty()) {
        Text(t(R.string.profile_music_empty), Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val shown = if (all) tracks else tracks.take(4)
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        shown.forEachIndexed { i, tr ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { TrackRow(tr, i, shown.size, tr.key == s.key, s.playing) { app.audio.toggle(tr, tracks) } }
                if (mine) {
                    if (i > 0) IcButton(R.drawable.ic_keyboard_arrow_up, t(R.string.move_up)) {
                        // Yuqoriga: o'zidan ikki oldingi qo'shiqdan keyin (birinchiga - 0)
                        scope.launch { app.td.tryOrNull(TdApi.SetProfileAudioPosition(tr.fileId, if (i >= 2) shown[i - 2].fileId else 0)); ProfileMusic.version.value++ }
                    }
                    IcButton(R.drawable.ic_delete, t(R.string.remove)) { scope.launch { ProfileMusic.remove(context, tr.fileId) } }
                }
            }
        }
    }
    if (tracks.size > 4) TextButton({ all = !all }, ButtonDefaults.shapes(), Modifier.padding(horizontal = 12.dp)) { Text(if (all) t(R.string.show_less) else t(R.string.show_all_n, tracks.size)) }
}
