package pl.sportfamily.app.librus

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import pl.sportfamily.app.SportFamilyApp
import pl.sportfamily.app.data.Child
import pl.sportfamily.app.data.Repository
import pl.sportfamily.app.notify.Notifier

/** Ustawienia i planowanie sprawdzania Librusa w tle. */
object LibrusBackground {
    private const val PREFS = "librus_bg"
    private const val WORK = "librus_bg_check"
    const val EVERY_HOURS = 1L

    /** Od 6:00 do 16:00 co godzinę, od 16:00 do 6:00 co 3 godziny (czas lokalny). Zadanie budzi się co godzinę i pomija zbędne pobrania. */
    fun minGapMinutes(hour: Int): Long = if (hour in 6..15) 55L else 175L

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Sprawdzanie w tle (domyślnie włączone). */
    fun enabled(c: Context) = prefs(c).getBoolean("enabled", true)

    /** true: nowości same trafiają do kalendarza; false (domyślnie): aplikacja najpierw pyta. */
    fun auto(c: Context) = prefs(c).getBoolean("auto", false)

    fun setEnabled(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("enabled", on).apply()
        schedule(c, replace = true)
    }

    fun setAuto(c: Context, on: Boolean) = prefs(c).edit().putBoolean("auto", on).apply()

    fun schedule(c: Context, replace: Boolean = false) {
        val wm = WorkManager.getInstance(c)
        if (!enabled(c)) { wm.cancelUniqueWork(WORK); return }
        val req = PeriodicWorkRequestBuilder<LibrusWorker>(EVERY_HOURS, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(1, TimeUnit.HOURS)
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, req)
    }
}

/** Wspólne stosowanie świeżych danych z Librusa do kalendarza (aplikacja i zadanie w tle). */
object LibrusSync {
    private const val PREFS = "librus_calendar"

    /** Wpis czekający na zgodę użytkownika. */
    data class Pending(val child: Child, val item: LibrusCalendar.Item)

    /**
     * Stosuje świeże dane do kalendarza dziecka. W trybie [auto] nowe wpisy są dodawane od razu, w przeciwnym razie
     * tylko usuwa te, których Librus już nie ma, a nowe czekają na zgodę. Zwraca nowe wpisy (dodane albo oczekujące).
     */
    suspend fun syncCalendar(c: Context, repo: Repository, childId: Long, fresh: LibrusData, auto: Boolean, today: LocalDate): List<LibrusCalendar.Item> {
        val eventsOk = "terminarz" !in fresh.unavailable
        val homeworkOk = "zadania domowe" !in fresh.unavailable
        if (!eventsOk && !homeworkOk) return emptyList()
        val prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = "seen_$childId"
        val seen = prefs.getStringSet(key, emptySet()).orEmpty()
        val items = LibrusCalendar.items(fresh, today)
        val plan = repo.planLibrusCalendar(childId, items, seen, today, eventsOk, homeworkOk)
        if (auto) {
            repo.applyLibrusPlan(childId, plan)
            prefs.edit().putStringSet(key, plan.seen).apply()
        } else {
            repo.applyLibrusPlan(childId, plan.copy(toAdd = emptyList()))
            // Nowe wpisy nie mogą trafić do "widzianych", bo wtedy nigdy nie zostałyby zaproponowane.
            val newTags = items.map { it.tag }.toSet() - seen
            prefs.edit().putStringSet(key, plan.seen - newTags).apply()
        }
        return plan.toAdd
    }

    /** Wpisy z ostatnio pobranych danych, których nie ma w kalendarzu i które nie zostały jeszcze dodane ani odrzucone. */
    suspend fun pending(c: Context, repo: Repository, children: List<Child>, today: LocalDate): List<Pending> {
        val prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return children.flatMap { child ->
            val data = LibrusStore.load(c, child.id)?.data ?: return@flatMap emptyList()
            val seen = prefs.getStringSet("seen_${child.id}", emptySet()).orEmpty()
            val plan = repo.planLibrusCalendar(child.id, LibrusCalendar.items(data, today), seen, today, "terminarz" !in data.unavailable, "zadania domowe" !in data.unavailable)
            plan.toAdd.map { Pending(child, it) }
        }
    }

    /** Dodaje oczekujące wpisy do kalendarza ([add] = true) albo oznacza je jako odrzucone. */
    suspend fun resolve(c: Context, repo: Repository, pending: List<Pending>, add: Boolean, today: LocalDate) {
        val prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        pending.groupBy { it.child.id }.forEach { (id, list) ->
            val key = "seen_$id"
            val seen = prefs.getStringSet(key, emptySet()).orEmpty()
            if (add) repo.applyLibrusPlan(id, LibrusCalendar.Plan(list.map { it.item }, emptyList(), seen))
            prefs.edit().putStringSet(key, seen + list.map { it.item.tag }).apply()
        }
    }

