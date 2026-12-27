package uz.messa.app.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.TdException
import uz.messa.app.td.senderName
import uz.messa.app.ui.common.Note
import uz.messa.app.ui.common.PeoplePicker
import uz.messa.app.ui.common.Row3
import uz.messa.app.ui.common.SectionTitle
import uz.messa.app.ui.common.SegmentedGroup
import uz.messa.app.ui.common.senderOf
import uz.messa.app.ui.common.toast

/** Maxfiylik bandlari; tartib Telegram iOS'dagidek. [see] - "kim ko'radi" yoki "kim qila oladi". */
enum class PrivacyKind(val title: Int, val icon: Int, val see: Boolean, val setting: () -> TdApi.UserPrivacySetting) {
    Phone(R.string.phone_number, R.drawable.ic_call, true, { TdApi.UserPrivacySettingShowPhoneNumber() }),
    Seen(R.string.last_seen, R.drawable.ic_schedule, true, { TdApi.UserPrivacySettingShowStatus() }),
    Photo(R.string.profile_photo, R.drawable.ic_image, true, { TdApi.UserPrivacySettingShowProfilePhoto() }),
    Bio(R.string.bio, R.drawable.ic_info, true, { TdApi.UserPrivacySettingShowBio() }),
    Birthday(R.string.birthday, R.drawable.ic_calendar_month, true, { TdApi.UserPrivacySettingShowBirthdate() }),
    Forwards(R.string.forwarded_messages, R.drawable.ic_forward, false, { TdApi.UserPrivacySettingShowLinkInForwardedMessages() }),
    Calls(R.string.calls, R.drawable.ic_phone_in_talk, false, { TdApi.UserPrivacySettingAllowCalls() }),
    Voice(R.string.voice_messages, R.drawable.ic_mic, false, { TdApi.UserPrivacySettingAllowPrivateVoiceAndVideoNoteMessages() }),
    Invites(R.string.adding_to_groups, R.drawable.ic_group_add, false, { TdApi.UserPrivacySettingAllowChatInvites() }),
}

/** Bitta bandning qoidalari. [base]: 0 - hamma, 1 - kontaktlar, 2 - hech kim. Istisnolarda manfiy id - guruh. */
data class PrivacyState(val base: Int, val allow: Set<Long> = emptySet(), val deny: Set<Long> = emptySet(), val premium: Boolean = false, val other: List<TdApi.UserPrivacySettingRule> = emptyList()) {
    /** Istisnolarga qo'yilgan odam ikkinchi ro'yxatdan chiqariladi. */
    fun allowing(l: Collection<Long>) = copy(allow = l.toSet(), deny = deny - l.toSet())
    fun denying(l: Collection<Long>) = copy(deny = l.toSet(), allow = allow - l.toSet())

    /** Birinchi mos kelgan qoida ishlaydi: avval aniq odamlar, keyin guruhlar (taqiq oldin), oxirida umumiy tanlov. */
    fun rules(): TdApi.UserPrivacySettingRules {
        val l = ArrayList<TdApi.UserPrivacySettingRule>()
        fun users(s: Set<Long>) = s.filter { it > 0 }.toLongArray()
        fun chats(s: Set<Long>) = s.filter { it < 0 }.toLongArray()
        users(allow).takeIf { it.isNotEmpty() }?.let { l += TdApi.UserPrivacySettingRuleAllowUsers(it) }
        users(deny).takeIf { it.isNotEmpty() }?.let { l += TdApi.UserPrivacySettingRuleRestrictUsers(it) }
        chats(deny).takeIf { it.isNotEmpty() }?.let { l += TdApi.UserPrivacySettingRuleRestrictChatMembers(it) }
        chats(allow).takeIf { it.isNotEmpty() }?.let { l += TdApi.UserPrivacySettingRuleAllowChatMembers(it) }
        l += other
        if (premium) l += TdApi.UserPrivacySettingRuleAllowPremiumUsers()
        when (base) {
            0 -> l += TdApi.UserPrivacySettingRuleAllowAll()
            1 -> { l += TdApi.UserPrivacySettingRuleAllowContacts(); l += TdApi.UserPrivacySettingRuleRestrictAll() }
            else -> l += TdApi.UserPrivacySettingRuleRestrictAll()
        }
        return TdApi.UserPrivacySettingRules(l.toTypedArray())
    }

    /** Ro'yxatdagi qisqa ko'rinish: "Kontaktlarim (+3, −1)". */
    fun label(names: List<String>): String {
        val plus = if (base != 0) allow.size else 0; val minus = if (base != 2) deny.size else 0
        val ex = listOfNotNull("+$plus".takeIf { plus > 0 }, "−$minus".takeIf { minus > 0 })
        return names[base] + if (ex.isEmpty()) "" else ex.joinToString(", ", " (", ")")
    }

