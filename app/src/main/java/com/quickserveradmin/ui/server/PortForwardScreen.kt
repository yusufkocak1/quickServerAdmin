package com.quickserveradmin.ui.server

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quickserveradmin.data.PortForwardRule
import com.quickserveradmin.ui.components.AppCard
import com.quickserveradmin.ui.components.EmptyState
import com.quickserveradmin.ui.components.StatusPill
import com.quickserveradmin.ui.components.Tone
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortForwardScreen(viewModel: ServerViewModel, onClose: () -> Unit) {
    val server by viewModel.server.collectAsStateWithLifecycle()
    val active by viewModel.activeForwards.collectAsStateWithLifecycle()
    val error by viewModel.forwardError.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var editing by remember { mutableStateOf<PortForwardRule?>(null) }
    var creating by remember { mutableStateOf(false) }
    val rules = server?.portForwards.orEmpty()

    BackHandler(onBack = onClose)
    LaunchedEffect(error) {
        error?.let {
            snackbar.showSnackbar(it)
            viewModel.clearForwardError()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Port yönlendirme") },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") } },
            )
        },
        floatingActionButton = {
            if (rules.isNotEmpty()) {
                ExtendedFloatingActionButton(onClick = { creating = true }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Kural ekle") })
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (rules.isEmpty()) {
            EmptyState(
                icon = Icons.Default.SettingsEthernet,
                title = "Yönlendirme kuralı yok",
                message = "Sunucudaki bir portu (ör. veritabanı 5432) SSH üzerinden telefona aç. Telefondaki diğer uygulamalar 127.0.0.1 adresinden bağlanabilir.",
                modifier = Modifier.padding(padding),
                action = { Button(onClick = { creating = true }) { Text("Kural ekle") } },
            )
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(rules, key = { it.id }) { rule ->
                val localPort = active[rule.id]
                var menuOpen by remember { mutableStateOf(false) }
                AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(rule.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "127.0.0.1:${rule.localPort}  →  ${rule.remoteHost}:${rule.remotePort}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = localPort != null, onCheckedChange = { viewModel.setForwardEnabled(rule, it) })
                        Box {
                            IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Menü") }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(text = { Text("Düzenle") }, onClick = { menuOpen = false; editing = rule })
                                DropdownMenuItem(text = { Text("Sil") }, onClick = { menuOpen = false; viewModel.deletePortForward(rule) })
                            }
                        }
                    }
                    if (localPort != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusPill("Etkin", Tone.SUCCESS)
                            Spacer(Modifier.width(8.dp))
                            TextButton(onClick = {
                                clipboard.setText(AnnotatedString("127.0.0.1:$localPort"))
                                scope.launch { snackbar.showSnackbar("127.0.0.1:$localPort kopyalandı") }
                            }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null)
                                Text("  Adresi kopyala")
                            }
                        }
                    }
                }
            }
            item {
                Text(
                    "Yönlendirmeler SSH bağlantısı açıkken çalışır; bağlantı koparsa yeniden bağlanınca otomatik açılır.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(top = 8.dp, bottom = 88.dp),
                )
            }
        }
    }

    if (creating || editing != null) {
        PortForwardDialog(
            initial = editing,
            onDismiss = { creating = false; editing = null },
            onSave = {
                viewModel.savePortForward(it)
                creating = false
                editing = null
            },
        )
    }
}

@Composable
private fun PortForwardDialog(initial: PortForwardRule?, onDismiss: () -> Unit, onSave: (PortForwardRule) -> Unit) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var remoteHost by remember { mutableStateOf(initial?.remoteHost ?: "localhost") }
    var remotePort by remember { mutableStateOf(initial?.remotePort?.toString().orEmpty()) }
    var localPort by remember { mutableStateOf(initial?.localPort?.toString().orEmpty()) }
    val remote = remotePort.toIntOrNull()?.takeIf { it in 1..65535 }
    val local = (localPort.ifBlank { remotePort }).toIntOrNull()?.takeIf { it in 1024..65535 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Yeni yönlendirme" else "Yönlendirmeyi düzenle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Ad") }, placeholder = { Text("Örn. PostgreSQL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    remoteHost, { remoteHost = it },
                    label = { Text("Hedef adres (sunucudan bakınca)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        remotePort, { remotePort = it.filter(Char::isDigit).take(5) },
                        label = { Text("Hedef port") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        localPort, { localPort = it.filter(Char::isDigit).take(5) },
                        label = { Text("Telefon portu") }, placeholder = { Text(remotePort.ifBlank { "auto" }) }, singleLine = true,
                        isError = localPort.isNotBlank() && local == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    "Telefon portu 1024–65535 arasında olmalı.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = remote != null && local != null && remoteHost.isNotBlank(),
                onClick = {
                    onSave(
                        (initial ?: PortForwardRule(name = "", localPort = 0, remotePort = 0)).copy(
                            name = name.ifBlank { "Port $remote" },
                            remoteHost = remoteHost.trim(),
                            remotePort = remote!!,
                            localPort = local!!,
                        ),
                    )
                },
            ) { Text("Kaydet") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}
