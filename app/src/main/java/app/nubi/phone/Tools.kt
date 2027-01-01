package app.nubi.phone

import androidx.activity.compose.LocalActivity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put

/** `part`: its name in `Saved.parts`. */
enum class Tool(val part: String, val title: String, val detail: String = "") {
    CLIPS("clips", "Clipboard", "Copied on the PC. Tap to copy it here."), TERMINAL("terminal", "Terminal"), TIMER("timer", "Timer"), NOTE("note", "Note"), SHELF("shelf", "Shelf", "Files you keep at hand on the PC"), HEALTH("health", "PC health", "Right now")
}

@Composable
fun ToolsPage(store: Store) {
    val prefs = hub().prefs
    // The one used last opens first.
    var last by remember { mutableStateOf(prefs.getString("tool", null)) }
    val there = Tool.entries.filter { store.has(it.part) }
    val tool = there.find { it.part == last } ?: there.firstOrNull() ?: return
    TabPage({ Head(store, tool.title, tool.detail) }) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 14.dp), Arrangement.spacedBy(4.dp)) {
            there.forEach { one ->
                val place = remember { BringIntoViewRequester() }
                // The one that is open can be beyond the edge.
                LaunchedEffect(one == tool) { if (one == tool) place.bringIntoView() }
                Box(Modifier.bringIntoViewRequester(place).clip(CircleShape).background(if (one == tool) Ink.tile else Ink.page).selectable(one == tool, role = Role.Tab) { last = one.part; prefs.edit().putString("tool", last).apply() }.heightIn(min = 48.dp).padding(horizontal = 16.dp), Alignment.Center) { Words(one.title, bold = one == tool) }
            }
        }
        key(store.id, tool) {
            when (tool) { Tool.CLIPS -> Clips(store); Tool.TERMINAL -> TerminalCard(store); Tool.TIMER -> TimerTool(store); Tool.NOTE -> NoteTool(store); Tool.SHELF -> Shelf(store); Tool.HEALTH -> HealthTool(store) }
        }
    }
}

/** Android's own pages for files and photos. While one is open the app was not left. */
@Composable
private fun <I, O> picker(contract: androidx.activity.result.contract.ActivityResultContract<I, O>, got: (O) -> Unit): (I) -> Unit {
    val hub = hub()
    val open = rememberLauncherForActivityResult(contract) { hub.proving = false; got(it) }
    return { hub.proving = true; try { open.launch(it) } catch (_: android.content.ActivityNotFoundException) { hub.proving = false; hub.problem = "This phone has no app for that" } }
}

// Clipboard

@Composable
private fun Clips(store: Store) {
    val hub = hub()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    fun run(what: suspend () -> Unit) { if (!busy) { busy = true; scope.launch { try { what() } finally { busy = false } } } }
    suspend fun send(data: ByteArray, kind: String) { if (store.put("clip", data, "", kind)) hub.said = "Now on ${store.name}" }
    val photo = picker(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) run {
        val data = jpeg(context, uri)
        if (data == null) hub.problem = "This photo could not be read" else send(data, "image")
    } }
    val clipboard = context.getSystemService(ClipboardManager::class.java)

    fun copy(clip: Clip) = run {
        if (clip.kind == "image") {
            val data = store.load("clip", clip.id) ?: return@run
            val file = withContext(Dispatchers.IO) { lend(context, data, if (data.size > 1 && data[0] == 0x89.toByte()) "image.png" else "image.jpg") }
            clipboard.setPrimaryClip(ClipData.newUri(context.contentResolver, "Nubi", link(context, file)))
            hub.said = "Copied to this phone"
        } else hub.copy(if (clip.more) store.load("clip", clip.id)?.decodeToString() ?: return@run else clip.text)
    }

    Column(Modifier.needs(store), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        Words("Send to ${store.name}", 15, Modifier.fillMaxWidth().padding(horizontal = 4.dp), bold = true, color = Ink.quiet)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("Paste", icon = Icons.clip, enabled = !busy, modifier = Modifier.weight(1f)) {
                val text = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                if (text.isNullOrEmpty()) hub.said = "Nothing is copied on this phone" else run { send(text.encodeToByteArray(), "text") }
            }
            Pill("Photo", icon = Icons.photo, enabled = !busy, modifier = Modifier.weight(1f)) { photo(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        }
        if (busy) Small("One moment", center = true)
        val clips = store.parts?.clips.orEmpty()
        clips.forEach { clip ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ink.row).clickable(!busy, "Copy to this phone", Role.Button) { copy(clip) }.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                Words(listOfNotNull(if (clip.mine) "From this phone" else null, clock(clip.at_ms), if (clip.kind == "image") clip.bytes?.let { bytes(it) } else null).joinToString(), 13, color = Ink.quiet)
                when (clip.kind) {
                    "image" -> {
                        LaunchedEffect(clip.id) { store.picture("clip", clip.id) }
                        val image = store.pictures["clip ${clip.id}"]
                        // At most 180 dp high, so that a tall picture does not fill the page.
                        if (image != null) Image(image, "Image", Modifier.heightIn(max = 180.dp).clip(RoundedCornerShape(12.dp))) else Words("Image")
                    }
                    "color" -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        runCatching { Color(clip.text.trim().toColorInt()) }.getOrNull()?.let { Box(Modifier.size(28.dp).background(it, RoundedCornerShape(8.dp))) }
                        Words(clip.text, 15, mono = true)
                    }
                    else -> Words(clip.text, if (clip.kind == "code") 15 else 17, lines = 6, mono = clip.kind == "code")
                }
            }
        }
        if (clips.isEmpty()) Empty("Nothing copied yet. What you copy on ${store.name} shows up here.")
        Small("What is marked as private on the PC, such as passwords, stays there.", center = true)
    }
}

