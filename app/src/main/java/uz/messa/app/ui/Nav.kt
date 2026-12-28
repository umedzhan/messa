package uz.messa.app.ui

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel

sealed interface Route {
    data object Home : Route
    data object Archive : Route
    data class Chat(val chatId: Long, val topicId: Int = 0, val messageId: Long = 0) : Route
    data class Topics(val chatId: Long) : Route
    data class Profile(val chatId: Long) : Route
    data class NewGroup(val channel: Boolean) : Route
    data class PickContact(val secret: Boolean) : Route
    data class StoryViewer(val chatId: Long, val storyIds: List<Int> = emptyList(), val start: Int = 0) : Route
    data class StoryPost(val path: String, val video: Boolean) : Route
    data class StoryArchive(val chatId: Long, val archive: Boolean) : Route
    data class Media(val chatId: Long, val messageId: Long) : Route
    data object Player : Route
    data class WebApp(val chatId: Long, val botUserId: Long, val url: String, val keyboard: Boolean = false, val buttonText: String = "", val main: Boolean = false) : Route
    data class VideoNote(val chatId: Long, val topicId: Int) : Route
    data object Music : Route
    data object MyProfile : Route
    data object MyQr : Route
    data object ProfileColor : Route
    data class ManageChat(val chatId: Long) : Route
    data class ChatPermissions(val chatId: Long) : Route
    data class ChatMembers(val chatId: Long, val mode: Int) : Route
    data class InviteLinks(val chatId: Long) : Route
    data class JoinRequests(val chatId: Long) : Route
    data object Folders : Route
    data class EditFolder(val id: Int) : Route
    data object Proxy : Route
    data object Call : Route
    data object Calls : Route
    data class ProfilePhotos(val chatId: Long) : Route
    data class FileView(val fileId: Int, val video: Boolean) : Route
    data class RichEditor(val chatId: Long, val topicId: Int) : Route
    data class Forward(val fromChatId: Long, val messageIds: List<Long>) : Route
    data class ShareText(val text: String) : Route
    data object Appearance : Route
    data object Notifications : Route
    data object Privacy : Route
    data class PrivacyRule(val kind: uz.messa.app.ui.settings.PrivacyKind) : Route
    data object Blocked : Route
    data object Devices : Route
    data object StorageUse : Route
    data object EditProfile : Route
    data object About : Route
    data object Passcode : Route
    data object TwoStep : Route
    data object AutoDownload : Route
    data class Wallpapers(val chatId: Long) : Route
    data class Stats(val chatId: Long) : Route
    data class Boosts(val chatId: Long) : Route
    data object Stars : Route
    data object Premium : Route
    data object Saved : Route
    data object MyStickers : Route
    data object Business : Route
    data object GroupCall : Route
}

class NavModel : ViewModel() {
    val stack = mutableStateListOf<Route>(Route.Home)

    fun go(r: Route) { if (stack.lastOrNull() == r) return; if (r != Route.Home) stack.removeAll { it == r }; stack.add(r) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex) }

    /** [replace]: ro'yxatdan ochilganda oldingi chat almashtiriladi; chat ichidan ochilganda orqaga qaytish mumkin. */
    fun openChat(chatId: Long, topicId: Int = 0, messageId: Long = 0, replace: Boolean = false) {
        val target = Route.Chat(chatId, topicId, messageId)
        stack.removeAll { it is Route.Chat && it.chatId == chatId && it.topicId == topicId }
        if (replace) while (stack.size > 1 && stack.last() != Route.Archive) stack.removeAt(stack.lastIndex)
        else while (stack.size > 1 && stack.last().let { it is Route.PickContact || it is Route.NewGroup || it is Route.Forward || it is Route.ShareText }) stack.removeAt(stack.lastIndex)
        stack.add(target)
    }

    fun remove(predicate: (Route) -> Boolean) { stack.removeAll { it != Route.Home && predicate(it) } }
}

val LocalNav = staticCompositionLocalOf<NavModel> { error("NavModel yo'q") }
