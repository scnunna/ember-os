package com.nunna.ambercompanion.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nunna.ambercompanion.android.*
import kotlinx.coroutines.launch

/** The languages offered for meetings: each has a pack (en/fr/es share one). */
val MEETING_LANGS = listOf("en", "hi", "te", "pa", "gu", "fr", "es")

private fun stateText(s: PackState) = when (s) {
    PackState.Missing -> "Not on the phone. Copy it over USB from the laptop."
    PackState.Checking -> "Checking the files..."
    PackState.Ready -> "Ready (checked)."
    is PackState.Bad -> s.message
}

/** Settings: which language packs are on the phone, check them, and edit each language's word list. */
@Composable
fun SpeechPacksCard() {
    val scope = rememberCoroutineScope()
    var words by remember { mutableStateOf<String?>(null) }
    var testOut by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    InfoCard("Speech languages") {
        Text("Telugu, Hindi, Punjabi and Gujarati use AI4Bharat's models (converted on your laptop from the official files). English, French, Spanish and German share one NVIDIA model. They come over USB, then this app checks every file before using them. Everything runs offline.", style = MaterialTheme.typography.bodySmall)
        SpeechPacks.all.forEach { p ->
            val store = AppGraph.packs.getValue(p.id)
            val st by store.state.collectAsState()
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${p.name} (about ${p.diskMb} MB)", style = MaterialTheme.typography.titleSmall)
                Text(stateText(st), style = MaterialTheme.typography.bodySmall, color = if (st is PackState.Bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                testOut[p.id]?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = st != PackState.Checking, onClick = { store.refresh(); scope.launch { store.verify() } }) { Text("Check files") }
                    if (st == PackState.Ready) OutlinedButton(onClick = {
                        testOut = testOut + (p.id to "Testing...")
                        scope.launch {
                            val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                runCatching { AppGraph.multi.selfTest(if (p == SpeechPacks.EU) com.nunna.ambercompanion.protocol.LangPick.EU else p.langs[0]) }
                            }
                            r.exceptionOrNull()?.let { e -> runCatching { com.nunna.ambercompanion.crashLog.record("CAUGHT", e) } }
                            testOut = testOut + (p.id to r.fold({ "${it.first}  (${"%.1f".format(it.second)} s)" }, { userMessage(it.message, Errors.STT_FAIL) }))
                        }
                    }) { Text("Test") }
                    p.langs.filter { it != "de" }.forEach { l -> TextButton(onClick = { words = l }) { Text("Words: ${Languages.name(l)}") } }
                }
            }
            HorizontalDivider()
        }
    }
    words?.let { WordsDialog(it) { words = null } }
}

/** Meeting notes: which languages people speak, so mixed meetings are split between the right models. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeetingLangsCard() {
    val langs by AppGraph.prefs.meetingLangs.collectAsState()
    InfoCard("Languages in my meetings") {
        Text("Pick every language people may speak. The phone works out who speaks which, piece by piece. Fewer languages = faster and more accurate.", style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MEETING_LANGS.forEach { l ->
                val on = l in langs
                val have = AppGraph.multi.hasLang(l)
                FilterChip(selected = on, onClick = {
                    val next = if (on) langs - l else langs + l
                    if (next.isNotEmpty()) AppGraph.prefs.setMeetingLangs(next)
                }, label = { Text(Languages.name(l) + if (have) "" else " (no pack)") })
            }
        }
        if (langs.none { AppGraph.multi.hasLang(it) }) Text("None of these packs is on the phone yet, so Whisper is used (weak for Indian languages). See Settings > Speech languages.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

/** Words the model should listen for: names, slang, company and project names. */
@Composable
private fun WordsDialog(lang: String, onClose: () -> Unit) {
    val v = AppGraph.vocab
    val (ver, starter) = remember(lang) { v.starter(lang) }
    var text by remember(lang) { mutableStateOf(v.personal(lang).joinToString("\n")) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Words: ${Languages.name(lang)}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("One word or short phrase per line: names of people, companies, projects, slang. Write them the way they are written in ${Languages.name(lang)} (for example Telugu words in Telugu letters).", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = text, onValueChange = { text = it.take(8000) }, label = { Text("My words") }, minLines = 5, modifier = Modifier.fillMaxWidth())
                Text("Built-in everyday words: ${starter.size} (list version $ver). Updates arrive with the language packs.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { v.setPersonal(lang, text.lines()); AppGraph.multi.unload(); onClose() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
