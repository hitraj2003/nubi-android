package app.nubi.phone

import androidx.activity.compose.LocalActivity
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** The first screen, until the app belongs to a PC. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Pair(hub: Hub, another: Boolean = false) {
    var scanning by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun use(text: String) {
        if (busy) return
        val code = PairCode.read(text)
        if (code == null) { problem = "This is not a code from Nubi."; return }
        busy = true
        problem = null
        scope.launch {
            try { hub.pair(code) } catch (error: Exception) {
                if (error is CancellationException) throw error
                problem = (error as? Refused)?.message?.plus(".") ?: "The PC does not answer. Is Nubi open there, and is this phone online?"
            } finally { busy = false }
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes ->
        scanning = yes
        if (!yes) problem = "Nubi may not use the camera. Allow it in Android's settings, or paste the code."
    }

    if (scanning) return Scanner({ scanning = false }) { scanning = false; use(it) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp, 0.dp, 20.dp, 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Say(if (busy) Mood.THINKING else if (problem == null) Mood.IDLE else Mood.ERROR, if (busy) "Connecting" else if (another) "Connect another PC" else "Connect your PC", problem ?: "On the PC, open Nubi's settings, then Connections. Turn on Phone and press Add a phone.", problem != null, WindowInsets.isImeVisible)
        Pill("Scan the code", Look.MAIN, Icons.scan, !busy, modifier = Modifier.padding(top = 32.dp, bottom = 12.dp)) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) scanning = true else ask.launch(Manifest.permission.CAMERA)
        }
        Row(Modifier.fillMaxWidth().background(Ink.row, CircleShape).heightIn(min = 56.dp).padding(horizontal = 18.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Field(text, { text = it }, "Or paste it here", Modifier.weight(1f)) { use(text) }
            if (text.isNotEmpty()) TextButton({ use(text) }, enabled = !busy) { Words("Connect", bold = true) }
        }
        Pill("Type the code instead", Look.PLAIN, enabled = !busy) { hub.go("type") }
        if (another) Pill("Back", Look.PLAIN, onClick = hub::back) else Pill("Look around with samples", Look.PLAIN, enabled = !busy) { hub.showDemo() }
    }
}

/** The code by hand, for when the camera cannot be used. */
@Composable
fun TypeCode(hub: Hub) = Scrolls("Type the code") {
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun connect() {
        if (text.length < Typed.LENGTH || busy) return
        busy = true
        problem = null
        scope.launch {
            try { hub.pair(text) } catch (error: Exception) {
                if (error is CancellationException) throw error
                problem = (error as? Refused)?.message?.plus(".") ?: "No PC answers to this code. Is it still shown there, and are both online? An older Nubi cannot do this: scan the picture instead."
            } finally { busy = false }
        }
    }
    Column(Modifier.padding(8.dp, 20.dp), Arrangement.spacedBy(16.dp)) {
        Words("It is under the picture on the PC. It works once, for 2 minutes.", modifier = Modifier.fillMaxWidth(), color = Ink.quiet, center = true)
        Field(text, { text = Typed.clean(it) }, "16 letters and digits", Modifier.fillMaxWidth().background(Ink.row, RoundedCornerShape(18.dp)).padding(18.dp), mono = true, most = 40, done = ::connect)
        Words(problem ?: if (text.isEmpty()) "0 of ${Typed.LENGTH}" else "${text.chunked(4).joinToString(" ")}, ${text.length} of ${Typed.LENGTH}", 15, Modifier.fillMaxWidth(), color = if (problem == null) Ink.quiet else Ink.warn, center = true)
        Pill(if (busy) "Connecting" else "Connect", Look.MAIN, enabled = !busy && text.length == Typed.LENGTH) { connect() }
    }
}

@Composable
private fun Scanner(cancel: () -> Unit, found: (String) -> Unit) {
    val activity = LocalActivity.current as MainActivity
    val camera = remember { LifecycleCameraController(activity) }
    DisposableEffect(Unit) {
        val worker = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(activity)
        val reader = MultiFormatReader().apply { setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.ALSO_INVERTED to true)) }
        var done = false
        camera.setEnabledUseCases(LifecycleCameraController.IMAGE_ANALYSIS)
        camera.imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        camera.setImageAnalysisAnalyzer(worker) { image ->
            val text = image.use { reader.read(it) }
            // Other codes in view are passed over.
            if (text != null && PairCode.read(text) != null) main.execute { if (!done) { done = true; found(text) } }
        }
        camera.bindToLifecycle(activity)
        onDispose { done = true; camera.unbind(); worker.shutdown() }
    }
    BackHandler(onBack = cancel)
    Box(Modifier.fillMaxSize()) {
        AndroidView({ PreviewView(it).apply { controller = camera } }, Modifier.fillMaxSize())
        Pill("Cancel", modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(20.dp), onClick = cancel)
    }
}

private fun MultiFormatReader.read(image: ImageProxy): String? {
    // The first plane is the brightness, which is all a code needs. A row can be longer than the picture is wide.
    val plane = image.planes[0]
    val bytes = ByteArray(plane.buffer.remaining()).also(plane.buffer::get)
    val row = plane.rowStride
    if (bytes.size < row * (image.height - 1) + image.width) return null
    val source = PlanarYUVLuminanceSource(bytes.copyOf(row * image.height), row, image.height, 0, 0, image.width, image.height, false)
    return try { decodeWithState(BinaryBitmap(HybridBinarizer(source))).text } catch (_: ReaderException) { null } finally { reset() }
}
