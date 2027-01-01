package app.nubi.phone

import androidx.core.content.edit
import androidx.activity.compose.LocalActivity
import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.serialization.json.put

/** All PCs, to choose one or to connect another. */
@Composable
fun PcsPage() = Scrolls("Your PCs") {
    val hub = hub()
    hub.pcs.forEach { pc -> PcRow(pc, 84.dp, { if (pc == hub.store) Sign(Icons.check, name = "Shown now") }) { hub.choose(pc.id); hub.back() } }
    if (!hub.demo) Goes(Icons.plus, "Connect another PC") { hub.go("pair") }
}

@Composable
private fun PcRow(pc: Store, width: Dp, end: @Composable () -> Unit, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).padding(8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        MyPc(pc, width)
        Column(Modifier.weight(1f)) {
            Words(pc.name, bold = true, lines = 1)
            Words(if (pc.trying) "Connecting" else when (pc.pc) { Pc.AWAKE -> "Awake"; Pc.LOCKED -> "Locked"; Pc.OFFLINE -> "Offline" }, 15, color = Ink.quiet)
            if (pc.waiting.isNotEmpty()) Words(if (pc.waiting.size == 1) "One agent needs you" else "${pc.waiting.size} agents need you", 15, color = Ink.warn)
        }
        end()
    }

@Composable
fun SettingsPage(store: Store) = Scrolls("Settings") {
    val hub = hub()
    val scope = rememberCoroutineScope()
    val activity = LocalActivity.current as MainActivity
    Heading("PCs")
    hub.pcs.forEach { pc -> PcRow(pc, 52.dp, { Sign(Icons.go, 18.dp, Ink.quiet) }) { hub.go("pc", pc = pc.id) } }
    if (!hub.demo) Goes(Icons.plus, "Connect another PC") { hub.go("pair") }
    if (store.has("sync")) {
        Heading("Claude and Codex")
        Goes(Icons.sync, "Same files everywhere", "Rules, memory and skills") { hub.go("sync") }
    }
    Heading("Safety")
    Toggle("Ask before Nubi opens", hub.ask, if (activity.hasFinger) "Your fingerprint or face, or the screen lock" else "The screen lock of this phone") { on -> scope.launch { if (activity.isOwner("Change how Nubi opens")) hub.changeAsk(on) } }
    Small("Allowing a command always asks. Unlocking the PC asks too, or needs the PIN of the PC.")
    Goes(Icons.phone, "If you lose this phone") { hub.go("lost") }
    Heading("This app")
    Goes(Icons.bell, "Notifications") { hub.go("notices") }
    Updates()
    Heading("Look")
    val looks = listOf("system", "dark", "light")
    Choose(listOf("As the phone", "Dark", "Light"), looks.indexOf(hub.look)) { hub.changeLook(looks[it]) }
}

/** Only when there is a newer version. The download opens in the browser, and Android asks before it installs. */
@Composable
fun UpdateRow(modifier: Modifier = Modifier) {
    val hub = hub()
    val context = LocalContext.current
    val new = hub.update?.takeIf { !hub.demo } ?: return
    Box(modifier) {
        Goes(Icons.dl, "Nubi ${new.version} is ready", "Download it, then open the file to install") {
            try { context.startActivity(Intent(Intent.ACTION_VIEW, new.link!!.toUri())) } catch (_: android.content.ActivityNotFoundException) { hub.problem = "This phone has no browser" }
        }
    }
}

@Composable
private fun Updates() {
    val hub = hub()
    val scope = rememberCoroutineScope()
    var looking by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf("") }
    var daily by remember { mutableStateOf(hub.prefs.getBoolean("update look", true)) }
    if (hub.update != null && !hub.demo) UpdateRow()
    else Entry(Icons.sync, if (looking) "Looking for an update" else "Look for an update", said.ifEmpty { "This is version ${Release.own(hub)}" }, enabled = !looking) {
        looking = true
        scope.launch { try { said = if (!Release.look(hub)) "GitHub did not answer. Is this phone online?" else if (hub.update == null) "Version ${Release.own(hub)} is the newest" else "" } finally { looking = false } }
    }
    Toggle("Look by itself", daily, "Once a day, on GitHub", Icons.day) { daily = it; hub.prefs.edit { putBoolean("update look", it) } }
}

