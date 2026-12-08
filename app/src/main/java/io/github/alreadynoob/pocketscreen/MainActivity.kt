package io.github.alreadynoob.pocketscreen

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.alreadynoob.pocketscreen.ui.App
import io.github.alreadynoob.pocketscreen.ui.PocketTheme
import io.github.alreadynoob.pocketscreen.ui.ThemeMode
import io.github.alreadynoob.pocketscreen.ui.isDark

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        Apps.load(applicationContext)
        setContent {
            var mode by remember { mutableStateOf(Prefs.themeMode(this)) }
            PocketTheme(mode) {
                // Transparent bars with icons that suit the current colors.
                val dark = mode.isDark()
                enableEdgeToEdge(
                    statusBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    navigationBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                )
                App(mode = mode, onMode = { m: ThemeMode -> mode = m; Prefs.setThemeMode(this, m) })
            }
        }
    }
}
