package app.nubi.phone

import java.security.MessageDigest
import kotlin.math.roundToInt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

// What the PC sends, with the names of docs/phone-messages.md. What may be missing has a default.
@Serializable
data class Shown(val pc: Desk, val agents: List<Agent> = emptyList(), val can: Can? = null, val folders: List<Folder> = emptyList(), val starts: List<Start> = emptyList()) {
    @Serializable data class Desk(val name: String, val locked: Boolean = false, val battery: Int? = null, val charging: Boolean = false)
    /** The switches on the PC. Missing altogether is an older PC: there only allowing works. */
    @Serializable data class Can(val allow: Boolean = false, val start: Boolean = false, val rules: Boolean = false, val unlock: Boolean = false, val terminal: Boolean = false, val stop: Boolean = false)
    @Serializable data class Folder(val id: String, val name: String, val path: String = "")
    @Serializable data class Start(val id: Int, val folder: String = "", val who: String = "claude", val state: String = "starting", val why: String = "", val key: String? = null)
    @Serializable data class Step(val text: String = "", val result: String = "", val files: List<String> = emptyList())
    @Serializable data class Done(val message: String = "", val ended_ms: Double = 0.0, val story: List<Step> = emptyList(), val asked: String = "")
    @Serializable data class Job(val id: Int, val text: String)
    @Serializable data class Request(val id: Int, val kind: String, val tool: String = "", val input: JsonElement? = null, val created_ms: Double = 0.0)
    @Serializable data class Option(val label: String, val description: String = "")
    @Serializable data class Question(val question: String, val options: List<Option> = emptyList(), val multiSelect: Boolean = false)

    @Serializable
    data class Agent(
        val key: String, val provider: String = "claude", val name: String = "", val folder: String = "", val cwd: String? = null, val state: String = "", val activity: String = "",
        val changed_ms: Double = 0.0, val started_ms: Double = 0.0, val asked: String = "", val stuck: String = "", val story: List<Step> = emptyList(), val done: Done? = null,
        val queue: List<Job> = emptyList(), val error: String? = null, val can_type: Boolean = false, val has_chat: Boolean = false, val in_terminal: Boolean = false, val request: Request? = null,
    )
}

@Serializable
data class Page(val lines: List<Row> = emptyList(), val older: Long? = null) {
    @Serializable data class Row(val kind: String = "", val text: String = "", val output: String = "", val failed: Boolean = false)
}

enum class Provider(val title: String) { CLAUDE("Claude"), CODEX("Codex") }

/** One agent as the screens show it. */
class Agent(it: Shown.Agent) {
    /** `TERMINAL`: it asks something that can only be answered on the PC. */
    enum class State { QUESTION, PERMISSION, TERMINAL, WORKING, FINISHED }

    val id = it.key
    val name = it.name.ifEmpty { it.folder }
    val provider = if (it.provider == "codex") Provider.CODEX else Provider.CLAUDE
    val request = it.request?.id
    val state = when {
        it.request != null -> if (it.request.kind == "question") State.QUESTION else State.PERMISSION
        it.in_terminal || it.state == "waiting" -> State.TERMINAL
        it.state == "working" -> State.WORKING
        else -> State.FINISHED
    }
    val needsYou = state == State.QUESTION || state == State.PERMISSION || state == State.TERMINAL
    private val input = it.request?.input as? JsonObject
    val questions = if (state != State.QUESTION) emptyList() else input?.get("questions")?.let { all -> runCatching { json.decodeFromJsonElement<List<Shown.Question>>(all) }.getOrNull() }.orEmpty()
    val tool = it.request?.tool.orEmpty()
    private val typed = input?.get("command").text()
    /** A request can be of any tool, so what is not known is shown as it came. */
    val command = typed ?: it.request?.input?.readable().orEmpty()
    val reason = if (typed == null) "" else input?.get("description").text().orEmpty()

    private val finished = state == State.FINISHED
    val asked = it.asked.ifEmpty { it.done?.asked.orEmpty() }
    val did = (if (it.story.isEmpty() && finished) it.done?.story.orEmpty() else it.story).takeLast(8).map { step ->
        val text = step.text.ifEmpty { "Changed " + step.files.joinToString { file -> file.substringAfterLast('/').substringAfterLast('\\') } }
        if (step.result.isEmpty()) text else "$text, ${step.result}"
    }
    val now = it.stuck.ifEmpty { if (finished && !it.done?.message.isNullOrEmpty()) it.done.message else it.activity }
    val since = (it.request?.created_ms ?: if (state == State.WORKING && it.started_ms > 0) it.started_ms else it.changed_ms).toLong()
    val folder = it.cwd ?: it.folder
    /** From then on the terminal on the PC asks instead. Nubi's hooks end then: `PERMISSION_DEADLINE_SECS` and `QUESTION_DEADLINE_SECS` in crates/nubi-core/src/protocol.rs, less 5 s. */
    val ends = it.request?.let { r -> r.created_ms.toLong() + if (r.kind == "question") 235_000 else PERMISSION_TIME }
    val next = it.queue
    val error = it.error
    val canType = it.can_type
    val hasChat = it.has_chat
    /** Changes when the agent did something: then an open chat is read again. */
    val mark = "$state $now ${did.size}"

