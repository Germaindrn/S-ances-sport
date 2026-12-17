package app.seances.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

/*
 * Même format que la PWA (spor/seances/index.html) et que la base Firebase :
 * une séance = un objet JSON rangé sous /seances/<code>/sessions/<id>.
 * Les deux applis lisent et écrivent les mêmes séances.
 */

data class WSet(
    val reps: Int? = null,
    val weight: Double? = null,
    val done: Boolean = false,
    /** Un chiffre a été touché à la main (sert à la question en fin de séance). */
    val edited: Boolean = false,
    val repsL: Int? = null,
    val repsR: Int? = null,
)

data class SetDetail(val reps: String? = null, val weight: Double? = null)

data class Target(
    val sets: Int = 3,
    /** Nombre (« 10 ») ou texte (« 10-12 », « 12 par jambe », « 45s », « max »). */
    val reps: String? = null,
    val weight: Double? = null,
    val rest: Int? = null,
    val rpe: String? = null,
    val setsDetail: List<SetDetail>? = null,
)

data class Exercise(
    val id: String = uid(),
    val name: String = "?",
    val notes: String = "",
    val target: Target? = null,
    val sets: List<WSet> = emptyList(),
    /** null = deviné depuis le nom (« unilatéral », « par jambe »…). */
    val uni: Boolean? = null,
    /** facile / ok / dur */
    val feel: String? = null,
    val comment: String? = null,
)

data class Record(val name: String, val weight: Double, val before: Double)

data class Session(
    val id: String = uid(),
    val title: String = "Séance",
    /** AAAA-MM-JJ */
    val date: String? = null,
    val notes: String = "",
    /** planned / in_progress / done */
    val status: String = "planned",
    val source: String? = null,
    val exercises: List<Exercise> = emptyList(),
    val createdAt: Long? = null,
    val updatedAt: Long? = null,
    val startedAt: Long? = null,
    val completedAt: Long? = null,
    val durationMin: Int? = null,
    val plannedDate: String? = null,
    val planNotes: String? = null,
    val records: List<Record> = emptyList(),
) {
    val isDone get() = status == "done"
    val isPlanned get() = status == "planned"
    val inProgress get() = status == "in_progress"
}

fun uid(): String =
    java.lang.Long.toString(System.currentTimeMillis(), 36) + (1..6).map { "0123456789abcdefghijklmnopqrstuvwxyz"[Random.nextInt(36)] }.joinToString("")

// ---------------------------------------------------------------- lecture

/** La Realtime Database supprime les null et les tableaux vides, et peut rendre un tableau sous forme d'objet. */
private fun arr(v: Any?): List<Any> = when (v) {
    is JSONArray -> (0 until v.length()).mapNotNull { v.opt(it)?.takeIf { x -> x != JSONObject.NULL } }
    is JSONObject -> v.keys().asSequence().toList().sortedBy { it.toIntOrNull() ?: Int.MAX_VALUE }.mapNotNull { v.opt(it)?.takeIf { x -> x != JSONObject.NULL } }
    else -> emptyList()
}

private fun JSONObject.str(k: String): String? = opt(k).let { if (it == null || it == JSONObject.NULL) null else it.toString() }
private fun JSONObject.dbl(k: String): Double? = opt(k).let {
    when (it) {
        is Number -> it.toDouble()
        is String -> it.replace(',', '.').toDoubleOrNull()
        else -> null
    }
}
private fun JSONObject.int(k: String): Int? = dbl(k)?.let { Math.round(it).toInt() }
private fun JSONObject.lng(k: String): Long? = dbl(k)?.toLong()

/** Nombre ou texte JSON → texte (« 10 », « 10-12 »). */
private fun JSONObject.numOrText(k: String): String? = opt(k).let {
    when (it) {
        null, JSONObject.NULL -> null
        is Number -> fmtPlain(it.toDouble())
        else -> it.toString()
    }
}

private fun fmtPlain(d: Double) = if (d == Math.floor(d) && !d.isInfinite()) d.toLong().toString() else d.toString()

