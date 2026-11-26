package uz.messa.app.ui.rich

import android.graphics.drawable.Drawable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.TextUnit
import ru.noties.jlatexmath.JLatexMathDrawable

/** LaTeX ifodasini chizma sifatida tayyorlash; xato bo'lsa null (oddiy matnga qaytiladi). */
fun latexDrawable(src: String, px: Float, color: Color, display: Boolean): Drawable? = runCatching {
    JLatexMathDrawable.builder(src).textSize(px).color(color.toArgb()).padding(0)
        .align(JLatexMathDrawable.ALIGN_LEFT).build().takeIf { it.intrinsicWidth > 0 }
}.getOrNull()

@Composable
fun DrawableBox(d: Drawable, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    Box(modifier.size(with(density) { d.intrinsicWidth.toDp() }, with(density) { d.intrinsicHeight.toDp() }).drawBehind {
        d.setBounds(0, 0, d.intrinsicWidth, d.intrinsicHeight)
        drawIntoCanvas { d.draw(it.nativeCanvas) }
    })
}

/** Alohida qatordagi formula ($$ ... $$): keng bo'lsa gorizontal suriladi. */
@Composable
fun LatexBlock(src: String, color: Color, fontSize: TextUnit, style: TextStyle, modifier: Modifier = Modifier) {
    val px = with(LocalDensity.current) { (fontSize.value * 1.25f).let { TextUnit(it, fontSize.type) }.toPx() }
    val d = remember(src, px, color) { latexDrawable(src, px, color, true) }
    if (d == null) Text(prettyMath(src), modifier, color, style = style, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic)
    else Box(modifier.horizontalScroll(rememberScrollState())) { DrawableBox(d) }
}
