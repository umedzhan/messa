package uz.messa.app.ui

import androidx.compose.animation.slideIn
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.nestedscroll.nestedScroll
import uz.messa.app.i18n.t
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import kotlin.math.abs
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.scene.NavigationBackHandler
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.rememberNavigationEventState
import androidx.navigation3.scene.rememberSceneState
import androidx.navigationevent.NavigationEvent
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import uz.messa.app.R
import uz.messa.app.ui.chat.ChatScreen
import uz.messa.app.ui.chats.ArchiveScreen
import uz.messa.app.ui.chats.HomeScreen
import uz.messa.app.ui.common.EmptyState
import uz.messa.app.ui.contacts.ForwardScreen
import uz.messa.app.ui.contacts.NewGroupScreen
import uz.messa.app.ui.contacts.PickContactScreen
import uz.messa.app.ui.contacts.ShareTextScreen
import uz.messa.app.ui.forum.TopicsScreen
import uz.messa.app.ui.media.FileViewScreen
import uz.messa.app.ui.media.MediaScreen
import uz.messa.app.ui.media.MusicScreen
import uz.messa.app.ui.media.PlayerScreen
import uz.messa.app.ui.profile.MyProfileScreen
import uz.messa.app.ui.profile.ProfileScreen
import uz.messa.app.ui.rich.RichEditorScreen
import uz.messa.app.ui.settings.AboutScreen
import uz.messa.app.ui.settings.AppearanceScreen
import uz.messa.app.ui.settings.BlockedScreen
import uz.messa.app.ui.settings.DevicesScreen
import uz.messa.app.ui.settings.EditProfileScreen
import uz.messa.app.ui.settings.NotificationsScreen
import uz.messa.app.ui.settings.PrivacyScreen
import uz.messa.app.ui.settings.StorageScreen
import uz.messa.app.ui.stories.StoryArchiveScreen
import uz.messa.app.ui.stories.StoryPostScreen
import uz.messa.app.ui.stories.StoryViewer

