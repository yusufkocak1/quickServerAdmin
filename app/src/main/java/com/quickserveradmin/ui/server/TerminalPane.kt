package com.quickserveradmin.ui.server

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import android.widget.Toast
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quickserveradmin.terminal.TerminalSession
import com.quickserveradmin.QsaApplication
import com.quickserveradmin.data.Snippet
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import com.quickserveradmin.terminal.Palette
import com.quickserveradmin.terminal.TerminalKey
import com.quickserveradmin.terminal.controlCharacter

private const val INPUT_SENTINEL = " "

@Composable
fun TerminalPane(viewModel: ServerViewModel) {
    val shell by viewModel.shell.collectAsStateWithLifecycle()
    val shells by viewModel.shells.collectAsStateWithLifecycle()
    val activeIndex by viewModel.activeShellIndex.collectAsStateWithLifecycle()
    val fontSize by viewModel.fontSize.collectAsStateWithLifecycle()
    val snippets by (LocalContext.current.applicationContext as QsaApplication).snippets.snippets.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        SessionTabs(
            count = shells.size,
            selected = activeIndex,
            onSelect = viewModel::selectShell,
            onClose = viewModel::closeShell,
            onAdd = viewModel::newShell,
        )
        Box(Modifier.weight(1f)) {
            TerminalView(
                shell = shell,
                fontSize = fontSize,
                onSizeChanged = viewModel::onTerminalSize,
                onRestart = viewModel::restartShell,
                snippets = snippets,
            )
        }
    }
}

@Composable
fun SessionTabs(count: Int, selected: Int, onSelect: (Int) -> Unit, onClose: (Int) -> Unit, onAdd: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(count) { index ->
                InputChip(
                    selected = index == selected,
                    onClick = { onSelect(index) },
                    label = { Text("Oturum ${index + 1}") },
                    trailingIcon = if (count > 1) {
                        {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Oturumu kapat",
                                modifier = Modifier.size(16.dp).clickable { onClose(index) },
                            )
                        }
                    } else {
                        null
                    },
                )
            }
            IconButton(onClick = onAdd, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Add, contentDescription = "Yeni oturum")
            }
        }
    }
}

@Composable
fun TerminalView(
    shell: TerminalSession?,
    fontSize: Float,
    onSizeChanged: (Int, Int) -> Unit,
    onRestart: () -> Unit,
    closedMessage: String = "Oturum kapandı",
    snippets: List<Snippet> = emptyList(),
) {
    var snippetSheetOpen by remember { mutableStateOf(false) }
    val terminalColors = terminalColorsFor(com.quickserveradmin.ui.theme.LocalAppStyle.current)
    androidx.compose.runtime.SideEffect {
        Palette.foreground = terminalColors.first
        Palette.background = terminalColors.second
    }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var ctrlActive by remember { mutableStateOf(false) }
    var altActive by remember { mutableStateOf(false) }
    var followOutput by remember { mutableStateOf(true) }
    var menuOpen by remember { mutableStateOf(false) }
    var selectingText by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    fun pasteFromClipboard() {
        val text = clipboard.getText()?.text
        if (text.isNullOrEmpty()) {
            Toast.makeText(context, "Panoda yapıştırılacak metin yok", Toast.LENGTH_SHORT).show()
        } else {
            followOutput = true
            shell?.paste(text)
        }
    }

    val style = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = fontSize.sp,
        lineHeight = (fontSize * 1.25f).sp,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        color = Color(terminalColors.first),
    )

    fun sendTyped(text: String) {
        val session = shell ?: return
        followOutput = true
        var payload = text.replace('\n', '\r')
        if (ctrlActive && payload.length == 1) {
            controlCharacter(payload[0])?.let { payload = it }
            ctrlActive = false
        }
        if (altActive) {
            payload = "\u001b$payload"
            altActive = false
        }
        session.send(payload)
    }

    fun sendKey(key: TerminalKey) {
        followOutput = true
        shell?.sendKey(key)
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(terminalColors.second))
                .padding(horizontal = 4.dp)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            focusRequester.requestFocus()
                            keyboard?.show()
                        },
                        onLongPress = { menuOpen = true },
                    )
                },
        ) {
            val measurer = rememberTextMeasurer()
            val cellSize = remember(fontSize) {
                val sample = measurer.measure("W".repeat(100), style)
                sample.size.width / 100f to sample.size.height
            }
            val cols = (constraints.maxWidth / cellSize.first).toInt().coerceAtLeast(20)
            val rows = (constraints.maxHeight / cellSize.second).coerceAtLeast(5)
            LaunchedEffect(cols, rows) { onSizeChanged(cols, rows) }

            val lineHeight = with(LocalDensity.current) { cellSize.second.toDp() }
            shell?.let { TerminalOutput(it, style, lineHeight, followOutput, onFollowChange = { f -> followOutput = f }) }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("Yapıştır") },
                    leadingIcon = { Icon(Icons.Default.ContentPaste, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        pasteFromClipboard()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Seç ve kopyala") },
                    leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        selectingText = true
                    },
                )
            }
        }

        val current = shell
        if (current != null) {
            val closed by current.closed.collectAsStateWithLifecycle()
            if (closed) {
                Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(closedMessage, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
                    TextButton(onClick = onRestart) { Text("Yeni oturum") }
                }
            }
        }

        KeyBar(
            ctrlActive = ctrlActive,
            altActive = altActive,
            onCtrl = { ctrlActive = !ctrlActive },
            onAlt = { altActive = !altActive },
            onKey = ::sendKey,
            onText = ::sendTyped,
            onPaste = ::pasteFromClipboard,
            onSnippets = { snippetSheetOpen = true },
        )

        HiddenInput(
            focusRequester = focusRequester,
            onText = ::sendTyped,
            onKey = ::sendKey,
            onControl = { shell?.send(it) },
        )
    }

    if (snippetSheetOpen) {
        SnippetSheet(
            snippets = snippets,
            onDismiss = { snippetSheetOpen = false },
            onRun = { snippet ->
                snippetSheetOpen = false
                followOutput = true
                shell?.send(snippet.command + if (snippet.runImmediately) "\r" else "")
            },
        )
    }

    val selectable = shell
    if (selectingText && selectable != null) {
        SelectTextDialog(selectable, onDismiss = { selectingText = false })
    }

    LaunchedEffect(shell) {
        if (shell != null) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
}

