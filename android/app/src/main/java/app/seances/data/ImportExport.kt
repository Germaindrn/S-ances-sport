package app.seances.data

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/* Import des programmes générés par une IA, exports et prompt : identiques à la PWA. */

class ImportError(msg: String) : Exception(msg)

private fun JSONObject.pick(vararg keys: String): Any? {
    for (k in keys) {
        val v = opt(k)
        if (v != null && v != JSONObject.NULL && v != "") return v
    }
    return null
}

private fun anyNum(v: Any?): Double? = when (v) {
    is Number -> v.toDouble()
    is String -> num(v)
    else -> null
}

private fun anyText(v: Any?): String? = when (v) {
    null, JSONObject.NULL -> null
    is Number -> v.toDouble().let { if (it == Math.floor(it)) it.toLong().toString() else it.toString() }
    else -> v.toString()
}

fun parseImport(raw: String): List<Session> {
    var text = raw.trim().replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "").replace(Regex("```\\s*$"), "").trim()
    if (text.isEmpty()) throw ImportError("Rien à importer.")
    val data: Any = runCatching { JSONTokener(text).nextValue() }.getOrNull()?.takeIf { it is JSONObject || it is JSONArray } ?: run {
        val a = text.indexOfFirst { it == '[' || it == '{' }
        val b = maxOf(text.lastIndexOf('}'), text.lastIndexOf(']'))
        if (a < 0 || b < a) throw ImportError("Aucun JSON trouvé dans le texte.")
        text = text.substring(a, b + 1)
        try { JSONTokener(text).nextValue() } catch (e: Exception) { throw ImportError("JSON invalide : ${e.message}") }
    }
    val list: JSONArray? = when (data) {
        is JSONArray -> data
        is JSONObject -> (data.pick("sessions", "seances", "séances", "workouts", "programme", "program") as? JSONArray)
            ?: if (data.pick("exercises", "exercices") != null) JSONArray().put(data) else null
        else -> null
    }
    if (list == null || list.length() == 0) throw ImportError("Aucune séance trouvée (attendu : { \"sessions\": [ ... ] }).")
    val now = System.currentTimeMillis()
    return (0 until list.length()).map { i ->
        val s = list.optJSONObject(i) ?: throw ImportError("Séance ${i + 1} : format inattendu.")
        normalizeSession(s, i, now)
    }
}

private fun normalizeSession(s: JSONObject, i: Int, now: Long): Session {
    val exs = s.pick("exercises", "exercices", "exos") as? JSONArray
    if (exs == null || exs.length() == 0) throw ImportError("Séance ${i + 1} : aucun exercice.")
    var date = anyText(s.pick("date", "jour"))
    if (date != null && !Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(date)) {
        date = runCatching { LocalDate.parse(date.take(10)).toString() }.getOrNull()
            ?: runCatching { Instant.parse(date).atZone(ZoneId.systemDefault()).toLocalDate().toString() }.getOrNull()
    }
    return Session(
        id = uid(), status = "planned", source = "import",
        title = anyText(s.pick("title", "titre", "name", "nom")) ?: "Séance ${i + 1}",
        date = date,
        notes = anyText(s.pick("notes", "note", "description")) ?: "",
        exercises = (0 until exs.length()).map { j -> normalizeExercise(exs.get(j), i, j) },
        createdAt = now + i, updatedAt = now,
    )
}

private fun normalizeExercise(raw: Any, i: Int, j: Int): Exercise {
    val e = if (raw is JSONObject) raw else JSONObject().put("name", raw.toString())
    val name = anyText(e.pick("name", "nom", "exercise", "exercice"))
        ?: throw ImportError("Séance ${i + 1}, exercice ${j + 1} : \"name\" manquant.")
    var detail = e.pick("setsDetail", "sets_detail", "detail", "details")
    var setsRaw = e.pick("sets", "series", "séries")
    if (setsRaw is JSONArray) { detail = setsRaw; setsRaw = setsRaw.length() }
    val det = (detail as? JSONArray)?.takeIf { it.length() > 0 }?.let { d ->
        (0 until d.length()).mapNotNull { d.optJSONObject(it) }.map {
            SetDetail(anyText(it.pick("reps", "repetitions", "répétitions")), anyNum(it.pick("weight", "poids", "kg", "charge")))
        }
    }
    return Exercise(
        id = uid(), name = name.trim(),
        notes = anyText(e.pick("notes", "note", "consignes", "tips")) ?: "",
        target = Target(
            sets = det?.size ?: (anyNum(setsRaw)?.toInt()?.takeIf { it > 0 } ?: 3),
            reps = anyText(e.pick("reps", "repetitions", "répétitions")),
            weight = anyNum(e.pick("weight", "poids", "kg", "charge")),
            rest = anyNum(e.pick("rest", "repos", "restSec"))?.toInt()?.takeIf { it > 0 },
            rpe = anyText(e.pick("rpe", "RPE")),
            setsDetail = det,
        ),
    )
}

