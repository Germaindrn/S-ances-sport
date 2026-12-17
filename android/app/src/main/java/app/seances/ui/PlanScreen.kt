package app.seances.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.seances.AppModel
import app.seances.data.Exercise
import app.seances.data.Session
import app.seances.data.Target
import app.seances.data.estimateMin
import app.seances.data.fmtDate
import app.seances.data.fmtDateLong
import app.seances.data.fmtNum
import app.seances.data.num
import app.seances.data.statusKey
import app.seances.data.targetText
import app.seances.data.today
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// ---------------------------------------------------------------- À faire

@Composable
fun PlanScreen(m: AppModel) {
    val inprog = m.sessions.filter { it.inProgress }
    val planned = m.sessions.filter { it.isPlanned }.sortedWith(compareBy<Session> { it.date ?: "9999" }.thenBy { it.createdAt ?: 0 })
    WeekView(m)
    SecondaryButton("Nouvelle séance libre", m::newSession, Modifier.fillMaxWidth().heightIn(min = Touch.key))
    if (inprog.isNotEmpty()) {
        Section("En cours")
        inprog.forEachIndexed { i, s -> SessionCard(m, s, true, i == 0) }
    }
    Section("À venir (${planned.size})")
    if (planned.isEmpty()) Muted("Rien de prévu. Importe un programme généré par une IA dans Paramètres, ou démarre une séance libre.")
    else planned.forEachIndexed { i, s -> SessionCard(m, s, false, inprog.isEmpty() && i == 0) }
}

@Composable
private fun SessionCard(m: AppModel, s: Session, inprog: Boolean, main: Boolean) {
    val t = today()
    val late = !inprog && s.date != null && s.date < t
    Card {
        Text(s.title, color = Ui.Ink, style = Typo.title)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s8)) {
            Muted(fmtDate(s.date) + if (inprog) "" else " · ~${estimateMin(s, m.prefs.rest)} min")
            if (s.date == t) Label("aujourd'hui", color = Ui.Ink)
            if (late) StatusDot(Ui.Warn, "en retard")
            if (inprog) StatusDot(Ui.Ok, "en cours")
        }
        if (s.notes.isNotBlank()) Note(s.notes)
        Gap(Space.s8)
        s.exercises.forEach { e ->
            HLine()
            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(e.name, Modifier.weight(1f, fill = false), color = Ui.Ink, style = Typo.body)
                    DemoLink(e.name, small = true)
                }
                Text(
                    if (e.target != null) targetText(e.target) else if (e.sets.isNotEmpty()) "${e.sets.size} séries" else "",
                    Modifier.weight(1f).padding(start = Space.s8), color = Ui.Ink2, style = Typo.tabular(Typo.body),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                )
            }
        }
        Gap(Space.s16)
        Line {
            if (!inprog) TextAction("Modifier", { m.editPlan(s.id) })
            Box(Modifier.weight(1f))
            val label = if (inprog) "Reprendre" else "Commencer"
            val go = { if (inprog) m.resume(s.id) else m.start(s.id) }
            if (main) PrimaryButton(label, go) else SecondaryButton(label, go)
        }
    }
}

// ---------------------------------------------------------------- semaine du lundi au dimanche

private val STATUS_TXT = mapOf("done" to "Faite", "prog" to "En cours", "plan" to "Prévue", "skip" to "Sautée")

