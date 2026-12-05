package com.nunna.ambercompanion.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nunna.ambercompanion.android.AppGraph
import com.nunna.ambercompanion.link.LineStatus
import com.nunna.ambercompanion.link.threadStatuses
import com.nunna.ambercompanion.link.timeLabel
import kotlinx.coroutines.launch

/** The conversation with Amber (voice from the watch shows up here too) plus a typed fallback. Oldest message first. */
@Composable
fun AmberScreen(onBack: () -> Unit) {
    val lines by AppGraph.amber.lines.collectAsState()
    val busy by AppGraph.amber.busy.collectAsState()
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    val dark = isSystemInDarkTheme()
    val status = threadStatuses(lines, busy)
    val now = System.currentTimeMillis()
    Page("Amber", onBack) {
        Text("Tap RECORD to talk to Amber (pause, play it back, then send), or tap Record in the Amber app on the watch, or type below. Your words are turned into text on this phone; only the text goes to Life OS (through Amber Gateway).", style = MaterialTheme.typography.bodyMedium)
        if (lines.isEmpty()) Text("No messages yet.", style = MaterialTheme.typography.bodyLarge)
        lines.forEach { l ->
            val who = if (l.fromAmber) "Amber" else "You"
            val st = status[l.id]
            val whenText = timeLabel(l.atMs, now)
            Card(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$who, $whenText" + (st?.let { ", ${it.label}" } ?: "") + (if (l.error) ", error" else "") + ". ${l.text}" },
                colors = CardDefaults.cardColors(
                    containerColor = if (l.error) MaterialTheme.colorScheme.errorContainer else if (l.fromAmber) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (l.error) MaterialTheme.colorScheme.onErrorContainer else if (l.fromAmber) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("$who  ·  $whenText", style = MaterialTheme.typography.labelLarge)
                    Text(l.text, style = MaterialTheme.typography.bodyLarge)
                    if (st != null) {
                        val col = when (st) {
                            LineStatus.ANSWERED -> if (dark) AmberPalette.DARK_OK else AmberPalette.LIGHT_OK
                            LineStatus.FAILED -> if (dark) AmberPalette.DARK_ERROR else AmberPalette.LIGHT_ERROR
                            else -> if (dark) AmberPalette.DARK_WAIT else AmberPalette.LIGHT_WAIT
                        }
                        Text(st.label, style = MaterialTheme.typography.labelLarge, color = Color(col))
                    }
                }
            }
        }
        var micError by remember { mutableStateOf<String?>(null) }
        ErrorText(micError)
        VoiceControls(listOf("amber" to "to Amber"), enabled = !busy, onSend = { _, audio -> scope.launch { AppGraph.sendVoiceToAmber(audio) } }, onError = { micError = it })
        OutlinedTextField(value = text, onValueChange = { text = it.take(1000) }, label = { Text("Tell Amber something") }, modifier = Modifier.fillMaxWidth())
        Button(enabled = text.isNotBlank() && !busy, onClick = { val t = text; text = ""; scope.launch { AppGraph.amber.submit(t) } }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(if (busy) "Sending..." else "Send", style = MaterialTheme.typography.titleMedium) }
    }
}
