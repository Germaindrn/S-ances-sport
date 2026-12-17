package app.seances.data

import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/* Calculs repris de la PWA : mêmes règles, mêmes textes. */

val FR: Locale = Locale.FRANCE

fun today(): String = LocalDate.now().toString()

fun norm(s: String?): String =
    Normalizer.normalize((s ?: "").lowercase(FR), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").replace(Regex("\\s+"), " ").trim()

/** « 12,5 » → 12.5 ; vide → null. */
fun num(v: String?): Double? = v?.trim()?.takeIf { it.isNotEmpty() }?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it.isFinite() }

/** Premier nombre d'un texte (« 12 par jambe » → 12). */
fun firstNum(v: String?): Int? = v?.let { Regex("\\d+([.,]\\d+)?").find(it)?.value?.replace(',', '.')?.toDoubleOrNull()?.roundToInt() }

/** 27.3 → « 27,3 » ; 30.0 → « 30 ». */
fun fmtNum(n: Double?): String {
    val v = n ?: 0.0
    val r = (v * 10).roundToInt() / 10.0
    return if (r == Math.floor(r)) r.toLong().toString() else String.format(FR, "%.1f", r)
}

fun fmtRest(sec: Int): String = if (sec < 60) "$sec s" else "${sec / 60}:${"%02d".format(sec % 60)} min"

private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", FR)
private val longFmt = DateTimeFormatter.ofPattern("EEEE d MMMM", FR)

/** « mar. 15 déc. » */
fun fmtDate(s: String?): String = s?.let { runCatching { LocalDate.parse(it).format(dayFmt) }.getOrNull() } ?: "Sans date"
fun fmtDateLong(s: String): String = runCatching { LocalDate.parse(s).format(longFmt).replaceFirstChar { it.titlecase(FR) } }.getOrDefault(s)

fun doneSets(e: Exercise) = e.sets.filter { it.done }

fun doneSessions(all: List<Session>) = all.filter { it.isDone }
    .sortedWith(compareByDescending<Session> { it.date ?: "" }.thenByDescending { it.completedAt ?: 0 })

fun volume(s: Session): Double = s.exercises.sumOf { e -> doneSets(e).sumOf { (it.reps ?: 0) * (it.weight ?: 0.0) } }

fun knownNames(all: List<Session>): List<String> =
    all.flatMap { s -> s.exercises.map { norm(it.name) to it.name } }.toMap().values.sortedWith(compareBy(java.text.Collator.getInstance(FR)) { it })

data class LastPerf(val date: String?, val sets: List<WSet>)

fun lastPerformance(all: List<Session>, name: String, excludeId: String? = null): LastPerf? {
    val k = norm(name)
    for (s in doneSessions(all)) {
        if (s.id == excludeId) continue
        val ds = s.exercises.firstOrNull { norm(it.name) == k }?.let(::doneSets).orEmpty()
        if (ds.isNotEmpty()) return LastPerf(s.date, ds)
    }
    return null
}

/** « 10 », ou « G7/D10 » quand les deux côtés diffèrent. */
fun repsLabel(x: WSet): String =
    if ((x.repsL != null || x.repsR != null) && x.repsL != x.repsR) "G${x.repsL ?: "?"}/D${x.repsR ?: "?"}" else "${x.reps ?: "?"}"

fun fmtSets(sets: List<WSet>): String {
    data class G(var n: Int, val r: String, val w: Double?)
    val g = mutableListOf<G>()
    for (x in sets) {
        val r = repsLabel(x)
        val l = g.lastOrNull()
        if (l != null && l.r == r && l.w == x.weight) l.n++ else g += G(1, r, x.weight)
    }
    return g.joinToString(" · ") { "${it.n}×${it.r}${if (it.w != null && it.w != 0.0) " @ ${fmtNum(it.w)} kg" else ""}" }
}

fun targetText(t: Target?): String {
    if (t == null) return ""
    var s = if (!t.setsDetail.isNullOrEmpty()) {
        val anyW = t.setsDetail.any { it.weight != null }
        t.setsDetail.joinToString(" / ") { "${it.reps ?: "?"}${if (it.weight != null) "×" + fmtNum(it.weight) else ""}" } + if (anyW) " kg" else " reps"
    } else "${t.sets} × ${t.reps ?: "?"}${if (t.weight != null) " @ " + fmtNum(t.weight) + " kg" else ""}"
    if (t.rpe != null) s += " · RPE ${t.rpe}"
    if (t.rest != null && t.rest > 0) s += " · repos ${fmtRest(t.rest)}"
    return s
}

// ---------------------------------------------------------------- unilatéral

private val UNI_RE = Regex("unilat|par jambe|par bras|par c[ôo]t[ée]", RegexOption.IGNORE_CASE)
fun isUni(e: Exercise): Boolean = e.uni ?: UNI_RE.containsMatchIn("${e.name} ${e.target?.reps ?: ""}")

