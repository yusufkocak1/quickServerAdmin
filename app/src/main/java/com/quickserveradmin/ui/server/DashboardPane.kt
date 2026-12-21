package com.quickserveradmin.ui.server

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quickserveradmin.data.Server
import com.quickserveradmin.data.Shortcut
import com.quickserveradmin.ssh.ServerStats
import com.quickserveradmin.ui.components.AppCard
import com.quickserveradmin.ui.components.HeroCard
import com.quickserveradmin.ui.components.RingGauge
import com.quickserveradmin.ui.theme.AppStyle
import com.quickserveradmin.ui.theme.LocalAppStyle
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import com.quickserveradmin.ui.components.IconBadge
import com.quickserveradmin.ui.components.SectionHeader
import com.quickserveradmin.ui.components.StatusPill
import com.quickserveradmin.ui.components.Tone
import com.quickserveradmin.ui.components.toneColor
import kotlinx.coroutines.delay

data class DashboardTool(val label: String, val description: String, val icon: ImageVector, val onClick: () -> Unit)

@Composable
fun DashboardPane(
    viewModel: ServerViewModel,
    server: Server?,
    connection: ConnectionState,
    tools: List<DashboardTool>,
    onOpenShortcut: (Shortcut) -> Unit,
    onOpenShortcutWeb: (Shortcut) -> Unit,
    onOpenProcesses: () -> Unit,
) {
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val reachability by viewModel.reachability.collectAsStateWithLifecycle()
    val reachabilityChecked by viewModel.reachabilityChecked.collectAsStateWithLifecycle()
    val connected = connection is ConnectionState.Connected

    LaunchedEffect(server?.host, server?.port) { viewModel.checkReachability() }
    LaunchedEffect(connected) {
        while (connected) {
            delay(15_000)
            viewModel.refreshStats()
        }
    }

    DashboardContent(
        server = server,
        connection = connection,
        stats = stats,
        reachabilityMillis = reachability,
        reachabilityChecked = reachabilityChecked,
        tools = tools,
        onConnect = viewModel::connect,
        onTrust = viewModel::trustNewHostKey,
        onSaveShortcut = viewModel::saveShortcut,
        onDeleteShortcut = viewModel::deleteShortcut,
        onOpenShortcut = onOpenShortcut,
        onOpenShortcutWeb = onOpenShortcutWeb,
        onOpenProcesses = onOpenProcesses,
    )
}

