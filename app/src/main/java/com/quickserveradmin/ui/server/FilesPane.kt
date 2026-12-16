package com.quickserveradmin.ui.server

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quickserveradmin.ssh.FilesState
import com.quickserveradmin.ssh.RemoteFile
import com.quickserveradmin.ssh.SftpBrowser

private sealed interface FileDialog {
    data object NewFolder : FileDialog
    data class Rename(val file: RemoteFile) : FileDialog
    data class Delete(val file: RemoteFile) : FileDialog
}

@Composable
fun FilesPane(viewModel: ServerViewModel) {
    val browser by viewModel.files.collectAsStateWithLifecycle()
    browser?.let { FileBrowser(it) }
}

@Composable
private fun FileBrowser(browser: SftpBrowser) {
    val state by browser.state.collectAsStateWithLifecycle()
    LaunchedEffect(browser) { if (browser.state.value.path.isEmpty()) browser.openHome() }
    val snackbar = remember { SnackbarHostState() }
    var dialog by remember { mutableStateOf<FileDialog?>(null) }
    var pendingDownload by remember { mutableStateOf<RemoteFile?>(null) }
    var editingFile by remember { mutableStateOf<RemoteFile?>(null) }

    editingFile?.let { file ->
        FileEditorScreen(browser, file, onClose = {
            editingFile = null
            browser.refresh()
        })
        return
    }

    val downloadLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val file = pendingDownload
        pendingDownload = null
        if (uri != null && file != null) browser.download(file, uri)
    }
    val uploadLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(browser::upload)
    }

    LaunchedEffect(state.message, state.error) {
        val text = state.error ?: state.message ?: return@LaunchedEffect
        snackbar.showSnackbar(text)
        browser.consumeMessage()
    }

    BackHandler(enabled = state.path.isNotEmpty() && state.path != "/" && state.path != state.home) { browser.goUp() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            PathBar(
                state = state,
                onUp = browser::goUp,
                onHome = { browser.open(state.home) },
                onRefresh = browser::refresh,
                onNewFolder = { dialog = FileDialog.NewFolder },
                onUpload = { uploadLauncher.launch(arrayOf("*/*")) },
            )
            if (state.loading && state.transfer == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyColumn(Modifier.fillMaxSize()) {
                items(state.entries, key = { it.path }) { file ->
                    FileRow(
                        file = file,
                        onOpen = { if (file.isDirectory) browser.open(file.path) },
                        onDownload = {
                            pendingDownload = file
                            downloadLauncher.launch(file.name)
                        },
                        onRename = { dialog = FileDialog.Rename(file) },
                        onEdit = { editingFile = file },
                        onDelete = { dialog = FileDialog.Delete(file) },
                    )
                    HorizontalDivider()
                }
                if (state.entries.isEmpty() && !state.loading) {
                    item { Text("Klasör boş", modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    state.transfer?.let { transfer ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text(transfer.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    if (transfer.total > 0) {
                        LinearProgressIndicator(
                            progress = { (transfer.done.toFloat() / transfer.total).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    Spacer(Modifier.height(8.dp))
                    val context = LocalContext.current
                    Text(
                        Formatter.formatFileSize(context, transfer.done) +
                            if (transfer.total > 0) " / " + Formatter.formatFileSize(context, transfer.total) else "",
                    )
                }
            },
            confirmButton = { TextButton(onClick = browser::cancelTransfer) { Text("İptal") } },
        )
    }

    when (val current = dialog) {
        FileDialog.NewFolder -> NameDialog("Yeni klasör", "", onDismiss = { dialog = null }) {
            browser.createDirectory(it)
            dialog = null
        }
        is FileDialog.Rename -> NameDialog("Yeniden adlandır", current.file.name, onDismiss = { dialog = null }) {
            browser.rename(current.file, it)
            dialog = null
        }
        is FileDialog.Delete -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Sil") },
            text = {
                Text(
                    if (current.file.isDirectory) "\"${current.file.name}\" klasörü ve içindeki her şey silinsin mi?"
                    else "\"${current.file.name}\" silinsin mi?",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    browser.delete(current.file)
                    dialog = null
                }) { Text("Sil", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Vazgeç") } },
        )
        null -> Unit
    }
}

@Composable
private fun PathBar(
    state: FilesState,
    onUp: () -> Unit,
    onHome: () -> Unit,
    onRefresh: () -> Unit,
    onNewFolder: () -> Unit,
    onUpload: () -> Unit,
) {
    Surface(tonalElevation = 2.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onUp, enabled = state.path != "/" && state.path.isNotEmpty()) {
                Icon(Icons.Default.ArrowUpward, contentDescription = "Üst klasör")
            }
            Text(
                state.path,
                modifier = Modifier.weight(1f),
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = onHome) { Icon(Icons.Default.Home, contentDescription = "Ev klasörü") }
            IconButton(onClick = onNewFolder) { Icon(Icons.Default.CreateNewFolder, contentDescription = "Yeni klasör") }
            IconButton(onClick = onUpload) { Icon(Icons.Default.Upload, contentDescription = "Dosya yükle") }
            IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, contentDescription = "Yenile") }
        }
    }
}

@Composable
private fun FileRow(
    file: RemoteFile,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onRename: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    val details = buildString {
        if (!file.isDirectory) append(Formatter.formatShortFileSize(context, file.size)).append(" · ")
        append(DateUtils.formatDateTime(context, file.modifiedSeconds * 1000, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_NUMERIC_DATE))
        append(" · ").append(file.permissions)
    }

    ListItem(
        modifier = Modifier.clickable { if (file.isDirectory) onOpen() else menuOpen = true },
        leadingContent = {
            Icon(
                when {
                    file.isLink -> Icons.Default.Link
                    file.isDirectory -> Icons.Default.Folder
                    else -> Icons.AutoMirrored.Filled.InsertDriveFile
                },
                contentDescription = null,
                tint = if (file.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        headlineContent = { Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(details, style = MaterialTheme.typography.bodySmall, maxLines = 1) },
        trailingContent = {
            Box {
                IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = "İşlemler") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (!file.isDirectory) {
                        if (file.size <= SftpBrowser.MAX_EDITABLE_BYTES) {
                            DropdownMenuItem(text = { Text("Düzenle") }, onClick = { menuOpen = false; onEdit() })
                        }
                        DropdownMenuItem(text = { Text("İndir") }, onClick = { menuOpen = false; onDownload() })
                    }
                    DropdownMenuItem(text = { Text("Yeniden adlandır") }, onClick = { menuOpen = false; onRename() })
                    DropdownMenuItem(text = { Text("Sil") }, onClick = { menuOpen = false; onDelete() })
                }
            }
        },
    )
}

@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    val valid = name.isNotBlank() && '/' !in name
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onConfirm(name.trim()) }, enabled = valid) { Text("Tamam") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}
