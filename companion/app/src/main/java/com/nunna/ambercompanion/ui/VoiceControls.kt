package com.nunna.ambercompanion.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.nunna.ambercompanion.android.AppGraph
import com.nunna.ambercompanion.android.Errors
import com.nunna.ambercompanion.android.RecState

/** "1:05" for 65 000 ms. */
fun clockText(ms: Long): String { val s = ms / 1000; return "%d:%02d".format(s / 60, s % 60) }

/**
 * Big tap buttons instead of hold-to-speak: RECORD, then PAUSE / RESUME, PLAY (listen back), SEND and DISCARD.
 * [starts] are the RECORD buttons shown when idle as (key, label); [onSend] gets the key of the one that was used
 * plus the whole clip (16 kHz floats). Long messages are fine: the clip keeps growing across pauses (up to 10 minutes).
 */
@Composable
fun VoiceControls(starts: List<Pair<String, String>>, enabled: Boolean, onSend: (key: String, audio: FloatArray) -> Unit, onError: (String?) -> Unit = {}) {
    val ctx = LocalContext.current
    val rec = AppGraph.voice
    val state by rec.state.collectAsState()
    val ms by rec.elapsedMs.collectAsState()
    val playing by rec.playing.collectAsState()
    val limit by rec.limitHit.collectAsState()
    var key by remember { mutableStateOf(starts.firstOrNull()?.first ?: "") }
    var pendingKey by remember { mutableStateOf<String?>(null) }
    fun hasMic() = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    fun begin(k: String) { if (rec.start()) { key = k; onError(null) } else onError(Errors.MIC) }
    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) pendingKey?.let { begin(it) } else onError(Errors.MIC)
        pendingKey = null
    }
    DisposableEffect(Unit) { onDispose { rec.discard() } }   // leaving the screen never leaves the microphone open

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (state == RecState.IDLE) {
            starts.forEach { (k, label) ->
                Button(
                    enabled = enabled, onClick = { if (hasMic()) begin(k) else { pendingKey = k; micPerm.launch(Manifest.permission.RECORD_AUDIO) } },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
                ) { Text("RECORD  ($label)", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
            }
            Text("Tap RECORD, talk as long as you like, then tap SEND. No need to hold anything.", style = MaterialTheme.typography.bodySmall)
        } else {
            val paused = state == RecState.PAUSED
            Text(
                clockText(ms) + if (playing) "   playing..." else if (paused) "   paused" else "   recording...",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.align(Alignment.CenterHorizontally).semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (limit) Text("That is the longest recording (10 minutes). Tap SEND.", style = MaterialTheme.typography.bodySmall)
            Button(
                enabled = !limit, onClick = { if (paused) rec.resume() else rec.pause() },
                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
            ) { Text(if (paused) "RESUME" else "PAUSE", style = MaterialTheme.typography.titleMedium) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    onClick = { if (playing) rec.stopPlayback() else rec.play() },
                    modifier = Modifier.weight(1f).heightIn(min = 72.dp),
                ) { Text(if (playing) "STOP" else "PLAY", style = MaterialTheme.typography.titleMedium) }
                Button(
                    enabled = ms >= 300, onClick = { val a = rec.finish(); onSend(key, a) },
                    modifier = Modifier.weight(1f).heightIn(min = 72.dp),
                ) { Text("SEND", style = MaterialTheme.typography.titleMedium) }
            }
            OutlinedButton(onClick = { rec.discard() }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("DISCARD", style = MaterialTheme.typography.titleMedium) }
        }
    }
}
