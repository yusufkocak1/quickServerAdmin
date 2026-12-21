package com.quickserveradmin.ui.server

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SettingsSuggest
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.quickserveradmin.ssh.OwnerKind
import com.quickserveradmin.ssh.ProcessGroup
import com.quickserveradmin.ssh.ProcessMonitor
import com.quickserveradmin.ssh.ProcessOwner
import com.quickserveradmin.ssh.ProcessSnapshot
import com.quickserveradmin.ssh.ProcessUsage
import com.quickserveradmin.ui.components.AppCard
import com.quickserveradmin.ui.components.EmptyState
import com.quickserveradmin.ui.components.IconBadge
import com.quickserveradmin.ui.components.KeyValueRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val REFRESH_INTERVAL_MILLIS = 3_000L

private enum class ProcessView(val label: String) { GROUPS("Uygulamalar"), PROCESSES("İşlemler") }

private enum class ProcessSort(val label: String) { CPU("CPU"), MEMORY("Bellek") }

private fun OwnerKind.icon() = when (this) {
    OwnerKind.CONTAINER -> Icons.Default.ViewInAr
    OwnerKind.SERVICE -> Icons.Default.SettingsSuggest
    OwnerKind.PROCESS -> Icons.Default.Apps
}

private fun OwnerKind.label() = when (this) {
    OwnerKind.CONTAINER -> "Docker konteyneri"
    OwnerKind.SERVICE -> "Servis"
    OwnerKind.PROCESS -> "Bağımsız işlem"
}

private fun formatPercent(value: Double) = "%%%.1f".format(value)

@Composable
private fun formatBytes(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)

@Composable
fun ProcessesScreen(viewModel: ServerViewModel, onClose: () -> Unit) {
    var snapshot by remember { mutableStateOf<ProcessSnapshot?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var paused by remember { mutableStateOf(false) }
    var retryTick by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LaunchedEffect(paused, retryTick) {
        if (paused) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var monitor: ProcessMonitor? = null
            var retried = false
            while (true) {
                try {
                    val active = monitor ?: viewModel.processMonitor()
                    if (active == null) {
                        error = "Sunucuya bağlanılamadı."
                        break
                    }
                    monitor = active
                    snapshot = withContext(Dispatchers.IO) { active.sample() }
                    error = null
                    retried = false
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    monitor = null
                    if (retried) {
                        error = e.message ?: "İşlemler okunamadı."
                        break
                    }
                    retried = true
                }
                delay(REFRESH_INTERVAL_MILLIS)
            }
        }
    }

    BackHandler(onBack = onClose)
    ProcessesContent(
        snapshot = snapshot,
        error = error,
        paused = paused,
        onTogglePause = { paused = !paused },
        onRetry = {
            error = null
            paused = false
            retryTick++
        },
        onClose = onClose,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProcessesContent(
    snapshot: ProcessSnapshot?,
    error: String?,
    paused: Boolean,
    onTogglePause: () -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
) {
    var view by remember { mutableStateOf(ProcessView.GROUPS) }
    var sort by remember { mutableStateOf(ProcessSort.CPU) }
    var query by remember { mutableStateOf("") }
    var selectedOwner by remember { mutableStateOf<ProcessOwner?>(null) }
    var selectedProcess by remember { mutableStateOf<ProcessUsage?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sistem monitörü") },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") } },
                actions = {
                    IconButton(onClick = onTogglePause) {
                        Icon(
                            if (paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = if (paused) "Devam et" else "Duraklat",
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (error != null) {
                EmptyState(Icons.Default.Memory, "İşlemler okunamadı", error) { Button(onClick = onRetry) { Text("Tekrar dene") } }
                return@Column
            }
            if (snapshot == null) {
                if (!paused) LinearProgressIndicator(Modifier.fillMaxWidth())
                return@Column
            }

            fun matches(process: ProcessUsage) = query.isBlank() ||
                listOf(process.name, process.command, process.owner.name, process.user).any { it.contains(query, ignoreCase = true) } ||
                process.pid.toString() == query.trim()
            val groups = snapshot.groups
                .filter { group -> group.processes.any(::matches) }
                .sortedByDescending { if (sort == ProcessSort.CPU) it.cpuPercent else it.memoryBytes.toDouble() }
            val processes = snapshot.processes.filter(::matches).sortedBy(sort)

            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { SummaryCard(snapshot) }
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Ara (ör. java, postgres)") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProcessView.entries.forEach { option ->
                            FilterChip(selected = view == option, onClick = { view = option }, label = { Text(option.label) })
                        }
                        Spacer(Modifier.width(4.dp))
                        ProcessSort.entries.forEach { option ->
                            FilterChip(selected = sort == option, onClick = { sort = option }, label = { Text(option.label) })
                        }
                    }
                }
                when (view) {
                    ProcessView.GROUPS -> items(groups) { group -> GroupCard(group, sort) { selectedOwner = group.owner } }
                    ProcessView.PROCESSES -> items(processes) { process ->
                        AppCard(Modifier.fillMaxWidth(), onClick = { selectedProcess = process }, contentPadding = PaddingValues(14.dp)) {
                            ProcessRow(process, sort)
                        }
                    }
                }
                if (groups.isEmpty()) {
                    item { Text("Eşleşen işlem yok.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp)) }
                }
            }
        }
    }

    selectedOwner?.let { owner ->
        val group = snapshot?.groups?.find { it.owner == owner }
        ModalBottomSheet(onDismissRequest = { selectedOwner = null }) {
            GroupDetails(owner, group, sort, onSelect = {
                selectedOwner = null
                selectedProcess = it
            })
        }
    }

    selectedProcess?.let { selected ->
        val current = snapshot?.processes?.find { it.pid == selected.pid && it.name == selected.name }
        ModalBottomSheet(onDismissRequest = { selectedProcess = null }) { ProcessDetails(current ?: selected, isRunning = current != null) }
    }
}

