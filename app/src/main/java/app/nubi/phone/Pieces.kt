package app.nubi.phone

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import java.io.File
import java.util.Date
import kotlinx.coroutines.delay

// What the pages of tools, controls and settings share.

@Composable fun hub() = (LocalContext.current.applicationContext as NubiApp).hub

/** One line of a list: a sign, words, and words below. */
@Composable
fun Entry(icon: ImageVector, title: String, detail: String = "", warn: Boolean = false, enabled: Boolean = true, end: @Composable () -> Unit = {}, onClick: (() -> Unit)? = null) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).then(if (onClick == null) Modifier else Modifier.clickable(enabled, role = Role.Button, onClick = onClick)).heightIn(min = 60.dp).padding(8.dp, 9.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Sign(icon, color = if (warn) Ink.warn else Ink.text)
        Column(Modifier.weight(1f)) {
            Words(title, bold = true)
            if (detail.isNotEmpty()) Words(detail, 15, color = Ink.quiet)
        }
        end()
    }

/** The same, and it opens a page. */
@Composable
fun Goes(icon: ImageVector, title: String, detail: String = "", warn: Boolean = false, onClick: () -> Unit) = Entry(icon, title, detail, warn, end = { Sign(Icons.go, 18.dp, Ink.quiet) }, onClick = onClick)

@Composable
fun Toggle(title: String, on: Boolean, detail: String = "", icon: ImageVector? = null, change: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).toggleable(on, role = Role.Switch, onValueChange = change).heightIn(min = 56.dp).padding(8.dp, 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        if (icon != null) Sign(icon)
        Column(Modifier.weight(1f)) {
            Words(title, bold = true)
            if (detail.isNotEmpty()) Words(detail, 15, color = Ink.quiet)
        }
        Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = Ink.ok, checkedThumbColor = Ink.page, uncheckedTrackColor = Ink.track, uncheckedThumbColor = Ink.page, uncheckedBorderColor = Color.Transparent))
    }

/** A few words to choose one of. */
@Composable
fun Choose(names: List<String>, now: Int, choose: (Int) -> Unit) = Row(Modifier.fillMaxWidth().background(Ink.tile, CircleShape).padding(3.dp)) {
    names.forEachIndexed { n, name ->
        Box(Modifier.weight(1f).clip(CircleShape).background(if (n == now) Ink.text else Ink.tile).selectable(n == now, role = Role.RadioButton) { choose(n) }.heightIn(min = 48.dp), Alignment.Center) {
            Words(name, 16, bold = n == now, color = if (n == now) Ink.page else Ink.quiet, center = true)
        }
    }
}

@Composable
fun Small(text: String, modifier: Modifier = Modifier, warn: Boolean = false, center: Boolean = false) = Words(text, 15, modifier.fillMaxWidth().padding(8.dp, 4.dp), color = if (warn) Ink.warn else Ink.quiet, center = center)

@Composable
fun Empty(text: String) = Words(text, modifier = Modifier.fillMaxWidth().padding(20.dp, 44.dp), color = Ink.quiet, center = true)

@Composable
fun Waits() = Box(Modifier.fillMaxWidth().padding(vertical = 44.dp), Alignment.Center) { CircularProgressIndicator(color = Ink.quiet) }

/** `mark`: a line across, for example how much of the time is over. */
@Composable
fun Bar(part: Float, color: Color, mark: Float? = null) {
    val track = Ink.track
    val text = Ink.text
    Box(Modifier.fillMaxWidth().height(12.dp).drawBehind {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = round)
        drawRoundRect(color, size = Size(size.width * part.coerceIn(0f, 1f), size.height), cornerRadius = round)
        if (mark != null) drawRect(text, Offset(size.width * mark - 1.dp.toPx(), -3.dp.toPx()), Size(2.dp.toPx(), size.height + 6.dp.toPx()))
    })
}

