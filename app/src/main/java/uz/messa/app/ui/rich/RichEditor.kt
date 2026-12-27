package uz.messa.app.ui.rich

import android.content.Context
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import uz.messa.app.ui.common.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import uz.messa.app.R
import uz.messa.app.i18n.t
import uz.messa.app.messa
import uz.messa.app.td.TdException
import uz.messa.app.td.title
import uz.messa.app.ui.LocalNav
import uz.messa.app.ui.Route
import uz.messa.app.ui.chat.attach
import uz.messa.app.ui.chat.sliceText
import uz.messa.app.ui.common.BackButton
import uz.messa.app.ui.common.Ic
import uz.messa.app.ui.common.IcButton
import uz.messa.app.ui.common.toast
import uz.messa.app.ui.stories.Connected
import java.io.File

/** InputPageBlock -> PageBlock, jonli ko'rinish uchun. */
fun preview(b: TdApi.InputPageBlock): TdApi.PageBlock = when (b) {
    is TdApi.InputPageBlockSectionHeading -> TdApi.PageBlockSectionHeading(b.text, b.size)
    is TdApi.InputPageBlockParagraph -> TdApi.PageBlockParagraph(b.text)
    is TdApi.InputPageBlockPreformatted -> TdApi.PageBlockPreformatted(b.text, b.language)
    is TdApi.InputPageBlockDivider -> TdApi.PageBlockDivider()
    is TdApi.InputPageBlockMathematicalExpression -> TdApi.PageBlockMathematicalExpression(b.expression)
    is TdApi.InputPageBlockBlockQuote -> TdApi.PageBlockBlockQuote(b.blocks.map { preview(it) }.toTypedArray(), b.credit)
    is TdApi.InputPageBlockExpandableBlockQuote -> TdApi.PageBlockExpandableBlockQuote(b.blocks.map { preview(it) }.toTypedArray(), b.credit)
    is TdApi.InputPageBlockDetails -> TdApi.PageBlockDetails(b.header, b.blocks.map { preview(it) }.toTypedArray(), b.isOpen)
    is TdApi.InputPageBlockList -> TdApi.PageBlockList(b.items.map { i -> TdApi.PageBlockListItem(if (i.value > 0) "${i.value}." else "•", i.blocks.map { preview(it) }.toTypedArray(), i.hasCheckbox, i.isChecked, i.value, i.type) }.toTypedArray())
    is TdApi.InputPageBlockTable -> TdApi.PageBlockTable(b.caption, b.cells, b.isBordered, b.isStriped, b.isCompact)
    else -> TdApi.PageBlockUnsupported()
}

/** Yuborilmagan matn qurilmada saqlanadi: tasodifan chiqib ketilsa yo'qolmaydi. */
private class Draft(context: Context, r: Route.RichEditor) {
    private val p = context.getSharedPreferences("rich_drafts", Context.MODE_PRIVATE)
    private val key = "${r.chatId}:${r.topicId}"
    val text: String get() = p.getString(key, "").orEmpty()
    val photos: Map<String, RichPhoto> get() = p.getString("$key:p", "").orEmpty().lines().mapNotNull { l -> l.split('\t').takeIf { it.size == 4 && File(it[1]).exists() }?.let { it[0] to RichPhoto(it[1], it[2].toInt(), it[3].toInt()) } }.toMap()
    fun save(text: String, photos: Map<String, RichPhoto>) = p.edit().apply {
        if (text.isBlank()) { remove(key); remove("$key:p") } else { putString(key, text); putString("$key:p", photos.entries.joinToString("\n") { (k, v) -> "$k\t${v.path}\t${v.width}\t${v.height}" }) }
    }.apply()
}