    companion object {
        fun of(r: TdApi.UserPrivacySettingRules): PrivacyState {
            val allow = LinkedHashSet<Long>(); val deny = LinkedHashSet<Long>(); val other = ArrayList<TdApi.UserPrivacySettingRule>()
            var base = 2; var premium = false
            r.rules.forEach { x ->
                when (x) {
                    is TdApi.UserPrivacySettingRuleAllowAll -> base = 0
                    is TdApi.UserPrivacySettingRuleAllowContacts -> if (base != 0) base = 1
                    is TdApi.UserPrivacySettingRuleRestrictAll, is TdApi.UserPrivacySettingRuleRestrictContacts -> {}
                    is TdApi.UserPrivacySettingRuleAllowUsers -> allow += x.userIds.toList()
                    is TdApi.UserPrivacySettingRuleAllowChatMembers -> allow += x.chatIds.toList()
                    is TdApi.UserPrivacySettingRuleRestrictUsers -> deny += x.userIds.toList()
                    is TdApi.UserPrivacySettingRuleRestrictChatMembers -> deny += x.chatIds.toList()
                    is TdApi.UserPrivacySettingRuleAllowPremiumUsers -> premium = true
                    else -> other += x
                }
            }
            return PrivacyState(base, allow, deny - allow, premium, other)
        }
    }
}

@Composable
fun privacyNames() = listOf(t(R.string.everybody), t(R.string.my_contacts), t(R.string.nobody))

/** Bitta band: umumiy tanlov va "doim ruxsat" / "hech qachon" istisnolari. O'zgarish darhol saqlanadi. */
@Composable
fun PrivacyRuleScreen(kind: PrivacyKind) {
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    var st by remember { mutableStateOf<PrivacyState?>(null) }
    val loaded by produceState(false) { app.td.tryOrNull(TdApi.GetUserPrivacySettingRules(kind.setting()))?.let { st = PrivacyState.of(it) }; value = true }
    var pick by remember { mutableStateOf<Boolean?>(null) }
    fun save(n: PrivacyState) {
        val old = st
        st = n
        scope.launch {
            try { app.td.send(TdApi.SetUserPrivacySettingRules(kind.setting(), n.rules())) }
            catch (e: TdException) { if (st == n) st = old; context.toast(if (e.message.orEmpty().contains("PREMIUM")) t(R.string.premium_required) else e.message.orEmpty()) }
        }
    }
    @Composable fun who(s: Set<Long>): String = if (s.isEmpty()) t(R.string.add_people_or_groups) else s.take(3).map { app.store.senderName(senderOf(it)) }.joinToString(", ") + if (s.size > 3) " +${s.size - 3}" else ""
    val public = uz.messa.app.ui.profile.rememberPhotoSetter { f -> app.td.send(TdApi.SetProfilePhoto(TdApi.InputChatPhotoStatic(TdApi.InputFileLocal(f.path)), true)) }
    Page(t(kind.title)) {
        val s = st
        if (s == null) { if (loaded) Note(t(R.string.couldnt_load)) else Box(Modifier.fillMaxWidth().height(200.dp), Alignment.Center) { LoadingIndicator() }; return@Page }
        SectionTitle(t(if (kind.see) R.string.who_can_see else R.string.who_can_do))
        SegmentedGroup(privacyNames().mapIndexed { i, n -> Row3(n, leading = { RadioButton(s.base == i, null) }) { if (s.base != i) save(s.copy(base = i)) } })
        SectionTitle(t(R.string.exceptions), Modifier.padding(top = 8.dp))
        SegmentedGroup(buildList {
            if (s.base != 0) add(Row3(t(R.string.always_allow), who(s.allow), R.drawable.ic_person_add, value = s.allow.size.takeIf { it > 0 }?.toString()) { pick = true })
            if (s.base != 2) add(Row3(t(R.string.never_allow), who(s.deny), R.drawable.ic_block, value = s.deny.size.takeIf { it > 0 }?.toString()) { pick = false })
            // Bu qoidani Telegram faqat guruhga qo'shish bandida qabul qiladi
            if (kind == PrivacyKind.Invites && s.base != 0) add(Row3(t(R.string.allow_premium_users), icon = R.drawable.ic_workspace_premium, checked = s.premium) { save(s.copy(premium = !s.premium)) })
        })
        Note(t(R.string.exceptions_note))
        if (kind == PrivacyKind.Photo && s.base != 0) {
            SegmentedGroup(listOf(Row3(t(R.string.public_photo), t(R.string.public_photo_text), R.drawable.ic_photo_camera, onClick = public)), Modifier.padding(top = 8.dp))
        }
    }
    val s = st
    pick?.let { yes ->
        if (s != null) PeoplePicker(t(if (yes) R.string.always_allow else R.string.never_allow), t(R.string.save), { pick = null }, if (yes) s.allow else s.deny, groups = true, allowEmpty = true, note = t(kind.title)) { l -> save(if (yes) s.allowing(l) else s.denying(l)) }
    }
}
