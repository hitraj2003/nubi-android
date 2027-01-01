package app.nubi.phone

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.put

/** All agents of all PCs. */
@Composable
fun AgentsList(store: Store) {
    val hub = hub()
    val several = hub.pcs.size > 1
    fun all(pick: (Store) -> List<Agent>) = hub.pcs.flatMap { pc -> pick(pc).map { pc to it } }.sortedByDescending { it.second.since }
    val waiting = all { it.waiting }
    val working = all { it.with(Agent.State.WORKING) }
    val finished = all { it.with(Agent.State.FINISHED) }
    val none = hub.pcs.all { it.agents.isEmpty() }
    val away = store.pc == Pc.OFFLINE
    TabPage({
        Head(store, if (none) if (away) "Agents" else "No agents yet" else if (waiting.isEmpty()) if (away) "Agents" else "Nothing needs you" else if (waiting.size == 1) "One needs you" else "${waiting.size} need you",
            if (none) "" else "${working.size} working, ${finished.size} finished") { if (store.canStart && !away) IconButton(Icons.plus, "New task", fill = Ink.tile) { hub.go("new") } }
    }) {
        if (none && !away) {
            Words("Start Claude Code or Codex on the PC", 22, Modifier.fillMaxWidth().padding(top = 30.dp), bold = true, center = true)
            Words("It shows up here by itself.", modifier = Modifier.fillMaxWidth().padding(top = 6.dp), color = Ink.quiet, center = true)
        }
        if (waiting.isNotEmpty()) {
            Heading("Needs you")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { waiting.forEach { (pc, it) -> NeedCard(it, if (several) pc.name else "") { hub.go("agent", it.id, pc.id) } } }
        }
        if (!away) store.starts.filter { it.state != "running" }.forEach { start ->
            val who = if (start.who == "codex") "Codex" else "Claude"
            Goes(if (start.state == "starting") Icons.timer else Icons.warn, when (start.state) { "failed" -> "$who did not start"; "trust" -> "$who asks if you trust a folder"; else -> "Starting $who" }, store.folders.find { it.id == start.folder }?.name.orEmpty(), start.state != "starting") { hub.go("start", "${start.id}") }
        }
        Group("Working", working, several)
        Group("Finished", finished, several)
        store.limits.filter { it.fullest != null }.maxByOrNull { it.fullest!!.used }?.let { limit ->
            val most = limit.fullest!!
            Heading("Limits")
            Goes(if (most.low) Icons.warn else Icons.bars, "${limit.provider.title}, ${most.used.roundToInt()}% used", listOfNotNull(most.name, back(most, System.currentTimeMillis())).joinToString(". "), most.low) { hub.go("limits") }
        }
        if (store.can?.start == false) Small("Starting agents from the phone is off. Turn it on at the PC: Connections, then Phone.", Modifier.padding(top = 20.dp))
    }
}

@Composable
private fun Group(title: String, agents: List<kotlin.Pair<Store, Agent>>, several: Boolean) {
    val hub = hub()
    if (agents.isEmpty()) return
    Heading(title)
    agents.forEach { (pc, agent) ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { hub.go("agent", agent.id, pc.id) }.heightIn(min = 60.dp).padding(8.dp, 10.dp), Arrangement.spacedBy(14.dp)) {
            Logo(agent.provider, Modifier.padding(top = 2.dp))
            Column(Modifier.weight(1f)) {
                Words(agent.name, bold = true, lines = 1)
                if (several) Words(pc.name, 15, color = Ink.quiet, lines = 1)
                Words(agent.now, 15, color = Ink.quiet, lines = 2)
            }
            Words(ago(agent.since), 14, color = Ink.quiet)
        }
    }
}

@Composable
fun AgentPage(store: Store, id: String, back: () -> Unit, chat: () -> Unit) {
    val agent = store.agent(id)
    when {
        agent == null -> Sheet({ Top("Agent", back) }) { Words(if (store.pc == Pc.OFFLINE) store.silent ?: "" else "This agent has ended", modifier = Modifier.fillMaxWidth().padding(20.dp, 60.dp), color = Ink.quiet, center = true) }
        agent.state == Agent.State.PERMISSION -> key(agent.request) { Permission(store, agent, back) }
        else -> OneAgent(store, agent, back, chat)
    }
}

