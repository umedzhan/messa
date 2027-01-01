package uz.messa.app.ui

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigationevent.NavigationEvent

/**
 * Sahifa o'zi bosilgan element bo'lib ochiladi va yana o'sha elementga yopiladi (Material "container transform", Gmail'dagi kabi):
 * ro'yxatdagi qator kattalashib chatga, kichik pleyer esa katta pleyerga aylanadi.
 *
 * Element [landingSpot] bilan, sahifa bilan umumiy qismi (rasm, muqova) [landingPart] bilan belgilanadi. Parvoz paytida element va
 * umumiy qismlar o'z joyida chizilmaydi - ularni uchayotgan sahifa chizadi, shuning uchun hech narsa ikkita bo'lib ko'rinmaydi.
 */
object Landing {
    internal enum class Kind { Open, Close, Back }

    /** Hozirgi parvoz: qaysi sahifa va qanday. NavDisplay o'tish turini tanlaganda yoziladi, sahifa boshida bir marta o'qiydi. */
    internal class Mode(val key: String, val kind: Kind, val edge: Int = NavigationEvent.EDGE_NONE)

    internal var mode: Mode? = null
    /** Barmoq hali ekranda (orqaga surish davom etyapti). */
    internal var finger: () -> Boolean = { false }
    internal val nodes = ArrayList<FlyNode>()
    /** Oxirgi chizilgan holat (testlar uchun). */
    internal var drawn = 0f
    internal var down = 0f

    const val OPEN_MS = 400
    const val CLOSE_MS = 380
    const val BACK_MS = 620
    internal val Ease = CubicBezierEasing(.35f, 0f, .1f, 1f)

    fun chat(id: Long) = "chat$id"
    fun post(chatId: Long, messageId: Long) = "post${chatId}_$messageId"
    fun topic(chatId: Long, topicId: Int) = "topic${chatId}_$topicId"
    const val PLAYER = "player"

    /** Sahifa qaysi elementlardan ochilgan bo'lishi mumkin, aniqrog'i birinchi. Bo'sh - bu sahifa uchmaydi. */
    internal fun keys(r: Route?): List<String> = when (r) {
        is Route.Chat -> listOfNotNull(if (r.messageId != 0L) post(r.chatId, r.messageId) else null, if (r.topicId != 0) topic(r.chatId, r.topicId) else chat(r.chatId))
        is Route.Topics -> listOf(chat(r.chatId))
        Route.Player -> listOf(PLAYER)
        else -> emptyList()
    }

    internal fun spot(keys: List<String>): FlyNode? = keys.firstNotNullOfOrNull { k -> nodes.lastOrNull { it.key == k && it.part == null && it.visible() } }

    /** Sahifaning bir lahzadagi shakli: ekrandagi to'rtburchak, burchak, elementga aylanish darajasi [down] va umumiy tiniqlik. */
    internal class Frame(val rect: Rect, val corner: Float, val down: Float, val alpha: Float)

    /** [t]: 0 - to'liq ochiq, 1 - element. [held]: barmoq qo'yib yuborilgan nuqta - ungacha sahifa barmoqqa ergashadi, keyin elementga aylanadi. */
    internal fun frame(t: Float, held: Float, size: Size, spot: Rect?, spotCorner: Float, mode: Mode, dp: Float): Frame {
        val w = size.width; val h = size.height
        var from = Rect(0f, 0f, w, h); var peek = 0f; var down = t.coerceIn(0f, 1f)
        if (mode.kind == Kind.Back) {
            val p = minOf(t, held).coerceIn(0f, 1f)
            peek = 1f - (1f - (p / .6f).coerceAtMost(1f)).let { it * it }
            down = Ease.transform(((t - held) / (1f - held).coerceAtLeast(.01f)).coerceIn(0f, 1f))
            val k = 1f - .1f * peek; val x = (w - w * k) / 2; val y = (h - h * k) / 2
            val dx = when (mode.edge) { NavigationEvent.EDGE_LEFT -> w * .05f * peek; NavigationEvent.EDGE_RIGHT -> -w * .05f * peek; else -> 0f }
            // Pastga tortilganda sahifa barmoq ostida yuradi
            val dy = if (mode.edge == NavigationEvent.EDGE_NONE) p * h else 0f
            from = if (dy > 0f) Rect(x, dy, x + w * k, dy + h * k) else Rect(x + dx, y, x + dx + w * k, y + h * k)
        }
        val round = 32f * dp * maxOf(peek, (down * 8f).coerceAtMost(1f))
        if (spot != null) return Frame(lerp(from, spot, down), lerp(round, spotCorner, down), down, 1f)
        // Elementi ekranda yo'q: shu joyning o'zida kichrayib so'nadi
        val k = 1f - .15f * down
        return Frame(Rect(from.center.x - from.width * k / 2, from.center.y - from.height * k / 2, from.center.x + from.width * k / 2, from.center.y + from.height * k / 2), round, 0f, 1f - down)
    }
}

