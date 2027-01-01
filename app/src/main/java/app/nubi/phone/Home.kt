package app.nubi.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.launch

@Composable
fun Home(store: Store) {
    val hub = hub()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PcTop(store)
        UpdateRow(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 28.dp), Arrangement.spacedBy(8.dp)) {
            if (store.pc != Pc.OFFLINE) {
                val waiting = store.waiting
                if (waiting.isEmpty()) {
                    val working = store.with(Agent.State.WORKING).size
                    Heading("Agents")
                    Goes(Icons.check, if (hub.pcs.size > 1) "Nothing needs you here" else "Nothing needs you", if (hub.waiting > 0) "${hub.waiting} on another PC" else if (working == 0) "None working" else "$working working") { hub.tab = "agents" }
                } else {
                    Heading(if (waiting.size == 1) "One agent needs you" else "${waiting.size} agents need you")
                    waiting.forEach { NeedCard(it) { hub.go("agent", it.id) } }
                }
                Sound(store)
            } else if (hub.internet && !store.trying && store.refused == null) {
                Heading("To get it back")
                Entry(Icons.power, if (store.laptop) "Open the lid or press the power button" else "Press the power button", "A sleeping PC cannot be woken from here")
                Entry(Icons.wifi, "Check that it has internet", "A restarted router can take a few minutes")
                Entry(Icons.pc, "Check that Nubi is open there", "Phone must be on, in its Connections")
            }
        }
    }
    // Behind the clock, so that nothing scrolls through it.
    Box(Modifier.fillMaxWidth().background(Ink.from).statusBarsPadding())
}

@Composable
private fun Sound(store: Store) {
    val music = store.parts?.music
    val tiles = store.parts?.controls?.tiles.orEmpty()
    if (music != null) { Heading("Playing on the PC"); Player(store, music) }
    tiles.find { it.id == "vol" }?.let {
        if (music == null) Heading("Sound")
        Level(store, it)
    }
    Tiles(store, listOf("micmute", "night", "focus", "awake").mapNotNull { id -> tiles.find { it.id == id } }, 4, small = true)
}

@Composable
private fun PcTop(store: Store) = Column(Modifier.hanging(36.dp).padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    val hub = hub()
    val scope = rememberCoroutineScope()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box {
            IconButton(Icons.bell, if (hub.waiting > 0) "Notifications, ${hub.waiting} waiting" else "Notifications") { hub.go("alerts") }
            if (hub.waiting > 0) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(8.dp).background(Ink.warn, CircleShape))
        }
        Row(Modifier.weight(1f).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Choose a PC") { hub.go("pcs") }.heightIn(min = 48.dp).padding(horizontal = 8.dp), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            Words(store.name, 19, Modifier.weight(1f, false), bold = true, lines = 1)
            Sign(Icons.down, 18.dp)
        }
        IconButton(Icons.gear, "Settings") { hub.go("settings") }
    }
    Column(Modifier.fillMaxWidth().pointerInput(Unit) {
        // From side to side: the next PC.
        var far = 0f
        detectHorizontalDragGestures({ far = 0f }, { if (abs(far) > 60.dp.toPx()) hub.move(if (far < 0) 1 else -1) }) { _, by -> far += by }
    }, horizontalAlignment = Alignment.CenterHorizontally) {
        MyPc(store, 250.dp, Modifier.padding(vertical = 12.dp))
        Words(when (store.pc) { Pc.LOCKED -> "Locked"; Pc.AWAKE -> "Awake"; Pc.OFFLINE -> if (!hub.internet) "No internet" else if (store.trying) "Connecting" else if (store.refused != null) "Not connected" else "Asleep or offline" }, 32, bold = true, center = true)
        Spacer(Modifier.height(8.dp))
        val refused = store.refused
        if (refused != null) Words(refused, 15, color = Ink.warn, center = true)
        else if (store.pc == Pc.OFFLINE) Words(if (store.trying) "This takes a few seconds" else store.saved.seen?.let { "Last seen ${clock(it.toDouble())}" } ?: "Trying to reach it", 15, color = Ink.quiet)
        else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            store.battery?.let { Fact(if (store.charging) Icons.charging else Icons.battery, "$it%", if (store.charging) "Charging" else "Battery") }
            store.way?.let { way -> Box(Modifier.clip(CircleShape).clickable(role = Role.Button) { hub.go("reach") }) { if (way == Way.NEAR) Fact(Icons.wifi, "On the same network") else Fact(Icons.globe, "Over the internet") } }
        }
    }
    if (hub.pcs.size > 1) Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) { hub.pcs.forEach { Box(Modifier.size(8.dp).background(if (it == store) Ink.text else if (it.waiting.isEmpty()) Ink.track else Ink.warn, CircleShape)) } }
    Box(Modifier.padding(start = 8.dp, top = 14.dp, end = 8.dp)) {
        if (store.pc == Pc.AWAKE) Pill("Lock", icon = Icons.lock) { scope.launch { store.lock() } }
        else if (store.pc == Pc.LOCKED && store.has("unlock")) UnlockButton(store)
        else if (store.pc == Pc.OFFLINE && hub.internet && !store.trying) Pill("Try again", Look.MAIN) { store.retry() }
    }
}

@Composable
private fun Fact(icon: ImageVector, text: String, name: String? = null) = Row(Modifier.heightIn(min = 40.dp).padding(horizontal = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    Sign(icon, 18.dp, Ink.quiet, name)
    Words(text, 15, color = Ink.quiet)
}
