package app.nubi.phone

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

enum class Pc { LOCKED, AWAKE, OFFLINE }

/** Everything the screens show of one PC, as the PC sent it. */
class Store(saved: Saved, private val hub: Hub) {
    val id = saved.id
    var saved by mutableStateOf(saved); private set
    private var line: Line? = null
    private var running: Job? = null
    private var reading = false
    private var asked = 0L

    var pc by mutableStateOf(Pc.OFFLINE); private set
    private var shown by mutableStateOf<Shown?>(null)
    /** Null until the PC answered. What was read stays when it goes away. */
    var parts by mutableStateOf<Parts?>(null); private set
    var way by mutableStateOf<Way?>(null); private set
    var agents by mutableStateOf(emptyList<Agent>()); private set
    /** The first try since the app was opened. Only after it is the PC called not connected. */
    var trying by mutableStateOf(false); private set
    /** The PC no longer knows this phone. */
    var refused by mutableStateOf<String?>(null); private set
    /** What was typed for a new agent. Kept until one runs, so nothing is typed twice. */
    var task by mutableStateOf("")
    /** What the open terminal wrote. */
    var terminal by mutableStateOf("")
    /** Pictures already fetched, by "what of". */
    val pictures = mutableStateMapOf<String, ImageBitmap>()

    val name get() = saved.name
    val laptop get() = saved.laptop
    val battery get() = shown?.pc?.battery
    val charging get() = shown?.pc?.charging ?: false
    /** Null until the PC said it, and for an older PC: there allowing works, nothing else. */
    val can get() = shown?.can
    val canAllow get() = can?.allow ?: true
    val canStart get() = can?.start ?: false
    val folders get() = shown?.folders.orEmpty()
    val starts get() = shown?.starts.orEmpty()
    val limits get() = parts?.usage.orEmpty()
    fun has(part: String) = part in saved.parts

    /** What was asked or running when the PC went away is not known any more. */
    val waiting get() = if (pc == Pc.OFFLINE) emptyList() else agents.filter { it.needsYou }
    fun with(state: Agent.State) = if (pc == Pc.OFFLINE && state != Agent.State.FINISHED) emptyList() else agents.filter { it.state == state }
    fun agent(id: String) = agents.find { it.id == id }

    val mood get() = when {
        pc == Pc.OFFLINE -> if (trying) Mood.THINKING else Mood.ASLEEP
        pc == Pc.LOCKED -> Mood.LOCKED
        waiting.isNotEmpty() -> Mood.NEEDS_YOU
        with(Agent.State.WORKING).isNotEmpty() -> Mood.WORKING
        else -> Mood.IDLE
    }

    /** Why nothing can be sent now. */
    val silent get() = when { pc != Pc.OFFLINE -> null; trying -> "Connecting"; hub.internet -> "$name is offline"; else -> "No internet on this phone" }

    /** Changes what the phone keeps about this PC. */
    fun keep(change: (Saved) -> Saved) { saved = change(saved); hub.save() }

    // Connection

    /** Connects, and connects again when the line ends. */
    fun start() {
        if (running != null) return
        trying = true
        running = hub.scope.launch {
            var pause = 1000L
            while (true) {
                var opened: Line? = null
                try {
                    opened = if (hub.demo) Demo(id) else Wire.open(hub.key, id, saved.near, buildJsonObject { put("hello", 1) })
                    line = opened
                    refused = null
                    pause = 1000
                    val watch = launch { while (true) { way = opened.way(); delay(2000) } }
                    try { opened.listen(::take) } finally { watch.cancel() }
                } catch (error: Exception) {
                    ensureActive()
                    if (opened == null && error is Refused) refused = error.message
                } finally {
                    if (line === opened) line = null
                    opened?.close()
                }
                lost()
                if (opened != null) hub.save()
                delay(pause)
                pause = (pause * 2).coerceAtMost(15000)
            }
        }
    }

    private fun lost() {
        pc = Pc.OFFLINE
        trying = false
        way = null
        terminal = ""
    }

    fun stop() {
        running?.cancel()
        running = null
        lost()
    }

    fun retry() { stop(); start() }

    private fun take(news: News) {
        when (news) {
            is News.View -> show(news)
            is News.Term -> terminal = (terminal + news.text).takeLast(100_000)
            is News.Near -> saved.nearer(news.found).let { if (it != saved) keep { _ -> it } }
        }
    }

    private fun show(news: News.View) {
        val new = news.shown
        shown = new
        parts = news.parts
        pc = if (new.pc.locked) Pc.LOCKED else Pc.AWAKE
        trying = false
        agents = new.agents.map(::Agent).sortedByDescending { it.since }
        val before = saved
        saved = saved.copy(name = new.pc.name, laptop = new.pc.battery != null, parts = news.parts.names, seen = System.currentTimeMillis())
        if (before.copy(seen = saved.seen) != saved) hub.save()
        hub.heard(this, new)
        news.parts.timer?.let { Notices.follow(hub.app, id, it.ends_ms != null) }
        val finished = news.parts.today?.finished ?: return
        if (saved.day?.isOld(finished, System.currentTimeMillis()) != false) hub.scope.launch { readDay(true) }
    }

