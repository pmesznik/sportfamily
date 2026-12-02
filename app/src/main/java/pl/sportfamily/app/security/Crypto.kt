package pl.sportfamily.app.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hasło rodzica i szyfrowanie pliku z danymi. Czyste funkcje (bez Androida), żeby dało się je testować.
 * Hasło nigdy nie jest zapisywane: zapisujemy sól i skrót PBKDF2-SHA256.
 */
object Crypto {
    const val MIN_LENGTH = 4
    private const val HASH_ITERATIONS = 60_000
    private const val KEY_ITERATIONS = 100_000
    /** Nagłówek zaszyfrowanego pliku: "SFENC" + wersja formatu. */
    private val MAGIC = "SFENC1".toByteArray()
    private val random = SecureRandom()

    fun salt(): ByteArray = ByteArray(16).also { random.nextBytes(it) }

    private fun pbkdf2(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
    }

    fun hash(password: String, salt: ByteArray): ByteArray = pbkdf2(password, salt, HASH_ITERATIONS)

    /** Porównanie w stałym czasie. */
    fun matches(password: String, salt: ByteArray, expected: ByteArray): Boolean = MessageDigest.isEqual(hash(password, salt), expected)

    fun isEncrypted(data: ByteArray): Boolean = data.size > MAGIC.size && data.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)

    /** AES-256-GCM; klucz z hasła i losowej soli zapisanej w pliku. */
    fun encrypt(plain: ByteArray, password: String): ByteArray {
        val salt = salt()
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(pbkdf2(password, salt, KEY_ITERATIONS), "AES"), GCMParameterSpec(128, iv))
        return MAGIC + salt + iv + cipher.doFinal(plain)
    }

    /** Odszyfrowuje; null przy złym haśle albo uszkodzonym pliku. */
    fun decrypt(data: ByteArray, password: String): ByteArray? = runCatching {
        require(isEncrypted(data))
        var p = MAGIC.size
        val salt = data.copyOfRange(p, p + 16); p += 16
        val iv = data.copyOfRange(p, p + 12); p += 12
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(pbkdf2(password, salt, KEY_ITERATIONS), "AES"), GCMParameterSpec(128, iv))
        cipher.doFinal(data, p, data.size - p)
    }.getOrNull()
}
