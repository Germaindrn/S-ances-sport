package app.seances.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.seances.AppModel
import app.seances.data.FR
import app.seances.data.Session
import app.seances.data.WSet
import app.seances.data.doneSessions
import app.seances.data.doneSets
import app.seances.data.fmtDate
import app.seances.data.fmtNum
import app.seances.data.fmtSets
import app.seances.data.norm
import app.seances.data.today
import app.seances.data.volume
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private val FEEL_TXT = mapOf("facile" to "Facile", "ok" to "OK", "dur" to "Dur")

@Composable
fun HistoryScreen(m: AppModel) {
    val done = doneSessions(m.sessions)
    Segmented(listOf("Séances", "Progression"), if (m.histProg) 1 else 0, { m.histProg = it == 1 }, Modifier.fillMaxWidth())
    Gap(Space.s24)
    if (done.isEmpty()) { Muted("Aucune séance terminée pour l'instant."); return }
    if (m.histProg) { ProgressView(m.sessions); return }
    val d = LocalDate.parse(today())
    val week = d.minusDays((d.dayOfWeek.value - 1).toLong()).toString()
    val month = today().take(7)
    val nWeek = done.count { (it.date ?: "") >= week }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.s16)) {
        Text("$nWeek", Modifier.alignByBaseline(), color = Ui.Ink, style = Typo.metric)
        Text("séance${if (nWeek > 1) "s" else ""} cette semaine", Modifier.alignByBaseline(), color = Ui.Ink2, style = Typo.unit)
    }
    Muted("${done.count { (it.date ?: "").startsWith(month) }} ce mois · ${done.size} au total")
    Gap(Space.s24)
    done.forEach { HistCard(m, it) }
}