@Composable
fun PcSettings(store: Store) = Scrolls(store.name) {
    val hub = hub()
    val scope = rememberCoroutineScope()
    val activity = LocalActivity.current as MainActivity
    var forgetting by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Phone?>(null) }
    var stored by remember { mutableStateOf(!hub.demo && Vault.has(activity, store.id)) }
    MyPc(store, 190.dp, Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp))
    Heading("Color")
    Row {
        arcs.forEachIndexed { n, (name, color) ->
            val on = n == store.saved.arc
            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).selectable(on, role = Role.RadioButton) { store.keep { it.copy(arc = n) } }.semantics { contentDescription = name }, Alignment.Center) {
                Box(Modifier.size(44.dp).then(if (on) Modifier.border(2.5.dp, Ink.text, CircleShape) else Modifier), Alignment.Center) { Box(Modifier.size(32.dp).background(color, CircleShape)) }
            }
        }
    }
    store.can?.let { can ->
        Heading("What this phone may do")
        listOf("Allow commands" to can.allow, "Start new agents" to can.start, "Change rules" to can.rules, "Unlock the PC" to can.unlock, "Terminal" to can.terminal).forEach { (name, on) -> Entry(if (on) Icons.check else Icons.minus, name, if (on) "On" else "Off") }
        Small("Changed only at the PC: Connections, then Phone.")
    }
    // The key goes in any case: without it the PIN on the PC cannot be read.
    if (stored) Pill("Forget the stored PIN", enabled = store.silent == null) { Vault.drop(activity, store.id); stored = false; hub.scope.launch { store.act("unenroll") } }
    store.parts?.phones?.let { phones ->
        Heading("Phones that can open it")
        phones.forEach { phone ->
            Entry(Icons.phone, if (phone.here) "This phone" else phone.name, if (phone.here) "Used now" else phone.seen_ms?.let { "Last used ${clock(it)}" }.orEmpty(),
                end = { if (!phone.here) TextButton({ removing = phone }, enabled = store.silent == null) { Words("Remove", 15, bold = true, color = Ink.bad) } })
        }
    }
    Heading("Connection")
    Goes(if (store.way == Way.NEAR) Icons.wifi else Icons.globe, reached(store)) { hub.go("reach", pc = store.id) }
    Pill(if (hub.demo) "Leave the samples" else "Remove this PC", color = Ink.bad, modifier = Modifier.padding(top = 28.dp)) { forgetting = true }

    if (forgetting) Sure(if (hub.demo) "Leave the samples?" else "Remove ${store.name}?", if (hub.demo) "Your own PCs come back." else "This phone can no longer see it. To connect again you need a new code from the PC.", if (hub.demo) "Leave" else "Remove", close = { forgetting = false }) { hub.forget(store) }
    removing?.let { phone ->
        Sure("Remove ${phone.name}?", "It loses ${store.name} at once, wherever it is.", "Remove", close = { removing = null }) { scope.launch { if (activity.isOwner("Remove ${phone.name} from ${store.name}")) store.act("remove-phone") { put("phone", phone.id) } } }
    }
}

private fun reached(store: Store) = if (store.pc == Pc.OFFLINE) "Not connected" else when (store.way) { Way.NEAR -> "On the same network"; Way.FAR -> "Over the internet"; null -> "Connected" }

