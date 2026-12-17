package app.seances

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.seances.data.Cloud
import app.seances.data.Exercise
import app.seances.data.ImportError
import app.seances.data.Prefs
import app.seances.data.Record
import app.seances.data.Session
import app.seances.data.Store
import app.seances.data.Target
import app.seances.data.WSet
import app.seances.data.bestBefore
import app.seances.data.doneSets
import app.seances.data.firstNum
import app.seances.data.fmtNum
import app.seances.data.isUni
import app.seances.data.lastPerformance
import app.seances.data.parseBackup
import app.seances.data.parseImport
import app.seances.data.prefillSets
import app.seances.data.syncUni
import app.seances.data.today
import app.seances.data.uid
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

enum class Tab(val title: String) { PLAN("À faire"), SESSION("Séance"), HISTORY("Historique"), SETTINGS("Paramètres") }

data class Toast(val msg: String, val ms: Long = 2600, val action: String? = null, val onAction: (() -> Unit)? = null, val id: Long = System.nanoTime())

/** Question en feuille inférieure (pas de modale) : deux choix au plus. */
data class Confirm(val title: String, val text: String, val ok: String, val onOk: () -> Unit, val cancel: String = "Annuler", val onCancel: () -> Unit = {})

/**
 * État de l'interface et actions : même rôle que `state` et `actions` dans la PWA, mêmes règles.
 * Vit aussi longtemps que l'appli (survit à la rotation et au changement de thème).
 */
class AppModel(private val ctx: Context, val prefs: Prefs, val store: Store) {
    var tab by mutableStateOf(Tab.PLAN)
        private set
    /** Sens de la dernière navigation : 1 = vers la droite, -1 = vers la gauche. */
    var navDir by mutableStateOf(1)
        private set
    var editId by mutableStateOf<String?>(null)
        private set
    var weekOffset by mutableStateOf(0)
    var weekDay by mutableStateOf<String?>(null)
    var weekDir by mutableStateOf(0)
        private set
    var histProg by mutableStateOf(false)
    val openHist = mutableStateListOf<String>()

    var importText by mutableStateOf("")
    var importPreview by mutableStateOf<List<Session>?>(null)
        private set
    var importError by mutableStateOf("")
        private set
    var importReplace by mutableStateOf(false)

    /** Formulaire de synchro en cours d'édition (url, code). */
    var cloudForm by mutableStateOf<Pair<String, String>?>(null)

    var toast by mutableStateOf<Toast?>(null)
        private set
    var confirm by mutableStateOf<Confirm?>(null)

    var restEnd by mutableStateOf(0L)
        private set
    var restTotal by mutableStateOf(0)
        private set
    var restLeft by mutableStateOf(0)
        private set
    /** Minuteur visible ; [restGo] = terminé (« C'est reparti »). */
    var restShown by mutableStateOf(false)
        private set
    var restGo by mutableStateOf(false)
        private set
    private var restJob: Job? = null

    val sessions get() = store.sessions
    val active get() = store.active
    private val all get() = store.sessions

    init {
        if (active != null) tab = Tab.SESSION
    }

    // ---------------------------------------------------------------- navigation

    /** Sous-page des paramètres ouverte (ia, training, look, sync, export), ou null pour la liste. */
    var settingsPage by mutableStateOf<String?>(null)
        private set

    fun goTab(t: Tab) {
        if (t == tab) {
            // Toucher l'onglet déjà actif ramène à sa page principale.
            if (editId != null) closeEdit()
            if (settingsPage != null) closeSettings()
            return
        }
        navDir = if (t.ordinal >= tab.ordinal) 1 else -1
        tab = t
        editId = null
        settingsPage = null
    }

    fun openSettings(page: String) { if (tab != Tab.SETTINGS) goTab(Tab.SETTINGS); navDir = 1; settingsPage = page }
    fun closeSettings() { navDir = -1; settingsPage = null }

    fun showToast(msg: String, ms: Long = 2600, action: String? = null, fn: (() -> Unit)? = null) { toast = Toast(msg, ms, action, fn) }
    fun hideToast(id: Long) { if (toast?.id == id) toast = null }

