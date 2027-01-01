package app.nubi.phone

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

private val black = SolidColor(Color.Black)
private fun nodes(data: String) = PathParser().parsePathString(data).toNodes()
private fun line(data: String) = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
    .addPath(nodes(data), stroke = black, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round).build()
private fun solid(data: String) = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
    .addPath(nodes(data), pathFillType = PathFillType.EvenOdd, fill = black).build()

/** Several shapes: "L" is drawn as a line, "F" is filled. */
private fun mix(data: String) = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
    data.split('|').forEach { if (it[0] == 'F') addPath(nodes(it.drop(1)), fill = black) else addPath(nodes(it.drop(1)), stroke = black, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) }
}.build()

/** The icons of the mockup. */
object Icons {
    val pc = line("M5 4h14a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2zM8 20h8M12 16v4")
    val terminal = line("m5 7 5 5-5 5M12 18h7")
    val lock = line("M7 11h10a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2zM8 11V7a4 4 0 0 1 8 0v4")
    val battery = line("M4.500 7h12a2.500 2.500 0 0 1 2.500 2.500v5a2.500 2.500 0 0 1-2.500 2.500h-12A2.500 2.500 0 0 1 2 14.500v-5A2.500 2.500 0 0 1 4.500 7zM22 11v2M5.500 10v4M8.500 10v4")
    val charging = solid("M13 2 4 14h7l-1 8 9-12h-7z")
    val wifi = line("M5 12.500a10 10 0 0 1 14 0M8.500 16.500a5 5 0 0 1 7 0M2 8.800a15 15 0 0 1 20 0M12 20h.01")
    val globe = line("M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0zM3 12h18M12 3c3 3 3 15 0 18M12 3c-3 3-3 15 0 18")
    val back = line("m15 18-6-6 6-6")
    val go = line("m9 18 6-6-6-6")
    val close = line("M18 6 6 18M6 6l12 12")
    val plus = line("M12 5v14M5 12h14")
    val check = line("m5 12.500 4.500 4.500L19 7.500")
    val up = line("M12 19V5M5 12l7-7 7 7")
    val chat = line("M6 4h12a3 3 0 0 1 3 3v7a3 3 0 0 1-3 3h-6l-5 4v-4H6a3 3 0 0 1-3-3V7a3 3 0 0 1 3-3z")
    val file = line("M14 2H7a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7zM14 2v5h5M9 13h6M9 17h6")
    val scan = line("M4 8V6a2 2 0 0 1 2-2h2M16 4h2a2 2 0 0 1 2 2v2M20 16v2a2 2 0 0 1-2 2h-2M8 20H6a2 2 0 0 1-2-2v-2M9 9h6v6H9z")
    val finger = line("M5 11a7 7 0 0 1 14 0v2M8 19c1-2 1-4 1-7a3 3 0 0 1 6 0c0 4-.5 6-1.500 9M12 12c0 4-.3 6-1.500 9M5.500 16c.4-1 .5-2 .5-3.500M18.500 17l-.5 2")

