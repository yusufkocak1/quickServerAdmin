package com.quickserveradmin.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.quickserveradmin.data.BackupCodec
import com.quickserveradmin.data.BackupData
import com.quickserveradmin.data.ServerRepository
import com.quickserveradmin.data.SnippetRepository
import com.quickserveradmin.ui.components.AppCard
import com.quickserveradmin.ui.components.IconBadge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(servers: ServerRepository, snippets: SnippetRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var busy by remember { mutableStateOf(false) }
    var askExportPassword by remember { mutableStateOf(false) }
    var exportPassword by remember { mutableStateOf<String?>(null) }
    var importBytes by remember { mutableStateOf<ByteArray?>(null) }
    var imported by remember { mutableStateOf<BackupData?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val password = exportPassword
        exportPassword = null
        if (uri == null || password == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.Default) {
                    val data = BackupData(createdAt = System.currentTimeMillis(), servers = servers.servers.value, snippets = snippets.snippets.value)
                    val bytes = BackupCodec.encrypt(data, password.toCharArray())
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("Dosya yazılamadı")
                }
                snackbar.showSnackbar("Yedek kaydedildi")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                snackbar.showSnackbar("Yedeklenemedi: ${e.message}")
            } finally {
                busy = false
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        importBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Yedekleme") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Default.Download)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Yedek oluştur", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Sunucular, kimlik bilgileri, kısayollar ve hazır komutlar senin belirlediğin parolayla şifrelenip tek dosyaya kaydedilir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(onClick = { askExportPassword = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Yedek oluştur") }
            }
            AppCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Default.Upload)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Yedekten geri yükle", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Başka bir telefondan aldığın .qsabackup dosyasını seç.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Dosya seç") }
            }
            Text(
                "Parolayı unutursan yedek açılamaz; parola hiçbir yerde saklanmaz.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
            if (busy) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
        }
    }

    if (askExportPassword) {
        PasswordDialog(
            title = "Yedek parolası",
            confirmLabel = "Devam",
            requireConfirmation = true,
            onDismiss = { askExportPassword = false },
            onConfirm = { password ->
                askExportPassword = false
                exportPassword = password
                exportLauncher.launch("quickserveradmin-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(Date()) + ".qsabackup")
            },
        )
    }

    importBytes?.let { bytes ->
        PasswordDialog(
            title = "Yedeğin parolası",
            confirmLabel = "Aç",
            requireConfirmation = false,
            onDismiss = { importBytes = null },
            onConfirm = { password ->
                busy = true
                scope.launch {
                    try {
                        imported = withContext(Dispatchers.Default) { BackupCodec.decrypt(bytes, password.toCharArray()) }
                        importBytes = null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        snackbar.showSnackbar(e.message ?: "Yedek açılamadı")
                    } finally {
                        busy = false
                    }
                }
            },
        )
    }

    imported?.let { data ->
        fun apply(replace: Boolean) {
            imported = null
            scope.launch {
                servers.replaceAll(if (replace) data.servers else BackupCodec.merge(servers.servers.value, data.servers))
                snippets.replaceAll(
                    if (replace) data.snippets else snippets.snippets.value + data.snippets.filter { s -> snippets.snippets.value.none { it.id == s.id } },
                )
                snackbar.showSnackbar("${data.servers.size} sunucu ve ${data.snippets.size} komut yüklendi")
            }
        }
        AlertDialog(
            onDismissRequest = { imported = null },
            title = { Text("Yedek açıldı") },
            text = {
                Text(
                    "${data.servers.size} sunucu, ${data.servers.sumOf { it.shortcuts.size }} kısayol ve ${data.snippets.size} komut bulundu.\n\n" +
                        "Birleştir: mevcutlar korunur, aynı olanlar güncellenir.\nDeğiştir: mevcut liste tamamen yedektekiyle değişir.",
                )
            },
            confirmButton = { TextButton(onClick = { apply(replace = false) }) { Text("Birleştir") } },
            dismissButton = { TextButton(onClick = { apply(replace = true) }) { Text("Değiştir", color = MaterialTheme.colorScheme.error) } },
        )
    }
}

@Composable
private fun PasswordDialog(
    title: String,
    confirmLabel: String,
    requireConfirmation: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    val valid = if (requireConfirmation) password.length >= 8 && password == repeat else password.isNotEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    password, { password = it },
                    label = { Text("Parola") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    supportingText = { if (requireConfirmation) Text("En az 8 karakter") },
                )
                if (requireConfirmation) {
                    OutlinedTextField(
                        repeat, { repeat = it },
                        label = { Text("Parola (tekrar)") }, singleLine = true,
                        isError = repeat.isNotEmpty() && repeat != password,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(password) }, enabled = valid) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}
