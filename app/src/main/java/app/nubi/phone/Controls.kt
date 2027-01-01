package app.nubi.phone

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put

@Composable
fun ControlsPage(store: Store) {
    val hub = hub()
    val controls = store.parts?.controls
    val tiles = sorted(controls?.tiles.orEmpty(), store.saved).filter { it.id !in store.saved.hidden }
    TabPage({ Head(store, "Controls", store.name + if (store.pc == Pc.LOCKED) ", locked" else "") { if (controls != null) Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).background(Ink.tile).clickable(role = Role.Button, onClickLabel = "Choose the tiles") { hub.go("tiles") }.padding(horizontal = 16.dp), Alignment.Center) { Words("Edit", bold = true) } } }) {
        Column(Modifier.needs(store), Arrangement.spacedBy(10.dp)) {
            store.parts?.music?.let { Player(store, it) }
            tiles.filter { it.kind == "level" }.forEach { key(it.id) { Level(store, it) } }
            Tiles(store, tiles.filter { it.kind != "level" }, 2)
            if (!controls?.outputs.isNullOrEmpty()) Outputs(store, controls.outputs)
            if (tiles.isEmpty()) Empty(if (store.silent == null) "Every tile is hidden. Edit brings them back." else "The tiles show up when the PC is back.")
        }
    }
}

/** New tiles go to the end, in the order of the PC. */
fun sorted(tiles: List<Controls.Tile>, saved: Saved) = saved.tiles.mapNotNull { id -> tiles.find { it.id == id } } + tiles.filter { it.id !in saved.tiles }