@Composable
private fun HistCard(m: AppModel, s: Session) {
    val open = s.id in m.openHist
    val exs = s.exercises.filter { doneSets(it).isNotEmpty() }
    val nSets = exs.sumOf { doneSets(it).size }
    val vol = volume(s)
    Card {
        Row(Modifier.fillMaxWidth().heightIn(min = Touch.min).clickable(role = Role.Button) { m.toggleHist(s.id) }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.title, color = Ui.Ink, style = Typo.title)
                Muted("${fmtDate(s.date)} · ${exs.size} exo${if (exs.size > 1) "s" else ""} · $nSets séries" + (if (vol > 0) " · ${fmtNum(vol)} kg" else "") + (s.durationMin?.let { " · $it min" } ?: ""))
            }
            val rot by animateFloatAsState(if (open) 90f else 0f, tween(Motion.FAST), label = "chev")
            Icon(Lucide.ChevronRight, null, Modifier.size(24.dp).rotate(rot), tint = Ui.Ink3)
        }
        AnimatedVisibility(open, enter = expandVertically(tween(Motion.SCREEN)) + fadeIn(tween(Motion.SCREEN)), exit = shrinkVertically(tween(Motion.SCREEN)) + fadeOut(tween(Motion.FAST))) {
            Column(Modifier.padding(top = Space.s8)) {
                HLine()
                exs.forEach { e ->
                    val rec = s.records.any { norm(it.name) == norm(e.name) }
                    Row(Modifier.fillMaxWidth().padding(vertical = Space.s8), horizontalArrangement = Arrangement.spacedBy(Space.s16)) {
                        Column(Modifier.weight(1f)) {
                            Text(e.name, color = Ui.Ink, style = Typo.bodyStrong)
                            if (rec || e.feel != null) Row(horizontalArrangement = Arrangement.spacedBy(Space.s8)) {
                                if (rec) Label("Record")
                                e.feel?.let { Label(FEEL_TXT[it] ?: it) }
                            }
                        }
                        Text(fmtSets(doneSets(e)), Modifier.weight(1f), color = Ui.Ink2, style = Typo.tabular(Typo.body), textAlign = TextAlign.End)
                    }
                    e.comment?.takeIf { it.isNotBlank() }?.let { Muted(it, Modifier.padding(bottom = Space.s8)) }
                    HLine()
                }
                s.exercises.filter { doneSets(it).isEmpty() && it.target != null }.forEach { e ->
                    Row(Modifier.fillMaxWidth().padding(vertical = Space.s8)) {
                        Muted(e.name, Modifier.weight(1f)); Muted("pas fait")
                    }
                    HLine()
                }
                if (s.notes.isNotBlank()) Note(s.notes)
                Gap(Space.s8)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s8)) {
                    SecondaryButton("Refaire", { m.repeat(s.id) })
                    TextAction("Modifier", { m.reopen(s.id) })
                    Box(Modifier.weight(1f))
                    TextAction("Supprimer", { m.delete(s.id) }, color = Ui.Ink2)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- progression

private class Pt(val date: String?, val sets: List<WSet>, val l: Int?, val r: Int?, val maxW: Double, val maxR: Int, val e1rm: Double)

@Composable
private fun ProgressView(all: List<Session>) {
    val map = LinkedHashMap<String, Pair<String, MutableList<Pt>>>()
    for (s in doneSessions(all).reversed()) for (e in s.exercises) {
        val ds = doneSets(e)
        if (ds.isEmpty()) continue
        val lr = ds.filter { it.repsL != null && it.repsR != null }
        map.getOrPut(norm(e.name)) { e.name to mutableListOf() }.second += Pt(
            s.date, ds,
            if (lr.isNotEmpty()) lr.sumOf { it.repsL!! } else null,
            if (lr.isNotEmpty()) lr.sumOf { it.repsR!! } else null,
            ds.maxOf { it.weight ?: 0.0 }, ds.maxOf { it.reps ?: 0 },
            ds.maxOf { (it.weight ?: 0.0) * (1 + (it.reps ?: 0) / 30.0) },
        )
    }
    val items = map.values.sortedByDescending { it.second.last().date ?: "" }
    items.forEach { (name, pts) ->
        val last = pts.last()
        val useW = pts.any { it.maxW > 0 }
        val vals = pts.map { if (useW) it.maxW else it.maxR.toDouble() }
        val best = vals.max()
        val bestE = pts.maxOf { it.e1rm }
        Card {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s16)) {
                Column(Modifier.weight(1f)) {
                    Text(name, color = Ui.Ink, style = Typo.title)
                    Muted("${pts.size} séance(s) · dernière ${fmtDate(last.date)}")
                }
                Spark(vals.takeLast(20))
            }
            Gap(Space.s8)
            val stats = mutableListOf("Dernière fois" to fmtSets(last.sets), "Record" to if (useW) "${fmtNum(best)} kg" else "${best.roundToInt()} reps")
            if (useW) stats += "1RM estimé" to "${fmtNum(bestE.roundToInt().toDouble())} kg"
            val lr = pts.filter { it.l != null && it.r != null && (it.l + it.r) > 0 }
            if (lr.isNotEmpty()) {
                fun gap(p: Pt) = ((p.l!! - p.r!!) * 100.0 / max(p.l, p.r)).roundToInt()
                fun fmt(g: Int) = if (g == 0) "égal" else "${if (g > 0) "G" else "D"} +${abs(g)} %"
                val f = lr.first(); val l = lr.last()
                stats += "Gauche / droite" to "${l.l} / ${l.r} reps"
                stats += (if (lr.size > 1) "Écart (début → dernière)" else "Écart") to ((if (lr.size > 1) fmt(gap(f)) + " → " else "") + fmt(gap(l)))
            }
            stats.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s16)) {
                    row.forEach { (k, v) ->
                        Column(Modifier.weight(1f).padding(top = Space.s8)) {
                            HLine()
                            Gap(Space.s8)
                            Label(k.uppercase(FR), color = Ui.Ink3)
                            Text(v, color = Ui.Ink, style = Typo.tabular(Typo.bodyStrong))
                        }
                    }
                    if (row.size == 1) Box(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Courbe de la charge max (une seule couleur : l'accent). */
@Composable
private fun Spark(v: List<Double>) {
    if (v.size < 2) return
    val c = Ui.Accent
    Canvas(Modifier.size(110.dp, 34.dp)) {
        val p = 4.dp.toPx()
        val mn = v.min(); val r = (v.max() - mn).takeIf { it > 0 } ?: 1.0
        val pts = v.mapIndexed { i, y -> Offset(p + i * (size.width - 2 * p) / (v.size - 1), (size.height - p - (y - mn) / r * (size.height - 2 * p)).toFloat()) }
        val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
        drawPath(path, c, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(c, 3.dp.toPx(), pts.last())
    }
}
