package com.quickserveradmin.ui.server

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quickserveradmin.data.Server
import com.quickserveradmin.data.Shortcut
import com.quickserveradmin.data.ShortcutType
import java.net.URI

val ShortcutType.icon: ImageVector
    get() = when (this) {
        ShortcutType.PORTAINER -> Icons.Default.ViewInAr
        ShortcutType.JENKINS -> Icons.Default.Build
        ShortcutType.GRAFANA -> Icons.Default.Insights
        ShortcutType.UPTIME_KUMA -> Icons.Default.MonitorHeart
        ShortcutType.PROXY_MANAGER -> Icons.Default.Router
        ShortcutType.OTHER -> Icons.Default.Language
    }

@Composable
fun ShortcutsPane(
    viewModel: ServerViewModel,
    server: Server?,
    connection: ConnectionState,
    onOpen: (Shortcut) -> Unit,
    onOpenWeb: (Shortcut) -> Unit,
) {
    val shortcuts = server?.shortcuts.orEmpty()
    var editing by remember { mutableStateOf<Shortcut?>(null) }
    var creating by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Shortcut?>(null) }
    val connected = connection is ConnectionState.Connected

    Box(Modifier.fillMaxSize()) {
        if (shortcuts.isEmpty()) {
            Text(
                "Sunucunda çalışan Portainer, Jenkins gibi uygulamalar için kısayol ekle.\n\n" +
                    "Dışarıya açık olmayan paneller \"SSH tüneli\" seçeneğiyle açılabilir.",
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(32.dp),
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(160.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(shortcuts, key = { it.id }) { shortcut ->
                    ShortcutCard(
                        shortcut = shortcut,
                        enabled = !shortcut.useTunnel || connected,
                        onOpen = { onOpen(shortcut) },
                        onOpenWeb = { onOpenWeb(shortcut) },
                        onEdit = { editing = shortcut },
                        onDelete = { pendingDelete = shortcut },
                    )
                }
                item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(72.dp)) }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { creating = true },
            icon = { Icon(Icons.Default.Add, contentDescription = null) },
            text = { Text("Kısayol Ekle") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    if (creating || editing != null) {
        ShortcutEditDialog(
            initial = editing,
            serverHost = server?.host.orEmpty(),
            onDismiss = { creating = false; editing = null },
            onSave = {
                viewModel.saveShortcut(it)
                creating = false
                editing = null
            },
        )
    }

    pendingDelete?.let { shortcut ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Kısayolu sil") },
            text = { Text("\"${shortcut.name}\" silinsin mi?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteShortcut(shortcut.id)
                    pendingDelete = null
                }) { Text("Sil") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Vazgeç") } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShortcutCard(
    shortcut: Shortcut,
    enabled: Boolean,
    onOpen: () -> Unit,
    onOpenWeb: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(enabled = enabled, onClick = onOpen, onLongClick = { menuOpen = true }),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    shortcut.type.icon,
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(32.dp),
                )
                Spacer(Modifier.weight(1f))
                Box {
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Menü") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Düzenle") }, onClick = { menuOpen = false; onEdit() })
                        if (shortcut.type.hasNativeScreen && enabled) {
                            DropdownMenuItem(text = { Text("Web arayüzünde aç") }, onClick = { menuOpen = false; onOpenWeb() })
                        }
                        if (!shortcut.useTunnel) {
                            DropdownMenuItem(text = { Text("Tarayıcıda aç") }, onClick = {
                                menuOpen = false
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(shortcut.url.trim()))) }
                            })
                        }
                        DropdownMenuItem(text = { Text("Sil") }, onClick = { menuOpen = false; onDelete() })
                    }
                }
            }
            Text(shortcut.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                shortcut.url,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (shortcut.useTunnel) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
                    Text(
                        if (enabled) " SSH tüneli" else " Bağlantı bekleniyor",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                if (shortcut.hasCredentials && shortcut.autoLogin) {
                    Text(
                        if (shortcut.useTunnel) " · Otomatik giriş" else "Otomatik giriş",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShortcutEditDialog(
    initial: Shortcut?,
    serverHost: String,
    onDismiss: () -> Unit,
    onSave: (Shortcut) -> Unit,
) {
    var type by remember { mutableStateOf(initial?.type ?: ShortcutType.PORTAINER) }
    var useTunnel by remember { mutableStateOf(initial?.useTunnel ?: false) }
    var name by remember { mutableStateOf(initial?.name ?: type.label) }
    var url by remember { mutableStateOf(initial?.url ?: type.defaultUrl(serverHost)) }
    var username by remember { mutableStateOf(initial?.username.orEmpty()) }
    var password by remember { mutableStateOf(initial?.password.orEmpty()) }
    var autoLogin by remember { mutableStateOf(initial?.autoLogin ?: true) }
    var allowInsecureTls by remember { mutableStateOf(initial?.allowInsecureTls ?: false) }
    var showPassword by remember { mutableStateOf(false) }

    val validUrl = runCatching { URI(url.trim()).let { it.scheme in listOf("http", "https") && !it.host.isNullOrBlank() } }
        .getOrDefault(false)

    fun swapHost(target: String) {
        runCatching {
            val uri = URI(url.trim())
            if (uri.host == serverHost || uri.host == "localhost" || uri.host == "127.0.0.1") {
                url = URI(uri.scheme, uri.userInfo, target, uri.port, uri.path, uri.query, uri.fragment).toString()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Yeni kısayol" else "Kısayolu düzenle") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShortcutType.entries.forEach { preset ->
                        FilterChip(
                            selected = type == preset,
                            onClick = {
                                if (name.isBlank() || name == type.label) name = preset.label
                                type = preset
                                url = preset.defaultUrl(if (useTunnel) "localhost" else serverHost)
                            },
                            label = { Text(preset.label) },
                            leadingIcon = { Icon(preset.icon, contentDescription = null, Modifier.size(18.dp)) },
                        )
                    }
                }
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Ad") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url, onValueChange = { url = it },
                    label = { Text("Adres") },
                    supportingText = {
                        Text(if (useTunnel) "Sunucunun kendisinden bakıldığı adres (ör. https://localhost:9443)" else "Telefonun erişeceği adres")
                    },
                    isError = url.isNotBlank() && !validUrl,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                SwitchRow(
                    title = "SSH tüneli ile aç",
                    subtitle = "Panel internete açık değilse (127.0.0.1'e bağlıysa) SSH bağlantısı üzerinden açılır.",
                    checked = useTunnel,
                ) {
                    useTunnel = it
                    swapHost(if (it) "localhost" else serverHost)
                }
                Text(
                    when (type) {
                        ShortcutType.JENKINS -> "Jenkins hesabı"
                        ShortcutType.PORTAINER -> "Portainer hesabı"
                        else -> "Hızlı giriş (isteğe bağlı)"
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
                if (type == ShortcutType.PORTAINER) {
                    Text(
                        "Portainer uygulama içinde API ile açılır. Kullanıcı adı + parola gir ya da kullanıcı adını boş bırakıp " +
                            "API anahtarı (ptr_…) kullan: Portainer'da sağ üstten kullanıcı → My account → Access tokens → Add access token.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (type == ShortcutType.JENKINS) {
                    Text(
                        "Jenkins uygulama içinde API ile açılır. Parola yerine API token önerilir: " +
                            "Jenkins'te sağ üstten kullanıcı adın → Security → API Token → Add new token.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = username, onValueChange = { username = it },
                    label = { Text("Kullanıcı adı") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = {
                        Text(
                            when (type) {
                                ShortcutType.JENKINS -> "API token veya parola"
                                ShortcutType.PORTAINER -> "Parola veya API anahtarı"
                                else -> "Parola"
                            },
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = null)
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                SwitchRow(
                    "Açılınca otomatik giriş yap",
                    if (type.hasNativeScreen) "Web arayüzünde açıldığında giriş formunu doldurur." else "Giriş formunu doldurup gönderir.",
                    autoLogin,
                ) { autoLogin = it }
                if (!useTunnel) {
                    SwitchRow(
                        "Kendinden imzalı sertifikaya izin ver",
                        "Portainer gibi varsayılan sertifikayla gelen panellerde gerekir.",
                        allowInsecureTls,
                    ) { allowInsecureTls = it }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = validUrl,
                onClick = {
                    onSave(
                        (initial ?: Shortcut(name = "", url = "")).copy(
                            name = name.ifBlank { type.label },
                            type = type,
                            url = url.trim(),
                            useTunnel = useTunnel,
                            username = username.trim(),
                            password = password,
                            autoLogin = autoLogin,
                            allowInsecureTls = allowInsecureTls,
                        ),
                    )
                },
            ) { Text("Kaydet") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
