package app.seances.ui

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.seances.R
import app.seances.data.FR
import app.seances.data.fmtNum
import app.seances.data.num

/*
 * Tokens de spor/golf/DESIGN.md + écarts de spor/seances/DESIGN.md (encres plus foncées en clair,
 * verre liquide sur les barres et sur les blocs quand un fond est choisi).
 * Aucun écran ne doit utiliser de couleur, taille, espacement ou rayon qui ne vienne pas d'ici.
 */

class Palette(
    val bg: Color, val surface: Color, val ink: Color, val ink2: Color, val ink3: Color, val line: Color,
    val ok: Color, val warn: Color, val error: Color, val dark: Boolean,
)

/** Clair : encres plus foncées que la base SwingLog (lisibilité, demandé le 17/12/2026). */
val LightPalette = Palette(
    bg = Color(0xFFF6F5F2), surface = Color(0xFFFCFBF9),
    ink = Color(0xFF1B1C19), ink2 = Color(0xFF3A3C37), ink3 = Color(0xFF575950), line = Color(0xFFDDDAD3),
    ok = Color(0xFF2F7D4F), warn = Color(0xFFB7791F), error = Color(0xFFB3261E), dark = false,
)

val DarkPalette = Palette(
    bg = Color(0xFF141512), surface = Color(0xFF1D1E1A),
    ink = Color(0xFFF6F5F2), ink2 = Color(0xFFC9C7C0), ink3 = Color(0xFF9C9E95), line = Color(0xFF34352F),
    ok = Color(0xFF5DB07E), warn = Color(0xFFD49A3C), error = Color(0xFFE8675D), dark = true,
)

/** Sur un fond choisi : palette sombre, séparateurs translucides. */
val OnImagePalette = Palette(
    bg = Color(0xFF141512), surface = Color(0xFF1D1E1A),
    ink = Color(0xFFF6F5F2), ink2 = Color(0xFFC9C7C0), ink3 = Color(0xFF9C9E95), line = Color(0x2EF6F5F2),
    ok = Color(0xFF5DB07E), warn = Color(0xFFD49A3C), error = Color(0xFFE8675D), dark = true,
)

/** Couleurs : getters à relire à chaque usage (la palette change avec le thème et le fond). */
object Ui {
    var palette by mutableStateOf(LightPalette)
    /** Un fond est choisi : blocs en verre. */
    var onImage by mutableStateOf(false)

    val Bg get() = palette.bg
    val Surface get() = palette.surface
    val Ink get() = palette.ink
    val Ink2 get() = palette.ink2
    val Ink3 get() = palette.ink3
    val Line get() = palette.line
    val Ok get() = palette.ok
    val Warn get() = palette.warn
    val Error get() = palette.error
    val isDark get() = palette.dark

    val Accent = Color(0xFFC8431D)
    val AccentPressed = Color(0xFFA93713)
    val OnAccent = Color(0xFFFCFBF9)
    val Scrim = Color(0x99141512)
    val SheetScrim = Color(0x52141512)
    /** Fond discret d'un champ ou d'une note : bg, ou voile sombre sur image. */
    val Well get() = if (onImage) Color(0x59141512) else palette.bg
    /** Voile d'appui. */
    val Press get() = palette.ink.copy(alpha = .08f)
}

object Space {
    val s4 = 4.dp
    val s8 = 8.dp
    val s16 = 16.dp
    val s24 = 24.dp
    val s32 = 32.dp
    val s48 = 48.dp
    val s64 = 64.dp
}

object Radius {
    val field = RoundedCornerShape(8.dp)
    val card = RoundedCornerShape(12.dp)
    val sheet = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
    val pill = CircleShape
}

object Touch {
    val min = 48.dp
    val key = 56.dp
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun variable(res: Int, weight: Int) =
    Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

val Bricolage = FontFamily(variable(R.font.bricolage_grotesque, 500), variable(R.font.bricolage_grotesque, 600))
val Instrument = FontFamily(
    variable(R.font.instrument_sans, 450), variable(R.font.instrument_sans, 500),
    variable(R.font.instrument_sans, 600), variable(R.font.instrument_sans, 700),
)

object Typo {
    private const val TNUM = "tnum"
    val metric = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight(600), fontSize = 48.sp, lineHeight = 52.sp, fontFeatureSettings = TNUM)
    val unit = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight(500), fontSize = 24.sp, lineHeight = 28.sp)
    val headline = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight(600), fontSize = 28.sp, lineHeight = 34.sp)
    val title = TextStyle(fontFamily = Instrument, fontWeight = FontWeight(600), fontSize = 20.sp, lineHeight = 26.sp)
    /** Texte courant en 450 : plus lisible que 400 en mode clair. */
    val body = TextStyle(fontFamily = Instrument, fontWeight = FontWeight(450), fontSize = 16.sp, lineHeight = 24.sp)
    val bodyStrong = body.copy(fontWeight = FontWeight(600))
    val label = TextStyle(fontFamily = Instrument, fontWeight = FontWeight(600), fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.04.em)
    /** Chiffres saisis dans les séries. */
    val digits = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight(600), fontSize = 20.sp, lineHeight = 26.sp, fontFeatureSettings = TNUM, textAlign = TextAlign.Center)
    fun tabular(s: TextStyle) = s.copy(fontFeatureSettings = TNUM)
}