/** Upright and at most 16 megapixels: larger ones do not fit in the memory of every phone. */
private suspend fun jpeg(context: android.content.Context, uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
    runCatching {
        val most = 16_000_000.0
        val image = if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { it, info, _ ->
            it.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val k = sqrt(most / (info.size.width.toDouble() * info.size.height))
            if (k < 1) it.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
        } else context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 2 })!! }
        ByteArrayOutputStream().also { image.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }.getOrNull()
}

// Timer

@Composable
private fun TimerTool(store: Store) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var chosen by rememberSaveable { mutableIntStateOf(25) }
    var busy by remember { mutableStateOf(false) }
    val now = ticking(500)
    val ends = store.parts?.timer?.ends_ms?.toLong()?.takeIf { it > now }
    val left = if (ends != null) ends - now else chosen * 60_000L
    Column(Modifier.needs(store), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        val track = Ink.track
        val warn = Ink.warn
        // Round, so it cannot hug what is in it: at most 200 dp, so that Start is in sight.
        Box(Modifier.widthIn(max = 200.dp).fillMaxWidth().aspectRatio(1f).padding(9.dp), Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(track, style = Stroke(18.dp.toPx()))
                drawArc(warn, -90f, 360f * (left / 3_600_000f).coerceAtMost(1f), false, style = Stroke(18.dp.toPx(), cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Words(minutes(left + 999.0), 40, bold = true, lines = 1)
                Words("${if (ends == null) "Until" else "Ends"} ${clock(context, now + left)}", color = Ink.quiet)
            }
        }
        if (ends == null) {
            Slide(chosen.toFloat(), 60f, "Minutes", color = Ink.warn, change = { chosen = it.roundToInt().coerceAtLeast(1) })
            Choose(listOf("5", "15", "25", "45"), listOf(5, 15, 25, 45).indexOf(chosen)) { chosen = listOf(5, 15, 25, 45)[it] }
        }
        Pill(if (ends == null) "Start" else "Stop", Look.MAIN, enabled = !busy) {
            busy = true
            scope.launch {
                try {
                    val minutes = chosen
                    if (ends != null) { if (store.act("timer")) Notices.ringNot(context, store.id) }
                    else if (store.act("timer") { put("minutes", minutes) }) Notices.ringIn(context, minutes, store.id, store.name)
                } finally { busy = false }
            }
        }
        Small(if (Notices.allowed(context)) "Rings on the PC, and on this phone when it was started here." else "Rings on the PC. Allow notifications in the settings of Nubi, and it rings here too.", center = true)
    }
}

// Note

@Composable
private fun NoteTool(store: Store) {
    val hub = hub()
    val note = store.parts?.note ?: return Empty("The note shows up when the PC is back.")
    // `base`: what the text here comes from.
    var base by remember { mutableStateOf(note) }
    var text by remember { mutableStateOf(note.text) }
    fun save() {
        if (text == base.text || store.silent != null || store.parts?.note?.version != base.version) return
        val (now, version) = text to base.version
        // Refused when it changed on the PC at the same time; then the two buttons show.
        hub.scope.launch { store.get("note", true) { put("text", now); put("version", version) } }
    }
    LaunchedEffect(note) { if (text == base.text || text == note.text) { base = note; text = note.text } }
    // A moment after the last letter, and when the page is left.
    LaunchedEffect(text) { delay(1000); save() }
    DisposableEffect(Unit) { onDispose { save() } }
    Column(Modifier.needs(store), Arrangement.spacedBy(12.dp)) {
        Field(text, { text = it }, "Write something", Modifier.fillMaxWidth().background(Ink.row, RoundedCornerShape(24.dp)).padding(20.dp), lines = Int.MAX_VALUE, min = 10, most = 100_000)
        if (note.version != base.version && text != base.text && text != note.text) {
            Small("The note was changed on the PC meanwhile.", warn = true)
            Pill("Keep what is here") { base = note; save() }
            Pill("Take the one from the PC", Look.PLAIN) { base = note; text = note.text }
        } else Small("The same note as in the notch on ${store.name}.")
    }
}

