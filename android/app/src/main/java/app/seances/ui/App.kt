package app.seances.ui

import android.graphics.BitmapFactory
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.seances.AppModel
import app.seances.Tab
import app.seances.data.FR
import kotlinx.coroutines.delay
import java.io.File

/** Hauteur réservée en bas pour la barre d'onglets flottante. */
val BottomReserve = 112.dp

/**
 * Racine : fond (photo ou dégradé) + pages qui glissent, et par-dessus, en verre liquide :
 * l'alerte de synchro (seulement si elle ne marche pas), le minuteur de repos et la barre d'onglets.
 * Pas de barre en haut : l'onglet actif dit où on est.
 */
@Composable
fun SeancesApp(m: AppModel) {
    val prefs = m.prefs
    val full = rememberBackdrop()
    val bgOnly = rememberBackdrop()
    val bgBlurred = rememberGraphicsLayer()
    val view = LocalView.current
    val keepOn = m.tab == Tab.SESSION && m.active != null
    LaunchedEffect(keepOn) { view.keepScreenOn = keepOn }

    CompositionLocalProvider(
        LocalBgBackdrop provides bgOnly,
        LocalGlassPrefs provides GlassPrefs(prefs.glassTint, prefs.glassBlur, prefs.glassOpacity, prefs.glassShine),
    ) {
        Box(Modifier.fillMaxSize().background(Ui.Bg)) {
            Box(Modifier.fillMaxSize().backdropSource(full)) {
                Box(Modifier.fillMaxSize().backdropSource(bgOnly, bgBlurred, cardGlassStyle().blur)) { Background(m) }
                Pages(m)
            }
            SyncAlert(m, Modifier.align(Alignment.TopCenter), full)
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = Space.s16, vertical = 12.dp)) {
                RestTimer(m, full)
                TabBar(m, full)
            }
            ToastHost(m)
            m.confirm?.let { c ->
                AppSheet(c.title, onDismiss = { m.confirm = null }) {
                    Text(c.text, color = Ui.palette.let { if (it.dark) DarkPalette.ink2 else LightPalette.ink2 }, style = Typo.body)
                    Spacer(Modifier.height(Space.s24))
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.s8), verticalAlignment = Alignment.CenterVertically) {
                        TextAction(c.cancel, { m.confirm = null; c.onCancel() })
                        Spacer(Modifier.weight(1f))
                        PrimaryButton(c.ok, { m.confirm = null; c.onOk() })
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- fond

@Composable
private fun Background(m: AppModel) {
    val p = m.prefs
    // Fond uni dessiné ici (et pas seulement par la fenêtre) : sinon le verre floute du transparent et vire au gris.
    if (!p.customBg) { Box(Modifier.fillMaxSize().background(Ui.Bg)); return }
    val ctx = LocalContext.current
    Box(Modifier.fillMaxSize()) {
        val mod = Modifier.fillMaxSize().then(if (p.bgBlur > 0 && Build.VERSION.SDK_INT >= 31) Modifier.blur(p.bgBlur.dp) else Modifier)
        if (p.bgType == "image") {
            val bmp = remember(p.bgVersion) {
                runCatching { BitmapFactory.decodeFile(File(ctx.filesDir, "bg.jpg").path)?.asImageBitmap() }.getOrNull()
            }
            if (bmp != null) Image(bmp, null, mod, contentScale = ContentScale.Crop)
        } else Box(mod.background(presetBrush(p.bgPreset)).then(presetGlow(p.bgPreset)))
        Box(Modifier.fillMaxSize().background(Color(0xFF141512).copy(alpha = p.bgDim / 100f)))
    }
}

/** Mêmes fonds que la PWA (dégradés approchés). */
fun presetBrush(k: String): Brush = when (k) {
    "golf" -> Brush.verticalGradient(0f to Color(0xFF1F6F3A), .45f to Color(0xFF0F4A26), 1f to Color(0xFF06210F))
    "sable" -> Brush.verticalGradient(0f to Color(0xFF6B5A45), .55f to Color(0xFF3B342B), 1f to Color(0xFF1D1E1A))
    else -> Brush.verticalGradient(0f to Color(0xFF0F2027), .5f to Color(0xFF203A43), 1f to Color(0xFF2C5364))
}

private fun presetGlow(k: String): Modifier = when (k) {
    "golf" -> Modifier.background(Brush.radialGradient(listOf(Color(0xFF7FD858), Color.Transparent), center = androidx.compose.ui.geometry.Offset(540f, 0f), radius = 900f))
    "ocean" -> Modifier.background(Brush.radialGradient(listOf(Color(0xFF2EC5FF), Color.Transparent), center = androidx.compose.ui.geometry.Offset(860f, 120f), radius = 800f))
    else -> Modifier
}

// ---------------------------------------------------------------- pages

/** Clé de page : onglet, ou éditeur d'une séance à venir. */
private fun pageKey(m: AppModel) = when {
    m.tab == Tab.PLAN && m.editId != null -> "edit"
    m.tab == Tab.SETTINGS && m.settingsPage != null -> "set:" + m.settingsPage
    else -> m.tab.name
}

@Composable
private fun Pages(m: AppModel) {
    val anim = animationsOn()
    BackHandler(enabled = m.editId != null) { m.closeEdit() }
    BackHandler(enabled = m.settingsPage != null) { m.closeSettings() }
    BackHandler(enabled = m.editId == null && m.settingsPage == null && m.tab != Tab.PLAN) { m.goTab(Tab.PLAN) }
    AnimatedContent(
        targetState = pageKey(m),
        transitionSpec = {
            val d = m.navDir
            val t = if (anim) Motion.PAGE else 0
            (slideInHorizontally(tween(t, easing = Motion.ease)) { w -> d * w / 9 } + fadeIn(tween(t, easing = Motion.ease)))
                .togetherWith(fadeOut(tween(if (anim) 120 else 0)))
        },
        label = "page",
    ) { key ->
        val alert = syncAlertText(m) != null
        val top by animateDpAsState(if (alert) 64.dp else 0.dp, tween(Motion.SCREEN), label = "top")
        val scroll = rememberScrollState()
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .statusBarsPadding()
                .padding(top = Space.s24 + top, start = Space.s24, end = Space.s24)
                .padding(bottom = BottomReserve + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        ) {
            when (key) {
                "edit" -> PlanEditScreen(m)
                Tab.SETTINGS.name -> SettingsScreen(m)
                Tab.PLAN.name -> PlanScreen(m)
                Tab.SESSION.name -> SessionScreen(m)
                Tab.HISTORY.name -> HistoryScreen(m)
                else -> SettingsPage(m, key.removePrefix("set:"))
            }
        }
    }
}

// ---------------------------------------------------------------- alerte de synchro

/** Texte de l'alerte, ou null quand la synchro marche (rien à dire). */
@Composable
fun syncAlertText(m: AppModel): String? {
    val c = m.store.cloud
    if (m.tab == Tab.SETTINGS) return null
    var since by remember { mutableLongStateOf(0L) }
    val offline = c.configured && c.error.isEmpty() && !c.loading && !c.connected
    LaunchedEffect(offline) { since = if (offline) { delay(4000); System.currentTimeMillis() } else 0L }
    return when {
        !c.configured -> "Synchro inactive"
        c.error.isNotEmpty() -> "Synchro en erreur"
        offline && since > 0 -> "Hors ligne"
        else -> null
    }
}

@Composable
private fun SyncAlert(m: AppModel, modifier: Modifier, backdrop: Backdrop) {
    val text = syncAlertText(m)
    var last by remember { mutableLongStateOf(0L) }
    AnimatedVisibility(
        visible = text != null,
        modifier = modifier.statusBarsPadding().padding(top = Space.s8),
        enter = fadeIn(tween(Motion.SCREEN)) + slideInVertically(tween(Motion.SCREEN)) { -it / 2 },
        exit = fadeOut(tween(Motion.SCREEN)) + slideOutVertically(tween(Motion.SCREEN)) { -it / 2 },
    ) {
        val err = m.store.cloud.error.isNotEmpty()
        Row(
            Modifier
                .heightIn(min = Touch.min)
                .liquidGlass(backdrop, Dp.Infinity, barGlassStyle())
                .clip(Radius.pill)
                .clickable(role = Role.Button) { m.openSettings("sync") }
                .padding(horizontal = Space.s16),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s8),
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (err) Ui.Error else Ui.Warn))
            Text(text ?: "", color = Ui.Ink, style = Typo.bodyStrong)
            Icon(Lucide.ChevronRight, null, Modifier.size(20.dp), tint = Ui.Ink2)
        }
    }
}

