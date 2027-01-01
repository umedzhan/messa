package uz.messa.app.ui.chats

import uz.messa.app.i18n.t
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import kotlin.math.roundToInt
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.ripple
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.abs
import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import uz.messa.app.ui.theme.LocalSettings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.common.BackButton
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.contacts.ContactsScreen
import uz.messa.app.ui.settings.SettingsScreen

private class Tab(val title: String, val icon: Int, val filled: Int)
/** Chatlar - asosiy bo'lim: ilova shundan ochiladi va "orqaga" shunga qaytaradi. */
private const val HOME = 1
private val tabs get() = listOf(
    Tab(t(R.string.news), R.drawable.ic_news, R.drawable.ic_news_fill), Tab(t(R.string.chats), R.drawable.ic_chat, R.drawable.ic_chat_fill), Tab(t(R.string.contacts), R.drawable.ic_contacts, R.drawable.ic_contacts_fill), Tab(t(R.string.settings), R.drawable.ic_settings, R.drawable.ic_settings_fill),
)

@Composable
fun HomeScreen(wide: Boolean) {
    var tab by rememberSaveable { mutableIntStateOf(HOME) }
    val back = remember { TabBack() }
    val scope = rememberCoroutineScope()
    fun pick(i: Int) { back.stop(); if (i != tab) { back.from = if (i > tab) 1 else -1; tab = i; scope.launch(back.fresh()) { back.enter() } } }
    // Boshqa bo'limdan orqaga: panelda uning belgisi asta so'nib Chatlarniki yonadi, sahifalar esa yonma-yon suriladi
    PredictiveBackHandler(tab != HOME) { events ->
        val from = tab
        back.start()
        try {
            events.collect { back.progress = it.progress }
            back.leaving = from; tab = HOME
            scope.launch(back.fresh()) { back.finish(1f) }
        } catch (e: CancellationException) {
            scope.launch(back.fresh()) { back.finish(0f) }
            throw e
        }
    }
    val unread by LocalContext.current.messa.store.unread.collectAsState()
    val n = unread["main"] ?: 0
    val icon: @Composable (Int, Boolean) -> Unit = { i, sel ->
        BadgedBox({ if (i == HOME && n > 0) Badge { Text(Fmt.count(n)) } }) { Ic(if (sel) tabs[i].filled else tabs[i].icon) }
    }
    if (wide) Row(Modifier.fillMaxSize()) {
        val rail = rememberWideNavigationRailState()
        WideNavigationRail(
            state = rail, arrangement = Arrangement.Center,
            header = { IcButton(if (rail.targetValue == WideNavigationRailValue.Expanded) R.drawable.ic_close else R.drawable.ic_more_vert, t(R.string.menu), Modifier.padding(start = 24.dp)) { scope.launch { if (rail.targetValue == WideNavigationRailValue.Expanded) rail.collapse() else rail.expand() } } },
        ) {
            tabs.forEachIndexed { i, t -> WideNavigationRailItem(tab == i, { pick(i) }, { icon(i, tab == i) }, { Text(t.title) }, rail.targetValue == WideNavigationRailValue.Expanded) }
        }
        Box(Modifier.weight(1f)) { Tabs(tab, back, PaddingValues()) }
    } else if (LocalSettings.current.floatingBar) Box(Modifier.fillMaxSize()) {
        // Tarkib panel ostidan o'tadi; ro'yxatlar oxirida panel bo'yicha joy qoladi
        val below = maxOf(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(), FloatingToolbarDefaults.ScreenOffset)
        var selecting by remember { mutableStateOf(false) }
        // Chat tanlanganda amallar paneli shu panel o'rniga chiqadi: ikkita suzuvchi panel ustma-ust turmaydi
        Tabs(tab, back, PaddingValues(bottom = below + BAR + 8.dp), below - 16.dp) { selecting = it }
        // Panel atrofidagi yozuvlar chalg'itmasligi uchun pastga qarab fon rangiga o'tadi
        val fog = MaterialTheme.colorScheme.surface
        AnimatedVisibility(!selecting, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) { Box(Modifier.fillMaxWidth().height(below + BAR * .75f).background(Brush.verticalGradient(listOf(fog.copy(alpha = 0f), fog)))) }
        AnimatedVisibility(
            !selecting, Modifier.align(Alignment.BottomCenter).padding(bottom = below),
            enter = fadeIn() + scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec(), .6f), exit = fadeOut() + scaleOut(MaterialTheme.motionScheme.fastSpatialSpec(), .6f),
        ) {
            HorizontalFloatingToolbar(true, Modifier.testTag("floating_bar"), expandedShadowElevation = 6.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { ToolbarItems(tab, back, n, ::pick) }
            }
        }
    } else Scaffold(
        bottomBar = { ShortNavigationBar { BarItems(tab, back, n, ::pick) } },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    ) { Tabs(tab, back, it) }
}