@Composable
fun Tiles(store: Store, tiles: List<Controls.Tile>, columns: Int, small: Boolean = false) = tiles.chunked(columns).forEach { row ->
    // All as high as the highest one.
    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(if (small) 8.dp else 10.dp)) {
        row.forEach { key(it.id) { Tile(store, it, small, Modifier.weight(1f).fillMaxHeight()) } }
        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun Tile(store: Store, tile: Controls.Tile, small: Boolean, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    val on = tile.on
    val ink = if (on) Ink.page else Ink.text
    fun press() { scope.launch { if (tile.kind == "toggle") store.act("set") { put("tile", tile.id); put("on", !on) } else store.act("press") { put("tile", tile.id) } } }
    // These can cut the phone off from the PC.
    val risky = tile.id == "wifi" && on || tile.id == "air" && !on || tile.id == "sleep"
    val shape = modifier.clip(RoundedCornerShape(20.dp)).background(if (on) Ink.text else Ink.tile).clickable(tile.kind != "info", role = if (tile.kind == "toggle") Role.Switch else Role.Button) { if (risky) asking = true else press() }.semantics { if (tile.kind == "toggle") selected = on }
    if (small) Column(shape.heightIn(min = 84.dp).padding(6.dp, 12.dp), Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Sign(Icons.tile(tile.id), color = ink)
        Words(tile.name, 13, color = ink, lines = 2, center = true, split = true)
    } else Row(shape.heightIn(min = 72.dp).padding(14.dp, 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Sign(Icons.tile(tile.id), color = ink)
        Column(Modifier.weight(1f)) {
            Words(tile.name, 15, bold = true, color = ink, lines = 2, split = true)
            val detail = if (tile.kind == "toggle" && !on) "Off" else tile.detail ?: if (tile.kind == "toggle") "On" else ""
            if (detail.isNotEmpty()) Words(detail, 13, color = ink, lines = 1)
        }
    }
    if (asking) Sure(when (tile.id) { "wifi" -> "Turn off Wi-Fi on the PC?"; "sleep" -> "Put the PC to sleep?"; else -> "Turn on airplane mode on the PC?" },
        "This phone can lose the PC, and then you can only change it at the PC itself.", when (tile.id) { "wifi" -> "Turn off"; "sleep" -> "Sleep"; else -> "Turn on" }, "Leave it", { asking = false }, ::press)
}

/** Volume or brightness. While it is dragged the finger counts, afterwards the PC. */
@Composable
fun Level(store: Store, tile: Controls.Tile) {
    val scope = rememberCoroutineScope()
    var mine by remember { mutableStateOf<Float?>(null) }
    var sent by remember { mutableLongStateOf(0L) }
    val now = mine ?: tile.value.toFloat()
    Row(Modifier.fillMaxWidth().background(Ink.tile, RoundedCornerShape(20.dp)).heightIn(min = 60.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Sign(Icons.tile(tile.id))
        Slide(now, 100f, tile.name, Modifier.weight(1f), Ink.act, {
            mine = it
            if (System.currentTimeMillis() - sent > 200) {
                sent = System.currentTimeMillis()
                scope.launch { store.get("set", true) { put("tile", tile.id); put("value", it.roundToInt()) } }
            }
        }) {
            val last = mine ?: return@Slide
            scope.launch {
                store.act("set") { put("tile", tile.id); put("value", last.roundToInt()) }
                delay(600) // Until the PC shows the new value.
                if (mine == last) mine = null
            }
        }
        Words("${now.roundToInt()}", 15, Modifier.widthIn(min = 28.dp), color = Ink.quiet)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Slide(value: Float, most: Float, name: String, modifier: Modifier = Modifier, color: Color = Ink.text, change: (Float) -> Unit, done: () -> Unit = {}) {
    val track = Ink.track
    Slider(value.coerceIn(0f, most), change, modifier.semantics { contentDescription = name }, valueRange = 0f..most, onValueChangeFinished = done,
        thumb = { Box(Modifier.size(26.dp).shadow(3.dp, CircleShape).background(Color.White, CircleShape)) },
        track = { Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(track).drawBehind { drawRect(color, size = Size(size.width * (it.value / most), size.height)) }) })
}

@Composable
fun Outputs(store: Store, outputs: List<Controls.Output>, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    Box(modifier.clip(RoundedCornerShape(20.dp)).background(Ink.tile).padding(horizontal = 6.dp)) {
        Entry(Icons.airplay, "Sound comes from", outputs.find { it.on }?.name.orEmpty()) { open = true }
        DropdownMenu(open, { open = false }) {
            outputs.forEach { one -> DropdownMenuItem({ Words(one.name, bold = one.on) }, { open = false; scope.launch { store.act("output") { put("output", one.id) } } }, trailingIcon = { if (one.on) Sign(Icons.check, name = "In use") }) }
        }
    }
}

/** Which tiles show, and in which order. */
@Composable
fun EditTiles(store: Store) = Scrolls("Tiles") {
    val tiles = sorted(store.parts?.controls?.tiles.orEmpty(), store.saved)
    fun move(n: Int, by: Int) = store.keep { it.copy(tiles = tiles.map { tile -> tile.id }.toMutableList().apply { add(n + by, removeAt(n)) }) }
    tiles.forEachIndexed { n, tile ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Toggle(tile.name, tile.id !in store.saved.hidden) { on -> store.keep { it.copy(hidden = if (on) it.hidden - tile.id else it.hidden + tile.id) } } }
            if (n > 0) IconButton(Icons.up, "Move ${tile.name} up", Ink.quiet) { move(n, -1) } else Spacer(Modifier.size(48.dp))
            if (n < tiles.size - 1) Box(Modifier.rotate(180f)) { IconButton(Icons.up, "Move ${tile.name} down", Ink.quiet) { move(n, 1) } } else Spacer(Modifier.size(48.dp))
        }
    }
}

// Music

@Composable
private fun Cover(store: Store, music: Music, modifier: Modifier) {
    LaunchedEffect(music.art) { if (music.art.isNotEmpty()) store.picture("art", music.art) }
    Box(modifier.background(Ink.track), Alignment.Center) {
        val image = store.pictures["art ${music.art}"]
        if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Sign(Icons.music, color = Ink.quiet)
    }
}

@Composable
fun Player(store: Store, music: Music) {
    val hub = hub()
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxWidth().background(Ink.tile, RoundedCornerShape(20.dp)).padding(10.dp).needs(store), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { hub.go("music") }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Cover(store, music, Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)))
            Column {
                Words(music.title, bold = true, lines = 1)
                Words(music.artist, 15, color = Ink.quiet, lines = 1)
            }
        }
        IconButton(if (music.playing) Icons.pause else Icons.play, if (music.playing) "Pause" else "Play") { scope.launch { store.act("play") { put("on", !music.playing) } } }
        IconButton(Icons.next, "Next song") { scope.launch { store.act("skip") { put("by", 1) } } }
    }
}