@Composable
private fun TerminalOutput(
    shell: TerminalSession,
    style: TextStyle,
    lineHeight: androidx.compose.ui.unit.Dp,
    followOutput: Boolean,
    onFollowChange: (Boolean) -> Unit,
) {
    val snapshot by shell.snapshot.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val frame = snapshot
    val lines = remember(frame) { frame.scrollback + frame.screen }
    val total = lines.size

    LaunchedEffect(snapshot.version, followOutput) {
        if (followOutput && total > 0) listState.scrollToItem(total - 1)
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) onFollowChange(!listState.canScrollForward)
        }
    }

    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        items(total) { index ->
            val line = lines.getOrNull(index) ?: return@items
            Text(
                text = line,
                style = style,
                softWrap = false,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                modifier = Modifier.fillMaxWidth().height(lineHeight),
            )
        }
    }
}

@Composable
private fun KeyBar(
    ctrlActive: Boolean,
    altActive: Boolean,
    onCtrl: () -> Unit,
    onAlt: () -> Unit,
    onKey: (TerminalKey) -> Unit,
    onText: (String) -> Unit,
    onPaste: () -> Unit,
    onSnippets: () -> Unit,
) {
    Surface(tonalElevation = 3.dp) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onSnippets, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.Bolt, contentDescription = "Hazır komutlar")
            }
            IconButton(onClick = onPaste, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.ContentPaste, contentDescription = "Yapıştır")
            }
            KeyButton("ESC") { onKey(TerminalKey.ESCAPE) }
            KeyButton("TAB") { onKey(TerminalKey.TAB) }
            FilterChip(selected = ctrlActive, onClick = onCtrl, label = { Text("CTRL") })
            FilterChip(selected = altActive, onClick = onAlt, label = { Text("ALT") })
            listOf(TerminalKey.LEFT, TerminalKey.UP, TerminalKey.DOWN, TerminalKey.RIGHT).forEach { key ->
                KeyButton(key.label) { onKey(key) }
            }
            listOf("|", "/", "-", "~", "$", "*").forEach { symbol -> KeyButton(symbol) { onText(symbol) } }
            listOf(TerminalKey.HOME, TerminalKey.END, TerminalKey.PAGE_UP, TerminalKey.PAGE_DOWN, TerminalKey.DELETE).forEach { key ->
                KeyButton(key.label) { onKey(key) }
            }
            KeyButton("^C") { onText("\u0003") }
        }
    }
}