    /**
     * Plan lekcji w tle: to samo co [pl.sportfamily.app.ui.MainViewModel] po ręcznym pobraniu. Pierwszy plan dziecka wchodzi od razu,
     * dalsze zmiany po zobaczeniu w dwóch pobraniach z różnych tygodni. Zwraca true, gdy plan został zmieniony.
     */
    suspend fun applyPlanInBackground(c: Context, repo: Repository, child: Child, fresh: LibrusData): Boolean {
        val auto = c.getSharedPreferences("librus_plan_auto", Context.MODE_PRIVATE)
        if (auto.getBoolean("off_${child.id}", false) || "plan lekcji" in fresh.unavailable || fresh.timetable.isEmpty()) return false
        val d = repo.data.first()
        val (from, until) = LibrusTimetable.period(LocalDate.now())
        val result = LibrusTimetable.merge(fresh.timetable, d.events, d.eventChildren, child.id, from, until)
        val key = "pending_${child.id}"
        val kids = d.eventChildren.filter { it.childId == child.id }.map { it.eventId }.toSet()
        val first = d.events.none { it.importTag == LibrusTimetable.TAG && it.id in kids && (it.repeatUntilDay ?: Long.MAX_VALUE) >= from.toEpochDay() }
        val step = LibrusTimetable.autoStep(
            result, LibrusTimetable.signature(fresh.timetable), auto.getString(key, null), System.currentTimeMillis(),
            week = LibrusTimetable.stepKey(LocalDate.now()), immediate = first,
        )
        auto.edit().apply { if (step.pending == null) remove(key) else putString(key, step.pending) }.apply()
        if (!step.apply) return false
        val undo = repo.applyLessons(result.save)
        c.getSharedPreferences("librus_plan_undo", Context.MODE_PRIVATE).edit().putString("${child.id}", undo.toJson()).apply()
        return true
    }

    fun describe(item: LibrusCalendar.Item): String {
        val day = LocalDate.ofEpochDay(item.event.startDay).format(DateTimeFormatter.ofPattern("d.MM"))
        return "${item.event.title} ($day)"
    }
}

/** Co jakiś czas pobiera dane z Librusa także przy zamkniętej aplikacji i pokazuje powiadomienie z nowościami. */
class LibrusWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val fmt = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")

    override suspend fun doWork(): Result {
        val c = applicationContext
        if (!LibrusBackground.enabled(c)) return Result.success()
        val gap = LibrusBackground.minGapMinutes(LocalDateTime.now().hour)
        val repo = (c as SportFamilyApp).repository
        val auto = LibrusBackground.auto(c)
        val calPrefs = c.getSharedPreferences("librus_calendar", Context.MODE_PRIVATE)
        var retry = false
        for (child in repo.data.first().children) {
            val account = LibrusStore.load(c, child.id) ?: continue
            val last = runCatching { LocalDateTime.parse(account.fetchedAt, fmt) }.getOrNull()
            // Aplikacja właśnie sama pobrała dane: nie męczymy Librusa drugi raz.
            if (last != null && java.time.Duration.between(last, LocalDateTime.now()).toMinutes() < gap) continue
            calPrefs.edit().putLong("try_${child.id}", System.currentTimeMillis()).apply()
            try {
                val data = LibrusClient.fetch(account.login, account.password)
                LibrusStore.save(c, child.id, LibrusAccount(account.login, account.password, LocalDateTime.now().format(fmt), data))
                val today = LocalDate.now()
                val items = LibrusSync.syncCalendar(c, repo, child.id, data, auto, today)
                runCatching { LibrusSync.applyPlanInBackground(c, repo, child, data) }
                val grades = LibrusCalendar.newGrades(account.data, data, today)
                // Pending przy trybie "pytaj" wraca przy każdym pobraniu, więc powiadamiamy tylko o tym, czego jeszcze nie pokazaliśmy.
                val notified = calPrefs.getStringSet("notified_${child.id}", emptySet()).orEmpty()
                val fresh = items.filter { it.tag !in notified }
                calPrefs.edit().putStringSet("notified_${child.id}", (notified + items.map { it.tag }).toList().takeLast(300).toSet()).apply()
                if (fresh.isNotEmpty() || grades.isNotEmpty()) {
                    Notifier.showLibrus(c, child, fresh.map(LibrusSync::describe), grades.map { "${it.subject}: ${it.grade}" }, auto)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: LibrusException) {
                // Odrzucone logowanie: ponawianie od razu mogłoby zablokować konto, czekamy do następnego przebiegu.
            } catch (e: java.io.IOException) {
                retry = true
            } catch (e: Exception) {
                // Zmiana w Librusie: bez powiadomień, spróbujemy przy następnym przebiegu.
            }
        }
        // Widżety na ekranie głównym od razu pokazują świeże odwołania, zastępstwa i terminy.
        pl.sportfamily.app.notify.ReminderScheduler.requestRefresh(c)
        return if (retry && runAttemptCount < 2) Result.retry() else Result.success()
    }
}
