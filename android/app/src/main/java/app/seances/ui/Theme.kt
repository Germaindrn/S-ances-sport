package app.seances.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.seances.data.fmtDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private fun scheme(p: Palette) = if (p.dark) darkColorScheme(
    primary = Ui.Accent, onPrimary = Ui.OnAccent, secondary = p.ink2, onSecondary = p.surface,
    background = p.bg, onBackground = p.ink, surface = p.surface, onSurface = p.ink,
    surfaceVariant = p.bg, onSurfaceVariant = p.ink2,
    surfaceContainerLowest = p.surface, surfaceContainerLow = p.surface, surfaceContainer = p.surface,
    surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surface,
    outline = p.line, outlineVariant = p.line, error = p.error, onError = p.bg,
) else lightColorScheme(
    primary = Ui.Accent, onPrimary = Ui.OnAccent, secondary = p.ink2, onSecondary = p.surface,
    background = p.bg, onBackground = p.ink, surface = p.surface, onSurface = p.ink,
    surfaceVariant = p.bg, onSurfaceVariant = p.ink2,
    surfaceContainerLowest = p.surface, surfaceContainerLow = p.surface, surfaceContainer = p.surface,
    surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surface,
    outline = p.line, outlineVariant = p.line, error = p.error, onError = p.surface,
)

private val AppTypography = Typography(
    displayLarge = Typo.metric, displayMedium = Typo.metric, displaySmall = Typo.headline,
    headlineLarge = Typo.headline, headlineMedium = Typo.headline, headlineSmall = Typo.title,
    titleLarge = Typo.title, titleMedium = Typo.bodyStrong, titleSmall = Typo.bodyStrong,
    bodyLarge = Typo.body, bodyMedium = Typo.body, bodySmall = Typo.body,
    labelLarge = Typo.bodyStrong, labelMedium = Typo.label, labelSmall = Typo.label,
)

/** Palette : sombre sur un fond choisi, sinon celle du thème de l'appareil. */
@Composable
fun SeancesTheme(dark: Boolean, onImage: Boolean, content: @Composable () -> Unit) {
    val palette = if (onImage) OnImagePalette else if (dark) DarkPalette else LightPalette
    if (Ui.palette !== palette) Ui.palette = palette
    if (Ui.onImage != onImage) Ui.onImage = onImage
    MaterialTheme(colorScheme = scheme(palette), typography = AppTypography) {
        CompositionLocalProvider(LocalContentColor provides palette.ink, content = content)
    }
}

// ---------------------------------------------------------------- petits composants partagés

/** Ouvre une recherche YouTube de démonstration de l'exercice. */
@Composable
fun DemoLink(name: String, small: Boolean = false) {
    val ctx = LocalContext.current
    val open = {
        val q = Uri.encode("$name exercice musculation")
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$q"))) }
        Unit
    }
    if (small) IconAction(Lucide.Play, "Voir une démo de $name", open, tint = Ui.Ink3, iconSize = 16.dp, modifier = Modifier.size(32.dp))
    else TextAction("Démo", open, icon = Lucide.Play)
}

/** Champ date : ouvre le calendrier. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateButton(date: String?, onPick: (String?) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    SecondaryButton(fmtDate(date), { open = true }, modifier, icon = Lucide.Calendar)
    if (open) {
        val init = date?.let { runCatching { LocalDate.parse(it).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull() }
        val st = rememberDatePickerState(initialSelectedDateMillis = init)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextAction("OK", {
                    open = false
                    onPick(st.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() })
                })
            },
            dismissButton = { TextAction("Annuler", { open = false }) },
            colors = DatePickerDefaults.colors(containerColor = Ui.Surface),
        ) { DatePicker(st, showModeToggle = false) }
    }
}