    val air = mix("FM2 16.5 21 9.5c1-.4 1.2-1.6.3-2.1-.6-.3-1.3-.3-1.9 0L15 9.5 8 6 6 7l4.5 4L6 13l-2.5-1L2 13l2.5 2.5z")
    val airplay = mix("LM5 17H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2h-1|Fm12 15 5 6H7z|Lm12 15 5 6H7z")
    val awake = mix("LM5 9h11v5a5 5 0 0 1-5 5H10a5 5 0 0 1-5-5z|LM16 10h1.5a2.5 2.5 0 0 1 0 5H16M8 3v3M11 3v3M14 3v3")
    val bars = mix("LM4 20v-3M9 20v-7M14 20V9M19 20V4")
    val bell = mix("LM6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9M10.3 21a2 2 0 0 0 3.4 0")
    val bt = mix("Lm7 7 10 10-5 5V2l5 5L7 17")
    val calc = mix("LM7 3h10a2 2 0 0 1 2 2v14a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-14a2 2 0 0 1 2 -2z|LM8 7h8M8 12h.01M12 12h.01M16 12h.01M8 16h.01M12 16h.01M16 16h.01")
    val camera = mix("LM4 8h3l2-3h6l2 3h3a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V9a1 1 0 0 1 1-1z|LM8.5 13a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0z")
    val captions = mix("LM5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2z|LM7 11h4M13 11h4M7 15h7M16 15h1")
    val clip = mix("LM8 4h8a2 2 0 0 1 2 2v13a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2v-13a2 2 0 0 1 2 -2z|LM9 4V3h6v1M9 10h6M9 14h6")
    val dark = mix("LM3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z|FM12 3a9 9 0 0 1 0 18z|LM12 3a9 9 0 0 1 0 18z")
    val down = mix("Lm6 9 6 6 6-6")
    val emoji = mix("LM3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z|LM8 14a4.5 4.5 0 0 0 8 0M9 9.5h.01M15 9.5h.01")
    val face = mix("LM4 8V6a2 2 0 0 1 2-2h2M16 4h2a2 2 0 0 1 2 2v2M20 16v2a2 2 0 0 1-2 2h-2M8 20H6a2 2 0 0 1-2-2v-2M9 9v1M15 9v1M12 9v3.500h-1M9 15.500a4.500 4.500 0 0 0 6 0")
    val filter = mix("LM3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z|LM12 3v18M12 8l4.5-4M12 13l7-7M12 18l8.5-8.5")
    val focus = mix("FM12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9z")
    val gear = mix("LM9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0z|LM19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-2.8 1.2V21a2 2 0 1 1-4 0v-.1A1.7 1.7 0 0 0 9 19.4a1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1A1.7 1.7 0 0 0 3.1 14H3a2 2 0 1 1 0-4h.1A1.7 1.7 0 0 0 4.6 9a1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1A1.7 1.7 0 0 0 9 4.6 1.7 1.7 0 0 0 10 3.1V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1A1.7 1.7 0 0 0 19.4 9 1.7 1.7 0 0 0 20.9 10H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z")
    val grid = mix("LM5 3h3a2 2 0 0 1 2 2v3a2 2 0 0 1 -2 2h-3a2 2 0 0 1 -2 -2v-3a2 2 0 0 1 2 -2z|LM16 3h3a2 2 0 0 1 2 2v3a2 2 0 0 1 -2 2h-3a2 2 0 0 1 -2 -2v-3a2 2 0 0 1 2 -2z|LM5 14h3a2 2 0 0 1 2 2v3a2 2 0 0 1 -2 2h-3a2 2 0 0 1 -2 -2v-3a2 2 0 0 1 2 -2z|LM16 14h3a2 2 0 0 1 2 2v3a2 2 0 0 1 -2 2h-3a2 2 0 0 1 -2 -2v-3a2 2 0 0 1 2 -2z")
    val hot = mix("LM10 12a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z|LM16.2 7.8a6 6 0 0 1 0 8.4M7.8 16.2a6 6 0 0 1 0-8.4M19.1 4.9a10 10 0 0 1 0 14.2M4.9 19.1a10 10 0 0 1 0-14.2")
    val mic = mix("FM12 2h0a3 3 0 0 1 3 3v6a3 3 0 0 1 -3 3h0a3 3 0 0 1 -3 -3v-6a3 3 0 0 1 3 -3z|LM12 2h0a3 3 0 0 1 3 3v6a3 3 0 0 1 -3 3h0a3 3 0 0 1 -3 -3v-6a3 3 0 0 1 3 -3z|LM5 11a7 7 0 0 0 14 0M12 18v4")
    val minus = mix("LM5 12h14")
    val mono = mix("LM11 5 6 9H3v6h3l5 4z|LM15 12h6")
    val music = mix("LM9 18V5l12-2v13|LM3 18a3 3 0 1 0 6 0a3 3 0 1 0 -6 0z|LM15 16a3 3 0 1 0 6 0a3 3 0 1 0 -6 0z")
    val next = mix("FM13 6v12l8-6zM3 6v12l8-6z")
    val night = mix("FM7.5 12a4.5 4.5 0 1 0 9 0a4.5 4.5 0 1 0 -9 0z|LM7.5 12a4.5 4.5 0 1 0 9 0a4.5 4.5 0 1 0 -9 0z|LM12 2v2.5M12 19.5V22M2 12h2.5M19.5 12H22M4.9 4.9l1.8 1.8M17.3 17.3l1.8 1.8M4.9 19.1l1.8-1.8M17.3 6.7l1.8-1.8")
    val pause = mix("FM7.2 4h1.6a1.2 1.2 0 0 1 1.2 1.2v13.6a1.2 1.2 0 0 1 -1.2 1.2h-1.6a1.2 1.2 0 0 1 -1.2 -1.2v-13.6a1.2 1.2 0 0 1 1.2 -1.2z|FM15.2 4h1.6a1.2 1.2 0 0 1 1.2 1.2v13.6a1.2 1.2 0 0 1 -1.2 1.2h-1.6a1.2 1.2 0 0 1 -1.2 -1.2v-13.6a1.2 1.2 0 0 1 1.2 -1.2z")
    val pen = mix("LM4 20h4L19 9l-4-4L4 16zM13 7l4 4")
    val play = mix("FM7 4.5v15c0 .8.9 1.3 1.6.8l11.5-7.5c.6-.4.6-1.2 0-1.6L8.6 3.7C7.9 3.2 7 3.7 7 4.5z")
    val prev = mix("FM11 6v12L3 12zM21 6v12l-8-6z")
    val project = mix("LM3.5 3h6a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1 -1.5 1.5h-6a1.5 1.5 0 0 1 -1.5 -1.5v-4a1.5 1.5 0 0 1 1.5 -1.5z|LM14.5 14h6a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1 -1.5 1.5h-6a1.5 1.5 0 0 1 -1.5 -1.5v-4a1.5 1.5 0 0 1 1.5 -1.5z|LM6.5 14v3a2 2 0 0 0 2 2H11M17.5 10V7a2 2 0 0 0-2-2H13")
    val record = mix("LM3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z|FM8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0z|LM8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0z")
    val rotate = mix("LM4 12a8 8 0 0 1 14-5.3L20 9M20 4v5h-5|LM10 12h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1v-4a1 1 0 0 1 1 -1z|LM10.5 12v-1.5a1.5 1.5 0 0 1 3 0V12")
    val rule = mix("LM6 3h9l4 4v14H6z|LM9 11h7M9 15h7")
    val saver = mix("FM11 20A7 7 0 0 1 9.8 6.1C15.5 5 17 4.5 19 2c1 2 2 4.2 2 8 0 5.5-4.8 10-10 10Z|LM3 21c1-5 4-8.5 9-10.5")
    val send = mix("LM12 15V4M7.500 8 12 3.500 16.500 8M5 14v4a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-4")
    val share = mix("LM12 3v12M7 8l5-5 5 5M5 14v5a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-5")
    val shot = mix("LM4 8V5a1 1 0 0 1 1-1h3M16 4h3a1 1 0 0 1 1 1v3M20 16v3a1 1 0 0 1-1 1h-3M8 20H5a1 1 0 0 1-1-1v-3|LM9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0z")
    val skill = mix("LM12 3l2.4 5.6L20 11l-5.6 2.4L12 19l-2.4-5.6L4 11l5.6-2.400z")
    val sleep = mix("LM20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z|LM15 4h4l-4 4h4")
    val sun = mix("FM8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0z|LM8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0z|LM12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4")
    val sync = mix("LM20 11a8 8 0 0 0-14.3-4L4 9M4 4v5h5M4 13a8 8 0 0 0 14.3 4L20 15M20 20v-5h-5")
    val timer = mix("LM4 13a8 8 0 1 0 16 0a8 8 0 1 0 -16 0z|LM12 9v4l2.5 2M9 2h6")
    val tool = mix("LM14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.8-3.8a6 6 0 0 1-7.9 7.9l-6.9 6.9a2.1 2.1 0 0 1-3-3l6.9-6.9a6 6 0 0 1 7.9-7.9z")
    val vol = mix("FM11 5 6 9H2v6h4l5 4z|LM11 5 6 9H2v6h4l5 4z|LM15.5 8.5a5 5 0 0 1 0 7M19 5a10 10 0 0 1 0 14")
    val warn = mix("LM12 4 2.500 20h19zM12 10v4.500M12 17.500v.01")
    val words = mix("LM4 6h16M4 12h11M4 18h7")
    val dl = mix("LM12 3v12M7 10l5 5 5-5M5 21h14")
    val folder = mix("LM4 5h5l2 3h9a1 1 0 0 1 1 1v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a1 1 0 0 1 1-1z")
    val photo = mix("LM5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2zM3 17l5-5 4 4 3-3 6 5M15.500 8.500h.01")
    val mail = mix("LM5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zM4 7l8 6 8-6")
    val day = mix("LM5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zM3 10h18M8 3v4M16 3v4")
    val copy = mix("LM10 8h9a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2h-9a2 2 0 0 1-2-2v-9a2 2 0 0 1 2-2zM5 16H4a1 1 0 0 1-1-1V5a2 2 0 0 1 2-2h10a1 1 0 0 1 1 1v1")
    val power = mix("LM12 3v9M6.500 7a8 8 0 1 0 11 0")
    val phone = mix("LM8 2h8a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2zM11 18.500h2")
    val box = mix("LM6 4h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z")
    val boxOn = mix("LM6 4h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2zM8 12.500l3 3 5-6")
    val ring = mix("LM4 12a8 8 0 1 0 16 0a8 8 0 1 0-16 0z")
    val eye = mix("LM2 12c3-5 6-7 10-7s7 2 10 7c-3 5-6 7-10 7s-7-2-10-7zM9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0z")
    val app = mix("LM7 4h10a3 3 0 0 1 3 3v10a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3V7a3 3 0 0 1 3-3z")

