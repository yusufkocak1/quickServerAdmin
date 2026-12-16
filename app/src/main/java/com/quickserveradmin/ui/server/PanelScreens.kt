package com.quickserveradmin.ui.server

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quickserveradmin.data.Shortcut
import com.quickserveradmin.panels.GrafanaClient
import com.quickserveradmin.panels.KumaStatus
import com.quickserveradmin.panels.NginxProxyManagerClient
import com.quickserveradmin.panels.NpmProxyHost
import com.quickserveradmin.panels.UptimeKumaClient
import com.quickserveradmin.ui.components.AppCard
import com.quickserveradmin.ui.components.EmptyState
import com.quickserveradmin.ui.components.SectionHeader
import com.quickserveradmin.ui.components.StatusDot
import com.quickserveradmin.ui.components.StatusPill
import com.quickserveradmin.ui.components.Tone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <C> PanelScaffold(
    viewModel: ServerViewModel,
    shortcut: Shortcut,
    product: String,
    onClose: () -> Unit,
    onOpenWeb: () -> Unit,
    createClient: (String) -> C,
    content: @Composable (client: C, refreshTick: Int, snackbar: SnackbarHostState) -> Unit,
) {
    var client by remember { mutableStateOf<Result<C>?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(shortcut.id) { client = viewModel.resolveShortcutUrl(shortcut).map(createClient) }
    BackHandler(onBack = onClose)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(shortcut.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            product + if (shortcut.useTunnel) " · SSH tüneli" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") } },
                actions = {
                    IconButton(onClick = { refreshTick++ }) { Icon(Icons.Default.Refresh, contentDescription = "Yenile") }
                    IconButton(onClick = onOpenWeb) { Icon(Icons.Default.Language, contentDescription = "Web arayüzünde aç") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val result = client
            when {
                result == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                result.isFailure -> EmptyState(Icons.Default.Language, "$product açılamadı", result.exceptionOrNull()?.message.orEmpty())
                else -> content(result.getOrThrow(), refreshTick, snackbar)
            }
        }
    }
}

@Composable
private fun <T> PanelList(data: Result<T>?, loading: Boolean, product: String, body: LazyListScope.(T) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        if (loading && data == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        data?.exceptionOrNull()?.let {
            EmptyState(Icons.Default.Language, "$product'a ulaşılamadı", it.message.orEmpty())
            return
        }
        val value = data?.getOrNull() ?: return
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { body(value) }
    }
}

@Composable
fun GrafanaScreen(viewModel: ServerViewModel, shortcut: Shortcut, onClose: () -> Unit, onOpenWeb: (String?) -> Unit) {
    PanelScaffold(
        viewModel, shortcut, "Grafana", onClose, { onOpenWeb(null) },
        createClient = { GrafanaClient(it, shortcut.username, shortcut.password, shortcut.useTunnel || shortcut.allowInsecureTls) },
    ) { client, refreshTick, _ ->
        val (data, loading) = rememberPolling(shortcut.id, refreshTick, 30_000) {
            Triple(client.health(), client.alerts(), client.dashboards())
        }
        PanelList(data, loading, "Grafana") { (health, alerts, dashboards) ->
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Grafana ${health.version}", style = MaterialTheme.typography.titleSmall)
                            Text("Veritabanı: ${health.database}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val firing = alerts.count { it.state.equals("firing", true) || it.state.equals("alerting", true) }
                        StatusPill(if (firing > 0) "$firing uyarı aktif" else "Uyarı yok", if (firing > 0) Tone.DANGER else Tone.SUCCESS)
                    }
                }
            }
            if (alerts.isNotEmpty()) {
                item { SectionHeader("Uyarılar") }
                items(alerts) { alert ->
                    AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusDot(if (alert.state.equals("firing", true) || alert.state.equals("alerting", true)) Tone.DANGER else Tone.WARNING)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(alert.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    alert.annotations["summary"] ?: alert.state,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            item { SectionHeader("Panolar (${dashboards.size})") }
            items(dashboards, key = { it.uid }) { dashboard ->
                AppCard(Modifier.fillMaxWidth(), onClick = { onOpenWeb(dashboard.url) }, contentPadding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(dashboard.title, style = MaterialTheme.typography.titleSmall)
                            dashboard.folderTitle?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }
    }
}

@Composable
fun UptimeKumaScreen(viewModel: ServerViewModel, shortcut: Shortcut, onClose: () -> Unit, onOpenWeb: () -> Unit) {
    PanelScaffold(
        viewModel, shortcut, "Uptime Kuma", onClose, onOpenWeb,
        createClient = { UptimeKumaClient(it, shortcut.username, shortcut.password, shortcut.useTunnel || shortcut.allowInsecureTls) },
    ) { client, refreshTick, _ ->
        val (data, loading) = rememberPolling(shortcut.id, refreshTick, 20_000) { client.monitors() }
        PanelList(data, loading, "Uptime Kuma") { monitors ->
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill("${monitors.count { it.status == KumaStatus.UP }} çalışıyor", Tone.SUCCESS)
                        val down = monitors.count { it.status == KumaStatus.DOWN }
                        if (down > 0) StatusPill("$down çalışmıyor", Tone.DANGER)
                        val other = monitors.count { it.status == KumaStatus.PENDING || it.status == KumaStatus.MAINTENANCE }
                        if (other > 0) StatusPill("$other bekliyor/bakım", Tone.WARNING)
                    }
                }
            }
            items(monitors.sortedBy { if (it.status == KumaStatus.DOWN) 0 else 1 }, key = { it.name }) { monitor ->
                AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(
                            when (monitor.status) {
                                KumaStatus.UP -> Tone.SUCCESS
                                KumaStatus.DOWN -> Tone.DANGER
                                KumaStatus.PENDING, KumaStatus.MAINTENANCE -> Tone.WARNING
                                KumaStatus.UNKNOWN -> Tone.NEUTRAL
                            },
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(monitor.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                listOf(monitor.type.uppercase(), monitor.target).filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            monitor.responseMillis?.let { Text("$it ms", style = MaterialTheme.typography.labelMedium) }
                            monitor.certDaysRemaining?.let {
                                Text(
                                    "SSL $it gün",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (it < 14) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NginxProxyManagerScreen(viewModel: ServerViewModel, shortcut: Shortcut, onClose: () -> Unit, onOpenWeb: () -> Unit) {
    val context = LocalContext.current
    PanelScaffold(
        viewModel, shortcut, "Nginx Proxy Manager", onClose, onOpenWeb,
        createClient = { NginxProxyManagerClient(it, shortcut.username, shortcut.password, shortcut.useTunnel || shortcut.allowInsecureTls) },
    ) { client, refreshTick, snackbar ->
        val scope = rememberCoroutineScope()
        var localTick by remember { mutableIntStateOf(0) }
        val (data, loading) = rememberPolling(shortcut.id, refreshTick + localTick, 30_000) { client.proxyHosts() }

        fun toggle(host: NpmProxyHost, enabled: Boolean) {
            scope.launch {
                try {
                    client.setEnabled(host, enabled)
                    snackbar.showSnackbar("${host.domains.firstOrNull()} ${if (enabled) "etkinleştirildi" else "devre dışı bırakıldı"}")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    snackbar.showSnackbar(e.message ?: "İşlem başarısız")
                } finally {
                    localTick++
                }
            }
        }

        PanelList(data, loading, "Nginx Proxy Manager") { hosts ->
            item { SectionHeader("Proxy hostlar (${hosts.size})") }
            items(hosts, key = { it.id }) { host ->
                AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (host.hasSsl) {
                                    Icon(Icons.Default.Lock, contentDescription = "SSL", modifier = Modifier.padding(end = 4.dp).height(14.dp), tint = MaterialTheme.colorScheme.primary)
                                }
                                Text(
                                    host.domains.joinToString(", "),
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                            }
                            Text("→ ${host.target}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                when {
                                    !host.enabled -> StatusPill("Kapalı", Tone.NEUTRAL)
                                    host.meta.online == false -> StatusPill("Yapılandırma hatası", Tone.DANGER)
                                    else -> StatusPill("Çevrimiçi", Tone.SUCCESS)
                                }
                                host.certificate?.expiresOn?.let { StatusPill("SSL ${it.take(10)}", Tone.INFO) }
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Switch(checked = host.enabled, onCheckedChange = { toggle(host, it) })
                            host.domains.firstOrNull()?.let { domain ->
                                IconButton(onClick = {
                                    val scheme = if (host.hasSsl) "https" else "http"
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$scheme://$domain"))) }
                                }) { Icon(Icons.Default.Language, contentDescription = "Siteyi aç") }
                            }
                        }
                    }
                }
            }
        }
    }
}
