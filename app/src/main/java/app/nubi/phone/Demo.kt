package app.nubi.phone

import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

private typealias Field = kotlin.Pair<String, Any?>

/** A pretend PC, to look at every page without one. It answers the same messages as Nubi, and nothing leaves the phone. */
class Demo(id: String) : Line {
    private val home = id == "demo-home"
    private var view = sample(home, now())
    private var show: ((News) -> Unit)? = null
    private var over = false

    override suspend fun listen(show: (News) -> Unit) {
        this.show = show
        show(view(view))
        while (!over) delay(300)
        throw Refused("Closed")
    }

    override fun way() = if (home) Way.NEAR else Way.FAR
    override suspend fun close() { over = true }

    override suspend fun ask(action: JsonObject): JsonElement {
        if (over) throw Refused("Not connected to the PC")
        delay(120)
        val answer = act(action)
        show?.invoke(view(view))
        return answer
    }

    private fun set(name: String, value: JsonElement) { view = JsonObject(view + (name to value)) }
    private fun part(name: String) = view[name] as? JsonObject ?: JsonObject(emptyMap())
    private fun change(name: String, vararg fields: Field) = set(name, part(name).with(*fields))
    private fun JsonObject.with(vararg fields: Field) = JsonObject(this + fields.associate { (name, value) -> name to it(value) })
    private fun JsonObject.list(name: String) = (this[name] as? JsonArray).orEmpty().map { it as JsonObject }
    private fun JsonObject.each(name: String, which: (JsonObject) -> Boolean, how: (JsonObject) -> JsonObject) = JsonArray(list(name).map { if (which(it)) how(it) else it })
    private fun JsonObject.without(name: String, which: (JsonObject) -> Boolean) = JsonArray(list(name).filterNot(which))
    private fun agent(which: (JsonObject) -> Boolean, vararg fields: Field) = set("agents", view.each("agents", which) { it.with(*fields) })
    private fun answered(request: JsonElement?, vararg fields: Field) = agent({ (it["request"] as? JsonObject)?.get("id") == request && request != null }, "request" to null, *fields)

    private fun music(vararg fields: Field) {
        if ("music" !in view) return
        val now = now()
        val it = part("music")
        val at = Parts(view).music!!.position(now)
        set("music", it.with("pos_ms" to at, "at_ms" to now, *fields))
    }