/** Panel balandligi: ShortNavigationBar'niki ham, suzuvchi paneldagi ham (M3) shu. */
private val BAR = 64.dp
/** Barmoq tezligini davom ettirib, oxirida yumshoq to'xtaydi (M3 "emphasized decelerate"). */
private val Glide = CubicBezierEasing(.05f, .7f, .1f, 1f)

/** Bo'limdan Chatlarga qaytish jarayoni: [progress] barmoq bilan, qo'yib yuborilgach animatsiya bilan yuradi. */
@Stable
private class TabBack {
    var progress by mutableFloatStateOf(0f)
    /** Orqaga surilyapti: Chatlar ostida ko'rinib turibdi. */
    var open by mutableStateOf(false)
    /** Qo'yib yuborilgandan keyin chiqib ketayotgan bo'lim. */
    var leaving by mutableStateOf<Int?>(null)
    /** Paneldan bosilganda yangi sahifa qaysi tomondan kiradi: o'ngdagi bo'lim - o'ngdan (1), chapdagi - chapdan (-1). */
    var from by mutableIntStateOf(1)
    /** Paneldan bosib o'tilgan sahifaning paydo bo'lishi. */
    var shown by mutableFloatStateOf(1f)
    val active get() = open || leaving != null
    private var job = Job()

    /** Oldingi animatsiyani to'xtatib, yangisi uchun joy beradi. */
    fun fresh(): Job { job.cancel(); return Job().also { job = it } }
    private fun reset(opened: Boolean) { leaving = null; progress = 0f; shown = 1f; open = opened }
    fun start() { fresh(); reset(true) }
    fun stop() { fresh(); reset(false) }
    suspend fun enter() { animate(0f, 1f, animationSpec = tween(300, easing = Glide)) { v, _ -> shown = v } }
    suspend fun finish(to: Float) {
        val left = abs(to - progress)
        animate(progress, to, animationSpec = tween((460 * left).toInt().coerceIn(200, 460), easing = Glide)) { v, _ -> progress = v }
        reset(false)
    }

    /** Paneldagi [i] belgisining yonish darajasi; yarim yo'ldayoq to'liq almashib bo'ladi. */
    fun light(i: Int, tab: Int): Float {
        val p = (progress * 1.6f).coerceAtMost(1f)
        return when (i) { leaving ?: tab -> 1f - p; HOME -> p; else -> 0f }
    }
}

/** Pastki panel belgilari. Material'niki faqat tanlandi/tanlanmadi holatini biladi, bu yerda esa belgi barmoq bilan birga asta so'nadi va yonadi. */
@Composable
private fun BarItems(tab: Int, back: TabBack, unread: Int, pick: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    tabs.forEachIndexed { i, item ->
        val light = rememberLight(i, tab, back, MaterialTheme.motionScheme.defaultEffectsSpec())
        val source = remember { MutableInteractionSource() }
        Column(
            Modifier.fillMaxWidth().height(BAR).selectable(i == tab, source, null, role = Role.Tab) { pick(i) },
            Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(56.dp, 32.dp), Alignment.Center) {
                Box(Modifier.fillMaxSize().graphicsLayer { val l = light(); alpha = l; scaleX = .5f + .5f * l }.background(c.secondaryContainer, CircleShape))
                Box(Modifier.fillMaxSize().clip(CircleShape).indication(source, ripple()))
                BadgedBox({ if (i == HOME && unread > 0) Badge { Text(Fmt.count(unread)) } }) {
                    Ic(item.icon, null, Modifier.graphicsLayer { alpha = 1f - light() }, c.onSurfaceVariant)
                    Ic(item.filled, null, Modifier.graphicsLayer { alpha = light() }, c.onSecondaryContainer)
                }
            }
            BasicText(item.title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = { lerp(c.onSurfaceVariant, c.secondary, light()) })
        }
    }
}

/** Belgining yonish darajasi: surish paytida uni barmoq boshqaradi, bosilganda - animatsiya. */
@Composable
private fun rememberLight(i: Int, tab: Int, back: TabBack, spec: FiniteAnimationSpec<Float>): () -> Float {
    // Surish tugagach sakramasligi uchun bu qiymat surish davomida darhol joyiga qo'yiladi
    val tapped by animateFloatAsState(if (i == tab) 1f else 0f, if (back.active) snap() else spec, label = "tab")
    return { if (back.active) back.light(i, tab) else tapped }
}

