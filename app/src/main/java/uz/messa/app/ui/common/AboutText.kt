package uz.messa.app.ui.common

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.ui.LocalNav

/** Yig'ilgan tavsif holati: qator bosilganda shu yerdan ochiladi. */
class AboutState { var open by mutableStateOf(false); var long by mutableStateOf(false) }

/** Bio yoki kanal tavsifi: uzun bo'lsa 3 qatorga qisqaradi va oxirida "yana" chiqadi. Havolalar bosiladi. */
@Composable
fun AboutText(text: String, st: AboutState) {
    val context = LocalContext.current
    val nav = LocalNav.current
    val c = MaterialTheme.colorScheme
    val links = remember { LinkOpener(context, nav) }
    val formatted by produceState(TdApi.FormattedText(text, emptyArray()), text) { context.messa.td.tryOrNull(TdApi.GetTextEntities(text))?.let { value = TdApi.FormattedText(text, it.entities) } }
    val rich = remember(formatted, c) { richText(formatted, RichColors(c.primary, Color.Transparent, c.onSurfaceVariant, c.onSurfaceVariant), true) { links.open(it) } }
    Column(Modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
        Box {
            Text(rich, style = MaterialTheme.typography.bodyLarge, maxLines = if (st.open) Int.MAX_VALUE else LINES, onTextLayout = { if (!st.open) st.long = it.hasVisualOverflow })
            // Oxirgi qator so'nib, o'rnini "yana" egallaydi
            if (st.long && !st.open) Text(
                t(R.string.see_more), Modifier.align(Alignment.BottomEnd).background(Brush.horizontalGradient(0f to Color.Transparent, .35f to c.surfaceContainerHigh)).padding(start = 40.dp),
                color = c.primary, style = MaterialTheme.typography.bodyLargeEmphasized,
            )
        }
        if (st.long && st.open) Text(t(R.string.see_less), Modifier.align(Alignment.End).padding(top = 4.dp), color = c.primary, style = MaterialTheme.typography.bodyLargeEmphasized)
    }
}

private const val LINES = 3
