package com.quickserveradmin.ui.server

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quickserveradmin.data.Shortcut
import com.quickserveradmin.jenkins.JenkinsBuild
import com.quickserveradmin.jenkins.JenkinsClient
import com.quickserveradmin.jenkins.JenkinsJob
import com.quickserveradmin.jenkins.JenkinsJobDetail
import com.quickserveradmin.jenkins.JenkinsParameter
import com.quickserveradmin.jenkins.JenkinsStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed interface JenkinsRoute {
    val path: List<String>

    data class Jobs(override val path: List<String>) : JenkinsRoute
    data class Job(override val path: List<String>) : JenkinsRoute
    data class Console(override val path: List<String>, val number: Int) : JenkinsRoute
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JenkinsScreen(viewModel: ServerViewModel, shortcut: Shortcut, onClose: () -> Unit, onOpenWeb: () -> Unit) {
    var client by remember { mutableStateOf<Result<JenkinsClient>?>(null) }
    val stack = remember { mutableStateListOf<JenkinsRoute>(JenkinsRoute.Jobs(emptyList())) }
    var refreshTick by remember { mutableStateOf(0) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(shortcut.id) {
        client = viewModel.resolveShortcutUrl(shortcut).map {
            JenkinsClient(it, shortcut.username, shortcut.password, allowInsecureTls = shortcut.useTunnel || shortcut.allowInsecureTls)
        }
    }

    BackHandler { if (stack.size > 1) stack.removeAt(stack.lastIndex) else onClose() }
    val route = stack.last()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            when (route) {
                                is JenkinsRoute.Jobs -> route.path.lastOrNull() ?: shortcut.name
                                is JenkinsRoute.Job -> route.path.last()
                                is JenkinsRoute.Console -> "${route.path.last()} #${route.number}"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            "Jenkins" + if (shortcut.useTunnel) " · SSH tüneli" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (stack.size > 1) stack.removeAt(stack.lastIndex) else onClose() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri")
                    }
                },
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
                result.isFailure -> ErrorMessage(result.exceptionOrNull()?.message.orEmpty())
                else -> {
                    val jenkins = result.getOrThrow()
                    when (route) {
                        is JenkinsRoute.Jobs -> JobList(jenkins, route.path, refreshTick) { job ->
                            stack += if (job.isFolder) JenkinsRoute.Jobs(route.path + job.name) else JenkinsRoute.Job(route.path + job.name)
                        }
                        is JenkinsRoute.Job -> JobDetail(jenkins, route.path, refreshTick, snackbar) { number ->
                            stack += JenkinsRoute.Console(route.path, number)
                        }
                        is JenkinsRoute.Console -> ConsoleView(jenkins, route.path, route.number, snackbar)
                    }
                }
            }
        }
    }
}

