package app.nubi.phone

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/** Notifications without a server and without Google: the phone hears it from the PC itself, over the open line. */
object Notices {
    private const val NEWS = "news"
    private const val STAY = "stay"

    fun allowed(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    fun wants(hub: Hub, kind: Event.Kind) = hub.prefs.getBoolean("tell $kind", true)

    /** `quiet`: the person sees it in the app. */
    fun take(hub: Hub, store: Store, shown: Shown, quiet: Boolean) {
        val told = hub.prefs.getString("told", null)?.split('\n').orEmpty()
        val new = Event.all(shown, store.limits, store.id, System.currentTimeMillis()).filter { it.id !in told }
        if (new.isEmpty()) return
        hub.prefs.edit().putString("told", (told + new.map { it.id }).takeLast(400).joinToString("\n")).apply()
        if (!quiet) new.filter { wants(hub, it.kind) }.forEach { tell(hub.app, it.id, it.title, it.text, store.id, it.agent.orEmpty()) }
    }

    @SuppressLint("MissingPermission")
    fun tell(context: Context, id: String, title: String, text: String, pc: String, agent: String) {
        if (!allowed(context)) return
        channels(context)
        NotificationManagerCompat.from(context).notify(id.hashCode(), NotificationCompat.Builder(context, NEWS).setSmallIcon(R.drawable.note).setContentTitle(title).setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setContentIntent(open(context, id, pc, agent)).build())
    }

    private fun open(context: Context, id: String, pc: String, agent: String) = PendingIntent.getActivity(context, id.hashCode(),
        Intent(context, MainActivity::class.java).putExtra("pc", pc).putExtra("agent", agent), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun ongoing(context: Context) = channels(context).let {
        NotificationCompat.Builder(context, STAY).setSmallIcon(R.drawable.note).setContentTitle("Connected to your PCs").setContentText("So an agent can reach you").setOngoing(true).setContentIntent(open(context, "stay", "", "")).build()
    }

    private fun channels(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(
            NotificationChannel(NEWS, "Agents and PCs", NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(STAY, "Stays connected", NotificationManager.IMPORTANCE_MIN),
        ))
    }

    // The timer rings here too, when it was started here.

    private fun ring(context: Context, pc: String, minutes: Int = 0, name: String = "") = PendingIntent.getBroadcast(context, pc.hashCode(),
        Intent(context, Ring::class.java).putExtra("text", "$minutes minutes on $name"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun ringIn(context: Context, minutes: Int, pc: String, name: String) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val at = System.currentTimeMillis() + minutes * 60_000L
        val then = ring(context, pc, minutes, name)
        rings(context).edit().putLong("ring $pc", at).putLong("ring set $pc", System.currentTimeMillis()).apply()
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, then) else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, then)
    }
    fun ringNot(context: Context, pc: String) {
        rings(context).edit().remove("ring $pc").remove("ring set $pc").apply()
        context.getSystemService(AlarmManager::class.java).cancel(ring(context, pc))
    }
    private fun rings(context: Context) = context.getSharedPreferences("settings", 0)

    /** The PC told whether its timer runs. Stopped there, it does not ring here either. */
    fun follow(context: Context, pc: String, runs: Boolean) {
        val kept = rings(context)
        if (stopped(runs, kept.getLong("ring $pc", 0), kept.getLong("ring set $pc", 0), System.currentTimeMillis())) ringNot(context, pc)
    }
    /** Not just after the start, when the PC can still send how it was before. And not at the end: the PC is through a moment earlier than the phone. */
    fun stopped(runs: Boolean, at: Long, set: Long, now: Long) = !runs && at - now > 5000 && now - set > 5000
}

class Ring : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Notices.tell(context, "timer", "Time is up", intent.getStringExtra("text").orEmpty(), "", "")
}

class Boot : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) StayService.resume(context)
    }
}

/** Keeps the lines open while the app is closed. Only when the person turned it on; Android shows a small line for it. */
class StayService : Service() {
    private lateinit var lock: PowerManager.WakeLock

    override fun onBind(intent: Intent?) = null
    override fun onCreate() {
        super.onCreate()
        lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "nubi:stay").apply { setReferenceCounted(false) }
        now = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, id: Int): Int {
        try {
            ServiceCompat.startForeground(this, 1, Notices.ongoing(this), if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING else 0)
        } catch (_: IllegalStateException) { stopSelf(); return START_NOT_STICKY } // Android does not allow it right now.
        (application as NubiApp).hub.stay(true)
        return START_STICKY
    }

    override fun onDestroy() {
        now = null
        lock.release()
        (application as NubiApp).hub.stay(false)
        super.onDestroy()
    }

    companion object {
        private var now: StayService? = null

        fun on(context: Context) = (context.applicationContext as NubiApp).hub.prefs.getBoolean("stay", false)
        fun set(context: Context, on: Boolean) {
            (context.applicationContext as NubiApp).hub.prefs.edit().putBoolean("stay", on).apply()
            if (on) resume(context) else context.stopService(Intent(context, StayService::class.java))
        }
        fun resume(context: Context) {
            if (!on(context) || (context.applicationContext as NubiApp).hub.pcs.isEmpty()) return
            try { ContextCompat.startForegroundService(context, Intent(context, StayService::class.java)) } catch (_: IllegalStateException) { /* Not allowed now; the app does it when it is opened. */ }
        }

        /** The phone may only fall asleep while no agent works: asleep it loses the line within a minute. Ten minutes at a time, in case the PC goes away. */
        @SuppressLint("WakelockTimeout")
        fun awake(on: Boolean) { now?.lock?.let { if (on) it.acquire(600_000) else it.release() } }
    }
}
