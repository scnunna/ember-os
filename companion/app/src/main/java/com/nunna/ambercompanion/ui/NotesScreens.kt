package com.nunna.ambercompanion.ui

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nunna.ambercompanion.android.*
import com.nunna.ambercompanion.link.LinkPhase
import com.nunna.ambercompanion.protocol.Message
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun DownloadBlock(state: DownloadState, sizeText: String, onDownload: () -> Unit, onDelete: () -> Unit, doneText: String) {
    val ctx = LocalContext.current
    when (val s = state) {
        is DownloadState.Done -> { Text(doneText); OutlinedButton(onClick = onDelete) { Text("Delete") } }
        is DownloadState.Running -> { LinearProgressIndicator(progress = { s.percent / 100f }, Modifier.fillMaxWidth()); Text("Downloading ${s.percent}%") }
        DownloadState.Unpacking -> { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Saving it on your phone...") }
        DownloadState.WaitingApproval -> {
            Text("Waiting for you to approve in Amber Gateway.")
            Button(onClick = { AppGraph.gateway.openApprovals(ctx) }) { Text("Open Amber Gateway") }
        }
        is DownloadState.Failed -> { ErrorText(s.message); Button(onClick = onDownload) { Text("Try again") } }
        DownloadState.Idle -> Button(onClick = onDownload) { Text("Download ($sizeText)") }
    }
}

@Composable
fun ModelCard(id: String = AppGraph.prefs.sttModelId) {
    val scope = rememberCoroutineScope()
    val store = AppGraph.sttStores.getValue(id) // follows the picked model (the card used to keep showing the old one)
    val st by store.state.collectAsState()
    InfoCard("Speech model: ${store.spec.name}") {
        Text("Needed once to turn speech into text. It downloads through Amber Gateway, which shows you the exact address first. After that it works offline.")
        DownloadBlock(st, "${store.spec.downloadMb} MB, from GitHub", { scope.launch { store.download() } }, { store.delete() }, "Ready (uses about ${store.spec.diskMb} MB).")
    }
}

@Composable
fun LlmModelCard(why: String) {
    val scope = rememberCoroutineScope()
    val st by AppGraph.llmModels.state.collectAsState()
    InfoCard("AI model: ${LlmModelSpec.NAME}") {
        Text(why)
        Text("Licence: ${LlmModelSpec.LICENSE}. Size ${LlmModelSpec.SIZE_BYTES / 1_048_576} MB. It downloads through Amber Gateway from Hugging Face (litert-community).", style = MaterialTheme.typography.bodySmall)
        DownloadBlock(st, "${LlmModelSpec.SIZE_BYTES / 1_048_576} MB", { scope.launch { AppGraph.llmModels.download() } }, { AppGraph.llmModels.delete() }, "Ready.")
    }
}

@Composable
fun NotesScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val phase by AppGraph.link.phase.collectAsState()
    val recs by AppGraph.recs.collectAsState()
    val jobs by AppGraph.recJobs.collectAsState()
    val notes by AppGraph.notes.notes.collectAsState()
    val connected = phase == LinkPhase.CONNECTED
    val df = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    LaunchedEffect(connected) { if (connected) AppGraph.link.send(Message.RecsReq) }

    Page("Meeting notes", onBack) {
        MeetingLangsCard()
        if (AppGraph.prefs.meetingLangs.value.none { AppGraph.multi.hasLang(it) }) ModelCard()
        InfoCard("Recordings on the watch") {
            if (!connected) Text("Connect your watch to see its recordings.")
            else if (recs.isEmpty()) Text("No recordings yet.")
            recs.forEach { r ->
                val j = jobs[r.n]
                val saved = notes.any { it.id == r.n }
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(r.n, style = MaterialTheme.typography.titleSmall)
                    Text("${r.s / 1024} KB, ${r.marks.size} bookmark${if (r.marks.size == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall)
                    if (j != null && !j.done && j.error == null) {
                        Text(j.stage + if (j.percent > 0) " ${j.percent}%" else "")
                        LinearProgressIndicator(progress = { j.percent / 100f }, Modifier.fillMaxWidth())
                    }
                    ErrorText(j?.error)
                    val busy = j != null && !j.done && j.error == null
                    Button(enabled = connected && !busy, onClick = { AppGraph.processRecording(r) }) {
                        Text(if (saved) "Make the note again" else "Download and make notes")
                    }
                }
                HorizontalDivider()
            }
            OutlinedButton(enabled = connected, onClick = { AppGraph.link.send(Message.RecsReq) }) { Text("Refresh list") }
        }
        InfoCard("Saved notes") {
            if (notes.isEmpty()) Text("Nothing saved yet.")
            notes.forEach { n ->
                Column(Modifier.fillMaxWidth().clickable { onOpen(n.id) }.padding(vertical = 4.dp)) {
                    Text(n.title, style = MaterialTheme.typography.titleSmall)
                    Text(df.format(Date(n.createdMs)) + "  -  " + n.engine, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun NoteScreen(id: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val notes by AppGraph.notes.notes.collectAsState()
    val note = notes.firstOrNull { it.id == id }
    val phase by AppGraph.link.phase.collectAsState()
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    var askAmber by remember { mutableStateOf(false) }
    if (note == null) { Page("Note", onBack) { Text("This note is gone.") }; return }

    Page(note.title, onBack, scroll = false) {
        LazyColumn(Modifier.weight(1f), state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Summary (${note.engine})", style = MaterialTheme.typography.titleMedium)
                    Text(note.summary.ifBlank { "No summary." })
                    Text("Action items", style = MaterialTheme.typography.titleMedium)
                    if (note.actions.isEmpty()) Text("None found.")
                    note.actions.forEach { Text("- $it") }
                    if (note.marks.isNotEmpty()) {
                        Text("Bookmarks (tap to jump)", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            note.marks.forEach { m ->
                                AssistChip(onClick = { scope.launch { list.animateScrollToItem(1 + note.segmentForMark(m)) } }, label = { Text(clock(m)) })
                            }
                        }
                    }
                    Text("Transcript", style = MaterialTheme.typography.titleMedium)
                }
            }
            itemsIndexed(note.segments) { _, s ->
                Row(verticalAlignment = Alignment.Top) {
                    Text(clock(s.startMs), style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(48.dp))
                    Text(s.text)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, note.title).putExtra(Intent.EXTRA_TEXT, note.shareText())
                ctx.startActivity(Intent.createChooser(i, "Share note").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }) { Text("Share") }
            Button(onClick = { askAmber = true }) { Text("Send to Amber") }
            Button(enabled = phase == LinkPhase.CONNECTED, onClick = { AppGraph.sendNote(note) }) { Text(if (note.sentToWatch) "Send again" else "Send to watch") }
            OutlinedButton(onClick = { confirmDelete = true }) { Text("Delete") }
        }
    }
    if (askAmber) SendToAmberDialog(note.title, note.segments.joinToString("\n") { it.text }) { askAmber = false }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete this note?") },
        text = { Text("The recording file on the phone is kept; only the note is removed.") },
        confirmButton = { TextButton(onClick = { AppGraph.notes.delete(note.id); confirmDelete = false; onBack() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

private fun clock(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}


/** Amber Do with a recording: say what to do with this transcript; Amber plans it, you confirm on the watch ("yes") or in Life OS. */
@Composable
private fun SendToAmberDialog(title: String, transcript: String, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var instruction by remember { mutableStateOf("") }
    var state by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    val tooLong = transcript.length > com.nunna.ambercompanion.link.MAX_MATERIAL
    AlertDialog(
        onDismissRequest = { if (!sending) onClose() },
        title = { Text("Send to Amber") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("What should Amber do with \"$title\"? For example: save the decisions as notes under FIQ GXO and make tasks for my action items.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = instruction, onValueChange = { instruction = it.take(4000) }, label = { Text("Tell Amber (or use the keyboard mic)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                if (transcript.isBlank()) Text("This note has no transcript yet.", color = MaterialTheme.colorScheme.error)
                if (tooLong) Text("Long recording: only the first ${com.nunna.ambercompanion.link.MAX_MATERIAL / 1000}k characters are sent.", style = MaterialTheme.typography.bodySmall)
                Text("Amber shows a plan first (on the watch and in Life OS > Amber). Nothing is saved until you say yes or tap Confirm.", style = MaterialTheme.typography.bodySmall)
                state?.let { Text(it) }
            }
        },
        confirmButton = {
            TextButton(enabled = !sending && instruction.isNotBlank() && transcript.isNotBlank(), onClick = {
                sending = true; state = "Sending..."
                scope.launch {
                    val ok = AppGraph.amber.submitMaterial(instruction, title, transcript)
                    sending = false
                    state = if (ok) "Sent. Amber's plan will appear on your watch and in Life OS > Amber." else "Could not reach Life OS. Check Amber Gateway (Life OS link) and try again."
                    if (ok) instruction = ""
                }
            }) { Text("Send") }
        },
        dismissButton = { TextButton(enabled = !sending, onClick = onClose) { Text("Close") } },
    )
}
