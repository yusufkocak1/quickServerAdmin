package com.quickserveradmin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quickserveradmin.data.AppPreferences
import com.quickserveradmin.ui.components.AppCard
import com.quickserveradmin.ui.theme.AppStyle
import androidx.glance.appwidget.updateAll

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeScreen(preferences: AppPreferences, onBack: () -> Unit) {
    val current by preferences.style.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(current) {
        runCatching { com.quickserveradmin.monitor.ServerStatusWidget().updateAll(context) }
        runCatching { com.quickserveradmin.monitor.JenkinsPipelinesWidget().updateAll(context) }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Tema") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AppStyle.entries.forEach { style ->
                AppCard(Modifier.fillMaxWidth(), onClick = { preferences.setStyle(style) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = style == current, onClick = { preferences.setStyle(style) })
                        Column(Modifier.weight(1f)) {
                            Text(style.label, style = MaterialTheme.typography.titleSmall)
                            Text(style.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Text(
                "Açık/koyu mod telefonun sistem ayarını izler.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}
