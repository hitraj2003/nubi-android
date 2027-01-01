package app.nubi.phone

import android.util.Base64
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.put

// Opens the locked PC. The PIN is either typed for this one time, or stored on the PC, locked with a key that only this phone has (`Vault`).

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UnlockButton(store: Store) {
    val hub = hub()
    if (store.can?.unlock != true) return Small("Unlocking is off. Turn it on at the PC: Connections, then Phone.", center = true)
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(Ink.act).combinedClickable(role = Role.Button, onLongClickLabel = "Wake and unlock", onLongClick = { hub.go("unlock") }) { hub.said = "Hold it a moment longer" }.heightIn(min = 56.dp).padding(horizontal = 20.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        Sign(proofIcon(), color = Ink.onAct)
        Words("Hold to wake and unlock", bold = true, color = Ink.onAct)
    }
}

private enum class Step { ASKING, TYPING, WORKING, DONE, FAILED }

@Composable
fun UnlockPage(store: Store) {
    val hub = hub()
    val scope = rememberCoroutineScope()
    val activity = LocalContext.current as MainActivity
    var step by remember { mutableStateOf(if (!hub.demo && Vault.has(activity, store.id)) Step.ASKING else Step.TYPING) }
    var why by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var remember by remember { mutableStateOf(false) }

    suspend fun unlock(name: String, value: String): Boolean {
        step = Step.WORKING
        return try { store.tryTo("unlock") { put(name, value) }; step = Step.DONE; true } catch (error: Exception) {
            if (error is CancellationException) throw error
            why = reason(error)
            step = Step.FAILED
            false
        }
    }
    LaunchedEffect(Unit) {
        if (step != Step.ASKING) return@LaunchedEffect
        val key = if (activity.isOwner("Unlock ${store.name}")) Vault.open(activity, store.id) else null
        if (step == Step.ASKING) if (key == null) step = Step.TYPING else unlock("key", Base64.encodeToString(key, Base64.NO_WRAP))
    }
    fun send() {
        if (pin.isEmpty() || store.silent != null) return
        val typed = pin
        pin = ""
        // In the scope of the app: storing goes on when the page is closed.
        hub.scope.launch {
            if (!unlock("secret", typed) || !remember || hub.demo) return@launch
            // Only after it was right.
            try {
                if (!activity.isOwner("Keep the PIN for next time")) return@launch
                val key = Vault.make(activity, store.id)
                if (!store.act("enroll") { put("secret", typed); put("key", Base64.encodeToString(key, Base64.NO_WRAP)) }) Vault.drop(activity, store.id)
            } catch (error: Refused) { hub.problem = error.message }
        }
    }
    val cancel: @Composable () -> Unit = { Pill("Cancel", Look.PLAIN, onClick = hub::back) }

    when (step) {
        Step.ASKING -> Full(store, Mood.LOCKED, "Is it you?", "${store.name} opens as soon as the phone knows.") { Pill("Type the PIN instead", Look.PLAIN) { step = Step.TYPING }; cancel() }
        Step.WORKING -> Full(store, Mood.THINKING, "Turning the screen on", "This takes a few seconds.") {}
        Step.DONE -> Full(store, Mood.DONE, "${store.name} is unlocked", "Its screen is on. Anyone beside it can use it now.") {
            Pill("Done", Look.MAIN, onClick = hub::back)
            Pill("Lock again", Look.PLAIN, Icons.lock) { scope.launch { store.lock(); hub.back() } }
        }
        Step.FAILED -> Full(store, Mood.ERROR, "${store.name} did not unlock", why, note = "Your agents still work, and you can answer them.") { Pill("Type the PIN", Look.MAIN) { step = Step.TYPING }; cancel() }
        Step.TYPING -> Sheet({ Top("Unlock", hub::back) }, { Foot { Pill("Unlock", Look.MAIN, enabled = pin.isNotEmpty() && store.silent == null) { send() } } }) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                MyPc(store, 130.dp)
                Words("PIN or password", 28, bold = true)
                Words("The one you use on ${store.name}.", color = Ink.quiet, center = true)
                Field(pin, { pin = it }, "PIN or password", Modifier.fillMaxWidth().background(Ink.row, RoundedCornerShape(18.dp)).padding(18.dp), secret = true, done = ::send)
                if (!hub.demo) Toggle("Next time only ${if (activity.hasFinger) "fingerprint" else "the screen lock"}", remember, if (remember) "The PC keeps it encrypted. Only this phone has the key." else "It is sent encrypted for this one time and stored nowhere.") { remember = it }
            }
        }
    }
}

/** One message for the whole page: the ghost, words, and what can be done. */
@Composable
fun Full(store: Store, mood: Mood, title: String, text: String, code: String = "", note: String = "", buttons: @Composable ColumnScope.() -> Unit) = Sheet(foot = { Foot(buttons) }) {
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(28.dp, 40.dp, 28.dp, 20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        MyPc(store, 250.dp, Modifier.padding(bottom = 10.dp), mood)
        Words(title, 30, Modifier.semantics { heading() }, bold = true, center = true)
        Words(text, color = Ink.quiet, center = true)
        if (code.isNotEmpty()) Words(code, 17, mono = true, center = true)
        if (note.isNotEmpty()) Words(note, 15, center = true)
    }
}
