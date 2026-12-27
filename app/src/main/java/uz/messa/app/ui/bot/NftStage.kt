package uz.messa.app.ui.bot

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.dp
import org.drinkless.tdlib.TdApi
import uz.messa.app.ui.media.StickerView
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun giftColor(c: Int) = Color(0xFF000000.toInt() or c)

/** Halqa: radius va belgi o'lchami (kenglikka nisbatan), belgilar soni, shaffoflik, aylanish yo'nalishi. */
private class Ring(val r: Float, val size: Float, val n: Int, val alpha: Float, val dir: Float)
private val RINGS = listOf(Ring(.29f, .085f, 8, .42f, 1f), Ring(.44f, .075f, 11, .28f, -1f), Ring(.60f, .065f, 14, .16f, 1f))

/**
 * NFT sahnasi: rangli nur, markazdan otilib chiqadigan va sekin aylanadigan belgilar, prujinali model.
 * Belgi bir marta chiziladi, nusxalari qatlamdan ko'chiriladi - 33 ta alohida stiker telefonni qiynaydi.
 */
@Composable
fun NftStage(model: TdApi.Sticker, symbol: TdApi.Sticker, colors: TdApi.UpgradedGiftBackdropColors, modifier: Modifier = Modifier, centerY: Float = .42f, content: @Composable BoxScope.() -> Unit = {}) {
    val center by animateColorAsState(giftColor(colors.centerColor), tween(450), label = "center")
    val edge by animateColorAsState(giftColor(colors.edgeColor), tween(450), label = "edge")
    val tint by animateColorAsState(giftColor(colors.symbolColor), tween(450), label = "symbol")
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, spring(.58f, 95f)) }
    val loop = rememberInfiniteTransition(label = "nft")
    val turn = loop.animateFloat(0f, 1f, infiniteRepeatable(tween(60_000, easing = LinearEasing)), label = "turn")
    val breath = loop.animateFloat(0f, 1f, infiniteRepeatable(tween(2_600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breath")
    BoxWithConstraints(
        modifier.clipToBounds().drawBehind {
            val o = Offset(size.width / 2, size.height * centerY)
            drawRect(edge)
            drawRect(Brush.radialGradient(listOf(center, edge), o, size.maxDimension * (.35f + .35f * open.value).coerceAtLeast(.05f)))
            drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = .22f), Color.Transparent), o, size.width * (.30f + .05f * breath.value)))
        },
    ) {
        val w = maxWidth
        val layers = listOf(rememberGraphicsLayer(), rememberGraphicsLayer(), rememberGraphicsLayer())
        val cell = w * .085f
        StickerView(symbol, Modifier.size(cell).drawWithContent {
            layers.forEachIndexed { i, l -> l.alpha = RINGS[i].alpha; l.record { this@drawWithContent.drawContent() } }
        }, animate = false, tint = tint)
        Canvas(Modifier.fillMaxSize()) {
            val o = Offset(size.width / 2, size.height * centerY)
            val px = cell.toPx()
            RINGS.forEachIndexed { k, ring ->
                val p = open.value
                val r = size.width * ring.r * p * (1f + .025f * breath.value)
                val s = ring.size / .085f * p.coerceIn(0f, 1.2f)
                repeat(ring.n) { i ->
                    val a = (i.toFloat() / ring.n + ring.dir * turn.value + (1f - p) * .18f * ring.dir + k * .03f) * 2 * PI.toFloat()
                    withTransform({ translate(o.x + r * cos(a) - px / 2, o.y + r * sin(a) - px / 2); scale(s, s, Offset(px / 2, px / 2)) }) { drawLayer(layers[k]) }
                }
            }
        }
        val m = w * .40f
        Box(
            Modifier.offset((w - m) / 2, maxHeight * centerY - m / 2).size(m).graphicsLayer {
                val p = open.value
                scaleX = .25f + .75f * p; scaleY = scaleX; rotationZ = (1f - p) * -18f
                alpha = (p * 2f).coerceIn(0f, 1f); translationY = (breath.value - .5f) * 8.dp.toPx()
            },
        ) {
            AnimatedContent(model, transitionSpec = { (scaleIn(spring(.6f, 400f), .55f) + fadeIn(tween(120))) togetherWith (scaleOut(tween(140), 1.25f) + fadeOut(tween(140))) }, contentKey = { it.id to it.sticker?.id }, label = "model") {
                StickerView(it, Modifier.fillMaxSize(), px = 512)
            }
        }
        Box(Modifier.fillMaxSize(), Alignment.Center) { content() }
    }
}
