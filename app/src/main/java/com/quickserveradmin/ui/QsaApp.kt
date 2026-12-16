package com.quickserveradmin.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.quickserveradmin.AppLock
import com.quickserveradmin.data.ServerRepository
import com.quickserveradmin.ui.lock.LockScreen
import com.quickserveradmin.ui.lock.LockUiState
import com.quickserveradmin.ui.server.ServerScreen
import com.quickserveradmin.ui.servers.ServerEditScreen
import com.quickserveradmin.ui.servers.ServerListScreen
import com.quickserveradmin.ui.settings.SettingsScreen
import com.quickserveradmin.ui.settings.SettingsEntry
import com.quickserveradmin.ui.settings.SnippetsScreen
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Backup
import com.quickserveradmin.ui.settings.BackupScreen
import androidx.compose.material.icons.filled.MonitorHeart
import com.quickserveradmin.ui.settings.ThemeScreen
import androidx.compose.ui.platform.LocalContext

@Composable
fun QsaApp(
    appLock: AppLock,
    repository: ServerRepository,
    lockUiState: LockUiState,
    onUnlockRequest: () -> Unit,
    onContinueWithoutLock: () -> Unit,
) {
    val locked by appLock.locked.collectAsStateWithLifecycle()
    var unlockedOnce by remember { mutableStateOf(false) }
    if (!locked) unlockedOnce = true

    Box(Modifier.fillMaxSize()) {
        if (unlockedOnce) AppNavigation(repository)
        if (locked) LockScreen(lockUiState, onUnlockRequest, onContinueWithoutLock)
    }
}

@Composable
private fun AppNavigation(repository: ServerRepository) {
    val app = LocalContext.current.applicationContext as com.quickserveradmin.QsaApplication
    val snippetRepository = app.snippets
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = "servers",
        enterTransition = { androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160)) },
        exitTransition = { androidx.compose.animation.ExitTransition.None },
        popEnterTransition = { androidx.compose.animation.EnterTransition.None },
        popExitTransition = { androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)) },
    ) {
        composable("servers") {
            val monitorState by app.monitorStore.state.collectAsStateWithLifecycle()
            ServerListScreen(
                repository = repository,
                health = monitorState.checks.mapValues { (_, check) ->
                    val (_, text) = com.quickserveradmin.monitor.ServerStatusWidget.describe(check)
                    val tone = when {
                        !check.reachable -> com.quickserveradmin.ui.components.Tone.DANGER
                        text.startsWith("Çevrimiçi") -> com.quickserveradmin.ui.components.Tone.SUCCESS
                        else -> com.quickserveradmin.ui.components.Tone.WARNING
                    }
                    com.quickserveradmin.ui.servers.ServerHealth(text.substringBefore(" ·"), tone)
                },
                onAdd = { navController.navigate("edit") },
                onEdit = { navController.navigate("edit?id=$it") },
                onOpen = { navController.navigate("server/$it") },
                onSettings = { navController.navigate("settings") },
            )
        }
        composable(
            "edit?id={id}",
            arguments = listOf(navArgument("id") { type = NavType.StringType; nullable = true }),
        ) { entry ->
            ServerEditScreen(
                repository = repository,
                serverId = entry.arguments?.getString("id"),
                onDone = { navController.popBackStack() },
            )
        }
        composable("settings") {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                entries = listOf(
                    SettingsEntry("Tema", "Canlı, Material You veya Kurumsal", Icons.Default.Palette) { navController.navigate("theme") },
                    SettingsEntry("Hazır komutlar", "Terminalde tek dokunuşla çalıştır", Icons.Default.Bolt) { navController.navigate("snippets") },
                    SettingsEntry("Yedekleme", "Şifreli yedek al veya geri yükle", Icons.Default.Backup) { navController.navigate("backup") },
                    SettingsEntry("İzlemeyi şimdi çalıştır", "İzlenen sunucuları hemen kontrol et (normalde 15 dakikada bir)", Icons.Default.MonitorHeart) {
                        com.quickserveradmin.monitor.MonitorWorker.runNow(app)
                        android.widget.Toast.makeText(app, "Kontrol başlatıldı", android.widget.Toast.LENGTH_SHORT).show()
                    },
                ),
            )
        }
        composable("theme") {
            ThemeScreen(preferences = (LocalContext.current.applicationContext as com.quickserveradmin.QsaApplication).preferences, onBack = { navController.popBackStack() })
        }
        composable("backup") {
            BackupScreen(servers = repository, snippets = snippetRepository, onBack = { navController.popBackStack() })
        }
        composable("snippets") {
            SnippetsScreen(repository = snippetRepository, onBack = { navController.popBackStack() })
        }
        composable("server/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            ServerScreen(
                serverId = entry.arguments?.getString("id").orEmpty(),
                onBack = { navController.popBackStack() },
            )
        }
    }
}
