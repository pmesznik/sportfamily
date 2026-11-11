package pl.sportfamily.app.security

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Hasło rodzica chroniące operacje na wszystkich danych: zerowanie, eksport, import, przywracanie kopii,
 * miejsce kopii i plan z Excela. Po podaniu hasła aplikacja nie pyta ponownie przez [UNLOCK_MS].
 */
object AppLock {
    private const val PREFS = "lock"
    const val UNLOCK_MS = 3 * 60_000L

    private val _hasPassword = MutableStateFlow(false)
    val hasPassword: StateFlow<Boolean> = _hasPassword

    /** Hasło z ostatniego udanego podania (tylko w pamięci, do szyfrowania eksportu) i do kiedy jest ważne. */
    @Volatile private var lastPassword: String? = null
    @Volatile private var unlockedUntil = 0L

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)

    fun load(c: Context) { _hasPassword.value = prefs(c).contains("hash") }

    fun isUnlocked(): Boolean = lastPassword != null && System.currentTimeMillis() < unlockedUntil

    /** Hasło do zaszyfrowania eksportu, gdy aplikacja jest odblokowana. */
    fun currentPassword(): String? = lastPassword?.takeIf { isUnlocked() }

    /** Odcisk palca włączony w ustawieniach (domyślnie tak, jeśli telefon go ma). */
    fun biometricEnabled(c: Context): Boolean = prefs(c).getBoolean("bio", true)

    fun setBiometricEnabled(c: Context, on: Boolean) { prefs(c).edit().putBoolean("bio", on).apply() }

    /** Po udanym odcisku: odblokowanie PIN-em zapisanym w magazynie kluczy. */
    fun unlockWithBiometric(c: Context): String? {
        val pin = prefs(c).getString("vault", null)?.let { PinVault.open(it) } ?: return null
        unlock(pin)
        return pin
    }

    fun setPassword(c: Context, password: String) {
        require(password.length >= Crypto.MIN_LENGTH)
        val salt = Crypto.salt()
        val vault = runCatching { PinVault.seal(password) }.getOrNull()
        prefs(c).edit().putString("salt", b64(salt)).putString("hash", b64(Crypto.hash(password, salt))).putString("vault", vault).apply()
        _hasPassword.value = true
        unlock(password)
    }

    fun verify(c: Context, password: String): Boolean {
        val p = prefs(c)
        val salt = p.getString("salt", null) ?: return false
        val hash = p.getString("hash", null) ?: return false
        val ok = Crypto.matches(password, unb64(salt), unb64(hash))
        if (ok) unlock(password)
        return ok
    }

    fun removePassword(c: Context) {
        prefs(c).edit().clear().apply()
        PinVault.delete()
        _hasPassword.value = false
        lock()
    }

    fun lock() { lastPassword = null; unlockedUntil = 0 }

    private fun unlock(password: String) {
        lastPassword = password
        unlockedUntil = System.currentTimeMillis() + UNLOCK_MS
    }
}