const val FORMAT_EXAMPLE = """{
  "sessions": [
    {
      "date": "2026-12-10",
      "title": "Push — Pecs / Épaules / Triceps",
      "notes": "Échauffement 10 min. Garder 1-2 reps en réserve.",
      "exercises": [
        { "name": "Développé couché", "sets": 4, "reps": "6-8", "weight": 70, "rest": 150, "notes": "Descente contrôlée" },
        { "name": "Développé incliné haltères", "setsDetail": [ { "reps": 12, "weight": 22 }, { "reps": 10, "weight": 26 }, { "reps": 8, "weight": 28 } ], "rest": 90 },
        { "name": "Élévations latérales", "sets": 3, "reps": 15, "weight": 8, "rest": 60, "rpe": 8 },
        { "name": "Dips", "sets": 3, "reps": "max", "weight": null, "rest": 90 }
      ]
    }
  ]
}"""

// ---------------------------------------------------------------- exports

private fun hasRecord(s: Session, e: Exercise) = s.records.any { norm(it.name) == norm(e.name) }

fun historyExport(all: List<Session>, limit: Int? = null): String {
    val list = doneSessions(all).let { if (limit != null && limit > 0) it.take(limit) else it }
    val o = JSONObject()
        .put("format", "seances-historique-v1")
        .put("exportedAt", Instant.now().toString())
        .put("unit", "kg")
        .put("sessions", JSONArray(list.map { s ->
            JSONObject().put("date", s.date ?: JSONObject.NULL).put("title", s.title).put("durationMin", s.durationMin ?: JSONObject.NULL).put("notes", s.notes)
                .put("exercises", JSONArray(s.exercises.filter { doneSets(it).isNotEmpty() || it.target != null }.map { e ->
                    val ds = doneSets(e)
                    JSONObject().put("name", e.name).put("target", e.target?.let { targetText(it) } ?: JSONObject.NULL)
                        .put("sets", JSONArray(ds.map { x ->
                            JSONObject().put("reps", x.reps ?: JSONObject.NULL).put("weight", x.weight ?: JSONObject.NULL).apply {
                                if (x.repsL != null || x.repsR != null) { put("repsLeft", x.repsL ?: JSONObject.NULL); put("repsRight", x.repsR ?: JSONObject.NULL) }
                            }
                        })).apply {
                            if (ds.isEmpty()) put("skipped", true)
                            e.feel?.let { put("feel", it) }
                            e.comment?.takeIf { it.isNotBlank() }?.let { put("comment", it) }
                            if (hasRecord(s, e)) put("record", true)
                        }
                }))
        }))
    return o.toString(2)
}

fun historyText(all: List<Session>, limit: Int): String {
    val list = doneSessions(all).take(limit).reversed()
    if (list.isEmpty()) return "(aucune séance enregistrée pour l'instant)"
    return list.joinToString("\n\n") { s ->
        val lines = mutableListOf("${s.date ?: "?"} — ${s.title}${s.durationMin?.let { " ($it min)" } ?: ""}")
        for (e in s.exercises) {
            val ds = doneSets(e)
            if (ds.isEmpty() && e.target == null) continue
            lines += "  - ${e.name} : ${if (ds.isNotEmpty()) fmtSets(ds) else "PAS FAIT"}${e.target?.let { "   [prévu : ${targetText(it)}]" } ?: ""}" +
                (e.feel?.let { " — ressenti : $it" } ?: "") +
                (e.comment?.takeIf { it.isNotBlank() }?.let { " — note : ${it.replace(Regex("\\s+"), " ")}" } ?: "") +
                (if (hasRecord(s, e)) " — RECORD" else "")
        }
        if (s.notes.isNotBlank()) lines += "  Notes : ${s.notes.replace(Regex("\\s+"), " ")}"
        lines.joinToString("\n")
    }
}

