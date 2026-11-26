package uz.messa.app.ui.bot

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.TdException
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.TdImage
import uz.messa.app.ui.common.toast

/**
 * To'lov: Telegram Stars to'liq ishlaydi. Karta to'lovlari provayder SDK'sini talab qiladi -
 * tashqi havola bo'lsa ochiladi, aks holda rasmiy ilovaga yo'naltiriladi.
 * [done] - "paid", "cancelled" yoki "failed".
 */
@Composable
fun PaymentSheet(invoice: TdApi.InputInvoice, done: (String) -> Unit) {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    val theme = themeParameters()
    var error by remember { mutableStateOf<String?>(null) }
    val form by produceState<TdApi.PaymentForm?>(null) { try { value = app.td.send(TdApi.GetPaymentForm(invoice, theme)) } catch (e: TdException) { error = e.message } }
    val stars by app.store.stars.collectAsState()
    var busy by remember { mutableStateOf(false) }
    ModalBottomSheet({ done("cancelled") }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            val f = form
            when {
                error != null -> { Ic(R.drawable.ic_error, null, Modifier.size(40.dp), MaterialTheme.colorScheme.error); Text(error.orEmpty(), textAlign = TextAlign.Center) }
                f == null -> Box(Modifier.fillMaxWidth().height(160.dp), Alignment.Center) { LoadingIndicator() }
                else -> {
                    f.productInfo.photo?.let { p -> TdImage(p.sizes.lastOrNull()?.photo, p.minithumbnail, Modifier.size(120.dp).clip(MaterialShapes.Cookie9Sided.toShape())) }
                    Text(f.productInfo.title, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
                    if (f.productInfo.description.text.isNotEmpty()) Text(f.productInfo.description.text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    when (val type = f.type) {
                        is TdApi.PaymentFormTypeStars -> {
                            Text("⭐ ${type.starCount}", style = MaterialTheme.typography.displaySmallEmphasized, color = MaterialTheme.colorScheme.primary)
                            Text(t(R.string.stars_balance, stars), style = MaterialTheme.typography.labelLarge)
                            val h = ButtonDefaults.MediumContainerHeight
                            Button({
                                busy = true
                                scope.launch {
                                    try {
                                        val res = app.td.send(TdApi.SendPaymentForm(invoice, f.id, "", "", null, 0))
                                        if (res.verificationUrl.isNotEmpty()) runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(res.verificationUrl))) }
                                        context.toast(t(R.string.payment_completed)); done(if (res.success) "paid" else "pending")
                                    } catch (e: TdException) { error = e.message; busy = false }
                                }
                            }, ButtonDefaults.shapesFor(h), Modifier.fillMaxWidth().height(h), enabled = !busy && stars >= type.starCount) {
                                if (busy) LoadingIndicator() else Text(t(R.string.pay_stars, type.starCount), style = ButtonDefaults.textStyleFor(h))
                            }
                            if (stars < type.starCount) Text(t(R.string.not_enough_stars), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                        }
                        is TdApi.PaymentFormTypeRegular -> {
                            val total = type.invoice.priceParts.sumOf { it.amount }
                            Text(price(type.invoice.currency, total), style = MaterialTheme.typography.displaySmallEmphasized, color = MaterialTheme.colorScheme.primary)
                            type.invoice.priceParts.forEach { p -> Row(Modifier.fillMaxWidth()) { Text(p.label, Modifier.weight(1f)); Text(price(type.invoice.currency, p.amount)) } }
                            val ext = (type.paymentProvider as? TdApi.PaymentProviderOther)?.url ?: type.additionalPaymentOptions.firstOrNull()?.url
                            if (ext != null) Button({ runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ext))) }; done("pending") }, ButtonDefaults.shapes(), Modifier.fillMaxWidth()) { Text(t(R.string.pay_in_browser)) }
                            else Text(t(R.string.card_payment_unsupported), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        else -> Text(t(R.string.card_payment_unsupported), textAlign = TextAlign.Center)
                    }
                }
            }
            OutlinedButton({ done("cancelled") }, ButtonDefaults.shapes(), Modifier.fillMaxWidth()) { Text(t(R.string.cancel)) }
        }
    }
}

/** Hisob-faktura xabari: mahsulot, narx va "To'lash". */
@Composable
fun InvoiceView(m: TdApi.Message, c: TdApi.MessageInvoice, pay: (TdApi.InputInvoice) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.spacedBy(6.dp)) {
        c.productInfo.photo?.let { p -> TdImage(p.sizes.lastOrNull()?.photo, p.minithumbnail, Modifier.fillMaxWidth().aspectRatio(1.6f).clip(MaterialTheme.shapes.large)) }
        Text(c.productInfo.title, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.titleMediumEmphasized)
        if (c.productInfo.description.text.isNotEmpty()) Text(c.productInfo.description.text, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(price(c.currency, c.totalAmount), Modifier.weight(1f), style = MaterialTheme.typography.titleLargeEmphasized, color = MaterialTheme.colorScheme.primary)
            if (c.isTest) Text(t(R.string.test_invoice), style = MaterialTheme.typography.labelMedium)
        }
        if (c.receiptMessageId == 0L && m.replyMarkup == null) Button({ pay(TdApi.InputInvoiceMessage(m.chatId, m.id)) }, ButtonDefaults.shapes(), Modifier.fillMaxWidth()) { Text(t(R.string.pay)) }
        else if (c.receiptMessageId != 0L) Text(t(R.string.paid), style = MaterialTheme.typography.labelLargeEmphasized, color = MaterialTheme.colorScheme.tertiary)
    }
}
