package uz.messa.app.ui.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa

/** Ilova belgilari: har biri manifestdagi activity-alias; bir vaqtda faqat bittasi yoqiq. */
object AppIcons {
    class Icon(val id: String, val bg: Int, val fg: Int, val name: Int)
    val all = listOf(
        Icon("default", R.color.icon_bg_default, R.drawable.ic_launcher_fg, R.string.icon_default),
        Icon("dark", R.color.icon_bg_dark, R.drawable.ic_launcher_fg_dark, R.string.icon_dark),
        Icon("mint", R.color.icon_bg_mint, R.drawable.ic_launcher_fg_mint, R.string.icon_mint),
        Icon("ocean", R.color.icon_bg_ocean, R.drawable.ic_launcher_fg_ocean, R.string.icon_ocean),
        Icon("sunset", R.color.icon_bg_sunset, R.drawable.ic_launcher_fg_sunset, R.string.icon_sunset),
        Icon("rose", R.color.icon_bg_rose, R.drawable.ic_launcher_fg_rose, R.string.icon_rose),
        Icon("mono", R.color.icon_bg_mono, R.drawable.ic_launcher_fg_mono, R.string.icon_mono),
    )

    private fun component(c: Context, id: String) = ComponentName(c.packageName, "uz.messa.app.Icon" + id.replaceFirstChar { it.uppercase() })

    /** Avval yangisi yoqiladi, keyin qolganlari o'chiriladi: launcher'da belgi yo'qolib qolmasligi uchun. */
    fun apply(c: Context, id: String) {
        val pm = c.packageManager
        pm.setComponentEnabledSetting(component(c, id), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        all.filter { it.id != id }.forEach { pm.setComponentEnabledSetting(component(c, it.id), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP) }
    }
}

@Composable
fun AppIconPicker() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.messa
    val s = uz.messa.app.ui.theme.LocalSettings.current
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(14.dp)) {
        AppIcons.all.forEach { ic ->
            val sel = s.appIcon == ic.id
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(64.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(colorResource(ic.bg))
                        .then(if (sel) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, MaterialShapes.Cookie9Sided.toShape()) else Modifier)
                        .clickable { if (!sel) { AppIcons.apply(context, ic.id); app.prefs.update { it.copy(appIcon = ic.id) } } },
                    Alignment.Center,
                ) { androidx.compose.foundation.Image(painterResource(ic.fg), null, Modifier.fillMaxSize()) }
                Text(t(ic.name), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium, color = if (sel) MaterialTheme.colorScheme.primary else Color.Unspecified)
            }
        }
    }
}
