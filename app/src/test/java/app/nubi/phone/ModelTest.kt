package app.nubi.phone

import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelTest {
    private val pc = "ab".repeat(32)

    @Test fun codeWithAndWithoutAddresses() {
        assertEquals(PairCode(pc, "ABCDEFGHJKLMNPQR", emptyList()), PairCode.read(" nubi:$pc:ABCDEFGHJKLMNPQR\n"))
        assertEquals(listOf("192.168.1.20:54321", "10.0.0.5:54321"), PairCode.read("nubi:$pc:ABCDEFGHJKLMNPQR:192.168.1.20:54321,10.0.0.5:54321,nonsense")!!.near)
        for (bad in listOf("", "https://example.com", "nubi:$pc:SHORT", "nubi:12:ABCDEFGHJKLMNPQR", "nubi:${"zz".repeat(32)}:ABCDEFGHJKLMNPQR")) assertNull(bad, PairCode.read(bad))
    }

    @Test fun aTimerStoppedOnThePcDoesNotRingHere() {
        val end = 300_000L
        assertTrue(Notices.stopped(false, end, 0, 60_000))
        assertFalse("still runs", Notices.stopped(true, end, 0, 60_000))
        assertFalse("just started", Notices.stopped(false, end, 0, 1000))
        assertFalse("just through", Notices.stopped(false, end, 0, end - 1000))
        assertFalse("none started here", Notices.stopped(false, 0, 0, 60_000))
    }

    @Test fun keepsTheTwelveNewestAddresses() {
        val keep = (1..14).fold(Saved("")) { keep, n -> keep.nearer(listOf("10.0.0.$n:1", "8.8.8.8:1")) }
        assertEquals(12, keep.near.size)
        assertEquals("10.0.0.14:1", keep.near.first())
        assertEquals(keep.near.toSet(), keep.nearer(listOf("10.0.0.5:1")).near.toSet())
    }

    @Test fun onlyPrivateAddressesAreHome() {
        for (at in listOf("192.168.1.2:5", "10.1.2.3:5", "172.16.0.1:5", "[::ffff:192.168.1.2]:5")) assertTrue(at, isHome(at))
        for (at in listOf("8.8.8.8:5", "172.32.0.1:5", "[2001:db8::1]:5", "https://relay.example/")) assertFalse(at, isHome(at))
    }

    private fun agent(fields: String) = Agent(json.decodeFromString<Shown>("""{"pc":{"name":"A","locked":true,"battery":null,"charging":false},"usage":[],"agents":[{"key":"k","provider":"codex","name":"","folder":"web","state":"idle","error":null,"done":null,"request":null,"changed_ms":5,$fields}]}""").agents.single())

    @Test fun aCommandWaitsForAnOk() {
        val it = agent(""""request":{"id":7,"kind":"permission","tool":"Bash","input":{"command":"git push","description":"Sends it"},"created_ms":9,"expires_ms":99}""")
        assertEquals(listOf(Agent.State.PERMISSION, 7, "git push", "Sends it", "web", Provider.CODEX, 9L), listOf(it.state, it.request, it.command, it.reason, it.name, it.provider, it.since))
    }

    @Test fun anUnknownToolIsShownAsItCame() {
        assertEquals("deep: a: 1, b: yes\nfile: x.txt", agent(""""request":{"id":7,"kind":"permission","tool":"Edit","input":{"file":"x.txt","deep":{"b":true,"a":1}}}""").command)
    }

    @Test fun aQuestionWithItsAnswers() {
        val it = agent(""""request":{"id":8,"kind":"question","tool":"AskUserQuestion","input":{"questions":[{"question":"Which?","header":"H","multiSelect":false,"options":[{"label":"A","description":"first"},{"label":"B"}]}]}}""")
        assertEquals(Agent.State.QUESTION, it.state)
        assertEquals(listOf("A", "B"), it.questions.single().options.map { it.label })
        assertTrue(it.questions.oneTap)
    }

    @Test fun aFinishedAgentShowsWhatItDid() {
        val it = agent(""""done":{"message":"All done","ended_ms":4,"asked":"Do it","story":[{"text":"","result":"","files":["C:\\a\\b.txt","c/d.kt"]},{"text":"Ran tests","result":"5 pass","files":[]}]}""")
        assertEquals(listOf(Agent.State.FINISHED, "All done", "Do it", listOf("Changed b.txt, d.kt", "Ran tests, 5 pass")), listOf(it.state, it.now, it.asked, it.did))
    }

    @Test fun whatIsNotSaidIsOff() {
        assertNull(json.decodeFromString<Shown>("""{"pc":{"name":"A"}}""").can)
        assertEquals(Shown.Can(start = true, terminal = true), json.decodeFromString<Shown>("""{"pc":{"name":"A"},"can":{"start":true,"terminal":true},"new":1}""").can)
    }

    @Test fun everyMoodStaysInItsBox() {
        for (mood in Mood.entries) {
            val brain = EyeBrain(Mood.IDLE)
            repeat(600) { brain.step(mood, 1 / 60.0) }
            for (e in brain.now) assertTrue("$mood ${e.x} ${e.y}", e.x in 0.0..40.0 && e.y in 0.0..40.0 && e.v.all(Double::isFinite))
        }
    }

    /** What the samples of one PC are, after all these actions; and the answer to the last one. */
    private fun demo(id: String, vararg actions: String): kotlin.Pair<News.View, JsonElement> = runBlocking {
        val line = Demo(id)
        var seen: News.View? = null
        val listening = launch { runCatching { line.listen { if (it is News.View) seen = it } } }
        yield()
        var answer: JsonElement = JsonNull
        for (action in actions) answer = line.ask(json.parseToJsonElement(action).jsonObject)
        line.close()
        listening.cancel()
        seen!! to answer
    }

    @Test fun theSamplesFillEveryPage() {
        val all = listOf("controls", "today", "clips", "timer", "note", "shelf", "health", "sync", "terminal", "unlock")
        for (id in listOf("demo-home", "demo-work")) assertEquals(all, demo(id).first.parts.names)
        val home = demo("demo-home").first
        assertEquals(listOf("Night Ferry", 2, 2), listOf(home.parts.music!!.title, home.parts.usage.size, home.parts.phones!!.size))
        assertEquals(listOf(Agent.State.QUESTION, Agent.State.PERMISSION, Agent.State.WORKING), home.shown.agents.map { Agent(it).state })
    }

    @Test fun theSamplesDoWhatTheyAreTold() {
        assertEquals(17.0, demo("demo-home", """{"do":"set","tile":"vol","value":17}""").first.parts.controls!!.tiles.first { it.id == "vol" }.value, 0.0)
        assertFalse(demo("demo-home", """{"do":"set","tile":"wifi","on":false}""").first.parts.controls!!.tiles.first { it.id == "wifi" }.on)
        assertEquals("b", demo("demo-home", """{"do":"output","output":"b"}""").first.parts.controls!!.outputs.single { it.on }.id)
        assertEquals("Paper Boats", demo("demo-home", """{"do":"skip","by":1}""").first.parts.music!!.title)
        assertEquals(Note("New", 2), demo("demo-home", """{"do":"note","text":"New","version":1}""").first.parts.note)
        assertEquals("hi", demo("demo-home", """{"do":"put","what":"clip","kind":"text","part":0,"parts":1,"data":"aGk="}""").first.parts.clips!!.first().text)
        assertTrue(demo("demo-home", """{"do":"timer","minutes":5}""").first.parts.timer!!.ends_ms!! > System.currentTimeMillis())
        assertNull(demo("demo-home", """{"do":"timer","minutes":5}""", """{"do":"timer"}""").first.parts.timer!!.ends_ms)
        assertEquals(Agent.State.WORKING, demo("demo-home", """{"do":"allow","request":2}""").first.shown.agents.map(::Agent).first { it.name == "website" }.state)
        assertTrue(demo("demo-home", """{"do":"sync-join","join":"j1"}""").first.parts.sync!!.joins.isEmpty())
        assertEquals(3, json.decodeFromJsonElement<Day>(demo("demo-home", """{"do":"daily"}""").second).lines.size)
        assertEquals(3, json.decodeFromJsonElement<List<Lyric>>(demo("demo-home", """{"do":"lyrics"}""").second).size)
        assertEquals(3, json.decodeFromJsonElement<List<SyncFile>>(demo("demo-home", """{"do":"sync-files"}""").second).size)
        assertThrows(Refused::class.java) { demo("demo-home", """{"do":"unlock","secret":"0000"}""") }
        assertThrows(Refused::class.java) { demo("demo-home", """{"do":"note","text":"New","version":7}""") }
    }

    @Test fun aBrokenPartTakesNothingWithIt() {
        val view = view(json.parseToJsonElement("""{"pc":{"name":"A"},"agents":[{"key":"k"}],"clips":"what","note":{"text":"x","version":3},"health":null,"can":{"allow":true,"terminal":false}}""").jsonObject)
        assertEquals(1, view.shown.agents.size)
        // The terminal is there but off: its page says where it is turned on.
        assertEquals(listOf("note", "terminal"), view.parts.names)
    }

    @Test fun notificationsNeverSayWhatIsAsked() {
        val home = demo("demo-home").first
        val work = demo("demo-work").first
        val events = Event.all(home.shown, home.parts.usage, "p", 0)
        assertEquals(listOf("billing-api has a question", "website wants your OK", "Codex limit almost reached"), events.map { it.title })
        assertTrue(events.none { "git" in it.title + it.text || "database" in it.title + it.text })
        assertEquals(events.map { it.id }, Event.all(home.shown, home.parts.usage, "p", 5).map { it.id })
        assertEquals(0, Event.all(work.shown, emptyList(), "p", 0).size)
        assertEquals(Event.Kind.BATTERY, Event.all(home.shown.copy(agents = emptyList(), pc = home.shown.pc.copy(battery = 20)), emptyList(), "p", 0).single().kind)
    }

    @Test fun theTypedCodeIsTheSameAsOnThePc() {
        // From docs/plans/2026-12-30-iphone-messages.md.
        assertEquals("e3b83f5a68e2d9c38f265bcfa4aba013b6d62b5e509490489cdc49671e949d50", Typed.secret("ABCDEFGHJKLMNPQR").joinToString("") { "%02x".format(it) })
        assertEquals("ABCDEFGHJKLMNPQR", Typed.clean("abcd efgh-jklm npqr zz"))
    }

    @Test fun namesFromThePcAreHarmless() {
        assertEquals(listOf("c.txt", "b.txt", "File", "File"), listOf("a/../c.txt", "C:\\a\\b.txt", "..", "a/").map(::safeName))
    }

    @Test fun theSummaryWorksWithoutThePc() {
        val noon = 1_767_200_000_000
        val day = Day(listOf(Day.Line("a", "Fixed the login"), Day.Line("b", "Tried a font"), Day.Line("c", "Sent the file")), listOf("Bullets"), noon, 3)
        assertEquals("- Fixed the login\n- Sent the file", day.list(setOf("b")))
        assertFalse(day.isOld(3, noon + 600_000))
        assertTrue(day.isOld(4, noon + 600_000))
        assertFalse(day.isOld(4, noon + 60_000))
        assertTrue(day.isOld(3, noon + 86_400_000))
        // It is there again after the app was closed, and what an older version stored can still be read.
        assertEquals(day, json.decodeFromString<Saved>(json.encodeToString(Saved("p", day = day))).day)
        assertNull(json.decodeFromString<Saved>("""{"id":"p"}""").day)
    }

    @Test fun musicAndLimitsGoOnByThemselves() {
        assertEquals(3000.0, Music("a", playing = true, pos_ms = 1000.0, len_ms = 9000.0, at_ms = 0.0).position(2000), 0.0)
        assertEquals(9000.0, Music("a", playing = true, pos_ms = 1000.0, len_ms = 9000.0, at_ms = 0.0).position(99000), 0.0)
        assertEquals(0.8f, Limit.Window("5h", "5h", 1.0, 3600_000).passed(0)!!, 0.001f)
        assertNull(Limit.Window("5h", "5h", 1.0, null).passed(0))
    }

    @Test fun nullsAreNotText() = assertNull(json.parseToJsonElement("""{"error":null}""").jsonObject["error"].text())

    @Test fun aNewerVersionIsFound() {
        assertTrue(Release.isNewer("0.2", "0.1") && Release.isNewer("0.1.1", "0.1") && Release.isNewer("0.10", "0.9") && Release.isNewer("1.0", "0.9.9"))
        assertFalse(Release.isNewer("0.1", "0.1") || Release.isNewer("0.1.0", "0.1") || Release.isNewer("0.1", "0.2") || Release.isNewer("soon", "0.1"))
        val home = Release.HOME + "releases/"
        val app = Release.Asset("nubi.apk", home + "download/v0.2/nubi.apk")
        assertEquals(app.browser_download_url, Release("v0.2", home + "tag/v0.2", listOf(Release.Asset("notes.txt", home + "notes.txt"), app)).link)
        assertEquals(home + "tag/v0.2", Release("v0.2", home + "tag/v0.2").link)
        // Never to another place.
        assertEquals(null, Release("v0.2", "https://example.com/", listOf(Release.Asset("nubi.apk", "https://example.com/nubi.apk"))).link)
    }
}
