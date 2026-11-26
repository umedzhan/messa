package uz.messa.app.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.emoji.CustomEmoji

@Composable
fun TopicIcon(t: TdApi.ForumTopicInfo?, size: Int) {
    val custom = t?.icon?.customEmojiId ?: 0
    when {
        t?.isGeneral == true -> Box(Modifier.size(size.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(MaterialTheme.colorScheme.secondaryContainer), Alignment.Center) { Ic(R.drawable.ic_tag, null, Modifier.size((size * .5f).dp), MaterialTheme.colorScheme.onSecondaryContainer) }
        custom != 0L -> Box(Modifier.size(size.dp), Alignment.Center) { CustomEmoji(custom, Modifier.size((size * .75f).dp)) }
        else -> Box(Modifier.size(size.dp).clip(MaterialShapes.Cookie4Sided.toShape()).background(Color(0xFF000000 or ((t?.icon?.color ?: 0x6FB9F0).toLong() and 0xFFFFFF))), Alignment.Center) { Text(t?.name?.take(1)?.uppercase().orEmpty(), color = Color.Black, style = MaterialTheme.typography.titleMediumEmphasized) }
    }
}
