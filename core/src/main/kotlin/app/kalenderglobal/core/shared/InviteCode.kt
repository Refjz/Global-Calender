package app.kalenderglobal.core.shared

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * The invite to a shared calendar: a random 128-bit secret written as
 * "KG1-XXXX-XXXX-XXXX-XXXX-XXXX-XXXX-XXXX". Whoever has it can read and edit the
 * calendar, so it is the only "login" there is. The last two characters are a
 * checksum that catches typos before anything is sent.
 */
object InviteCode {
    /** Crockford base32: no I, L, O or U, so it survives being read aloud or retyped. */
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private const val DATA_CHARS = 26 // 128 bits, padded to 130
    private val PATTERN = Regex("""KG1((?:[\s-]*[0-9A-Z]){28})(?![0-9A-Z])""", RegexOption.IGNORE_CASE)

    fun newSecret(random: SecureRandom = SecureRandom()): ByteArray = ByteArray(16).also(random::nextBytes)

    fun format(secret: ByteArray): String {
        require(secret.size == 16)
        var n = java.math.BigInteger(1, secret).shiftLeft(2)
        val mask = java.math.BigInteger.valueOf(31)
        val chars = CharArray(DATA_CHARS)
        for (i in chars.indices.reversed()) {
            chars[i] = ALPHABET[n.and(mask).toInt()]
            n = n.shiftRight(5)
        }
        val data = String(chars)
        return "KG1-" + (data + checksum(data)).chunked(4).joinToString("-")
    }

    /** Finds a code anywhere in [text] (people paste the whole chat message); null when there is no valid one. */
    fun find(text: String): ByteArray? = PATTERN.findAll(text).firstNotNullOfOrNull { m ->
        val s = m.groupValues[1].uppercase().filter { it.isLetterOrDigit() }
            .replace('O', '0').replace('I', '1').replace('L', '1')
        val data = s.take(DATA_CHARS)
        if (s.any { it !in ALPHABET } || checksum(data) != s.drop(DATA_CHARS)) return@firstNotNullOfOrNull null
        val n = data.fold(java.math.BigInteger.ZERO) { acc, c ->
            acc.shiftLeft(5).add(java.math.BigInteger.valueOf(ALPHABET.indexOf(c).toLong()))
        }.shiftRight(2)
        val bytes = n.toByteArray()
        ByteArray(16).also { out ->
            val src = bytes.takeLast(16)
            src.forEachIndexed { i, b -> out[16 - src.size + i] = b }
        }
    }

    private fun checksum(data: String): String {
        val h = MessageDigest.getInstance("SHA-256").digest(data.toByteArray())
        return "" + ALPHABET[h[0].toInt() and 31] + ALPHABET[h[1].toInt() and 31]
    }
}
