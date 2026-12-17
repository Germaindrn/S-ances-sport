package app.seances.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

/*
 * Verre liquide, même rendu que SwingLog (spor/golf/.../ui/Glass.kt) : flou, réfraction des bords
 * (le décor se courbe comme sous une lentille), reflet fin plus vif face à la lumière, teinte pour
 * garder le texte lisible.
 * Différence : ici le verre n'est pas posé sur une vidéo mais sur l'écran lui-même. Ce qui est
 * derrière (fond + contenu qui défile) est enregistré dans un GraphicsLayer ([Backdrop]) que chaque
 * élément de verre redessine, décalé à sa place, à travers un RenderEffect (flou puis lentille AGSL).
 * Android 12 : flou seul. Android 10-11 : teinte unie.
 */

/** Ce qu'il y a derrière le verre : un calque et sa position dans la fenêtre. */
@Stable
class Backdrop(val layer: GraphicsLayer) {
    var origin by mutableStateOf(Offset.Zero)
    /** Copie floutée une seule fois du calque, partagée par tous les blocs (voir [frostedGlass]). */
    var blurred: GraphicsLayer? = null
}

@Composable
fun rememberBackdrop(): Backdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { Backdrop(layer) }
}

/** Fond seul (sert aux blocs en verre dans le contenu). */
val LocalBgBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** Enregistre ce que dessine l'élément dans [b] (puis le dessine normalement). */
fun Modifier.backdropSource(b: Backdrop, blurred: GraphicsLayer? = null, blur: Dp = 0.dp): Modifier = this
    .onGloballyPositioned { b.origin = it.positionInRoot() }
    .drawWithContent {
        b.layer.record { this@drawWithContent.drawContent() }
        drawLayer(b.layer)
        if (blurred != null && Build.VERSION.SDK_INT >= 31) {
            // Flou calculé une fois (le fond ne bouge pas au défilement) puis réutilisé par chaque bloc.
            val r = blur.toPx()
            blurred.renderEffect = if (r > .5f) BlurEffect(r, r, TileMode.Clamp) else null
            blurred.record { drawLayer(b.layer) }
            b.blurred = blurred
        }
    }

/** Réglage d'un verre. [tint] : couleur posée sur le décor flouté (alpha = force). */
data class GlassStyle(
    val tint: Color,
    val blur: Dp = 16.dp,
    val refraction: Dp = 14.dp,
    /** Intensité du reflet (1 = SwingLog). */
    val shine: Float = 1f,
)

/** Barres (haut, onglets, minuteur) : teinte du mode, ou réglages du verre sur un fond choisi. */
@Composable
fun barGlassStyle(): GlassStyle {
    val g = LocalGlassPrefs.current
    return if (Ui.onImage) g.style(strong = true)
    else if (Ui.isDark) GlassStyle(Color(0xFF1D1E1A).copy(alpha = .62f), 18.dp, 14.dp, .7f)
    else GlassStyle(Color(0xFFFCFBF9).copy(alpha = .62f), 18.dp, 14.dp, 1f)
}

/** Blocs du contenu, seulement sur un fond choisi. */
@Composable
fun cardGlassStyle(): GlassStyle = LocalGlassPrefs.current.style(strong = false)

/** Réglages du verre de l'appareil (Données → Apparence), comme dans la PWA. */
data class GlassPrefs(val tint: String = "clair", val blur: Int = 26, val opacity: Int = 50, val shine: Int = 60) {
    fun style(strong: Boolean): GlassStyle {
        val f = opacity / 50f
        val a = if (tint == "sombre") (if (strong) .50f else .42f) else (if (strong) .16f else .10f)
        val c = if (tint == "sombre") Color(0xFF0C0C10) else Color.White
        return GlassStyle(c.copy(alpha = (a * f).coerceIn(0f, .96f)), (blur * .7f).dp, 14.dp, shine / 60f)
    }
}

val LocalGlassPrefs = staticCompositionLocalOf { GlassPrefs() }

/**
 * Verre des blocs du contenu (fond choisi) : découpe du fond déjà flouté ([Backdrop.blurred]),
 * teinte et liseré. Pas de flou ni de lentille par bloc : avec une dizaine de blocs, refaire un flou
 * par bloc à chaque image du défilement faisait ramer (≈ 70 ms par image). Rendu équivalent à la PWA,
 * dont les blocs n'ont pas de lentille non plus.
 */
fun Modifier.frostedGlass(backdrop: Backdrop?, cornerRadius: Dp, style: GlassStyle): Modifier = composed {
    var pos by remember { mutableStateOf(Offset.Zero) }
    this
        .onGloballyPositioned { pos = it.positionInRoot() }
        .drawBehind {
            val cr = CornerRadius(cornerRadius.toPx().coerceAtMost(size.minDimension / 2f))
            val bl = backdrop?.blurred
            val rim = Brush.linearGradient(
                listOf(Color.White.copy(alpha = .38f * style.shine), Color.White.copy(alpha = .06f * style.shine), Color.White.copy(alpha = .22f * style.shine)),
                start = Offset.Zero, end = Offset(size.width, size.height),
            )
            if (bl == null || Build.VERSION.SDK_INT < 31) {
                drawRoundRect(style.tint.copy(alpha = (style.tint.alpha + .3f).coerceAtMost(.92f)), cornerRadius = cr)
            } else {
                clipPath(Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, cr)) }) {
                    translate(backdrop.origin.x - pos.x, backdrop.origin.y - pos.y) { drawLayer(bl) }
                }
                drawRoundRect(style.tint, cornerRadius = cr)
            }
            drawRoundRect(rim, cornerRadius = cr, style = Stroke(1.dp.toPx()))
        }
}

