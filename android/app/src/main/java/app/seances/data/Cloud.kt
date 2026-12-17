package app.seances.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import android.util.Base64

/**
 * Synchro avec la Firebase Realtime Database de l'utilisateur, sans SDK ni connexion :
 * l'URL de la base et le code de synchro sont saisis sur l'appareil (rien dans le code).
 * - écoute : GET …/sessions.json en flux (text/event-stream), comme le SDK de la PWA ;
 * - écriture : PATCH …/sessions.json { id: séance }, l'équivalent de update() côté PWA.
 * Les règles database.rules.json autorisent /seances/<code> quand le code fait 20 à 64 caractères.
 */
class Cloud(private val store: Store) {
    var connected by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf("")
        private set

    private var listen: Job? = null
    private var writer: Job? = null
    private val queue = Channel<Map<String, JSONObject>>(Channel.UNLIMITED)

    private val cfgDb get() = store.prefs.cloudDb
    private val cfgKey get() = store.prefs.cloudKey
    val configured get() = cfgDb != null && validCode(cfgKey)
    private fun url(path: String = "") = "https://$cfgDb/seances/$cfgKey/sessions$path.json"

    fun connect() {
        disconnect()
        if (!configured) return
        loading = true
        error = ""
        val scope = store.scope
        listen = scope.launch { listenLoop() }
        writer = scope.launch { writeLoop() }
    }

    fun disconnect() {
        listen?.cancel(); writer?.cancel()
        listen = null; writer = null
        while (queue.tryReceive().isSuccess) Unit
        connected = false; loading = false; error = ""
    }

    fun write(ops: Map<String, JSONObject>) {
        if (!configured || ops.isEmpty()) return
        queue.trySend(ops)
    }

    private suspend fun writeLoop() {
        for (ops in queue) {
            val body = JSONObject().apply { ops.forEach { (k, v) -> put(k, v) } }.toString()
            val err = withContext(Dispatchers.IO) {
                runCatching {
                    val c = URL(url()).openConnection() as HttpURLConnection
                    c.requestMethod = "POST"
                    c.setRequestProperty("X-HTTP-Method-Override", "PATCH")
                    c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    c.connectTimeout = 15000; c.readTimeout = 20000
                    c.doOutput = true
                    c.outputStream.use { it.write(body.toByteArray()) }
                    val code = c.responseCode
                    c.disconnect()
                    if (code == 401 || code == 403) PERMISSION else if (code !in 200..299) "Erreur $code de la base" else null
                }.getOrElse { null } // hors ligne : la fusion au retour du réseau renverra ces séances
            }
            if (err != null) error = err
        }
    }

    private suspend fun listenLoop() {
        var wait = 2000L
        while (currentCoroutineContext().isActive) {
            val result = withContext(Dispatchers.IO) { runCatching { stream() } }
            connected = false
            loading = false
            result.exceptionOrNull()?.let { if (it is PermissionError) error = PERMISSION }
            delay(wait)
            wait = (wait * 2).coerceAtMost(30000)
        }
    }

    private suspend fun currentCoroutineContext() = kotlin.coroutines.coroutineContext

    private class PermissionError : Exception()

    /** Lit le flux jusqu'à la coupure. Chaque évènement est fusionné sur le thread principal. */
    private suspend fun stream() {
        val c = URL(url()).openConnection() as HttpURLConnection
        c.setRequestProperty("Accept", "text/event-stream")
        c.instanceFollowRedirects = true
        c.connectTimeout = 15000
        c.readTimeout = 75000           // la base envoie un keep-alive toutes les 30 s
        try {
            val code = c.responseCode
            if (code == 401 || code == 403) throw PermissionError()
            if (code !in 200..299) throw Exception("HTTP $code")
            withContext(Dispatchers.Main) { connected = true; loading = false; error = "" }
            val r = BufferedReader(InputStreamReader(c.inputStream, Charsets.UTF_8))
            var event = ""
            while (true) {
                val line = r.readLine() ?: break
                when {
                    line.startsWith("event:") -> event = line.substring(6).trim()
                    line.startsWith("data:") -> {
                        val data = line.substring(5).trim()
                        when (event) {
                            "put", "patch" -> onEvent(event, JSONObject(data))
                            "cancel" -> throw PermissionError()
                            "auth_revoked" -> return
                        }
                    }
                }
            }
        } finally {
            c.disconnect()
        }
    }

    private suspend fun onEvent(event: String, msg: JSONObject) {
        val path = msg.optString("path", "/")
        val data = msg.opt("data")
        val parts = path.trim('/').split('/').filter { it.isNotEmpty() }
        when {
            parts.isEmpty() -> {
                val obj = data as? JSONObject ?: JSONObject()
                withContext(Dispatchers.Main) { store.mergeRemote(obj, full = event == "put") }
            }
            parts.size == 1 && event == "put" -> {
                val obj = data as? JSONObject ?: return         // nœud effacé à la main : rien à faire
                withContext(Dispatchers.Main) { store.mergeRemote(JSONObject().put(parts[0], obj), full = false) }
            }
            else -> {
                // modification plus profonde : on relit la séance entière
                val id = parts[0]
                val txt = URL(url("/$id")).readText()
                val obj = runCatching { JSONObject(txt) }.getOrNull() ?: return
                withContext(Dispatchers.Main) { store.mergeRemote(JSONObject().put(id, obj), full = false) }
            }
        }
    }

    companion object {
        const val PERMISSION = "Accès refusé : publie les règles de database.rules.json dans la console Firebase."

        fun validCode(c: String?) = c != null && Regex("^[A-Za-z0-9_-]{20,64}$").matches(c)

        /** « https://x-default-rtdb.europe-west1.firebasedatabase.app/ » → hôte, ou null. */
        fun normalizeDbHost(input: String?): String? =
            Regex("^(?:https?://)?([a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.(?:firebaseio\\.com|firebasedatabase\\.app))/?$", RegexOption.IGNORE_CASE)
                .find((input ?: "").trim())?.groupValues?.get(1)?.lowercase()

        fun newSyncCode(): String {
            val b = ByteArray(18).also { SecureRandom().nextBytes(it) }
            return Base64.encodeToString(b, Base64.NO_WRAP or Base64.NO_PADDING).replace('+', '-').replace('/', '_')
        }

        /** Lien envoyé par la PWA : …#db=<hôte>&k=<code> → (hôte, code). */
        fun parseLink(text: String): Pair<String, String>? {
            val hash = text.substringAfter('#', "")
            val params = hash.split('&').mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to java.net.URLDecoder.decode(it[1], "UTF-8") } }.toMap()
            val host = normalizeDbHost(params["db"]) ?: return null
            val key = params["k"]?.takeIf { validCode(it) } ?: return null
            return host to key
        }

        const val WEB_APP = "https://germaindrn.github.io/S-ances-sport/"
    }
}