    private suspend fun act(it: JsonObject): JsonElement {
        val now = now()
        val mine = { agent: JsonObject -> agent["key"] == it["key"] }
        when (val what = it["do"].text()) {
            "tell" -> agent(mine, "state" to "working", "activity" to "Thinking", "asked" to it["text"], "story" to JsonArray(emptyList()), "started_ms" to now)
            "untell" -> set("agents", view.each("agents", mine) { a -> a.with("queue" to a.without("queue") { job -> job["id"] == it["task"] }) })
            "stop" -> agent(mine, "state" to "idle", "activity" to "Stopped", "changed_ms" to now)
            "allow", "answer" -> answered(it["request"], "state" to "working", "activity" to "Going on", "started_ms" to now)
            "deny" -> answered(it["request"], "state" to "idle", "activity" to "You did not allow the command", "changed_ms" to now)
            "chat" -> return json.parseToJsonElement("""{"lines":[{"kind":"me","text":"Fix the basket when a coupon is removed"},{"kind":"agent","text":"The total is only counted when a coupon is added. I count it again on removal too."},
                {"kind":"command","text":"cargo test basket","output":"test basket::coupon_added ... ok\ntest basket::coupon_removed ... ok"}],"older":null}""")
            "lock" -> change("pc", "locked" to true)
            "unlock" -> {
                if (it["secret"].text() == "0000") throw Refused("Windows refused this PIN")
                delay(1500)
                change("pc", "locked" to false)
            }
            "set", "press" -> {
                val tile = it["tile"].text()
                if (tile == "lock") change("pc", "locked" to true)
                change("controls", "tiles" to part("controls").each("tiles", { t -> t["id"].text() == tile }) { t -> JsonObject(t + it.filterKeys { key -> key == "on" || key == "value" }) })
            }
            "output" -> change("controls", "outputs" to part("controls").each("outputs", { true }) { one -> one.with("on" to (one["id"] == it["output"])) })
            "play" -> music("playing" to it["on"])
            "skip" -> music("pos_ms" to 0, "title" to if (part("music")["title"].text() == "Night Ferry") "Paper Boats" else "Night Ferry")
            "seek" -> music("pos_ms" to it["pos_ms"])
            "lyrics" -> return json.parseToJsonElement("""[{"at_ms":0,"text":"The harbour lights go out in rows"},{"at_ms":60000,"text":"You said the last boat never slows"},{"at_ms":120000,"text":"I hold the rail and count to ten"}]""")
            "get" -> {
                val clip = view.list("clips").find { clip -> clip["id"] == it["of"] && clip["kind"].text() != "image" }
                return JsonObject(mapOf("data" to JsonPrimitive(if (clip != null) encoder.encodeToString(clip["text"].text().orEmpty().encodeToByteArray()) else DOT)))
            }
            "put" -> if (number(it["part"]) == number(it["parts"]) - 1) {
                val data = decoder.decode(it["data"].text().orEmpty())
                val id = "new$now"
                if (it["what"].text() == "clip") set("clips", JsonArray(listOf(JsonObject(emptyMap()).with("id" to id, "kind" to it["kind"], "text" to if (it["kind"].text() == "image") "" else data.decodeToString(), "at_ms" to now, "mine" to true, "bytes" to data.size)) + view.list("clips")))
                else set("shelf", JsonArray(listOf(JsonObject(emptyMap()).with("id" to id, "name" to it["name"], "bytes" to data.size)) + view.list("shelf")))
            }
            "timer" -> set("timer", JsonObject(emptyMap()).with("minutes" to (it["minutes"] ?: 25), "ends_ms" to it["minutes"]?.let { m -> now + number(m) * 60_000L }))
            "note" -> {
                if (it["version"] != part("note")["version"]) throw Refused("The note was changed on the PC meanwhile")
                change("note", "text" to it["text"], "version" to number(it["version"]) + 1)
            }
            "daily" -> return json.parseToJsonElement("""{"lines":[{"id":"1","text":"Coupons can be removed from the basket again"},{"id":"2","text":"The contact form on the travel blog sends mail"},{"id":"3","text":"Photos sort by the date they were taken"}],"formats":["Bullets","Paragraphs","Standup","Team chat","Email"]}""")
            "daily-write" -> { delay(1000); return json.parseToJsonElement("""{"text":"Coupons can be removed from the basket again.\nThe contact form on the travel blog sends mail."}""") }
            "remove-phone" -> set("phones", view.without("phones") { phone -> phone["id"] == it["phone"] })
            "start" -> { start("state" to "trust", "folder" to it["folder"], "who" to it["who"]); return json.parseToJsonElement("""{"start":1}""") }
            "trust" -> { agent({ a -> a["key"].text() == "claude:shop" }, "asked" to "Your new task"); start("state" to "running", "folder" to "f1", "who" to "claude", "key" to "claude:shop") }
            "forget-start" -> set("starts", JsonArray(emptyList()))
            "term-open" -> show?.invoke(News.Term("PS C:\\Work> "))
            "term-type" -> show?.invoke(News.Term("${it["text"].text()}\nThis is a sample. Nothing runs.\nPS C:\\Work> "))
            "term-key" -> if (it["key"].text() == "ctrl-c") show?.invoke(News.Term("^C\nPS C:\\Work> "))
            "sync-files" -> return json.parseToJsonElement("""[{"id":"r1","name":"CLAUDE.md","changed_ms":${now - 900_000}},{"id":"r2","name":"AGENTS.md","changed_ms":${now - 90_000_000}},{"id":"r3","name":"CLAUDE.md","project":"web-shop","changed_ms":${now - 190_000_000}}]""")
            "sync-file" -> return json.parseToJsonElement("""{"text":"# How I like to work\n\n- Say what you will change before you change it.\n- Ask before you publish anything.","version":1}""")
            "sync-choose" -> change("sync", "clashes" to part("sync").without("clashes") { one -> one["id"] == it["clash"] })
            "sync-join" -> change("sync", "joins" to part("sync").without("joins") { one -> one["id"] == it["join"] })
            "term-close", "sync-save", "enroll", "unenroll" -> {}
            else -> throw Refused("This Nubi does not know \"$what\". Update it.")
        }
        return JsonNull
    }

