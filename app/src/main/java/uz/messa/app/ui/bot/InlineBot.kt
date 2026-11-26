package uz.messa.app.ui.bot

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.TdImage
import uz.messa.app.ui.media.StickerView

/** "@bot so'rov" natijalari: media - gorizontal tasma, qolganlari - ro'yxat. */
@Composable
fun InlineResults(r: TdApi.InlineQueryResults, onPick: (TdApi.InlineQueryResult) -> Unit, onButton: (TdApi.InlineQueryResultsButton) -> Unit) {
    val media = r.results.isNotEmpty() && r.results.all { it is TdApi.InlineQueryResultPhoto || it is TdApi.InlineQueryResultAnimation || it is TdApi.InlineQueryResultSticker || it is TdApi.InlineQueryResultVideo }
    Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 2.dp) {
        Column(Modifier.padding(vertical = 6.dp)) {
            r.button?.let { b -> TextButton({ onButton(b) }, ButtonDefaults.shapes(), Modifier.padding(horizontal = 8.dp)) { Text(b.text) } }
            if (media) LazyRow(contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(r.results, { resultId(it) }) { x ->
                    Box(Modifier.size(96.dp).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceVariant).clickable { onPick(x) }) {
                        when (x) {
                            is TdApi.InlineQueryResultPhoto -> TdImage(x.photo.sizes.firstOrNull { it.width >= 200 }?.photo ?: x.photo.sizes.lastOrNull()?.photo, x.photo.minithumbnail, Modifier.fillMaxSize())
                            is TdApi.InlineQueryResultAnimation -> TdImage(x.animation.thumbnail?.file?.takeIf { x.animation.thumbnail?.format !is TdApi.ThumbnailFormatMpeg4 }, x.animation.minithumbnail, Modifier.fillMaxSize())
                            is TdApi.InlineQueryResultSticker -> StickerView(x.sticker, Modifier.fillMaxSize().padding(6.dp), animate = false)
                            is TdApi.InlineQueryResultVideo -> TdImage(x.video.thumbnail?.file, x.video.minithumbnail, Modifier.fillMaxSize())
                        }
                    }
                }
            } else LazyColumn(Modifier.heightIn(max = 280.dp)) {
                items(r.results, { resultId(it) }) { x ->
                    val (title, sub, thumb) = describe(x)
                    Row(Modifier.fillMaxWidth().clickable { onPick(x) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.secondaryContainer), Alignment.Center) {
                            if (thumb != null) TdImage(thumb, null, Modifier.fillMaxSize()) else Ic(R.drawable.ic_auto_awesome, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(title, style = MaterialTheme.typography.titleSmallEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

fun resultId(r: TdApi.InlineQueryResult): String = when (r) {
    is TdApi.InlineQueryResultArticle -> r.id; is TdApi.InlineQueryResultContact -> r.id; is TdApi.InlineQueryResultLocation -> r.id; is TdApi.InlineQueryResultVenue -> r.id
    is TdApi.InlineQueryResultGame -> r.id; is TdApi.InlineQueryResultAnimation -> r.id; is TdApi.InlineQueryResultAudio -> r.id; is TdApi.InlineQueryResultDocument -> r.id
    is TdApi.InlineQueryResultPhoto -> r.id; is TdApi.InlineQueryResultSticker -> r.id; is TdApi.InlineQueryResultVideo -> r.id; is TdApi.InlineQueryResultVoiceNote -> r.id
    else -> r.hashCode().toString()
}

private fun describe(r: TdApi.InlineQueryResult): Triple<String, String, TdApi.File?> = when (r) {
    is TdApi.InlineQueryResultArticle -> Triple(r.title, r.description, r.thumbnail?.file)
    is TdApi.InlineQueryResultContact -> Triple("${r.contact.firstName} ${r.contact.lastName}".trim(), r.contact.phoneNumber, r.thumbnail?.file)
    is TdApi.InlineQueryResultLocation -> Triple(r.title, "%.4f, %.4f".format(r.location.latitude, r.location.longitude), r.thumbnail?.file)
    is TdApi.InlineQueryResultVenue -> Triple(r.venue.title, r.venue.address, r.thumbnail?.file)
    is TdApi.InlineQueryResultGame -> Triple(r.game.title, r.game.description, null)
    is TdApi.InlineQueryResultAudio -> Triple(r.audio.title.ifEmpty { r.audio.fileName }, r.audio.performer, r.audio.albumCoverThumbnail?.file)
    is TdApi.InlineQueryResultDocument -> Triple(r.title, r.description, r.document.thumbnail?.file)
    is TdApi.InlineQueryResultVoiceNote -> Triple(r.title, "", null)
    is TdApi.InlineQueryResultVideo -> Triple(r.title, r.description, r.video.thumbnail?.file)
    is TdApi.InlineQueryResultPhoto -> Triple(r.title, r.description, r.photo.sizes.firstOrNull()?.photo)
    is TdApi.InlineQueryResultAnimation -> Triple(r.title, "", null)
    else -> Triple("", "", null)
}