@Composable
private fun WeekView(m: AppModel) {
    val t = today()
    val base = LocalDate.parse(t)
    val start = base.minusDays((base.dayOfWeek.value - 1).toLong()).plusWeeks(m.weekOffset.toLong())
    val days = (0..6).map { start.plusDays(it.toLong()).toString() }
    val sel = m.weekDay?.takeIf { it in days } ?: if (t in days) t else days[0]
    fun onDay(d: String) = m.sessions.filter { it.date == d }.sortedBy { it.startedAt ?: it.createdAt ?: 0 }
    val all = days.flatMap(::onDay)
    fun count(k: String) = all.count { statusKey(it) == k }
    val label = when (m.weekOffset) {
        0 -> "Cette semaine"
        1 -> "Semaine prochaine"
        -1 -> "Semaine dernière"
        else -> "Semaine du " + start.format(DateTimeFormatter.ofPattern("d MMM", app.seances.data.FR))
    }
    Card {
        Row(Modifier.padding(start = 0.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(Lucide.ChevronLeft, "Semaine précédente", { m.weekNav(-1) }, tint = Ui.Ink)
            Text(label, Modifier.weight(1f).padding(horizontal = Space.s8), color = Ui.Ink, style = Typo.title)
            IconAction(Lucide.ChevronRight, "Semaine suivante", { m.weekNav(1) }, tint = Ui.Ink)
        }
        Gap(Space.s8)
        val anim = animationsOn()
        AnimatedContent(
            targetState = m.weekOffset to sel,
            transitionSpec = {
                if (initialState.first == targetState.first) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                else {
                    val d = if (targetState.first > initialState.first) 1 else -1
                    (slideInHorizontally(tween(if (anim) 240 else 0)) { it / 6 * d } + fadeIn(tween(if (anim) 240 else 0))) togetherWith fadeOut(tween(if (anim) 100 else 0))
                }
            },
            label = "week",
        ) { (_, selDay) ->
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    days.forEachIndexed { i, d ->
                        val on = d == selDay
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(Radius.card)
                                .background(if (on) Ui.Well else Color.Transparent)
                                .border(1.dp, if (on) Ui.Ink else Color.Transparent, Radius.card)
                                .clickable(role = Role.Button) { m.weekDay = d }
                                .padding(vertical = Space.s8),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text("LMMJVSD"[i].toString(), color = Ui.Ink3, style = Typo.label)
                            Text(
                                d.takeLast(2).toInt().toString(), color = Ui.Ink,
                                style = Typo.tabular(Typo.title.copy(fontFamily = Bricolage, textDecoration = if (d == t) TextDecoration.Underline else null)),
                            )
                            Row(Modifier.height(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                onDay(d).forEach { StatusMark(statusKey(it)) }
                            }
                        }
                    }
                }
                Gap(Space.s8)
                val sum = listOf("done" to "faite", "plan" to "prévue", "skip" to "sautée").filter { count(it.first) > 0 }
                    .joinToString(" · ") { (k, w) -> "${count(k)} $w${if (count(k) > 1) "s" else ""}" }
                Muted(sum.ifEmpty { "Rien cette semaine" })
                Gap(Space.s16)
                HLine()
                Gap(Space.s8)
                Muted(fmtDateLong(selDay))
                val list = onDay(selDay)
                if (list.isEmpty()) Muted("Repos", Modifier.padding(vertical = Space.s8))
                list.forEach { s ->
                    val k = statusKey(s)
                    val info = when (k) {
                        "done" -> s.durationMin?.let { "$it min" } ?: ""
                        "prog" -> ""
                        else -> "~${estimateMin(s, m.prefs.rest)} min"
                    }
                    Row(Modifier.fillMaxWidth().heightIn(min = Touch.key), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s16)) {
                        StatusMark(k, big = true)
                        Column(Modifier.weight(1f)) {
                            Text(s.title, color = Ui.Ink, style = Typo.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Muted(STATUS_TXT[k] + if (info.isNotEmpty()) " · $info" else "")
                        }
                        when (k) {
                            "done" -> TextAction("Voir", { m.viewDone(s.id) })
                            "prog" -> SecondaryButton("Reprendre", { m.resume(s.id) })
                            "skip" -> SecondaryButton("À aujourd'hui", { m.moveToday(s.id) })
                            else -> TextAction("Modifier", { m.editPlan(s.id) })
                        }
                    }
                }
            }
        }
    }
}

/** Forme + couleur : faite = disque, prévue = cercle, sautée = tiret, en cours = disque accent. */
@Composable
private fun StatusMark(k: String, big: Boolean = false) {
    val s = if (big) 10.dp else 8.dp
    when (k) {
        "done" -> Box(Modifier.size(s).clip(CircleShape).background(Ui.Ink))
        "prog" -> Box(Modifier.size(s).clip(CircleShape).background(Ui.Accent))
        "skip" -> Box(Modifier.width(s + 2.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Ui.Warn))
        else -> Box(Modifier.size(s).border(1.5.dp, Ui.Ink3, CircleShape))
    }
}

// ---------------------------------------------------------------- édition d'une séance à venir

@Composable
fun PlanEditScreen(m: AppModel) {
    val id = m.editId ?: return
    val s = m.store.find(id) ?: return
    fun cur() = m.store.find(id)
    TextAction("À faire", m::closeEdit, icon = Lucide.ChevronLeft, modifier = Modifier.padding(bottom = Space.s8))
    Card {
        var title by remember(id) { mutableStateOf(s.title) }
        Field(title, { title = it; cur()?.let { c -> m.updatePlan(c.copy(title = it)) } }, Modifier.fillMaxWidth(), style = Typo.title, singleLine = false, bare = true)
        Line {
            DateButton(s.date, { d -> cur()?.let { c -> m.updatePlanNow(c.copy(date = d)) } })
            Box(Modifier.weight(1f))
            Muted("~${estimateMin(s, m.prefs.rest)} min")
        }
        Label("Consignes de la séance", Modifier.padding(top = Space.s16, bottom = Space.s8))
        var notes by remember(id) { mutableStateOf(s.notes) }
        Field(notes, { notes = it; cur()?.let { c -> m.updatePlan(c.copy(notes = it)) } }, Modifier.fillMaxWidth(), placeholder = "Échauffement, consignes…", singleLine = false, minLines = 2)
    }
    s.exercises.forEachIndexed { i, e -> PlanExCard(m, id, i, e, s.exercises.size) }
    AddExercise(m, "Ajouter un exercice…") { m.peAddEx(it) }
    Muted("Les modifications sont enregistrées au fur et à mesure.")
    Gap(Space.s32)
    PrimaryButton("Terminé", m::closeEdit, Modifier.fillMaxWidth())
    Gap(Space.s8)
    TextAction("Supprimer cette séance", { m.delete(id) }, Modifier.fillMaxWidth(), color = Ui.Ink2)
}