// Shelf

@Composable
private fun Shelf(store: Store) {
    val hub = hub()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf("") }
    var ready by remember { mutableStateOf<File?>(null) }
    fun run(name: String, what: suspend () -> Unit) { if (busy.isEmpty()) { busy = name; scope.launch { try { what() } finally { busy = "" } } } }
    val choose = picker(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) run("put") {
            val file = withContext(Dispatchers.IO) { runCatching { read(context, uri) }.getOrNull() }
            if (file == null) hub.problem = "This file could not be read, or it is larger than 50 MB"
            else if (store.put("shelf", file.second, file.first, "file")) hub.said = "Now on ${store.name}"
        }
    }
    val save = picker(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val file = ready
        if (uri != null && file != null) run("save") {
            val done = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(uri)!!.use { to -> file.inputStream().use { it.copyTo(to) } } }.isSuccess }
            if (done) { ready = null; hub.said = "Saved" } else hub.problem = "The file could not be saved"
        }
    }
    Column(Modifier.needs(store), Arrangement.spacedBy(10.dp)) {
        val files = store.parts?.shelf.orEmpty()
        files.forEach { file ->
            LaunchedEffect(file.id) { if (file.picture) store.picture("shelf", file.id) }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ink.row).clickable(busy.isEmpty(), "Get it on this phone", Role.Button) {
                run(file.id) { store.load("shelf", file.id)?.let { data -> ready = withContext(Dispatchers.IO) { lend(context, data, file.name) } } }
            }.padding(12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)), Alignment.Center) { store.pictures["shelf ${file.id}"]?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } ?: Sign(Icons.file) }
                Column(Modifier.weight(1f)) {
                    Words(file.name, bold = true, lines = 1)
                    Words(if (busy == file.id) "Fetching" else bytes(file.bytes), 15, color = Ink.quiet)
                }
                Sign(Icons.dl, 20.dp, Ink.quiet)
            }
        }
        if (files.isEmpty()) Empty("The shelf is empty.")
        Pill(if (busy == "put") "Sending" else "Put a file on the shelf", icon = Icons.plus, enabled = busy.isEmpty()) { choose(arrayOf("*/*")) }
    }
    ready?.let { file ->
        AlertDialog({ ready = null }, { TextButton({ save(file.name) }) { Words("Save", bold = true) } }, dismissButton = {
            TextButton({
                val uri = link(context, file)
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(context.contentResolver.getType(uri) ?: "*/*").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
                ready = null
            }) { Words("Share", bold = true) }
        }, title = { Words(file.name, 20, bold = true) }, text = { Words("It stays on the shelf of the PC too.") })
    }
}

private fun read(context: android.content.Context, uri: Uri): kotlin.Pair<String, ByteArray> {
    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "File"
    val out = ByteArrayOutputStream()
    context.contentResolver.openInputStream(uri)!!.use { from ->
        val part = ByteArray(65536)
        while (true) { val n = from.read(part); if (n < 0) break; out.write(part, 0, n); check(out.size() <= Store.MOST) }
    }
    return name to out.toByteArray()
}

// PC health

@Composable
private fun HealthTool(store: Store) {
    val it = store.parts?.health ?: return Empty("The numbers show up when the PC is back.")
    val ok = Ink.ok
    Column(Modifier.padding(4.dp).alpha(if (store.silent == null) 1f else 0.5f), Arrangement.spacedBy(12.dp)) {
        Fact("Processor", if (it.cpu < 60) "Runs calmly" else if (it.cpu < 85) "Busy" else "Very busy", "${it.cpu.roundToInt()}%")
        // A drawing has no size of its own: 90 dp high.
        if (it.cpu_log.size > 1) Canvas(Modifier.fillMaxWidth().height(90.dp)) {
            val line = Path()
            it.cpu_log.forEachIndexed { n, v ->
                val x = size.width * n / (it.cpu_log.size - 1)
                val y = 6 + (size.height - 12) * (1 - v.coerceIn(0.0, 100.0).toFloat() / 100)
                if (n == 0) line.moveTo(x, y) else line.lineTo(x, y)
            }
            drawPath(Path().apply { addPath(line); lineTo(size.width, size.height); lineTo(0f, size.height); close() }, ok.copy(alpha = 0.2f))
            drawPath(line, ok, style = Stroke(2.5.dp.toPx(), join = StrokeJoin.Round))
        }
        Spacer(Modifier.size(8.dp))
        val memory = (it.mem_used / it.mem_all.coerceAtLeast(1.0)).toFloat()
        Fact("Memory", "${bytes(it.mem_used)} of ${bytes(it.mem_all)} in use", "${(memory * 100).roundToInt()}%")
        Bar(memory, if (memory > 0.9f) Ink.warn else ok)
        Spacer(Modifier.size(8.dp))
        val disk = 1 - (it.disk_free / it.disk_all.coerceAtLeast(1.0)).toFloat()
        Fact("Disk", "of ${bytes(it.disk_all)}", "${bytes(it.disk_free)} free")
        Bar(disk, if (disk > 0.9f) Ink.warn else ok)
    }
}

