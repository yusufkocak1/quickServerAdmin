package com.quickserveradmin.data

import android.content.Context
import com.quickserveradmin.ui.theme.AppStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppPreferences(context: Context) {

    private val prefs = context.getSharedPreferences("app_preferences", Context.MODE_PRIVATE)

    private val _style = MutableStateFlow(
        runCatching { AppStyle.valueOf(prefs.getString(KEY_STYLE, null) ?: AppStyle.VIVID.name) }.getOrDefault(AppStyle.VIVID),
    )
    val style: StateFlow<AppStyle> = _style.asStateFlow()

    fun setStyle(style: AppStyle) {
        prefs.edit().putString(KEY_STYLE, style.name).apply()
        _style.value = style
    }

    private companion object {
        const val KEY_STYLE = "style"
    }
}
