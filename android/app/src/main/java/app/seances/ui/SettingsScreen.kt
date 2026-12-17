package app.seances.ui

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.seances.AppModel
import app.seances.data.FORMAT_EXAMPLE
import app.seances.data.backupJson
import app.seances.data.buildPrompt
import app.seances.data.doneSessions
import app.seances.data.fmtDate
import app.seances.data.historyCsv
import app.seances.data.historyExport
import app.seances.data.today
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/*
 * Paramètres : une liste courte, chaque thème dans sa sous-page (même organisation que la PWA).
 */

private data class Entry(val key: String, val title: String)

private val ENTRIES = listOf(
    Entry("ia", "Programme par IA"),
    Entry("training", "Entraînement"),
    Entry("look", "Apparence"),
    Entry("sync", "Synchronisation"),
    Entry("export", "Exporter et sauvegarder"),
)

@Composable
fun SettingsScreen(m: AppModel) {
    val c = m.store.cloud
    val p = m.prefs
    val nDone = doneSessions(m.sessions).size
    val sub = mapOf(
        "ia" to "Demander un programme, importer la réponse",
        "training" to "Repos par défaut : ${p.rest} s",
        "look" to when {
            p.bgType == "image" -> "Fond : photo"
            p.customBg -> "Fond : " + mapOf("golf" to "Golf", "sable" to "Sable", "ocean" to "Océan")[p.bgPreset]
            else -> "Fond uni"
        },
        "sync" to when {
            !c.configured -> "Inactive : séances sur ce téléphone seulement"
            c.error.isNotEmpty() -> "En erreur"
            c.connected -> "Active"
            else -> "Hors ligne"
        },
        "export" to "$nDone séance(s) terminée(s)",
    )
    Text("Paramètres", color = Ui.Ink, style = Typo.headline)
    Gap(Space.s24)
    Card {
        ENTRIES.forEachIndexed { i, e ->
            if (i > 0) HLine()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(role = Role.Button) { m.openSettings(e.key) }.padding(vertical = Space.s8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.s16),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(e.title, color = Ui.Ink, style = Typo.bodyStrong)
                    val warn = e.key == "sync" && (!c.configured || c.error.isNotEmpty())
                    if (warn) StatusDot(if (c.error.isNotEmpty()) Ui.Error else Ui.Warn, sub[e.key] ?: "")
                    else Muted(sub[e.key] ?: "")
                }
                Icon(Lucide.ChevronRight, null, Modifier.size(24.dp), tint = Ui.Ink3)
            }
        }
    }
}

@Composable
fun SettingsPage(m: AppModel, page: String) {
    TextAction("Paramètres", m::closeSettings, icon = Lucide.ChevronLeft, modifier = Modifier.padding(bottom = Space.s8))
    Text(ENTRIES.firstOrNull { it.key == page }?.title ?: "", color = Ui.Ink, style = Typo.headline)
    Gap(Space.s24)
    when (page) {
        "ia" -> IaPage(m)
        "training" -> TrainingPage(m)
        "look" -> LookPage(m)
        "sync" -> SyncPage(m)
        "export" -> ExportPage(m)
    }
}

// ---------------------------------------------------------------- programme par IA

