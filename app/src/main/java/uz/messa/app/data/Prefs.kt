package uz.messa.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private val Context.ds by preferencesDataStore("messa")

enum class ThemeMode { System, Light, Dark }
enum class Palette { Expressive, Vibrant, TonalSpot, Fidelity }

data class Settings(
    val loaded: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.System,
    val dynamicColor: Boolean = true,
    val seed: Int = 0xFF6750A4.toInt(),
    val palette: Palette = Palette.Expressive,
    val contrast: Float = 0f,
    val roundFont: Float = 100f,
    val textScale: Float = 1f,
    val bubbleRadius: Float = 24f,
    val expressiveMotion: Boolean = true,
    val keepAlive: Boolean = true,
    val autoplay: Boolean = true,
    val sendOnEnter: Boolean = false,
    val apiId: Int = 0,
    val apiHash: String = "",
    /** Xabarlar pufaksiz, ekran bo'ylab (ixcham rejim). */
    val compactChat: Boolean = false,
    /** Tanlangan ilova belgisi (activity-alias nomi). */
    val appIcon: String = "default",
    /** Ilova qulfi: PIN ning SHA-256 xeshi (bo'sh - o'chiq) va avto-qulflash soniyalari. */
    val passcode: String = "",
    val lockAfter: Int = 60,
    /** Pastki panel tarkib ustida suzib turadi. */
    val floatingBar: Boolean = false,
)

class Prefs(private val context: Context, private val scope: CoroutineScope) {
    private object K {
        val theme = stringPreferencesKey("theme"); val dynamic = booleanPreferencesKey("dynamic"); val seed = intPreferencesKey("seed")
        val palette = stringPreferencesKey("palette"); val contrast = floatPreferencesKey("contrast"); val round = floatPreferencesKey("round")
        val text = floatPreferencesKey("text"); val bubble = floatPreferencesKey("bubble"); val motion = booleanPreferencesKey("motion")
        val alive = booleanPreferencesKey("alive"); val autoplay = booleanPreferencesKey("autoplay"); val enter = booleanPreferencesKey("enter")
        val apiId = intPreferencesKey("apiId"); val apiHash = stringPreferencesKey("apiHash")
        val compact = booleanPreferencesKey("compact"); val icon = stringPreferencesKey("icon"); val passcode = stringPreferencesKey("passcode"); val lockAfter = intPreferencesKey("lockAfter"); val floating = booleanPreferencesKey("floatingBar")
    }

    val settings = context.ds.data.map { it.toSettings() }.stateIn(scope, SharingStarted.Eagerly, Settings())

    private fun Preferences.toSettings(): Settings {
        val d = Settings()
        return Settings(
            true,
            ThemeMode.entries.find { it.name == this[K.theme] } ?: d.themeMode, this[K.dynamic] ?: d.dynamicColor, this[K.seed] ?: d.seed,
            Palette.entries.find { it.name == this[K.palette] } ?: d.palette, this[K.contrast] ?: d.contrast, this[K.round] ?: d.roundFont,
            this[K.text] ?: d.textScale, this[K.bubble] ?: d.bubbleRadius, this[K.motion] ?: d.expressiveMotion,
            this[K.alive] ?: d.keepAlive, this[K.autoplay] ?: d.autoplay, this[K.enter] ?: d.sendOnEnter, this[K.apiId] ?: 0, this[K.apiHash] ?: "",
            this[K.compact] ?: d.compactChat, this[K.icon] ?: d.appIcon, this[K.passcode] ?: d.passcode, this[K.lockAfter] ?: d.lockAfter, this[K.floating] ?: d.floatingBar,
        )
    }

    fun update(f: (Settings) -> Settings) = scope.launch {
        context.ds.edit { p ->
            val s = f(p.toSettings())
            p[K.theme] = s.themeMode.name; p[K.dynamic] = s.dynamicColor; p[K.seed] = s.seed; p[K.palette] = s.palette.name
            p[K.contrast] = s.contrast; p[K.round] = s.roundFont; p[K.text] = s.textScale; p[K.bubble] = s.bubbleRadius
            p[K.motion] = s.expressiveMotion; p[K.alive] = s.keepAlive; p[K.autoplay] = s.autoplay; p[K.enter] = s.sendOnEnter
            p[K.apiId] = s.apiId; p[K.apiHash] = s.apiHash
            p[K.compact] = s.compactChat; p[K.icon] = s.appIcon; p[K.passcode] = s.passcode; p[K.lockAfter] = s.lockAfter; p[K.floating] = s.floatingBar
        }
    }
}