@Composable
private fun KeyButton(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.height(40.dp)) {
        Text(label, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun HiddenInput(
    focusRequester: FocusRequester,
    onText: (String) -> Unit,
    onKey: (TerminalKey) -> Unit,
    onControl: (String) -> Unit,
) {
    var value by remember { mutableStateOf(TextFieldValue(INPUT_SENTINEL, TextRange(INPUT_SENTINEL.length))) }

    BasicTextField(
        value = value,
        onValueChange = { updated ->
            val text = updated.text
            if (text.startsWith(INPUT_SENTINEL)) {
                val typed = text.substring(INPUT_SENTINEL.length)
                if (typed.isNotEmpty()) onText(typed)
            } else if (text.length < INPUT_SENTINEL.length) {
                onKey(TerminalKey.BACKSPACE)
            } else {
                onText(text)
            }
            value = TextFieldValue(INPUT_SENTINEL, TextRange(INPUT_SENTINEL.length))
        },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.None,
        ),
        modifier = Modifier
            .size(1.dp)
            .alpha(0f)
            .focusRequester(focusRequester)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val special = when (event.key) {
                    Key.DirectionUp -> TerminalKey.UP
                    Key.DirectionDown -> TerminalKey.DOWN
                    Key.DirectionLeft -> TerminalKey.LEFT
                    Key.DirectionRight -> TerminalKey.RIGHT
                    Key.Escape -> TerminalKey.ESCAPE
                    Key.Tab -> TerminalKey.TAB
                    Key.MoveHome -> TerminalKey.HOME
                    Key.MoveEnd -> TerminalKey.END
                    Key.PageUp -> TerminalKey.PAGE_UP
                    Key.PageDown -> TerminalKey.PAGE_DOWN
                    Key.Delete -> TerminalKey.DELETE
                    Key.Enter, Key.NumPadEnter -> TerminalKey.ENTER
                    Key.Backspace -> TerminalKey.BACKSPACE
                    else -> null
                }
                when {
                    special != null -> {
                        onKey(special)
                        true
                    }
                    event.isCtrlPressed && event.nativeKeyEvent.getUnicodeChar(0) > 0 -> {
                        controlCharacter(event.nativeKeyEvent.getUnicodeChar(0).toChar())?.let(onControl)
                        true
                    }
                    else -> false
                }
            },
    )
}

@Composable
private fun SelectTextDialog(shell: TerminalSession, onDismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val text = remember {
        val snapshot = shell.snapshot.value
        (snapshot.scrollback + snapshot.screen).takeLast(1000).joinToString("\n") { it.text.trimEnd() }.trimEnd()
    }
    val scroll = rememberScrollState()
    LaunchedEffect(Unit) { scroll.scrollTo(scroll.maxValue) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(12.dp), shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxSize()) {
                Text(
                    "Kopyalamak istediğin yeri basılı tutup seç",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(16.dp),
                )
                SelectionContainer(
                    Modifier.weight(1f).fillMaxWidth().background(Color(Palette.background)).verticalScroll(scroll).padding(8.dp),
                ) {
                    Text(text, color = Color(Palette.foreground), fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }
                Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(text))
                        Toast.makeText(context, "Tüm çıktı kopyalandı", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }) { Text("Tümünü kopyala") }
                    TextButton(onClick = onDismiss) { Text("Kapat") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SnippetSheet(snippets: List<Snippet>, onDismiss: () -> Unit, onRun: (Snippet) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text("Hazır komutlar", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            if (snippets.isEmpty()) {
                Text(
                    "Henüz kayıtlı komut yok. Ayarlar → Hazır komutlar bölümünden ekleyebilirsin.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            }
            LazyColumn {
                items(snippets.size) { index ->
                    val snippet = snippets[index]
                    ListItem(
                        modifier = Modifier.clickable { onRun(snippet) },
                        headlineContent = { Text(snippet.name) },
                        supportingContent = {
                            Text(snippet.command, fontFamily = FontFamily.Monospace, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        },
                        trailingContent = {
                            Text(
                                if (snippet.runImmediately) "Çalıştır" else "Yaz",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }
        }
    }
}

fun terminalColorsFor(style: com.quickserveradmin.ui.theme.AppStyle): Pair<Int, Int> = when (style) {
    com.quickserveradmin.ui.theme.AppStyle.MATRIX -> 0xFF00FF41.toInt() to 0xFF000000.toInt()
    com.quickserveradmin.ui.theme.AppStyle.MIDNIGHT -> Palette.DEFAULT_FOREGROUND to 0xFF000000.toInt()
    else -> Palette.DEFAULT_FOREGROUND to Palette.DEFAULT_BACKGROUND
}
