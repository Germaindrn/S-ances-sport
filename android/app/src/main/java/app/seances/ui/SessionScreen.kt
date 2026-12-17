package app.seances.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.seances.AppModel
import app.seances.Tab
import app.seances.data.Exercise
import app.seances.data.Session
import app.seances.data.elapsedText
import app.seances.data.fmtDate
import app.seances.data.fmtNum
import app.seances.data.fmtSets
import app.seances.data.isUni
import app.seances.data.lastPerformance
import app.seances.data.suggestLoad
import app.seances.data.targetText
import kotlinx.coroutines.delay

@Composable
fun SessionScreen(m: AppModel) {
    val s = m.active
    if (s == null) {
        Muted("Aucune séance en cours. Commence une séance prévue dans À faire, ou démarre une séance libre.")
        Gap(Space.s32)
        PrimaryButton("Démarrer une séance libre", m::newSession, Modifier.fillMaxWidth())
        Gap(Space.s8)
        TextAction("Voir les séances prévues", { m.goTab(Tab.PLAN) }, Modifier.fillMaxWidth())
        return
    }
    var title by remember(s.id) { mutableStateOf(s.title) }
    Field(title, { title = it; m.setTitle(it) }, Modifier.fillMaxWidth(), style = Typo.title, singleLine = false, bare = true)
    Line {
        DateButton(s.date, m::setDate)
        Box(Modifier.weight(1f))
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
        Text(elapsedText(s.startedAt, now), color = Ui.Ink, style = Typo.tabular(Typo.headline))
    }
    Gap(Space.s16)
    s.planNotes?.takeIf { it.isNotBlank() }?.let { Card { Text(it, color = Ui.Ink2, style = Typo.body) } }
    s.exercises.forEachIndexed { i, e -> ExerciseCard(m, s, e, i) }
    AddExercise(m, "Ajouter un exercice…") { m.addEx(it) }
    Section("Notes de séance")
    var notes by remember(s.id) { mutableStateOf(s.notes) }
    Field(notes, { notes = it; m.setNotes(it) }, Modifier.fillMaxWidth(), placeholder = "Ressenti, énergie, douleurs…", singleLine = false, minLines = 3)
    Gap(Space.s32)
    PrimaryButton("Terminer la séance", m::finish, Modifier.fillMaxWidth())
    Gap(Space.s8)
    TextAction("Supprimer cette séance", { m.delete(s.id) }, Modifier.fillMaxWidth(), color = Ui.Ink2)
}

private val FEEL = listOf("facile" to "Facile", "ok" to "OK", "dur" to "Dur")