@Composable
fun DashboardContent(
    server: Server?,
    connection: ConnectionState,
    stats: Result<ServerStats>?,
    reachabilityMillis: Long?,
    reachabilityChecked: Boolean,
    tools: List<DashboardTool>,
    onConnect: () -> Unit,
    onTrust: (String) -> Unit,
    onSaveShortcut: (Shortcut) -> Unit,
    onDeleteShortcut: (String) -> Unit,
    onOpenShortcut: (Shortcut) -> Unit,
    onOpenShortcutWeb: (Shortcut) -> Unit,
    onOpenProcesses: () -> Unit,
) {
    var editing by remember { mutableStateOf<Shortcut?>(null) }
    var creating by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Shortcut?>(null) }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            StatusCard(
                server = server,
                connection = connection,
                reachabilityMillis = reachabilityMillis,
                reachabilityChecked = reachabilityChecked,
                stats = stats,
                onConnect = onConnect,
                onTrust = onTrust,
                onOpenProcesses = onOpenProcesses,
            )
        }
        item(span = { GridItemSpan(maxLineSpan) }) { SectionHeader("Araçlar") }
        item(span = { GridItemSpan(maxLineSpan) }) {
            AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 12.dp, horizontal = 4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    tools.forEach { tool ->
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable(onClick = tool.onClick)
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            IconBadge(tool.icon, size = 44.dp)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                tool.label,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionHeader("Uygulamalar") {
                TextButton(onClick = { creating = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" Ekle")
                }
            }
        }
        val shortcuts = server?.shortcuts.orEmpty()
        if (shortcuts.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                AppCard(onClick = { creating = true }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Default.Apps, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Uygulama kısayolu ekle", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Portainer, Jenkins, Grafana ve diğer paneller",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        items(shortcuts, key = { it.id }, span = { GridItemSpan(maxLineSpan) }) { shortcut ->
            ShortcutCard(
                shortcut = shortcut,
                enabled = true,
                onOpen = { onOpenShortcut(shortcut) },
                onOpenWeb = { onOpenShortcutWeb(shortcut) },
                onEdit = { editing = shortcut },
                onDelete = { pendingDelete = shortcut },
            )
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(24.dp)) }
    }

    if (creating || editing != null) {
        ShortcutEditDialog(
            initial = editing,
            serverHost = server?.host.orEmpty(),
            onDismiss = { creating = false; editing = null },
            onSave = {
                onSaveShortcut(it)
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
                    onDeleteShortcut(shortcut.id)
                    pendingDelete = null
                }) { Text("Sil", color = MaterialTheme.colorScheme.error) }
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
    onOpenProcesses: () -> Unit,
) {
    if (LocalAppStyle.current == AppStyle.CORPORATE) {
        CorporateStatusCard(server, connection, reachabilityMillis, reachabilityChecked, stats, onConnect, onTrust, onOpenProcesses)
        return
    }
    val appStyle = LocalAppStyle.current
    val vivid = appStyle.gradientHero
    val canOpenProcesses = connection is ConnectionState.Connected && stats?.getOrNull() != null
    HeroCard(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable(enabled = canOpenProcesses, onClickLabel = "Sistem monitörünü aç", onClick = onOpenProcesses)) {
        val current = stats?.getOrNull()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(current?.hostname?.ifBlank { null } ?: server?.name.orEmpty(), style = MaterialTheme.typography.titleLarge)
                Text(
                    current?.os ?: "${server?.username}@${server?.host}",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalContentColor.current.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val pillText = when {
                !reachabilityChecked -> "Kontrol ediliyor"
                reachabilityMillis != null -> "Çevrimiçi · $reachabilityMillis ms"
                else -> "Erişilemiyor"
            }
            val pillTone = when {
                !reachabilityChecked -> Tone.NEUTRAL
                reachabilityMillis != null -> Tone.SUCCESS
                else -> Tone.DANGER
            }
            if (vivid) {
                Surface(color = Color.White.copy(alpha = 0.18f), contentColor = Color.White, shape = CircleShape) {
                    Text(pillText, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                }
            } else {
                StatusPill(pillText, pillTone)
            }
        }
        Spacer(Modifier.height(20.dp))
        when (connection) {
            is ConnectionState.Connected -> when {
                current != null -> {
                    val arc = when {
                        vivid -> Color.White
                        appStyle == AppStyle.MATRIX -> com.quickserveradmin.ui.theme.MatrixGreen
                        appStyle == AppStyle.MIDNIGHT -> com.quickserveradmin.ui.theme.MidnightLavender
                        else -> MaterialTheme.colorScheme.primary
                    }
                    val track = when {
                        vivid -> Color.White.copy(alpha = 0.22f)
                        appStyle == AppStyle.MATRIX -> com.quickserveradmin.ui.theme.MatrixGreen.copy(alpha = 0.18f)
                        appStyle == AppStyle.MIDNIGHT -> com.quickserveradmin.ui.theme.GraphiteHighlight
                        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
                    }
                    val context = LocalContext.current
                    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        RingGauge((current.load1 / current.cpus.coerceAtLeast(1)).toFloat(), "CPU", "%.2f yük".format(current.load1), color = arc, trackColor = track)
                        if (current.memTotal > 0) RingGauge(current.memUsed.toFloat() / current.memTotal, "Bellek", size(current.memTotal), color = arc, trackColor = track)
                        if (current.diskTotal > 0) RingGauge(current.diskUsed.toFloat() / current.diskTotal, "Disk", size(current.diskTotal), color = arc, trackColor = track)
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Açık: ${formatUptime(current.uptimeSeconds)}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                        current.dockerRunning?.let { Text("Docker: $it konteyner", style = MaterialTheme.typography.labelMedium) }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
                stats != null -> Text("Kaynak bilgisi alınamadı: ${stats.exceptionOrNull()?.message}", style = MaterialTheme.typography.bodySmall)
                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
                    Text("  Kaynak bilgisi alınıyor…", style = MaterialTheme.typography.bodyMedium)
                }
            }
            ConnectionState.Connecting -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
                Text("  Bağlanıyor…", style = MaterialTheme.typography.bodyMedium)
            }
            ConnectionState.Idle -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "CPU, bellek ve disk kullanımını görmek için bağlan.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onConnect,
                    colors = if (vivid) ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF4F46E5)) else ButtonDefaults.buttonColors(),
                ) { Text("Bağlan") }
            }
            is ConnectionState.Failed -> {
                Text(connection.message, style = MaterialTheme.typography.bodyMedium)
                connection.newFingerprint?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    OutlinedButton(onClick = { onTrust(it) }) { Text("Yeni anahtara güven") }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onConnect,
                    colors = if (vivid) ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF4F46E5)) else ButtonDefaults.buttonColors(),
                ) { Text("Tekrar dene") }
            }
        }
    }
}