// ---------------------------------------------------------------- barre d'onglets

private val pillEase = CubicBezierEasing(.3f, .7f, .2f, 1f)

@Composable
private fun TabBar(m: AppModel, backdrop: Backdrop) {
    val tabs = Tab.entries
    val icons = listOf(Lucide.Calendar, Lucide.Dumbbell, Lucide.ChartLine, Lucide.Settings2)
    val anim = animationsOn()
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 480.dp)
            .height(68.dp)
            .liquidGlass(backdrop, Dp.Infinity, barGlassStyle())
            .padding(6.dp),
    ) {
        val w = maxWidth / tabs.size
        // Ovale qui glisse d'un onglet à l'autre.
        val x by animateDpAsState(w * m.tab.ordinal, tween(if (anim) 320 else 0, easing = pillEase), label = "pill")
        Box(Modifier.offset(x = x).width(w).fillMaxHeight().clip(Radius.pill).background(Ui.Ink.copy(alpha = if (Ui.isDark) .12f else .08f)))
        Row(Modifier.fillMaxSize()) {
            tabs.forEachIndexed { i, t ->
                val on = m.tab == t
                val color = if (on) Ui.Accent else Ui.Ink2
                val scale by animateFloatAsState(if (on) 1.08f else 1f, tween(if (anim) Motion.SCREEN else 0), label = "icon")
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(Radius.pill)
                        .clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) {
                            m.goTab(t)
                        }
                        .semantics { contentDescription = t.title },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box {
                        Icon(icons[i], null, Modifier.size(24.dp).graphicsLayer { scaleX = scale; scaleY = scale; translationY = -(scale - 1f) * 12f }, tint = color)
                        if (t == Tab.SESSION && m.sessions.any { it.inProgress }) {
                            Box(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-2).dp).size(8.dp).clip(CircleShape).background(Ui.Accent))
                        }
                    }
                    // 11 sp, espacement réduit : « PARAMÈTRES » doit tenir sur les téléphones de 360 dp.
                    Text(t.title.uppercase(FR), color = color, style = Typo.label.copy(fontSize = 11.sp, letterSpacing = 0.02.em), maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- minuteur de repos

@Composable
private fun RestTimer(m: AppModel, backdrop: Backdrop) {
    AnimatedVisibility(
        visible = m.restShown,
        enter = fadeIn(tween(Motion.SCREEN)) + slideInVertically(tween(Motion.SCREEN)) { it / 2 },
        exit = fadeOut(tween(Motion.SCREEN)) + slideOutVertically(tween(Motion.SCREEN)) { it / 2 },
    ) {
        Box(Modifier.fillMaxWidth().padding(bottom = Space.s8).height(Touch.key + 8.dp).liquidGlass(backdrop, Dp.Infinity, barGlassStyle()).clip(Radius.pill)) {
            Row(Modifier.fillMaxSize().padding(start = Space.s24, end = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s8)) {
                Text(if (m.restGo) "C'est reparti" else "Repos", color = Ui.Ink2, style = Typo.body)
                Text(if (m.restGo) "0:00" else "${m.restLeft / 60}:${"%02d".format(m.restLeft % 60)}", Modifier.weight(1f), color = Ui.Ink, style = Typo.tabular(Typo.headline))
                SecondaryButton("+15 s", m::restAdd)
                IconAction(Lucide.X, "Arrêter le minuteur", m::restStop, tint = Ui.Ink)
            }
            val frac = if (m.restGo || m.restTotal == 0) 1f else 1f - m.restLeft / m.restTotal.toFloat()
            val f by animateFloatAsState(frac, tween(250), label = "bar")
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(f).height(3.dp).background(if (m.restGo) Ui.Ok else Ui.Accent))
        }
    }
}

