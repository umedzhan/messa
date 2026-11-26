package uz.messa.app.ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.Fmt
import uz.messa.app.td.Store
import uz.messa.app.td.preview
import uz.messa.app.ui.bot.ChatPickerDialog
import uz.messa.app.ui.common.Ic
import java.util.Calendar
import java.util.TimeZone

/** Yuborish tugmasini bosib turganda: ovozsiz, rejalashtirish, onlayn bo'lganda. */
@Composable
fun SendMenu(open: Boolean, model: ChatModel, close: () -> Unit, silent: () -> Unit, schedule: () -> Unit, online: () -> Unit) {
    val store = LocalContext.current.messa.store
    val chat = model.chat
    val user = chat?.let { store.user(it) }
    val canOnline = chat?.type is TdApi.ChatTypePrivate && user != null && user.type is TdApi.UserTypeRegular && !store.isSelf(chat) && user.status is TdApi.UserStatusOffline
    val secret = chat?.type is TdApi.ChatTypeSecret
    DropdownMenuPopup(open, close) {
        DropdownMenuGroup(MenuDefaults.groupShapes()) {
            DropdownMenuItem({ Text(t(R.string.send_silently)) }, silent, leadingIcon = { Ic(R.drawable.ic_notifications_off) })
            if (!secret) DropdownMenuItem({ Text(if (chat != null && store.isSelf(chat)) t(R.string.set_reminder) else t(R.string.schedule_message)) }, schedule, leadingIcon = { Ic(R.drawable.ic_schedule) })
            if (canOnline) DropdownMenuItem({ Text(t(R.string.send_when_online)) }, online, leadingIcon = { Ic(R.drawable.ic_visibility) })
        }
    }
}

/** Sana, keyin vaqt tanlanadi; natija - unix vaqt (soniya). */
@Composable
fun ScheduleDialog(close: () -> Unit, pick: (Int) -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    var day by remember { mutableLongStateOf(0L) }
    val today = remember { Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis }
    if (step == 0) {
        val state = rememberDatePickerState(System.currentTimeMillis(), selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= today && utcTimeMillis < today + 365L * 86_400_000
        })
        DatePickerDialog(
            close,
            confirmButton = { Button({ day = state.selectedDateMillis ?: return@Button; step = 1 }, ButtonDefaults.shapes(), enabled = state.selectedDateMillis != null) { Text(t(R.string.next)) } },
            dismissButton = { TextButton(close, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
        ) { DatePicker(state, title = { Text(t(R.string.schedule_message), Modifier.padding(start = 24.dp, top = 16.dp)) }) }
    } else {
        val now = Calendar.getInstance()
        val state = rememberTimePickerState(now.get(Calendar.HOUR_OF_DAY), (now.get(Calendar.MINUTE) + 5).coerceAtMost(59), is24Hour = true)
        AlertDialog(
            close, title = { Text(t(R.string.choose_time)) },
            text = { TimePicker(state) },
            confirmButton = {
                Button({
                    val u = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = day }
                    val local = Calendar.getInstance().apply { clear(); set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH), state.hour, state.minute) }
                    // Telegram o'tgan vaqtni qabul qilmaydi
                    pick(maxOf((local.timeInMillis / 1000).toInt(), (System.currentTimeMillis() / 1000).toInt() + 30))
                }, ButtonDefaults.shapes()) { Text(t(R.string.schedule)) }
            },
            dismissButton = { TextButton({ step = 0 }, ButtonDefaults.shapes()) { Text(t(R.string.back)) } },
        )
    }
}

/** Rejalashtirilgan xabarlar: hozir yuborish, vaqtni o'zgartirish, o'chirish. */
@Composable
fun ScheduledSheet(model: ChatModel, close: () -> Unit) {
    val store = LocalContext.current.messa.store
    var resched by remember { mutableStateOf<TdApi.Message?>(null) }
    ModalBottomSheet(close) {
        Text(t(R.string.scheduled_messages), Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.titleLargeEmphasized)
        LazyColumn(Modifier.heightIn(max = 520.dp).padding(bottom = 24.dp)) {
            items(model.scheduled, { it.id }) { m ->
                val at = (m.schedulingState as? TdApi.MessageSchedulingStateSendAtDate)?.sendDate
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp)) {
                    Text(at?.let { Fmt.full(it) } ?: t(R.string.send_when_online), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(store.preview(m.content), maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ model.sendScheduledNow(m) }, ButtonDefaults.shapes()) { Text(t(R.string.send_now)) }
                        TextButton({ resched = m }, ButtonDefaults.shapes()) { Text(t(R.string.change_time)) }
                        TextButton({ model.deleteScheduled(m) }, ButtonDefaults.shapes()) { Text(t(R.string.delete), color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
    resched?.let { m -> ScheduleDialog({ resched = null }) { at -> resched = null; model.reschedule(m, at) } }
    if (model.scheduled.isEmpty()) close()
}

/** Joylashuv: hozirgi yoki jonli (15 daqiqa, 1 soat, 8 soat). */
@Composable
fun LocationDialog(close: () -> Unit, pick: (Int) -> Unit) {
    val opts = listOf(0 to t(R.string.send_current_location), 900 to t(R.string.live_for_15_min), 3600 to t(R.string.live_for_1_hour), 8 * 3600 to t(R.string.live_for_8_hours))
    AlertDialog(
        close, icon = { Ic(R.drawable.ic_location_on) }, title = { Text(t(R.string.location_2)) },
        text = {
            Column {
                opts.forEach { (sec, label) ->
                    Row(Modifier.fillMaxWidth().clickable { pick(sec) }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Ic(if (sec == 0) R.drawable.ic_location_on else R.drawable.ic_schedule, null, tint = MaterialTheme.colorScheme.primary)
                        Text(label, Modifier.padding(start = 16.dp), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Text(t(R.string.live_location_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {}, dismissButton = { TextButton(close, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}

/** Telegram kontaktlaridan birini tanlash. */
@Composable
fun ContactPicker(close: () -> Unit, pick: (TdApi.User) -> Unit) {
    val store = LocalContext.current.messa.store
    ChatPickerDialog(t(R.string.contact), 1, { c -> c.type is TdApi.ChatTypePrivate && store.user(c)?.let { it.isContact && it.phoneNumber.isNotEmpty() } == true }, close) { l ->
        l.firstOrNull()?.let { c -> store.users[Store.userId(c)]?.let(pick) }
    }
}
