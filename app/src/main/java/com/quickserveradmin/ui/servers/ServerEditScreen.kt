package com.quickserveradmin.ui.servers

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.quickserveradmin.data.AuthType
import com.quickserveradmin.data.Server
import com.quickserveradmin.data.ServerRepository
import com.quickserveradmin.data.MonitoringSettings
import com.quickserveradmin.ui.components.AppCard
import com.quickserveradmin.ui.components.SectionHeader
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.ui.Alignment
import com.quickserveradmin.ssh.SshKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerEditScreen(repository: ServerRepository, serverId: String?, onDone: () -> Unit) {
    val existing = remember(serverId) { serverId?.let { repository.find(it) } }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var host by rememberSaveable { mutableStateOf(existing?.host.orEmpty()) }
    var port by rememberSaveable { mutableStateOf((existing?.port ?: 22).toString()) }
    var username by rememberSaveable { mutableStateOf(existing?.username ?: "root") }
    var authType by rememberSaveable { mutableStateOf(existing?.authType ?: AuthType.PASSWORD) }
    var password by rememberSaveable { mutableStateOf(existing?.password.orEmpty()) }
    var privateKey by rememberSaveable { mutableStateOf(existing?.privateKey.orEmpty()) }
    var passphrase by rememberSaveable { mutableStateOf(existing?.passphrase.orEmpty()) }
    var fingerprint by rememberSaveable { mutableStateOf(existing?.hostKeyFingerprint) }
    var showSecret by remember { mutableStateOf(false) }
    val monitoring = existing?.monitoring ?: MonitoringSettings()
    var monitoringEnabled by rememberSaveable { mutableStateOf(monitoring.enabled) }
    var checkResources by rememberSaveable { mutableStateOf(monitoring.checkResources) }
    var checkContainers by rememberSaveable { mutableStateOf(monitoring.checkContainers) }
    var checkJenkins by rememberSaveable { mutableStateOf(monitoring.checkJenkins) }
    var diskThreshold by rememberSaveable { mutableStateOf(monitoring.diskThresholdPercent) }
    var generating by remember { mutableStateOf(false) }
    var confirmOverwrite by remember { mutableStateOf(false) }
    var generationError by remember { mutableStateOf<String?>(null) }

    val publicKey by produceState<String?>(null, privateKey, passphrase) {
        value = withContext(Dispatchers.Default) { SshKeys.publicKeyOf(privateKey, passphrase) }
    }

    fun generateKey() {
        generating = true
        generationError = null
        scope.launch {
            runCatching { withContext(Dispatchers.Default) { SshKeys.generateEd25519() } }
                .onSuccess {
                    privateKey = it
                    passphrase = ""
                }
                .onFailure { generationError = "Anahtar oluşturulamadı: ${it.message}" }
            generating = false
        }
    }
    var attempted by remember { mutableStateOf(false) }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val keyPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        context.contentResolver.openInputStream(uri)?.use { privateKey = it.readBytes().toString(Charsets.UTF_8) }
    }

    val portNumber = port.toIntOrNull()?.takeIf { it in 1..65535 }
    val valid = host.isNotBlank() && username.isNotBlank() && portNumber != null &&
        (authType == AuthType.PASSWORD || privateKey.isNotBlank())

    fun save() {
        attempted = true
        if (!valid) return
        val server = (existing ?: Server(name = "", host = "", username = "")).copy(
            name = name.ifBlank { host.trim() },
            host = host.trim(),
            port = portNumber!!,
            username = username.trim(),
            authType = authType,
            password = if (authType == AuthType.PASSWORD) password else "",
            privateKey = if (authType == AuthType.PRIVATE_KEY) privateKey else "",
            passphrase = if (authType == AuthType.PRIVATE_KEY) passphrase else "",
            hostKeyFingerprint = if (existing != null && existing.host != host.trim()) null else fingerprint,
            monitoring = MonitoringSettings(
                enabled = monitoringEnabled,
                diskThresholdPercent = diskThreshold,
                checkResources = checkResources,
                checkContainers = checkContainers,
                checkJenkins = checkJenkins,
            ),
        )
        scope.launch {
            repository.save(server)
            onDone()
        }
    }

    val secretTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation()
    val visibilityToggle: @Composable () -> Unit = {
        IconButton(onClick = { showSecret = !showSecret }) {
            Icon(if (showSecret) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = "Göster/Gizle")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "Yeni Sunucu" else "Sunucuyu Düzenle") },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") }
                },
                actions = {
                    IconButton(onClick = ::save) { Icon(Icons.Default.Check, contentDescription = "Kaydet") }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionHeader("Bağlantı")
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text("Görünen ad") }, placeholder = { Text("Örn. Prod VDS") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = host, onValueChange = { host = it },
                    label = { Text("Sunucu adresi (IP / alan adı)") },
                    isError = attempted && host.isBlank(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = port, onValueChange = { port = it.filter(Char::isDigit).take(5) },
                    label = { Text("Port") },
                    isError = attempted && portNumber == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.4f),
                )
            }
            OutlinedTextField(
                value = username, onValueChange = { username = it },
                label = { Text("Kullanıcı adı") },
                isError = attempted && username.isBlank(),
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )

            SectionHeader("Kimlik doğrulama")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                AuthType.entries.forEachIndexed { index, type ->
                    SegmentedButton(
                        selected = authType == type,
                        onClick = { authType = type },
                        shape = SegmentedButtonDefaults.itemShape(index, AuthType.entries.size),
                    ) { Text(if (type == AuthType.PASSWORD) "Parola" else "Özel anahtar") }
                }
            }

            if (authType == AuthType.PASSWORD) {
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text("Parola") },
                    singleLine = true,
                    visualTransformation = secretTransformation,
                    trailingIcon = visibilityToggle,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                OutlinedTextField(
                    value = privateKey, onValueChange = { privateKey = it },
                    label = { Text("Özel anahtar (OpenSSH / PEM)") },
                    placeholder = { Text("-----BEGIN OPENSSH PRIVATE KEY-----") },
                    isError = attempted && privateKey.isBlank(),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 240.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { if (privateKey.isBlank()) generateKey() else confirmOverwrite = true },
                        enabled = !generating,
                    ) {
                        if (generating) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Key, contentDescription = null, Modifier.size(ButtonDefaults.IconSize))
                        }
                        Text("  Anahtar oluştur")
                    }
                    OutlinedButton(onClick = { keyPicker.launch(arrayOf("*/*")) }) { Text("Dosyadan seç") }
                }
                generationError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                OutlinedTextField(
                    value = passphrase, onValueChange = { passphrase = it },
                    label = { Text("Anahtar parolası (varsa)") },
                    singleLine = true,
                    visualTransformation = secretTransformation,
                    trailingIcon = visibilityToggle,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (authType == AuthType.PRIVATE_KEY) {
                publicKey?.let { PublicKeyCard(it) }
            }

            SectionHeader("İzleme ve bildirimler")
            AppCard {
                ToggleRow("Bu sunucuyu izle", "Arka planda düzenli kontrol edilir, sorun olursa bildirim gelir.", monitoringEnabled) {
                    monitoringEnabled = it
                    if (it && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                        notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                if (monitoringEnabled) {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    ToggleRow("Disk ve bellek", "Disk eşiği aşılınca uyar (SSH ile bağlanır).", checkResources) { checkResources = it }
                    if (checkResources) {
                        Text("Disk uyarı eşiği: %$diskThreshold", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = diskThreshold.toFloat(),
                            onValueChange = { diskThreshold = it.toInt() },
                            valueRange = 50f..99f,
                        )
                    }
                    ToggleRow("Konteynerler", "Portainer kısayolu varsa, duran veya sürekli yeniden başlayan konteynerleri bildir.", checkContainers) {
                        checkContainers = it
                    }
                    ToggleRow("Jenkins", "Jenkins kısayolu varsa, başarısız olan build'leri bildir.", checkJenkins) { checkJenkins = it }
                }
            }

            fingerprint?.let {
                SectionHeader("Güvenlik")
                AppCard {
                    Text("Kayıtlı sunucu anahtarı", style = MaterialTheme.typography.titleSmall)
                    Text(it, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                    TextButton(onClick = { fingerprint = null }) { Text("Anahtarı sıfırla") }
                }
            }

            if (attempted && !valid) {
                Text("Lütfen zorunlu alanları doldurun.", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (confirmOverwrite) {
        AlertDialog(
            onDismissRequest = { confirmOverwrite = false },
            title = { Text("Yeni anahtar oluştur") },
            text = { Text("Mevcut özel anahtarın yerine yenisi yazılacak. Sunucuya eski anahtarla giriş yapılıyorsa yeni anahtarı da sunucuya eklemen gerekir.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmOverwrite = false
                    generateKey()
                }) { Text("Oluştur") }
            },
            dismissButton = { TextButton(onClick = { confirmOverwrite = false }) { Text("Vazgeç") } },
        )
    }
}

@Composable
private fun PublicKeyCard(publicKey: String) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val command = SshKeys.installCommand(publicKey)
    val monospace = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)

    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Sunucuya eklenecek komut", style = MaterialTheme.typography.titleSmall)
            Text(
                "Bu komutu sunucuda, giriş yapacağın kullanıcıyla (ör. root) bir kez çalıştır. " +
                    "Panel konsolu yapıştırmayı desteklemiyorsa Paylaş ile bilgisayarına gönderebilirsin.",
                style = MaterialTheme.typography.bodySmall,
            )
            SelectionContainer { Text(command, style = monospace) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { clipboard.setText(AnnotatedString(command)) }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, Modifier.size(ButtonDefaults.IconSize))
                    Text("  Kopyala")
                }
                OutlinedButton(onClick = {
                    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, command)
                    context.startActivity(Intent.createChooser(intent, "Komutu paylaş"))
                }) {
                    Icon(Icons.Default.Share, contentDescription = null, Modifier.size(ButtonDefaults.IconSize))
                    Text("  Paylaş")
                }
            }
            Text("Açık anahtar", style = MaterialTheme.typography.labelMedium)
            SelectionContainer { Text(publicKey, style = monospace) }
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
