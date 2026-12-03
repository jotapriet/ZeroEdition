package com.example.zeroedition.ui.theme

import android.os.Build
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.zeroedition.domain.model.*

private val light = lightColorScheme(primary = Color(0xFF175A4B), secondary = Color(0xFF715B3A),
    background = Color(0xFFF9F8F3), surface = Color(0xFFF9F8F3))
private val dark = darkColorScheme(primary = Color(0xFF91D5BD), secondary = Color(0xFFE0C397),
    background = Color(0xFF111613), surface = Color(0xFF111613))

@Composable fun EditionTheme(settings: UserSettings, content: @Composable () -> Unit) {
    val isDark = when (settings.theme) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.DARK -> true; ThemeMode.LIGHT -> false }
    val context = LocalContext.current
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        val activity = generateSequence<Context>(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>().firstOrNull()
        activity?.let {
            WindowCompat.getInsetsController(it.window, view).apply {
                isAppearanceLightStatusBars = !isDark
                isAppearanceLightNavigationBars = !isDark
            }
        }
    }
    val colors = if (settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (isDark) dark else light
    MaterialTheme(colorScheme = colors, content = content)
}
