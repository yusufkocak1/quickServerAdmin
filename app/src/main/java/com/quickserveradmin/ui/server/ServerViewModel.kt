package com.quickserveradmin.ui.server

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jcraft.jsch.Session
import com.quickserveradmin.QsaApplication
import com.quickserveradmin.data.Server
import com.quickserveradmin.data.PortForwardRule
import com.quickserveradmin.data.Shortcut
import com.quickserveradmin.ssh.HostKeyMismatchException
import com.quickserveradmin.ssh.PortForwarder
import com.quickserveradmin.ssh.ProcessMonitor
import com.quickserveradmin.ssh.ServerStats
import com.quickserveradmin.ssh.ServerStatsCollector
import com.quickserveradmin.ssh.SftpBrowser
import com.quickserveradmin.ssh.ShellSession
import com.quickserveradmin.ssh.SshConnector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.thread

sealed interface ConnectionState {
    data object Idle : ConnectionState
    data object Connecting : ConnectionState
    data class Connected(val fingerprint: String) : ConnectionState
    data class Failed(val message: String, val newFingerprint: String? = null) : ConnectionState
}

private val RECONNECT_DELAYS = listOf(500L, 3_000L, 10_000L)

class ServerViewModel(application: Application, private val serverId: String) : AndroidViewModel(application) {

    private val repository = (application as QsaApplication).serverRepository
    private val shellMutex = Mutex()
    private var session: Session? = null
    private var forwarder: PortForwarder? = null
    private var terminalSize: Pair<Int, Int>? = null

    val server: StateFlow<Server?> = repository.servers
        .map { list -> list.find { it.id == serverId } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, repository.find(serverId))

    private val _connection = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    val connection: StateFlow<ConnectionState> = _connection.asStateFlow()

    private val _shells = MutableStateFlow<List<ShellSession>>(emptyList())
    val shells: StateFlow<List<ShellSession>> = _shells.asStateFlow()

    private val _activeShellIndex = MutableStateFlow(0)
    val activeShellIndex: StateFlow<Int> = _activeShellIndex.asStateFlow()

    val shell: StateFlow<ShellSession?> = kotlinx.coroutines.flow.combine(_shells, _activeShellIndex) { list, index ->
        list.getOrNull(index) ?: list.lastOrNull()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _files = MutableStateFlow<SftpBrowser?>(null)
    val files: StateFlow<SftpBrowser?> = _files.asStateFlow()

    val fontSize = MutableStateFlow(13f)

    private val _stats = MutableStateFlow<Result<ServerStats>?>(null)
    val stats: StateFlow<Result<ServerStats>?> = _stats.asStateFlow()

    private val _reachability = MutableStateFlow<Long?>(null)
    val reachability: StateFlow<Long?> = _reachability.asStateFlow()

    private val _reachabilityChecked = MutableStateFlow(false)
    val reachabilityChecked: StateFlow<Boolean> = _reachabilityChecked.asStateFlow()

    private var connectJob: Job? = null
    private val desiredForwards = mutableSetOf<String>()

    private val _activeForwards = MutableStateFlow<Map<String, Int>>(emptyMap())
    val activeForwards: StateFlow<Map<String, Int>> = _activeForwards.asStateFlow()

    private val _forwardError = MutableStateFlow<String?>(null)
    val forwardError: StateFlow<String?> = _forwardError.asStateFlow()
    private var watchdog: Job? = null
    private val registryKey = "$serverId@${System.identityHashCode(this)}"
    private val connections = (application as QsaApplication).connections

    private val _reconnecting = MutableStateFlow(false)
    val reconnecting: StateFlow<Boolean> = _reconnecting.asStateFlow()

    fun connectIfIdle() {
        val state = _connection.value
        if (state is ConnectionState.Idle) connect()
    }

    suspend fun ensureConnected(): Boolean {
        if (_connection.value is ConnectionState.Connected && session?.isConnected == true) return true
        if (_connection.value !is ConnectionState.Connecting) connect()
        connectJob?.join()
        return _connection.value is ConnectionState.Connected
    }

    fun disconnect() {
        desiredForwards.clear()
        _activeForwards.value = emptyMap()
        connectJob?.cancel()
        watchdog?.cancel()
        connections.unregister(registryKey)
        viewModelScope.launch(Dispatchers.IO) {
            closeConnection()
            _stats.value = null
            _connection.value = ConnectionState.Idle
        }
    }

    fun refreshStats() {
        val activeSession = session?.takeIf { it.isConnected } ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _stats.value = runCatching { ServerStatsCollector.collect(activeSession) }
        }
    }

