package uz.messa.app.ui.common

import android.os.Build
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider

/**
 * Android 16 da "orqaga" surishni oynaning o'zi kuzatadi, Honor esa chetdagi teginishni oynaga bermaydi:
 * ekran barmoqqa ergashmay qotib turadi. Oyna sozlamasi qayta yozilsa, barmoqni yana tizim kuzatadi.
 * O'ziga o'zini yozish keraksizdek ko'rinadi, lekin aynan shu qator oynani yangilaydi - o'chirmang.
 * Oyna ekranga ulangandan keyin chaqiriladi. adb bilan surishda bu xato ko'rinmaydi, faqat barmoq bilan.
 */
fun Window.fixHonorBack() {
    if (Build.VERSION.SDK_INT >= 36 && Build.MANUFACTURER.equals("HONOR", ignoreCase = true)) decorView.post { if (decorView.isAttachedToWindow) attributes = attributes }
}

/** [fixHonorBack] pastdan chiqadigan oyna uchun: uning oynasi alohida. Oyna tarkibi ichida chaqiriladi. */
@Composable
fun FixHonorBackInDialog() {
    val view = LocalView.current
    LaunchedEffect(view) { (view.parent as? DialogWindowProvider)?.window?.fixHonorBack() }
}
