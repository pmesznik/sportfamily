package pl.sportfamily.app.librus

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject

/** Konto Librusa jednego dziecka wraz z ostatnio pobranymi ocenami. */
class LibrusAccount(val login: String, val password: String, val fetchedAt: String, val grades: List<LibrusGrade>)

/**
 * Plik na dziecko, szyfrowany AES-GCM kluczem z Android Keystore. Leży w noBackupFilesDir,
 * więc nie trafia do kopii Androida; nasza kopia (Backup.kt) też go nie obejmuje.
 */
object LibrusStore {
    private const val ALIAS = "librus"
    private const val STORE = "AndroidKeyStore"

    private fun dir(c: Context) = File(c.noBackupFilesDir, "librus")
    private fun file(c: Context, childId: Long) = File(dir(c), "$childId.bin")

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(STORE).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
        }.generateKey()
    }

    fun save(c: Context, childId: Long, account: LibrusAccount) {
        val grades = account.grades.map {
            JSONObject().put("subject", it.subject).put("grade", it.grade).put("date", it.date)
                .put("semester", it.semester).put("category", it.category).put("kind", it.kind)
        }
        val json = JSONObject()
            .put("login", account.login).put("password", account.password).put("fetchedAt", account.fetchedAt)
            .put("grades", JSONArray(grades))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val data = cipher.doFinal(json.toString().toByteArray())
        dir(c).mkdirs()
        file(c, childId).writeBytes(byteArrayOf(cipher.iv.size.toByte()) + cipher.iv + data)
    }

    /** null, gdy nie ma konta albo pliku nie da się odczytać. */
    fun load(c: Context, childId: Long): LibrusAccount? = runCatching {
        val bytes = file(c, childId).readBytes()
        val n = bytes[0].toInt()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 1, n))
        val json = JSONObject(String(cipher.doFinal(bytes, 1 + n, bytes.size - 1 - n)))
        val list = json.getJSONArray("grades")
        val grades = (0 until list.length()).map { i ->
            val g = list.getJSONObject(i)
            LibrusGrade(
                g.getString("subject"), g.getString("grade"), g.getString("date"),
                g.getInt("semester"), g.getString("category"), g.getString("kind"),
            )
        }
        LibrusAccount(json.getString("login"), json.getString("password"), json.getString("fetchedAt"), grades)
    }.getOrNull()

    fun delete(c: Context, childId: Long) {
        file(c, childId).delete()
    }

    fun deleteAll(c: Context) {
        dir(c).deleteRecursively()
        runCatching { KeyStore.getInstance(STORE).apply { load(null) }.deleteEntry(ALIAS) }
    }
}
