package uz.messa.app.ui.profile

import androidx.compose.runtime.collectAsState
import uz.messa.app.i18n.t
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.Store
import uz.messa.app.td.TdException
import uz.messa.app.td.name
import uz.messa.app.td.senderName
import uz.messa.app.td.subtitle
import uz.messa.app.td.title
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.chat.openFile
import uz.messa.app.ui.chats.deleteChat
import uz.messa.app.ui.chats.setMuted
import uz.messa.app.ui.common.AvatarImage
import uz.messa.app.ui.common.BackButton
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SectionTitle
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.common.SenderAvatar
import uz.messa.app.ui.common.TdImage
import uz.messa.app.ui.common.copyText
import uz.messa.app.ui.common.path
import uz.messa.app.ui.common.rememberMorph
import uz.messa.app.ui.common.storeRevision
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.emoji.StatusEmoji
import uz.messa.app.ui.emoji.emojiId
import uz.messa.app.ui.stories.Connected
import uz.messa.app.ui.stories.StoryTile

private data class Info(val bio: String = "", val link: String = "", val members: List<TdApi.ChatMember> = emptyList(), val canMembers: Boolean = false, val blocked: Boolean = false, val bot: Boolean = false, val canCall: Boolean = false, val canVideo: Boolean = false)

@Composable
fun ProfileScreen(chatId: Long) {
    val app = LocalContext.current.messa
    val context = LocalContext.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val rev = storeRevision()
    val chat = app.store.chats[chatId]
    val sb = TopAppBarDefaults.pinnedScrollBehavior()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    // Katta sarlavha (avatar+ism) ko'rinmay qolganda panelda kichik nusxasi chiqadi
    val collapsed by remember { androidx.compose.runtime.derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 400 } }
    var tab by remember { mutableIntStateOf(0) }
    var ask by remember { mutableStateOf(false) }
    var key by remember { mutableStateOf(false) }
    var giftShop by remember { mutableStateOf(false) }
    var avatarActive by remember { mutableStateOf(false) }
    if (chat == null) { LaunchedEffect(Unit) { if (app.td.tryOrNull(TdApi.GetChat(chatId)) == null) nav.back() }; return }
    val user = app.store.user(chat)
    val sg = app.store.supergroup(chat)
    val status = sg?.status ?: (chat.type as? TdApi.ChatTypeBasicGroup)?.let { app.store.basicGroups[it.basicGroupId]?.status }
    val info by produceState(Info(), chatId, status) {
        value = when (val t = chat.type) {
            is TdApi.ChatTypePrivate, is TdApi.ChatTypeSecret -> app.td.tryOrNull(TdApi.GetUserFullInfo(Store.userId(chat)))?.let { Info(it.bio?.text ?: it.botInfo?.description.orEmpty(), blocked = it.blockList != null, bot = it.botInfo != null, canCall = it.canBeCalled, canVideo = it.supportsVideoCalls) }
            is TdApi.ChatTypeBasicGroup -> app.td.tryOrNull(TdApi.GetBasicGroupFullInfo(t.basicGroupId))?.let { Info(it.description, it.inviteLink?.inviteLink.orEmpty(), it.members.toList(), true) }
            is TdApi.ChatTypeSupergroup -> app.td.tryOrNull(TdApi.GetSupergroupFullInfo(t.supergroupId))?.let { f ->
                val m = if (f.canGetMembers) app.td.tryOrNull(TdApi.GetSupergroupMembers(t.supergroupId, TdApi.SupergroupMembersFilterRecent(), 0, 100))?.members?.toList().orEmpty() else emptyList()
                Info(f.description, f.inviteLink?.inviteLink.orEmpty(), m, f.canGetMembers)
            }
            else -> null
        } ?: Info()
    }
    val stories by produceState<List<TdApi.Story>>(emptyList(), chatId) { value = app.td.tryOrNull(TdApi.GetChatPostedToChatPageStories(chatId, 0, 20))?.stories?.toList().orEmpty() }
    val caller = uz.messa.app.ui.calls.rememberCaller()
    val videoCaller = uz.messa.app.ui.calls.rememberCaller(video = true)
    val muted = app.store.isMuted(chat)
    val self = app.store.isSelf(chat)
    val username = (user?.usernames ?: sg?.usernames)?.activeUsernames?.firstOrNull()
    val secret = app.store.secret(chat)
    fun run(f: TdApi.Function<*>, ok: String? = null, after: (TdApi.Object) -> Unit = {}) = scope.launch { try { val r = app.td.send(f); ok?.let { context.toast(it) }; after(r) } catch (e: TdException) { context.toast(e.message.orEmpty()) } }

    val look = if (self) null else (user?.let { userLook(it) } ?: chatLook(chat))
    val onLook = look?.onColor()
    val topInset = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    ProfileScreenBackground(look, topInset + 64.dp + 16.dp + 78.dp, { if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else 5000f }) {
    Scaffold(
        Modifier.nestedScroll(sb.nestedScrollConnection),
        containerColor = if (look != null) Color.Transparent else MaterialTheme.colorScheme.background,
        topBar = {
            val c = MaterialTheme.colorScheme
            TopAppBar(
                {
                    AnimatedVisibility(collapsed, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            uz.messa.app.ui.common.ChatAvatar(if (self) null else chat, 36.dp)
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(app.store.title(chat), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(app.store.subtitle(chat), style = MaterialTheme.typography.labelMedium, color = onLook?.copy(alpha = .8f) ?: c.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                },
                navigationIcon = { BackButton { nav.back() } }, scrollBehavior = sb,
                colors = if (look != null) TopAppBarDefaults.topAppBarColors(containerColor = if (collapsed) look.colors.first() else Color.Transparent, scrolledContainerColor = if (collapsed) look.colors.first() else Color.Transparent, subtitleContentColor = onLook!!.copy(alpha = .8f), navigationIconContentColor = onLook!!, actionIconContentColor = onLook, titleContentColor = onLook)
                    else TopAppBarDefaults.topAppBarColors(containerColor = if (collapsed) c.surfaceContainer else Color.Transparent, scrolledContainerColor = c.surfaceContainer),
            )
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 48.dp)) {
            item("head") {
              Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val shape = rememberMorph(if (user != null) MaterialShapes.Circle else MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf, avatarActive)
                    val rot by animateFloatAsState(if (avatarActive) 90f else 0f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "rot")
                    Box(Modifier.size(156.dp).rotate(rot).clip(shape).clickable { if (!self && chat.photo != null) nav.go(Route.ProfilePhotos(chatId)) else avatarActive = !avatarActive }, Alignment.Center) {
                        AvatarImage(if (self) null else chat.photo?.big, chat.photo?.minithumbnail, chat.title, chat.id, 156.dp, androidx.compose.ui.graphics.RectangleShape, Modifier.rotate(-rot), icon = if (self) R.drawable.ic_bookmark_fill else null)
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(app.store.title(chat), Modifier.weight(1f, false), style = MaterialTheme.typography.headlineMediumEmphasized, textAlign = TextAlign.Center, color = onLook ?: Color.Unspecified)
                        if (!self) (chat.emojiStatus ?: user?.emojiStatus).let { st -> StatusEmoji(st.emojiId(), Modifier.padding(start = 8.dp).size(if (st?.type is TdApi.EmojiStatusTypeUpgradedGift) 44.dp else 32.dp)) }
                    }
                    Text(app.store.subtitle(chat), style = MaterialTheme.typography.bodyLarge, color = onLook?.copy(alpha = .8f) ?: MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(16.dp))
                }
              }
            }
            item("actions") {
                // Asosiylari tugma, qolganlari "Ko'proq" menyusida - 4 tadan ortiq bo'lsa zich bo'lib ketadi
                val canCall = chat.type is TdApi.ChatTypePrivate && !self && user?.type is TdApi.UserTypeRegular && info.canCall
                val main = buildList<Triple<String, Int, () -> Unit>> {
                    add(Triple(t(R.string.write), R.drawable.ic_chat_fill) { if (sg?.isForum == true) nav.go(Route.Topics(chatId)) else nav.openChat(chatId) })
                    if (canCall) add(Triple(t(R.string.call_short), R.drawable.ic_call) { caller(user!!.id) })
                    if (!self) add(Triple(if (muted) t(R.string.unmute_2) else t(R.string.muted), if (muted) R.drawable.ic_notifications else R.drawable.ic_notifications_off) { setMuted(chat, !muted) })
                    if (user == null && !self && (status is TdApi.ChatMemberStatusCreator || status is TdApi.ChatMemberStatusAdministrator)) add(Triple(t(R.string.manage), R.drawable.ic_settings) { nav.go(Route.ManageChat(chatId)) })
                }
                val extra = buildList<Triple<String, Int, () -> Unit>> {
                    if (canCall && info.canVideo) add(Triple(t(R.string.video_call), R.drawable.ic_videocam) { videoCaller(user!!.id) })
                    if (app.store.activeStories[chatId] != null) add(Triple(t(R.string.story_2), R.drawable.ic_amp_stories) { nav.go(Route.StoryViewer(chatId)) })
                    if (user != null && !self && user.type is TdApi.UserTypeRegular) add(Triple(t(R.string.send_gift), R.drawable.ic_stars_2) { giftShop = true })
                    if (chat.type is TdApi.ChatTypePrivate && !self && user?.type is TdApi.UserTypeRegular) add(Triple(t(R.string.secret_chat_action), R.drawable.ic_lock) { run(TdApi.CreateNewSecretChat(user.id)) { (it as? TdApi.Chat)?.let { c -> nav.openChat(c.id) } }; Unit })
                    if (secret != null) add(Triple(t(R.string.key), R.drawable.ic_key) { key = true })
                    if (username != null) add(Triple(t(R.string.copy_link), R.drawable.ic_link) { context.copyText("https://t.me/$username") })
                }
                var more by remember { mutableStateOf(false) }
                val shown = if (extra.size == 1 && main.size < 4) main + extra else main
                val rest = if (shown.size > main.size) emptyList() else extra
                ButtonGroup({}, Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    (shown + if (rest.isNotEmpty()) listOf(Triple(t(R.string.more), R.drawable.ic_more_vert) { more = true }) else emptyList()).forEach { (label, ic, f) ->
                        customItem(
                            {
                                val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                                FilledTonalIconButton(f, IconButtonDefaults.shapes(), Modifier.weight(1f).height(68.dp).animateWidth(src), interactionSource = src) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) { Ic(ic); Text(label, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.labelMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                }
                            },
                            {},
                        )
                    }
                }
                if (rest.isNotEmpty()) Box(Modifier.fillMaxWidth().padding(end = 16.dp), Alignment.TopEnd) {
                    androidx.compose.material3.DropdownMenuPopup(more, { more = false }) {
                        androidx.compose.material3.DropdownMenuGroup(androidx.compose.material3.MenuDefaults.groupShapes()) {
                            rest.forEach { (label, ic, f) -> androidx.compose.material3.DropdownMenuItem({ Text(label) }, { more = false; f() }, leadingIcon = { Ic(ic) }) }
                        }
                    }
                }
            }
            item("info") {
                val rows = buildList {
                    if (user?.phoneNumber?.isNotEmpty() == true) add(Row3("+${user.phoneNumber}", t(R.string.phone), R.drawable.ic_call) { context.copyText("+${user.phoneNumber}") })
                    if (username != null) add(Row3("@$username", t(R.string.username), R.drawable.ic_alternate_email) { context.copyText("@$username") })
                    if (info.bio.isNotEmpty()) add(Row3(info.bio, if (user != null) t(R.string.bio) else t(R.string.description), R.drawable.ic_info) { context.copyText(info.bio) })
                    if (info.link.isNotEmpty() && username == null) add(Row3(info.link, t(R.string.invite_link), R.drawable.ic_link) { context.copyText(info.link) })
                    if (secret != null) add(Row3(t(R.string.end_to_end_encrypted), t(R.string.layer_x_timer_x, secret.layer, Fmt.ttl(chat.messageAutoDeleteTime)), R.drawable.ic_shield) { key = true })
                }
                if (rows.isNotEmpty()) { SectionTitle(t(R.string.info)); SegmentedGroup(rows) }
            }
            if (user != null && user.type is TdApi.UserTypeRegular) item("music") { Column(Modifier.fillMaxWidth()) { uz.messa.app.ui.media.ProfileMusicSection(user.id, self) } }
            // Ulashilganlar: tablar tepada yopishib turadi (Newsfeed'dagi kabi)
            val giftsOn = user != null || sg?.isChannel == true
            val tabs = buildList {
                add(PTab.MEDIA to t(R.string.media)); add(PTab.FILES to t(R.string.file)); add(PTab.MUSIC to t(R.string.music))
                add(PTab.VOICE to t(R.string.sound)); add(PTab.LINKS to t(R.string.link))
                if (stories.isNotEmpty() || self) add(PTab.STORIES to t(R.string.stories))
                if (giftsOn) add(PTab.GIFTS to t(R.string.gift_short))
            }
            val cur = tabs.getOrNull(tab)?.first ?: PTab.MEDIA
            item("sh") { SectionTitle(t(R.string.shared)) }
            stickyHeader("tabs") {
                val bar = look?.colors?.first() ?: MaterialTheme.colorScheme.surfaceContainer
                val bg by androidx.compose.animation.animateColorAsState(if (collapsed) bar else Color.Transparent, label = "tabs")
                // Ro'yxat shaffof sarlavha ostidan boshlanadi: yopishganda tablar sarlavha paneli tagiga suriladi
                val topPx = with(androidx.compose.ui.platform.LocalDensity.current) { pad.calculateTopPadding().roundToPx() }
                Box(Modifier.offset {
                    val info = listState.layoutInfo
                    val it = info.visibleItemsInfo.firstOrNull { i -> i.key == "tabs" }
                    androidx.compose.ui.unit.IntOffset(0, if (it == null) 0 else (topPx - (it.offset - info.viewportStartOffset)).coerceIn(0, topPx))
                }.fillMaxWidth().background(bg).padding(vertical = 6.dp)) { uz.messa.app.ui.stories.ScrollTabs(tabs.map { it.second }, tab) { tab = it } }
            }
            item("tab_$cur") {
                Spacer(Modifier.height(8.dp))
                when (cur) {
                    PTab.STORIES -> ProfileStories(chatId, stories)
                    PTab.GIFTS -> uz.messa.app.ui.bot.GiftsRow(if (user != null) TdApi.MessageSenderUser(user.id) else TdApi.MessageSenderChat(chatId), mine = self, grid = true)
                    else -> SharedMedia(chatId, cur)
                }
            }
            if (info.members.isNotEmpty()) {
                item("mh") { SectionTitle(t(R.string.members_x, info.members.size)) }
                itemsIndexed(info.members, { _, x -> "u${Store.senderId(x.memberId)}" }) { i, x ->
                    val u = (x.memberId as? TdApi.MessageSenderUser)?.let { app.store.users[it.userId] }
                    SegmentedListItem(
                        { when (val s = x.memberId) { is TdApi.MessageSenderUser -> run(TdApi.CreatePrivateChat(s.userId, false)) { (it as? TdApi.Chat)?.let { c -> nav.go(Route.Profile(c.id)) } }; is TdApi.MessageSenderChat -> nav.go(Route.Profile(s.chatId)) } },
                        ListItemDefaults.segmentedShapes(i, info.members.size), Modifier.padding(horizontal = 16.dp, vertical = 1.dp), leadingContent = { SenderAvatar(x.memberId, 44.dp) },
                        supportingContent = { Text(Fmt.status(u)) },
                        trailingContent = { when (x.status) { is TdApi.ChatMemberStatusCreator -> Text(t(R.string.owner), color = MaterialTheme.colorScheme.primary); is TdApi.ChatMemberStatusAdministrator -> Text(t(R.string.admin), color = MaterialTheme.colorScheme.tertiary); else -> Unit } },
                        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) { Text(u?.name() ?: app.store.senderName(x.memberId), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
            item("danger") {
                val blocked = chat.blockList != null || info.blocked
                val rows = buildList {
                    if (user != null && !self) {
                        if (!user.isContact && user.type is TdApi.UserTypeRegular) add(Row3(t(R.string.add_to_contacts), icon = R.drawable.ic_person_add) { run(TdApi.AddContact(user.id, TdApi.ImportedContact(user.phoneNumber, user.firstName, user.lastName, null), false), t(R.string.added)) })
                        if (user.isContact) add(Row3(t(R.string.remove_from_contacts), icon = R.drawable.ic_person, danger = true) { run(TdApi.RemoveContacts(longArrayOf(user.id)), t(R.string.deleted)) })
                        add(Row3(if (blocked) t(R.string.unblock) else t(R.string.block), icon = R.drawable.ic_block, danger = true) { run(TdApi.SetMessageSenderBlockList(TdApi.MessageSenderUser(user.id), if (blocked) null else TdApi.BlockListMain()), t(R.string.done)) })
                    }
                    if (!self) add(Row3(when { sg?.isChannel == true -> t(R.string.leave_channel); user == null -> t(R.string.leave_group); secret != null -> t(R.string.close_and_delete_secret_chat); else -> t(R.string.delete_chat) }, icon = R.drawable.ic_logout, danger = true) { ask = true })
                }
                if (rows.isNotEmpty()) { SectionTitle(t(R.string.actions)); SegmentedGroup(rows) }
            }
        }
    }
    }
    if (giftShop && user != null) uz.messa.app.ui.bot.GiftShopSheet(TdApi.MessageSenderUser(user.id)) { giftShop = false }
    if (ask) AlertDialog(
        { ask = false }, icon = { Ic(R.drawable.ic_logout) }, title = { Text(t(R.string.are_you_sure)) }, text = { Text(t(R.string.x_will_be_removed_from_your_chat_list, app.store.title(chat))) },
        confirmButton = { Button({ ask = false; deleteChat(chat, false); nav.home() }, ButtonDefaults.shapes(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)) { Text(t(R.string.yes)) } },
        dismissButton = { TextButton({ ask = false }, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
    if (key && secret != null) AlertDialog(
        { key = false }, icon = { Ic(R.drawable.ic_key) }, title = { Text(t(R.string.encryption_key)) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                KeyPicture(secret.keyHash, Modifier.size(220.dp).clip(MaterialTheme.shapes.large))
                Text(secret.keyHash.take(32).joinToString(" ") { "%02X".format(it) }.chunked(24).joinToString("\n"), Modifier.padding(top = 12.dp), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
                Text(t(R.string.if_the_image_and_numbers_match_on_your_p), Modifier.padding(top = 12.dp), textAlign = TextAlign.Center)
            }
        },
        confirmButton = { TextButton({ key = false }, ButtonDefaults.shapes()) { Text(t(R.string.close)) } },
    )
}

/** Rasmiy ilovalardagi kabi: kalit hash'ining 2 bitli qiymatlari 12x12 to'rda. */
@Composable
private fun KeyPicture(hash: ByteArray, modifier: Modifier) {
    val colors = listOf(Color.White, Color(0xFFD5E6F3), Color(0xFF2D5775), Color(0xFF2F99C9))
    androidx.compose.foundation.Canvas(modifier) {
        val s = size.width / 12
        for (i in 0 until 144) {
            val byte = hash.getOrNull(i / 4)?.toInt() ?: 0
            val v = byte shr (i % 4 * 2) and 3
            drawRect(colors[v], androidx.compose.ui.geometry.Offset(i % 12 * s, i / 12 * s), androidx.compose.ui.geometry.Size(s + .5f, s + .5f))
        }
    }
}

private enum class PTab { MEDIA, FILES, MUSIC, VOICE, LINKS, STORIES, GIFTS }

@Composable
private fun ProfileStories(chatId: Long, stories: List<TdApi.Story>) {
    val nav = LocalNav.current
    if (stories.isEmpty()) Text(t(R.string.empty), Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(6.dp)) {
        stories.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { st -> StoryTile(st, Modifier.weight(1f)) { nav.go(Route.StoryViewer(chatId, stories.map { it.id }, stories.indexOf(st))) } }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        TextButton({ nav.go(Route.StoryArchive(chatId, false)) }, ButtonDefaults.shapes()) { Text(t(R.string.all)) }
    }
}

@Composable
private fun SharedMedia(chatId: Long, tab: PTab) {
    val app = LocalContext.current.messa
    val context = LocalContext.current
    val nav = LocalNav.current
    val list by produceState<List<TdApi.Message>?>(null, chatId, tab) {
        value = null
        val f: TdApi.SearchMessagesFilter = when (tab) { PTab.MEDIA -> TdApi.SearchMessagesFilterPhotoAndVideo(); PTab.FILES -> TdApi.SearchMessagesFilterDocument(); PTab.LINKS -> TdApi.SearchMessagesFilterUrl(); PTab.MUSIC -> TdApi.SearchMessagesFilterAudio(); else -> TdApi.SearchMessagesFilterVoiceNote() }
        value = app.td.tryOrNull(TdApi.SearchChatMessages(chatId, null, "", null, 0, 0, 90, f))?.messages?.toList().orEmpty()
    }
    val l = list
    when {
        l == null -> Box(Modifier.fillMaxWidth().height(120.dp), Alignment.Center) { LoadingIndicator() }
        l.isEmpty() -> Text(t(R.string.empty), Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        tab == PTab.MEDIA -> Column(Modifier.padding(horizontal = 16.dp).clip(MaterialTheme.shapes.large), Arrangement.spacedBy(3.dp)) {
            l.take(30).chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    row.forEach { m ->
                        val (file, mini) = when (val c = m.content) { is TdApi.MessagePhoto -> (c.photo.sizes.firstOrNull { it.width >= 300 } ?: c.photo.sizes.lastOrNull())?.photo to c.photo.minithumbnail; is TdApi.MessageVideo -> c.video.thumbnail?.file to c.video.minithumbnail; else -> null to null }
                        Box(Modifier.weight(1f).aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceVariant).clickable { nav.go(Route.Media(chatId, m.id)) }) {
                            TdImage(file, mini, Modifier.fillMaxSize())
                            if (m.content is TdApi.MessageVideo) Ic(R.drawable.ic_play_arrow_fill, null, Modifier.align(Alignment.Center).size(32.dp), Color.White)
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        tab == PTab.MUSIC -> {
            // Chatdagi musiqalar: bosilsa ro'yxat bo'yicha ketma-ket chaladi
            val tracks = remember(l) { l.mapNotNull { m -> (m.content as? TdApi.MessageAudio)?.let { uz.messa.app.ui.media.Track.of(it.audio, "a${m.chatId}_${m.id}_") } } }
            val st by app.audio.state.collectAsState()
            Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                tracks.forEachIndexed { i, tr -> uz.messa.app.ui.media.TrackRow(tr, i, tracks.size, tr.key == st.key, st.playing) { app.audio.toggle(tr, tracks) } }
            }
        }
        else -> SegmentedGroup(
            l.take(30).map { m ->
                when (val c = m.content) {
                    is TdApi.MessageDocument -> Row3(c.document.fileName, "${Fmt.size(c.document.document.size)} · ${Fmt.short(m.date)}", R.drawable.ic_draft) {
                        val f = app.store.file(c.document.document).value
                        if (f.path != null) openFile(context, f.path!!, c.document.mimeType) else { app.td.post(TdApi.DownloadFile(f.id, 20, 0, 0, false)); context.toast(t(R.string.downloading)) }
                    }
                    is TdApi.MessageVoiceNote -> Row3(app.store.senderName(m.senderId), "${Fmt.duration(c.voiceNote.duration)} · ${Fmt.short(m.date)}", R.drawable.ic_mic) { nav.openChat(chatId, 0, m.id) }
                    is TdApi.MessageText -> Row3(c.linkPreview?.title?.ifEmpty { null } ?: c.text.text.lines().first().take(80), c.linkPreview?.displayUrl ?: Fmt.short(m.date), R.drawable.ic_link) { nav.openChat(chatId, 0, m.id) }
                    else -> Row3(Fmt.full(m.date), null, R.drawable.ic_link) { nav.openChat(chatId, 0, m.id) }
                }
            },
        )
    }
}