@Composable
internal fun <T> rememberPolling(key: Any, refreshTick: Int, intervalMillis: Long, load: suspend () -> T): Pair<Result<T>?, Boolean> {
    var data by remember(key) { mutableStateOf<Result<T>?>(null) }
    var loading by remember(key) { mutableStateOf(true) }
    LaunchedEffect(key, refreshTick) {
        while (true) {
            loading = true
            data = try {
                Result.success(load())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            loading = false
            delay(intervalMillis)
        }
    }
    return data to loading
}

@Composable
private fun JobList(client: JenkinsClient, path: List<String>, refreshTick: Int, onOpen: (JenkinsJob) -> Unit) {
    val (data, loading) = rememberPolling(path, refreshTick, 10_000) { client.jobs(path) }
    Column(Modifier.fillMaxSize()) {
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        val result = data ?: return
        result.exceptionOrNull()?.let { ErrorMessage(it.message.orEmpty()); return }
        val jobs = result.getOrThrow()
        if (jobs.isEmpty()) {
            ErrorMessage("Bu klasörde iş yok.")
            return
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(jobs, key = { it.name }) { job ->
                ListItem(
                    modifier = Modifier.clickable { onOpen(job) },
                    leadingContent = {
                        if (job.isFolder) Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        else StatusDot(job.status)
                    },
                    headlineContent = { Text(job.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        val last = job.lastBuild
                        Text(
                            when {
                                job.isFolder -> "Klasör"
                                last == null -> "Henüz build yok"
                                else -> "#${last.number} · ${describeBuild(last)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun JobDetail(
    client: JenkinsClient,
    path: List<String>,
    refreshTick: Int,
    snackbar: SnackbarHostState,
    onOpenBuild: (Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var localTick by remember { mutableStateOf(0) }
    var askParameters by remember { mutableStateOf<List<JenkinsParameter>?>(null) }
    var triggering by remember { mutableStateOf(false) }
    val (data, loading) = rememberPolling(path, refreshTick + localTick, 5_000) { client.job(path) }

    fun trigger(parameters: Map<String, String>?) {
        triggering = true
        scope.launch {
            try {
                val queue = client.trigger(path, parameters)
                snackbar.showSnackbar("Build kuyruğa alındı")
                localTick++
                val number = queue?.let { client.awaitBuildNumber(it) }
                if (number != null) onOpenBuild(number)
            } catch (e: Exception) {
                snackbar.showSnackbar(e.message ?: "Build başlatılamadı")
            } finally {
                triggering = false
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (loading || triggering) LinearProgressIndicator(Modifier.fillMaxWidth())
            val result = data ?: return@Column
            result.exceptionOrNull()?.let { ErrorMessage(it.message.orEmpty()); return@Column }
            val job = result.getOrThrow()
            JobHeader(job)
            HorizontalDivider()
            LazyColumn(Modifier.fillMaxSize()) {
                items(job.builds, key = { it.number }) { build ->
                    ListItem(
                        modifier = Modifier.clickable { onOpenBuild(build.number) },
                        leadingContent = { StatusDot(build.status) },
                        headlineContent = { Text("#${build.number}") },
                        supportingContent = {
                            Column {
                                Text(describeBuild(build), style = MaterialTheme.typography.bodySmall)
                                if (build.building && build.estimatedDuration > 0) {
                                    LinearProgressIndicator(
                                        progress = {
                                            ((System.currentTimeMillis() - build.timestamp).toFloat() / build.estimatedDuration).coerceIn(0f, 1f)
                                        },
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    )
                                }
                            }
                        },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                    )
                    HorizontalDivider()
                }
                item { Spacer(Modifier.size(88.dp)) }
            }
        }
        val job = data?.getOrNull()
        if (job != null && job.buildable) {
            ExtendedFloatingActionButton(
                onClick = { if (job.parameters.isEmpty()) trigger(null) else askParameters = job.parameters },
                icon = { Icon(Icons.Default.PlayArrow, contentDescription = null) },
                text = { Text(if (job.parameters.isEmpty()) "Build başlat" else "Parametrelerle başlat") },
                expanded = !triggering,
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            )
        }
    }

    askParameters?.let { parameters ->
        ParametersDialog(parameters, onDismiss = { askParameters = null }) {
            askParameters = null
            trigger(it)
        }
    }
}

@Composable
private fun JobHeader(job: JenkinsJobDetail) {
    Column(Modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(job.status)
            Spacer(Modifier.width(8.dp))
            Text(statusLabel(job.status), style = MaterialTheme.typography.titleSmall)
            if (job.inQueue) Text("  · kuyrukta", style = MaterialTheme.typography.bodySmall)
            if (!job.buildable) Text("  · devre dışı", style = MaterialTheme.typography.bodySmall)
        }
        job.description?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (job.parameters.isNotEmpty()) {
            Text(
                "Parametreler: " + job.parameters.joinToString { it.name },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ParametersDialog(
    parameters: List<JenkinsParameter>,
    onDismiss: () -> Unit,
    onStart: (Map<String, String>) -> Unit,
) {
    val values = remember { mutableStateMapOf<String, String>().apply { parameters.forEach { put(it.name, it.defaultValue) } } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Build parametreleri") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                parameters.forEach { parameter ->
                    val value = values[parameter.name].orEmpty()
                    Column {
                        when (parameter.kind) {
                            JenkinsParameter.Kind.BOOLEAN -> Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(parameter.name, modifier = Modifier.weight(1f))
                                Switch(checked = value == "true", onCheckedChange = { values[parameter.name] = it.toString() })
                            }
                            JenkinsParameter.Kind.CHOICE -> {
                                Text(parameter.name, style = MaterialTheme.typography.labelLarge)
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    parameter.choices.orEmpty().forEach { choice ->
                                        FilterChip(
                                            selected = value == choice,
                                            onClick = { values[parameter.name] = choice },
                                            label = { Text(choice) },
                                        )
                                    }
                                }
                            }
                            else -> OutlinedTextField(
                                value = value,
                                onValueChange = { values[parameter.name] = it },
                                label = { Text(parameter.name) },
                                singleLine = parameter.kind != JenkinsParameter.Kind.TEXT,
                                visualTransformation = if (parameter.kind == JenkinsParameter.Kind.PASSWORD) PasswordVisualTransformation()
                                else androidx.compose.ui.text.input.VisualTransformation.None,
                                keyboardOptions = if (parameter.kind == JenkinsParameter.Kind.PASSWORD) KeyboardOptions(keyboardType = KeyboardType.Password)
                                else KeyboardOptions.Default,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        parameter.description?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onStart(values.toMap()) }) { Text("Başlat") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
private fun ConsoleView(client: JenkinsClient, path: List<String>, number: Int, snackbar: SnackbarHostState) {
    val scope = rememberCoroutineScope()
    val lines = remember(path, number) { mutableStateListOf<String>() }
    var build by remember(path, number) { mutableStateOf<JenkinsBuild?>(null) }
    var error by remember(path, number) { mutableStateOf<String?>(null) }
    var follow by remember { mutableStateOf(true) }
    var stopping by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(path, number) {
        var start = 0L
        var partial = ""
        while (true) {
            try {
                val chunk = client.console(path, number, start)
                start = chunk.nextStart
                val text = partial + chunk.text
                val parts = text.split('\n')
                partial = parts.last()
                lines.addAll(parts.dropLast(1))
                if (lines.size > MAX_CONSOLE_LINES) lines.removeRange(0, lines.size - MAX_CONSOLE_LINES)
                build = client.build(path, number)
                error = null
                if (!chunk.hasMore) {
                    if (partial.isNotEmpty()) lines.add(partial)
                    break
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message
            }
            delay(1_500)
        }
    }

    LaunchedEffect(lines.size, follow) {
        if (follow && lines.isNotEmpty()) listState.scrollToItem(lines.lastIndex)
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) follow = !listState.canScrollForward
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            build?.let { current ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(current.status)
                    Spacer(Modifier.width(8.dp))
                    Text(statusLabel(current.status) + " · " + describeBuild(current), style = MaterialTheme.typography.bodySmall)
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp)) }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().background(Color(0xFF0C0C0C)).padding(horizontal = 8.dp),
            ) {
                itemsIndexed(lines) { _, line ->
                    Text(line, color = Color(0xFFD4D4D4), fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 15.sp)
                }
            }
        }
        if (build?.building == true) {
            ExtendedFloatingActionButton(
                onClick = {
                    stopping = true
                    scope.launch {
                        runCatching { client.stop(path, number) }
                            .onSuccess { snackbar.showSnackbar("Durdurma isteği gönderildi") }
                            .onFailure { snackbar.showSnackbar(it.message ?: "Durdurulamadı") }
                        stopping = false
                    }
                },
                icon = { Icon(Icons.Default.Stop, contentDescription = null) },
                text = { Text("Durdur") },
                expanded = !stopping,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            )
        }
    }
}

@Composable
private fun StatusDot(status: JenkinsStatus) {
    val color = when (status) {
        JenkinsStatus.SUCCESS -> Color(0xFF2E9E5B)
        JenkinsStatus.FAILURE -> Color(0xFFD32F2F)
        JenkinsStatus.UNSTABLE -> Color(0xFFF9A825)
        JenkinsStatus.RUNNING -> Color(0xFF1E88E5)
        JenkinsStatus.ABORTED, JenkinsStatus.NOT_BUILT, JenkinsStatus.DISABLED, JenkinsStatus.UNKNOWN -> Color(0xFF9E9E9E)
    }
    if (status == JenkinsStatus.RUNNING) {
        CircularProgressIndicator(Modifier.size(14.dp), color = color, strokeWidth = 2.dp)
    } else {
        Box(Modifier.size(14.dp).clip(CircleShape).background(color))
    }
}

@Composable
private fun ErrorMessage(message: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(message, textAlign = TextAlign.Center)
    }
}

private fun statusLabel(status: JenkinsStatus) = when (status) {
    JenkinsStatus.SUCCESS -> "Başarılı"
    JenkinsStatus.FAILURE -> "Başarısız"
    JenkinsStatus.UNSTABLE -> "Kararsız"
    JenkinsStatus.ABORTED -> "İptal edildi"
    JenkinsStatus.NOT_BUILT -> "Build edilmedi"
    JenkinsStatus.DISABLED -> "Devre dışı"
    JenkinsStatus.RUNNING -> "Çalışıyor"
    JenkinsStatus.UNKNOWN -> "Bilinmiyor"
}

private fun describeBuild(build: JenkinsBuild): String {
    val started = DateUtils.getRelativeTimeSpanString(build.timestamp, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
    val duration = if (build.building) System.currentTimeMillis() - build.timestamp else build.duration
    return "$started · ${formatDuration(duration)}" + if (build.building) " (sürüyor)" else ""
}

private fun formatDuration(millis: Long): String {
    val seconds = (millis / 1000).coerceAtLeast(0)
    return when {
        seconds < 60 -> "$seconds sn"
        seconds < 3600 -> "${seconds / 60} dk ${seconds % 60} sn"
        else -> "${seconds / 3600} sa ${seconds / 60 % 60} dk"
    }
}

private const val MAX_CONSOLE_LINES = 5_000