@Composable
private fun ExerciseCard(m: AppModel, s: Session, e: Exercise, i: Int) {
    val uni = isUni(e)
    val done = e.sets.count { it.done }
    val last = remember(m.sessions, e.name, s.id) { lastPerformance(m.sessions, e.name, s.id) }
    val sug = remember(m.sessions, e.name, e.target, s.id) { suggestLoad(m.sessions, e, s.id) }
    val pending = e.sets.filter { !it.done }
    val showSug = sug != null && pending.isNotEmpty() && pending.any { it.weight != sug.weight }
    Card(borderColor = if (done > 0 && done == e.sets.size) Ui.Ink else null) {
        var name by remember(e.id) { mutableStateOf(e.name) }
        Field(name, { name = it; m.setExName(i, it) }, Modifier.fillMaxWidth(), style = Typo.title, bare = true)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$done/${e.sets.size} séries", Modifier.weight(1f), color = if (done > 0 && done == e.sets.size) Ui.Ink else Ui.Ink2, style = Typo.tabular(Typo.bodyStrong))
            DemoLink(e.name)
        }
        if (e.target != null) Text("Objectif : ${targetText(e.target)}", color = Ui.Ink, style = Typo.body)
        if (e.notes.isNotBlank()) Note(e.notes)
        if (last != null) Muted("Dernière fois (${fmtDate(last.date)}) : ${fmtSets(last.sets)}", Modifier.padding(top = Space.s8))
        if (showSug) {
            Row(
                Modifier.fillMaxWidth().padding(top = Space.s16).clip(Radius.field).background(Ui.Well).padding(start = Space.s16, end = Space.s8, top = Space.s8, bottom = Space.s8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.s16),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Conseillé : ${fmtNum(sug.weight)} kg", color = Ui.Ink, style = Typo.bodyStrong)
                    Muted(sug.why)
                }
                SecondaryButton("Appliquer", { m.applySug(i, sug.weight) })
            }
        }
        if (e.sets.isNotEmpty()) {
            Gap(Space.s16)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s8), verticalAlignment = Alignment.CenterVertically) {
                Head("#", Modifier.width(24.dp))
                if (uni) { Head("G", Modifier.weight(1f)); Head("D", Modifier.weight(1f)) } else Head("Reps", Modifier.weight(1f))
                Head("kg", Modifier.weight(1f))
                Box(Modifier.width(48.dp)); Box(Modifier.width(32.dp))
            }
            e.sets.forEachIndexed { j, x ->
                Row(Modifier.padding(top = Space.s8), horizontalArrangement = Arrangement.spacedBy(Space.s8), verticalAlignment = Alignment.CenterVertically) {
                    Text("${j + 1}", Modifier.width(24.dp), color = Ui.Ink3, style = Typo.tabular(Typo.bodyStrong), textAlign = TextAlign.Center)
                    if (uni) {
                        NumberCell(x.repsL?.toDouble(), { m.setSetValue(i, j, "repsL", it) }, Modifier.weight(1f), done = x.done, label = "Reps gauche série ${j + 1}")
                        NumberCell(x.repsR?.toDouble(), { m.setSetValue(i, j, "repsR", it) }, Modifier.weight(1f), done = x.done, label = "Reps droite série ${j + 1}")
                    } else NumberCell(x.reps?.toDouble(), { m.setSetValue(i, j, "reps", it) }, Modifier.weight(1f), done = x.done, label = "Répétitions série ${j + 1}")
                    NumberCell(x.weight, { m.setSetValue(i, j, "weight", it) }, Modifier.weight(1f), decimal = true, done = x.done, label = "Poids série ${j + 1}")
                    CheckButton(x.done, "Valider la série ${j + 1}") { m.toggleSet(i, j) }
                    IconAction(Lucide.X, "Supprimer la série ${j + 1}", { m.delSet(i, j) }, Modifier.width(32.dp), tint = Ui.Ink3, iconSize = 20.dp)
                }
            }
        }
        Gap(Space.s16)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s8), verticalAlignment = Alignment.CenterVertically) {
            Segmented(FEEL.map { it.second }, FEEL.indexOfFirst { it.first == e.feel }, { k -> m.setFeel(i, FEEL[k].first) }, Modifier.weight(1f))
            Chip("G / D", uni, { m.toggleUni(i) })
        }
        Gap(Space.s8)
        var comment by remember(e.id) { mutableStateOf(e.comment ?: "") }
        Field(comment, { comment = it; m.setExComment(i, it) }, Modifier.fillMaxWidth(), placeholder = "Note sur cet exercice")
        Gap(Space.s16)
        Line {
            SecondaryButton("Série", { m.addSet(i) }, icon = Lucide.Plus)
            Box(Modifier.weight(1f))
            IconAction(Lucide.ArrowUp, "Monter", { m.moveEx(s, i, -1) }, tint = Ui.Ink, enabled = i > 0)
            IconAction(Lucide.ArrowDown, "Descendre", { m.moveEx(s, i, 1) }, tint = Ui.Ink, enabled = i < s.exercises.size - 1)
            TextAction("Retirer", { m.delEx(i) }, color = Ui.Ink2)
        }
    }
}

@Composable
private fun Head(text: String, modifier: Modifier) = Box(modifier, contentAlignment = Alignment.Center) { Label(text, color = Ui.Ink2) }

/** Rond 48 : vide, ou rempli en ink avec une coche. */
@Composable
private fun CheckButton(on: Boolean, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (on) Ui.Ink else Color.Transparent)
            .border(1.5.dp, if (on) Ui.Ink else Ui.Ink3, CircleShape)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(Lucide.Check, null, Modifier.size(24.dp), tint = if (Ui.onImage) Color(0xFF141512) else Ui.Surface) }
}