fun sessionFromJson(o: JSONObject, idOverride: String? = null): Session = Session(
    id = idOverride ?: o.str("id") ?: uid(),
    title = o.str("title")?.takeIf { it.isNotEmpty() } ?: "Séance",
    date = o.str("date"),
    notes = o.str("notes") ?: "",
    status = o.str("status") ?: "planned",
    source = o.str("source"),
    exercises = arr(o.opt("exercises")).filterIsInstance<JSONObject>().map(::exerciseFromJson),
    createdAt = o.lng("createdAt"),
    updatedAt = o.lng("updatedAt"),
    startedAt = o.lng("startedAt"),
    completedAt = o.lng("completedAt"),
    durationMin = o.int("durationMin"),
    plannedDate = o.str("plannedDate"),
    planNotes = o.str("planNotes"),
    records = arr(o.opt("records")).filterIsInstance<JSONObject>().mapNotNull { r ->
        val n = r.str("name") ?: return@mapNotNull null
        Record(n, r.dbl("weight") ?: 0.0, r.dbl("before") ?: 0.0)
    },
)

private fun exerciseFromJson(e: JSONObject) = Exercise(
    id = e.str("id") ?: uid(),
    name = e.str("name") ?: "?",
    notes = e.str("notes") ?: "",
    target = (e.opt("target") as? JSONObject)?.let { t ->
        Target(
            sets = t.int("sets")?.takeIf { it > 0 } ?: 3,
            reps = t.numOrText("reps"),
            weight = t.dbl("weight"),
            rest = t.int("rest"),
            rpe = t.numOrText("rpe"),
            setsDetail = t.opt("setsDetail")?.let { d -> arr(d).filterIsInstance<JSONObject>().map { SetDetail(it.numOrText("reps"), it.dbl("weight")) } }?.takeIf { it.isNotEmpty() },
        )
    },
    sets = arr(e.opt("sets")).filterIsInstance<JSONObject>().map { x ->
        WSet(x.int("reps"), x.dbl("weight"), x.optBoolean("done", false), x.optBoolean("edited", false), x.int("repsL"), x.int("repsR"))
    },
    uni = if (e.has("uni") && !e.isNull("uni")) e.optBoolean("uni") else null,
    feel = e.str("feel"),
    comment = e.str("comment"),
)

// ---------------------------------------------------------------- écriture

private fun JSONObject.putOpt2(k: String, v: Any?): JSONObject = put(k, v ?: JSONObject.NULL)

/** « 10 » → 10 (nombre, comme la PWA) ; « 10-12 » reste du texte. */
private fun repsJson(s: String?): Any? = when {
    s == null -> null
    Regex("^\\d+$").matches(s) -> s.toLong()
    else -> s
}

fun Session.toJson(): JSONObject = JSONObject().apply {
    put("id", id); put("title", title); putOpt2("date", date); put("notes", notes); put("status", status)
    source?.let { put("source", it) }
    put("exercises", JSONArray(exercises.map { it.toJson() }))
    createdAt?.let { put("createdAt", it) }
    updatedAt?.let { put("updatedAt", it) }
    startedAt?.let { put("startedAt", it) }
    completedAt?.let { put("completedAt", it) }
    durationMin?.let { put("durationMin", it) }
    plannedDate?.let { put("plannedDate", it) }
    planNotes?.let { put("planNotes", it) }
    if (records.isNotEmpty()) put("records", JSONArray(records.map { JSONObject().put("name", it.name).put("weight", it.weight).put("before", it.before) }))
}

fun Exercise.toJson(): JSONObject = JSONObject().apply {
    put("id", id); put("name", name); put("notes", notes)
    putOpt2("target", target?.let { t ->
        JSONObject().apply {
            put("sets", t.sets); putOpt2("reps", repsJson(t.reps)); putOpt2("weight", t.weight)
            putOpt2("rest", t.rest); putOpt2("rpe", repsJson(t.rpe))
            putOpt2("setsDetail", t.setsDetail?.let { d -> JSONArray(d.map { JSONObject().putOpt2("reps", repsJson(it.reps)).putOpt2("weight", it.weight) }) })
        }
    })
    put("sets", JSONArray(sets.map { x ->
        JSONObject().apply {
            putOpt2("reps", x.reps); putOpt2("weight", x.weight); put("done", x.done)
            if (x.edited) put("edited", true)
            x.repsL?.let { put("repsL", it) }
            x.repsR?.let { put("repsR", it) }
        }
    }))
    uni?.let { put("uni", it) }
    feel?.let { put("feel", it) }
    comment?.let { put("comment", it) }
}

fun tombJson(id: String, at: Long): JSONObject = JSONObject().put("id", id).put("deleted", true).put("updatedAt", at)
