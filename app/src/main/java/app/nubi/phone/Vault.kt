package app.nubi.phone

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The key that opens the PIN stored on a PC. It is only on this phone, encrypted with a key that Android's keystore uses only right after `isOwner`. */
object Vault {
    private const val CIPHER = "AES/GCM/NoPadding"
    private const val SECONDS = 15
    private fun place(context: Context) = context.getSharedPreferences("vault", 0)
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun name(pc: String) = "unlock $pc"

    fun has(context: Context, pc: String) = place(context).contains(pc)

    /** Only right after `isOwner`. */
    suspend fun make(context: Context, pc: String): ByteArray = withContext(Dispatchers.Default) {
        try {
            val how = KeyGenParameterSpec.Builder(name(pc), KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).setUserAuthenticationRequired(true)
            if (Build.VERSION.SDK_INT >= 30) how.setUserAuthenticationParameters(SECONDS, KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL)
            else @Suppress("DEPRECATION") how.setUserAuthenticationValidityDurationSeconds(SECONDS)
            val lock = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(how.build()) }.generateKey()
            val key = ByteArray(32).also(SecureRandom()::nextBytes)
            val close = Cipher.getInstance(CIPHER).apply { init(Cipher.ENCRYPT_MODE, lock) }
            val whole = close.iv + close.doFinal(key)
            if (!place(context).edit().putString(pc, Base64.encodeToString(whole, Base64.NO_WRAP)).commit()) throw Refused("")
            key
        } catch (_: Exception) {
            drop(context, pc)
            throw Refused("The phone could not store the key. It needs a screen lock.")
        }
    }

    /** Only right after `isOwner`. Null when it cannot be read, for example after the fingerprints of the phone changed: then the PIN is typed again. */
    suspend fun open(context: Context, pc: String): ByteArray? = withContext(Dispatchers.Default) {
        runCatching {
            val whole = Base64.decode(place(context).getString(pc, null)!!, Base64.NO_WRAP)
            Cipher.getInstance(CIPHER).apply { init(Cipher.DECRYPT_MODE, store().getKey(name(pc), null) as SecretKey, GCMParameterSpec(128, whole, 0, 12)) }.doFinal(whole, 12, whole.size - 12)
        }.getOrNull()
    }

    fun drop(context: Context, pc: String) {
        place(context).edit().remove(pc).apply()
        runCatching { store().deleteEntry(name(pc)) }
    }
}
