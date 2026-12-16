package com.quickserveradmin.monitor

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class MonitorStore(context: Context) {

    private val file = File(context.filesDir, "monitor_state.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _state = MutableStateFlow(read())
    val state: StateFlow<MonitorState> = _state.asStateFlow()

    @Synchronized
    fun update(transform: (MonitorState) -> MonitorState) {
        val updated = transform(_state.value)
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json.encodeToString(updated))
        tmp.renameTo(file)
        _state.value = updated
    }

    fun reload() {
        _state.value = read()
    }

    private fun read(): MonitorState =
        runCatching { json.decodeFromString<MonitorState>(file.readText()) }.getOrDefault(MonitorState())
}
