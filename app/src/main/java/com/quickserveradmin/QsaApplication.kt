package com.quickserveradmin

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.quickserveradmin.data.ServerRepository
import com.quickserveradmin.data.SnippetRepository
import com.quickserveradmin.ssh.ConnectionRegistry
import com.quickserveradmin.ssh.SshKeepAliveService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class QsaApplication : Application() {

    lateinit var serverRepository: ServerRepository
        private set

    val appLock = AppLock()

    val snippets by lazy { SnippetRepository(this) }

    val preferences by lazy { com.quickserveradmin.data.AppPreferences(this) }

    val connections by lazy { ConnectionRegistry(this) }

    override fun onCreate() {
        super.onCreate()
        serverRepository = ServerRepository(this)
        SshKeepAliveService.createChannel(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(appLock)
    }
}

class AppLock(private val relockAfterMillis: Long = 30_000) : DefaultLifecycleObserver {

    private val _locked = MutableStateFlow(true)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    private var backgroundedAt = 0L

    fun unlock() {
        _locked.value = false
    }

    override fun onStop(owner: LifecycleOwner) {
        backgroundedAt = System.currentTimeMillis()
    }

    override fun onStart(owner: LifecycleOwner) {
        if (backgroundedAt != 0L && System.currentTimeMillis() - backgroundedAt > relockAfterMillis) {
            _locked.value = true
        }
    }
}