    fun copy(text: String) {
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Séances", text))
        showToast("Copié dans le presse-papier")
    }

    // ---------------------------------------------------------------- séances

    private fun upd(s: Session) = store.upsert(s)
    private fun later(s: Session) = store.upsertLater(s)

    /** Modifie la séance en cours. */
    private inline fun withActive(f: (Session) -> Session?) { active?.let { s -> f(s)?.let(::upd) } }
    private inline fun withActiveLater(f: (Session) -> Session?) { active?.let { s -> f(s)?.let(::later) } }

    private fun Session.ex(i: Int, f: (Exercise) -> Exercise) = copy(exercises = exercises.toMutableList().also { it[i] = f(it[i]) })
    private fun Exercise.set(j: Int, f: (WSet) -> WSet) = copy(sets = sets.toMutableList().also { it[j] = f(it[j]) })

    fun newSession() {
        val now = System.currentTimeMillis()
        val s = Session(title = "Séance libre", date = today(), status = "in_progress", source = "manual", startedAt = now, createdAt = now)
        prefs.setActive(s.id); upd(s); goTab(Tab.SESSION)
    }

    fun start(id: String) {
        val s0 = store.find(id) ?: return
        var s = s0.copy(plannedDate = s0.date, date = today(), status = "in_progress", startedAt = System.currentTimeMillis())
        if (s.notes.isNotEmpty() && s.planNotes == null) s = s.copy(planNotes = s.notes, notes = "")
        s = s.copy(exercises = s.exercises.map { e -> if (e.sets.isEmpty()) e.copy(sets = prefillSets(all, e, s.id)) else e })
        prefs.setActive(s.id); upd(s); goTab(Tab.SESSION)
    }

    fun resume(id: String) { prefs.setActive(id); goTab(Tab.SESSION) }

    fun delete(id: String) {
        val s = store.find(id) ?: return
        confirm = Confirm("Supprimer la séance", "« ${s.title} » sera supprimée sur tous tes appareils.", "Supprimer", onOk = {
            val wasActive = prefs.activeId == s.id
            if (editId == s.id) { editId = null; navDir = -1 }
            store.deleteMany(listOf(id))
            showToast("Séance supprimée", 8000, "Annuler") {
                store.upsertMany(listOf(s))
                if (wasActive) prefs.setActive(s.id)
                showToast("Séance restaurée")
            }
        })
    }

    fun editPlan(id: String) { navDir = 1; editId = id }
    fun closeEdit() { store.flushAll(); navDir = -1; editId = null }

    fun updatePlan(s: Session) = later(s)
    fun updatePlanNow(s: Session) = upd(s)

    fun peAddEx(name: String) {
        val s = store.find(editId) ?: return
        val n = name.trim().ifEmpty { return }
        val last = lastPerformance(all, n)
        upd(s.copy(exercises = s.exercises + Exercise(name = n, target = Target(
            sets = last?.sets?.size ?: 3, reps = (last?.sets?.first()?.reps ?: 10).toString(),
            weight = last?.sets?.maxOf { it.weight ?: 0.0 }?.takeIf { it > 0 },
        ))))
    }

    fun peDelEx(i: Int) {
        val s = store.find(editId) ?: return
        val e = s.exercises.getOrNull(i) ?: return
        confirm = Confirm("Retirer l'exercice", "Retirer « ${e.name} » de la séance ?", "Retirer", onOk = {
            store.find(editId)?.let { cur -> upd(cur.copy(exercises = cur.exercises.filterIndexed { k, _ -> k != i })) }
        })
    }