    private fun start(vararg fields: Field) = set("starts", JsonArray(listOf(JsonObject(emptyMap()).with("id" to 1, "why" to "", *fields))))

    companion object {
        val pcs = listOf(Saved("demo-home", name = "Home PC", laptop = true), Saved("demo-work", name = "Work PC", arc = 1))
        private val encoder = java.util.Base64.getEncoder()
        private val decoder = java.util.Base64.getDecoder()
        private const val DOT = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkiO7/DwADYgHiGDhVcAAAAABJRU5ErkJggg=="
        private fun now() = System.currentTimeMillis()
        private fun number(it: JsonElement?) = (it as? JsonPrimitive)?.intOrNull ?: 0
        private fun it(value: Any?): JsonElement = when (value) { null -> JsonNull; is JsonElement -> value; is Number -> JsonPrimitive(value); is Boolean -> JsonPrimitive(value); else -> JsonPrimitive(value.toString()) }

        fun sample(home: Boolean, now: Long): JsonObject {
            fun agent(key: String, who: String, name: String, state: String, activity: String, asked: String, did: String, minutes: Int, more: String = "") =
                """{"key":"$key","provider":"$who","name":"$name","folder":"$name","cwd":"C:\\Work\\$name","state":"$state","activity":"$activity","changed_ms":${now - minutes * 60_000L},"started_ms":${now - minutes * 60_000L},"asked":"$asked","story":[{"text":"$did"}],"can_type":true,"has_chat":true$more}"""
            fun usage(who: String, first: Int, second: Int) = """{"provider":"$who","status":"ok","windows":[{"id":"5h","label":"5h","used_percent":$first,"resets_at":${now / 1000 + 10_400}},{"id":"7d","label":"7d","used_percent":$second,"resets_at":${now / 1000 + 250_000}}],"fetched_ms":$now}"""
            val agents = if (home) listOf(
                agent("claude:billing", "claude", "billing-api", "waiting", "", "Set up storage for the new billing service", "Read 6 files", 1, ""","request":{"id":1,"kind":"question","tool":"AskUserQuestion","created_ms":${now - 20_000},"input":{"questions":[{"question":"Which database should the new service use?","options":[{"label":"Postgres","description":"Already runs in production"},{"label":"SQLite","description":"One file, no server"},{"label":"Keep the JSON files"}]}]}}"""),
                agent("claude:website", "claude", "website", "waiting", "", "Add the holiday opening hours and put it online", "Changed hours.html and footer.html", 0, ""","request":{"id":2,"kind":"permission","tool":"Bash","created_ms":${now - 5_000},"input":{"command":"git add -A && git commit -m \"Add holiday opening hours\" && git push origin main","description":"Save the new opening hours and send them to GitHub"}}"""),
                agent("claude:shop", "claude", "web-shop", "working", "Running the basket tests", "Fix the basket when a coupon is removed", "Changed basket.rs and coupon.rs", 8, ""","queue":[{"id":1,"text":"Write a test for two coupons"}]"""),
            ) else listOf(
                agent("codex:docs", "codex", "docs", "working", "Thinking", "Bring the setup guide up to date", "Read 11 files", 4),
                agent("codex:photos", "codex", "photo-sorter", "idle", "Photos are now sorted by the date they were taken", "Sort by date taken, not by file date", "Changed sort.py", 35),
            )
            return json.parseToJsonElement("""{
                "pc":{"name":"${if (home) "Home PC" else "Work PC"}","locked":$home,"battery":${if (home) "78" else "null"},"charging":false},
                "agents":[${agents.joinToString()}],"usage":[${usage("claude", 34, 44)},${usage("codex", 7, 91)}],
                "can":{"allow":true,"start":true,"rules":true,"unlock":true,"terminal":true,"stop":true},
                "folders":[{"id":"f1","name":"recipe-box","path":"C:\\Work\\recipe-box"},{"id":"f2","name":"invoices","path":"C:\\Work\\invoices"}],"starts":[],
                "controls":{"tiles":[{"id":"vol","name":"Volume","kind":"level","value":42},{"id":"bri","name":"Brightness","kind":"level","value":70},{"id":"wifi","name":"Wi-Fi","kind":"toggle","on":true,"detail":"Home 5G"},{"id":"bt","name":"Bluetooth","kind":"toggle","on":true,"detail":"Headphones"},
                    {"id":"micmute","name":"Mute mic","kind":"toggle"},{"id":"night","name":"Night light","kind":"toggle"},{"id":"dark","name":"Dark mode","kind":"toggle","on":true},{"id":"focus","name":"Do not disturb","kind":"toggle"},{"id":"awake","name":"Keep awake","kind":"toggle","on":true},
                    {"id":"shot","name":"Screenshot","kind":"press"},{"id":"lock","name":"Lock PC","kind":"press"}],"outputs":[{"id":"a","name":"Speakers","on":true},{"id":"b","name":"Headphones"}]},
                "music":${if (home) """{"title":"Night Ferry","artist":"Mira Holt","playing":true,"pos_ms":104000,"len_ms":238000,"at_ms":$now,"art":""}""" else "null"},
                "clips":[{"id":"a","kind":"text","text":"Invoice 2041 is due on 15 January. Please pay to the new account.","at_ms":${now - 120_000}},{"id":"b","kind":"code","text":"cargo test basket","at_ms":${now - 1_500_000}},{"id":"d","kind":"color","text":"#1b5560","at_ms":${now - 4_000_000}}],
                "timer":{"minutes":25},"note":{"text":"Ask Ana about the invoice dates\n\nBuy a longer HDMI cable","version":1},
                "shelf":[{"id":"s1","name":"december.pdf","bytes":310000},{"id":"s2","name":"hours.docx","bytes":48000}],
                "health":{"cpu":23,"cpu_log":[20,25,23,40,35,30,52,68,55,33,30,34,26,28,41,31,24,23],"mem_used":9.8e9,"mem_all":16e9,"disk_free":315e9,"disk_all":953e9},
                "today":{"finished":3},
                "phones":[{"id":"p1","name":"This phone","seen_ms":$now,"this":true},{"id":"p2","name":"Old phone","seen_ms":${now - 4_900_000_000}}],
                "sync":{"state":"ok","changed_ms":${now - 240_000},"pcs":[{"name":"Home PC","state":"ok","seen_ms":${now - 200_000}},{"name":"Work PC","state":"ok","seen_ms":${now - 100_000}}],"rules":3,"notes":24,"projects":5,"skills":9,
                    "joins":[{"id":"j1","name":"Studio PC","code":"K7M4 PQ2X 9TRB"}],"clashes":[{"id":"c1","name":"CLAUDE.md","versions":[{"pc":"Work PC","changed_ms":${now - 800_000},"text":"- Ask before you publish anything."},{"pc":"Home PC","changed_ms":${now - 1_700_000},"text":"- Never publish on a Friday."}]}]}}""") as JsonObject
        }
    }
}
