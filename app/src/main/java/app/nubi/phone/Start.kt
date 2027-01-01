package app.nubi.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

// Starting an agent. Only reached when the PC says `can.start`.

@Composable
fun NewTask(store: Store, back: () -> Unit, started: (Int) -> Unit) {
    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    var who by rememberSaveable { mutableStateOf(Provider.CLAUDE) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val activity = LocalContext.current as MainActivity
    val place = store.folders.find { it.id == folder } ?: store.folders.firstOrNull()
    val ready = store.canStart && store.pc != Pc.OFFLINE
    Sheet({ Top("New task", back, store.name) }, {
        Box(Modifier.padding(16.dp)) {
            Pill(if (!ready) store.silent ?: "Starting agents is off at the PC" else "Start ${proof()}", Look.MAIN, if (ready) proofIcon() else null, ready && !busy && place != null && store.task.isNotBlank()) {
                busy = true
                scope.launch {
                    try { if (activity.isOwner("Start ${who.title} in ${place!!.name}")) store.begin(place.id, who, store.task.trim())?.let(started) } finally { busy = false }
                }
            }
        }
    }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 10.dp)) {
            Field(store.task, { store.task = it }, "What should it do?", Modifier.fillMaxWidth().background(Ink.tile, RoundedCornerShape(20.dp)).padding(18.dp), lines = 10, min = 4)
            Heading("Folder")
            if (place == null) Words("The PC offers no folder yet. Add one there: Connections, then Phone, then Folders.", modifier = Modifier.padding(horizontal = 4.dp), color = Ink.quiet)
            else if (!choosing) FolderRow(place, false) { choosing = store.folders.size > 1 }
            else store.folders.forEach { FolderRow(it, it == place) { folder = it.id; choosing = false } }
            Heading("Who does it")
            Choose(Provider.entries.map { it.title }, who.ordinal) { who = Provider.entries[it] }
            store.limits.find { it.provider == who }?.fullest?.takeIf { it.low }?.let { Small("${who.title} has used ${it.used.roundToInt()}% of ${it.name.lowercase()}.", warn = true) }
        }
    }
}

@Composable
private fun FolderRow(folder: Shown.Folder, on: Boolean, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 60.dp).padding(8.dp, 9.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Sign(Icons.folder)
        Column(Modifier.weight(1f)) {
            Words(folder.name, lines = 1)
            Words(folder.path, 15, color = Ink.quiet, lines = 1)
        }
        if (on) Sign(Icons.check, name = "Chosen")
    }

/** Follows one start until the agent is there. The task is kept until then. */
@Composable
fun Starting(store: Store, id: Int, back: () -> Unit, again: () -> Unit, open: (String) -> Unit) {
    val start = store.starts.find { it.id == id }
    val scope = rememberCoroutineScope()
    val activity = LocalContext.current as MainActivity
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(start?.key) { start?.key?.let { store.task = ""; open(it) } }
    val folder = store.folders.find { it.id == start?.folder }
    val who = if (start?.who == "codex") "Codex" else "Claude"
    fun leave() { scope.launch { store.forgetStart(id) } }
    Sheet(foot = {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
            when (start?.state) {
                "failed" -> { Pill("Try again", Look.MAIN) { leave(); again() }; Pill("Close", Look.PLAIN) { leave(); back() } }
                "trust" -> {
                    Pill("Trust it ${proof()}", Look.MAIN, proofIcon(), !busy) {
                        busy = true
                        scope.launch { try { if (activity.isOwner("Trust ${folder?.name ?: "this folder"}")) store.trust(id) } finally { busy = false } }
                    }
                    Pill("Do not start", Look.PLAIN) { leave(); back() }
                }
                else -> Pill("Do not wait here", Look.PLAIN, onClick = back)
            }
        }
    }) {
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(28.dp, 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            when (start?.state) {
                "failed" -> { Say(Mood.ERROR, "$who did not start", start.why); Words("Your task is kept for the next try.", 15, Modifier.padding(top = 10.dp), color = Ink.quiet, center = true) }
                "trust" -> { Say(Mood.NEEDS_YOU, "First time in ${folder?.name ?: "this folder"}", "$who asks if you trust the files in this folder. It can read, change and run them."); Words(folder?.path.orEmpty(), 15, Modifier.padding(top = 26.dp), mono = true, center = true) }
                else -> Say(Mood.THINKING, "Starting $who", "In ${folder?.name ?: "the folder"} on ${store.name}. Your task goes in as soon as it is ready.")
            }
        }
    }
}