/**
 * Dessine le verre derrière le contenu de l'élément.
 * [cornerRadius] : Dp.Infinity pour une gélule.
 */
fun Modifier.liquidGlass(backdrop: Backdrop?, cornerRadius: Dp, style: GlassStyle): Modifier = composed {
    var pos by remember { mutableStateOf(Offset.Zero) }
    val effect = rememberGraphicsLayer()
    val lens = remember { if (Build.VERSION.SDK_INT >= 33) Lens() else null }
    this
        .onGloballyPositioned { pos = it.positionInRoot() }
        .drawBehind {
            val r = if (cornerRadius == Dp.Infinity) size.minDimension / 2f else cornerRadius.toPx().coerceAtMost(size.minDimension / 2f)
            val rr = RoundRect(0f, 0f, size.width, size.height, CornerRadius(r))
            val b = backdrop
            if (b == null || Build.VERSION.SDK_INT < 31) {
                // Android 10-11 : pas de RenderEffect, teinte plus couvrante.
                drawRoundRect(style.tint.copy(alpha = (style.tint.alpha + .3f).coerceAtMost(.92f)), cornerRadius = CornerRadius(r))
                drawRoundRect(Color.White.copy(alpha = .18f * style.shine), cornerRadius = CornerRadius(r), style = Stroke(1.dp.toPx()))
                return@drawBehind
            }
            val blur = style.blur.toPx()
            val refr = style.refraction.toPx()
            // Marge autour de l'élément : le flou et la réfraction vont chercher le décor au-delà des bords.
            val m = ceil(refr + blur * 2 + 2).toInt()
            val w = ceil(size.width).toInt() + 2 * m
            val h = ceil(size.height).toInt() + 2 * m
            val blurFx = if (blur > .5f) RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP) else null
            val fx: RenderEffect? = if (lens != null && Build.VERSION.SDK_INT >= 33) {
                val l = lens.effect(size.width, size.height, m.toFloat(), r, refr, density, style)
                if (blurFx != null) RenderEffect.createChainEffect(l, blurFx) else l
            } else blurFx
            effect.renderEffect = fx?.asComposeRenderEffect()
            effect.record(IntSize(w, h)) {
                translate(m + b.origin.x - pos.x, m + b.origin.y - pos.y) { drawLayer(b.layer) }
            }
            effect.topLeft = IntOffset(-m, -m)
            if (lens != null && Build.VERSION.SDK_INT >= 33) {
                // La lentille découpe la forme, teinte et pose le reflet elle-même.
                drawLayer(effect)
            } else {
                val path = Path().apply { addRoundRect(rr) }
                clipPath(path) { drawLayer(effect) }
                drawRoundRect(style.tint, cornerRadius = CornerRadius(r))
                drawRoundRect(Color.White.copy(alpha = .22f * style.shine), cornerRadius = CornerRadius(r), style = Stroke(1.dp.toPx()))
            }
        }
}

@RequiresApi(33)
private class Lens {
    private val shader = RuntimeShader(AGSL)

    fun effect(w: Float, h: Float, margin: Float, radius: Float, refraction: Float, density: Float, s: GlassStyle): RenderEffect {
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("margin", margin)
        shader.setFloatUniform("radius", radius)
        shader.setFloatUniform("bezel", minOf(radius, 18f * density).coerceAtLeast(1f))
        shader.setFloatUniform("refraction", refraction)
        shader.setFloatUniform("rim", 1.25f * density)
        shader.setFloatUniform("shine", s.shine)
        shader.setFloatUniform("tint", s.tint.red, s.tint.green, s.tint.blue, s.tint.alpha)
        return RenderEffect.createRuntimeShaderEffect(shader, "backdrop")
    }

    companion object {
        // Même lentille que SwingLog ; le décor arrive déjà flouté (RenderEffect) et prémultiplié.
        private const val AGSL = """
uniform shader backdrop;
uniform float2 size;
uniform float margin;
uniform float radius;
uniform float bezel;
uniform float refraction;
uniform float rim;
uniform float shine;
uniform float4 tint;

float sdBox(float2 q, float2 b, float r) {
    float2 d = abs(q) - b + r;
    return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - r;
}

half4 main(float2 p) {
    float2 c = size * 0.5;
    float2 q = p - margin - c;
    float d = sdBox(q, c, radius);
    float alpha = clamp(0.5 - d, 0.0, 1.0);
    if (alpha <= 0.0) return half4(0.0);

    float2 g = float2(sdBox(q + float2(1.0, 0.0), c, radius) - sdBox(q - float2(1.0, 0.0), c, radius),
                      sdBox(q + float2(0.0, 1.0), c, radius) - sdBox(q - float2(0.0, 1.0), c, radius));
    float gl = length(g);
    float2 n = gl > 0.0001 ? g / gl : float2(0.0, -1.0);

    // Profil de lentille : 0 au centre, 1 sur le bord ; le décor proche du bord est tiré vers l'extérieur.
    float t = clamp(1.0 + d / bezel, 0.0, 1.0);
    float bend = 1.0 - sqrt(max(1.0 - t * t, 0.0));
    half4 s = backdrop.eval(p + n * refraction * bend);
    float3 col = s.a > 0.0 ? float3(s.rgb) / float(s.a) : float3(0.0);

    col = mix(col, tint.rgb, tint.a);

    // Reflet : liseré fin, plus vif sur les bords qui font face à la lumière (haut-gauche et bas-droit).
    float edge = 1.0 - smoothstep(0.0, rim, -d);
    float facing = abs(dot(n, float2(-0.7071, -0.7071)));
    col += float3(edge * (0.10 + 0.45 * facing * facing) + bend * 0.06) * shine;

    col = clamp(col, 0.0, 1.0);
    return half4(half3(col * alpha), half(alpha));
}
"""
    }
}