object Motion {
    const val FAST = 120
    const val SCREEN = 240
    const val PAGE = 280
    val ease = FastOutSlowInEasing
}

@Composable
fun animationsOn(): Boolean {
    val ctx = LocalContext.current
    return remember(ctx) { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f }
}

@Composable
fun <T> fast(): TweenSpec<T> = tween(if (animationsOn()) Motion.FAST else 0, easing = Motion.ease)

@Composable
fun <T> slow(): TweenSpec<T> = tween(if (animationsOn()) Motion.SCREEN else 0, easing = Motion.ease)

// ---------------------------------------------------------------- texte

@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color = Ui.Ink2) =
    Text(text.uppercase(FR), modifier, color = color, style = Typo.label)

@Composable
fun Muted(text: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) =
    Text(text, modifier, color = Ui.Ink2, style = Typo.body, maxLines = maxLines, overflow = TextOverflow.Ellipsis)

@Composable
fun HLine(modifier: Modifier = Modifier, color: Color = Ui.Line) =
    Box(modifier.fillMaxWidth().height(1.dp).background(color))

/** Titre de section : label 12 majuscules, 32 au-dessus. */
@Composable
fun Section(text: String) = Label(text, Modifier.padding(top = Space.s32, bottom = Space.s8))

/** Pastille de statut + mot (StatusNote). */
@Composable
fun StatusDot(color: Color, text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Label(text, Modifier.padding(start = Space.s8))
    }
}

// ---------------------------------------------------------------- boutons

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    Box(
        modifier
            .heightIn(min = Touch.key)
            .then(if (focused) Modifier.border(2.dp, Ui.Accent, Radius.pill).padding(4.dp) else Modifier)
            .alpha(if (enabled) 1f else .4f)
            .clip(Radius.pill)
            .background(if (pressed) Ui.AccentPressed else Ui.Accent)
            .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.s24),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Ui.OnAccent, style = Typo.bodyStrong, maxLines = 1) }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Row(
        modifier
            .heightIn(min = Touch.min)
            .alpha(if (enabled) 1f else .4f)
            .clip(Radius.pill)
            .background(if (pressed) Ui.Press else Color.Transparent)
            .border(1.dp, Ui.Ink, Radius.pill)
            .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.s24),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s8, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = Ui.Ink)
        Text(text, color = Ui.Ink, style = Typo.bodyStrong, maxLines = 1)
    }
}

@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Ui.Ink, enabled: Boolean = true, icon: ImageVector? = null) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Row(
        modifier
            .heightIn(min = Touch.min)
            .alpha(if (enabled) 1f else .4f)
            .clip(Radius.field)
            .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.s8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s8),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = color)
        Text(text, color = color, style = Typo.bodyStrong.copy(textDecoration = if (pressed) TextDecoration.Underline else null), maxLines = 1)
    }
}

@Composable
fun IconAction(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current, enabled: Boolean = true, iconSize: Dp = 24.dp) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        modifier
            .size(Touch.min)
            .clip(CircleShape)
            .background(if (pressed) tint.copy(alpha = .12f) else Color.Transparent)
            .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .alpha(if (enabled) 1f else .4f),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(iconSize)) }
}

/** Segmenté : fond bg, sélection en surface avec contour 1 px ink. */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .heightIn(min = Touch.min)
            .clip(Radius.pill)
            .background(Ui.Well)
            .border(1.dp, Ui.Line, Radius.pill)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { i, text ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .clip(Radius.pill)
                    .background(if (on) (if (Ui.onImage) Ui.Ink.copy(alpha = .14f) else Ui.Surface) else Color.Transparent)
                    .then(if (on) Modifier.border(1.dp, Ui.Ink, Radius.pill) else Modifier)
                    .clickable(role = Role.Tab) { onSelect(i) }
                    .padding(horizontal = Space.s8),
                contentAlignment = Alignment.Center,
            ) { Text(text, color = if (on) Ui.Ink else Ui.Ink2, style = Typo.bodyStrong, maxLines = 1) }
        }
    }
}

/** Interrupteur en gélule (G / D). */
@Composable
fun Chip(text: String, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .heightIn(min = Touch.min)
            .clip(Radius.pill)
            .background(if (on) (if (Ui.onImage) Ui.Ink.copy(alpha = .14f) else Ui.Surface) else Color.Transparent)
            .border(1.dp, if (on) Ui.Ink else Ui.Line, Radius.pill)
            .clickable(role = Role.Switch, onClick = onClick)
            .padding(horizontal = Space.s16),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (on) Ui.Ink else Ui.Ink2, style = Typo.bodyStrong) }
}

// ---------------------------------------------------------------- blocs

