package pl.sportfamily.app.backup

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationManagerCompat
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.sportfamily.app.SportFamilyApp
import pl.sportfamily.app.notify.ReminderReceiver
import pl.sportfamily.app.notify.ReminderScheduler
import pl.sportfamily.app.security.Crypto
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** Wynik importu danych. */
sealed interface ImportResult {
    /** Plik zaszyfrowany innym hasłem niż obecne hasło rodzica: trzeba podać hasło pliku. */
    data object NeedsPassword : ImportResult
    data class Error(val message: String) : ImportResult
}

/** Eksport i import wszystkich danych (zaszyfrowany plik) oraz zerowanie aplikacji. */
object DataTools {
    fun exportFileName() = "Sharetime_dane_${java.time.LocalDate.now()}.sfk"

    /** Zapisuje wszystkie dane zaszyfrowane hasłem. Zwraca komunikat błędu albo null. */
    suspend fun export(context: Context, uri: Uri, password: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val zip = ByteArrayOutputStream().also { Backup.write(context, it) }.toByteArray()
            val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Nie można zapisać pliku")
            out.use { it.write(Crypto.encrypt(zip, password)) }
        }.exceptionOrNull()?.let { "Eksport nie powiódł się: ${it.message ?: it.javaClass.simpleName}" }
    }

    /**
     * Importuje plik eksportu (zaszyfrowany) albo kopię zapasową (ZIP). Przy powodzeniu aplikacja
     * uruchamia się od nowa i funkcja nie wraca. [password] to hasło pliku.
     */
    suspend fun import(context: Context, uri: Uri, password: String?): ImportResult = withContext(Dispatchers.IO) {
        val bytes = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            ?: return@withContext ImportResult.Error("Nie można otworzyć pliku.")
        val zip = if (Crypto.isEncrypted(bytes)) {
            password?.let { Crypto.decrypt(bytes, it) } ?: return@withContext ImportResult.NeedsPassword
        } else bytes
        ImportResult.Error(Backup.restore(context, ByteArrayInputStream(zip)) ?: "Nie udało się wczytać danych.")
    }

    /** Usuwa wszystkie dane i ustawienia, wyłącza kopię i przypomnienia, uruchamia aplikację od nowa. */
    suspend fun reset(context: Context): Nothing = withContext(Dispatchers.IO) {
        val app = context.applicationContext as SportFamilyApp
        WorkManager.getInstance(app).cancelAllWork()
        // Alarm przypomnień i pokazane powiadomienia.
        val pi = PendingIntent.getBroadcast(app, 0, Intent(app, ReminderReceiver::class.java).setAction(ReminderScheduler.ACTION_TICK),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        pi?.let { app.getSystemService(AlarmManager::class.java).cancel(it) }
        NotificationManagerCompat.from(app).cancelAll()
        // Zwalniamy dostęp do miejsca kopii.
        app.contentResolver.persistedUriPermissions.forEach {
            runCatching { app.contentResolver.releasePersistableUriPermission(it.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        }
        app.database.clearAllTables()
        listOf("reminders", "backup", "settings", "lock", "librus_calendar", "librus_plan_undo", "librus_plan_auto", "librus_bg").forEach { app.deleteSharedPreferences(it) }
        pl.sportfamily.app.security.PinVault.delete()
        pl.sportfamily.app.librus.LibrusStore.deleteAll(app)
        val launch = app.packageManager.getLaunchIntentForPackage(app.packageName)!!
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        app.startActivity(launch)
        Runtime.getRuntime().exit(0)
        throw IllegalStateException("restart")
    }
}
