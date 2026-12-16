package com.quickserveradmin.ssh

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.Session
import com.jcraft.jsch.SftpProgressMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RemoteFile(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val isLink: Boolean,
    val size: Long,
    val modifiedSeconds: Long,
    val permissions: String,
)

data class Transfer(val title: String, val total: Long, val done: Long)

data class FilesState(
    val path: String = "",
    val home: String = "",
    val entries: List<RemoteFile> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val transfer: Transfer? = null,
)

class SftpBrowser(
    private val session: Session,
    private val scope: CoroutineScope,
    private val resolver: ContentResolver,
) {
    private val dispatcher = Dispatchers.IO.limitedParallelism(1)
    private var channel: ChannelSftp? = null

    @Volatile
    private var cancelRequested = false

    private val _state = MutableStateFlow(FilesState())
    val state: StateFlow<FilesState> = _state.asStateFlow()

    fun openHome() = operation {
        val home = home
        _state.update { it.copy(home = home) }
        list(home)
    }

    fun open(path: String) = operation { list(path) }

    fun refresh() = open(_state.value.path.ifEmpty { "/" })

    fun goUp() {
        val path = _state.value.path
        if (path.isEmpty() || path == "/") return
        open(parentOf(path))
    }

    fun createDirectory(name: String) = operation {
        mkdir(childOf(_state.value.path, name))
        list(_state.value.path)
    }

    fun rename(file: RemoteFile, newName: String) = operation {
        rename(file.path, childOf(parentOf(file.path), newName))
        list(_state.value.path)
    }

    fun delete(file: RemoteFile) = operation {
        deleteRecursive(file.path, file.isDirectory && !file.isLink)
        list(_state.value.path)
        _state.update { it.copy(message = "${file.name} silindi") }
    }

    fun download(file: RemoteFile, target: Uri) = operation {
        val monitor = Monitor("İndiriliyor: ${file.name}", file.size)
        try {
            resolver.openOutputStream(target)?.use { get(file.path, it, monitor) }
                ?: error("Hedef dosya açılamadı")
        } finally {
            monitor.finish()
        }
        _state.update { it.copy(message = if (cancelRequested) "İndirme iptal edildi" else "${file.name} indirildi") }
    }

    fun upload(source: Uri) = operation {
        val (name, size) = queryNameAndSize(source)
        val monitor = Monitor("Yükleniyor: $name", size)
        try {
            resolver.openInputStream(source)?.use { put(it, childOf(_state.value.path, name), monitor, ChannelSftp.OVERWRITE) }
                ?: error("Kaynak dosya açılamadı")
        } finally {
            monitor.finish()
        }
        list(_state.value.path)
        _state.update { it.copy(message = if (cancelRequested) "Yükleme iptal edildi" else "$name yüklendi") }
    }

    suspend fun readText(file: RemoteFile): String = kotlinx.coroutines.withContext(dispatcher) {
        val channel = sftp()
        val size = channel.stat(file.path).size
        if (size > MAX_EDITABLE_BYTES) throw IllegalStateException("Dosya düzenlemek için çok büyük (en fazla 1 MB).")
        val bytes = channel.get(file.path).use { it.readBytes() }
        if (bytes.take(8192).any { it == 0.toByte() }) throw IllegalStateException("Bu bir metin dosyası değil.")
        String(bytes, Charsets.UTF_8)
    }

    suspend fun writeText(path: String, text: String) = kotlinx.coroutines.withContext(dispatcher) {
        sftp().put(text.toByteArray(Charsets.UTF_8).inputStream(), path, ChannelSftp.OVERWRITE)
    }

    fun cancelTransfer() {
        cancelRequested = true
    }

    fun consumeMessage() = _state.update { it.copy(message = null, error = null) }

    fun close() {
        runCatching { channel?.disconnect() }
    }

    private fun operation(block: ChannelSftp.() -> Unit) {
        scope.launch(dispatcher) {
            cancelRequested = false
            _state.update { it.copy(loading = true, error = null) }
            try {
                sftp().block()
            } catch (e: Exception) {
                _state.update { it.copy(error = SshConnector.describe(e)) }
            } finally {
                _state.update { it.copy(loading = false, transfer = null) }
            }
        }
    }

    private fun sftp(): ChannelSftp {
        channel?.takeIf { it.isConnected }?.let { return it }
        return (session.openChannel("sftp") as ChannelSftp).also {
            it.connect(10_000)
            channel = it
        }
    }

    private fun ChannelSftp.list(path: String) {
        val entries = ls(path)
            .filter { it.filename != "." && it.filename != ".." }
            .map { entry ->
                val attrs = entry.attrs
                val fullPath = childOf(path, entry.filename)
                val isDirectory = attrs.isDir || (attrs.isLink && runCatching { stat(fullPath).isDir }.getOrDefault(false))
                RemoteFile(
                    name = entry.filename,
                    path = fullPath,
                    isDirectory = isDirectory,
                    isLink = attrs.isLink,
                    size = attrs.size,
                    modifiedSeconds = attrs.mTime.toLong(),
                    permissions = attrs.permissionsString,
                )
            }
            .sortedWith(compareByDescending<RemoteFile> { it.isDirectory }.thenBy { it.name.lowercase() })
        _state.update { it.copy(path = path, entries = entries) }
    }

    private fun ChannelSftp.deleteRecursive(path: String, isDirectory: Boolean) {
        if (!isDirectory) {
            rm(path)
            return
        }
        ls(path).filter { it.filename != "." && it.filename != ".." }.forEach {
            deleteRecursive(childOf(path, it.filename), it.attrs.isDir && !it.attrs.isLink)
        }
        rmdir(path)
    }

    private fun queryNameAndSize(uri: Uri): Pair<String, Long> {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val name = cursor.getString(0) ?: "dosya"
                val size = if (cursor.isNull(1)) -1L else cursor.getLong(1)
                return name to size
            }
        }
        return (uri.lastPathSegment ?: "dosya") to -1L
    }

    private inner class Monitor(private val title: String, private val total: Long) : SftpProgressMonitor {
        private var done = 0L
        private var lastUpdate = 0L

        init {
            _state.update { it.copy(transfer = Transfer(title, total, 0)) }
        }

        override fun init(op: Int, src: String?, dest: String?, max: Long) = Unit

        override fun count(count: Long): Boolean {
            done += count
            val now = System.currentTimeMillis()
            if (now - lastUpdate > 100) {
                lastUpdate = now
                _state.update { it.copy(transfer = Transfer(title, total, done)) }
            }
            return !cancelRequested
        }

        override fun end() = Unit

        fun finish() = _state.update { it.copy(transfer = null) }
    }

    companion object {
        const val MAX_EDITABLE_BYTES = 1_048_576L

        fun childOf(parent: String, name: String) = if (parent.endsWith("/")) parent + name else "$parent/$name"
        fun parentOf(path: String) = path.trimEnd('/').substringBeforeLast('/').ifEmpty { "/" }
    }
}