@Composable
fun MessaNav(nav: NavModel) {
    val wide = LocalConfiguration.current.screenWidthDp >= 840
    val strategy = rememberListDetailSceneStrategy<Route>()
    val motion = MaterialTheme.motionScheme
    fun push() = ContentTransform(
        slideInHorizontally(motion.defaultSpatialSpec()) { it / 4 } + fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), .94f),
        slideOutHorizontally(motion.defaultSpatialSpec()) { -it / 6 } + fadeOut(motion.fastEffectsSpec()),
    )
    fun pop() = ContentTransform(
        slideInHorizontally(motion.defaultSpatialSpec()) { -it / 6 } + fadeIn(motion.defaultEffectsSpec()),
        slideOutHorizontally(motion.defaultSpatialSpec()) { it / 4 } + fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.defaultSpatialSpec(), .94f),
    )
    // Android standarti: surilayotganda ekran 90% gacha kichrayib, yumaloq burchak bilan chetga ozgina siljiydi;
    // qo'yib yuborilganda (fraction -> 1) to'liq chiqib ketadi. Kadrlar barmoq jarayoniga chiziqli bog'langan.
    val width = LocalWindowInfo.current.containerSize.width
    fun predictive(edge: Int): ContentTransform {
        val dir = if (edge == NavigationEvent.EDGE_RIGHT) -1 else 1
        val peek = (width * .06f).toInt() * dir
        return ContentTransform(
            targetContentEnter = fadeIn(keyframes { durationMillis = PREDICTIVE_MS; .75f at 0 using LinearEasing; 1f at HOLD_MS }, .75f),
            initialContentExit = scaleOut(keyframes { durationMillis = PREDICTIVE_MS; 1f at 0 using LinearEasing; .9f at HOLD_MS using LinearEasing; .9f at PREDICTIVE_MS }, .9f) +
                slideOut(keyframes { durationMillis = PREDICTIVE_MS; IntOffset.Zero at 0 using LinearEasing; IntOffset(peek, 0) at HOLD_MS using FastOutSlowInEasing; IntOffset(width * dir, 0) at PREDICTIVE_MS }) { IntOffset(width * dir, 0) },
            targetContentZIndex = -1f, sizeTransform = null,
        )
    }
    // Elementidan ochilish va unga yopilish: harakatni NavPage chizadi, bu yerda ikkala sahifa oxirigacha ekranda saqlanadi
    fun flight(ms: Int, z: Float) = ContentTransform(
        targetContentEnter = fadeIn(keyframes { durationMillis = ms; 1f at 0 }, 1f),
        // Oxirgi kadrda ham ko'rinib turadi (0 emas): sahifa o'chib, qator hali chizilmagan bo'sh kadr bo'lmaydi
        initialContentExit = fadeOut(keyframes { durationMillis = ms; 1f at 0 using LinearEasing; 1f at ms - 1 }, .999f),
        targetContentZIndex = z, sizeTransform = null,
    )
    // Har sahifa uchun bitta obyekt: NavDisplay sahifalarni obyekt bo'yicha solishtiradi. Yangisi yaratilsa, barmoq qo'yib yuborilganda
    // uni boshqa sahifa deb biladi va chiqish animatsiyasi yarmida uzilib qoladi
    val provider = remember(wide) {
        val made = HashMap<Route, NavEntry<Route>>();
        { r: Route -> if (made.size > 40) made.keys.retainAll(nav.stack.toSet()); made.getOrPut(r) { entry(r, wide) } }
    }
    val strategies = remember(strategy) { listOf(strategy) }
    val saveable = rememberSaveableStateHolderNavEntryDecorator<Route>()
    val stores = rememberViewModelStoreNavEntryDecorator<Route>()
    val entries = rememberDecoratedNavEntries(nav.stack, remember(saveable, stores) { listOf(saveable, stores) }, provider)
    val back = remember(nav) { { nav.back() } }
    val scenes = rememberSceneState(entries, strategies, onBack = back)
    val gesture = rememberNavigationEventState(scenes)
    Landing.finger = { gesture.transitionState is androidx.navigationevent.NavigationEventTransitionState.InProgress }
    NavigationBackHandler(scenes, gesture, onBackCompleted = back)
    // Ekran chetidan surish tizimniki (Honor'da fixHonorBack), ichkaridan surish - SwipeBack
    val swipeable = nav.stack.size > 1 && nav.stack.last().let { it !is Route.StoryViewer && it !is Route.Media && it !is Route.FileView && it !is Route.Player && it !is Route.VideoNote && it !is Route.WebApp && it !is Route.Call && it !is Route.ProfilePhotos }
    SwipeBack(swipeable) {
        NavDisplay(
            scenes, gesture,
            transitionSpec = {
                // Elementi ekranda ko'rinib tursa sahifa undan ochiladi
                val keys = if (wide) emptyList() else Landing.keys(targetState.route())
                Landing.mode = if (Landing.spot(keys) != null) Landing.Mode(keys.first(), Landing.Kind.Open) else null
                if (Landing.mode != null) flight(Landing.OPEN_MS, 1f) else push()
            },
            popTransitionSpec = {
                val keys = if (wide) emptyList() else Landing.keys(initialState.route())
                Landing.mode = keys.firstOrNull()?.let { Landing.Mode(it, Landing.Kind.Close) }
                if (keys.isNotEmpty()) flight(Landing.CLOSE_MS, -1f) else pop()
            },
            predictivePopTransitionSpec = { edge ->
                val keys = if (wide) emptyList() else Landing.keys(initialState.route())
                Landing.mode = keys.firstOrNull()?.let { Landing.Mode(it, Landing.Kind.Back, edge) }
                if (keys.isNotEmpty()) flight(Landing.BACK_MS, -1f) else predictive(edge)
            },
        )
    }
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize(), androidx.compose.ui.Alignment.TopCenter) { uz.messa.app.ui.calls.CallReturnPill() }
    uz.messa.app.ui.chat.StickerSetHost()
    // Yangi qo'ng'iroq (kiruvchi yoki chiquvchi) - qo'ng'iroq oynasi ochiladi
    val call by uz.messa.app.MessaApp.instance.calls.state.collectAsState()
    androidx.compose.runtime.LaunchedEffect(call?.call?.id) { if (call != null && call?.call?.state !is org.drinkless.tdlib.TdApi.CallStateDiscarded && nav.stack.lastOrNull() != Route.Call) nav.go(Route.Call) }
}

private const val ROUTE = "route"
private fun Scene<Route>.route() = entries.lastOrNull()?.metadata?.get(ROUTE) as? Route

private const val PREDICTIVE_MS = 750
/** Barmoq shu nuqtagacha (40%) sahifani kichraytiradi, undan keyin sahifa chiqib ketadi. */
private const val HOLD_MS = 300

