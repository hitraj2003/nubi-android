package app.nubi.phone

import androidx.activity.compose.LocalActivity
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlin.coroutines.resume
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

class MainActivity : FragmentActivity() {
    private val hub get() = (application as NubiApp).hub

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (state == null) came(intent)
        setContent {
            val dark = if (hub.look == "system") isSystemInDarkTheme() else hub.look == "dark"
            // The clock and the keys of Android have to show on the page.
            LaunchedEffect(dark, hub.demo) {
                fun style(dark: Boolean) = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                // Behind the clock is the yellow bar of the samples, also in the dark.
                enableEdgeToEdge(style(dark && !hub.demo), style(dark))
                // Else Android puts a white strip behind its three keys.
                if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
            }
            // In the list of open apps nothing is to be read then.
            LaunchedEffect(hub.ask) { if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!hub.ask) else if (hub.ask) window.addFlags(FLAG_SECURE) else window.clearFlags(FLAG_SECURE) }
            NubiTheme(dark) { Box(Modifier.fillMaxSize().background(Ink.page)) { App(hub) } }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); came(intent) }

    /** From a notification: opens the agent. */
    private fun came(intent: Intent) {
        val pc = intent.getStringExtra("pc").orEmpty()
        val agent = intent.getStringExtra("agent").orEmpty()
        if (hub.demo || hub.store(pc) == null) return
        hub.choose(pc)
        hub.tab = if (agent.isEmpty()) "pc" else "agents"
        hub.pages = if (agent.isEmpty()) emptyList() else listOf(Spot("agent", pc, agent))
    }

    override fun onStart() { super.onStart(); hub.start(); if (!hub.staying && !hub.demo) StayService.resume(this) }
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) hub.leave() }

    /** Fingerprint or face, or the phone's own PIN, pattern or password. */
    suspend fun isOwner(title: String): Boolean {
        // The strong ones also open the key in `Vault`. Android 9 and 10 do not know them together with the screen lock.
        val how = (if (Build.VERSION.SDK_INT in 28..29) BIOMETRIC_WEAK else BIOMETRIC_STRONG) or DEVICE_CREDENTIAL
        if (BiometricManager.from(this).canAuthenticate(how) == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED) {
            hub.problem = "Set a screen lock on this phone first. Nubi uses it to check that it is you."
            return false
        }
        // Some phones show their lock as a page of its own: that is not leaving Nubi.
        hub.proving = true
        return try { suspendCancellableCoroutine { waiter ->
            val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { if (waiter.isActive) waiter.resume(true) }
                override fun onAuthenticationError(code: Int, why: CharSequence) { if (waiter.isActive) waiter.resume(false) }
            })
            waiter.invokeOnCancellation { runOnUiThread { prompt.cancelAuthentication() } }
            prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(title).setAllowedAuthenticators(how).build())
        } } finally { hub.proving = false }
    }

    val hasFinger get() = BiometricManager.from(this).canAuthenticate(BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
}

/** What the button that asks for proof says. */
@Composable
fun proof() = if ((LocalActivity.current as MainActivity).hasFinger) "with fingerprint" else "with your screen lock"

@Composable
fun proofIcon() = if ((LocalActivity.current as MainActivity).hasFinger) Icons.finger else Icons.lock

/** The tabs of this PC. A tab is there when the PC can fill it. */
private fun tabs(store: Store) = listOfNotNull(
    Triple("pc", "PC", Icons.pc), Triple("agents", "Agents", Icons.terminal), Triple("controls", "Controls", Icons.grid).takeIf { store.has("controls") },
    Triple("today", "Today", Icons.day).takeIf { store.has("today") }, Triple("tools", "Tools", Icons.tool).takeIf { Tool.entries.any { store.has(it.part) } },
)

@Composable
private fun App(hub: Hub) {
    val store = hub.store
    // Instead of the pages, not above them: an open question would stay in sight.
    if (hub.closed) return Closed(hub)
    // Remembers how far each page was scrolled.
    val kept = rememberSaveableStateHolder()
    // The tab that is open can be missing on another PC.
    val tab = if (store != null && tabs(store).any { it.first == hub.tab }) hub.tab else "pc"
    val now = hub.pages.lastOrNull() ?: Spot("tab", store?.id.orEmpty(), if (store == null) "pair" else tab)
    AnimatedContent(hub.pages.size to now, Modifier.fillMaxSize(), {
        val side = targetState.first.compareTo(initialState.first)
        (fadeIn() + slideInHorizontally { side * it / 8 }) togetherWith (fadeOut() + slideOutHorizontally { -side * it / 8 })
    }) { (depth, spot) -> kept.SaveableStateProvider("$depth $spot") { Column { if (hub.demo) Samples(hub); Box(Modifier.weight(1f).then(if (hub.demo) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier)) { Page(hub, hub.store(spot.pc), spot) } } } }

    BackHandler(hub.pages.isNotEmpty(), hub::back)
    BackHandler(hub.pages.isEmpty() && store != null && tab != "pc") { hub.tab = "pc" }
    LaunchedEffect(store != null) {
        if (store != null && !hub.demo && !hub.prefs.getBoolean("asked", false)) { hub.prefs.edit().putBoolean("asked", true).apply(); hub.go("ask") }
    }

    val view = LocalView.current
    LaunchedEffect(hub.worked) { if (hub.worked > 0) view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY) }
    hub.said?.let { said ->
        LaunchedEffect(said) { delay(2500); hub.said = null }
        Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 96.dp), Alignment.BottomCenter) { Words(said, 15, Modifier.background(Ink.text, CircleShape).padding(20.dp, 14.dp).semantics { liveRegion = LiveRegionMode.Polite }, bold = true, color = Ink.page) }
    }
    hub.problem?.let { problem ->
        val done = { hub.problem = null }
        AlertDialog(done, { TextButton(done) { Words("OK", bold = true) } }, title = { Words("That did not work", 20, bold = true) }, text = { Words(problem) })
    }
}

