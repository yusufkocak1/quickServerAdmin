package com.quickserveradmin.ui.server

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.SettingsSuggest
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.quickserveradmin.data.Shortcut
import com.quickserveradmin.data.ShortcutType

enum class ServerOverlay { PORTS, SERVICES, PROCESSES }

enum class ServerTab(val label: String, val icon: ImageVector) {
    PANEL("Panel", Icons.Default.Dashboard),
    TERMINAL("Terminal", Icons.Default.Terminal),
    FILES("Dosyalar", Icons.Default.Folder),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerScreen(serverId: String, onBack: () -> Unit) {
    val application = LocalContext.current.applicationContext as Application
    val viewModel: ServerViewModel = viewModel(
        key = serverId,
        factory = viewModelFactory { initializer { ServerViewModel(application, serverId) } },
    )
    val server by viewModel.server.collectAsStateWithLifecycle()
    val connection by viewModel.connection.collectAsStateWithLifecycle()
    val reconnecting by viewModel.reconnecting.collectAsStateWithLifecycle()
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val context = LocalContext.current
    LaunchedEffect(connection is ConnectionState.Connected) {
        if (connection is ConnectionState.Connected && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    var tab by rememberSaveable { mutableStateOf(ServerTab.PANEL) }
    var openShortcut by remember { mutableStateOf<Shortcut?>(null) }
    var overlay by remember { mutableStateOf<ServerOverlay?>(null) }

    when (overlay) {
        ServerOverlay.PORTS -> {
            PortForwardScreen(viewModel, onClose = { overlay = null })
            return
        }
        ServerOverlay.SERVICES -> {
            ServicesScreen(viewModel, onClose = { overlay = null })
            return
        }
        ServerOverlay.PROCESSES -> {
            ProcessesScreen(viewModel, onClose = { overlay = null })
            return
        }
        null -> Unit
    }
    var openInBrowser by remember { mutableStateOf(false) }

    openShortcut?.let { shortcut ->
        val close = { openShortcut = null; openInBrowser = false }
        if (shortcut.type == ShortcutType.JENKINS && !openInBrowser) {
            JenkinsScreen(viewModel, shortcut, onClose = close, onOpenWeb = { openInBrowser = true })
        } else if (shortcut.type == ShortcutType.PORTAINER && !openInBrowser) {
            PortainerScreen(viewModel, shortcut, onClose = close, onOpenWeb = { openInBrowser = true })
        } else if (shortcut.type == ShortcutType.GRAFANA && !openInBrowser) {
            GrafanaScreen(viewModel, shortcut, onClose = close, onOpenWeb = { path ->
                if (path != null) openShortcut = shortcut.copy(url = shortcut.url.trim().trimEnd('/') + path)
                openInBrowser = true
            })
        } else if (shortcut.type == ShortcutType.UPTIME_KUMA && !openInBrowser) {
            UptimeKumaScreen(viewModel, shortcut, onClose = close, onOpenWeb = { openInBrowser = true })
        } else if (shortcut.type == ShortcutType.PROXY_MANAGER && !openInBrowser) {
            NginxProxyManagerScreen(viewModel, shortcut, onClose = close, onOpenWeb = { openInBrowser = true })
        } else {
            ShortcutBrowser(viewModel = viewModel, shortcut = shortcut, onClose = close)
        }
        return
    }

    LaunchedEffect(tab) { if (tab != ServerTab.PANEL) viewModel.connectIfIdle() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(server?.name.orEmpty(), style = MaterialTheme.typography.titleMedium)
                        Text(
                            when (connection) {
                                is ConnectionState.Idle -> "Bağlı değil"
                                is ConnectionState.Connecting -> if (reconnecting) "Bağlantı koptu, yeniden bağlanılıyor…" else "Bağlanıyor…"
                                is ConnectionState.Connected -> "Bağlı · ${server?.username}@${server?.host}"
                                is ConnectionState.Failed -> "Bağlantı yok"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") }
                },
                actions = {
                    if (tab == ServerTab.TERMINAL && connection is ConnectionState.Connected) {
                        IconButton(onClick = { viewModel.changeFontSize(-1f) }) {
                            Icon(Icons.Default.TextDecrease, contentDescription = "Yazıyı küçült")
                        }
                        IconButton(onClick = { viewModel.changeFontSize(1f) }) {
                            Icon(Icons.Default.TextIncrease, contentDescription = "Yazıyı büyüt")
                        }
                    }
                    when (connection) {
                        is ConnectionState.Connected -> IconButton(onClick = viewModel::disconnect) {
                            Icon(Icons.Default.LinkOff, contentDescription = "Bağlantıyı kes")
                        }
                        is ConnectionState.Connecting -> Unit
                        else -> IconButton(onClick = viewModel::connect) { Icon(Icons.Default.Link, contentDescription = "Bağlan") }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                ServerTab.entries.forEach {
                    NavigationBarItem(
                        selected = tab == it,
                        onClick = { tab = it },
                        icon = { Icon(it.icon, contentDescription = null) },
                        label = { Text(it.label) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (tab == ServerTab.PANEL) {
                DashboardPane(
                    viewModel = viewModel,
                    server = server,
                    connection = connection,
                    tools = listOf(
                        DashboardTool("Terminal", "SSH oturumu", Icons.Default.Terminal) { tab = ServerTab.TERMINAL },
                        DashboardTool("Dosyalar", "SFTP gezgini", Icons.Default.Folder) { tab = ServerTab.FILES },
                        DashboardTool("Servisler", "systemd", Icons.Default.SettingsSuggest) { overlay = ServerOverlay.SERVICES },
                        DashboardTool("Tüneller", "Port yönlendirme", Icons.Default.SettingsEthernet) { overlay = ServerOverlay.PORTS },
                    ),
                    onOpenShortcut = { openShortcut = it },
                    onOpenShortcutWeb = {
                        openInBrowser = true
                        openShortcut = it
                    },
                    onOpenProcesses = { overlay = ServerOverlay.PROCESSES },
                )
            } else when (val state = connection) {
                is ConnectionState.Idle, is ConnectionState.Connecting -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                is ConnectionState.Failed -> ConnectionError(state, onRetry = viewModel::connect, onTrust = viewModel::trustNewHostKey)
                is ConnectionState.Connected -> when (tab) {
                    ServerTab.TERMINAL -> TerminalPane(viewModel)
                    ServerTab.FILES -> FilesPane(viewModel)
                    ServerTab.PANEL -> Unit
                }
            }
        }
    }
}

@Composable
private fun ConnectionError(state: ConnectionState.Failed, onRetry: () -> Unit, onTrust: (String) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(12.dp))
        Text(state.message, textAlign = TextAlign.Center)
        state.newFingerprint?.let {
            Spacer(Modifier.height(12.dp))
            Text("Yeni anahtar:", style = MaterialTheme.typography.labelMedium)
            Text(it, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { onTrust(it) }) { Text("Sunucuyu yeniden kurduysam: yeni anahtara güven") }
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry) { Text("Tekrar dene") }
    }
}