@Composable
fun ReachPage(store: Store) = Scrolls("Connection") {
    val off = store.pc == Pc.OFFLINE
    val near = store.way == Way.NEAR
    Sign(if (off) Icons.warn else if (near) Icons.wifi else Icons.globe, 40.dp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 20.dp))
    Words(reached(store), 28, Modifier.fillMaxWidth().padding(top = 12.dp), bold = true, center = true)
    Words(if (off) "Nubi tries both ways again and again while the app is open." else if (near) "Straight to the PC, without a detour." else "It answers a little slower than at home.", modifier = Modifier.fillMaxWidth().padding(top = 6.dp), color = Ink.quiet, center = true)
    Heading("Both ways are tried at once")
    Entry(Icons.wifi, "Your Wi-Fi", if (off) "No answer" else if (near) "In use" else "Not in use")
    Entry(Icons.globe, "Internet", if (off) "No answer" else if (store.way == Way.FAR) "In use" else "Takes over when you leave")
    Small("Encrypted either way. Only this phone and the PC can read it.")
}

@Composable
fun LostPage() = Scrolls("If you lose this phone") {
    Words("Remove it on the PC. It loses access at once.", 26, Modifier.padding(8.dp), bold = true)
    listOf("Open Nubi's settings on the PC", "Go to Connections, then Phone", "Press Remove beside this phone").forEachIndexed { n, text ->
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Words("${n + 1}", 20, bold = true); Words(text, bold = true) }
    }
    Heading("Until you remove it")
    Words("Nobody can allow a command without your fingerprint, your face or the screen lock of the phone. Unlocking the PC needs that too, or the PIN of the PC.", modifier = Modifier.padding(horizontal = 8.dp))
}

/** What needs the person, and what happened lately, on all PCs. */
@Composable
fun AlertsPage() {
    val hub = hub()
    Scrolls("Notifications", { IconButton(Icons.gear, "Choose notifications") { hub.go("notices") } }) {
        @Composable
        fun line(pc: Store, agent: Agent, text: String) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { hub.go("agent", agent.id, pc.id) }.heightIn(min = 60.dp).padding(8.dp, 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Logo(agent.provider)
            Column(Modifier.weight(1f)) { Words(agent.name, bold = true, lines = 1); Words(if (hub.pcs.size > 1) "$text, ${pc.name}" else text, 15, color = Ink.quiet) }
            Words(ago(agent.since), 14, color = Ink.quiet)
        }
        Heading("Waiting for you")
        if (hub.waiting == 0) Small("Nothing right now.")
        hub.pcs.forEach { pc -> pc.waiting.forEach { line(pc, it, if (it.state == Agent.State.PERMISSION) "Wants your OK" else "Has a question") } }
        Heading("Earlier")
        // The same account on two PCs is one limit.
        hub.pcs.flatMap { pc -> pc.limits.map { pc to it } }.filter { it.second.fullest?.low == true }.distinctBy { it.second.provider }.forEach { (pc, limit) ->
            Goes(Icons.warn, "${limit.provider.title} limit almost reached", "${limit.fullest!!.used.roundToInt()}% of ${limit.fullest.name.lowercase()} is used", true) { hub.go("limits", pc = pc.id) }
        }
        hub.pcs.forEach { pc -> pc.with(Agent.State.FINISHED).forEach { line(pc, it, "Finished") } }
    }
}

/** Asked once, after the first PC. */
@Composable
fun AskNotices(store: Store) {
    val hub = hub()
    val allow = askToTell(hub) { yes -> if (yes) StayService.set(hub.app, true); hub.back() }
    Full(store, Mood.NEEDS_YOU, "Should Nubi tell you?", "When an agent needs you or is finished. The lock screen names the agent, never the command.", note = "Nubi then stays connected in the background. Android shows a small line for it.") {
        Pill("Tell me", Look.MAIN, onClick = allow)
        Pill("Not now", Look.PLAIN, onClick = hub::back)
    }
}

@Composable
private fun askToTell(hub: Hub, then: (Boolean) -> Unit): () -> Unit {
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { then(it) }
    return { if (Build.VERSION.SDK_INT >= 33 && !Notices.allowed(hub.app)) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else then(Notices.allowed(hub.app)) }
}

