package com.quickserveradmin.ui.server

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SettingsSuggest
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quickserveradmin.ssh.ServiceAction
import com.quickserveradmin.ssh.ServiceDetails
import com.quickserveradmin.ssh.SystemdClient
import com.quickserveradmin.ssh.SystemdService
import com.quickserveradmin.ui.components.AppCard
import com.quickserveradmin.ui.components.EmptyState
import com.quickserveradmin.ui.components.KeyValueRow
import com.quickserveradmin.ui.components.StatusDot
import com.quickserveradmin.ui.components.StatusPill
import com.quickserveradmin.ui.components.Tone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class ServiceFilter(val label: String) { RUNNING("Çalışanlar"), FAILED("Hatalı"), ALL("Tümü") }

private fun SystemdService.tone() = when {
    isFailed -> Tone.DANGER
    isRunning -> Tone.SUCCESS
    active == "active" -> Tone.INFO
    else -> Tone.NEUTRAL
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServicesScreen(viewModel: ServerViewModel, onClose: () -> Unit) {
    var client by remember { mutableStateOf<SystemdClient?>(null) }
    var services by remember { mutableStateOf<List<SystemdService>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(ServiceFilter.RUNNING) }
    var selected by remember { mutableStateOf<SystemdService?>(null) }
    var reloadTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadTick) {
        loading = true
        try {
            val active = client ?: viewModel.systemd()
            if (active == null) {
                error = "Sunucuya bağlanılamadı."
            } else {
                client = active
                services = withContext(Dispatchers.IO) { active.list() }
                error = null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "Servisler okunamadı."
        } finally {
            loading = false
        }
    }

    val current = selected
    val activeClient = client
    if (current != null && activeClient != null) {
        ServiceDetailScreen(activeClient, current, onClose = {
            selected = null
            reloadTick++
        })
        return
    }

    BackHandler(onBack = onClose)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Servisler") },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") } },
                actions = { IconButton(onClick = { reloadTick++ }) { Icon(Icons.Default.Refresh, contentDescription = "Yenile") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Servis ara (ör. nginx)") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            val all = services.orEmpty()
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ServiceFilter.entries.forEach { option ->
                    val count = when (option) {
                        ServiceFilter.RUNNING -> all.count { it.isRunning }
                        ServiceFilter.FAILED -> all.count { it.isFailed }
                        ServiceFilter.ALL -> all.size
                    }
                    FilterChip(selected = filter == option, onClick = { filter = option }, label = { Text("${option.label} ($count)") })
                }
            }
            when {
                error != null -> EmptyState(Icons.Default.SettingsSuggest, "Servisler okunamadı", error.orEmpty())
                services == null -> Unit
                else -> {
                    val visible = all
                        .filter {
                            when (filter) {
                                ServiceFilter.RUNNING -> it.isRunning
                                ServiceFilter.FAILED -> it.isFailed
                                ServiceFilter.ALL -> true
                            }
                        }
                        .filter { query.isBlank() || it.name.contains(query, ignoreCase = true) || it.description.contains(query, ignoreCase = true) }
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(visible, key = { it.name }) { service ->
                            AppCard(Modifier.fillMaxWidth(), onClick = { selected = service }, contentPadding = PaddingValues(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    StatusDot(service.tone())
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(service.shortName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            service.description.ifBlank { "${service.active} · ${service.sub}" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(service.sub, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        if (visible.isEmpty()) {
                            item { Text("Eşleşen servis yok.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp)) }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServiceDetailScreen(client: SystemdClient, service: SystemdService, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var details by remember { mutableStateOf<ServiceDetails?>(null) }
    var logs by remember { mutableStateOf<List<String>?>(null) }
    var logError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<ServiceAction?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    val logState = rememberLazyListState()

    BackHandler(onBack = onClose)

    LaunchedEffect(tick) {
        details = runCatching { withContext(Dispatchers.IO) { client.details(service.name) } }.getOrNull()
        runCatching { withContext(Dispatchers.IO) { client.logs(service.name) } }
            .onSuccess { logs = it.trimEnd().lines(); logError = null }
            .onFailure { logError = it.message }
    }
    LaunchedEffect(logs?.size) { logs?.let { if (it.isNotEmpty()) logState.scrollToItem(it.lastIndex) } }

    fun perform(action: ServiceAction) {
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { client.perform(service.name, action) }
                snackbar.showSnackbar("${service.shortName} ${action.label}")
                tick++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                snackbar.showSnackbar(e.message ?: "İşlem başarısız")
            } finally {
                busy = false
            }
        }
    }

    val active = details?.get("ActiveState") ?: service.active
    val sub = details?.get("SubState") ?: service.sub
    val running = active == "active"
    val enabled = (details?.get("UnitFileState") ?: service.enabledState) == "enabled"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(service.shortName) },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") } },
                actions = { IconButton(onClick = { tick++ }) { Icon(Icons.Default.Refresh, contentDescription = "Yenile") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AppCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(details?.get("Description") ?: service.description, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        StatusPill(
                            "$active · $sub",
                            when {
                                active == "failed" -> Tone.DANGER
                                sub == "running" -> Tone.SUCCESS
                                running -> Tone.INFO
                                else -> Tone.NEUTRAL
                            },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    details?.get("MainPID")?.takeIf { it != "0" }?.let { KeyValueRow("PID", it) }
                    details?.get("MemoryCurrent")?.toLongOrNull()?.let { KeyValueRow("Bellek", "%.1f MB".format(it / 1_048_576.0)) }
                    details?.get("ActiveEnterTimestamp")?.let { KeyValueRow("Başlangıç", it) }
                    details?.get("NRestarts")?.takeIf { it != "0" }?.let { KeyValueRow("Yeniden başlama", it) }
                    KeyValueRow("Açılışta", if (enabled) "Başlar" else "Başlamaz")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (running) {
                        FilledTonalButton(onClick = { confirm = ServiceAction.RESTART }, enabled = !busy) { Text("Yeniden başlat") }
                        OutlinedButton(onClick = { confirm = ServiceAction.STOP }, enabled = !busy) { Text("Durdur") }
                    } else {
                        FilledTonalButton(onClick = { perform(ServiceAction.START) }, enabled = !busy) { Text("Başlat") }
                    }
                    TextButton(onClick = { perform(if (enabled) ServiceAction.DISABLE else ServiceAction.ENABLE) }, enabled = !busy) {
                        Text(if (enabled) "Açılışta kapat" else "Açılışta aç")
                    }
                }
                Text("Son loglar", style = MaterialTheme.typography.titleSmall)
            }
            Box(
                Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 16.dp)
                    .background(Color(0xFF0C0C0C), MaterialTheme.shapes.medium).padding(8.dp),
            ) {
                when {
                    logError != null -> Text(logError.orEmpty(), color = Color(0xFFF87171))
                    logs == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    else -> LazyColumn(state = logState) {
                        val visibleLogs = logs.orEmpty()
                        items(visibleLogs.size) { index ->
                            Text(visibleLogs.getOrNull(index) ?: return@items, color = Color(0xFFD4D4D4), fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 14.sp)
                        }
                    }
                }
            }
        }
    }

    confirm?.let { action ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(service.shortName) },
            text = {
                Text(
                    (if (action == ServiceAction.STOP) "Servis durdurulsun mu?" else "Servis yeniden başlatılsın mı?") +
                        if (service.isCritical) "\n\nDikkat: Bu servis SSH bağlantısı veya ağ için kritik olabilir; bağlantın kopabilir." else "",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    perform(action)
                }) { Text("Evet") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Vazgeç") } },
        )
    }
}