/** Element yoki umumiy qism: o'z joyini biladi, tasvirini qatlamga yozib turadi; uchayotganda o'z joyida chizilmaydi. */
internal class FlyNode(var key: String, var part: String?, var page: Boolean, var color: Color, var corner: Dp) : Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode {
    var at: LayoutCoordinates? = null
    var layer: GraphicsLayer? = null
    var hidden = false
        set(v) { if (field != v) { field = v; if (isAttached) invalidateDraw() } }

    override fun onAttach() { layer = requireGraphicsContext().createGraphicsLayer(); Landing.nodes += this }
    override fun onDetach() { Landing.nodes -= this; layer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }; layer = null; at = null; hidden = false }
    override fun onPlaced(coordinates: LayoutCoordinates) { at = coordinates }
    override fun ContentDrawScope.draw() {
        val l = layer ?: return drawContent()
        l.record { this@draw.drawContent() }
        if (!hidden) { l.alpha = 1f; drawLayer(l) }
    }

    fun visible() = at?.let { it.isAttached && it.boundsInRoot().let { r -> r.width > 1f && r.height > 1f } } == true
    /** Ota elementlar qirqmagan to'liq joyi. */
    fun full(): Rect = at!!.let { it.findRootCoordinates().localBoundingBoxOf(it, false) }
}

private data class FlyElement(val key: String, val part: String?, val page: Boolean, val color: Color, val corner: Dp) : ModifierNodeElement<FlyNode>() {
    override fun create() = FlyNode(key, part, page, color, corner)
    override fun update(node: FlyNode) { node.key = key; node.part = part; node.page = page; node.color = color; node.corner = corner }
    override fun InspectorInfo.inspectableProperties() { name = "landing"; properties["key"] = key; properties["part"] = part }
}

/** Shu element [key] li sahifaga aylanadi; [color] va [corner] - uning foni va burchagi. */
fun Modifier.landingSpot(key: String, color: Color, corner: Dp): Modifier = this then FlyElement(key, null, false, color, corner)

/** Elementda ham, sahifada ham bor qism ([page] - sahifadagisi): biridan ikkinchisiga uchib o'tadi. */
fun Modifier.landingPart(key: String, part: String, page: Boolean = false): Modifier = this then FlyElement(key, part, page, Color.Unspecified, 0.dp)

/** Sahifaning ko'rinadigan bo'lagi: [top] dan boshlab [height] balandlikda. */
private class Window(val top: Float, val height: Float, val corner: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) = Outline.Rounded(RoundRect(0f, top, size.width, top + height, CornerRadius(corner)))
}

/** Shu darajada sahifa qator bilan bir piksel aniqlikda ustma-ust tushgan bo'ladi. */
private const val LANDED = .9985f

/** Bitta sahifaning parvozi. */
private class Flight(val keys: List<String>) {
    var active by mutableStateOf(false)
    var mode: Landing.Mode? = null
    private var first = true
    private var leaving = false
    private var held = 0f
    /** Oldingi kadrdagi tushish darajasi. */
    private var last = 0f
    private var spot: FlyNode? = null
    private var spotRect: Rect? = null
    private var searching = true
    private var parts = emptyList<Pair<FlyNode, FlyNode>>()
    var outer: LayoutCoordinates? = null
    var inner: LayoutCoordinates? = null

    /** O'tish turi boshida bir marta olinadi: keyin barmoq qo'yib yuborilsa ham, bekor qilinsa ham o'zgarmaydi. */
    fun latch(from: EnterExitState, to: EnterExitState) {
        val out = to == EnterExitState.PostExit
        if (first && from == EnterExitState.PreEnter || out && !leaving) {
            mode = Landing.mode?.takeIf { it.key == keys.firstOrNull() }
            held = 0f; last = 0f; landed = false; searching = true; active = mode != null
        }
        first = false; leaving = out
    }