@OptIn(ExperimentalFoundationApi::class, FlowPreview::class)
@Composable
fun RichEditorScreen(r: Route.RichEditor) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val app = context.messa
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    val chat = app.store.chats[r.chatId]
    // Maxfiy chat matni diskda qolmasligi kerak
    val draft = remember { if (chat?.type is TdApi.ChatTypeSecret) null else Draft(context, r) }
    val text = rememberTextFieldState(draft?.text.orEmpty())
    var photos by remember { mutableStateOf(draft?.photos.orEmpty()) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(tab) { if (tab == 0) runCatching { focus.requestFocus() } }
    LaunchedEffect(Unit) { snapshotFlow { text.text.toString() to photos }.debounce(600).collect { (s, p) -> if (!sent) draft?.save(s, p) } }
    DisposableEffect(Unit) { onDispose { if (!sent) draft?.save(text.text.toString(), photos) } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val f = attach(context, uri, false)?.file
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (f != null) BitmapFactory.decodeFile(f.path, o)
            if (f == null || o.outWidth <= 0) { context.toast(t(R.string.some_files_couldn_t_be_read)); return@launch }
            val id = generateSequence(1) { it + 1 }.map { "photo$it" }.first { it !in photos }
            photos = photos + (id to RichPhoto(f.path, o.outWidth, o.outHeight))
            text.block("![]($id)\n")
        }
    }
    fun send(rich: Boolean, silent: Boolean = false) {
        val blocks = parseBlocks(text.text.toString(), photos)
        if (blocks.isEmpty() || busy) return
        busy = true
        scope.launch {
            try {
                val topic = if (r.topicId != 0) TdApi.MessageTopicForum(r.topicId) else null
                val opt = TdApi.MessageSendOptions(null, silent, false, false, false, 0, false, null, 0, 0, false)
                suspend fun post(x: TdApi.InputMessageContent) = app.td.send(TdApi.SendMessage(r.chatId, topic, null, opt, null, x))
                if (rich) post(TdApi.InputMessageRichMessage(TdApi.InputRichMessage(TdApi.RichMessageSourceBlocks(blocks.toTypedArray()), false, true), false))
                else {
                    blocks.filterIsInstance<TdApi.InputPageBlockPhoto>().forEach { post(TdApi.InputMessagePhoto(it.photo, PlainWriter().write(listOf(TdApi.InputPageBlockParagraph(it.caption.text))), false, null, false)) }
                    val f = PlainWriter().write(blocks.filter { it !is TdApi.InputPageBlockPhoto })
                    splitPoints(f.text).forEach { post(TdApi.InputMessageText(sliceText(f, it.first, it.last + 1), null, false)) }
                }
                sent = true; draft?.save("", emptyMap()); nav.back()
            } catch (e: TdException) { if (rich && e.message.orEmpty().contains("PREMIUM")) sheet = "premium" else context.toast(e.message.orEmpty()) }
            busy = false
        }
    }
    val empty by remember { derivedStateOf { text.text.isBlank() } }
    Scaffold(
        topBar = {
            TopAppBar(
                { Text(t(R.string.rich_message_2), style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1) }, navigationIcon = { BackButton { nav.back() } },
                subtitle = { chat?.let { Text(app.store.title(it), maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                actions = {
                    IcButton(R.drawable.ic_undo, t(R.string.undo_edit), enabled = text.undoState.canUndo, tint = c.onSurface.copy(alpha = if (text.undoState.canUndo) 1f else .35f)) { text.undoState.undo() }
                    IcButton(R.drawable.ic_redo, t(R.string.redo_edit), enabled = text.undoState.canRedo, tint = c.onSurface.copy(alpha = if (text.undoState.canRedo) 1f else .35f)) { text.undoState.redo() }
                    Box(Modifier.padding(end = 8.dp)) {
                        val on = !empty && !busy
                        // Bosish - yuborish, uzoq bosish - boshqa usullar
                        Box(Modifier.size(56.dp, 44.dp).clip(CircleShape).background(if (on) c.primary else c.surfaceContainerHighest).combinedClickable(on, onLongClick = { menu = true }) { send(true) }, Alignment.Center) {
                            if (busy) LoadingIndicator(Modifier.size(32.dp)) else Ic(R.drawable.ic_send_fill, t(R.string.send), tint = if (on) c.onPrimary else c.onSurfaceVariant)
                        }
                        DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.large) {
                            DropdownMenuItem({ Text(t(R.string.send_silently)) }, { menu = false; send(true, true) }, leadingIcon = { Ic(R.drawable.ic_notifications_off) })
                            DropdownMenuItem({ Text(t(R.string.rich_send_plain)) }, { menu = false; send(false) }, leadingIcon = { Ic(R.drawable.ic_chat) })
                        }
                    }
                },
            )
        },
    ) { p ->
        Box(Modifier.fillMaxSize().padding(p).imePadding()) {
            Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
                Connected(listOf(t(R.string.write), t(R.string.appearance)), tab) { tab = it }
                if (tab == 0) Editor(text, focus) else Preview(text.text.toString(), photos)
            }
            if (tab == 0) Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedVisibility(empty) { Templates { text.setTextAndPlaceCursorAtEnd(it) } }
                Tools(text, { sheet = "blocks" }) { sheet = "link" }
            }
        }
    }
    when (sheet) {
        "blocks" -> BlocksSheet({ sheet = "" }, { sheet = ""; pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { f -> sheet = ""; text.f() }
        "link" -> LinkDialog(text) { sheet = "" }
        "premium" -> ModalBottomSheet({ sheet = "" }) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                Ic(R.drawable.ic_workspace_premium, null, Modifier.size(56.dp), c.primary)
                Text(t(R.string.telegram_premium_is_required_to_send_ric), style = MaterialTheme.typography.titleLargeEmphasized, textAlign = TextAlign.Center)
                Text(t(R.string.rich_plain_text), color = c.onSurfaceVariant, textAlign = TextAlign.Center)
                Button({ sheet = ""; send(false) }, ButtonDefaults.shapes(), Modifier.fillMaxWidth().height(56.dp)) { Text(t(R.string.rich_send_plain), style = MaterialTheme.typography.titleMediumEmphasized) }
                FilledTonalButton({ sheet = ""; nav.go(Route.Premium) }, ButtonDefaults.shapes(), Modifier.fillMaxWidth().height(56.dp)) { Text(t(R.string.premium_about)) }
            }
        }
    }
}

