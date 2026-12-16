package com.quickserveradmin.ui.server

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jcraft.jsch.Session
import com.quickserveradmin.QsaApplication
import com.quickserveradmin.data.Server
import com.quickserveradmin.ssh.HostKeyMismatchException
import com.quickserveradmin.ssh.SftpBrowser
import com.quickserveradmin.ssh.ShellSession
import com.quickserveradmin.ssh.SshConnector
import kotlinx.coroutines.Dispatchers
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
import kotlin.concurrent.thread

sealed interface ConnectionState {
    data object Connecting : ConnectionState
    data class Connected(val fingerprint: String) : ConnectionState
    data class Failed(val message: String, val newFingerprint: String? = null) : ConnectionState
}

class ServerViewModel(application: Application, private val serverId: String) : AndroidViewModel(application) {

    private val repository = (application as QsaApplication).serverRepository
    private val shellMutex = Mutex()
    private var session: Session? = null
    private var terminalSize: Pair<Int, Int>? = null

    val server: StateFlow<Server?> = repository.servers
        .map { list -> list.find { it.id == serverId } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, repository.find(serverId))

    private val _connection = MutableStateFlow<ConnectionState>(ConnectionState.Connecting)
    val connection: StateFlow<ConnectionState> = _connection.asStateFlow()

    private val _shell = MutableStateFlow<ShellSession?>(null)
    val shell: StateFlow<ShellSession?> = _shell.asStateFlow()

    private val _files = MutableStateFlow<SftpBrowser?>(null)
    val files: StateFlow<SftpBrowser?> = _files.asStateFlow()

    val fontSize = MutableStateFlow(13f)

    init {
        connect()
    }

    fun connect() {
        viewModelScope.launch(Dispatchers.IO) {
            closeConnection()
            _connection.value = ConnectionState.Connecting
            val target = repository.find(serverId)
            if (target == null) {
                _connection.value = ConnectionState.Failed("Sunucu bulunamadı.")
                return@launch
            }
            try {
                val connection = SshConnector.connect(target)
                session = connection.session
                if (target.hostKeyFingerprint == null) {
                    repository.save(target.copy(hostKeyFingerprint = connection.hostKeyFingerprint))
                }
                _files.value = SftpBrowser(connection.session, viewModelScope, getApplication<Application>().contentResolver)
                    .also { it.openHome() }
                _connection.value = ConnectionState.Connected(connection.hostKeyFingerprint)
                terminalSize?.let { (cols, rows) -> shellMutex.withLock { openShell(cols, rows) } }
            } catch (e: HostKeyMismatchException) {
                _connection.value = ConnectionState.Failed(SshConnector.describe(e), e.actual)
            } catch (e: Exception) {
                _connection.value = ConnectionState.Failed(SshConnector.describe(e))
            }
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
                val current = _shell.value
                when {
                    current != null && !current.closed.value -> current.resize(cols, rows)
                    current == null && session?.isConnected == true -> openShell(cols, rows)
                }
            }
        }
    }

    fun restartShell() {
        val (cols, rows) = terminalSize ?: return
        viewModelScope.launch(Dispatchers.IO) {
            shellMutex.withLock {
                _shell.value?.close()
                _shell.value = null
                if (session?.isConnected == true) openShell(cols, rows) else connect()
            }
        }
    }

    fun changeFontSize(delta: Float) {
        fontSize.value = (fontSize.value + delta).coerceIn(8f, 24f)
    }

    private fun openShell(cols: Int, rows: Int) {
        val activeSession = session ?: return
        try {
            val shell = ShellSession(activeSession, cols, rows, viewModelScope)
            shell.start()
            _shell.value = shell
            viewModelScope.launch {
                shell.closed.first { it }
                if (session?.isConnected != true && _connection.value is ConnectionState.Connected) {
                    _connection.value = ConnectionState.Failed("Bağlantı koptu.")
                }
            }
        } catch (e: Exception) {
            _connection.value = ConnectionState.Failed(SshConnector.describe(e))
        }
    }

    private fun closeConnection() {
        _shell.value?.close()
        _shell.value = null
        _files.value?.close()
        _files.value = null
        session?.disconnect()
        session = null
    }

    override fun onCleared() {
        val shell = _shell.value
        val files = _files.value
        val activeSession = session
        thread {
            shell?.close()
            files?.close()
            activeSession?.disconnect()
        }
    }
}