    /** Parvoz tugadi: hamma narsa o'z joyida chiziladi. */
    fun land() { show(); spot = null; spotRect = null; active = false }
    private fun show() { spot?.hidden = false; parts.forEach { (a, b) -> a.hidden = false; b.hidden = false }; parts = emptyList() }
    private var landed = false

    fun frame(t: Float, size: Size, dp: Float): Landing.Frame {
        val m = mode!!
        if (m.kind == Landing.Kind.Back && Landing.finger()) held = t
        find(if (m.kind == Landing.Kind.Open) 1f - t else t - held)
        // Joyiga yetdi: asl qator sahifa olib tashlanishidan OLDIN ko'rsatiladi, aks holda bir kadr bo'sh joy miltillaydi
        if (!landed && m.kind != Landing.Kind.Open && last > LANDED) { show(); landed = true }
        val shift = outer?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
        spot?.at?.takeIf { it.isAttached }?.boundsInRoot()?.takeIf { it.height > 1f }?.let { spotRect = it.translate(-shift) }
        return Landing.frame(t, held, size, spotRect, (spot?.corner?.value ?: 16f) * dp, m, dp).also { Landing.drawn = t; Landing.down = it.down; last = it.down }
    }

    /** Element ro'yxat bilan birga paydo bo'ladi; parvoz boshlanib ketgandan keyin qidirilmaydi, aks holda harakat sakraydi. */
    private fun find(gone: Float) {
        if (spot?.visible() != true) {
            if (spot != null) { show(); spot = null }
            if (searching) spot = Landing.spot(keys)?.also { it.hidden = true }
        }
        if (gone > .08f) searching = false
        val s = spot ?: return
        if (landed) return
        val box = s.full()
        val now = Landing.nodes.filter { it.page && it.part != null && it.key == keys.last() && it.visible() }.mapNotNull { p ->
            Landing.nodes.lastOrNull { !it.page && it.part == p.part && it.key == s.key && it.visible() && box.contains(it.full().center) }?.let { p to it }
        }
        if (now != parts) { parts.forEach { (a, b) -> a.hidden = false; b.hidden = false }; parts = now; now.forEach { (a, b) -> a.hidden = true; b.hidden = true } }
    }

    fun fill(surface: Color, f: Landing.Frame) = spot?.let { lerp(surface, it.color, f.down) } ?: surface

    /** Karta qator balandligiga yetay deganda foni yo'qoladi va qatorning o'z burchaklari ochiladi: oxirida shakl birdan almashmaydi. */
    fun card(f: Landing.Frame): Float {
        val seen = spotRect ?: return 1f
        return ((f.rect.height / (seen.height * f.rect.width / seen.width) - 1f) / .3f).coerceIn(0f, 1f)
    }

    /** Qatorning o'zi va umumiy qismlar sahifa ustida, u bilan birga harakatlanadi. */
    fun DrawScope.over(f: Landing.Frame, top: Float) {
        val s = spot ?: return
        val root = s.takeIf { it.visible() } ?: return
        val full = root.full(); val seen = spotRect ?: return
        val shift = outer?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
        val k = f.rect.width / seen.width
        // Qator qisman yashiringan bo'lsa ham o'z joyiga to'g'ri tushadi
        val x = f.rect.left + (full.left - shift.x - seen.left) * k; val y = f.rect.top + (full.top - shift.y - seen.top) * k
        val row = ((f.down - .45f) / .4f).coerceIn(0f, 1f)
        if (row > 0f) clipPath(Path().apply { addRoundRect(RoundRect(f.rect, CornerRadius(f.corner * card(f)))) }) { put(root, Rect(x, y, x + full.width * k, y + full.height * k), row) }
        val page = inner?.takeIf { it.isAttached } ?: return
        val pk = f.rect.width / size.width
        val mix = ((f.down - .5f) / .4f).coerceIn(0f, 1f)
        for ((a, b) in parts) {
            val r = page.localBoundingBoxOf(a.at ?: continue, false); val q = b.full()
            val open = Rect(f.rect.left + r.left * pk, f.rect.top + (r.top - top) * pk, f.rect.left + r.right * pk, f.rect.top + (r.bottom - top) * pk)
            val closed = Rect(x + (q.left - full.left) * k, y + (q.top - full.top) * k, x + (q.right - full.left) * k, y + (q.bottom - full.top) * k)
            val at = lerp(open, closed, f.down)
            put(a, at, 1f - (mix * 2f - 1f).coerceIn(0f, 1f)); put(b, at, (mix * 2f).coerceAtMost(1f))
        }
    }