/** Matn maydoni: formatlash yozilayotgan paytning o'zida ko'rinadi. */
@Composable
private fun Editor(text: TextFieldState, focus: FocusRequester) {
    val c = MaterialTheme.colorScheme
    val base = MaterialTheme.typography.bodyLarge
    val styles = remember(c) {
        mapOf(
            Kind.Syntax to SpanStyle(color = c.outline), Kind.H1 to SpanStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold), Kind.H2 to SpanStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold), Kind.H3 to SpanStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
            Kind.Bold to SpanStyle(fontWeight = FontWeight.Bold), Kind.Italic to SpanStyle(fontStyle = FontStyle.Italic), Kind.Underline to SpanStyle(textDecoration = TextDecoration.Underline), Kind.Strike to SpanStyle(textDecoration = TextDecoration.LineThrough),
            Kind.Spoiler to SpanStyle(background = c.onSurfaceVariant.copy(alpha = .28f)), Kind.Marked to SpanStyle(background = c.tertiaryContainer, color = c.onTertiaryContainer),
            Kind.Code to SpanStyle(fontFamily = FontFamily.Monospace, background = c.surfaceContainerHighest), Kind.Block to SpanStyle(fontFamily = FontFamily.Monospace, background = c.surfaceContainerHighest), Kind.Math to SpanStyle(fontFamily = FontFamily.Serif, color = c.tertiary),
            Kind.Link to SpanStyle(color = c.primary), Kind.Quote to SpanStyle(color = c.onSurfaceVariant, fontStyle = FontStyle.Italic), Kind.Photo to SpanStyle(color = c.onPrimaryContainer, background = c.primaryContainer),
        )
    }
    val paint = remember(styles) { OutputTransformation { val n = length; pieces(asCharSequence().toString()).forEach { x -> if (x.end <= n) styles[x.kind]?.let { addStyle(it, x.start, x.end) } } } }
    BasicTextField(
        text, Modifier.fillMaxSize().focusRequester(focus).padding(horizontal = 20.dp), inputTransformation = ContinueLists, outputTransformation = paint,
        textStyle = base.copy(color = c.onSurface, lineHeight = TextUnit.Unspecified), cursorBrush = SolidColor(c.primary), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        // Oxirgi qatorlar suzuvchi panel ostida qolmasligi uchun
        decorator = { inner -> Box(Modifier.padding(top = 8.dp, bottom = 88.dp)) { if (text.text.isEmpty()) Text(t(R.string.rich_hint), color = c.outline, style = base); inner() } },
    )
}

/** Chatda qanday chiqishi: o'z xabarim pufagida. */
@Composable
private fun Preview(text: String, photos: Map<String, RichPhoto>) {
    val blocks = remember(text, photos) { parseBlocks(text, photos) }
    val c = MaterialTheme.colorScheme
    if (blocks.isEmpty()) { uz.messa.app.ui.common.EmptyState(R.drawable.ic_auto_awesome, t(R.string.rich_preview_empty)); return }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 28.dp, end = 12.dp, top = 8.dp, bottom = 24.dp), horizontalAlignment = Alignment.End) {
        Surface(Modifier.widthIn(max = 420.dp), RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp), c.primaryContainer, c.onPrimaryContainer) {
            MaterialTheme(uz.messa.app.ui.chat.ownBubble(c)) { Column(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
                blocks.forEach { b ->
                    if (b is TdApi.InputPageBlockPhoto) {
                        val path = (b.photo.photo as TdApi.InputFileLocal).path
                        AsyncImage(File(path), null, Modifier.fillMaxWidth().padding(horizontal = 6.dp).aspectRatio((b.photo.width.toFloat() / b.photo.height.coerceAtLeast(1)).coerceIn(.7f, 2.5f)).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop)
                        if (b.caption.text.plain().isNotEmpty()) Block(TdApi.PageBlockFooter(b.caption.text), RichActions({}, {}), c.onPrimaryContainer, 0)
                    } else Block(preview(b), RichActions({}, {}), c.onPrimaryContainer, 0)
                }
            } }
        }
    }
}

