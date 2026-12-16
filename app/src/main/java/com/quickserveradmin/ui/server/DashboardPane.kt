package com.quickserveradmin.ui.server

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quickserveradmin.data.Server
import com.quickserveradmin.data.Shortcut
import com.quickserveradmin.ssh.ServerStats
import kotlinx.coroutines.delay

@Composable
fun DashboardPane(
    viewModel: ServerViewModel,
    server: Server?,
    connection: ConnectionState,
    onOpenTab: (ServerTab) -> Unit,
    onOpenShortcut: (Shortcut) -> Unit,
    onOpenShortcutWeb: (Shortcut) -> Unit,
) {
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val reachability by viewModel.reachability.collectAsStateWithLifecycle()
    val reachabilityChecked by viewModel.reachabilityChecked.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Shortcut?>(null) }
    var creating by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Shortcut?>(null) }
    val connected = connection is ConnectionState.Connected

    LaunchedEffect(server?.host, server?.port) { viewModel.checkReachability() }
    LaunchedEffect(connected) {
        while (connected) {
            delay(15_000)
            viewModel.refreshStats()
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            StatusCard(
                server = server,
                connection = connection,
                reachabilityMillis = reachability,
                reachabilityChecked = reachabilityChecked,
                stats = stats,
                onConnect = viewModel::connect,
                onTrust = viewModel::trustNewHostKey,
            )
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick = { onOpenTab(ServerTab.TERMINAL) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Terminal, contentDescription = null)
                    Text("  Terminal")
                }
                FilledTonalButton(onClick = { onOpenTab(ServerTab.FILES) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Folder, contentDescription = null)
                    Text("  Dosyalar")
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Uygulamalar", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { creating = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" Ekle")
                }
            }
        }
        val shortcuts = server?.shortcuts.orEmpty()
        if (shortcuts.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Portainer, Jenkins gibi uygulamalar için kısayol ekle. Dışarıya açık olmayan paneller SSH tüneliyle açılabilir.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(shortcuts, key = { it.id }) { shortcut ->
            ShortcutCard(
                shortcut = shortcut,
                enabled = true,
                onOpen = { onOpenShortcut(shortcut) },
                onOpenWeb = { onOpenShortcutWeb(shortcut) },
                onEdit = { editing = shortcut },
                onDelete = { pendingDelete = shortcut },
            )
        }
    }

    if (creating || editing != null) {
        ShortcutEditDialog(
            initial = editing,
            serverHost = server?.host.orEmpty(),
            onDismiss = { creating = false; editing = null },
            onSave = {
                viewModel.saveShortcut(it)
                creating = false
                editing = null
            },
        )
    }

    pendingDelete?.let { shortcut ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Kısayolu sil") },
            text = { Text("\"${shortcut.name}\" silinsin mi?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteShortcut(shortcut.id)
                    pendingDelete = null
                }) { Text("Sil") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Vazgeç") } },
        )
    }
}

@Composable
private fun StatusCard(
    server: Server?,
    connection: ConnectionState,
    reachabilityMillis: Long?,
    reachabilityChecked: Boolean,
    stats: Result<ServerStats>?,
    onConnect: () -> Unit,
    onTrust: (String) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val reachable = reachabilityMillis != null
                Icon(
                    if (reachable || !reachabilityChecked) Icons.Default.Wifi else Icons.Default.WifiOff,
                    contentDescription = null,
                    tint = when {
                        !reachabilityChecked -> MaterialTheme.colorScheme.outline
                        reachable -> Color(0xFF2E9E5B)
                        else -> MaterialTheme.colorScheme.error
                    },
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "${server?.username}@${server?.host}:${server?.port}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        when {
                            !reachabilityChecked -> "Erişim kontrol ediliyor…"
                            reachabilityMillis != null -> "Erişilebilir · $reachabilityMillis ms"
                            else -> "Erişilemiyor: sunucu kapalı ya da SSH portu engelli"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider()
            when (connection) {
                ConnectionState.Idle -> {
                    Text("SSH bağlı değil.", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = onConnect) { Text("Bağlan ve durumu göster") }
                }
                ConnectionState.Connecting -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("  Bağlanıyor…")
                }
                is ConnectionState.Failed -> {
                    Text(connection.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    connection.newFingerprint?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                        OutlinedButton(onClick = { onTrust(it) }) { Text("Sunucuyu yeniden kurduysam: yeni anahtara güven") }
                    }
                    Button(onClick = onConnect) { Text("Tekrar dene") }
                }
                is ConnectionState.Connected -> {
                    val current = stats?.getOrNull()
                    when {
                        stats == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("  Durum bilgisi alınıyor…")
                        }
                        current == null -> Text(
                            "Durum bilgisi alınamadı: ${stats.exceptionOrNull()?.message}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        else -> StatsView(current)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsView(stats: ServerStats) {
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)

    Text(
        listOf(stats.hostname, stats.os).filter { it.isNotBlank() }.joinToString(" · "),
        style = MaterialTheme.typography.titleSmall,
    )
    Text("Açık kalma süresi: ${formatUptime(stats.uptimeSeconds)}", style = MaterialTheme.typography.bodySmall)
    Spacer(Modifier.height(4.dp))
    UsageBar(
        label = "CPU yükü",
        value = "%.2f · %d çekirdek".format(stats.load1, stats.cpus),
        fraction = (stats.load1 / stats.cpus.coerceAtLeast(1)).toFloat(),
    )
    if (stats.memTotal > 0) {
        UsageBar("Bellek", "${size(stats.memUsed)} / ${size(stats.memTotal)}", stats.memUsed.toFloat() / stats.memTotal)
    }
    if (stats.diskTotal > 0) {
        UsageBar("Disk (/)", "${size(stats.diskUsed)} / ${size(stats.diskTotal)}", stats.diskUsed.toFloat() / stats.diskTotal)
    }
    stats.dockerRunning?.let { Text("Docker: $it konteyner çalışıyor", style = MaterialTheme.typography.bodySmall) }
}

@Composable
private fun UsageBar(label: String, value: String, fraction: Float) {
    val clamped = fraction.coerceIn(0f, 1f)
    val color = when {
        clamped > 0.9f -> MaterialTheme.colorScheme.error
        clamped > 0.75f -> Color(0xFFF9A825)
        else -> MaterialTheme.colorScheme.primary
    }
    Column {
        Row {
            Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.labelMedium)
        }
        LinearProgressIndicator(progress = { clamped }, color = color, modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
    }
}

private fun formatUptime(seconds: Long): String {
    val days = seconds / 86_400
    val hours = seconds % 86_400 / 3_600
    val minutes = seconds % 3_600 / 60
    return when {
        days > 0 -> "$days gün $hours sa"
        hours > 0 -> "$hours sa $minutes dk"
        else -> "$minutes dk"
    }
}
