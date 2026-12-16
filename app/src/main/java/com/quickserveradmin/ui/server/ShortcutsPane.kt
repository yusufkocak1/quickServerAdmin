package com.quickserveradmin.ui.server

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Surface
import com.quickserveradmin.ui.components.IconBadge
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

val ShortcutType.accent: androidx.compose.ui.graphics.Color
    get() = when (this) {
        ShortcutType.PORTAINER -> androidx.compose.ui.graphics.Color(0xFF0EA5E9)
        ShortcutType.JENKINS -> androidx.compose.ui.graphics.Color(0xFFDC2626)
        ShortcutType.GRAFANA -> androidx.compose.ui.graphics.Color(0xFFF97316)
        ShortcutType.UPTIME_KUMA -> androidx.compose.ui.graphics.Color(0xFF10B981)
        ShortcutType.PROXY_MANAGER -> androidx.compose.ui.graphics.Color(0xFF7C3AED)
        ShortcutType.OTHER -> androidx.compose.ui.graphics.Color(0xFF64748B)
    }

val ShortcutType.icon: ImageVector
    get() = when (this) {
        ShortcutType.PORTAINER -> Icons.Default.ViewInAr
        ShortcutType.JENKINS -> Icons.Default.Build
        ShortcutType.GRAFANA -> Icons.Default.Insights
        ShortcutType.UPTIME_KUMA -> Icons.Default.MonitorHeart
        ShortcutType.PROXY_MANAGER -> Icons.Default.Router
        ShortcutType.OTHER -> Icons.Default.Language
    }

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShortcutCard(
    shortcut: Shortcut,
    enabled: Boolean,
    onOpen: () -> Unit,
    onOpenWeb: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    val style = com.quickserveradmin.ui.theme.LocalAppStyle.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(enabled = enabled, onClick = onOpen, onLongClick = { menuOpen = true }),
        color = if (style == com.quickserveradmin.ui.theme.AppStyle.MATERIAL_YOU) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = MaterialTheme.shapes.large,
        shadowElevation = if (style == com.quickserveradmin.ui.theme.AppStyle.VIVID) 1.dp else 0.dp,
        border = when (style) {
            com.quickserveradmin.ui.theme.AppStyle.MATRIX -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
            com.quickserveradmin.ui.theme.AppStyle.CORPORATE, com.quickserveradmin.ui.theme.AppStyle.MIDNIGHT -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            else -> null
        },
    ) {
        Column(Modifier.padding(start = 14.dp, top = 14.dp, bottom = 14.dp, end = 4.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                IconBadge(
                    shortcut.type.icon,
                    tint = if (com.quickserveradmin.ui.theme.LocalAppStyle.current.coloredAccents) shortcut.type.accent else MaterialTheme.colorScheme.primary,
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
            Spacer(Modifier.height(10.dp))
            Text(shortcut.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                runCatching { java.net.URI(shortcut.url.trim()).let { it.host + if (it.port > 0) ":${it.port}" else "" } }.getOrDefault(shortcut.url),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (shortcut.useTunnel) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(" Tünel", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else if (shortcut.type.hasNativeScreen) {
                    Text("API", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("Web", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShortcutEditDialog(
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
                        ShortcutType.GRAFANA -> "Grafana hesabı"
                        ShortcutType.UPTIME_KUMA -> "Uptime Kuma erişimi"
                        ShortcutType.PROXY_MANAGER -> "Nginx Proxy Manager hesabı"
                        else -> "Hızlı giriş (isteğe bağlı)"
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
                val panelHelp = when (type) {
                    ShortcutType.GRAFANA -> "Grafana uygulama içinde API ile açılır. Kullanıcı adını boş bırakıp servis hesabı token'ı (glsa_…) gir ya da kullanıcı adı + parola kullan. Token: Grafana → Administration → Service accounts."
                    ShortcutType.UPTIME_KUMA -> "Uptime Kuma durumları /metrics üzerinden okunur. Kullanıcı adını boş bırakıp API anahtarını (uk…) gir: Uptime Kuma → Settings → API Keys."
                    ShortcutType.PROXY_MANAGER -> "Nginx Proxy Manager uygulama içinde API ile açılır. Kullanıcı adı alanına giriş e-postanı, parola alanına parolanı yaz."
                    else -> null
                }
                panelHelp?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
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
                    label = { Text(if (type == ShortcutType.PROXY_MANAGER) "E-posta" else "Kullanıcı adı") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = {
                        Text(
                            when (type) {
                                ShortcutType.JENKINS -> "API token veya parola"
                                ShortcutType.PORTAINER -> "Parola veya API anahtarı"
                                ShortcutType.GRAFANA -> "Token veya parola"
                                ShortcutType.UPTIME_KUMA -> "API anahtarı"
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
