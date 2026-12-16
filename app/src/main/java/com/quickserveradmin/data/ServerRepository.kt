package com.quickserveradmin.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class ServerRepository(context: Context) {

    private val storage = SecureStorage(File(context.filesDir, "servers.bin"))
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val loaded = kotlinx.coroutines.CompletableDeferred<Unit>()

    private val _servers = MutableStateFlow<List<Server>>(emptyList())
    val servers: StateFlow<List<Server>> = _servers.asStateFlow()

    init {
        scope.launch {
            mutex.withLock {
                _servers.value = runCatching { storage.read()?.let { json.decodeFromString<List<Server>>(it) } }
                    .onFailure { Log.e(TAG, "Failed to read servers", it) }
                    .getOrNull()
                    .orEmpty()
            }
            loaded.complete(Unit)
        }
    }

    suspend fun awaitLoaded() = loaded.await()

    fun find(id: String): Server? = _servers.value.find { it.id == id }

    suspend fun save(server: Server) = update { list ->
        if (list.any { it.id == server.id }) list.map { if (it.id == server.id) server else it } else list + server
    }

    suspend fun replaceAll(servers: List<Server>) = update { servers }

    suspend fun delete(id: String) = update { list -> list.filterNot { it.id == id } }

    private suspend fun update(transform: (List<Server>) -> List<Server>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val updated = transform(_servers.value)
            storage.write(json.encodeToString(updated))
            _servers.value = updated
        }
    }

    private companion object {
        const val TAG = "ServerRepository"
    }
}