    fun moveEx(s: Session, i: Int, dir: Int) {
        val j = i + dir
        if (j < 0 || j >= s.exercises.size) return
        upd(s.copy(exercises = s.exercises.toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t }))
    }

    fun moveToday(id: String) {
        val s = store.find(id) ?: return
        upd(s.copy(date = today())); weekDay = today(); showToast("Déplacée à aujourd'hui")
    }

    fun viewDone(id: String) { if (id !in openHist) openHist += id; histProg = false; goTab(Tab.HISTORY) }

    fun weekNav(dir: Int) { weekDir = dir; weekOffset += dir; weekDay = null }

    // ---------------------------------------------------------------- séance en cours

    fun setTitle(v: String) = withActiveLater { it.copy(title = v) }
    fun setDate(v: String?) = withActive { it.copy(date = v) }
    fun setNotes(v: String) = withActiveLater { it.copy(notes = v) }
    fun setExName(i: Int, v: String) = withActiveLater { s -> s.ex(i) { it.copy(name = v) } }
    fun setExComment(i: Int, v: String) = withActiveLater { s -> s.ex(i) { it.copy(comment = v) } }

    /** Saisie d'un chiffre dans une série : f = reps / repsL / repsR / weight. */
    fun setSetValue(i: Int, j: Int, f: String, v: Double?) = withActiveLater { s ->
        s.ex(i) { e ->
            e.set(j) { x ->
                val y = when (f) {
                    "weight" -> x.copy(weight = v)
                    "reps" -> x.copy(reps = v?.roundToInt())
                    "repsL" -> syncUni(x.copy(repsL = v?.roundToInt()))
                    else -> syncUni(x.copy(repsR = v?.roundToInt()))
                }
                y.copy(edited = true)
            }
        }
    }

    fun toggleSet(i: Int, j: Int) {
        val s = active ?: return
        val e = s.exercises.getOrNull(i) ?: return
        val x = e.sets.getOrNull(j) ?: return
        var y = x.copy(done = !x.done)
        if (y.done) {
            val r = firstNum(e.target?.reps)
            y = if (isUni(e)) syncUni(y.copy(repsL = y.repsL ?: y.reps ?: r, repsR = y.repsR ?: y.reps ?: r)) else if (y.reps == null) y.copy(reps = r) else y
            val rest = e.target?.rest?.takeIf { it > 0 } ?: prefs.rest
            if (rest > 0) startRest(rest)
            // record de charge battu ? (seulement si l'exercice a déjà un historique)
            val before = bestBefore(all, e.name, s.id)
            val others = e.sets.filterIndexed { k, z -> k != j && z.done }.map { it.weight ?: 0.0 }
            val w = y.weight
            if (before != null && before > 0 && w != null && w > max(before, others.maxOrNull() ?: 0.0)) {
                showToast("Record : ${e.name} ${fmtNum(w)} kg (avant ${fmtNum(before)})", 4000)
            }
        }
        upd(s.ex(i) { it.set(j) { y } })
    }

    fun addSet(i: Int) = withActive { s ->
        s.ex(i) { e ->
            val l = e.sets.lastOrNull()
            var n = l?.let { WSet(it.reps, it.weight) } ?: WSet(firstNum(e.target?.reps), e.target?.weight)
            if (isUni(e)) n = n.copy(repsL = l?.repsL ?: n.reps, repsR = l?.repsR ?: n.reps)
            e.copy(sets = e.sets + n)
        }
    }

    fun delSet(i: Int, j: Int) = withActive { s -> s.ex(i) { e -> e.copy(sets = e.sets.filterIndexed { k, _ -> k != j }) } }

    fun toggleUni(i: Int) = withActive { s ->
        s.ex(i) { e ->
            val on = !isUni(e)
            e.copy(uni = on, sets = e.sets.map { x -> if (on) x.copy(repsL = x.repsL ?: x.reps, repsR = x.repsR ?: x.reps) else x.copy(repsL = null, repsR = null) })
        }
    }

    fun setFeel(i: Int, feel: String) = withActive { s -> s.ex(i) { e -> e.copy(feel = if (e.feel == feel) null else feel) } }

    fun applySug(i: Int, w: Double) {
        withActive { s -> s.ex(i) { e -> e.copy(sets = e.sets.map { if (it.done) it else it.copy(weight = w) }) } }
        showToast("${fmtNum(w)} kg sur les séries restantes")
    }

    fun addEx(name: String) {
        val n = name.trim().ifEmpty { return }
        withActive { s ->
            val e = Exercise(name = n)
            s.copy(exercises = s.exercises + e.copy(sets = prefillSets(all, e, s.id)))
        }
    }

    fun delEx(i: Int) {
        val s = active ?: return
        val e = s.exercises.getOrNull(i) ?: return
        val drop = { active?.let { cur -> upd(cur.copy(exercises = cur.exercises.filterIndexed { k, _ -> k != i })) } }
        if (doneSets(e).isNotEmpty()) confirm = Confirm("Retirer l'exercice", "Retirer « ${e.name} » et ses séries faites ?", "Retirer", onOk = { drop() })
        else drop()
    }

    fun finish() {
        val s = active ?: return
        // Séries pré-remplies jamais touchées : ignorées d'office ; on ne demande que pour celles modifiées sans être cochées.
        val edited = s.exercises.flatMap { it.sets }.count { !it.done && it.edited && it.reps != null }
        if (edited > 0) {
            val names = s.exercises.filter { e -> e.sets.any { !it.done && it.edited && it.reps != null } }.joinToString("\n") { "• ${it.name}" }
            confirm = Confirm(
                "Séries pas cochées", "$edited série(s) modifiée(s) mais pas cochée(s) :\n$names", "Les compter comme faites",
                onOk = { finishStep2(markEdited = true) }, cancel = "Les ignorer", onCancel = { finishStep2(markEdited = false) },
            )
        } else finishStep2(false)
    }

    private fun finishStep2(markEdited: Boolean) {
        var s = active ?: return
        if (markEdited) s = s.copy(exercises = s.exercises.map { e -> e.copy(sets = e.sets.map { if (!it.done && it.edited && it.reps != null) it.copy(done = true) else it }) })
        if (s.exercises.none { e -> e.sets.any { it.done } }) {
            val cur = s
            confirm = Confirm("Aucune série validée", "Terminer quand même ?", "Terminer", onOk = { finishStep3(cur) })
        } else finishStep3(s)
    }

    private fun finishStep3(s0: Session) {
        val ignored = s0.exercises.sumOf { e -> e.sets.count { !it.done } }
        var s = s0.copy(exercises = s0.exercises.map { e -> e.copy(sets = e.sets.filter { it.done }.map { it.copy(edited = false) }) })
        val records = s.exercises.mapNotNull { e ->
            val w = doneSets(e).maxOfOrNull { it.weight ?: 0.0 } ?: 0.0
            val before = bestBefore(all, e.name, s.id)
            if (before != null && before > 0 && w > before) Record(e.name, w, before) else null
        }
        val now = System.currentTimeMillis()
        val dur = s.durationMin ?: s.startedAt?.let { ((now - it) / 60000.0).roundToInt().takeIf { m -> m in 1..359 } }
        s = s.copy(records = records, status = "done", completedAt = now, durationMin = dur)
        prefs.setActive(null); restStop()
        if (s.id !in openHist) openHist += s.id
        histProg = false
        upd(s); goTab(Tab.HISTORY)
        val rec = if (records.isNotEmpty()) " · ${records.size} record${if (records.size > 1) "s" else ""}" else ""
        showToast("Séance enregistrée$rec${if (ignored > 0) " ($ignored série(s) non cochée(s) ignorée(s))" else ""}", if (ignored > 0 || rec.isNotEmpty()) 4500 else 2600)
    }

    // ---------------------------------------------------------------- historique

    fun toggleHist(id: String) { if (id in openHist) openHist -= id else openHist += id }

    fun repeat(id: String) {
        val s = store.find(id) ?: return
        val n = Session(
            status = "planned", source = "repeat", title = s.title, createdAt = System.currentTimeMillis(),
            exercises = s.exercises.filter { doneSets(it).isNotEmpty() }.map { e ->
                val ds = doneSets(e)
                val same = ds.all { it.reps == ds[0].reps && it.weight == ds[0].weight }
                Exercise(name = e.name, notes = e.notes, target = Target(
                    sets = ds.size, reps = ds[0].reps?.toString(), weight = ds.maxOf { it.weight ?: 0.0 }.takeIf { it > 0 },
                    rest = e.target?.rest, setsDetail = if (same) null else ds.map { app.seances.data.SetDetail(it.reps?.toString(), it.weight) },
                ))
            },
        )
        upd(n); goTab(Tab.PLAN); showToast("Ajoutée dans « À faire »")
    }

    fun reopen(id: String) {
        val s = store.find(id) ?: return
        prefs.setActive(s.id); upd(s.copy(status = "in_progress")); goTab(Tab.SESSION)
    }

    // ---------------------------------------------------------------- données

    fun parseImportText() {
        importError = ""; importPreview = null
        try { importPreview = parseImport(importText) } catch (e: ImportError) { importError = e.message ?: "Erreur" } catch (e: Exception) { importError = "Erreur : ${e.message}" }
    }

    fun cancelImport() { importPreview = null }

    fun doImport() {
        val list = importPreview ?: return
        if (importReplace) store.deleteMany(sessions.filter { it.isPlanned }.map { it.id })
        store.upsertMany(list)
        importPreview = null; importText = ""; importError = ""; importReplace = false
        goTab(Tab.PLAN); showToast("${list.size} séance(s) importée(s)")
    }

    fun restore(text: String) {
        val list = try { parseBackup(text) } catch (e: Exception) { showToast(e.message ?: "Fichier invalide"); return }
        if (list.isEmpty()) { showToast("Aucune séance dans ce fichier (pour un programme IA, utilise « Importer »)."); return }
        confirm = Confirm("Restaurer", "Restaurer ${list.size} séance(s) ? Les séances de même identifiant seront écrasées.", "Restaurer", onOk = {
            store.upsertMany(list); showToast("Sauvegarde restaurée")
        })
    }

    fun saveSync() {
        val f = cloudForm ?: ("" to "")
        val host = Cloud.normalizeDbHost(f.first)
        val key = f.second.trim()
        if (host == null) { showToast("URL invalide : elle doit finir par firebasedatabase.app ou firebaseio.com"); return }
        if (!Cloud.validCode(key)) { showToast("Code : 20 à 64 caractères (lettres, chiffres, - ou _)"); return }
        store.flushAll()
        prefs.setCloud(host, key)
        cloudForm = null
        store.cloud.connect()
    }

    /** Colle un lien de synchro de la PWA (…#db=…&k=…). */
    fun pasteSyncLink(text: String): Boolean {
        val (host, key) = Cloud.parseLink(text) ?: return false
        cloudForm = "https://$host" to key
        return true
    }

    fun unlinkSync() {
        confirm = Confirm("Arrêter la synchro", "Tes séances restent sur ce téléphone et dans la base.", "Arrêter", onOk = {
            store.flushAll(); prefs.setCloud(null, null); store.cloud.disconnect()
        })
    }

    fun syncLink(): String = "${Cloud.WEB_APP}#db=${prefs.cloudDb}&k=${prefs.cloudKey}"

    // ---------------------------------------------------------------- minuteur de repos

    fun startRest(sec: Int) {
        restJob?.cancel()
        restTotal = sec; restEnd = System.currentTimeMillis() + sec * 1000L
        restShown = true; restGo = false
        restJob = store.scope.launch { tick() }
    }

    private suspend fun tick() {
        while (true) {
            val left = ((restEnd - System.currentTimeMillis()) / 1000.0).let { kotlin.math.ceil(it).toInt() }
            if (left <= 0) {
                restLeft = 0; restGo = true
                beep()
                delay(5000)
                restShown = false
                return
            }
            restLeft = left
            delay(250)
        }
    }

    fun restAdd() {
        if (restShown && !restGo) { restEnd += 15000; restTotal += 15 } else startRest(15)
    }

    fun restStop() { restJob?.cancel(); restShown = false; restGo = false }

    private fun beep() {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 80)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 400)
            store.scope.launch { delay(600); tg.release() }
        }
        runCatching {
            val vm = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 200, 100, 200), -1))
        }
    }

    companion object {
        @Volatile private var instance: AppModel? = null
        fun get(ctx: Context): AppModel = instance ?: synchronized(this) {
            instance ?: run {
                val app = ctx.applicationContext
                val prefs = Prefs(app)
                AppModel(app, prefs, Store(app, prefs)).also { instance = it }
            }
        }
    }
}

/** Utilisé par les écrans pour les identifiants neufs. */
fun newId() = uid()