/** The PC as the store knows it. */
@Composable
fun MyPc(store: Store, width: Dp, modifier: Modifier = Modifier, mood: Mood? = null) =
    Ghost(mood ?: store.mood, width, modifier, lit = store.pc == Pc.AWAKE || mood != null && mood != Mood.LOCKED, grey = store.pc == Pc.OFFLINE && !store.trying, body = if (store.laptop) Body.LAPTOP else Body.DESK, arc = arcs[store.saved.arc.coerceIn(arcs.indices)].second)

/** The top of a tab: title, one line below, something to press, and the PC, which opens the list of PCs. */
@Composable
fun Head(store: Store, title: String, detail: String = "", more: @Composable () -> Unit = {}) {
    val hub = hub()
    Row(Modifier.hanging(28.dp).padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Words(title, 26, Modifier.semantics { heading() }, bold = true)
            val silent = store.silent
            if (silent != null) Words(silent, 15, color = if (store.trying) Ink.quiet else Ink.warn) else if (detail.isNotEmpty()) Words(detail, 15, color = Ink.quiet)
        }
        more()
        Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { hub.go("pcs") }.semantics { contentDescription = "${store.name}. Choose a PC" }) { MyPc(store, 60.dp) }
    }
}

/** A tab: its top stays, the rest scrolls. */
@Composable
fun TabPage(top: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize()) {
    top()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 14.dp, 16.dp, 28.dp), content = content)
}

/** A page that was opened from another one, with everything in one scroll. */
@Composable
fun Scrolls(title: String, end: @Composable () -> Unit = {}, foot: @Composable ColumnScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    val hub = hub()
    Sheet({ Top(title, hub::back, end = end) }, foot) { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 4.dp, 16.dp, 28.dp), content = content) }
}

/** The buttons at the bottom of a page. */
@Composable
fun Foot(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally, content)

/** A part that cannot be used while the PC is away. It stays to be read and to be scrolled. */
@Composable
fun Modifier.needs(store: Store): Modifier = if (store.silent == null) this else alpha(0.5f).pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { if (it.changedToUp()) it.consume() } }
}

/** A question before something that cannot be taken back. */
@Composable
fun Sure(title: String, text: String, yes: String, no: String = "Cancel", close: () -> Unit, onYes: () -> Unit) = AlertDialog(
    close, { TextButton({ close(); onYes() }) { Words(yes, bold = true, color = Ink.bad) } }, dismissButton = { TextButton(close) { Words(no) } },
    title = { Words(title, 20, bold = true) }, text = { Words(text) },
)

/** The time now, again every `every` milliseconds. */
@Composable
fun ticking(every: Long): Long {
    val now by produceState(System.currentTimeMillis(), every) { while (true) { delay(every); value = System.currentTimeMillis() } }
    return now
}

/** The time today, else the day. */
fun clock(context: Context, ms: Long): String = if (DateUtils.isToday(ms)) DateFormat.getTimeFormat(context).format(Date(ms)) else day(context, ms, "dMMM")
fun day(context: Context, ms: Long, parts: String) = DateFormat.format(DateFormat.getBestDateTimePattern(context.resources.configuration.locales[0], parts), ms).toString()
@Composable fun clock(ms: Double) = clock(LocalContext.current, ms.toLong())
@Composable fun bytes(n: Double): String = Formatter.formatShortFileSize(LocalContext.current, n.toLong())
fun minutes(ms: Double) = DateUtils.formatElapsedTime((ms / 1000).toLong()).removePrefix("0")

fun Hub.copy(text: String, word: String = "Copied to this phone") {
    app.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Nubi", text))
    said = word
}

fun Hub.browse(link: String) {
    try { app.startActivity(Intent(Intent.ACTION_VIEW, link.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: android.content.ActivityNotFoundException) { problem = "This phone has no app for this link" }
}

/** Puts data where another app may read it, under its own name. */
fun lend(context: Context, data: ByteArray, name: String): File = File(File(shared(context), System.nanoTime().toString()).apply { mkdirs() }, safeName(name)).apply { writeBytes(data) }
fun link(context: Context, file: File) = FileProvider.getUriForFile(context, "app.nubi.phone.shared", file)
