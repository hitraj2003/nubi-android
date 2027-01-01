package app.nubi.phone

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import computer.iroh.IrohAndroid
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class NubiApp : Application() {
    lateinit var hub: Hub; private set
    override fun onCreate() {
        super.onCreate()
        hub = Hub(this)
        // Files fetched to be shared. A day is long enough for the app that got them.
        shared(this).listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 86_400_000) it.deleteRecursively() }
    }
}

/** Where files wait that other apps may read, see `res/xml/shared.xml`. */
fun shared(app: android.content.Context) = File(app.cacheDir, "shared").apply { mkdirs() }

/** All PCs of this phone. It lives as long as the app, also without a screen: then for the notifications. */
class Hub(val app: Application) {
    // iroh needs it to find the way to the network, before the first line is opened.
    init { IrohAndroid.installAndroidContext(app) }

    val scope = MainScope()
    val prefs = app.getSharedPreferences("settings", 0)
    private val safe = Safe(app)
    private var keep = safe.load()
    val key get() = keep.key

    /** The samples instead of a PC. */
    var demo by mutableStateOf(false); private set
    var pcs by mutableStateOf(keep.pcs.map { Store(it, this) }); private set
    private var at by mutableIntStateOf(0)
    var internet by mutableStateOf(true); private set
    /** The last thing that did not work, until it is read. */
    var problem by mutableStateOf<String?>(null)
    /** A short word that something is done, for example "Copied to this phone". */
    var said by mutableStateOf<String?>(null)
    /** Counts what the PCs did, for the vibration. */
    var worked by mutableIntStateOf(0)
    /** A newer version of this app, when there is one. */
    var update by mutableStateOf<Release?>(null)
    var tab by mutableStateOf("pc")
    /** The pages above the tabs, the last one on top. */
    var pages by mutableStateOf(emptyList<Spot>())
    /** "system", "dark" or "light". */
    var look by mutableStateOf(prefs.getString("look", null) ?: "system"); private set
    /** Fingerprint, face or screen lock to open the app. */
    var ask by mutableStateOf(prefs.getBoolean("ask", false)); private set
    var closed by mutableStateOf(prefs.getBoolean("ask", false))
    /** The phone's own lock page is open: that is not leaving. */
    var proving = false

    /** The app is on the screen. */
    private var active = false
    /** `StayService` runs: the lines stay open without the app. */
    var staying by mutableStateOf(false); private set
    private var leaving: Job? = null
    private var left = 0L

    init {
        app.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val back = !internet
                internet = true
                // Not after the pause, which can be long by now.
                if (back && (active || staying)) pcs.filter { it.pc == Pc.OFFLINE }.forEach { it.retry() }
            }
            override fun onLost(network: Network) { internet = false }
        }, Handler(Looper.getMainLooper()))
    }

    val store get() = pcs.getOrNull(at) ?: pcs.firstOrNull()
    fun store(id: String) = pcs.find { it.id == id }
    val waiting get() = pcs.sumOf { it.waiting.size }
    fun choose(id: String) { pcs.indexOfFirst { it.id == id }.let { if (it >= 0) at = it } }
    fun move(by: Int) { at = (at + by).coerceIn(0, maxOf(0, pcs.size - 1)) }

    fun go(kind: String, id: String = "", pc: String = store?.id.orEmpty()) { pages = pages + Spot(kind, pc, id) }
    fun back() { pages = pages.dropLast(1) }

    fun changeLook(new: String) { look = new; prefs.edit().putString("look", new).apply() }
    fun changeAsk(on: Boolean) { ask = on; prefs.edit().putBoolean("ask", on).apply() }

    // Lines

    fun start() {
        active = true
        leaving?.cancel()
        // Android may have stopped the app meanwhile; the lines are then dead without knowing it.
        if (left > 0 && !staying && SystemClock.elapsedRealtime() - left > STAY) pcs.forEach { it.stop() }
        left = 0
        pcs.forEach { it.start() }
        scope.launch { Release.lookSometimes(this@Hub) }
    }

    /** The app went to the back. The lines stay a moment: for a look at another app, and for the phone's own lock screen. */
    fun leave() {
        active = false
        left = SystemClock.elapsedRealtime()
        if (ask && !proving) closed = true
        // Here and not in the page: a page hears nothing while the app is not on the screen.
        pages.filter { it.kind == "terminal" }.forEach { store(it.pc)?.endTerminal() }
        pages = pages.filter { it.kind != "terminal" }
        if (!staying) leaving = scope.launch { delay(STAY); pcs.forEach { it.stop() } }
    }

    fun stay(on: Boolean) {
        staying = on
        if (on) { leaving?.cancel(); if (!demo) pcs.forEach { it.start() } } else if (!active) pcs.forEach { it.stop() }
    }

    /** A PC sent something new. */
    fun heard(store: Store, shown: Shown) {
        if (demo) return
        Notices.take(this, store, shown, quiet = active)
        // Only then something can happen that must be told at once.
        StayService.awake(pcs.any { it.waiting.isNotEmpty() || it.with(Agent.State.WORKING).isNotEmpty() })
    }

    // PCs

    fun save() {
        if (demo) return
        keep = keep.copy(pcs = pcs.map { it.saved })
        try { safe.save(keep) } catch (_: Exception) { problem = "The phone could not store this" }
    }

    private val own get() = Settings.Global.getString(app.contentResolver, "device_name") ?: Build.MODEL

    suspend fun pair(code: PairCode) {
        Wire.open(key, code.pc, code.near, buildJsonObject { put("pair", code.code); put("name", own) }).close()
        add(code.pc, code.near)
    }

    /** With only the 16 characters. The PC answers at the place the code stands for, and says who it is. */
    suspend fun pair(typed: String) {
        val wire = Wire.open(key, Wire.place(typed), emptyList(), buildJsonObject { put("pair", typed); put("name", own) })
        val answer = wire.first
        wire.close()
        val pc = answer["pc"].text()?.lowercase()?.takeIf { it.matches(Regex("[0-9a-f]{64}")) } ?: throw Refused("The PC did not say who it is")
        add(pc, (answer["near"] as? JsonArray).orEmpty().mapNotNull { it.text() })
    }

    private fun add(pc: String, near: List<String>) {
        if (demo) leaveDemo()
        // Each PC starts with a color of its own.
        val new = (store(pc)?.saved ?: Saved(pc, arc = pcs.size % arcs.size)).nearer(near)
        val rest = pcs.filter { it.id != pc }
        val next = keep.copy(pcs = rest.map { it.saved } + new)
        safe.save(next)
        keep = next
        store(pc)?.stop()
        val fresh = Store(new, this)
        pcs = rest + fresh
        at = pcs.size - 1
        tab = "pc"
        pages = emptyList()
        fresh.start()
    }

    fun forget(store: Store) {
        pages = emptyList()
        if (demo) return leaveDemo()
        store.stop()
        Vault.drop(app, store.id)
        pcs = pcs - store
        at = 0
        save()
        if (pcs.isEmpty()) StayService.set(app, false)
    }

    fun showDemo() = swap(true)
    fun leaveDemo() = swap(false)
    private fun swap(on: Boolean) {
        pcs.forEach { it.stop() }
        demo = on
        at = 0
        tab = "pc"
        pages = emptyList()
        pcs = (if (on) Demo.pcs else keep.pcs).map { Store(it, this) }
        pcs.forEach { it.start() }
    }

    private companion object { const val STAY = 30_000L }
}

/** A page: what it is, of which PC, and of what there. */
data class Spot(val kind: String, val pc: String, val id: String = "")
