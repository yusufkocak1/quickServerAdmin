package com.quickserveradmin.ui.servers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quickserveradmin.data.Server
import com.quickserveradmin.data.ServerRepository
import com.quickserveradmin.ui.components.AppCard
import com.quickserveradmin.ui.components.HeroCard
import com.quickserveradmin.ui.theme.AppStyle
import com.quickserveradmin.ui.theme.LocalAppStyle
import androidx.compose.material3.LocalContentColor
import com.quickserveradmin.ui.components.EmptyState
import com.quickserveradmin.ui.components.InitialsBadge
import com.quickserveradmin.ui.components.SectionHeader
import com.quickserveradmin.ui.components.StatusPill
import com.quickserveradmin.ui.components.Tone
import kotlinx.coroutines.launch

data class ServerHealth(val text: String, val tone: Tone)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerListScreen(
    repository: ServerRepository,
    health: Map<String, ServerHealth> = emptyMap(),
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
    onOpen: (String) -> Unit,
    onSettings: () -> Unit,
) {
    val servers by repository.servers.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    ServerListContent(
        servers = servers,
        health = health,
        onAdd = onAdd,
        onEdit = onEdit,
        onOpen = onOpen,
        onSettings = onSettings,
        onDelete = { scope.launch { repository.delete(it.id) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerListContent(
    servers: List<Server>,
    health: Map<String, ServerHealth>,
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
    onOpen: (String) -> Unit,
    onSettings: () -> Unit,
    onDelete: (Server) -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<Server?>(null) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val appStyle = LocalAppStyle.current

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Sunucular") },
                actions = {
                    IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, contentDescription = "Ayarlar") }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            if (servers.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = onAdd,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Sunucu ekle") },
                )
            }
        },
    ) { padding ->
        if (servers.isEmpty()) {
            EmptyState(
                icon = Icons.Default.Dns,
                title = "Henüz sunucu yok",
                message = "SSH bilgileriyle ilk sunucunu ekle. Bilgiler cihazda şifreli olarak saklanır.",
                modifier = Modifier.padding(padding),
                action = { Button(onClick = onAdd) { Text("Sunucu ekle") } },
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (appStyle.hasHero) {
                    item { SummaryHero(servers.size, health) }
                    item { SectionHeader("Sunucular") }
                } else {
                    item { SectionHeader("${servers.size} sunucu") }
                }
                items(servers, key = { it.id }) { server ->
                    ServerCard(
                        server = server,
                        health = health[server.id],
                        onClick = { onOpen(server.id) },
                        onEdit = { onEdit(server.id) },
                        onDelete = { pendingDelete = server },
                    )
                }
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 88.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.padding(end = 6.dp),
                        )
                        Text(
                            "Kimlik bilgileri Android Keystore ile şifrelenir",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { server ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Sunucuyu sil") },
            text = { Text("\"${server.name}\" ve kayıtlı kimlik bilgileri silinecek.") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(server)
                    pendingDelete = null
                }) { Text("Sil", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Vazgeç") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerCard(server: Server, health: ServerHealth?, onClick: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    AppCard(modifier = Modifier.fillMaxWidth(), onClick = onClick, contentPadding = PaddingValues(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InitialsBadge(server.name)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(server.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${server.username}@${server.host}" + if (server.port != 22) ":${server.port}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    health?.let { StatusPill(it.text, it.tone) }
                    if (server.shortcuts.isNotEmpty()) StatusPill("${server.shortcuts.size} uygulama", Tone.NEUTRAL)
                    if (server.monitoring.enabled) StatusPill("İzleniyor", if (LocalAppStyle.current == AppStyle.MIDNIGHT) Tone.NEUTRAL else Tone.INFO)
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Menü") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Düzenle") }, onClick = { menuOpen = false; onEdit() })
                    DropdownMenuItem(text = { Text("Sil") }, onClick = { menuOpen = false; onDelete() })
                }
            }
        }
    }
}

@Composable
private fun SummaryHero(total: Int, health: Map<String, ServerHealth>) {
    HeroCard(Modifier.fillMaxWidth()) {
        if (LocalAppStyle.current == AppStyle.MIDNIGHT) {
            Text(
                "GENEL DURUM",
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = androidx.compose.ui.unit.TextUnit(1.6f, androidx.compose.ui.unit.TextUnitType.Sp)),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text("Genel durum", style = MaterialTheme.typography.labelLarge, color = LocalContentColor.current.copy(alpha = 0.8f))
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            SummaryNumber("$total", "Sunucu", Modifier.weight(1f))
            SummaryNumber("${health.values.count { it.tone == Tone.SUCCESS }}", "Çevrimiçi", Modifier.weight(1f))
            SummaryNumber("${health.values.count { it.tone == Tone.WARNING || it.tone == Tone.DANGER }}", "Uyarı", Modifier.weight(1f))
        }
    }
}

@Composable
private fun SummaryNumber(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
        Text(label, style = MaterialTheme.typography.labelMedium, color = LocalContentColor.current.copy(alpha = 0.8f))
    }
}
