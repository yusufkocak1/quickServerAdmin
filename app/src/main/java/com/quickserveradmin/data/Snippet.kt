package com.quickserveradmin.data

import android.content.Context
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
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class Snippet(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val command: String,
    val runImmediately: Boolean = true,
)

class SnippetRepository(context: Context) {

    private val file = File(context.filesDir, "snippets.bin")
    private val storage = SecureStorage(file)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _snippets = MutableStateFlow<List<Snippet>>(emptyList())
    val snippets: StateFlow<List<Snippet>> = _snippets.asStateFlow()

    init {
        scope.launch {
            mutex.withLock {
                _snippets.value = if (file.exists()) {
                    runCatching { json.decodeFromString<List<Snippet>>(storage.read().orEmpty()) }.getOrDefault(emptyList())
                } else {
                    DEFAULTS
                }
            }
        }
    }

    suspend fun save(snippet: Snippet) = update { list ->
        if (list.any { it.id == snippet.id }) list.map { if (it.id == snippet.id) snippet else it } else list + snippet
    }

    suspend fun delete(id: String) = update { list -> list.filterNot { it.id == id } }

    suspend fun replaceAll(snippets: List<Snippet>) = update { snippets }

    private suspend fun update(transform: (List<Snippet>) -> List<Snippet>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val updated = transform(_snippets.value)
            storage.write(json.encodeToString(updated))
            _snippets.value = updated
        }
    }

    companion object {
        val DEFAULTS = listOf(
            Snippet(name = "Disk kullanımı", command = "df -h"),
            Snippet(name = "Bellek", command = "free -h"),
            Snippet(name = "En çok kaynak kullananlar", command = "top -b -n 1 | head -n 20"),
            Snippet(name = "Docker konteynerleri", command = "docker ps --format 'table {{.Names}}\\t{{.Status}}\\t{{.Image}}'"),
            Snippet(name = "Compose güncelle", command = "docker compose pull && docker compose up -d", runImmediately = false),
            Snippet(name = "Sistem logları (son 100)", command = "journalctl -n 100 --no-pager"),
        )
    }
}
