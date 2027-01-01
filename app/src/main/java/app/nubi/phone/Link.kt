package app.nubi.phone

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import computer.iroh.Connection
import computer.iroh.Endpoint
import computer.iroh.EndpointAddr
import computer.iroh.EndpointId
import computer.iroh.EndpointOptions
import computer.iroh.RecvStream
import computer.iroh.SecretKey
import computer.iroh.SendStream
import computer.iroh.presetN0
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey as AesKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull

// The encrypted connection to Nubi on the PC. The messages are described in docs/phone-messages.md.

val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

/** The PC said no; `message` is its sentence, to be shown. */
class Refused(why: String) : Exception(why)

private val address = Regex("""(\d{1,3}\.){3}\d{1,3}:\d{1,5}""")

/** The text of the picture on the PC: "nubi:KEY OF THE PC:CODE", and in newer ones ":ADDRESS,ADDRESS". */
data class PairCode(val pc: String, val code: String, val near: List<String>) {
    companion object {
        fun read(text: String): PairCode? {
            val parts = text.trim().split(":", limit = 4)
            if (parts.size < 3 || parts[0] != "nubi" || !parts[1].matches(Regex("[0-9a-fA-F]{64}")) || parts[2].length != 16) return null
            return PairCode(parts[1], parts[2], parts.getOrElse(3) { "" }.split(",").filter(address::matches).take(6))
        }
    }
}

/** One PC this phone belongs to. */
@Serializable
data class Saved(
    /** Its key. */
    val id: String,
    /** Where it was found at home. */
    val near: List<String> = emptyList(),
    val name: String = "Your PC", val arc: Int = 0,
    /** A laptop has a battery. */
    val laptop: Boolean = false,
    /** When it was last heard. */
    val seen: Long? = null,
    /** Which pages it can fill, so that the tabs are there before it answers. */
    val parts: List<String> = emptyList(),
    /** The tiles in the order of the person; empty: as the PC sends them. */
    val tiles: List<String> = emptyList(), val hidden: List<String> = emptyList(),
    /** The last day it told, for the summary while the PC cannot be reached. */
    val day: Day? = null,
) {
    /** Newest first. An address only helps to find the PC; its key proves who it is. Only home addresses, so that a code cannot send the phone anywhere else. */
    fun nearer(found: List<String>) = copy(near = (found.filter { address.matches(it) && isHome(it) } + near).distinct().take(12))
}

/** What the phone keeps, on this phone only: its own key and its PCs. */
@Serializable
data class Keep(val secret: String, val pcs: List<Saved> = emptyList()) {
    val key: ByteArray get() = Base64.decode(secret, Base64.NO_WRAP)
}

/** Stores `Keep`, encrypted with a key that never leaves the phone's keystore. */
class Safe(context: Context) {
    private val file = context.getSharedPreferences("keep", Context.MODE_PRIVATE)

    fun load(): Keep = runCatching {
        val whole = Base64.decode(file.getString("keep", null)!!, Base64.NO_WRAP)
        val open = Cipher.getInstance(CIPHER).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, whole, 0, 12)) }
        json.decodeFromString<Keep>(open.doFinal(whole, 12, whole.size - 12).decodeToString())
    }.getOrElse { Keep(Base64.encodeToString(SecretKey.generate().use { it.toBytes() }, Base64.NO_WRAP)) }

    fun save(keep: Keep) {
        val close = Cipher.getInstance(CIPHER).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val whole = close.iv + close.doFinal(json.encodeToString(keep).encodeToByteArray())
        if (!file.edit().putString("keep", Base64.encodeToString(whole, Base64.NO_WRAP)).commit()) throw Refused("The phone could not store the connection")
    }

    private fun key(): AesKey {
        (KeyStore.getInstance(STORE).apply { load(null) }.getKey(NAME, null) as? AesKey)?.let { return it }
        val how = KeyGenParameterSpec.Builder(NAME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply { init(how) }.generateKey()
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val NAME = "nubi"
        const val CIPHER = "AES/GCM/NoPadding"
    }
}

/** How the PC is reached right now. */
enum class Way { NEAR, FAR }

/** What comes from the PC without being asked. */
sealed interface News {
    class View(val shown: Shown, val parts: Parts) : News
    class Near(val found: List<String>) : News
    class Term(val text: String) : News
}
fun view(it: JsonObject) = News.View(json.decodeFromJsonElement(it), Parts(it))

/** An open line to a PC, or to the samples. */
interface Line {
    /** Reads until the line ends, which is always an exception. */
    suspend fun listen(show: (News) -> Unit)
    suspend fun ask(action: JsonObject): JsonElement
    fun way(): Way?
    suspend fun close()
}

/** The phone's end of all lines. One for all PCs: two with the same key would take each other's messages. It ends with the last line. */
private object Radio {
    private val one = Mutex()
    private var open: Endpoint? = null
    private var users = 0

    suspend fun take(key: ByteArray): Endpoint = one.withLock {
        (open ?: Endpoint.bind(EndpointOptions(preset = presetN0(), secretKey = key)).also { open = it }).also { users++ }
    }