/** Suzuvchi panel (M3 Expressive floating toolbar) belgilari: tanlangani yozuvi bilan kengayadi, bosilganda burchagi o'zgaradi. */
@Composable
private fun ToolbarItems(tab: Int, back: TabBack, unread: Int, pick: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    val room = (LocalConfiguration.current.screenWidthDp - 268).coerceIn(56, 160).dp
    tabs.forEachIndexed { i, item ->
        val light = rememberLight(i, tab, back, MaterialTheme.motionScheme.fastSpatialSpec())
        val source = remember { MutableInteractionSource() }
        val pressed by source.collectIsPressedAsState()
        val corner by animateDpAsState(if (pressed) 12.dp else 24.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "corner")
        Box(Modifier.height(48.dp).clip(RoundedCornerShape(corner)).selectable(i == tab, source, ripple(), role = Role.Tab) { pick(i) }, Alignment.Center) {
            Box(Modifier.matchParentSize().graphicsLayer { alpha = light().coerceIn(0f, 1f) }.background(c.secondaryContainer))
            Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                BadgedBox({ if (i == HOME && unread > 0) Badge { Text(Fmt.count(unread)) } }) {
                    Ic(item.icon, null, Modifier.graphicsLayer { alpha = 1f - light().coerceIn(0f, 1f) }, c.onSurfaceVariant)
                    Ic(item.filled, null, Modifier.graphicsLayer { alpha = light().coerceIn(0f, 1f) }, c.onSecondaryContainer)
                }
                // Yozuv eni yonish darajasiga bog'liq: biri yig'ilganda ikkinchisi ochiladi
                Text(
                    item.title,
                    Modifier.graphicsLayer { alpha = ((light() - .35f) / .65f).coerceIn(0f, 1f); clip = true }.layout { m, k ->
                        val pl = m.measure(k.copy(minWidth = 0, maxWidth = room.roundToPx()))
                        layout(((pl.width + 12.dp.roundToPx()) * light().coerceAtLeast(0f)).roundToInt(), pl.height) { pl.place(8.dp.roundToPx(), 0) }
                    },
                    color = c.onSecondaryContainer, style = MaterialTheme.typography.labelLargeEmphasized, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun Tabs(tab: Int, back: TabBack, pad: PaddingValues, actions: Dp = pad.calculateBottomPadding(), selecting: (Boolean) -> Unit = {}) {
    val holder = rememberSaveableStateHolder()
    val top = back.leaving ?: tab
    Box(Modifier.fillMaxSize()) {
        // Chatlar doim pastda: surish boshlanganda qo'shiladi, tugaganda qayta yaratilmay o'z joyida qoladi
        (if (top != HOME && back.active) listOf(HOME, top) else listOf(top)).forEach { i ->
            key(i) {
                Box(Modifier.fillMaxSize().graphicsLayer {
                    if (back.active) {
                        // Paneldagi tartib bo'yicha: Kontaktlar va Sozlamalar o'ngga ketib, Chatlar chapdan kiradi; Yangiliklarda aksincha
                        val p = back.progress; val w = (size.width + 16.dp.toPx()) * if (top > HOME) 1 else -1
                        translationX = if (i == HOME) -w * (1f - p) else w * p
                    } else if (back.shown < 1f) { alpha = back.shown; translationX = back.from * 56.dp.toPx() * (1f - back.shown) }
                }) { TabBody(i, holder, pad, actions, selecting) }
            }
        }
    }
}

@Composable
private fun TabBody(tab: Int, holder: SaveableStateHolder, pad: PaddingValues, actions: Dp, selecting: (Boolean) -> Unit) {
    holder.SaveableStateProvider(tab) {
        when (tab) { HOME -> ChatsScreen(pad, actions, selecting); 0 -> uz.messa.app.ui.news.NewsScreen(pad); 2 -> ContactsScreen(pad); else -> SettingsScreen(pad) }
    }
}

@Composable
fun ArchiveScreen() {
    val m = viewModel(key = "archive") { ChatListModel(true) }
    val rows by m.rows.collectAsState()
    val nav = LocalNav.current
    val sb = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            Modifier.nestedScroll(sb.nestedScrollConnection),
            topBar = { LargeFlexibleTopAppBar({ uz.messa.app.ui.common.BigTitle(t(R.string.archive)) }, subtitle = { Text(t(R.string.x_chats, rows?.size ?: 0)) }, navigationIcon = { BackButton { nav.back() } }, scrollBehavior = sb) },
        ) { p -> Box(Modifier.padding(top = p.calculateTopPadding())) { ChatList(m, rows, PaddingValues(bottom = 104.dp, top = 8.dp)) } }
        SelectionToolbar(m, true, Modifier.align(Alignment.BottomCenter))
    }
}