private fun entry(r: Route, wide: Boolean): NavEntry<Route> {
    val meta: Map<String, Any> = when (r) {
        Route.Home -> ListDetailSceneStrategy.listPane { EmptyState(R.drawable.ic_forum, t(R.string.select_a_chat), t(R.string.open_a_chat_from_the_list_on_the_left)) }
        is Route.Chat, is Route.Topics, Route.Archive, Route.Appearance, Route.Notifications, Route.Privacy, is Route.PrivacyRule, Route.Blocked, Route.Devices, Route.StorageUse, Route.EditProfile, Route.About, Route.Music, Route.MyProfile, Route.ProfileColor, is Route.ManageChat, is Route.ChatPermissions, is Route.ChatMembers, is Route.InviteLinks, is Route.JoinRequests, Route.Folders, is Route.EditFolder, Route.Proxy, Route.Calls -> ListDetailSceneStrategy.detailPane()
        is Route.Profile -> ListDetailSceneStrategy.extraPane()
        else -> emptyMap()
    }
    return NavEntry(r, metadata = meta + (ROUTE to r)) { k -> NavPage(k) {
        when (k) {
            Route.Home -> HomeScreen(wide)
            Route.Archive -> ArchiveScreen()
            is Route.Chat -> uz.messa.app.ui.extra.ChatThemed(k.chatId) { ChatScreen(k) }
            is Route.Topics -> TopicsScreen(k.chatId)
            is Route.Profile -> ProfileScreen(k.chatId)
            is Route.NewGroup -> NewGroupScreen(k.channel)
            is Route.PickContact -> PickContactScreen(k.secret)
            is Route.StoryViewer -> StoryViewer(k.chatId, k.storyIds, k.start)
            is Route.StoryPost -> StoryPostScreen(k.path, k.video)
            is Route.StoryArchive -> StoryArchiveScreen(k.chatId, k.archive)
            is Route.Media -> MediaScreen(k.chatId, k.messageId)
            Route.Player -> PlayerScreen()
            is Route.WebApp -> uz.messa.app.ui.bot.WebAppScreen(k)
            is Route.VideoNote -> uz.messa.app.ui.chat.VideoNoteScreen(k)
            Route.Music -> MusicScreen()
            Route.MyProfile -> MyProfileScreen()
            Route.MyQr -> uz.messa.app.ui.profile.MyQrScreen()
            Route.ProfileColor -> uz.messa.app.ui.profile.ProfileColorScreen()
            is Route.ManageChat -> uz.messa.app.ui.manage.ManageChatScreen(k.chatId)
            is Route.ChatPermissions -> uz.messa.app.ui.manage.ChatPermissionsScreen(k.chatId)
            is Route.ChatMembers -> uz.messa.app.ui.manage.ChatMembersScreen(k.chatId, k.mode)
            is Route.InviteLinks -> uz.messa.app.ui.manage.InviteLinksScreen(k.chatId)
            is Route.JoinRequests -> uz.messa.app.ui.manage.JoinRequestsScreen(k.chatId)
            Route.Folders -> uz.messa.app.ui.settings.FoldersScreen()
            is Route.EditFolder -> uz.messa.app.ui.settings.EditFolderScreen(k.id)
            Route.Proxy -> uz.messa.app.ui.settings.ProxyScreen()
            Route.Call -> uz.messa.app.ui.calls.CallScreen()
            Route.Calls -> uz.messa.app.ui.calls.CallsScreen(androidx.compose.foundation.layout.PaddingValues(), back = true)
            is Route.ProfilePhotos -> uz.messa.app.ui.media.ProfilePhotosScreen(k.chatId)
            is Route.FileView -> FileViewScreen(k.fileId, k.video)
            is Route.RichEditor -> RichEditorScreen(k)
            is Route.Forward -> ForwardScreen(k)
            is Route.ShareText -> ShareTextScreen(k.text)
            Route.Appearance -> AppearanceScreen()
            Route.Notifications -> NotificationsScreen()
            Route.Privacy -> PrivacyScreen()
            is Route.PrivacyRule -> uz.messa.app.ui.settings.PrivacyRuleScreen(k.kind)
            Route.Blocked -> BlockedScreen()
            Route.Devices -> DevicesScreen()
            Route.StorageUse -> StorageScreen()
            Route.EditProfile -> EditProfileScreen()
            Route.About -> AboutScreen()
            Route.Passcode -> uz.messa.app.ui.extra.PasscodeScreen()
            Route.TwoStep -> uz.messa.app.ui.extra.TwoStepScreen()
            Route.AutoDownload -> uz.messa.app.ui.extra.AutoDownloadScreen()
            is Route.Wallpapers -> uz.messa.app.ui.extra.WallpapersScreen(k.chatId)
            is Route.Stats -> uz.messa.app.ui.extra.StatsScreen(k.chatId)
            is Route.Boosts -> uz.messa.app.ui.extra.BoostsScreen(k.chatId)
            Route.Stars -> uz.messa.app.ui.extra.StarsScreen()
            Route.Premium -> uz.messa.app.ui.extra.PremiumScreen()
            Route.Saved -> uz.messa.app.ui.extra.SavedScreen()
            Route.MyStickers -> uz.messa.app.ui.extra.MyStickersScreen()
            Route.Business -> uz.messa.app.ui.extra.BusinessScreen()
            Route.GroupCall -> uz.messa.app.ui.calls.GroupCallScreen()
        }
    } }
}

