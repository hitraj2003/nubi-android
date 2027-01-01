package app.nubi.phone

import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Colors of docs/mockups/2026-12-30-phone-app.html: dark first, then light. */
class Inks(val dark: Boolean) {
    private fun pair(dark: Long, light: Long) = Color(if (this.dark) dark else light)
    val from = pair(0xff0d0c0b, 0xfffdfcfa); val to = pair(0xff2a2621, 0xffefe9dd); val page = pair(0xff171513, 0xfff8f5ee)
    val tile = pair(0xff39342d, 0xffe6dfd1); val row = pair(0xff262320, 0xffefe9dd); val edge = pair(0x2bfff0d2, 0x26281e0a)
    val text = pair(0xfff7f2e8, 0xff1d1b17); val quiet = pair(0xffb9b0a1, 0xff635d52)
    val track = pair(0xff4d463d, 0xffd0c7b6); val ok = pair(0xff4cd964, 0xff1b7049)
    val act = Color(0xfff5c842); val onAct = Color(0xff3a2e05)
    val warn = pair(0xffff9640, 0xff8a5500); val bad = pair(0xffff7f78, 0xffa83c38)
    val need = pair(0xff4a3019, 0xfff7e0c2)
    val claude = pair(0xffe58b6d, 0xffa8482a); val codex = pair(0xff86acf5, 0xff2f5fb8)
}

/** The colors to choose from for the arc of a PC. */
val arcs = listOf("Orange" to Color(0xffdd7755), "Green" to Color(0xff3f9d8f), "Blue" to Color(0xff6a8fdc), "Yellow" to Color(0xffe0b02e), "Pink" to Color(0xffd9698f), "Violet" to Color(0xff9b7bf3))

private val LocalInk = staticCompositionLocalOf { Inks(true) }
val Ink: Inks @Composable get() = LocalInk.current

val Nubi = FontFamily(Font(R.font.nubi_400, FontWeight.Normal), Font(R.font.nubi_600, FontWeight.SemiBold))
val Mono = FontFamily(Font(R.font.mono))

@Composable
fun NubiTheme(dark: Boolean, content: @Composable () -> Unit) {
    val ink = Inks(dark)
    val base = if (ink.dark) darkColorScheme() else lightColorScheme()
    // For what Android draws itself: dialogs, the text cursor, the mark on selected text.
    val colors = base.copy(primary = ink.text, onPrimary = ink.page, surface = ink.page, onSurface = ink.text, surfaceContainerHigh = ink.to, onSurfaceVariant = ink.quiet, background = ink.page, onBackground = ink.text)
    // The pages are drawn for a phone 400 dp wide. On a narrower one all gets a little smaller, unless the person wants large text.
    val own = LocalDensity.current
    val fit = if (own.fontScale > 1.3f) 1f else (LocalConfiguration.current.screenWidthDp / 400f).coerceIn(0.92f, 1f)
    CompositionLocalProvider(LocalInk provides ink, LocalDensity provides Density(own.density * fit, own.fontScale)) { MaterialTheme(colors, content = content) }
}

/** Text in Nubi's own type. Sizes grow with the text size set on the phone. */
@Composable
fun Words(text: String, size: Int = 17, modifier: Modifier = Modifier, bold: Boolean = false, color: Color = Ink.text, lines: Int = Int.MAX_VALUE, center: Boolean = false, mono: Boolean = false, split: Boolean = false) =
    Text(text, modifier, color = color, maxLines = lines, overflow = TextOverflow.Ellipsis, textAlign = if (center) TextAlign.Center else null, style = type(size, bold, mono).let { if (split) it.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph) else it })

fun type(size: Int, bold: Boolean = false, mono: Boolean = false) = TextStyle(
    fontFamily = if (mono) Mono else Nubi, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, fontSize = size.sp,
    lineHeight = (if (mono) 1.5 else if (size >= 24) 1.15 else if (size >= 20) 1.27 else 1.35).em, letterSpacing = (if (size >= 24) -0.02 else if (size >= 20) -0.012 else 0.0).em,
)
