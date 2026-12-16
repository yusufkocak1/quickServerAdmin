package com.quickserveradmin.ui.servers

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
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.quickserveradmin.data.AuthType
import com.quickserveradmin.data.Server
import com.quickserveradmin.data.ServerRepository
import kotlinx.coroutines.launch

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
    var attempted by remember { mutableStateOf(false) }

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

            Text("Kimlik doğrulama", style = MaterialTheme.typography.titleSmall)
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
                OutlinedButton(onClick = { keyPicker.launch(arrayOf("*/*")) }) { Text("Dosyadan anahtar seç") }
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

            fingerprint?.let {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Kayıtlı sunucu anahtarı", style = MaterialTheme.typography.titleSmall)
                        Text(it, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                        TextButton(onClick = { fingerprint = null }) { Text("Anahtarı sıfırla") }
                    }
                }
            }

            if (attempted && !valid) {
                Text("Lütfen zorunlu alanları doldurun.", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