    companion object { const val PERMISSION_TIME = 95_000L }
}

/** The one question with one answer that goes out with a single tap. */
val List<Shown.Question>.oneTap get() = size == 1 && !first().multiSelect

// The parts below are proposed in docs/plans/2026-12-30-iphone-messages.md, `sync` in docs/phone-messages.md. A page shows only when its part is there.

@Serializable
data class Controls(val tiles: List<Tile> = emptyList(), val outputs: List<Output> = emptyList()) {
    /** `kind`: "toggle", "press", "level" or "info". */
    @Serializable data class Tile(val id: String, val name: String, val kind: String = "info", val on: Boolean = false, val value: Double = 0.0, val detail: String? = null)
    @Serializable data class Output(val id: String, val name: String, val on: Boolean = false)
}

@Serializable
data class Music(val title: String, val artist: String = "", val playing: Boolean = false, val pos_ms: Double = 0.0, val len_ms: Double = 0.0, val at_ms: Double = 0.0, val art: String = "") {
    /** `pos_ms` was right at `at_ms`. */
    fun position(now: Long) = (pos_ms + if (playing) now - at_ms else 0.0).coerceIn(0.0, len_ms.coerceAtLeast(0.0))
}

/** `kind`: "text", "code", "color" or "image". With `more`, `text` is only the start. */
@Serializable data class Clip(val id: String, val kind: String = "text", val text: String = "", val at_ms: Double = 0.0, val more: Boolean = false, val bytes: Double? = null, val mine: Boolean = false)
@Serializable data class Clock(val ends_ms: Double? = null, val minutes: Int? = null)
@Serializable data class Note(val text: String = "", val version: Int = 0)
@Serializable data class ShelfFile(val id: String, val name: String, val bytes: Double = 0.0, val picture: Boolean = false)
@Serializable data class Health(val cpu: Double, val cpu_log: List<Double> = emptyList(), val mem_used: Double, val mem_all: Double, val disk_free: Double, val disk_all: Double)
@Serializable data class Phone(val id: String, val name: String, val seen_ms: Double? = null, @SerialName("this") val here: Boolean = false)
@Serializable data class Usage(val provider: String, val status: String = "ok", val message: String? = null, val windows: List<Window> = emptyList(), val fetched_ms: Double? = null) {
    @Serializable data class Window(val id: String, val label: String, val used_percent: Double, val resets_at: Double? = null)
}

@Serializable data class Today(val finished: Int = 0)

/** What was done on one day, as the PC told it. `read`: when, and `finished`: how much the agents had finished then. */
@Serializable
data class Day(val lines: List<Line> = emptyList(), val formats: List<String> = emptyList(), val read: Long = 0, val finished: Int = 0) {
    @Serializable data class Line(val id: String, val text: String)
    /** A list without Claude or Codex. It is made on the phone. */
    fun list(left: Set<String>) = lines.filter { it.id !in left }.joinToString("\n") { "- ${it.text}" }
    /** Whether to ask the PC again: something was finished since, or it is another day. At most every two minutes. */
    fun isOld(now: Int, at: Long): Boolean {
        fun date(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        return (now != finished || date(read) != date(at)) && at - read > 120_000
    }
}

@Serializable
data class Sync(
    val state: String, val changed_ms: Double = 0.0, val pcs: List<Place> = emptyList(), val rules: Int = 0, val notes: Int = 0, val projects: Int = 0, val skills: Int = 0,
    val joins: List<Join> = emptyList(), val clashes: List<Clash> = emptyList(),
) {
    @Serializable data class Place(val name: String, val state: String = "", val seen_ms: Double? = null)
    @Serializable data class Join(val id: String, val name: String, val code: String)
    @Serializable data class Version(val pc: String, val changed_ms: Double = 0.0, val text: String = "")
    @Serializable data class Clash(val id: String, val name: String, val versions: List<Version>)
}
@Serializable data class SyncFile(val id: String, val name: String, val project: String? = null, val changed_ms: Double = 0.0)

/** What a page needs beside the agents. A part that cannot be read is left out, so that it does not take the agents with it. */
class Parts(private val view: JsonObject) {
    private inline fun <reified T> part(name: String): T? = view[name]?.takeIf { it !is JsonNull }?.let { runCatching { json.decodeFromJsonElement<T>(it) }.getOrNull() }
    val usage = part<List<Usage>>("usage").orEmpty().map(::Limit)
    val controls = part<Controls>("controls")
    val music = part<Music>("music")
    val clips = part<List<Clip>>("clips")
    val timer = part<Clock>("timer")
    val note = part<Note>("note")
    val shelf = part<List<ShelfFile>>("shelf")
    val health = part<Health>("health")
    val today = part<Today>("today")
    val phones = part<List<Phone>>("phones")
    val sync = part<Sync>("sync")