@Composable
private fun Fact(name: String, detail: String, value: String) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
    Column(Modifier.weight(1f)) { Words(name, bold = true); Words(detail, 15, color = Ink.quiet) }
    Words(value, 26, bold = true)
}

// Terminal

@Composable
private fun TerminalCard(store: Store) {
    val hub = hub()
    val scope = rememberCoroutineScope()
    val activity = LocalActivity.current as MainActivity
    val on = store.can?.terminal == true
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().needs(store).background(Ink.row, RoundedCornerShape(24.dp)).padding(20.dp), Arrangement.spacedBy(8.dp)) {
        Words(if (on) "A real terminal on ${store.name}" else "The terminal is off", 20, bold = true)
        Words(if (on) "It runs what you type, without asking again. The PC shows that it is open and can close it." else "It can run anything, so it is turned on at the PC: open Nubi, then Connections, then Phone, and switch on Terminal.", color = Ink.quiet)
        if (on) Pill("Open ${proof()}", Look.MAIN, proofIcon(), !busy, modifier = Modifier.padding(top = 10.dp)) {
            busy = true
            scope.launch { try { if (activity.isOwner("Open a terminal on ${store.name}") && store.act("term-open")) hub.go("terminal", pc = store.id) } finally { busy = false } }
        }
    }
}

/** Away from the app or without the PC it is over: opening it asks for the proof again. */
@Composable
fun TerminalPage(store: Store) {
    val hub = hub()
    val scope = rememberCoroutineScope()
    var line by rememberSaveable { mutableStateOf("") }
    val past = remember { mutableStateListOf<String>() }
    var at by remember { mutableIntStateOf(0) }
    val gone = store.silent != null || store.can?.terminal != true
    LaunchedEffect(gone) { if (gone) hub.pages = hub.pages.filter { it.kind != "terminal" } }
    // Android also takes the page away to build it again, for example when it turns dark. Then it is still in `pages`.
    DisposableEffect(Unit) { onDispose { if (hub.pages.none { it.kind == "terminal" }) store.endTerminal() } }
    fun press(key: String) { scope.launch { store.act("term-key") { put("key", key) } } }
    fun move(by: Int) { if (past.isNotEmpty()) { at = (at + by).coerceIn(0, past.size); line = past.getOrElse(at) { "" } } }
    fun run() {
        val text = line
        // Kept until the PC took it.
        scope.launch { if (store.act("term-type") { put("text", text) }) { if (text.isNotEmpty()) past.add(text); at = past.size; if (line == text) line = "" } }
    }
    Sheet({ Top("Terminal", hub::back, store.name) }, {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.spacedBy(6.dp)) {
            listOf<kotlin.Pair<String, () -> Unit>>("Esc" to { press("esc") }, "Tab" to { press("tab") }, "Ctrl C" to { press("ctrl-c") }, "Up" to { move(-1) }, "Down" to { move(1) }).forEach { (name, action) ->
                Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Ink.tile).clickable(role = Role.Button, onClick = action).heightIn(min = 48.dp), Alignment.Center) { Words(name, 15, lines = 1) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp, 0.dp, 12.dp, 12.dp).background(Ink.row, CircleShape).padding(start = 18.dp, top = 4.dp, end = 4.dp, bottom = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Field(line, { line = it }, "Type a command", Modifier.weight(1f), mono = true, done = ::run)
            Box(Modifier.size(48.dp).clip(CircleShape).background(Ink.act).clickable(role = Role.Button, onClick = ::run), Alignment.Center) { Sign(Icons.up, color = Ink.onAct, name = "Run") }
        }
    }) {
        SelectionContainer { Words(store.terminal, 13, Modifier.fillMaxSize().verticalScroll(rememberScrollState(), reverseScrolling = true).padding(16.dp), mono = true) }
    }
}