@Composable
private fun IaPage(m: AppModel) {
    val p = m.prefs
    val ctx = LocalContext.current
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()?.let {
            m.importText = it; m.parseImportText()
        }
    }
    Card {
        Text("1. Demander un programme", color = Ui.Ink, style = Typo.title)
        Label("Objectif / contexte", Modifier.padding(top = Space.s16, bottom = Space.s8))
        var goal by remember { mutableStateOf(p.goal) }
        Field(goal, { goal = it; p.putGoal(it) }, Modifier.fillMaxWidth(), placeholder = "Ex : prise de force, 3 séances/semaine (lun/mer/ven), 1 h max…", singleLine = false, minLines = 3)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s16)) {
            var n by remember { mutableStateOf(p.promptN.toString()) }
            var h by remember { mutableStateOf(p.promptH.toString()) }
            Column(Modifier.weight(1f)) {
                Label("Séances à générer", Modifier.padding(top = Space.s16, bottom = Space.s8))
                Field(n, { n = it; p.putPromptN(it.toIntOrNull() ?: 0) }, Modifier.fillMaxWidth(), keyboard = KeyboardType.Number)
            }
            Column(Modifier.weight(1f)) {
                Label("Historique envoyé", Modifier.padding(top = Space.s16, bottom = Space.s8))
                Field(h, { h = it; p.putPromptH(it.toIntOrNull() ?: 0) }, Modifier.fillMaxWidth(), keyboard = KeyboardType.Number)
            }
        }
        Gap(Space.s16)
        SecondaryButton("Copier le prompt pour l'IA", { m.copy(buildPrompt(m.sessions, p.goal, p.promptN.takeIf { it > 0 } ?: 4, p.promptH.takeIf { it > 0 } ?: 10)) }, Modifier.fillMaxWidth().heightIn(min = Touch.key))
        Gap(Space.s8)
        Muted("Colle-le dans ChatGPT, Claude, Gemini…, puis colle sa réponse ci-dessous.")
    }
    Card {
        Text("2. Importer la réponse", color = Ui.Ink, style = Typo.title)
        Gap(Space.s16)
        Field(m.importText, { m.importText = it }, Modifier.fillMaxWidth().heightIn(min = 144.dp), placeholder = "{ \"sessions\": [ ... ] }", singleLine = false, minLines = 5)
        Gap(Space.s8)
        Line {
            TextAction("Fichier…", { pickFile.launch(arrayOf("application/json", "text/plain", "*/*")) })
            Box(Modifier.weight(1f))
            SecondaryButton("Vérifier", m::parseImportText)
        }
        if (m.importError.isNotEmpty()) Text(m.importError, Modifier.padding(top = Space.s8), color = Ui.Error, style = Typo.body)
        m.importPreview?.let { list ->
            Gap(Space.s8)
            HLine()
            Gap(Space.s8)
            StatusDot(Ui.Ok, "${list.size} séance(s) prête(s) à importer")
            list.forEach { s ->
                Column(Modifier.padding(vertical = Space.s8)) {
                    Text("${s.title} · ${fmtDate(s.date)}", color = Ui.Ink, style = Typo.bodyStrong)
                    Muted(s.exercises.joinToString(" · ") { it.name })
                }
                HLine()
            }
            val nPlanned = m.sessions.count { it.isPlanned }
            if (nPlanned > 0) Row(Modifier.fillMaxWidth().clickable { m.importReplace = !m.importReplace }.padding(vertical = Space.s8), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(m.importReplace, { m.importReplace = it }, colors = CheckboxDefaults.colors(checkedColor = Ui.Accent, uncheckedColor = Ui.Ink2))
                Text("Remplacer les $nPlanned séance(s) prévue(s) pas encore commencée(s)", color = Ui.Ink, style = Typo.body)
            }
            Gap(Space.s8)
            Line {
                TextAction("Annuler", m::cancelImport)
                Box(Modifier.weight(1f))
                PrimaryButton("Importer", m::doImport)
            }
        }
        var fmt by remember { mutableStateOf(false) }
        Gap(Space.s8)
        HLine()
        TextAction(if (fmt) "Masquer le format JSON" else "Format JSON accepté", { fmt = !fmt })
        if (fmt) {
            Text(FORMAT_EXAMPLE, Modifier.fillMaxWidth().clip(Radius.field).background(Ui.Well).padding(Space.s16), color = Ui.Ink2, style = Typo.label.copy(letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontWeight = androidx.compose.ui.text.font.FontWeight.Normal))
            Gap(Space.s8)
            Muted("Seul « name » est obligatoire par exercice. Les clés françaises (titre, exercices, series, poids, repos…) sont aussi acceptées.")
        }
    }
}

// ---------------------------------------------------------------- entraînement

@Composable
private fun TrainingPage(m: AppModel) {
    Card {
        Label("Repos par défaut (s)", Modifier.padding(bottom = Space.s8))
        var rest by remember { mutableStateOf(m.prefs.rest.toString()) }
        Field(rest, { rest = it; m.prefs.putRest(it.toIntOrNull() ?: 0) }, Modifier.fillMaxWidth(), keyboard = KeyboardType.Number)
        Gap(Space.s8)
        Muted("Utilisé quand l'exercice n'en précise pas.")
    }
}

// ---------------------------------------------------------------- apparence