@Composable
private fun OneAgent(store: Store, agent: Agent, back: () -> Unit, chat: () -> Unit) = Sheet(
    top = {
        val state = if (agent.needsYou) "Needs you" else if (agent.state == Agent.State.WORKING) "Working for ${ago(agent.since)}" else "Finished"
        Top(agent.name, back, state, agent.needsYou) { if (agent.state == Agent.State.WORKING && store.can?.stop == true) Stop(store, agent) else Logo(agent.provider) }
    },
    foot = { Tell(store, agent, if (agent.state == Agent.State.WORKING) "Add a next task" else "Give it a new task") },
) {
    // Turned round: it opens at the newest part and stays there.
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState(), reverseScrolling = true).padding(20.dp, 16.dp), Arrangement.spacedBy(18.dp)) {
        if (agent.asked.isNotEmpty()) Mine(agent.asked)
        if (agent.did.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            agent.did.forEach { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Sign(Icons.check, 18.dp, Ink.quiet, modifier = Modifier.padding(top = 1.dp)); Words(it, 15, color = Ink.quiet) } }
        }
        when (agent.state) {
            Agent.State.QUESTION -> {
                Column(Modifier.needs(store)) { key(agent.request) { Questions(store, agent) } }
                agent.ends?.let { Words("After ${clock(it.toDouble())} the terminal on the PC asks instead.", 15, color = Ink.quiet) }
            }
            Agent.State.TERMINAL -> {
                Words(agent.now, 20, bold = true)
                Words("It asks this in its terminal. Answer it on the PC.", 15, color = Ink.warn)
            }
            Agent.State.WORKING -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { Ghost(Mood.WORKING, 40.dp, body = Body.NONE); Words(agent.now, 15, bold = true) }
            else -> SelectionContainer { Words(agent.now, 20, bold = true) }
        }
        agent.error?.let { Words(it, 15, color = Ink.warn) }
        if (agent.next.isNotEmpty()) NextTasks(store, agent)
        if (agent.hasChat) Pill("Open the full chat", icon = Icons.chat, onClick = chat)
    }
}

@Composable
private fun Stop(store: Store, agent: Agent) {
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    TextButton({ asking = true }, enabled = store.silent == null) { Words("Stop", bold = true) }
    if (asking) Sure("Stop ${agent.name}?", "It stops in the middle of its work. What it already changed stays.", "Stop it", "Keep working", { asking = false }) { scope.launch { store.act("stop") { put("key", agent.id) } } }
}

@Composable
private fun Tell(store: Store, agent: Agent, hint: String) {
    if (agent.canType && !agent.needsYou) Reply(hint, store.silent, Modifier.padding(16.dp, 8.dp)) { store.say(it, agent.id) }
}

@Composable
private fun NextTasks(store: Store, agent: Agent) = Column {
    val scope = rememberCoroutineScope()
    Words("Next tasks", 15, bold = true, color = Ink.quiet)
    agent.next.forEach { job ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Words(job.text, modifier = Modifier.weight(1f))
            IconButton(Icons.close, "Remove this task", Ink.quiet, 18.dp) { scope.launch { store.drop(job.id, agent.id) } }
        }
    }
}

/** What the agent asks. One question with one answer goes out with one tap; else everything is chosen first. */
@Composable
private fun Questions(store: Store, agent: Agent) {
    val picked = remember { mutableStateMapOf<String, List<String>>() }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val request = agent.request ?: return
    val oneTap = agent.questions.oneTap
    fun send(answers: Map<String, String>) {
        busy = true
        scope.launch { try { store.answer(request, answers) } finally { busy = false } }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        agent.questions.forEach { question ->
            Words(question.question, 22, Modifier.padding(top = 8.dp, bottom = 4.dp), bold = true)
            question.options.forEach { option ->
                val now = picked[question.question].orEmpty()
                val on = option.label in now
                Card(18.dp, {
                    if (oneTap) send(mapOf(question.question to option.label))
                    else picked[question.question] = if (!question.multiSelect) listOf(option.label) else if (on) now - option.label else now + option.label
                }, Modifier.semantics { selected = on }, !busy) {
                    Row(Modifier.heightIn(min = 56.dp).padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Words(option.label, bold = true)
                            if (option.description.isNotEmpty()) Words(option.description, 15, color = Ink.quiet)
                        }
                        if (on) Sign(Icons.check)
                    }
                }
            }
        }
        if (oneTap) Reply("Or type an answer", store.silent) { store.answer(request, mapOf(agent.questions[0].question to it)) }
        else Pill("Send answers", Look.MAIN, enabled = !busy && agent.questions.all { !picked[it.question].isNullOrEmpty() }) { send(picked.mapValues { it.value.joinToString() }) }
    }
}