@SuppressLint("BatteryLife") // The person asked for it, and nothing else keeps the line open while the phone lies still.
@Composable
fun NoticesPage() = Scrolls("Notifications") {
    val hub = hub()
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(true) }
    var free by remember { mutableStateOf(true) }
    var stay by remember { mutableStateOf(StayService.on(context)) }
    LifecycleResumeEffect(Unit) {
        allowed = Notices.allowed(context)
        free = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
        onPauseOrDispose {}
    }
    val allow = askToTell(hub) { yes ->
        allowed = yes
        // Android asks only twice; after that only its own settings help.
        if (!yes) context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }
    if (!allowed) {
        Small("Notifications are off for Nubi.", warn = true)
        Pill("Allow notifications", Look.MAIN, onClick = allow)
    }
    Heading("Tell me when")
    Event.Kind.entries.forEach { kind ->
        var on by remember { mutableStateOf(Notices.wants(hub, kind)) }
        Toggle(kind.title, on) { on = it; hub.prefs.edit().putBoolean("tell $kind", it).apply() }
    }
    Heading("While Nubi is closed")
    Toggle("Stay connected", stay, "Without it, Nubi hears nothing 30 seconds after you leave it") { stay = it; StayService.set(context, it) }
    if (stay) {
        Small("Android shows a small line while Nubi is connected. It uses some battery, most while an agent works. Everything goes straight from your PC to this phone.")
        if (!free) Goes(Icons.battery, "Let Nubi run in the background", "Else Android pauses it while the phone lies still") { context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:${context.packageName}".toUri())) }
    }
    Heading("On the lock screen")
    Words("You see which agent it is, never the command or the question.", modifier = Modifier.padding(horizontal = 8.dp))
}

@Composable
fun LimitsPage(store: Store) = Scrolls("Limits") {
    val context = LocalContext.current
    val now = ticking(30_000)
    store.silent?.let { Small(listOfNotNull(it, store.saved.seen?.let { at -> "From ${clock(context, at)}" }).joinToString(". "), warn = true) }
    if (store.limits.isEmpty()) Empty("No numbers yet")
    store.limits.forEach { limit ->
        Column(Modifier.padding(8.dp, 12.dp, 8.dp, 20.dp), Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Logo(limit.provider); Words(limit.provider.title, 15, bold = true) }
            val most = limit.fullest
            if (most == null) Words(limit.message ?: "No numbers yet", 20, bold = true)
            else Words(if (most.used >= 100) "${most.name} is used up" else "${most.used.roundToInt()}% of ${most.name.lowercase()} used", 26, bold = true, color = if (most.low) Ink.warn else Ink.text)
            if (!limit.fresh && most != null) Words(listOfNotNull(limit.message, limit.fetched?.let { "Numbers from ${clock(context, it)}" }).joinToString(". "), 15, color = Ink.warn)
            limit.windows.forEach { window ->
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(8.dp)) {
                    Words(window.name, 15, bold = true)
                    Words("${window.used.roundToInt()}% used", 15, Modifier.weight(1f))
                    back(window, now)?.let { Words(it, 15, color = Ink.quiet) }
                }
                Bar(window.used.toFloat() / 100, if (window.low) Ink.warn else if (limit.provider == Provider.CLAUDE) Ink.claude else Ink.codex, window.passed(now))
            }
        }
    }
    if (store.limits.any { limit -> limit.windows.any { it.passed(now) != null } }) Small("The line across a bar shows how much of the time is over.")
}

@Composable
fun back(window: Limit.Window, now: Long): String? {
    val context = LocalContext.current
    val at = window.resets?.takeIf { it > now } ?: return null
    return "Resets " + if (at - now < 86_400_000) clock(context, at).takeIf { android.text.format.DateUtils.isToday(at) } ?: day(context, at, "EEEjm") else day(context, at, "EEEjm")
}