// ---------------------------------------------------------------- notification

@Composable
private fun ToastHost(m: AppModel) {
    val t = m.toast
    LaunchedEffect(t?.id) { if (t != null) { delay(t.ms); m.hideToast(t.id) } }
    Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = Space.s8, start = Space.s16, end = Space.s16), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(
            visible = t != null,
            enter = fadeIn(tween(Motion.SCREEN)) + slideInVertically(tween(Motion.SCREEN)) { -it / 3 },
            exit = fadeOut(tween(Motion.SCREEN)) + slideOutVertically(tween(Motion.SCREEN)) { -it / 3 },
        ) {
            val shown = remember(t?.id) { t } ?: return@AnimatedVisibility
            Row(
                Modifier.heightIn(min = Touch.min).clip(Radius.card).background(Ui.Ink).padding(start = Space.s24, end = Space.s8, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.s16),
            ) {
                Text(shown.msg, Modifier.weight(1f, fill = false).padding(end = if (shown.action == null) Space.s16 else 0.dp), color = Ui.Bg, style = Typo.bodyStrong)
                if (shown.action != null) TextAction(shown.action, { m.hideToast(shown.id); shown.onAction?.invoke() }, color = Ui.Bg)
            }
        }
    }
}

/** Espace vertical. */
@Composable
fun Gap(h: Dp) = Spacer(Modifier.height(h))

