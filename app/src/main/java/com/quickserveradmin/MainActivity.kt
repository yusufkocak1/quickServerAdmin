package com.quickserveradmin

import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.quickserveradmin.ui.QsaApp
import com.quickserveradmin.ui.lock.LockUiState
import com.quickserveradmin.ui.theme.QsaTheme

class MainActivity : FragmentActivity() {

    private val app get() = application as QsaApplication
    private var lockUiState by mutableStateOf(LockUiState())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val style by app.preferences.style.collectAsState()
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            androidx.compose.runtime.LaunchedEffect(style, systemDark) {
                val barStyle = if (style.alwaysDark || systemDark) {
                    androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    androidx.activity.SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }
            androidx.compose.runtime.SideEffect {
                val (foreground, background) = com.quickserveradmin.ui.server.terminalColorsFor(style)
                com.quickserveradmin.terminal.Palette.foreground = foreground
                com.quickserveradmin.terminal.Palette.background = background
            }
            QsaTheme(style = style) {
                QsaApp(
                    appLock = app.appLock,
                    repository = app.serverRepository,
                    lockUiState = lockUiState,
                    onUnlockRequest = ::authenticate,
                    onContinueWithoutLock = { app.appLock.unlock() },
                )
            }
        }
    }

    private fun authenticate() {
        val authenticators = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BIOMETRIC_STRONG or DEVICE_CREDENTIAL
        } else {
            BIOMETRIC_WEAK or DEVICE_CREDENTIAL
        }
        val status = BiometricManager.from(this).canAuthenticate(authenticators)
        if (status != BiometricManager.BIOMETRIC_SUCCESS) {
            lockUiState = LockUiState(
                error = "Bu cihazda parmak izi veya ekran kilidi tanımlı değil. Güvenlik için cihaz ayarlarından bir ekran kilidi tanımlamanız önerilir.",
                canContinueWithoutLock = true,
            )
            return
        }
        lockUiState = LockUiState()

        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                lockUiState = LockUiState()
                app.appLock.unlock()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED && errorCode != BiometricPrompt.ERROR_CANCELED) {
                    lockUiState = LockUiState(error = errString.toString())
                }
            }
        })

        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("QuickServerAdmin")
            .setSubtitle("Devam etmek için kimliğinizi doğrulayın")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }
}