@Composable
private fun PlanExCard(m: AppModel, sid: String, i: Int, e: Exercise, n: Int) {
    fun edit(f: (Exercise) -> Exercise) {
        val c = m.store.find(sid) ?: return
        val list = c.exercises.toMutableList()
        if (i !in list.indices) return
        list[i] = f(list[i])
        m.updatePlan(c.copy(exercises = list))
    }
    fun target(f: (Target) -> Target, keepDetail: Boolean = false) = edit { x ->
        val t = f(x.target ?: Target())
        x.copy(target = if (keepDetail) t else t.copy(setsDetail = null))
    }
    Card {
        var name by remember(e.id) { mutableStateOf(e.name) }
        Field(name, { name = it; edit { x -> x.copy(name = it) } }, Modifier.fillMaxWidth(), style = Typo.title, bare = true)
        Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)); DemoLink(e.name) }
        val t = e.target
        if (!t?.setsDetail.isNullOrEmpty()) Muted("Séries détaillées : ${targetText(t)}. Changer séries, reps ou kg les remplace par des séries identiques.")
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s8)) {
            var sets by remember(e.id) { mutableStateOf(t?.sets?.toString() ?: "") }
            var reps by remember(e.id) { mutableStateOf(t?.reps ?: "") }
            var kg by remember(e.id) { mutableStateOf(t?.weight?.let(::fmtNum) ?: "") }
            var rest by remember(e.id) { mutableStateOf(t?.rest?.toString() ?: "") }
            LabeledCell("Séries", Modifier.weight(.8f)) {
                Field(sets, { v -> sets = v; target({ it.copy(sets = v.toIntOrNull()?.coerceAtLeast(1) ?: 1) }) }, keyboard = androidx.compose.ui.text.input.KeyboardType.Number, style = Typo.digits)
            }
            LabeledCell("Reps", Modifier.weight(1.4f)) {
                Field(reps, { v -> reps = v; target({ it.copy(reps = v.trim().ifEmpty { null }) }) }, placeholder = "10-12", style = Typo.digits)
            }
            LabeledCell("kg", Modifier.weight(1f)) {
                Field(kg, { v -> kg = v; target({ it.copy(weight = num(v)) }) }, keyboard = androidx.compose.ui.text.input.KeyboardType.Decimal, style = Typo.digits)
            }
            LabeledCell("Repos (s)", Modifier.weight(1f)) {
                Field(rest, { v -> rest = v; target({ it.copy(rest = v.toIntOrNull()?.takeIf { r -> r > 0 }) }, keepDetail = true) }, keyboard = androidx.compose.ui.text.input.KeyboardType.Number, style = Typo.digits)
            }
        }
        Label("Consigne", Modifier.padding(top = Space.s16, bottom = Space.s8))
        var notes by remember(e.id) { mutableStateOf(e.notes) }
        Field(notes, { notes = it; edit { x -> x.copy(notes = it) } }, Modifier.fillMaxWidth(), placeholder = "Optionnel")
        Gap(Space.s8)
        Line {
            Box(Modifier.weight(1f))
            IconAction(Lucide.ArrowUp, "Monter", { m.store.find(sid)?.let { m.moveEx(it, i, -1) } }, tint = Ui.Ink, enabled = i > 0)
            IconAction(Lucide.ArrowDown, "Descendre", { m.store.find(sid)?.let { m.moveEx(it, i, 1) } }, tint = Ui.Ink, enabled = i < n - 1)
            TextAction("Retirer", { m.peDelEx(i) }, color = Ui.Ink2)
        }
    }
}

@Composable
private fun LabeledCell(label: String, modifier: Modifier, content: @Composable () -> Unit) {
    Column(modifier) {
        Label(label, Modifier.padding(top = Space.s8, bottom = Space.s8))
        content()
    }
}

/** Ajout d'un exercice, avec les noms déjà utilisés en suggestion. */
@Composable
fun AddExercise(m: AppModel, placeholder: String, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val names = remember(m.sessions) { app.seances.data.knownNames(m.sessions) }
    val q = app.seances.data.norm(text)
    val sug = if (q.length < 2) emptyList() else names.filter { app.seances.data.norm(it).contains(q) && app.seances.data.norm(it) != q }.take(5)
    val add = { if (text.isNotBlank()) { onAdd(text); text = "" } }
    Card {
        Line {
            Field(text, { text = it }, Modifier.weight(1f), placeholder = placeholder, onDone = add)
            SecondaryButton("Ajouter", add)
        }
        sug.forEach { n -> TextAction(n, { onAdd(n); text = "" }, color = Ui.Ink2) }
    }
}
