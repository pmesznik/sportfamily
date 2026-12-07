package pl.sportfamily.app.librus

import android.util.Log
import java.io.IOException
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.URL
import java.net.URLEncoder
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Błąd z komunikatem do pokazania użytkownikowi. Nigdy nie zawiera loginu, hasła ani odpowiedzi serwera. */
class LibrusException(message: String) : IOException(message)

/**
 * Nieoficjalny dostęp do Librus Synergii, tylko do odczytu: logowanie loginem Synergii (sesja na ciasteczkach)
 * i odczyt JSON z gateway/api/2.0. Ciasteczka żyją tylko w pamięci, przez jedno pobranie.
 */
object LibrusClient {
    private const val TAG = "Librus"
    private const val START = "https://synergia.librus.pl/loguj/portalRodzina"
    private const val AUTH = "https://api.librus.pl/OAuth/Authorization?client_id=46"
    private const val GRANT = "https://api.librus.pl/OAuth/Authorization/Grant?client_id=46"
    private const val API = "https://synergia.librus.pl/gateway/api/2.0/"

    suspend fun fetch(login: String, password: String, today: LocalDate = LocalDate.now()): LibrusData = withContext(Dispatchers.IO) {
        val session = Session()
        // Start od strony Synergii: ustawia ciasteczka sesji i parametr state dla OAuth.
        session.request("$START?v=${System.currentTimeMillis() / 1000}")
        val (loginCode, loginBody) = session.request(AUTH, form = mapOf("action" to "login", "login" to login, "pass" to password))
        val answer = runCatching { org.json.JSONObject(loginBody) }.getOrNull()
        Log.w(TAG, "logowanie: kod $loginCode, status ${answer?.optString("status")}")
        if (answer?.optString("status") == "error") {
            val reason = answer.optJSONArray("errors")?.optJSONObject(0)?.optString("message").orEmpty()
            throw LibrusException("Librus odrzucił logowanie: ${reason.ifBlank { "kod $loginCode" }}")
        }
        // Po poprawnym haśle Librus podaje następny krok w polu goTo.
        val goTo = answer?.optString("goTo").orEmpty()
        if (goTo.isNotEmpty()) {
            val step = session.request(URL(URL(AUTH), goTo).toString()).first
            Log.w(TAG, "krok goTo ${goTo.substringBefore('?')}: kod $step")
        }
        var first = session.request("${API}Grades")
        if (first.first != 200) {
            Log.w(TAG, "Grades przed Grant: kod ${first.first}")
            session.request(GRANT)
            first = session.request("${API}Grades")
        }
        if (first.first != 200) {
            Log.w(TAG, "Grades po Grant: kod ${first.first}")
            throw LibrusException(
                "Nie udało się otworzyć dziennika (logowanie $loginCode, oceny ${first.first}). " +
                    "Librus może wymagać dodatkowej weryfikacji na stronie."
            )
        }
        // Tylko odczyt. Dział niedostępny dla konta pomijamy i zapisujemy jego nazwę.
        val unavailable = LinkedHashSet<String>()
        fun optional(path: String): String? {
            val (code, body) = session.request(API + path)
            if (code != 200) Log.w(TAG, "${path.substringBefore('?')}: kod $code")
            return body.takeIf { code == 200 }
        }
        fun <T> section(name: String, path: String, parse: (String) -> List<T>): List<T> {
            val body = optional(path)
            val result = body?.let { runCatching { parse(it) }.getOrNull() }
            if (result == null) unavailable += name
            return result.orEmpty()
        }
        val subjects = optional("Subjects")
        val users = optional("Users")
        val grades = try {
            LibrusParser.grades(first.second, subjects, optional("Grades/Categories"), users, optional("Grades/Comments"))
        } catch (e: org.json.JSONException) {
            throw LibrusException("Librus zwrócił dane w nieznanym formacie.")
        }
        val attendance = section("frekwencja", "Attendances") {
            LibrusParser.attendance(it, optional("Attendances/Types"), optional("Lessons"), subjects)
        }
        val events = section("terminarz", "HomeWorks") {
            LibrusParser.events(it, optional("HomeWorks/Categories"), subjects, users)
        }
        val homework = section("zadania domowe", "HomeWorkAssignments") { LibrusParser.homework(it, users) }
        // Najpierw przyszły tydzień (bez bieżących odwołań), a gdy jest pusty, to bieżący.
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val week = LibrusTimetable.weekToFetch(today)
        val changes = LinkedHashSet<LibrusLessonChange>()
        fun withChanges(body: String): String { runCatching { LibrusParser.changes(body) }.getOrNull()?.let { changes += it }; return body }
        var currentFetched = false
        var timetable = section("plan lekcji", "Timetables?weekStart=$week") { LibrusParser.timetable(withChanges(it)) }
        // W wakacje bieżącego tygodnia nie ma sensu pobierać: to plan zeszłego roku.
        if (timetable.isEmpty() && "plan lekcji" !in unavailable && week == monday.plusWeeks(1)) {
            currentFetched = true
            timetable = section("plan lekcji", "Timetables?weekStart=$monday") { LibrusParser.timetable(withChanges(it)) }
        }
        // Bieżący tydzień służy tylko do jednorazowych odwołań i zastępstw (plan stały bierzemy z następnego tygodnia).
        // Jedno dodatkowe zapytanie przy tym samym pobraniu; jego brak nie jest błędem.
        if (!currentFetched && monday != week) optional("Timetables?weekStart=$monday")?.let { withChanges(it) }
        LibrusData(grades, attendance, events, homework, timetable, unavailable.toList(), changes.toList())
    }
    private class Session {
        private val cookies = CookieManager(null, CookiePolicy.ACCEPT_ALL)

        /** Zapytanie z ręczną obsługą przekierowań, wyłącznie po HTTPS w domenie librus.pl. */
        fun request(address: String, form: Map<String, String>? = null): Pair<Int, String> {
            var url = URL(address)
            var body = form?.entries?.joinToString("&") { "${it.key}=${URLEncoder.encode(it.value, "UTF-8")}" }
            repeat(10) {
                if (url.protocol != "https" || !(url.host == "librus.pl" || url.host.endsWith(".librus.pl"))) {
                    throw LibrusException("Librus przekierował pod nieoczekiwany adres.")
                }
                val c = url.openConnection() as HttpsURLConnection
                try {
                    c.instanceFollowRedirects = false
                    c.connectTimeout = 15_000
                    c.readTimeout = 20_000
                    cookies.get(url.toURI(), emptyMap())["Cookie"]?.takeIf { it.isNotEmpty() }
                        ?.let { c.setRequestProperty("Cookie", it.joinToString("; ")) }
                    body?.let { data ->
                        c.requestMethod = "POST"
                        c.doOutput = true
                        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                        c.outputStream.use { it.write(data.toByteArray()) }
                    }
                    val code = c.responseCode
                    // Bez parametrów i ciasteczek: tylko adres i kod, do diagnozy.
                    Log.w(TAG, "${url.host}${url.path} -> $code")
                    cookies.put(url.toURI(), c.headerFields.filterKeys { it != null })
                    // Wersja 1 dawałaby nagłówek Cookie w formacie, którego serwery nie czytają.
                    cookies.cookieStore.cookies.forEach { it.version = 0 }
                    val next = c.getHeaderField("Location")
                    if (code in 300..399 && next != null) {
                        url = URL(url, next)
                        body = null
                    } else {
                        val stream = if (code < 400) c.inputStream else c.errorStream
                        return code to stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    }
                } finally {
                    c.disconnect()
                }
            }
            throw LibrusException("Librus przekierowuje w kółko.")
        }
    }
}