@Composable
private fun Templates(set: (String) -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 10.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
    val c = MaterialTheme.colorScheme
    listOf(Triple(R.drawable.ic_campaign, R.string.rich_tpl_news, R.string.rich_tpl_news_text), Triple(R.drawable.ic_checklist, R.string.rich_tpl_tasks, R.string.rich_tpl_tasks_text), Triple(R.drawable.ic_table_chart, R.string.rich_tpl_table, R.string.rich_tpl_table_text)).forEach { (icon, name, body) ->
        val s = t(body)
        Row(Modifier.clip(CircleShape).background(c.secondaryContainer).clickable { set(s) }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Ic(icon, null, Modifier.size(18.dp), c.onSecondaryContainer); Text(t(name), Modifier.padding(start = 6.dp), color = c.onSecondaryContainer, style = MaterialTheme.typography.labelLargeEmphasized)
        }
    }
}

/** Suzuvchi asboblar: "+" blok qo'shadi, qolganlari tanlangan matnni formatlaydi va faolligini ko'rsatadi. */
@Composable
private fun Tools(text: TextFieldState, blocks: () -> Unit, link: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val active by remember { derivedStateOf { val s = text.selection; pieces(text.text.toString()).filter { it.start <= s.min && it.end >= s.max }.map { it.kind }.toSet() } }
    Surface(shape = CircleShape, color = c.primaryContainer, contentColor = c.onPrimaryContainer, shadowElevation = 6.dp) {
        Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(c.primary).clickable(onClick = blocks), Alignment.Center) { Ic(R.drawable.ic_add, t(R.string.rich_add_block), tint = c.onPrimary) }
            Row(Modifier.weight(1f, false).horizontalScroll(rememberScrollState()).padding(start = 4.dp), Arrangement.spacedBy(2.dp)) {
                @Composable fun b(icon: Int, name: Int, on: Boolean, f: () -> Unit) = Box(Modifier.size(44.dp).clip(if (on) RoundedCornerShape(14.dp) else CircleShape).background(if (on) c.primary.copy(alpha = .2f) else Color.Transparent).clickable(onClick = f), Alignment.Center) { Ic(icon, t(name)) }
                b(R.drawable.ic_title, R.string.rich_heading, active.any { it == Kind.H1 || it == Kind.H2 || it == Kind.H3 }) { text.heading() }
                b(R.drawable.ic_format_bold, R.string.rich_bold, Kind.Bold in active) { text.toggle("**") }
                b(R.drawable.ic_format_italic, R.string.rich_italic, Kind.Italic in active) { text.toggle("*") }
                b(R.drawable.ic_format_underlined, R.string.rich_underline, Kind.Underline in active) { text.toggle("__") }
                b(R.drawable.ic_format_strikethrough, R.string.rich_strike, Kind.Strike in active) { text.toggle("~~") }
                b(R.drawable.ic_link, R.string.link, false, link)
                b(R.drawable.ic_visibility_off, R.string.spoiler, Kind.Spoiler in active) { text.toggle("||") }
                b(R.drawable.ic_ink_highlighter, R.string.rich_highlight, Kind.Marked in active) { text.toggle("==") }
                b(R.drawable.ic_code, R.string.code, Kind.Code in active) { text.toggle("`") }
                b(R.drawable.ic_functions, R.string.rich_formula, Kind.Math in active) { text.toggle("$") }
            }
        }
    }
}