@Composable
private fun Permission(store: Store, agent: Agent, back: () -> Unit) {
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val activity = LocalActivity.current as MainActivity
    // The request that was on the screen when it was tapped, even if another one follows.
    val request = agent.request ?: return
    fun decide(how: suspend () -> Unit) {
        busy = true
        scope.launch { try { how() } finally { busy = false } }
    }
    Sheet({ Top(if (agent.tool in listOf("Bash", "PowerShell", "shell")) "Run this command?" else "Allow ${agent.tool}?", back) }, {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
            val silent = store.silent
            val left = ((agent.ends ?: 0) - ticking(1000)).coerceIn(0, Agent.PERMISSION_TIME)
            if (silent != null) Words(silent, 15, color = Ink.warn, center = true)
            else {
                Bar(left.toFloat() / Agent.PERMISSION_TIME, if (left < 20_000) Ink.warn else Ink.act)
                Words(if (left > 0) "Only this once. In ${minutes(left.toDouble())} the terminal on the PC asks instead." else "The terminal on the PC asks for it now.", 15, color = Ink.quiet, center = true)
            }
            if (!store.canAllow) Words("Allowing from the phone is off. Turn it on at the PC: Connections, then Phone.", 15, center = true)
            if (store.canAllow) Pill("Allow ${proof()}", Look.MAIN, proofIcon(), !busy && silent == null) { decide { if (activity.isOwner("Allow this on ${store.name}")) store.allow(request) } }
            Pill("Deny", enabled = !busy && silent == null) { decide { store.deny(request) } }
        }
    }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp, 12.dp), Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Logo(agent.provider)
                Column {
                    Words(agent.name, 20, bold = true)
                    Words("${agent.folder} on ${store.name}", 15, color = Ink.quiet)
                }
            }
            SelectionContainer {
                val round = RoundedCornerShape(18.dp)
                Words(agent.command, modifier = Modifier.fillMaxWidth().background(Ink.from, round).border(1.dp, Ink.edge, round).padding(18.dp), mono = true)
            }
            if (agent.reason.isNotEmpty()) {
                Words("What ${agent.provider.title} says it does", 15, Modifier.padding(top = 8.dp), bold = true, color = Ink.quiet)
                Words(agent.reason)
            }
        }
    }
}

@Composable
fun Chat(store: Store, id: String, back: () -> Unit) {
    val agent = store.agent(id)
    var lines by remember { mutableStateOf(emptyList<Page.Row>()) }
    var older by remember { mutableStateOf<Long?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var wentUp by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun read(before: Long?) {
        try {
            val page = store.chat(id, before)
            // Earlier parts were opened meanwhile: the newest ones must not replace them.
            if (before == null && wentUp) return
            lines = if (before == null) page.lines else page.lines + lines
            older = page.older
            problem = null
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            problem = reason(error)
        }
        loading = false
    }
    // Read again when the agent did something or the line is back, but not while earlier parts are open.
    LaunchedEffect(agent?.mark, store.pc == Pc.OFFLINE) { if (!wentUp) read(null) }

    Sheet({ Top(agent?.name ?: "Chat", back, "Full chat") { if (agent != null) Logo(agent.provider) } }, { if (agent != null) Tell(store, agent, "Message") }) {
        if (loading && lines.isEmpty()) Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = Ink.quiet) }
        // From the bottom up: the newest line is number 0, so the place is kept when earlier ones are added.
        else SelectionContainer {
            LazyColumn(Modifier.fillMaxSize(), reverseLayout = true, contentPadding = PaddingValues(20.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                problem?.let { item { Words(it, 15, color = Ink.warn) } }
                items(lines.asReversed()) { ChatLine(it) }
                if (older != null) item { Pill("Show earlier", enabled = !loading) { wentUp = true; loading = true; scope.launch { read(older) } } }
            }
        }
    }
}

@Composable
private fun ChatLine(line: Page.Row) = when (line.kind) {
    "me" -> Mine(line.text)
    "command" -> Column(Modifier.fillMaxWidth().background(Ink.row, RoundedCornerShape(16.dp)).padding(14.dp), Arrangement.spacedBy(8.dp)) {
        Words(line.text, 14, lines = 12, mono = true)
        if (line.output.isNotEmpty()) Words(line.output, 13, color = if (line.failed) Ink.warn else Ink.quiet, lines = 12, mono = true)
    }
    else -> Words(line.text)
}