/**
 * Ekranning istalgan joyidan o'ngga surish (Telegram kabi). Ichki gorizontal scroll'lar birinchi
 * navbatda ishlaydi: ular harakatni egallasa, bu gesture boshlanmaydi.
 */
private class ChildScroll { var horizontal = false; var atEdge = false }

@Composable
private fun SwipeBack(enabled: Boolean, content: @Composable () -> Unit) {
    val owner = LocalNavigationEventDispatcherOwner.current
    val input = remember { DirectNavigationEventInput() }
    DisposableEffect(owner) {
        val d = owner?.navigationEventDispatcher
        d?.addInput(input)
        onDispose { d?.removeInput(input) }
    }
    val on by rememberUpdatedState(enabled)
    // Ichki gorizontal scroll'lar (rasm slaydlari, sovg'alar qatori, LazyRow) nested scroll orqali bildiradi:
    // ular o'zi aylanayotgan bo'lsa gesture ularniki; chetiga yetib qolgan bo'lsa (o'ngga surilmaydi) - orqaga.
    val child = remember { ChildScroll() }
    val connection = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                if (abs(available.x) > abs(available.y)) child.horizontal = true
                return Offset.Zero
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                if (child.horizontal && available.x > 0f && consumed.x == 0f) child.atEdge = true
                return Offset.Zero
            }
        }
    }
    Box(
        Modifier.fillMaxSize()
            .nestedScroll(connection).pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                child.horizontal = false; child.atEdge = false
                if (!on) return@awaitEachGesture
                val slop = viewConfiguration.touchSlop
                var total = Offset.Zero
                // Main bosqich: bolalar avval ko'radi. Gorizontal bola aylanayotgan bo'lsa - unga qoldiramiz;
                // vertikal ro'yxat qiyshiq harakatni egallagan bo'lsa ham harakat ko'proq o'ngga bo'lsa - orqaga.
                while (true) {
                    val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                    if (!ch.pressed) return@awaitEachGesture
                    total += ch.positionChangeIgnoreConsumed()
                    if (child.horizontal && !child.atEdge) return@awaitEachGesture
                    if (abs(total.y) > slop && abs(total.y) > abs(total.x)) return@awaitEachGesture
                    if (total.x < -slop) return@awaitEachGesture
                    if (total.x > slop && total.x > abs(total.y) * 1.2f) { ch.consume(); break }
                }
                val w = size.width.toFloat().coerceAtLeast(1f)
                val tracker = VelocityTracker()
                var x = total.x
                fun event(p: Float, pos: Offset) = NavigationEvent(touchX = pos.x, touchY = pos.y, progress = p, swipeEdge = NavigationEvent.EDGE_LEFT)
                input.backStarted(event(0f, down.position))
                var ok = true
                // Endi Initial bosqichda hammasini egallaymiz: ichki ro'yxat scroll'i to'xtaydi
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val ch = ev.changes.firstOrNull { it.id == down.id }
                    if (ch == null) { ok = false; break }
                    if (!ch.pressed) { ch.consume(); break }
                    x += ch.positionChangeIgnoreConsumed().x
                    ev.changes.forEach { it.consume() }
                    tracker.addPosition(ch.uptimeMillis, ch.position)
                    input.backProgressed(event((x / w).coerceIn(0f, 1f), ch.position))
                }
                val v = tracker.calculateVelocity().x
                val progress = x / w
                if (ok && (progress > .35f || v > 1200f && progress > .05f)) input.backCompleted() else input.backCancelled()
            }
        },
    ) { content() }
}
