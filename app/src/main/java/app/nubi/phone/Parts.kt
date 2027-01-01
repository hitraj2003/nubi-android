package app.nubi.phone

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun Sign(icon: ImageVector, size: Dp = 24.dp, color: Color = Ink.text, name: String? = null, modifier: Modifier = Modifier) = Icon(icon, name, modifier.size(size), color)

@Composable
fun Logo(provider: Provider, modifier: Modifier = Modifier) =
    if (provider == Provider.CODEX) Sign(Icons.codex, 20.dp, Ink.codex, provider.title, modifier) else Sign(Icons.claude, 20.dp, Ink.claude, provider.title, modifier)

@Composable
fun IconButton(icon: ImageVector, name: String, color: Color = Ink.text, size: Dp = 24.dp, fill: Color = Color.Transparent, onClick: () -> Unit) =
    Box(Modifier.size(48.dp).clip(CircleShape).background(fill).clickable(role = Role.Button, onClick = onClick), Alignment.Center) { Sign(icon, size, color, name) }

enum class Look { MAIN, TILE, PLAIN }

@Composable
fun Pill(text: String, look: Look = Look.TILE, icon: ImageVector? = null, enabled: Boolean = true, color: Color? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val ink = color ?: if (look == Look.MAIN) Ink.onAct else Ink.text
    val fill = when (look) { Look.MAIN -> Ink.act; Look.TILE -> Ink.tile; Look.PLAIN -> Color.Transparent }
    Row(
        modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f).clip(CircleShape).background(fill).clickable(enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = if (look == Look.PLAIN) 48.dp else 56.dp).padding(horizontal = 20.dp, vertical = 8.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (icon != null) Sign(icon, color = ink)
        Words(text, bold = look != Look.PLAIN, color = ink, center = true)
    }
}

@Composable
fun Heading(text: String) = Words(text, 15, Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 26.dp, bottom = 8.dp).semantics { heading() }, bold = true, color = Ink.quiet)

/** A card that can be tapped: an agent that needs you, an answer to choose. */
@Composable
fun Card(radius: Dp, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(radius)).background(Ink.need).clickable(enabled, role = Role.Button, onClick = onClick), content = content)

@Composable
fun NeedCard(agent: Agent, pc: String = "", onClick: () -> Unit) = Card(22.dp, onClick) {
    // With large text the name needs the whole line.
    val large = LocalDensity.current.fontScale > 1.3f
    Column(Modifier.padding(18.dp, 16.dp), Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Logo(agent.provider)
            Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                Words(agent.name, 15, Modifier.weight(1f, false), bold = true, lines = 1)
                if (pc.isNotEmpty()) Words(pc, 15, color = Ink.quiet, lines = 1)
            }
            if (!large) Words("Waiting ${ago(agent.since)}", 15, color = Ink.warn)
        }
        if (large) Words("Waiting ${ago(agent.since)}", 15, color = Ink.warn)
        Words(if (agent.state == Agent.State.PERMISSION) "Wants your OK" else agent.questions.firstOrNull()?.question ?: "Asks something on the PC", 20, bold = true)
        if (agent.state == Agent.State.PERMISSION) Words(agent.command.replace('\n', ' '), 14, lines = 1, mono = true)
    }
}

/** The shape that hangs from the top edge, like the notch on the PC. */
@Composable
fun Modifier.hanging(radius: Dp): Modifier {
    val fill = Brush.verticalGradient(listOf(Ink.from, Ink.to))
    val edge = Ink.edge
    return fillMaxWidth().drawBehind {
        val round = CornerRadius(radius.toPx())
        val shape = Path().apply { addRoundRect(RoundRect(size.toRect(), bottomLeft = round, bottomRight = round)) }
        translate(top = 1.dp.toPx()) { drawPath(shape, edge) }
        drawPath(shape, fill)
    }.statusBarsPadding()
}

