package uz.messa.app.ui.rich

import uz.messa.app.i18n.t
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.insert
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.messa
import uz.messa.app.td.TdException
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.common.BackButton
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.stories.Connected

/** InputPageBlock -> PageBlock, jonli ko'rinish uchun. */
fun preview(b: TdApi.InputPageBlock): TdApi.PageBlock = when (b) {
    is TdApi.InputPageBlockSectionHeading -> TdApi.PageBlockSectionHeading(b.text, b.size)
    is TdApi.InputPageBlockParagraph -> TdApi.PageBlockParagraph(b.text)
    is TdApi.InputPageBlockPreformatted -> TdApi.PageBlockPreformatted(b.text, b.language)
    is TdApi.InputPageBlockDivider -> TdApi.PageBlockDivider()
    is TdApi.InputPageBlockMathematicalExpression -> TdApi.PageBlockMathematicalExpression(b.expression)
    is TdApi.InputPageBlockBlockQuote -> TdApi.PageBlockBlockQuote(b.blocks.map { preview(it) }.toTypedArray(), b.credit)
    is TdApi.InputPageBlockList -> TdApi.PageBlockList(b.items.map { i -> TdApi.PageBlockListItem(if (i.value > 0) "${i.value}." else "•", i.blocks.map { preview(it) }.toTypedArray(), i.hasCheckbox, i.isChecked, i.value, i.type) }.toTypedArray())
    is TdApi.InputPageBlockTable -> TdApi.PageBlockTable(b.caption, b.cells, b.isBordered, b.isStriped, b.isCompact)
    else -> TdApi.PageBlockUnsupported()
}

private fun TextFieldState.wrap(mark: String, close: String = mark) = edit {
    val s = selection.min; val e = selection.max
    insert(e, close); insert(s, mark)
    selection = if (s == e) TextRange(s + mark.length) else TextRange(s + mark.length, e + mark.length)
}
private fun TextFieldState.line(prefix: String) = edit {
    val s = selection.min
    val start = asCharSequence().toString().lastIndexOf('\n', s - 1) + 1
    insert(start, prefix)
}
private fun TextFieldState.block(text: String) = edit { val s = selection.max; insert(s, (if (s > 0 && asCharSequence()[s - 1] != '\n') "\n" else "") + text) }

@Composable
fun RichEditorScreen(r: Route.RichEditor) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val td = context.messa.td
    val scope = rememberCoroutineScope()
    val text = rememberTextFieldState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    fun send() {
        val blocks = parseBlocks(text.text.toString())
        if (blocks.isEmpty() || busy) return
        busy = true
        scope.launch {
            try {
                val topic = if (r.topicId != 0) TdApi.MessageTopicForum(r.topicId) else null
                td.send(TdApi.SendMessage(r.chatId, topic, null, null, null, TdApi.InputMessageRichMessage(TdApi.InputRichMessage(TdApi.RichMessageSourceBlocks(blocks.toTypedArray()), false, true), false)))
                nav.back()
            } catch (e: TdException) { context.toast(if (e.message.orEmpty().contains("PREMIUM")) t(R.string.telegram_premium_is_required_to_send_ric) else e.message.orEmpty()) }
            busy = false
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                { Text(t(R.string.rich_message_2), style = MaterialTheme.typography.titleLargeEmphasized) }, navigationIcon = { BackButton { nav.back() } },
                actions = { FilledIconButton({ send() }, IconButtonDefaults.shapes(), enabled = text.text.isNotBlank() && !busy) { if (busy) LoadingIndicator() else Ic(R.drawable.ic_send_fill, t(R.string.send)) } },
            )
        },
    ) { p ->
        Box(Modifier.fillMaxSize().padding(p).imePadding()) {
            Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
                Connected(listOf(t(R.string.write), t(R.string.appearance)), tab) { tab = it }
                if (tab == 0) BasicTextField(
                    text, Modifier.fillMaxSize().padding(horizontal = 20.dp).padding(bottom = 88.dp), textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface), cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorator = { inner -> Box { if (text.text.isEmpty()) Text("# Sarlavha\n\nMatn, **qalin**, *kursiv*, ||spoyler||\n\n- [ ] vazifa\n- [x] bajarilgan\n\n| Nomi | Narxi |\n|---|---:|\n| Non | 4000 |\n\n$$ E = mc^2 $$", color = MaterialTheme.colorScheme.outline, style = MaterialTheme.typography.bodyLarge); inner() } },
                ) else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                    val blocks = remember(text.text.toString()) { parseBlocks(text.text.toString()).map { preview(it) } }
                    blocks.forEach { Block(it, RichActions({}, {}), MaterialTheme.colorScheme.onSurface, 0) }
                }
            }
            if (tab == 0) HorizontalFloatingToolbar(true, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp), colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors()) {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    @Composable fun b(label: String, f: () -> Unit) = TextButton(f, ButtonDefaults.shapes(), colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimaryContainer)) { Text(label, style = MaterialTheme.typography.labelLargeEmphasized) }
                    b("H") { text.line("## ") }; b("B") { text.wrap("**") }; b("I") { text.wrap("*") }; b("S") { text.wrap("~~") }; b("</>") { text.wrap("`") }; b(t(R.string.spoiler)) { text.wrap("||") }
                    b(t(R.string.list)) { text.line("- ") }; b(t(R.string.task)) { text.line("- [ ] ") }; b("❝") { text.line("> ") }; b(t(R.string.table)) { text.block("| A | B |\n|---|---|\n| 1 | 2 |\n") }; b(t(R.string.code)) { text.block("```\n\n```\n") }; b("∑") { text.wrap("$") }; b("―") { text.block("---\n") }
                }
            }
        }
    }
}