@Composable
private fun LookPage(m: AppModel) {
    val p = m.prefs
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    // Décodage directement à 1800 px max (une photo de 50 Mpx ne sature pas la mémoire).
                    val src = ImageDecoder.createSource(ctx.contentResolver, uri)
                    val bmp = ImageDecoder.decodeBitmap(src) { dec, info, _ ->
                        val r = minOf(1f, 1800f / maxOf(info.size.width, info.size.height))
                        dec.setTargetSize((info.size.width * r).toInt().coerceAtLeast(1), (info.size.height * r).toInt().coerceAtLeast(1))
                        dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                    File(ctx.filesDir, "bg.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                }.isSuccess
            }
            if (ok) { p.setBg("image"); p.photoChanged(); m.showToast("Fond d'écran appliqué") }
            else m.showToast("Image impossible à lire : choisis une photo JPEG ou une capture d'écran", 6000)
        }
    }
    Card {
        Label("Fond d'écran", Modifier.padding(bottom = Space.s8))
        val opts = listOf("default" to "Uni", "golf" to "Golf", "sable" to "Sable", "ocean" to "Océan", "photo" to "Photo")
        opts.chunked(3).forEach { row ->
            Row(Modifier.padding(bottom = Space.s8), horizontalArrangement = Arrangement.spacedBy(Space.s8)) {
                row.forEach { (k, name) ->
                    val on = when (k) {
                        "default" -> !p.customBg
                        "photo" -> p.bgType == "image"
                        else -> p.bgType == "preset" && p.bgPreset == k
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .height(80.dp)
                            .clip(Radius.card)
                            .then(
                                when (k) {
                                    "default" -> Modifier.background(if (Ui.isDark && !Ui.onImage) DarkPalette.bg else LightPalette.bg)
                                    "photo" -> Modifier.background(Ui.Well)
                                    else -> Modifier.background(presetBrush(k))
                                },
                            )
                            .border(if (on) 2.dp else 1.dp, if (on) Ui.Ink else Ui.Line, Radius.card)
                            .clickable(role = Role.RadioButton) {
                                when (k) {
                                    "default" -> p.setBg("default")
                                    "photo" -> pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    else -> p.setBg("preset", k)
                                }
                            }
                            .padding(Space.s8),
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        if (k == "photo" && p.bgType == "image") {
                            val bmp = remember(p.bgVersion) { runCatching { android.graphics.BitmapFactory.decodeFile(File(ctx.filesDir, "bg.jpg").path)?.asImageBitmap() }.getOrNull() }
                            if (bmp != null) androidx.compose.foundation.Image(bmp, null, Modifier.fillMaxSize().clip(Radius.field), contentScale = ContentScale.Crop)
                        }
                        Text(name, Modifier.clip(Radius.pill).background(LightPalette.surface).padding(horizontal = Space.s8), color = LightPalette.ink, style = Typo.bodyStrong)
                    }
                }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
        if (!p.customBg) Muted("Avec un fond, les blocs passent en verre et se règlent ici.")
        else {
            SliderRow("Assombrir le fond", p.bgDim, 0, 80) { p.putBgDim(it) }
            SliderRow("Flouter le fond", p.bgBlur, 0, 30) { p.putBgBlur(it) }
            Label("Verre", Modifier.padding(top = Space.s16, bottom = Space.s8))
            Segmented(listOf("Clair", "Sombre"), if (p.glassTint == "sombre") 1 else 0, { p.setGlass(tint = if (it == 1) "sombre" else "clair") }, Modifier.fillMaxWidth())
            SliderRow("Flou du verre", p.glassBlur, 0, 40) { p.setGlass(blur = it) }
            SliderRow("Opacité du verre", p.glassOpacity, 0, 100) { p.setGlass(opacity = it) }
            SliderRow("Reflets", p.glassShine, 0, 100) { p.setGlass(shine = it) }
            Row { Box(Modifier.weight(1f)); TextAction("Réinitialiser le verre", p::resetGlass) }
        }
    }
}

@Composable
private fun SliderRow(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Label(label, Modifier.padding(top = Space.s16))
    Slider(
        value = value.toFloat(), onValueChange = { onChange(it.toInt()) }, valueRange = min.toFloat()..max.toFloat(),
        colors = SliderDefaults.colors(thumbColor = Ui.Accent, activeTrackColor = Ui.Accent, inactiveTrackColor = Ui.Line),
    )
}

// ---------------------------------------------------------------- synchronisation

@Composable
private fun SyncPage(m: AppModel) {
    val c = m.store.cloud
    val p = m.prefs
    val f = m.cloudForm
    if (c.configured && f == null) {
        Card {
            when {
                c.error.isNotEmpty() -> Text(c.error, color = Ui.Error, style = Typo.body)
                c.loading -> Muted("Connexion…")
                c.connected -> StatusDot(Ui.Ok, "Connectée : tes séances se synchronisent")
                else -> StatusDot(Ui.Warn, "Hors ligne : tes changements partiront au retour du réseau")
            }
            Gap(Space.s16)
            Muted("Base : ${p.cloudDb}")
            Muted("Code : ${p.cloudKey?.take(4)}…${p.cloudKey?.takeLast(4)}")
            Gap(Space.s16)
            SecondaryButton("Copier le lien pour un autre appareil", { m.copy(m.syncLink()) }, Modifier.fillMaxWidth())
            Gap(Space.s8)
            Line {
                TextAction("Modifier", { m.cloudForm = "https://${p.cloudDb}" to (p.cloudKey ?: "") })
                Box(Modifier.weight(1f))
                TextAction("Déconnecter", m::unlinkSync, color = Ui.Ink2)
            }
            Gap(Space.s8)
            Muted("Le lien contient ton code de synchro : il donne accès à tes séances. Ne l'envoie qu'à toi-même.")
        }
        return
    }
    val v = f ?: ("" to "")
    Card {
        Muted("Pour retrouver tes séances sur tous tes appareils (ce téléphone et le site sur PC), avec ta base Firebase Realtime Database. Rien n'est écrit dans le code de l'appli : ces infos restent sur ce téléphone.")
        Gap(Space.s16)
        val ctx = LocalContext.current
        SecondaryButton("Coller le lien copié depuis le site", {
            val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            val t = cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() ?: ""
            if (!m.pasteSyncLink(t)) m.showToast("Pas de lien de synchro dans le presse-papier")
        }, Modifier.fillMaxWidth())
        Label("URL de la base", Modifier.padding(top = Space.s24, bottom = Space.s8))
        Field(v.first, { m.cloudForm = it to v.second }, Modifier.fillMaxWidth(), placeholder = "https://mon-projet-default-rtdb.europe-west1.firebasedatabase.app", keyboard = KeyboardType.Uri)
        Label("Code de synchro", Modifier.padding(top = Space.s16, bottom = Space.s8))
        Line {
            Field(v.second, { m.cloudForm = v.first to it }, Modifier.weight(1f), placeholder = "20 caractères minimum")
            SecondaryButton("Générer", { m.cloudForm = v.first to app.seances.data.Cloud.newSyncCode() })
        }
        Muted("Le même code sur tous tes appareils.", Modifier.padding(top = Space.s8))
        Gap(Space.s16)
        Line {
            if (c.configured) TextAction("Annuler", { m.cloudForm = null })
            Box(Modifier.weight(1f))
            PrimaryButton("Connecter", m::saveSync)
        }
    }
}

// ---------------------------------------------------------------- export et sauvegarde

@Composable
private fun ExportPage(m: AppModel) {
    val ctx = LocalContext.current
    var pendingText by remember { mutableStateOf("") }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(pendingText.toByteArray(Charsets.UTF_8)) } }
            .onSuccess { m.showToast("Fichier enregistré") }.onFailure { m.showToast("Enregistrement impossible : ${it.message}") }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()?.let(m::restore)
    }
    val nDone = doneSessions(m.sessions).size
    Card {
        Text("Historique", color = Ui.Ink, style = Typo.title)
        Muted("$nDone séance(s) terminée(s), pour une IA ou un tableur.")
        Gap(Space.s16)
        SecondaryButton("Copier JSON", { m.copy(historyExport(m.sessions)) }, Modifier.fillMaxWidth(), enabled = nDone > 0)
        Gap(Space.s8)
        Line {
            SecondaryButton("Fichier JSON", { pendingText = historyExport(m.sessions); save.launch("historique-seances-${today()}.json") }, Modifier.weight(1f), enabled = nDone > 0)
            SecondaryButton("CSV (Excel)", { pendingText = historyCsv(m.sessions); save.launch("historique-seances-${today()}.csv") }, Modifier.weight(1f), enabled = nDone > 0)
        }
    }
    Card {
        Text("Sauvegarde complète", color = Ui.Ink, style = Typo.title)
        Muted(if (m.store.cloud.configured) "Tes séances sont sur ce téléphone et dans ta base Firebase." else "Sans synchro, tes séances sont uniquement sur ce téléphone : fais des sauvegardes.")
        Gap(Space.s16)
        Line {
            SecondaryButton("Sauvegarder", { m.store.flushAll(); pendingText = backupJson(m.sessions); save.launch("sauvegarde-seances-${today()}.json") }, Modifier.weight(1f))
            TextAction("Restaurer…", { restore.launch(arrayOf("application/json", "*/*")) })
        }
    }
}