    /** Which pages the PC can fill. A switch that is there but off still has its page, which says where it is turned on. */
    val names = listOf("controls" to controls, "today" to today, "clips" to clips, "timer" to timer, "note" to note, "shelf" to shelf, "health" to health, "sync" to sync,
        "terminal" to (view["can"] as? JsonObject)?.get("terminal"), "unlock" to (view["can"] as? JsonObject)?.get("unlock")).filter { it.second != null }.map { it.first }
}

/** How much of its limits an agent has used. */
class Limit(it: Usage) {
    class Window(val id: String, private val label: String, val used: Double, val resets: Long?) {
        val name = when (label) { "5h" -> "This session"; "7d" -> "This week"; else -> label }
        val low = used >= 90
        /** The part of the time that is over, 0 to 1, where the length is known. */
        fun passed(now: Long): Float? {
            val length = when (label) { "5h" -> 5 * 3600_000L; "7d" -> 7 * 86_400_000L; else -> return null }
            val left = (resets ?: return null) - now
            return if (left in 1..length) 1 - left.toFloat() / length else null
        }
    }
    val provider = if (it.provider == "codex") Provider.CODEX else Provider.CLAUDE
    val fresh = it.status == "ok"
    val message = it.message
    val fetched = it.fetched_ms?.toLong()
    val windows = it.windows.map { w -> Window(w.id, w.label, w.used_percent, w.resets_at?.let { at -> (at * 1000).toLong() }) }
    /** The one that is used up first, as far as the numbers say. */
    val fullest = windows.maxByOrNull { w -> w.used }
}

/** Something worth a notification. The words name the agent, never the command or the question: they show on the lock screen. `id` stays the same while it is the same thing. */
data class Event(val id: String, val kind: Kind, val title: String, val text: String, val agent: String? = null) {
    enum class Kind(val title: String) { NEEDS("An agent needs me"), DONE("An agent is finished"), LIMIT("A limit is almost reached"), BATTERY("The PC battery is low") }
    companion object {
        fun all(shown: Shown, limits: List<Limit>, pc: String, now: Long): List<Event> = buildList {
            for (raw in shown.agents) {
                val it = Agent(raw)
                val who = it.provider.title
                if (raw.request != null) add(Event("needs $pc ${it.id} ${raw.request.id} ${raw.request.created_ms.toLong()}", Kind.NEEDS, if (it.state == Agent.State.QUESTION) "${it.name} has a question" else "${it.name} wants your OK", "$who is waiting on ${shown.pc.name}", it.id))
                else if (it.state == Agent.State.TERMINAL) add(Event("needs $pc ${it.id} ${raw.changed_ms.toLong()}", Kind.NEEDS, "${it.name} is waiting", "$who asks in the terminal on ${shown.pc.name}", it.id))
                else if (it.state == Agent.State.FINISHED && raw.done != null) add(Event("done $pc ${it.id} ${raw.done.ended_ms.toLong()}", Kind.DONE, "${it.name} is finished", "$who on ${shown.pc.name}", it.id))
            }
            for (limit in limits) for (w in limit.windows) if (w.low) add(Event("limit ${limit.provider} ${w.id} ${w.resets ?: 0}", Kind.LIMIT, "${limit.provider.title} limit almost reached", "${w.used.roundToInt()}% is used"))
            val battery = shown.pc.battery
            if (battery != null && battery <= 30 && !shown.pc.charging) add(Event("battery $pc ${now / 86_400_000}", Kind.BATTERY, "${shown.pc.name} battery is low", "$battery% left"))
        }
    }
}

/** The last part of a name from the PC, so that a file stays in its folder. */
fun safeName(name: String) = name.substringAfterLast('/').substringAfterLast('\\').takeIf { it.isNotBlank() && it != "." && it != ".." } ?: "File"

/** The code under the picture on the PC, typed by hand. */
object Typed {
    const val LENGTH = 16
    fun clean(text: String) = text.uppercase().filter { it in "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" }.take(LENGTH)
    /** The secret of the place where the PC waits while the code works. Both sides make it from the code. */
    fun secret(code: String): ByteArray = MessageDigest.getInstance("SHA-256").digest("nubi/code/1:$code".encodeToByteArray())
}
