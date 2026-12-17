package app.seances.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Séances de l'appareil + synchro, même fonctionnement que la PWA :
 * copie complète sur le téléphone (marche hors ligne), et si une base est configurée,
 * /seances/<code>/sessions/<id>. En cas de conflit la version la plus récente (updatedAt) gagne ;
 * une séance supprimée laisse une pierre tombale { deleted: true }.
 * Tout se passe sur le thread principal, sauf les lectures/écritures de fichiers et le réseau.
 */
class Store(ctx: Context, val prefs: Prefs) {
    private val dir = ctx.filesDir
    private val fSessions = File(dir, "sessions.json")
    private val fTombs = File(dir, "tombs.json")
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val io = Mutex()

    var sessions by mutableStateOf<List<Session>>(emptyList())
        private set
    private val tombs = mutableMapOf<String, Long>()
    /** Modifiées ici, pas encore enregistrées (saisie en cours). */
    private val pending = mutableMapOf<String, Job>()

    val cloud = Cloud(this)

    init {
        sessions = runCatching { JSONArray(fSessions.readText()) }.getOrNull()
            ?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { sessionFromJson(it) } } ?: emptyList()
        runCatching { JSONObject(fTombs.readText()) }.getOrNull()?.let { o -> o.keys().forEach { tombs[it] = o.optLong(it) } }
    }

    fun find(id: String?) = sessions.firstOrNull { it.id == id }

    /** Séance en cours : celle marquée active, sinon la première en cours. */
    val active: Session? get() = sessions.firstOrNull { it.id == prefs.activeId && it.inProgress } ?: sessions.firstOrNull { it.inProgress }

    private fun saveLocal() {
        val s = JSONArray(sessions.map { it.toJson() }).toString()
        val t = JSONObject(tombs as Map<*, *>).toString()
        scope.launch(Dispatchers.IO) {
            io.withLock {
                File(dir, "sessions.tmp").apply { writeText(s); renameTo(fSessions) }
                fTombs.writeText(t)
            }
        }
    }

    private fun replace(s: Session) {
        val i = sessions.indexOfFirst { it.id == s.id }
        sessions = if (i < 0) sessions + s else sessions.toMutableList().also { it[i] = s }
    }

    /** Enregistre tout de suite (ici + base). */
    fun upsert(s: Session) {
        pending.remove(s.id)?.cancel()
        val x = s.copy(updatedAt = System.currentTimeMillis())
        replace(x)
        saveLocal()
        cloud.write(mapOf(x.id to x.toJson()))
    }

    /** Saisie au clavier : affiché tout de suite, enregistré 600 ms après la dernière frappe. */
    fun upsertLater(s: Session) {
        replace(s)
        pending.remove(s.id)?.cancel()
        pending[s.id] = scope.launch {
            delay(600)
            pending.remove(s.id)
            find(s.id)?.let { upsert(it) }
        }
    }

    fun flushAll() {
        pending.keys.toList().forEach { id -> find(id)?.let { upsert(it) } ?: pending.remove(id)?.cancel() }
    }

    fun upsertMany(list: List<Session>) {
        if (list.isEmpty()) return
        val now = System.currentTimeMillis()
        val ops = mutableMapOf<String, JSONObject>()
        var cur = sessions
        for (s0 in list) {
            val s = s0.copy(updatedAt = now)
            tombs.remove(s.id)
            val i = cur.indexOfFirst { it.id == s.id }
            cur = if (i < 0) cur + s else cur.toMutableList().also { it[i] = s }
            ops[s.id] = s.toJson()
        }
        sessions = cur
        saveLocal(); cloud.write(ops)
    }

    fun deleteMany(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val now = System.currentTimeMillis()
        val ops = mutableMapOf<String, JSONObject>()
        for (id in ids) { pending.remove(id)?.cancel(); tombs[id] = now; ops[id] = tombJson(id, now) }
        sessions = sessions.filter { it.id !in ids }
        if (prefs.activeId in ids) prefs.setActive(null)
        saveLocal(); cloud.write(ops)
    }

    /**
     * Fusion avec la base. [full] = instantané complet : ce qui manque côté base y est renvoyé.
     * Sinon (mise à jour partielle), on ne touche qu'aux séances reçues.
     */
    fun mergeRemote(remote: JSONObject, full: Boolean) {
        val ops = mutableMapOf<String, JSONObject>()
        var changed = false
        val byId = sessions.associateBy { it.id }
        var cur = sessions
        for (id in remote.keys().asSequence().toList()) {
            val r = remote.optJSONObject(id) ?: continue
            val rt = r.optLong("updatedAt", 0)
            val l = byId[id]
            val lt = l?.updatedAt ?: 0
            if (r.optBoolean("deleted", false)) {
                if (l != null && lt > rt) { ops[id] = l.toJson(); continue }          // modifiée ici après la suppression
                if (l != null) { cur = cur.filter { it.id != id }; if (prefs.activeId == id) prefs.setActive(null); changed = true }
                if ((tombs[id] ?: 0) < rt) { tombs[id] = rt; changed = true }
                continue
            }
            if (l == null && (tombs[id] ?: 0) >= rt) { ops[id] = tombJson(id, tombs[id]!!); continue }
            if (l == null || rt > lt) {
                if (id in pending) continue                                          // en cours de saisie ici
                val s = sessionFromJson(r, id)
                val i = cur.indexOfFirst { it.id == id }
                cur = if (i < 0) cur + s else cur.toMutableList().also { it[i] = s }
                tombs.remove(id); changed = true
            } else if (lt > rt) ops[id] = l.toJson()
        }
        if (full) {
            for (s in cur) if (!remote.has(s.id)) ops[s.id] = s.toJson()
            for ((id, t) in tombs) if (!remote.has(id)) ops[id] = tombJson(id, t)
        }
        if (changed) { sessions = cur; saveLocal() }
        if (ops.isNotEmpty()) cloud.write(ops)
    }
}