/** The top of a page that was opened from another one. */
@Composable
fun Top(title: String, back: () -> Unit, under: String = "", warn: Boolean = false, end: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().background(Ink.page).statusBarsPadding().padding(8.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(Icons.back, "Back", onClick = back)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Words(title, bold = true, lines = 1, modifier = Modifier.semantics { heading() })
            if (under.isNotEmpty()) Words(under, 13, color = if (warn) Ink.warn else Ink.quiet, lines = 1)
        }
        // As wide as "Back" at least, so that the title stays in the middle.
        Box(Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp), Alignment.Center) { end() }
    }

/** What the phone's owner said to the agent. */
@Composable
fun Mine(text: String) = Box(Modifier.fillMaxWidth(), Alignment.CenterEnd) {
    // At most 300 dp, so it stays on its own side.
    Words(text, modifier = Modifier.widthIn(max = 300.dp).background(Ink.tile, RoundedCornerShape(20.dp)).padding(16.dp, 11.dp))
}

/** `send` answers false when it did not work; then what was typed stays. */
@Composable
fun Reply(hint: String, silent: String?, modifier: Modifier = Modifier, send: suspend (String) -> Boolean) {
    var draft by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ready = draft.isNotBlank() && !busy && silent == null
    Row(
        modifier.fillMaxWidth().background(Ink.row, RoundedCornerShape(26.dp)).border(1.dp, Ink.edge, RoundedCornerShape(26.dp)).padding(start = 18.dp, top = 4.dp, end = 4.dp, bottom = 4.dp),
        Arrangement.spacedBy(8.dp), Alignment.Bottom,
    ) {
        Field(draft, { draft = it }, silent ?: hint, Modifier.weight(1f).padding(vertical = 12.dp), lines = 5)
        Box(
            Modifier.alpha(if (ready) 1f else 0.4f).size(48.dp).clip(CircleShape).background(Ink.act).clickable(ready, role = Role.Button) {
                busy = true
                scope.launch { try { if (send(draft.trim())) draft = "" } finally { busy = false } }
            },
            Alignment.Center,
        ) { Sign(Icons.up, color = Ink.onAct, name = "Send") }
    }
}

/** What goes to an agent has 4000 characters at most. */
@Composable
fun Field(text: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, lines: Int = 1, min: Int = 1, mono: Boolean = false, most: Int = 4000, secret: Boolean = false, done: (() -> Unit)? = null) =
    BasicTextField(text, { onChange(it.take(most)) }, modifier.semantics { contentDescription = hint }, textStyle = type(if (mono) 15 else 17, mono = mono).copy(color = Ink.text), cursorBrush = SolidColor(Ink.text), singleLine = lines == 1, maxLines = lines, minLines = min,
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = if (secret) KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Go) else if (done == null && !mono) KeyboardOptions(KeyboardCapitalization.Sentences) else if (done == null) KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false) else KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { done?.invoke() })) { field ->
        Box { if (text.isEmpty()) Words(hint, if (mono) 15 else 17, color = Ink.quiet, mono = mono); field() }
    }

/** A page with its buttons at the bottom, above the keyboard. */
@Composable
fun Sheet(top: @Composable () -> Unit = {}, foot: @Composable ColumnScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().background(Ink.page).navigationBarsPadding().imePadding()) {
        top()
        Column(Modifier.weight(1f), content = content)
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally, foot)
    }

/** One thing said on a whole page: the ghost, a title, a sentence. */
@Composable
fun Say(mood: Mood, title: String, text: String, warn: Boolean = false, small: Boolean = false) {
    Ghost(mood, if (small) 130.dp else 260.dp, Modifier.padding(top = 24.dp, bottom = 12.dp), lit = mood != Mood.LOCKED)
    Words(title, 30, Modifier.semantics { heading() }, bold = true, center = true)
    Spacer(Modifier.size(10.dp))
    // At most 320 dp: longer lines are hard to read in the middle.
    Words(text, modifier = Modifier.widthIn(max = 320.dp), color = if (warn) Ink.warn else Ink.quiet, center = true)
}
