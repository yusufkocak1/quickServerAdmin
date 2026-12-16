package com.quickserveradmin.ui.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.quickserveradmin.ui.components.IconBadge
import com.quickserveradmin.ui.theme.opaqueAppBackground

data class LockUiState(
    val error: String? = null,
    val canContinueWithoutLock: Boolean = false,
)

@Composable
fun LockScreen(
    state: LockUiState,
    onUnlockRequest: () -> Unit,
    onContinueWithoutLock: () -> Unit,
) {
    LaunchedEffect(Unit) { onUnlockRequest() }

    Surface(modifier = Modifier.fillMaxSize().opaqueAppBackground(), color = androidx.compose.ui.graphics.Color.Transparent) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            IconBadge(Icons.Default.Terminal, size = 72.dp)
            Spacer(Modifier.height(20.dp))
            Text("QuickServerAdmin", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Text(
                "Sunucu yönetimi için güvenli erişim",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            state.error?.let {
                Spacer(Modifier.height(20.dp))
                Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.weight(1f))
            Button(onClick = onUnlockRequest, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.size(10.dp))
                Text("Kilidi aç")
            }
            if (state.canContinueWithoutLock) {
                TextButton(onClick = onContinueWithoutLock, modifier = Modifier.padding(top = 8.dp)) { Text("Kilitsiz devam et") }
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(14.dp))
                Text(
                    "  Veriler bu cihazda şifreli tutulur",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}