@Composable
private fun Page(hub: Hub, store: Store?, spot: Spot) {
    val id = spot.id
    // Pages that need no PC.
    when (spot.kind) {
        "pair" -> return Pair(hub, true)
        "type" -> return TypeCode(hub)
    }
    if (store == null) return if (spot.kind == "tab") Pair(hub) else Unit
    when (spot.kind) {
        "tab" -> Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { when (id) { "agents" -> AgentsList(store); "controls" -> ControlsPage(store); "today" -> TodayPage(store); "tools" -> ToolsPage(store); else -> Home(store) } }
            Tabs(tabs(store), id, hub.waiting > 0) { hub.tab = it }
        }
        "agent" -> AgentPage(store, id, hub::back) { hub.go("chat", id, store.id) }
        "chat" -> Chat(store, id, hub::back)
        "new" -> NewTask(store, hub::back) { hub.pages = listOf(Spot("start", store.id, "$it")) }
        "start" -> Starting(store, id.toInt(), hub::back, again = { hub.pages = listOf(Spot("new", store.id)) }) { hub.pages = listOf(Spot("agent", store.id, it)) }
        "pcs" -> PcsPage()
        "alerts" -> AlertsPage()
        "settings" -> SettingsPage(store)
        "pc" -> PcSettings(store)
        "reach" -> ReachPage(store)
        "lost" -> LostPage()
        "ask" -> AskNotices(store)
        "notices" -> NoticesPage()
        "limits" -> LimitsPage(store)
        "tiles" -> EditTiles(store)
        "music" -> MusicPage(store)
        "terminal" -> TerminalPage(store)
        "daily" -> DailyPage(store)
        "unlock" -> UnlockPage(store)
        "sync" -> SyncPage(store)
        "files" -> SyncFiles(store, id)
        "file" -> SyncText(store, id.substringBefore('/'), id.substringAfter('/'))
        "clash" -> ClashPage(store, id)
        "join" -> JoinPage(store, id)
    }
}

@Composable
private fun Samples(hub: Hub) = Row(Modifier.fillMaxWidth().background(Ink.act).statusBarsPadding().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Words("Sample data", 15, Modifier.weight(1f), bold = true, color = Ink.onAct)
    TextButton({ hub.leaveDemo() }) { Words("Leave", 15, bold = true, color = Ink.onAct) }
}

@Composable
private fun Closed(hub: Hub) {
    val activity = LocalActivity.current as MainActivity
    val scope = rememberCoroutineScope()
    fun open() { scope.launch { if (activity.isOwner("Open Nubi")) hub.closed = false } }
    LaunchedEffect(Unit) { open() }
    Column(Modifier.fillMaxSize().padding(28.dp), Arrangement.spacedBy(24.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Ghost(Mood.LOCKED, 250.dp, lit = false)
        Pill("Open ${proof()}", Look.MAIN, proofIcon()) { open() }
    }
}

@Composable
private fun Tabs(all: List<Triple<String, String, ImageVector>>, now: String, needs: Boolean, choose: (String) -> Unit) = Row(Modifier.fillMaxWidth().background(Ink.page).navigationBarsPadding().padding(8.dp, 6.dp)) {
    all.forEach { (tab, title, icon) ->
        val on = tab == now
        Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).selectable(on, role = Role.Tab) { choose(tab) }.heightIn(min = 56.dp).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(56.dp, 30.dp).background(if (on) Ink.tile else Ink.page, CircleShape), Alignment.Center) {
                Sign(icon, color = if (on) Ink.text else Ink.quiet)
                if (needs && tab == "agents") Box(Modifier.offset(14.dp, (-8).dp).size(8.dp).background(Ink.warn, CircleShape))
            }
            // Five names side by side: they grow with the text of the phone only as far as they fit.
            val size = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(size.density, minOf(size.fontScale, 1.3f))) { Words(title, 12, bold = on, color = if (on) Ink.text else Ink.quiet, lines = 1) }
        }
    }
}

/** How long ago, as short as it can be said. */
@Composable
fun ago(since: Long): String {
    val minutes = (ticking(15_000) - since) / 60_000
    return when {
        minutes < 1 -> "now"
        minutes < 60 -> "$minutes min"
        else -> clock(LocalContext.current, since)
    }
}