    fun checkReachability() {
        val target = server.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _reachability.value = ServerStatsCollector.measureReachability(target.host, target.port)
            _reachabilityChecked.value = true
        }
    }

    fun connect() {
        connectJob = viewModelScope.launch(Dispatchers.IO) {
            closeConnection()
            _connection.value = ConnectionState.Connecting
            val target = repository.find(serverId)
            if (target == null) {
                _connection.value = ConnectionState.Failed("Sunucu bulunamadı.")
                return@launch
            }
            try {
                val connection = SshConnector.connect(target)
                if (!isActive) {
                    connection.session.disconnect()
                    return@launch
                }
                session = connection.session
                forwarder = PortForwarder(connection.session)
                if (target.hostKeyFingerprint == null) {
                    repository.save(target.copy(hostKeyFingerprint = connection.hostKeyFingerprint))
                }
                _files.value = SftpBrowser(connection.session, viewModelScope, getApplication<Application>().contentResolver)
                _connection.value = ConnectionState.Connected(connection.hostKeyFingerprint)
                connections.register(registryKey, target.name) { disconnect() }
                startWatchdog(connection.session)
                restoreForwards()
                refreshStats()
                terminalSize?.let { (cols, rows) -> shellMutex.withLock { openShell(cols, rows) } }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: HostKeyMismatchException) {
                connections.unregister(registryKey)
                _connection.value = ConnectionState.Failed(SshConnector.describe(e), e.actual)
            } catch (e: Exception) {
                if (!_reconnecting.value) connections.unregister(registryKey)
                _connection.value = ConnectionState.Failed(SshConnector.describe(e))
            }
        }
    }

    private fun startWatchdog(activeSession: Session) {
        watchdog?.cancel()
        watchdog = viewModelScope.launch(Dispatchers.IO) {
            while (activeSession.isConnected) delay(3_000)
            if (session === activeSession) reconnectAfterDrop()
        }
    }

    private suspend fun reconnectAfterDrop() {
        _reconnecting.value = true
        try {
            for (wait in RECONNECT_DELAYS) {
                delay(wait)
                connect()
                connectJob?.join()
                if (_connection.value is ConnectionState.Connected) return
            }
            connections.unregister(registryKey)
            _connection.value = ConnectionState.Failed("Bağlantı koptu ve yeniden bağlanılamadı.")
        } finally {
            _reconnecting.value = false
        }
    }

    fun trustNewHostKey(fingerprint: String) {
        viewModelScope.launch {
            repository.find(serverId)?.let { repository.save(it.copy(hostKeyFingerprint = fingerprint)) }
            connect()
        }
    }

    fun onTerminalSize(cols: Int, rows: Int) {
        terminalSize = cols to rows
        viewModelScope.launch(Dispatchers.IO) {
            shellMutex.withLock {
                val current = _shells.value
                if (current.isEmpty()) {
                    if (session?.isConnected == true) openShell(cols, rows)
                } else {
                    current.filterNot { it.closed.value }.forEach { it.resize(cols, rows) }
                }
            }
        }
    }

    fun restartShell() {
        val (cols, rows) = terminalSize ?: return
        viewModelScope.launch(Dispatchers.IO) {
            shellMutex.withLock {
                val index = _activeShellIndex.value
                _shells.value.getOrNull(index)?.close()
                _shells.value = _shells.value.filterIndexed { i, _ -> i != index }
                if (session?.isConnected == true) openShell(cols, rows, insertAt = index) else connect()
            }
        }
    }

    fun newShell() {
        val (cols, rows) = terminalSize ?: return
        viewModelScope.launch(Dispatchers.IO) {
            shellMutex.withLock { if (session?.isConnected == true) openShell(cols, rows) }
        }
    }

    fun selectShell(index: Int) {
        _activeShellIndex.value = index.coerceIn(0, (_shells.value.size - 1).coerceAtLeast(0))
    }

    fun closeShell(index: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            shellMutex.withLock {
                _shells.value.getOrNull(index)?.close()
                val remaining = _shells.value.filterIndexed { i, _ -> i != index }
                _shells.value = remaining
                _activeShellIndex.value = _activeShellIndex.value.coerceAtMost((remaining.size - 1).coerceAtLeast(0))
                if (remaining.isEmpty()) {
                    terminalSize?.let { (cols, rows) -> if (session?.isConnected == true) openShell(cols, rows) }
                }
            }
        }
    }

    fun saveShortcut(shortcut: Shortcut) {
        viewModelScope.launch {
            val current = repository.find(serverId) ?: return@launch
            val shortcuts = if (current.shortcuts.any { it.id == shortcut.id }) {
                current.shortcuts.map { if (it.id == shortcut.id) shortcut else it }
            } else {
                current.shortcuts + shortcut
            }
            repository.save(current.copy(shortcuts = shortcuts))
        }
    }

    fun deleteShortcut(id: String) {
        viewModelScope.launch {
            val current = repository.find(serverId) ?: return@launch
            repository.save(current.copy(shortcuts = current.shortcuts.filterNot { it.id == id }))
        }
    }

    suspend fun resolveShortcutUrl(shortcut: Shortcut): Result<String> = withContext(Dispatchers.IO) {
        if (!shortcut.useTunnel) return@withContext Result.success(shortcut.url.trim())
        if (!ensureConnected()) {
            val reason = (_connection.value as? ConnectionState.Failed)?.message.orEmpty()
            return@withContext Result.failure(IllegalStateException("SSH tüneli için sunucuya bağlanılamadı. $reason".trim()))
        }
        val activeForwarder = forwarder ?: return@withContext Result.failure(IllegalStateException("SSH tüneli açılamadı."))
        runCatching { activeForwarder.localUrlFor(shortcut.url, PortForwarder.stablePortFor(shortcut.id)) }
            .recoverCatching { throw IllegalStateException("Tünel açılamadı: ${SshConnector.describe(it)}") }
    }

    fun setForwardEnabled(rule: PortForwardRule, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (enabled) {
                desiredForwards += rule.id
                if (!ensureConnected()) {
                    _forwardError.value = "Port yönlendirme için sunucuya bağlanılamadı."
                    return@launch
                }
                activateForward(rule)
            } else {
                desiredForwards -= rule.id
                _activeForwards.value[rule.id]?.let { forwarder?.remove(it) }
                _activeForwards.value = _activeForwards.value - rule.id
            }
        }
    }

    fun savePortForward(rule: PortForwardRule) {
        viewModelScope.launch {
            val current = repository.find(serverId) ?: return@launch
            val rules = if (current.portForwards.any { it.id == rule.id }) {
                current.portForwards.map { if (it.id == rule.id) rule else it }
            } else {
                current.portForwards + rule
            }
            repository.save(current.copy(portForwards = rules))
            if (rule.id in _activeForwards.value) {
                setForwardEnabled(rule, false)
                setForwardEnabled(rule, true)
            }
        }
    }

    fun deletePortForward(rule: PortForwardRule) {
        setForwardEnabled(rule, false)
        viewModelScope.launch {
            val current = repository.find(serverId) ?: return@launch
            repository.save(current.copy(portForwards = current.portForwards.filterNot { it.id == rule.id }))
        }
    }

    fun clearForwardError() {
        _forwardError.value = null
    }

    private fun activateForward(rule: PortForwardRule) {
        val active = forwarder ?: return
        try {
            val port = active.forward(rule.localPort, rule.remoteHost, rule.remotePort)
            _activeForwards.value = _activeForwards.value + (rule.id to port)
        } catch (e: Exception) {
            desiredForwards -= rule.id
            _forwardError.value = "${rule.name}: yerel port ${rule.localPort} kullanılamıyor (${SshConnector.describe(e)})."
        }
    }

    private fun restoreForwards() {
        _activeForwards.value = emptyMap()
        val rules = repository.find(serverId)?.portForwards.orEmpty()
        rules.filter { it.id in desiredForwards }.forEach(::activateForward)
    }

    suspend fun systemd(): com.quickserveradmin.ssh.SystemdClient? {
        if (!ensureConnected()) return null
        val activeSession = session ?: return null
        val target = repository.find(serverId) ?: return null
        val sudoPassword = target.password.takeIf { target.authType == com.quickserveradmin.data.AuthType.PASSWORD && it.isNotEmpty() }
        return com.quickserveradmin.ssh.SystemdClient(
            activeSession,
            com.quickserveradmin.ssh.Privileged(activeSession, isRoot = target.username == "root", sudoPassword = sudoPassword),
        )
    }

    suspend fun processMonitor(): ProcessMonitor? = if (ensureConnected()) session?.let(::ProcessMonitor) else null

    fun changeFontSize(delta: Float) {
        fontSize.value = (fontSize.value + delta).coerceIn(8f, 24f)
    }

    private fun openShell(cols: Int, rows: Int, insertAt: Int? = null) {
        val activeSession = session ?: return
        try {
            val shell = ShellSession(activeSession, cols, rows, viewModelScope)
            shell.start()
            val list = _shells.value.toMutableList()
            val position = insertAt?.coerceIn(0, list.size) ?: list.size
            list.add(position, shell)
            _shells.value = list
            _activeShellIndex.value = position
        } catch (e: Exception) {
            _connection.value = ConnectionState.Failed(SshConnector.describe(e))
        }
    }

    private fun closeConnection() {
        _shells.value.forEach { it.close() }
        _shells.value = emptyList()
        _activeShellIndex.value = 0
        _files.value?.close()
        _files.value = null
        forwarder = null
        session?.disconnect()
        session = null
    }

    override fun onCleared() {
        connections.unregister(registryKey)
        val shells = _shells.value
        val files = _files.value
        val activeSession = session
        thread {
            shells.forEach { it.close() }
            files?.close()
            activeSession?.disconnect()
        }
    }
}
