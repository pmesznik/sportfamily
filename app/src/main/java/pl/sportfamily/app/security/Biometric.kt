package pl.sportfamily.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Odcisk palca (albo twarz) zamiast PIN-u rodzica. */
object Biometric {
    private const val AUTH = BIOMETRIC_STRONG or BIOMETRIC_WEAK

    /** Czy telefon ma czytnik i jest zapisany co najmniej jeden odcisk. */
    fun available(c: Context): Boolean = BiometricManager.from(c).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS

    /**
     * Pokazuje systemowe okno odcisku. [onFallback] = użytkownik wybrał "Użyj PIN-u",
     * [onCancel] = zamknął okno.
     */
    fun prompt(activity: FragmentActivity, reason: String, onSuccess: () -> Unit, onFallback: () -> Unit, onCancel: () -> Unit) {
        val cb = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            override fun onAuthenticationError(code: Int, msg: CharSequence) {
                if (code == BiometricPrompt.ERROR_NEGATIVE_BUTTON) onFallback() else onCancel()
            }
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("SportFamily: potwierdź, że to Ty")
            .setSubtitle(reason)
            .setNegativeButtonText("Użyj PIN-u")
            .setAllowedAuthenticators(AUTH)
            .build()
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), cb).authenticate(info)
    }
}

/**
 * PIN zaszyfrowany kluczem z magazynu kluczy Androida (klucz nie opuszcza telefonu).
 * Potrzebny, żeby po odcisku palca dało się zaszyfrować eksport tym samym PIN-em.
 */
internal object PinVault {
    private const val ALIAS = "sportfamily_pin"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return gen.generateKey()
    }

    fun seal(pin: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(c.iv + c.doFinal(pin.toByteArray()), Base64.NO_WRAP)
    }

    fun open(sealed: String): String? = runCatching {
        val b = Base64.decode(sealed, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12)) }
        String(c.doFinal(b, 12, b.size - 12))
    }.getOrNull()

    fun delete() = runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS) }
}