@Composable
private fun BlocksSheet(close: () -> Unit, photo: () -> Unit, insert: (TextFieldState.() -> Unit) -> Unit) {
    val c = MaterialTheme.colorScheme
    var table by remember { mutableStateOf(false) }
    val head = t(R.string.rich_details_title); val col = t(R.string.rich_column)
    ModalBottomSheet(close) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp), Arrangement.spacedBy(8.dp)) {
            Text(if (table) t(R.string.table) else t(R.string.rich_add_block), Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.titleLargeEmphasized)
            if (table) TablePicker { rows, cols ->
                insert {
                    val h = (1..cols).joinToString(" | ", "| ", " |") { "$col $it" }
                    block(h + "\n" + "|---".repeat(cols) + "|\n" + ("|   ".repeat(cols) + "|\n").repeat(rows - 1), 2)
                }
            } else {
                val all = listOf<Triple<Int, String, () -> Unit>>(
                    Triple(R.drawable.ic_add_photo_alternate, t(R.string.photo_short), photo),
                    Triple(R.drawable.ic_title, t(R.string.rich_heading)) { insert { lines { "## " } } },
                    Triple(R.drawable.ic_table_chart, t(R.string.table)) { table = true },
                    Triple(R.drawable.ic_format_list_bulleted, t(R.string.rich_bullets)) { insert { lines { "- " } } },
                    Triple(R.drawable.ic_format_list_numbered, t(R.string.rich_numbers)) { insert { lines { "${it + 1}. " } } },
                    Triple(R.drawable.ic_checklist, t(R.string.rich_checks)) { insert { lines { "- [ ] " } } },
                    Triple(R.drawable.ic_format_quote, t(R.string.rich_quote)) { insert { lines { "> " } } },
                    Triple(R.drawable.ic_unfold_more, t(R.string.rich_quote_long)) { insert { lines { if (it == 0) "**> " else "> " } } },
                    Triple(R.drawable.ic_view_list, t(R.string.rich_details)) { insert { block("::: $head\n\n:::\n", 5 + head.length) } },
                    Triple(R.drawable.ic_data_object, t(R.string.rich_code_block)) { insert { block("```\n\n```\n", 4) } },
                    Triple(R.drawable.ic_functions, t(R.string.rich_formula)) { insert { block("$$  $$\n", 3) } },
                    Triple(R.drawable.ic_horizontal_rule, t(R.string.rich_divider)) { insert { block("---\n") } },
                )
                all.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (icon, name, f) ->
                            Column(Modifier.weight(1f).height(92.dp).clip(RoundedCornerShape(24.dp)).background(c.surfaceContainerHigh).clickable(onClick = f).padding(8.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                                Ic(icon, null, Modifier.size(28.dp), c.primary)
                                Text(name, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMediumEmphasized, textAlign = TextAlign.Center, maxLines = 2)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Jadval o'lchami katakchani bosib tanlanadi. */
@Composable
private fun TablePicker(done: (Int, Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    var rows by remember { mutableIntStateOf(3) }
    var cols by remember { mutableIntStateOf(2) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        for (y in 1..6) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (x in 1..5) Box(Modifier.size(52.dp, 36.dp).clip(RoundedCornerShape(10.dp)).background(if (x <= cols && y <= rows) (if (y == 1) c.primary else c.primaryContainer) else c.surfaceContainerHighest).clickable { rows = maxOf(y, 2); cols = x })
        }
        Button({ done(rows, cols) }, ButtonDefaults.shapes(), Modifier.fillMaxWidth().padding(top = 12.dp).height(56.dp), contentPadding = PaddingValues(horizontal = 24.dp)) { Text(t(R.string.rich_table_insert, cols, rows), style = MaterialTheme.typography.titleMediumEmphasized) }
    }
}

@Composable
private fun LinkDialog(text: TextFieldState, close: () -> Unit) {
    var name by remember { mutableStateOf(text.text.substring(text.selection.min, text.selection.max)) }
    var url by remember { mutableStateOf("") }
    val u = url.trim()
    AlertDialog(
        close, icon = { Ic(R.drawable.ic_link) }, title = { Text(t(R.string.link)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(t(R.string.rich_link_text)) }, singleLine = true, shape = MaterialTheme.shapes.large)
                OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), label = { Text("https://") }, singleLine = true, shape = MaterialTheme.shapes.large, keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri))
            }
        },
        confirmButton = {
            Button({
                val s = "[${name.replace("]", "").trim().ifEmpty { u }}]($u)"
                text.edit { val a = selection.min; replace(a, selection.max, s); selection = TextRange(a + s.length) }
                close()
            }, ButtonDefaults.shapes(), enabled = u.isNotEmpty() && u.none { it.isWhitespace() || it == ')' }) { Text(t(R.string.add)) }
        },
        dismissButton = { TextButton(close, ButtonDefaults.shapes()) { Text(t(R.string.cancel)) } },
    )
}