    /** Reads the day and keeps it, so that the summary also works when the PC is gone. Says no error: the page shows the day it has, or that there is none. */
    suspend fun readDay(quiet: Boolean = false) {
        // One that failed is not asked for again with each change on the PC.
        if (reading || pc == Pc.OFFLINE || quiet && System.currentTimeMillis() - asked < 120_000) return
        reading = true
        asked = System.currentTimeMillis()
        try {
            val finished = parts?.today?.finished ?: 0
            val told = fetch<Day>("daily", true) ?: return
            keep { it.copy(day = told.copy(lines = told.lines.take(200), read = System.currentTimeMillis(), finished = finished)) }
        } finally { reading = false }
    }

    // Actions. The screens change when the PC says so, not before.

    private suspend fun ask(what: String, fields: JsonObjectBuilder.() -> Unit) = (line ?: throw Refused("Not connected to $name")).ask(buildJsonObject { put("do", what); fields() })

    /** True when the PC did it. */
    suspend fun act(what: String, fields: JsonObjectBuilder.() -> Unit = {}) = get(what, false, fields) != null && true.also { hub.worked++ }

    /** What the PC answers, or null when it refused. `quiet`: nothing is said then. */
    suspend fun get(what: String, quiet: Boolean = false, fields: JsonObjectBuilder.() -> Unit = {}): JsonElement? = try { ask(what, fields) } catch (error: Exception) {
        if (error is CancellationException) throw error
        if (!quiet) hub.problem = reason(error)
        null
    }

    /** The same, read as `T`. */
    suspend inline fun <reified T> fetch(what: String, quiet: Boolean = false, noinline fields: JsonObjectBuilder.() -> Unit = {}): T? {
        val answer = get(what, quiet, fields) ?: return null
        return runCatching { json.decodeFromJsonElement<T>(answer) }.getOrElse { if (!quiet) unreadable(); null }
    }
    fun unreadable() { hub.problem = "The PC sent something this app cannot read. Update both." }

    /** For something that shows its own errors. */
    suspend fun tryTo(what: String, fields: JsonObjectBuilder.() -> Unit) { ask(what, fields); hub.worked++ }

    suspend fun say(text: String, id: String) = act("tell") { put("key", id); put("text", text) }
    suspend fun drop(job: Int, id: String) = act("untell") { put("key", id); put("task", job) }
    suspend fun answer(request: Int, answers: Map<String, String>) = act("answer") { put("request", request); putJsonObject("answers") { answers.forEach { (question, answer) -> put(question, answer) } } }
    /** Only after `isOwner`: the PC cannot check that. */
    suspend fun allow(request: Int) = act("allow") { put("request", request) }
    suspend fun deny(request: Int) = act("deny") { put("request", request) }
    suspend fun lock() = act("lock")
    /** The next one asks for the proof again. */
    fun endTerminal() { terminal = ""; hub.scope.launch { get("term-close", true) } }
    suspend fun chat(id: String, before: Long?): Page = json.decodeFromJsonElement(ask("chat") { put("key", id); if (before != null) put("before", before) })

    /** Only after `isOwner`. The number of the start, to follow it in `starts`; null when it was refused. */
    suspend fun begin(folder: String, who: Provider, text: String): Int? =
        get("start") { put("folder", folder); put("who", who.name.lowercase()); put("text", text) }?.jsonObject?.get("start")?.jsonPrimitive?.intOrNull
    /** Only after `isOwner`. */
    suspend fun trust(start: Int) = act("trust") { put("start", start) }
    suspend fun forgetStart(start: Int) = act("forget-start") { put("start", start) }

    // Files and pictures. A message to the PC holds 256 KiB, so what goes there goes in parts.

    /** `what`: "clip", "shelf" or "art". */
    suspend fun load(what: String, of: String, small: Boolean = false): ByteArray? {
        val data = get("get", small) { put("what", what); put("of", of); put("small", small) } ?: return null
        return runCatching { withContext(Dispatchers.Default) { Base64.decode(data.jsonObject["data"].text()!!, Base64.DEFAULT) } }.getOrElse { if (!small) unreadable(); null }
    }

    suspend fun picture(what: String, of: String) {
        val key = "$what $of"
        if (key in pictures || pc == Pc.OFFLINE) return
        val data = load(what, of, true) ?: return
        val image = withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(data, 0, data.size) } ?: return
        if (pictures.size > 60) pictures.clear()
        pictures[key] = image.asImageBitmap()
    }

    suspend fun put(what: String, data: ByteArray, name: String, kind: String): Boolean {
        if (data.size > MOST) { hub.problem = "This is too large. 50 MB fit."; return false }
        val parts = maxOf(1, (data.size + PART - 1) / PART)
        val upload = UUID.randomUUID().toString()
        for (part in 0 until parts) {
            val piece = withContext(Dispatchers.Default) { Base64.encodeToString(data, part * PART, minOf(PART, data.size - part * PART), Base64.NO_WRAP) }
            get("put") { put("what", what); put("upload", upload); put("name", name); put("kind", kind); put("part", part); put("parts", parts); put("data", piece) } ?: return false
        }
        hub.worked++
        return true
    }

    companion object {
        const val MOST = 50_000_000
        private const val PART = 150_000
    }
}

/** The PC's own sentence, or one of ours for everything the line itself says. */
fun reason(error: Exception) = (error as? Refused)?.message ?: "The connection to the PC was lost"