@Serializable data class Lyric(val at_ms: Double, val text: String)

@Composable
fun MusicPage(store: Store) {
    val hub = hub()
    val scope = rememberCoroutineScope()
    val music = store.parts?.music
    var words by rememberSaveable { mutableStateOf(false) }
    var seek by remember { mutableStateOf<Float?>(null) }
    fun seek(to: Double) = scope.launch { store.act("seek") { put("pos_ms", to.toLong()) }; seek = null }
    Sheet({ Top("Playing on ${store.name}", hub::back) }) {
        if (music == null) return@Sheet Empty("Nothing is playing")
        val now = seek?.toDouble() ?: music.position(ticking(500))
        Column(Modifier.fillMaxSize().padding(24.dp, 8.dp, 24.dp, 20.dp).needs(store), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                if (words) Lyrics(store, music, now, ::seek) else Cover(store, music, Modifier.aspectRatio(1f, true).clip(RoundedCornerShape(18.dp)))
            }
            Column(Modifier.fillMaxWidth()) {
                Words(music.title, 28, bold = true, lines = 2)
                Words(music.artist, color = Ink.quiet, lines = 1)
            }
            Column {
                Slide(now.toFloat(), music.len_ms.toFloat().coerceAtLeast(1f), "Position", change = { seek = it }) { seek?.let { seek(it.toDouble()) } }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Words(minutes(now), 13, color = Ink.quiet); Words(minutes(music.len_ms), 13, color = Ink.quiet) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(26.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(Icons.prev, "Previous song", size = 30.dp) { scope.launch { store.act("skip") { put("by", -1) } } }
                Box(Modifier.size(72.dp).clip(CircleShape).background(Ink.text).clickable(role = Role.Button) { scope.launch { store.act("play") { put("on", !music.playing) } } }, Alignment.Center) { Sign(if (music.playing) Icons.pause else Icons.play, 32.dp, Ink.page, if (music.playing) "Pause" else "Play") }
                IconButton(Icons.next, "Next song", size = 30.dp) { scope.launch { store.act("skip") { put("by", 1) } } }
            }
            val controls = store.parts?.controls
            controls?.tiles?.find { it.id == "vol" }?.let { Level(store, it) }
            if (!controls?.outputs.isNullOrEmpty()) Outputs(store, controls.outputs)
            Pill(if (words) "Show the picture" else "Show the lyrics", Look.PLAIN) { words = !words }
        }
    }
}

@Composable
private fun Lyrics(store: Store, music: Music, now: Double, seek: (Double) -> Unit) {
    var lines by remember { mutableStateOf<List<Lyric>?>(null) }
    LaunchedEffect(music.title, music.artist) { lines = null; lines = store.fetch<List<Lyric>>("lyrics", true).orEmpty() }
    val all = lines ?: return Waits()
    if (all.isEmpty()) return Empty("No lyrics were found for this song.")
    val at = all.indexOfLast { it.at_ms <= now }
    val list = rememberLazyListState()
    LaunchedEffect(at) { if (at >= 0) list.animateScrollToItem(at) }
    LazyColumn(Modifier.fillMaxSize(), list) {
        itemsIndexed(all) { n, line -> Words(line.text, 24, Modifier.fillMaxWidth().clickable(role = Role.Button) { seek(line.at_ms) }.padding(vertical = 8.dp), bold = true, color = if (n == at) Ink.text else Ink.quiet) }
    }
}
