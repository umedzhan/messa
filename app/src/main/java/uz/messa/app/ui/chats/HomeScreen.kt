package uz.messa.app.ui.chats

import uz.messa.app.i18n.t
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
import androidx.compose.material3.ShortNavigationBarItem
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
private val tabs get() = listOf(
    Tab(t(R.string.chats), R.drawable.ic_chat, R.drawable.ic_chat_fill), Tab(t(R.string.news), R.drawable.ic_news, R.drawable.ic_news_fill), Tab(t(R.string.contacts), R.drawable.ic_contacts, R.drawable.ic_contacts_fill), Tab(t(R.string.settings), R.drawable.ic_settings, R.drawable.ic_settings_fill),
)

@Composable
fun HomeScreen(wide: Boolean) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    androidx.activity.compose.BackHandler(tab != 0) { tab = 0 }
    val unread by LocalContext.current.messa.store.unread.collectAsState()
    val n = unread["main"] ?: 0
    val icon: @Composable (Int, Boolean) -> Unit = { i, sel ->
        BadgedBox({ if (i == 0 && n > 0) Badge { Text(Fmt.count(n)) } }) { Ic(if (sel) tabs[i].filled else tabs[i].icon) }
    }
    if (wide) Row(Modifier.fillMaxSize()) {
        val rail = rememberWideNavigationRailState()
        val scope = rememberCoroutineScope()
        WideNavigationRail(
            state = rail, arrangement = Arrangement.Center,
            header = { IcButton(if (rail.targetValue == WideNavigationRailValue.Expanded) R.drawable.ic_close else R.drawable.ic_more_vert, t(R.string.menu), Modifier.padding(start = 24.dp)) { scope.launch { if (rail.targetValue == WideNavigationRailValue.Expanded) rail.collapse() else rail.expand() } } },
        ) {
            tabs.forEachIndexed { i, t -> WideNavigationRailItem(tab == i, { tab = i }, { icon(i, tab == i) }, { Text(t.title) }, rail.targetValue == WideNavigationRailValue.Expanded) }
        }
        Box(Modifier.weight(1f)) { TabBody(tab, PaddingValues()) }
    } else Scaffold(
        bottomBar = { ShortNavigationBar { tabs.forEachIndexed { i, t -> ShortNavigationBarItem(tab == i, { tab = i }, { icon(i, tab == i) }, { Text(t.title) }) } } },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    ) { TabBody(tab, it) }
}

@Composable
private fun TabBody(tab: Int, pad: PaddingValues) {
    val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    holder.SaveableStateProvider(tab) {
        when (tab) { 0 -> ChatsScreen(pad); 1 -> uz.messa.app.ui.news.NewsScreen(pad); 2 -> ContactsScreen(pad); else -> SettingsScreen(pad) }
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