    /** The tiles of the notch, by the names of `CATALOG` on the PC. */
    private val tiles = mapOf("wifi" to wifi, "bt" to bt, "air" to air, "hot" to hot, "bri" to sun, "vol" to vol, "focus" to focus, "night" to night, "saver" to saver, "project" to project, "share" to share, "settings" to gear, "lock" to lock, "sleep" to sleep, "shot" to shot, "record" to record, "camera" to camera, "calc" to calc, "timer" to timer, "clip" to clip, "emoji" to emoji, "captions" to captions, "dark" to dark, "rotate" to rotate, "filter" to filter, "micmute" to mic, "mono" to mono, "awake" to awake, "output" to airplay, "batt" to battery)
    fun tile(id: String) = tiles[id] ?: app

    // Made from crates/nubi-app/assets/claude.svg and codex.svg.
    val claude = solid("M 4.71 15.96 L 9.43 13.31 L 9.51 13.08 L 9.43 12.95 L 9.2 12.95 L 8.41 12.9 L 5.71 12.83 L 3.37 12.73 L 1.11 12.61 L 0.54 12.49 L 0 11.78 L 0.06 11.43 L 0.54 11.11 L 1.22 11.17 L 2.74 11.27 L 5.02 11.43 L 6.67 11.53 L 9.12 11.78 L 9.51 11.78 L 9.56 11.63 L 9.43 11.53 L 9.33 11.43 L 6.97 9.84 L 4.42 8.15 L 3.08 7.18 L 2.36 6.69 L 1.99 6.22 L 1.83 5.22 L 2.49 4.49 L 3.37 4.55 L 3.6 4.61 L 4.49 5.3 L 6.4 6.78 L 8.89 8.61 L 9.25 8.91 L 9.4 8.81 L 9.42 8.74 L 9.25 8.46 L 7.9 6.02 L 6.45 3.53 L 5.81 2.5 L 5.64 1.88 C 5.57 1.64 5.54 1.39 5.53 1.15 L 6.28 0.13 L 6.7 0 L 7.69 0.13 L 8.11 0.5 L 8.73 1.91 L 9.73 4.14 L 11.29 7.17 L 11.74 8.07 L 11.99 8.9 L 12.08 9.16 L 12.24 9.16 L 12.24 9.01 L 12.36 7.3 L 12.6 5.21 L 12.83 2.51 L 12.91 1.75 L 13.29 0.84 L 14.03 0.35 L 14.62 0.63 L 15.1 1.32 L 15.03 1.76 L 14.75 3.61 L 14.19 6.51 L 13.82 8.46 L 14.03 8.46 L 14.28 8.21 L 15.26 6.91 L 16.91 4.84 L 17.64 4.02 L 18.5 3.12 L 19.04 2.69 L 20.08 2.69 L 20.84 3.82 L 20.5 4.98 L 19.43 6.33 L 18.55 7.47 L 17.29 9.17 L 16.5 10.53 L 16.57 10.64 L 16.76 10.62 L 19.61 10.02 L 21.16 9.74 L 23 9.42 L 23.83 9.81 L 23.92 10.21 L 23.59 11.01 L 21.62 11.5 L 19.32 11.96 L 15.88 12.77 L 15.83 12.8 L 15.88 12.86 L 17.43 13.01 L 18.09 13.05 L 19.72 13.05 L 22.74 13.27 L 23.53 13.79 L 24 14.43 L 23.92 14.92 L 22.71 15.54 L 21.07 15.15 L 17.24 14.24 L 15.93 13.91 L 15.74 13.91 L 15.74 14.02 L 16.84 15.09 L 18.84 16.9 L 21.35 19.23 L 21.48 19.8 L 21.16 20.26 L 20.82 20.21 L 18.61 18.55 L 17.76 17.81 L 15.83 16.19 L 15.71 16.19 L 15.71 16.36 L 16.15 17.01 L 18.5 20.53 L 18.62 21.61 L 18.45 21.96 L 17.84 22.17 L 17.17 22.05 L 15.8 20.13 L 14.38 17.96 L 13.24 16.02 L 13.1 16.1 L 12.43 23.35 L 12.11 23.72 L 11.38 24 L 10.77 23.54 L 10.45 22.79 L 10.77 21.32 L 11.16 19.39 L 11.48 17.86 L 11.76 15.96 L 11.93 15.33 L 11.92 15.29 L 11.78 15.31 L 10.35 17.27 L 8.17 20.22 L 6.44 22.06 L 6.03 22.23 L 5.31 21.86 L 5.38 21.2 L 5.78 20.61 L 8.17 17.57 L 9.61 15.69 L 10.54 14.6 L 10.53 14.44 L 10.47 14.44 L 4.13 18.56 L 3 18.71 L 2.51 18.25 L 2.58 17.5 L 2.81 17.26 L 4.71 15.95 L 4.71 15.96 Z")
    val codex = solid("M 9.21 8.66 L 9.21 6.4 C 9.21 6.21 9.28 6.06 9.44 5.97 L 13.99 3.35 C 14.61 3 15.34 2.83 16.1 2.83 C 18.96 2.83 20.77 5.04 20.77 7.4 C 20.77 7.56 20.77 7.75 20.74 7.94 L 16.03 5.18 C 15.77 5.02 15.44 5.02 15.17 5.18 L 9.2 8.66 Z M 19.81 17.46 L 19.81 12.06 C 19.81 11.73 19.67 11.49 19.39 11.32 L 13.42 7.85 L 15.37 6.73 C 15.51 6.64 15.7 6.64 15.84 6.73 L 20.38 9.35 C 21.69 10.11 22.57 11.73 22.57 13.3 C 22.57 15.11 21.5 16.77 19.81 17.46 L 19.81 17.46 Z M 7.8 12.7 L 5.85 11.56 C 5.68 11.47 5.61 11.32 5.61 11.13 L 5.61 5.9 C 5.61 3.35 7.56 1.43 10.2 1.43 C 11.2 1.43 12.13 1.76 12.92 2.35 L 8.23 5.07 C 7.95 5.23 7.8 5.47 7.8 5.8 L 7.8 12.7 L 7.8 12.7 Z M 12 15.13 L 9.21 13.56 L 9.21 10.23 L 12 8.66 L 14.79 10.23 L 14.79 13.56 L 12 15.13 Z M 13.8 22.36 C 12.8 22.36 11.87 22.03 11.08 21.43 L 15.77 18.72 C 16.05 18.55 16.2 18.32 16.2 17.98 L 16.2 11.08 L 18.17 12.23 C 18.34 12.32 18.41 12.46 18.41 12.65 L 18.41 17.89 C 18.41 20.43 16.44 22.36 13.8 22.36 L 13.8 22.36 Z M 8.16 17.05 L 3.61 14.44 C 2.31 13.68 1.43 12.06 1.43 10.49 C 1.42 8.67 2.52 7.02 4.21 6.33 L 4.21 11.75 C 4.21 12.08 4.35 12.32 4.64 12.49 L 10.59 15.94 L 8.64 17.05 C 8.49 17.15 8.3 17.15 8.16 17.05 Z M 7.9 20.95 C 5.21 20.95 3.23 18.93 3.23 16.44 C 3.23 16.25 3.26 16.06 3.28 15.87 L 7.97 18.58 C 8.25 18.74 8.54 18.74 8.82 18.58 L 14.79 15.13 L 14.79 17.39 C 14.79 17.58 14.72 17.72 14.56 17.82 L 10.01 20.43 C 9.39 20.79 8.66 20.95 7.9 20.95 Z M 13.8 23.78 C 16.62 23.79 19.06 21.8 19.62 19.03 C 22.29 18.34 24 15.84 24 13.3 C 24 11.63 23.29 10.01 22 8.85 C 22.12 8.35 22.19 7.85 22.19 7.35 C 22.19 3.95 19.43 1.4 16.25 1.4 C 15.6 1.4 14.99 1.5 14.37 1.71 C 13.26 0.62 11.76 0.01 10.21 0 C 7.38 -0 4.94 1.99 4.38 4.76 C 1.71 5.45 0 7.95 0 10.49 C 0 12.16 0.71 13.77 2 14.94 C 1.88 15.44 1.81 15.94 1.81 16.44 C 1.81 19.84 4.57 22.38 7.75 22.38 C 8.4 22.38 9.01 22.29 9.63 22.07 C 10.74 23.17 12.24 23.78 13.8 23.79 L 13.8 23.78 Z")
}