    private fun DrawScope.put(n: FlyNode, to: Rect, alpha: Float) {
        val l = n.layer ?: return
        if (alpha <= 0f || l.isReleased || l.size.width == 0 || l.size.height == 0) return
        l.alpha = alpha
        withTransform({ translate(to.left, to.top); scale(to.width / l.size.width, to.height / l.size.height, Offset.Zero) }) { drawLayer(l) }
    }
}

/** Har bir ekran shu qobiqda: elementidan ochilib unga yopiladi, qolganlari yopilayotganda burchaklari yumaloqlanadi. */
@Composable
internal fun NavPage(route: Route, content: @Composable () -> Unit) {
    val tr = LocalNavAnimatedContentScope.current.transition
    val page = remember(route) { Flight(Landing.keys(route)) }
    val from = tr.currentState; val to = tr.targetState
    page.latch(from, to)
    // Ostidagi sahifa (ro'yxat) parvoz paytida qimirlamaydi
    val still = remember(to) { Landing.mode != null }
    val radius by tr.animateDp({ if (still) snap() else spring() }, "corner") { if (it == EnterExitState.PostExit && !still) 32.dp else 0.dp }
    val t = tr.animateFloat({
        when (page.mode?.kind) { null -> snap(); Landing.Kind.Open -> tween(Landing.OPEN_MS, easing = Landing.Ease); Landing.Kind.Close -> tween(Landing.CLOSE_MS, easing = Landing.Ease); Landing.Kind.Back -> tween(Landing.BACK_MS, easing = LinearEasing) }
    }, "landing") { if (it == EnterExitState.Visible || page.mode == null) 0f else 1f }
    // Holatning o'zi emas, chizilayotgan qiymat hal qiladi: surish bekor qilinganda o'tish "tugadi" deb xabar bermaydi
    val open by remember(t) { derivedStateOf { t.value == 0f } }
    val idle = to == EnterExitState.Visible && open
    // Chizishdan oldin ishlaydi: qism shu kadrning o'zida joyiga qaytadi, miltillamaydi
    DisposableEffect(page, idle) { if (idle) page.land(); onDispose { } }
    DisposableEffect(page) { onDispose { page.land() } }
    val surface = MaterialTheme.colorScheme.surface
    val bar = WindowInsets.statusBars
    val player = page.keys.firstOrNull() == Landing.PLAYER
    /** Chatning sarlavhasi qatorga to'g'ri kelishi uchun holat satri balandligi kesiladi. */
    fun top(f: Landing.Frame, d: Density) = if (player) 0f else f.down * bar.getTop(d)
    fun GraphicsLayerScope.place(f: Landing.Frame) {
        val k = f.rect.width / size.width; val cut = top(f, this)
        transformOrigin = TransformOrigin(0f, 0f); scaleX = k; scaleY = k
        translationX = f.rect.left; translationY = f.rect.top - cut * k
        shape = Window(cut, f.rect.height / k, f.corner / k); clip = true
    }
    Box(
        Modifier.fillMaxSize().onPlaced { page.outer = it }.drawWithContent {
            if (!page.active) { drawContent(); return@drawWithContent }
            val f = page.frame(t.value, size, density)
            drawRect(Color.Black, alpha = .3f * (1f - f.down) * f.alpha)
            drawContent()
            with(page) { over(f, top(f, this@drawWithContent)) }
        },
    ) {
        if (page.keys.isNotEmpty()) Box(
            Modifier.fillMaxSize().graphicsLayer {
                if (!page.active) { alpha = 0f; return@graphicsLayer }
                val f = page.frame(t.value, size, density)
                place(f); alpha = f.alpha; shadowElevation = if (f.alpha < 1f) 0f else 10.dp.toPx() * (1f - f.down) * (t.value * 10f).coerceAtMost(1f) * page.card(f)
            }.drawBehind { if (page.active) { val f = page.frame(t.value, size, density); drawRect(page.fill(surface, f), alpha = page.card(f)) } },
        )
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                if (page.active) { val f = page.frame(t.value, size, density); place(f); alpha = f.alpha * (1f - ((f.down - .2f) / .4f).coerceIn(0f, 1f)) }
                else if (radius > 0.dp) { clip = true; shape = RoundedCornerShape(radius) }
            }.onPlaced { page.inner = it },
        ) { content() }
    }
}