/** Reps « officielles » d'une série unilatérale = le côté le plus faible. */
fun syncUni(x: WSet): WSet = x.copy(reps = listOfNotNull(x.repsL, x.repsR).minOrNull())

fun prefillSets(all: List<Session>, e: Exercise, excludeId: String?): List<WSet> {
    val t = e.target
    val last = lastPerformance(all, e.name, excludeId)
    var out = when {
        !t?.setsDetail.isNullOrEmpty() -> t.setsDetail.map { WSet(firstNum(it.reps), it.weight) }
        t == null && last != null -> last.sets.map { WSet(it.reps, it.weight) }
        else -> {
            val w = t?.weight ?: last?.sets?.maxOf { it.weight ?: 0.0 }?.takeIf { it > 0 }
            List(t?.sets ?: 3) { WSet(firstNum(t?.reps), w) }
        }
    }
    if (isUni(e)) out = out.map { it.copy(repsL = it.reps, repsR = it.reps) }
    return out
}

// ---------------------------------------------------------------- charge conseillée et records

/** Palier des machines et poulies (plaque d'appoint). */
const val STEP = 2.3

fun repRange(reps: String?): Pair<Int, Int>? {
    if (reps == null) return null
    reps.toIntOrNull()?.let { return it to it }
    Regex("(\\d+)\\s*[-–à]\\s*(\\d+)").find(reps)?.let { return it.groupValues[1].toInt() to it.groupValues[2].toInt() }
    if (Regex("\\d+\\s*s\\b|max", RegexOption.IGNORE_CASE).containsMatchIn(reps)) return null
    return firstNum(reps)?.let { it to it }
}

data class Suggestion(val weight: Double, val why: String)

/**
 * Même charge sur toutes les séries + haut de la fourchette partout → +1 palier ;
 * sinon la charge la plus haute à laquelle le bas de la fourchette a été atteint.
 */
fun suggestLoad(all: List<Session>, e: Exercise, excludeId: String?): Suggestion? {
    val last = lastPerformance(all, e.name, excludeId) ?: return null
    val range = if (e.target != null) repRange(e.target.reps) else 10 to 12
    val loaded = last.sets.filter { (it.weight ?: 0.0) != 0.0 }
    if (range == null || loaded.isEmpty()) return null
    val ok = loaded.filter { (it.reps ?: 0) >= range.first }
    if (ok.isEmpty()) {
        val w = loaded.minOf { it.weight!! }
        return Suggestion(w, "${range.first} reps pas atteintes la dernière fois : on reste à ${fmtNum(w)} kg")
    }
    val top = ok.maxOf { it.weight!! }
    val same = last.sets.all { it.weight == top }
    val hit = same && last.sets.size >= (e.target?.sets ?: 1) && last.sets.all { (it.reps ?: 0) >= range.second }
    return if (hit) Suggestion(((top + STEP) * 10).roundToInt() / 10.0, "${range.second} reps partout à ${fmtNum(top)} kg la dernière fois → +${fmtNum(STEP)} kg")
    else Suggestion(top, if (same) "pas encore ${range.second} reps partout à ${fmtNum(top)} kg : on garde" else "ta charge la plus haute avec ${range.first}+ reps la dernière fois")
}

/** Meilleure charge dans l'historique, hors cette séance ; null si jamais fait. */
fun bestBefore(all: List<Session>, name: String, excludeId: String?): Double? {
    val k = norm(name)
    var best: Double? = null
    for (s in doneSessions(all)) {
        if (s.id == excludeId) continue
        val e = s.exercises.firstOrNull { norm(it.name) == k } ?: continue
        for (x in doneSets(e)) best = max(best ?: 0.0, x.weight ?: 0.0)
    }
    return best
}

/** 5 min d'échauffement ; par série 40 s (80 s si deux côtés) + repos ; 1 min 30 par changement de machine. */
fun estimateMin(s: Session, defaultRest: Int): Int {
    var sec = 5 * 60
    for (e in s.exercises) {
        val t = e.target
        val n = t?.setsDetail?.size?.takeIf { it > 0 } ?: t?.sets ?: e.sets.size.takeIf { it > 0 } ?: 3
        sec += n * (if (isUni(e)) 80 else 40) + (n - 1) * (t?.rest?.takeIf { it > 0 } ?: defaultRest.takeIf { it > 0 } ?: 90) + 90
    }
    return max(5, (sec / 300.0).roundToInt() * 5)
}

/** planned + date passée = sautée. */
fun statusKey(s: Session): String = when {
    s.isDone -> "done"
    s.inProgress -> "prog"
    s.date != null && s.date < today() -> "skip"
    else -> "plan"
}

fun elapsedText(startedAt: Long?, now: Long = System.currentTimeMillis()): String {
    if (startedAt == null) return ""
    val t = max(0L, (now - startedAt) / 1000)
    val h = t / 3600
    return (if (h > 0) "$h:${"%02d".format((t / 60) % 60)}" else "${t / 60}") + ":" + "%02d".format(t % 60)
}
