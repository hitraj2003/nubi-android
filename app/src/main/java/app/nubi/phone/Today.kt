package app.nubi.phone

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

@Composable
fun TodayPage(store: Store) {
    val context = LocalContext.current
    val now = ticking(30_000)
    TabPage({ Head(store, day(context, now, "EEEE"), day(context, now, "dMMMM")) }) {
        val hub = hub()
        val finished = store.parts?.today?.finished ?: store.saved.day?.finished
        if (finished == null) Empty("Your day shows up when the PC is back.") else {
            Heading(if (store.pc == Pc.OFFLINE) "The last your PC told" else "Your day so far")
            Goes(Icons.words, when (finished) { 0 -> "Nothing finished yet"; 1 -> "One thing finished"; else -> "$finished things finished" }, "Write the summary for others") { hub.go("daily") }
        }
    }
}

@Serializable data class Written(val text: String)

/** The daily summary: choose what it mentions. The person's own Claude or Codex on the PC writes it; a plain list is made on the phone, also without the PC. */
@Composable
fun DailyPage(store: Store) {
    val hub = hub()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val day = store.saved.day
    val away = store.pc == Pc.OFFLINE
    var left by remember { mutableStateOf(emptySet<String>()) }
    var format by remember { mutableStateOf("") }
    var text by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }

    fun write() {
        val lines = day?.lines?.map { it.id }?.filter { it !in left } ?: return
        if (busy) return
        busy = true
        scope.launch { try { store.fetch<Written>("daily-write") { put("format", format); putJsonArray("lines") { lines.forEach { add(it) } } }?.let { text = it.text } } finally { busy = false } }
    }
    // Also when the PC only answers after the page is open.
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(away) { failed = false; store.readDay(); failed = store.pc != Pc.OFFLINE && store.saved.day == null }
    LaunchedEffect(day?.formats) { if (format.isEmpty()) format = day?.formats?.firstOrNull().orEmpty() }

    Scrolls("Daily summary", foot = {
        val now = day
        val written = text
        if (now != null) Foot {
            if (written != null) {
                Pill("Share", Look.MAIN, Icons.share, !busy) { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, written), null)) }
                Pill("Copy", icon = Icons.copy, enabled = !busy) { hub.copy(written) }
                Pill("Change what it mentions", Look.PLAIN, enabled = !busy) { text = null }
            } else {
                val some = now.lines.any { it.id !in left }
                Words(if (away) "${store.silent}. A list can be made without it." else if (busy) "Your PC is writing. This can take a minute." else "Your own Claude or Codex on the PC writes it.", 15, color = Ink.quiet, center = true)
                if (!away) Pill(if (busy) "Writing" else "Write it", Look.MAIN, enabled = !busy && some) { write() }
                Pill("Make a list", if (away) Look.MAIN else Look.PLAIN, enabled = !busy && some) { text = now.list(left) }
            }
        }
    }) {
        val now = day
        if (now == null) {
            if (!failed && (!away || store.trying)) Waits() else {
                Empty(store.silent?.plus(".") ?: "The day could not be read.")
                Pill("Try again") { store.retry() }
            }
            return@Scrolls
        }
        if (now.formats.size > 1 && !away) Box {
            Entry(Icons.rule, format, "Format", enabled = !busy, end = { Sign(Icons.down, 18.dp, Ink.quiet) }) { choosing = true }
            DropdownMenu(choosing, { choosing = false }) { now.formats.forEach { DropdownMenuItem({ Words(it, bold = it == format) }, { choosing = false; format = it; if (text != null) write() }) } }
        }
        val written = text
        if (written != null) SelectionContainer { Words(written, modifier = Modifier.padding(8.dp).alpha(if (busy) 0.5f else 1f)) }
        else {
            Words(if (now.lines.isEmpty()) "Nothing finished yet" else "What should it mention?", 26, Modifier.padding(8.dp, 8.dp, 8.dp, 0.dp), bold = true)
            Small("From your agents and commits on ${store.name}, read ${clock(now.read.toDouble())}.")
            now.lines.forEach { line ->
                val on = line.id !in left
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).toggleable(on, !busy, Role.Checkbox) { left = if (on) left + line.id else left - line.id }.heightIn(min = 60.dp).padding(8.dp, 9.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Sign(if (on) Icons.boxOn else Icons.box)
                    Words(line.text)
                }
            }
        }
    }
}