/**
 * Bloc d'interaction : surface + contour 1 px, rayon 12, sans ombre.
 * Sur un fond choisi, il devient du verre liquide (lit [LocalBgBackdrop]).
 */
@Composable
fun Card(modifier: Modifier = Modifier, borderColor: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    if (!Ui.onImage) {
        Column(
            modifier
                .fillMaxWidth()
                .padding(bottom = Space.s16)
                .clip(Radius.card)
                .background(Ui.Surface)
                .border(1.dp, borderColor ?: Ui.Line, Radius.card)
                .padding(Space.s16),
            content = content,
        )
        return
    }
    // Verre : le fond flouté est dessiné dans son propre calque. Au défilement, seul ce petit calque
    // est redessiné ; le texte du bloc (et le reste de la page) n'est pas ré-enregistré à chaque image.
    Box(modifier.fillMaxWidth().padding(bottom = Space.s16)) {
        Box(Modifier.matchParentSize().graphicsLayer().frostedGlass(LocalBgBackdrop.current, 12.dp, cardGlassStyle()))
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (borderColor != null) Modifier.border(1.dp, borderColor, Radius.card) else Modifier)
                .padding(Space.s16),
            content = content,
        )
    }
}

/** Note de consigne : fond discret, rayon 8. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.fillMaxWidth().padding(vertical = Space.s8).clip(Radius.field).background(Ui.Well).padding(horizontal = Space.s16, vertical = Space.s8), color = Ui.Ink2, style = Typo.body)

// ---------------------------------------------------------------- champs

/** Champ texte : hauteur 56, rayon 8, contour line (ink au focus), fond surface. */
@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    minLines: Int = 1,
    keyboard: KeyboardType = KeyboardType.Text,
    style: TextStyle = Typo.body,
    onDone: (() -> Unit)? = null,
    bare: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier,
        textStyle = style.copy(color = Ui.Ink),
        singleLine = singleLine,
        minLines = minLines,
        cursorBrush = SolidColor(Ui.Accent),
        interactionSource = source,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = if (onDone != null) ImeAction.Done else ImeAction.Default),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        decorationBox = { inner ->
            Box(
                Modifier
                    .heightIn(min = if (bare) Touch.min else Touch.key)
                    .clip(Radius.field)
                    .background(if (bare) (if (focused) Ui.Well else Color.Transparent) else if (Ui.onImage) Ui.Well else Ui.Surface)
                    .then(if (bare) Modifier else Modifier.border(1.dp, if (focused) Ui.Ink else Ui.Line, Radius.field))
                    .padding(horizontal = if (bare) 0.dp else Space.s16, vertical = Space.s16.div(if (singleLine) 2 else 1)),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) Text(placeholder, color = Ui.Ink3, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                inner()
            }
        },
    )
}

/**
 * Case chiffrée d'une série (reps ou kg). Garde la saisie en cours (« 27, ») tant qu'elle
 * correspond à la valeur, et se recale si la valeur change ailleurs (synchro, « Appliquer »).
 */
@Composable
fun NumberCell(value: Double?, onChange: (Double?) -> Unit, modifier: Modifier = Modifier, decimal: Boolean = false, done: Boolean = false, label: String) {
    var text by remember { mutableStateOf(value?.let(::fmtNum) ?: "") }
    LaunchedEffect(value) { if (num(text) != value) text = value?.let(::fmtNum) ?: "" }
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    BasicTextField(
        value = text,
        onValueChange = { t -> val c = t.filter { it.isDigit() || (decimal && (it == ',' || it == '.')) }; text = c; onChange(num(c)) },
        modifier = modifier.semantics { contentDescription = label },
        textStyle = Typo.digits.copy(color = Ui.Ink),
        singleLine = true,
        cursorBrush = SolidColor(Ui.Accent),
        interactionSource = source,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number, imeAction = ImeAction.Next),
        decorationBox = { inner ->
            Box(
                Modifier
                    .height(Touch.key)
                    .clip(Radius.field)
                    .background(if (done) Ui.Well else if (Ui.onImage) Ui.Well else Ui.Surface)
                    .border(1.dp, if (focused) Ui.Ink else if (done) Color.Transparent else Ui.Line, Radius.field),
                contentAlignment = Alignment.Center,
            ) { inner() }
        },
    )
}

/** Ligne : contenu à gauche, actions à droite. */
@Composable
fun Line(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s8), content = content)

// ---------------------------------------------------------------- feuille

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val p = if (Ui.isDark) DarkPalette else LightPalette
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        shape = Radius.sheet,
        containerColor = p.surface,
        contentColor = p.ink,
        tonalElevation = 0.dp,
        scrimColor = Ui.SheetScrim,
        dragHandle = { Box(Modifier.padding(top = Space.s8).width(32.dp).height(4.dp).clip(Radius.pill).background(p.line)) },
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Space.s24).padding(bottom = Space.s24)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = Typo.title, color = p.ink)
                TextAction("Fermer", onDismiss, color = p.ink)
            }
            Box(Modifier.height(Space.s16))
            content()
        }
    }
}