@Composable
private fun CorporateStatusCard(
    server: Server?,
    connection: ConnectionState,
    reachabilityMillis: Long?,
    reachabilityChecked: Boolean,
    stats: Result<ServerStats>?,
    onConnect: () -> Unit,
    onTrust: (String) -> Unit,
    onOpenProcesses: () -> Unit,
) {
    val openProcesses = onOpenProcesses.takeIf { connection is ConnectionState.Connected && stats?.getOrNull() != null }
    AppCard(Modifier.fillMaxWidth(), onClick = openProcesses) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${server?.username}@${server?.host}" + if ((server?.port ?: 22) != 22) ":${server?.port}" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            when {
                !reachabilityChecked -> StatusPill("Kontrol ediliyor", Tone.NEUTRAL)
                reachabilityMillis != null -> StatusPill("Erişilebilir · $reachabilityMillis ms", Tone.SUCCESS)
                else -> StatusPill("Erişilemiyor", Tone.DANGER)
            }
        }
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(12.dp))
        when (connection) {
            ConnectionState.Idle -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "SSH bağlı değil. Kaynak kullanımını görmek için bağlan.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = onConnect) { Text("Bağlan") }
            }
            ConnectionState.Connecting -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text("  Bağlanıyor…", style = MaterialTheme.typography.bodyMedium)
            }
            is ConnectionState.Failed -> {
                Text(connection.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                connection.newFingerprint?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    OutlinedButton(onClick = { onTrust(it) }) { Text("Sunucuyu yeniden kurduysam: yeni anahtara güven") }
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = onConnect) { Text("Tekrar dene") }
            }
            is ConnectionState.Connected -> {
                val current = stats?.getOrNull()
                when {
                    stats == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("  Kaynak bilgisi alınıyor…", style = MaterialTheme.typography.bodyMedium)
                    }
                    current == null -> Text(
                        "Kaynak bilgisi alınamadı: ${stats.exceptionOrNull()?.message}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    else -> StatsView(current)
                }
            }
        }
    }
}

@Composable
private fun StatsView(stats: ServerStats) {
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stats.hostname.ifBlank { "Sunucu" }, style = MaterialTheme.typography.titleSmall)
                Text(stats.os, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Açık kalma", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(formatUptime(stats.uptimeSeconds), style = MaterialTheme.typography.titleSmall)
            }
        }
        UsageBar("CPU yükü", "%.2f / %d çekirdek".format(stats.load1, stats.cpus), (stats.load1 / stats.cpus.coerceAtLeast(1)).toFloat())
        if (stats.memTotal > 0) UsageBar("Bellek", "${size(stats.memUsed)} / ${size(stats.memTotal)}", stats.memUsed.toFloat() / stats.memTotal)
        if (stats.diskTotal > 0) UsageBar("Disk (/)", "${size(stats.diskUsed)} / ${size(stats.diskTotal)}", stats.diskUsed.toFloat() / stats.diskTotal)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stats.dockerRunning?.let { "Docker · $it konteyner çalışıyor" } ?: "Sistem monitörü",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Sistem monitörünü aç",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun UsageBar(label: String, value: String, fraction: Float) {
    val clamped = fraction.coerceIn(0f, 1f)
    val tone = when {
        clamped > 0.9f -> Tone.DANGER
        clamped > 0.75f -> Tone.WARNING
        else -> null
    }
    Column {
        Row {
            Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { clamped },
            color = tone?.let { toneColor(it) } ?: MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
            drawStopIndicator = {},
            modifier = Modifier.fillMaxWidth().height(6.dp),
        )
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