fun buildPrompt(all: List<Session>, goal: String, n: Int, h: Int): String {
    val planned = all.filter { it.isPlanned }
    val nDone = doneSessions(all).size
    return """Tu es mon coach de musculation. Génère mes $n prochaines séances en tenant compte de mon historique (progression des charges, récupération, équilibre des groupes musculaires) et de mon objectif.

Mon objectif / contexte :
${goal.trim().ifEmpty { "(non précisé)" }}

Date du jour : ${today()}

Réponds UNIQUEMENT avec un JSON valide, sans texte avant ni après, exactement dans ce format :
$FORMAT_EXAMPLE

Règles du format :
- "date" au format AAAA-MM-JJ, ou null si pas de date précise.
- "weight" = charge en kg (nombre). null pour un exercice au poids du corps.
- "reps" = nombre, ou texte pour une fourchette / durée ("8-10", "45s", "max").
- "rest" = repos entre séries en secondes.
- "setsDetail" (optionnel) remplace "sets"/"reps"/"weight" quand les séries sont différentes (pyramide, top set + back-off).
- "rpe" et "notes" sont optionnels.
- Réutilise exactement les mêmes noms d'exercices que dans mon historique quand c'est le même exercice (ça me permet de suivre la progression).
${if (planned.isNotEmpty()) "\nSéances déjà prévues et pas encore faites : ${planned.joinToString(", ") { it.title + (it.date?.let { d -> " ($d)" } ?: "") }}.\n" else ""}
Mon historique (${minOf(h, nDone)} dernières séances, de la plus ancienne à la plus récente ; notation 3×8 @ 60 kg = 3 séries de 8 reps à 60 kg ; [prévu : …] = ce que le programme demandait, à comparer avec ce que j'ai réellement fait pour ajuster les charges, les reps et le volume ; PAS FAIT = exercice prévu mais sauté ; G7/D10 = reps côté gauche / côté droit sur un exercice unilatéral, à surveiller pour corriger ma dissymétrie ; ressenti = facile / ok / dur ; note = mon commentaire sur l'exercice ; RECORD = meilleure charge jamais faite sur cet exercice) :

${historyText(all, h)}"""
}

fun historyCsv(all: List<Session>): String {
    val rows = mutableListOf(listOf("date", "seance", "exercice", "serie", "reps", "poids_kg", "reps_gauche", "reps_droite", "ressenti"))
    for (s in doneSessions(all).reversed()) for (e in s.exercises) doneSets(e).forEachIndexed { k, x ->
        rows += listOf(s.date ?: "", s.title, e.name, "${k + 1}", x.reps?.toString() ?: "", x.weight?.let { fmtNum(it) } ?: "", x.repsL?.toString() ?: "", x.repsR?.toString() ?: "", e.feel ?: "")
    }
    return "﻿" + rows.joinToString("\n") { r -> r.joinToString(";") { v -> if (Regex("[;\"\n]").containsMatchIn(v)) "\"${v.replace("\"", "\"\"")}\"" else v } }
}

fun backupJson(all: List<Session>): String = JSONObject()
    .put("format", "seances-backup-v1")
    .put("exportedAt", Instant.now().toString())
    .put("sessions", JSONArray(all.map { it.toJson() }))
    .toString(2)

/** Sauvegarde complète (format PWA) → séances ; vide si ce n'en est pas une. */
fun parseBackup(text: String): List<Session> {
    val data = runCatching { JSONTokener(text).nextValue() }.getOrElse { throw ImportError("Fichier invalide : ${it.message}") }
    val arr = when (data) {
        is JSONArray -> data
        is JSONObject -> data.optJSONArray("sessions") ?: JSONArray()
        else -> JSONArray()
    }
    return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
        .filter { it.has("id") && it.opt("exercises") != null }
        .map { sessionFromJson(it) }
}