    suspend fun leave() = withContext(NonCancellable) {
        one.withLock { if (--users == 0) { open?.let { runCatching { it.shutdown() } }; open = null } }
    }
}

/** One open line. It ends when the PC goes away; `Store` then opens a new one. Used from the main thread only. */
class Wire private constructor(private val connection: Connection, private val send: SendStream, private val recv: RecvStream) : Line {
    private val writing = Mutex()
    private val waiting = mutableMapOf<Int, CompletableDeferred<JsonElement>>()
    private var last = 0
    private var over = false
    /** With a typed code: who the PC really is, and its addresses. */
    var first: JsonObject = JsonObject(emptyMap()); private set

    companion object {
        suspend fun open(key: ByteArray, pc: String, near: List<String>, first: JsonObject): Wire {
            val endpoint = Radio.take(key)
            var connection: Connection? = null
            try {
                // iroh tries these addresses and looks on the internet at the same time.
                connection = endpoint.connect(EndpointAddr(EndpointId.fromString(pc), null, near), "nubi/phone/1".encodeToByteArray())
                val both = connection.openBi()
                val wire = Wire(connection, both.send(), both.recv())
                wire.write(first)
                wire.first = wire.read()
                wire.first["error"].text()?.let { throw Refused(it) }
                return wire
            } catch (error: Throwable) {
                runCatching { connection?.close(0, ByteArray(0)) }
                Radio.leave()
                throw error
            }
        }

        /** Where the PC waits while a typed code works. Only who has the code can be there. */
        fun place(code: String) = SecretKey.fromBytes(Typed.secret(code)).use { secret -> secret.public().use { it.toBytes() } }.joinToString("") { "%02x".format(it) }
    }

    override suspend fun listen(show: (News) -> Unit) {
        while (true) {
            val answer = read()
            (answer["view"] as? JsonObject)?.let { show(withContext(Dispatchers.Default) { view(it) }) }
            (answer["near"] as? JsonArray)?.let { all -> show(News.Near(all.mapNotNull { it.text() })) }
            (answer["term"] as? JsonObject)?.get("text").text()?.let { show(News.Term(it)) }
            val waiter = (answer["id"] as? JsonPrimitive)?.intOrNull?.let(waiting::remove) ?: continue
            val why = answer["error"].text()
            if (why != null) waiter.completeExceptionally(Refused(why)) else waiter.complete(answer["ok"] ?: JsonNull)
        }
    }

    override suspend fun ask(action: JsonObject): JsonElement {
        if (over) throw Refused("Not connected to the PC")
        val id = ++last
        val waiter = CompletableDeferred<JsonElement>().also { waiting[id] = it }
        try {
            write(JsonObject(mapOf("id" to JsonPrimitive(id)) + action))
            return waiter.await()
        } finally {
            waiting.remove(id)
        }
    }

    /** Null while iroh has not settled on one, or when a direct way goes over the internet. */
    override fun way(): Way? = runCatching {
        connection.paths().firstOrNull { it.isSelected }?.let { if (!it.isRelay && isHome(it.remoteAddr)) Way.NEAR else Way.FAR }
    }.getOrNull()

    override suspend fun close() {
        if (over) return
        over = true
        waiting.values.toList().forEach { it.completeExceptionally(Refused("The connection to the PC was lost")) }
        waiting.clear()
        withContext(NonCancellable) {
            runCatching { connection.close(0, ByteArray(0)) }
        }
        Radio.leave()
    }

    // One buffer per message and one at a time, so that two of them never mix.
    private suspend fun write(message: JsonObject) {
        val data = message.toString().encodeToByteArray()
        writing.withLock { send.writeAll(ByteBuffer.allocate(4 + data.size).putInt(data.size).put(data).array()) }
    }

    private suspend fun read(): JsonObject {
        val size = ByteBuffer.wrap(recv.readExact(4u)).int
        if (size !in 0 until (64 shl 20)) throw Refused("The PC sent too much")
        val data = recv.readExact(size.toUInt())
        return withContext(Dispatchers.Default) { json.parseToJsonElement(data.decodeToString()) as JsonObject }
    }
}

/** An address of a home network: 10.x, 172.16 to 172.31, 192.168.x, 169.254.x. */
fun isHome(at: String): Boolean {
    val (a, b) = Regex("""^(?:\[::ffff:)?(\d+)\.(\d+)\.\d+\.\d+""").find(at)?.destructured ?: return false
    return a == "10" || (a == "192" && b == "168") || (a == "169" && b == "254") || (a == "172" && b.toInt() in 16..31)
}

fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.content

/** Any JSON, as text a person can read. */
fun JsonElement.readable(deep: Int = 0): String = when (this) {
    is JsonNull -> ""
    is JsonPrimitive -> if (isString) content else booleanOrNull?.let { if (it) "yes" else "no" } ?: content
    is JsonArray -> joinToString("\n") { it.readable(deep + 1) }
    is JsonObject -> entries.sortedBy { it.key }.joinToString(if (deep == 0) "\n" else ", ") { "${it.key}: ${it.value.readable(deep + 1)}" }
}
