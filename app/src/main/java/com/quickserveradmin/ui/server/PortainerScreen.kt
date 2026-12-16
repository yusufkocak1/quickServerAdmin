package com.quickserveradmin.ui.server

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quickserveradmin.data.Shortcut
import com.quickserveradmin.QsaApplication
import androidx.compose.ui.platform.LocalContext
import com.quickserveradmin.portainer.ContainerAction
import com.quickserveradmin.portainer.ContainerExecSession
import com.quickserveradmin.portainer.ContainerState
import com.quickserveradmin.portainer.DockerContainer
import com.quickserveradmin.portainer.PortainerClient
import com.quickserveradmin.portainer.PortainerEndpoint
import com.quickserveradmin.portainer.StackOverview
import com.quickserveradmin.portainer.PortainerStack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Switch
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.widthIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed interface PortainerRoute {
    data object Environments : PortainerRoute
    data class Environment(val endpoint: PortainerEndpoint) : PortainerRoute
    data class Logs(val endpointId: Int, val container: DockerContainer) : PortainerRoute
    data class Exec(val endpointId: Int, val container: DockerContainer) : PortainerRoute
    data class StackEditor(val stack: PortainerStack) : PortainerRoute
}

private data class PendingConfirmation(val title: String, val message: String, val action: suspend () -> Unit, val success: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortainerScreen(viewModel: ServerViewModel, shortcut: Shortcut, onClose: () -> Unit, onOpenWeb: () -> Unit) {
    var client by remember { mutableStateOf<Result<PortainerClient>?>(null) }
    val stack = remember { mutableStateListOf<PortainerRoute>(PortainerRoute.Environments) }
    var refreshTick by remember { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(shortcut.id) {
        client = viewModel.resolveShortcutUrl(shortcut).map {
            PortainerClient(it, shortcut.username, shortcut.password, allowInsecureTls = shortcut.useTunnel || shortcut.allowInsecureTls)
        }
    }

    fun back() = if (stack.size > 1) stack.removeAt(stack.lastIndex).let { } else onClose()
    BackHandler { back() }
    val route = stack.last()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            when (route) {
                                PortainerRoute.Environments -> shortcut.name
                                is PortainerRoute.Environment -> route.endpoint.name
                                is PortainerRoute.Logs -> route.container.name
                                is PortainerRoute.Exec -> "${route.container.name} · terminal"
                                is PortainerRoute.StackEditor -> "${route.stack.name} · compose"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            "Portainer" + if (shortcut.useTunnel) " · SSH tüneli" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") }
                },
                actions = {
                    if (route is PortainerRoute.Exec) {
                        IconButton(onClick = { viewModel.changeFontSize(-1f) }) {
                            Icon(Icons.Default.TextDecrease, contentDescription = "Yazıyı küçült")
                        }
                        IconButton(onClick = { viewModel.changeFontSize(1f) }) {
                            Icon(Icons.Default.TextIncrease, contentDescription = "Yazıyı büyüt")
                        }
                    } else {
                        IconButton(onClick = { refreshTick++ }) { Icon(Icons.Default.Refresh, contentDescription = "Yenile") }
                    }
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
                result.isFailure -> CenterMessage(result.exceptionOrNull()?.message.orEmpty())
                else -> {
                    val portainer = result.getOrThrow()
                    when (route) {
                        PortainerRoute.Environments -> EnvironmentList(portainer, refreshTick) { endpoint, single ->
                            if (single) stack[stack.lastIndex] = PortainerRoute.Environment(endpoint)
                            else stack += PortainerRoute.Environment(endpoint)
                        }
                        is PortainerRoute.Environment -> EnvironmentView(
                            portainer, route.endpoint, refreshTick, snackbar,
                            onOpenLogs = { stack += PortainerRoute.Logs(route.endpoint.id, it) },
                            onOpenTerminal = { stack += PortainerRoute.Exec(route.endpoint.id, it) },
                            onEditStack = { stack += PortainerRoute.StackEditor(it) },
                        )
                        is PortainerRoute.Logs -> ContainerLogs(portainer, route.endpointId, route.container, refreshTick)
                        is PortainerRoute.StackEditor -> StackEditor(portainer, route.stack, snackbar, onDone = { stack.removeAt(stack.lastIndex) })
                        is PortainerRoute.Exec -> {
                            val fontSize by viewModel.fontSize.collectAsStateWithLifecycle()
                            ContainerTerminal(portainer, route.endpointId, route.container, fontSize)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EnvironmentList(client: PortainerClient, refreshTick: Int, onOpen: (PortainerEndpoint, Boolean) -> Unit) {
    val (data, loading) = rememberPolling(Unit, refreshTick, 30_000) { client.endpoints() }
    val endpoints = data?.getOrNull()?.filter { it.isDocker }
    LaunchedEffect(endpoints) {
        if (endpoints?.size == 1) onOpen(endpoints.single(), true)
    }
    Column(Modifier.fillMaxSize()) {
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        data?.exceptionOrNull()?.let { CenterMessage(it.message.orEmpty()); return }
        if (endpoints != null && endpoints.isEmpty()) {
            CenterMessage("Portainer'da Docker ortamı bulunamadı.")
            return
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(endpoints.orEmpty(), key = { it.id }) { endpoint ->
                ListItem(
                    modifier = Modifier.clickable { onOpen(endpoint, false) },
                    leadingContent = { Dot(if (endpoint.isUp) RUNNING_COLOR else STOPPED_COLOR) },
                    headlineContent = { Text(endpoint.name) },
                    supportingContent = { Text(if (endpoint.isUp) "Çevrimiçi" else "Çevrimdışı", style = MaterialTheme.typography.bodySmall) },
                    trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                )
                HorizontalDivider()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EnvironmentView(
    client: PortainerClient,
    endpoint: PortainerEndpoint,
    refreshTick: Int,
    snackbar: SnackbarHostState,
    onOpenLogs: (DockerContainer) -> Unit,
    onOpenTerminal: (DockerContainer) -> Unit,
    onEditStack: (PortainerStack) -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    var localTick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var confirmation by remember { mutableStateOf<PendingConfirmation?>(null) }
    val scope = rememberCoroutineScope()

    fun run(success: String, action: suspend () -> Unit) {
        busy = true
        scope.launch {
            try {
                action()
                if (success.isNotBlank()) snackbar.showSnackbar(success)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                snackbar.showSnackbar(e.message ?: "İşlem başarısız")
            } finally {
                busy = false
                localTick++
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Konteynerler") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Stack'ler") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("İmajlar") })
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (tab == 0) {
            ContainerList(
                client = client,
                endpointId = endpoint.id,
                refreshKey = refreshTick + localTick,
                onOpenLogs = onOpenLogs,
                onOpenTerminal = onOpenTerminal,
                onAction = { container, action ->
                    val label = when (action) {
                        ContainerAction.START -> "başlatıldı"
                        ContainerAction.STOP -> "durduruldu"
                        ContainerAction.RESTART -> "yeniden başlatıldı"
                    }
                    val perform: suspend () -> Unit = { client.containerAction(endpoint.id, container.id, action) }
                    if (action == ContainerAction.START && !container.isPortainer) {
                        run("${container.name} $label", perform)
                    } else {
                        val verb = if (action == ContainerAction.STOP) "durdurulsun" else "yeniden başlatılsın"
                        confirmation = PendingConfirmation(
                            title = container.name,
                            message = "${container.name} $verb mı?" + if (container.isPortainer) {
                                "\n\nDikkat: Bu Portainer'ın kendi konteyneri. Durursa Portainer'a bu uygulamadan erişemezsin; tekrar başlatmak için SSH terminalini kullanman gerekir."
                            } else "",
                            action = perform,
                            success = "${container.name} $label",
                        )
                    }
                },
            )
        } else if (tab == 2) {
            ImageList(
                client = client,
                endpointId = endpoint.id,
                refreshKey = refreshTick + localTick,
                onPrune = {
                    confirmation = PendingConfirmation(
                        title = "Kullanılmayan imajları temizle",
                        message = "Hiçbir konteynerin (duranlar dahil) kullanmadığı tüm imajlar silinecek.",
                        action = {
                            val result = client.pruneUnusedImages(endpoint.id)
                            snackbar.showSnackbar(
                                "${result.deleted.orEmpty().size} kayıt silindi · " +
                                    android.text.format.Formatter.formatShortFileSize(context, result.spaceReclaimed) + " boşaldı",
                            )
                        },
                        success = "",
                    )
                },
            )
        } else {
            StackList(
                client = client,
                endpointId = endpoint.id,
                refreshKey = refreshTick + localTick,
                onEdit = onEditStack,
                onGitRedeploy = {
                    confirmation = PendingConfirmation(
                        title = it.name,
                        message = "Git deposundaki son sürüm çekilip stack yeniden dağıtılsın mı?",
                        action = { client.redeployGitStack(it, pullImage = true) },
                        success = "${it.name} Git'ten güncelleniyor",
                    )
                },
                onStart = { run("${it.name} başlatıldı") { client.startStack(endpoint.id, it) } },
                onStop = {
                    confirmation = PendingConfirmation(
                        title = it.name,
                        message = "${it.name} stack'i durdurulsun mu? İçindeki tüm konteynerler duracak." + if (it.containsPortainer) {
                            "\n\nDikkat: Bu stack Portainer'ın kendisini içeriyor. Durursa Portainer'a bu uygulamadan erişemezsin."
                        } else "",
                        action = { client.stopStack(endpoint.id, it) },
                        success = "${it.name} durduruldu",
                    )
                },
            )
        }
    }

    confirmation?.let { pending ->
        AlertDialog(
            onDismissRequest = { confirmation = null },
            title = { Text(pending.title) },
            text = { Text(pending.message) },
            confirmButton = {
                TextButton(onClick = {
                    confirmation = null
                    run(pending.success, pending.action)
                }) { Text("Evet") }
            },
            dismissButton = { TextButton(onClick = { confirmation = null }) { Text("Vazgeç") } },
        )
    }
}

@Composable
private fun ContainerList(
    client: PortainerClient,
    endpointId: Int,
    refreshKey: Int,
    onOpenLogs: (DockerContainer) -> Unit,
    onOpenTerminal: (DockerContainer) -> Unit,
    onAction: (DockerContainer, ContainerAction) -> Unit,
) {
    val (data, loading) = rememberPolling(endpointId, refreshKey, 5_000) { client.containers(endpointId) }
    Column(Modifier.fillMaxSize()) {
        if (loading && data == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        data?.exceptionOrNull()?.let { CenterMessage(it.message.orEmpty()); return }
        val containers = data?.getOrNull() ?: return
        val groups = containers.groupBy { it.stack }.toSortedMap(compareBy(nullsLast()) { it })
        LazyColumn(Modifier.fillMaxSize()) {
            groups.forEach { (stackName, members) ->
                item(key = "header-$stackName") {
                    Text(
                        stackName?.let { "Stack: $it" } ?: "Bağımsız konteynerler",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                items(members.sortedBy { it.name }, key = { it.id }) { container ->
                    ListItem(
                        modifier = Modifier.clickable { onOpenLogs(container) },
                        leadingContent = { Dot(stateColor(container.state)) },
                        headlineContent = { Text(container.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = {
                            Text(
                                "${container.image}\n${container.status}",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingContent = {
                            Row {
                                if (container.state == ContainerState.RUNNING) {
                                    IconButton(onClick = { onOpenTerminal(container) }) {
                                        Icon(Icons.Default.Terminal, contentDescription = "Terminal")
                                    }
                                }
                                if (container.state == ContainerState.RUNNING || container.state == ContainerState.RESTARTING) {
                                    IconButton(onClick = { onAction(container, ContainerAction.RESTART) }) {
                                        Icon(Icons.Default.RestartAlt, contentDescription = "Yeniden başlat")
                                    }
                                    IconButton(onClick = { onAction(container, ContainerAction.STOP) }) {
                                        Icon(Icons.Default.Stop, contentDescription = "Durdur")
                                    }
                                } else {
                                    IconButton(onClick = { onAction(container, ContainerAction.START) }) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = "Başlat")
                                    }
                                }
                            }
                        },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun StackList(
    client: PortainerClient,
    endpointId: Int,
    refreshKey: Int,
    onEdit: (PortainerStack) -> Unit,
    onGitRedeploy: (PortainerStack) -> Unit,
    onStart: (StackOverview) -> Unit,
    onStop: (StackOverview) -> Unit,
) {
    val (data, loading) = rememberPolling(endpointId, refreshKey, 10_000) { client.stackOverview(endpointId) }
    Column(Modifier.fillMaxSize()) {
        if (loading && data == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        data?.exceptionOrNull()?.let { CenterMessage(it.message.orEmpty()); return }
        val stacks = data?.getOrNull() ?: return
        if (stacks.isEmpty()) {
            CenterMessage("Bu ortamda stack yok.")
            return
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(stacks, key = { it.name }) { stack ->
                ListItem(
                    leadingContent = { Dot(if (stack.isActive) RUNNING_COLOR else STOPPED_COLOR) },
                    headlineContent = { Text(stack.name) },
                    supportingContent = {
                        val state = if (stack.isActive) "Aktif" else "Durduruldu"
                        val counts = "${stack.runningCount}/${stack.containers.size} konteyner çalışıyor"
                        val origin = if (stack.isExternal) "\nPortainer dışında kurulmuş (docker compose)" else ""
                        Text("$state · $counts$origin", style = MaterialTheme.typography.bodySmall)
                    },
                    trailingContent = {
                        Row {
                            stack.managed?.let { managed ->
                                if (managed.isGit) {
                                    IconButton(onClick = { onGitRedeploy(managed) }) { Icon(Icons.Default.Sync, contentDescription = "Git'ten güncelle") }
                                } else {
                                    IconButton(onClick = { onEdit(managed) }) { Icon(Icons.Default.Edit, contentDescription = "Compose düzenle") }
                                }
                            }
                            if (stack.isActive) {
                                IconButton(onClick = { onStop(stack) }) { Icon(Icons.Default.Stop, contentDescription = "Durdur") }
                            } else {
                                IconButton(onClick = { onStart(stack) }) { Icon(Icons.Default.PlayArrow, contentDescription = "Başlat") }
                            }
                        }
                    },
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun ContainerLogs(client: PortainerClient, endpointId: Int, container: DockerContainer, refreshTick: Int) {
    var live by rememberSaveable { mutableStateOf(true) }
    var follow by remember { mutableStateOf(true) }
    val listState = rememberLazyListState()
    val (data, loading) = rememberPolling(container.id to live, refreshTick, if (live) 3_000 else Long.MAX_VALUE) {
        client.logs(endpointId, container.id, tail = 1000).trimEnd('\n').lines()
    }
    val lines = data?.getOrNull().orEmpty()

    LaunchedEffect(lines.size, lines.lastOrNull(), follow) {
        if (follow && lines.isNotEmpty()) listState.scrollToItem(lines.lastIndex)
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) follow = !listState.canScrollForward
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Dot(stateColor(container.state))
            Spacer(Modifier.width(8.dp))
            ContainerStatsLine(client, endpointId, container, Modifier.weight(1f))
            FilterChip(selected = live, onClick = { live = !live }, label = { Text("Canlı") })
        }
        if (loading && data == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        data?.exceptionOrNull()?.let { CenterMessage(it.message.orEmpty()); return }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().background(Color(0xFF0C0C0C)).padding(horizontal = 8.dp),
        ) {
            items(lines.size) { index ->
                Text(lines[index], color = Color(0xFFD4D4D4), fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 15.sp)
            }
        }
    }
}

@Composable
private fun ContainerTerminal(client: PortainerClient, endpointId: Int, container: DockerContainer, fontSize: Float) {
    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf<ContainerExecSession?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var starting by remember { mutableStateOf(false) }
    var size by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val snippets by (LocalContext.current.applicationContext as QsaApplication).snippets.snippets.collectAsStateWithLifecycle()

    fun open(cols: Int, rows: Int) {
        if (starting) return
        starting = true
        error = null
        scope.launch {
            val candidate = ContainerExecSession(client, endpointId, container.id, cols, rows, scope)
            try {
                candidate.start()
                session = candidate
            } catch (e: CancellationException) {
                candidate.close()
                throw e
            } catch (e: Exception) {
                candidate.close()
                error = e.message ?: "Konteyner terminali açılamadı."
            } finally {
                starting = false
            }
        }
    }

    DisposableEffect(Unit) { onDispose { session?.close() } }

    Box(Modifier.fillMaxSize()) {
        TerminalView(
            shell = session,
            fontSize = fontSize,
            onSizeChanged = { cols, rows ->
                size = cols to rows
                val current = session
                if (current == null) open(cols, rows) else current.resize(cols, rows)
            },
            onRestart = {
                session?.close()
                session = null
                size?.let { (cols, rows) -> open(cols, rows) }
            },
            closedMessage = "Konteyner oturumu kapandı",
            snippets = snippets,
        )
        if (starting) CircularProgressIndicator(Modifier.align(Alignment.Center))
        error?.let { message ->
            Column(
                Modifier.align(Alignment.Center).background(MaterialTheme.colorScheme.surface).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(message, textAlign = TextAlign.Center)
                TextButton(onClick = { size?.let { (cols, rows) -> open(cols, rows) } }) { Text("Tekrar dene") }
            }
        }
    }
}

@Composable
private fun ContainerStatsLine(client: PortainerClient, endpointId: Int, container: DockerContainer, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val running = container.state == ContainerState.RUNNING
    val (data, _) = rememberPolling(container.id to "stats", 0, 3_000) {
        if (running) client.stats(endpointId, container.id) else null
    }
    val stats = data?.getOrNull()
    Text(
        when {
            !running -> "Konteyner çalışmıyor"
            stats == null -> "İstatistik alınıyor…"
            else -> "CPU %.1f%% · RAM %s / %s · Ağ ↓%s ↑%s".format(
                stats.cpuPercent,
                android.text.format.Formatter.formatShortFileSize(context, stats.memoryUsed),
                android.text.format.Formatter.formatShortFileSize(context, stats.memoryLimit),
                android.text.format.Formatter.formatShortFileSize(context, stats.networkRx),
                android.text.format.Formatter.formatShortFileSize(context, stats.networkTx),
            )
        },
        style = MaterialTheme.typography.labelMedium,
        modifier = modifier,
        maxLines = 2,
    )
}

@Composable
private fun ImageList(client: PortainerClient, endpointId: Int, refreshKey: Int, onPrune: () -> Unit) {
    val context = LocalContext.current
    val (data, loading) = rememberPolling(endpointId to "images", refreshKey, 30_000) {
        client.images(endpointId) to client.usedImageIds(endpointId)
    }
    Column(Modifier.fillMaxSize()) {
        if (loading && data == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        data?.exceptionOrNull()?.let { CenterMessage(it.message.orEmpty()); return }
        val (images, used) = data?.getOrNull() ?: return
        val unused = images.filter { it.id !in used }
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${images.size} imaj · ${android.text.format.Formatter.formatShortFileSize(context, images.sumOf { it.size })}", style = MaterialTheme.typography.titleSmall)
                Text(
                    "${unused.size} kullanılmıyor · ${android.text.format.Formatter.formatShortFileSize(context, unused.sumOf { it.size })}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(onClick = onPrune, enabled = unused.isNotEmpty()) { Text("Temizle") }
        }
        HorizontalDivider()
        LazyColumn(Modifier.fillMaxSize()) {
            items(images, key = { it.id }) { image ->
                val inUse = image.id in used
                ListItem(
                    leadingContent = { Dot(if (inUse) RUNNING_COLOR else STOPPED_COLOR) },
                    headlineContent = { Text(image.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text(
                            android.text.format.Formatter.formatShortFileSize(context, image.size) + if (inUse) " · kullanılıyor" else " · kullanılmıyor",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun StackEditor(client: PortainerClient, stack: PortainerStack, snackbar: SnackbarHostState, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var original by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var askDeploy by remember { mutableStateOf(false) }
    var pullImage by remember { mutableStateOf(false) }

    LaunchedEffect(stack.id) {
        runCatching { client.stackFile(stack) }
            .onSuccess { original = it; text = it }
            .onFailure { error = it.message }
    }

    Column(Modifier.fillMaxSize()) {
        when {
            error != null -> CenterMessage(error.orEmpty())
            original == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else -> {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (text != original) "Kaydedilmemiş değişiklikler var" else "docker-compose.yml",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(onClick = { askDeploy = true }, enabled = text != original && !saving) { Text("Kaydet ve dağıt") }
                }
                if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                androidx.compose.foundation.text.BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .widthIn(min = 1600.dp)
                        .padding(12.dp),
                )
            }
        }
    }

    if (askDeploy) {
        AlertDialog(
            onDismissRequest = { askDeploy = false },
            title = { Text("Stack yeniden dağıtılsın mı?") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("İmajları da güncelle (pull)", style = MaterialTheme.typography.bodyLarge)
                        Text("Kapalıysa mevcut imajlarla yeniden başlatılır.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = pullImage, onCheckedChange = { pullImage = it })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    askDeploy = false
                    saving = true
                    scope.launch {
                        try {
                            client.updateStack(stack, text, pullImage)
                            original = text
                            snackbar.showSnackbar("${stack.name} dağıtılıyor")
                            onDone()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            snackbar.showSnackbar(e.message ?: "Dağıtılamadı")
                        } finally {
                            saving = false
                        }
                    }
                }) { Text("Dağıt") }
            },
            dismissButton = { TextButton(onClick = { askDeploy = false }) { Text("Vazgeç") } },
        )
    }
}

@Composable
private fun Dot(color: Color) {
    Box(Modifier.size(14.dp).clip(CircleShape).background(color))
}

@Composable
private fun CenterMessage(message: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(message, textAlign = TextAlign.Center)
    }
}

private val RUNNING_COLOR = Color(0xFF2E9E5B)
private val STOPPED_COLOR = Color(0xFF9E9E9E)

private fun stateColor(state: ContainerState) = when (state) {
    ContainerState.RUNNING -> RUNNING_COLOR
    ContainerState.PAUSED -> Color(0xFFF9A825)
    ContainerState.RESTARTING -> Color(0xFF1E88E5)
    ContainerState.DEAD -> Color(0xFFD32F2F)
    ContainerState.EXITED, ContainerState.CREATED, ContainerState.UNKNOWN -> STOPPED_COLOR
}