private fun List<ProcessUsage>.sortedBy(sort: ProcessSort) =
    sortedByDescending { if (sort == ProcessSort.CPU) it.cpuPercent else it.memoryBytes.toDouble() }

@Composable
private fun SummaryCard(snapshot: ProcessSnapshot) {
    AppCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            UsageBar("CPU", "${formatPercent(snapshot.cpuPercent)} · ${snapshot.cpus} çekirdek", (snapshot.cpuPercent / 100).toFloat())
            if (snapshot.memTotal > 0) {
                UsageBar("Bellek", "${formatBytes(snapshot.memUsed)} / ${formatBytes(snapshot.memTotal)}", snapshot.memUsed.toFloat() / snapshot.memTotal)
            }
            if (snapshot.swapTotal > 0) {
                UsageBar("Takas (swap)", "${formatBytes(snapshot.swapUsed)} / ${formatBytes(snapshot.swapTotal)}", snapshot.swapUsed.toFloat() / snapshot.swapTotal)
            }
        }
    }
}

@Composable
private fun GroupCard(group: ProcessGroup, sort: ProcessSort, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), onClick = onClick, contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(group.owner.kind.icon(), size = 36.dp)
            Spacer(Modifier.width(12.dp))
            NameColumn(group.owner.name, "${group.owner.kind.label()} · ${group.processes.size} işlem", Modifier.weight(1f))
            UsageValues(group.cpuPercent, group.memoryBytes, sort)
        }
    }
}

@Composable
private fun ProcessRow(process: ProcessUsage, sort: ProcessSort, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        val origin = process.owner.name.takeIf { process.owner.kind != OwnerKind.PROCESS } ?: process.user
        NameColumn(process.name, "$origin · PID ${process.pid}", Modifier.weight(1f))
        UsageValues(process.cpuPercent, process.memoryBytes, sort)
    }
}

@Composable
private fun NameColumn(title: String, subtitle: String, modifier: Modifier) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun UsageValues(cpuPercent: Double, memoryBytes: Long, sort: ProcessSort) {
    UsageValue("CPU", formatPercent(cpuPercent), emphasized = sort == ProcessSort.CPU, Modifier.width(56.dp))
    UsageValue("Bellek", formatBytes(memoryBytes), emphasized = sort == ProcessSort.MEMORY, Modifier.width(72.dp))
}

@Composable
private fun UsageValue(label: String, value: String, emphasized: Boolean, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.End) {
        Text(
            value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun GroupDetails(owner: ProcessOwner, group: ProcessGroup?, sort: ProcessSort, onSelect: (ProcessUsage) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 32.dp)) {
        item {
            Text(owner.name, style = MaterialTheme.typography.titleLarge)
            Text(owner.kind.label(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            if (group == null) {
                Text("Artık çalışmıyor.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                KeyValueRow("CPU", formatPercent(group.cpuPercent))
                KeyValueRow("Bellek", formatBytes(group.memoryBytes))
                Spacer(Modifier.height(8.dp))
            }
        }
        items(group?.processes.orEmpty().sortedBy(sort)) { process ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ProcessRow(process, sort, Modifier.fillMaxWidth().clickable { onSelect(process) }.padding(vertical = 10.dp))
        }
    }
}

@Composable
private fun ProcessDetails(process: ProcessUsage, isRunning: Boolean) {
    LazyColumn(contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 32.dp)) {
        item {
            Text(process.name, style = MaterialTheme.typography.titleLarge)
            if (!isRunning) Text("Artık çalışmıyor; son ölçülen değerler.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(12.dp))
            KeyValueRow("CPU", formatPercent(process.cpuPercent))
            KeyValueRow("Bellek", formatBytes(process.memoryBytes))
            KeyValueRow("PID", process.pid.toString())
            if (process.user.isNotBlank()) KeyValueRow("Kullanıcı", process.user)
            if (process.owner.kind != OwnerKind.PROCESS) KeyValueRow(process.owner.kind.label(), process.owner.name)
            if (process.command.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text("Komut", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SelectionContainer {
                    Text(process.command, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}
