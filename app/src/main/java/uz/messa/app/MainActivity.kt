package uz.messa.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.data.ThemeMode
import uz.messa.app.notify.KeepAliveService
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.MessaNav
import uz.messa.app.ui.NavModel
import uz.messa.app.ui.Route
import uz.messa.app.ui.auth.ApiKeysScreen
import uz.messa.app.ui.auth.AuthFlow
import uz.messa.app.ui.common.LinkOpener
import uz.messa.app.ui.common.Link
import uz.messa.app.ui.common.LoadingBox
import uz.messa.app.ui.common.fixHonorBack
import uz.messa.app.ui.theme.MessaTheme

class MainActivity : ComponentActivity() {
    private val nav: NavModel by viewModels()

    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(uz.messa.app.i18n.L.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        splash.setKeepOnScreenCondition { !messa.prefs.settings.value.loaded }
        if (savedInstanceState == null) handle(intent)
        setContent { Root() }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); window.fixHonorBack() }

    override fun onStart() { super.onStart(); uz.messa.app.ui.extra.AppLock.onStart(messa.prefs.settings.value) }
    override fun onStop() { super.onStop(); uz.messa.app.ui.extra.AppLock.onStop() }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handle(intent) }

    private fun handle(i: Intent) {
        when (i.action) {
            "chat" -> i.getLongExtra("chatId", 0).takeIf { it != 0L }?.let { id -> whenReady { messa.td.tryOrNull(TdApi.GetChat(id))?.let { openChat(it) } } }
            Intent.ACTION_VIEW -> i.dataString?.let { url -> whenReady { LinkOpener(this, nav).open(Link.Url(url)) } }
            Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)?.let { nav.go(Route.ShareText(it)) }
            uz.messa.app.calls.GroupCallService.ACTION_OPEN -> whenReady { if (nav.stack.lastOrNull() != Route.GroupCall && uz.messa.app.calls.GroupCalls.instance.state.value != null) nav.go(Route.GroupCall) }
            uz.messa.app.calls.CallService.ACTION_OPEN -> whenReady { if (nav.stack.lastOrNull() != Route.Call && messa.calls.state.value != null) nav.go(Route.Call) }
            uz.messa.app.calls.CallService.ACTION_ACCEPT -> whenReady {
                if (nav.stack.lastOrNull() != Route.Call) nav.go(Route.Call)
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) messa.calls.accept()
            }
        }
    }

    private fun whenReady(f: suspend () -> Unit) = lifecycleScope.launch { messa.td.auth.first { it is TdApi.AuthorizationStateReady }; f() }

    private fun openChat(c: TdApi.Chat) { nav.home(); if (messa.store.supergroup(c)?.isForum == true) nav.go(Route.Topics(c.id)) else nav.openChat(c.id) }

    @Composable
    private fun Root() {
        val settings by messa.prefs.settings.collectAsState()
        if (!settings.loaded) return
        val dark = when (settings.themeMode) { ThemeMode.System -> isSystemInDarkTheme(); ThemeMode.Dark -> true; else -> false }
        DisposableEffect(dark) {
            WindowCompat.getInsetsController(window, window.decorView).apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
            onDispose { }
        }
        MessaTheme(settings) {
            Surface {
                val auth by messa.td.auth.collectAsState()
                val hasKeys = ApiKeys.id != 0 || settings.apiId != 0
                val ready = auth is TdApi.AuthorizationStateReady
                LaunchedEffect(ready, settings.keepAlive) { KeepAliveService.set(this@MainActivity, ready && settings.keepAlive) }
                LaunchedEffect(auth) { if (auth is TdApi.AuthorizationStateLoggingOut) nav.home() }
                val locked by uz.messa.app.ui.extra.AppLock.locked.collectAsState()
                // PIN o'rnatilgan bo'lsa, so'nggi ilovalar ro'yxatida tarkib ko'rinmaydi
                LaunchedEffect(settings.passcode.isNotEmpty()) { if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(settings.passcode.isEmpty()) }
                if (settings.passcode.isNotEmpty() && locked && hasKeys && ready) { uz.messa.app.ui.extra.LockScreen(); return@Surface }
                when {
                    !hasKeys -> ApiKeysScreen()
                    ready -> { AskNotifications(); CompositionLocalProvider(LocalNav provides nav) { MessaNav(nav) } }
                    auth is TdApi.AuthorizationStateLoggingOut || auth is TdApi.AuthorizationStateClosing -> LoadingBox()
                    else -> AuthFlow(auth)
                }
            }
        }
    }

    @Composable
    private fun AskNotifications() {
        if (Build.VERSION.SDK_INT < 33) return
        val l = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
        LaunchedEffect(Unit) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) l.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
