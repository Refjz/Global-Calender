package app.kalenderglobal.core.shared

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Everything derived from an invite secret. The server gets [id] and [access];
 * the encryption key never leaves the phone, so it can store events but not read them.
 */
class SpaceKeys(secret: ByteArray) {
    val id: String = derive(secret, "id").hex()
    val access: String = derive(secret, "access").hex()
    private val key = SecretKeySpec(derive(secret, "encrypt"), "AES")

    /** Encrypts one item. The item id is authenticated too, so the server can't swap two items. */
    fun seal(itemId: String, plain: String): String {
        val iv = ByteArray(IV_BYTES).also(RANDOM::nextBytes)
        val c = cipher(Cipher.ENCRYPT_MODE, iv, itemId)
        return Base64.getEncoder().encodeToString(iv + c.doFinal(plain.toByteArray()))
    }

    /** Null when the text wasn't made with this calendar's key for this item. */
    fun open(itemId: String, sealed: String): String? = runCatching {
        val raw = Base64.getDecoder().decode(sealed)
        val c = cipher(Cipher.DECRYPT_MODE, raw.copyOf(IV_BYTES), itemId)
        String(c.doFinal(raw, IV_BYTES, raw.size - IV_BYTES))
    }.getOrNull()

    private fun cipher(mode: Int, iv: ByteArray, itemId: String) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, key, GCMParameterSpec(128, iv))
        updateAAD("$id:$itemId".toByteArray())
    }

    companion object {
        private const val IV_BYTES = 12
        private val RANDOM = SecureRandom()

        private fun derive(secret: ByteArray, purpose: String): ByteArray = Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(secret, "HmacSHA256"))
            doFinal("kalender-global/shared/v1/$purpose".toByteArray())
        }

        private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

        /** Random token that lets its holder delete the calendar for everyone. */
        fun newOwnerToken(): String = ByteArray(32).also(RANDOM::nextBytes).hex()
    }
}
