package app.nubi.phone

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

// The same rules, memory and skills on every PC. The messages are still a draft, see docs/phone-messages.md.

@Composable
fun SyncPage(store: Store) = Scrolls("Same files everywhere") {
    val hub = hub()
    val sync = store.parts?.sync ?: return@Scrolls Empty("This shows up when the PC is back.")
    val bad = sync.state == "signin" || sync.state == "offline"
    val needs = sync.joins.size + sync.clashes.size
    Sign(if (bad) Icons.warn else Icons.sync, 40.dp, if (bad) Ink.warn else Ink.text, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 20.dp))
    Words(if (bad) "Not up to date" else if (needs == 1) "One thing needs you" else if (needs > 1) "$needs things need you" else if (sync.state == "working") "Bringing them together" else "All your PCs match", 28, Modifier.fillMaxWidth().padding(top = 12.dp), bold = true, center = true)
    Words(if (sync.state == "signin") "${store.name} has to sign in to GitHub again. Do that at the PC." else "Last change ${clock(sync.changed_ms)}", modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 16.dp), color = Ink.quiet, center = true)
    @Composable
    fun card(title: String, text: String, onClick: () -> Unit) = Card(22.dp, onClick) { Column(Modifier.padding(18.dp), Arrangement.spacedBy(6.dp)) { Words(title, 15, bold = true); Words(text, 20, bold = true) } }
    Column(Modifier.needs(store), Arrangement.spacedBy(8.dp)) {
        sync.joins.forEach { card(it.name, "Wants to join your PCs") { hub.go("join", it.id, store.id) } }
        sync.clashes.forEach { card(it.name, "Changed on two PCs. Which one is right?") { hub.go("clash", it.id, store.id) } }
    }
    Heading("PCs")
    sync.pcs.forEach { pc -> Entry(Icons.pc, pc.name, when (pc.state) { "ok" -> "Up to date"; "signin" -> "Waits for a sign-in"; "working" -> "Working"; else -> "Offline" } + (pc.seen_ms?.let { ", ${clock(it)}" } ?: "")) }
    Heading("What is the same")
    Column(Modifier.needs(store)) {
        Goes(Icons.rule, "Rules", if (sync.rules == 1) "One file" else "${sync.rules} files") { hub.go("files", "rules", store.id) }
        Goes(Icons.words, "Memory", "${sync.notes} notes from ${sync.projects} projects") { hub.go("files", "memory", store.id) }
        Goes(Icons.skill, "Skills", "${sync.skills} of your own") { hub.go("files", "skills", store.id) }
    }
    Small("Kept in your own GitHub, encrypted. GitHub cannot read it. Passwords and sign-ins are never included.")
}

@Composable
fun SyncFiles(store: Store, kind: String) = Scrolls(kind.replaceFirstChar(Char::uppercase)) {
    val hub = hub()
    var files by remember { mutableStateOf<List<SyncFile>?>(null) }
    LaunchedEffect(Unit) { files = store.fetch<List<SyncFile>>("sync-files") { put("kind", kind) }.orEmpty() }
    val all = files ?: return@Scrolls Waits()
    all.forEach { Goes(Icons.rule, it.name, listOfNotNull(it.project, clock(it.changed_ms)).joinToString()) { hub.go("file", "${it.id}/${it.name}", store.id) } }
    if (all.isEmpty()) Empty("Nothing here yet.")
}

@Serializable private data class FileText(val text: String, val version: Int)

@Composable
fun SyncText(store: Store, id: String, name: String) {
    val hub = hub()
    val scope = rememberCoroutineScope()
    val activity = LocalActivity.current as MainActivity
    var was by remember { mutableStateOf<FileText?>(null) }
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(true) }
    val may = store.can?.rules == true
    LaunchedEffect(Unit) { was = store.fetch<FileText>("sync-file") { put("file", id) }; text = was?.text.orEmpty(); busy = false }
    val before = was
    Scrolls(name, foot = {
        if (may && before != null) Foot {
            Pill("Save ${proof()}", Look.MAIN, proofIcon(), !busy && text != before.text && store.silent == null) {
                busy = true
                val now = text
                scope.launch {
                    try { if (activity.isOwner("Change $name on all your PCs") && store.act("sync-save") { put("file", id); put("text", now); put("version", before.version) }) { hub.said = "Saved"; hub.back() } } finally { busy = false }
                }
            }
        }
    }) {
        if (before == null) return@Scrolls if (busy) Waits() else Empty("The file could not be read.")
        val box = Modifier.fillMaxWidth().background(Ink.row, RoundedCornerShape(20.dp)).padding(18.dp)
        // Under 256 KiB with everything around it: the PC takes no longer message.
        if (may) Field(text, { text = it }, "The file is empty", box, lines = Int.MAX_VALUE, min = 14, mono = true, most = 100_000) else SelectionContainer { Words(text, 15, box, mono = true) }
        Small(if (may) "Goes to all your PCs. New Claude and Codex sessions follow it from then on." else "Changing from the phone is turned off at the PC: Connections, then Phone.")
    }
}

@Composable
fun ClashPage(store: Store, id: String) {
    val hub = hub()
    val scope = rememberCoroutineScope()
    val clash = store.parts?.sync?.clashes?.find { it.id == id } ?: return Scrolls("Changed on two PCs") { Empty("This is settled.") }
    // The number of the version; the one after the last is "both".
    var use by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    Scrolls(clash.name, foot = {
        Foot {
            Pill("Use this on all PCs", Look.MAIN, enabled = !busy && store.silent == null) {
                busy = true
                scope.launch { try { if (store.act("sync-choose") { put("clash", id); if (use == clash.versions.size) put("use", "both") else put("use", use) }) hub.back() } finally { busy = false } }
            }
        }
    }) {
        Words("Which one is right?", 26, Modifier.padding(8.dp), bold = true)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            (clash.versions + Sync.Version("Keep both")).forEachIndexed { n, one ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (n == use) Ink.tile else Ink.row).selectable(n == use, role = Role.RadioButton) { use = n }.padding(18.dp), Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Words(one.pc, modifier = Modifier.weight(1f), bold = true)
                        if (one.changed_ms > 0) Words(clock(one.changed_ms), 15, color = Ink.quiet)
                        Sign(if (n == use) Icons.check else Icons.ring)
                    }
                    if (one.text.isNotEmpty()) Words(one.text, 14, mono = true)
                }
            }
        }
        Small("Only the lines that differ are shown.")
    }
}

@Composable
fun JoinPage(store: Store, id: String) {
    val hub = hub()
    val scope = rememberCoroutineScope()
    val activity = LocalActivity.current as MainActivity
    val join = store.parts?.sync?.joins?.find { it.id == id } ?: return Scrolls("New PC") { Empty("This is settled.") }
    var busy by remember { mutableStateOf(false) }
    fun answer(yes: Boolean) {
        busy = true
        scope.launch { try { if ((!yes || activity.isOwner("Let ${join.name} join your PCs")) && store.act("sync-join") { put("join", id); put("yes", yes) }) hub.back() } finally { busy = false } }
    }
    Full(store, Mood.NEEDS_YOU, "Is this your PC?", "${join.name} wants to join. Look at its screen: it must show the same code.", join.code, "It then gets your rules, memory and skills.") {
        Pill("The codes match", Look.MAIN, proofIcon(), !busy && store.silent == null) { answer(true) }
        Pill("Not the same, refuse", Look.PLAIN, enabled = !busy && store.silent == null) { answer(false) }
    }
}
