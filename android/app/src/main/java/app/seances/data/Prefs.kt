package app.seances.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/** Réglages propres à cet appareil (comme le localStorage de la PWA). Chaque valeur est un état Compose. */
class Prefs(ctx: Context) {
    private val sp: SharedPreferences = ctx.getSharedPreferences("seances", Context.MODE_PRIVATE)

    private fun str(k: String, d: String) = sp.getString(k, d) ?: d

    var goal by mutableStateOf(str("goal", ""))
        private set
    var promptN by mutableStateOf(sp.getInt("promptN", 4))
        private set
    var promptH by mutableStateOf(sp.getInt("promptH", 10))
        private set
    var rest by mutableStateOf(sp.getInt("rest", 90))
        private set

    /** default / preset / image */
    var bgType by mutableStateOf(str("bgType", "default"))
        private set
    var bgPreset by mutableStateOf(str("bgPreset", "golf"))
        private set
    var bgDim by mutableStateOf(sp.getInt("bgDim", 30))
        private set
    var bgBlur by mutableStateOf(sp.getInt("bgBlur", 0))
        private set
    /** Incrémenté quand la photo de fond change (pour la recharger). */
    var bgVersion by mutableStateOf(sp.getInt("bgVersion", 0))
        private set

    var glassTint by mutableStateOf(str("glassTint", "clair"))
        private set
    var glassBlur by mutableStateOf(sp.getInt("glassBlur", 26))
        private set
    var glassOpacity by mutableStateOf(sp.getInt("glassOpacity", 50))
        private set
    var glassShine by mutableStateOf(sp.getInt("glassShine", 60))
        private set

    var cloudDb by mutableStateOf(sp.getString("cloudDb", null))
        private set
    var cloudKey by mutableStateOf(sp.getString("cloudKey", null))
        private set

    var activeId by mutableStateOf(sp.getString("activeId", null))
        private set

    fun putGoal(v: String) { goal = v; sp.edit { putString("goal", v) } }
    fun putPromptN(v: Int) { promptN = v; sp.edit { putInt("promptN", v) } }
    fun putPromptH(v: Int) { promptH = v; sp.edit { putInt("promptH", v) } }
    fun putRest(v: Int) { rest = v; sp.edit { putInt("rest", v) } }

    fun setBg(type: String, preset: String? = null) {
        bgType = type; preset?.let { bgPreset = it }
        sp.edit { putString("bgType", type); preset?.let { putString("bgPreset", it) } }
    }
    fun photoChanged() { bgVersion++; sp.edit { putInt("bgVersion", bgVersion) } }
    fun putBgDim(v: Int) { bgDim = v; sp.edit { putInt("bgDim", v) } }
    fun putBgBlur(v: Int) { bgBlur = v; sp.edit { putInt("bgBlur", v) } }

    fun setGlass(tint: String = glassTint, blur: Int = glassBlur, opacity: Int = glassOpacity, shine: Int = glassShine) {
        glassTint = tint; glassBlur = blur; glassOpacity = opacity; glassShine = shine
        sp.edit { putString("glassTint", tint); putInt("glassBlur", blur); putInt("glassOpacity", opacity); putInt("glassShine", shine) }
    }
    fun resetGlass() = setGlass("clair", 26, 50, 60)

    fun setCloud(db: String?, key: String?) {
        cloudDb = db; cloudKey = key
        sp.edit { if (db == null) { remove("cloudDb"); remove("cloudKey") } else { putString("cloudDb", db); putString("cloudKey", key) } }
    }

    fun setActive(id: String?) { activeId = id; sp.edit { if (id == null) remove("activeId") else putString("activeId", id) } }

    /** Un fond est choisi : les blocs passent en verre (exception de DESIGN.md). */
    val customBg get() = bgType == "image" || (bgType == "preset" && bgPreset in BG_PRESETS)

    companion object {
        /** Fonds proposés (mêmes que la PWA, hors « Uni »). */
        val BG_PRESETS = listOf("golf", "sable", "ocean")
    }
}
