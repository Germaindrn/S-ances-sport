package app.seances

import android.graphics.Color as AColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.toArgb
import app.seances.ui.LightPalette
import app.seances.ui.SeancesApp
import app.seances.ui.SeancesTheme

class MainActivity : ComponentActivity() {
    private lateinit var model: AppModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        model = AppModel.get(this)
        if (!model.store.cloud.connected) model.store.cloud.connect()
        setContent {
            val dark = isSystemInDarkTheme()
            val onImage = model.prefs.customBg
            SeancesTheme(dark, onImage) {
                // Icônes de la barre d'état : claires sur fond sombre ou image, foncées sur le fond clair.
                val darkBars = dark || onImage
                LaunchedEffect(darkBars) {
                    val style = if (darkBars) SystemBarStyle.dark(AColor.TRANSPARENT) else SystemBarStyle.light(AColor.TRANSPARENT, LightPalette.ink.toArgb())
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                }
                SeancesApp(model)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        model.store.flushAll()
    }
}
