package com.quickserveradmin.ui.server

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.quickserveradmin.data.Shortcut
import org.json.JSONObject
import java.net.URI

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShortcutBrowser(viewModel: ServerViewModel, shortcut: Shortcut, onClose: () -> Unit) {
    val context = LocalContext.current
    var resolved by remember { mutableStateOf<Result<String>?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var title by remember { mutableStateOf(shortcut.name) }
    var pendingSslError by remember { mutableStateOf<SslErrorHandler?>(null) }
    var allowInsecure by remember { mutableStateOf(shortcut.useTunnel || shortcut.allowInsecureTls) }
    var autoLoginDone by remember { mutableStateOf(false) }
    var fileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val loginScript = remember { context.assets.open("autologin.js").bufferedReader().use { it.readText() } }

    LaunchedEffect(shortcut.id) { resolved = viewModel.resolveShortcutUrl(shortcut) }

    val fileChooser = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        fileCallback?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
        fileCallback = null
    }

    fun sameOrigin(pageUrl: String?, baseUrl: String): Boolean = runCatching {
        val page = URI(pageUrl ?: return false)
        val base = URI(baseUrl)
        page.host.equals(base.host, ignoreCase = true) && page.port == base.port
    }.getOrDefault(false)

    fun fillLogin(view: WebView, submit: Boolean) {
        if (!shortcut.hasCredentials) return
        val call = "qsaAutoLogin(${JSONObject.quote(shortcut.username)}, ${JSONObject.quote(shortcut.password)}, $submit);"
        view.evaluateJavascript("$loginScript\n$call", null)
    }

    val baseUrl = resolved?.getOrNull()
    val webView = remember(baseUrl) {
        baseUrl ?: return@remember null
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                    progress = 0
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    if (shortcut.autoLogin && !autoLoginDone && sameOrigin(url, baseUrl)) {
                        autoLoginDone = true
                        fillLogin(view, submit = true)
                    }
                }

                @SuppressLint("WebViewClientOnReceivedSslError")
                override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                    if (allowInsecure) handler.proceed() else pendingSslError = handler
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    progress = newProgress
                }

                override fun onReceivedTitle(view: WebView, newTitle: String?) {
                    if (!newTitle.isNullOrBlank() && !newTitle.startsWith("http")) title = newTitle
                }

                override fun onShowFileChooser(
                    view: WebView,
                    callback: ValueCallback<Array<Uri>>,
                    params: FileChooserParams,
                ): Boolean {
                    fileCallback?.onReceiveValue(null)
                    fileCallback = callback
                    return runCatching { fileChooser.launch(params.createIntent()) }.isSuccess.also {
                        if (!it) fileCallback = null
                    }
                }
            }
            loadUrl(baseUrl)
        }
    }

    DisposableEffect(webView) {
        onDispose {
            CookieManager.getInstance().flush()
            webView?.destroy()
        }
    }

    BackHandler {
        if (webView?.canGoBack() == true) webView.goBack() else onClose()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        Text(
                            shortcut.url + if (shortcut.useTunnel) " · SSH tüneli" else "",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Kapat") }
                },
                actions = {
                    if (webView != null) {
                        IconButton(onClick = { if (webView.canGoBack()) webView.goBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri")
                        }
                        if (shortcut.hasCredentials) {
                            IconButton(onClick = { fillLogin(webView, submit = true) }) {
                                Icon(Icons.Default.Key, contentDescription = "Giriş bilgilerini doldur")
                            }
                        }
                        IconButton(onClick = { webView.reload() }) { Icon(Icons.Default.Refresh, contentDescription = "Yenile") }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val result = resolved
            when {
                result == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                result.isFailure -> Column(
                    Modifier.align(Alignment.Center).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(result.exceptionOrNull()?.message.orEmpty(), textAlign = TextAlign.Center)
                    Button(onClick = onClose, modifier = Modifier.padding(top = 16.dp)) { Text("Kapat") }
                }
                webView != null -> {
                    AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
                    if (progress in 1..99) LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                    )
                }
            }
        }
    }

    pendingSslError?.let { handler ->
        AlertDialog(
            onDismissRequest = {
                handler.cancel()
                pendingSslError = null
            },
            title = { Text("Sertifika doğrulanamadı") },
            text = {
                Text(
                    "Bu panelin HTTPS sertifikası güvenilir değil (çoğunlukla kendinden imzalı sertifika). " +
                        "Adresin doğru olduğundan eminsen devam edebilirsin.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    allowInsecure = true
                    viewModel.saveShortcut(shortcut.copy(allowInsecureTls = true))
                    handler.proceed()
                    pendingSslError = null
                }) { Text("Devam et ve hatırla") }
            },
            dismissButton = {
                TextButton(onClick = {
                    handler.cancel()
                    pendingSslError = null
                }) { Text("Vazgeç") }
            },
        )
    }
}
