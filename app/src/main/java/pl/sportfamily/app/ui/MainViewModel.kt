package pl.sportfamily.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import pl.sportfamily.app.data.xlsx.Xlsx
import pl.sportfamily.app.domain.ImportOptions
import pl.sportfamily.app.domain.ParsedPlan
import pl.sportfamily.app.domain.PlanExport
import pl.sportfamily.app.domain.PlanImport
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import pl.sportfamily.app.ui.theme.SchoolSettings
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.sportfamily.app.SportFamilyApp
import pl.sportfamily.app.data.ChecklistItem
import pl.sportfamily.app.data.Child
import pl.sportfamily.app.data.CustomProduct
import pl.sportfamily.app.data.EventEntity
import pl.sportfamily.app.data.Person
import pl.sportfamily.app.data.ShoppingItem
import pl.sportfamily.app.data.TaskEntity
import pl.sportfamily.app.domain.PlannerData
import java.time.LocalDate
import java.time.LocalDateTime

/** null w stanie oznacza "jeszcze się ładuje". */
class MainViewModel(app: Application) : AndroidViewModel(app) {
    val repo = (app as SportFamilyApp).repository

    val data: StateFlow<PlannerData?> = combine(repo.data, SchoolSettings.voivodeship) { d, v -> d.copy(voivodeship = v) }
        .map<PlannerData, PlannerData?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Bieżący czas, odświeżany co 30 s, żeby oś dnia i odliczanie były aktualne. */
    val now: StateFlow<LocalDateTime> = flow {
        while (true) {
            emit(LocalDateTime.now().withSecond(0).withNano(0))
            delay(30_000)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LocalDateTime.now())

    fun toggleCheck(itemId: Long, day: LocalDate) = viewModelScope.launch { repo.toggleCheck(itemId, day) }
    fun cancelOccurrence(eventId: Long, day: LocalDate) = viewModelScope.launch { repo.cancelOccurrence(eventId, day) }
    fun deleteEvent(eventId: Long) = viewModelScope.launch { repo.deleteEvent(eventId) }

    /** Rozdziela zajęcie wielodniowe na osobne dni. */
    fun splitEvent(eventId: Long) = viewModelScope.launch { repo.splitEvent(eventId) }

    fun hideLessons(rules: List<pl.sportfamily.app.data.HiddenLesson>) = viewModelScope.launch { rules.forEach { repo.hideLesson(it) } }
    fun restoreLesson(id: Long) = viewModelScope.launch { repo.restoreLesson(id) }
    fun saveChild(child: Child) = viewModelScope.launch { repo.saveChild(child) }
    fun deleteChild(child: Child) = viewModelScope.launch {
        repo.deleteChild(child)
        // Razem z dzieckiem znika zapisany login i dane z Librusa.
        withContext(Dispatchers.IO) { pl.sportfamily.app.librus.LibrusStore.delete(getApplication<Application>(), child.id) }
    }
    fun savePerson(person: Person) = viewModelScope.launch { repo.savePerson(person) }
    fun deletePerson(person: Person) = viewModelScope.launch { repo.deletePerson(person) }

    fun saveTask(task: TaskEntity) = viewModelScope.launch { repo.saveTask(task) }
    fun deleteTask(task: TaskEntity) = viewModelScope.launch { repo.deleteTask(task) }
    fun toggleTask(task: TaskEntity) = saveTask(task.copy(done = !task.done))

    val shopping: StateFlow<List<ShoppingItem>> = repo.shopping.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun saveShopping(item: ShoppingItem) = viewModelScope.launch { repo.saveShopping(item) }
    fun deleteShopping(item: ShoppingItem) = viewModelScope.launch { repo.deleteShopping(item) }
    val customProducts: StateFlow<List<CustomProduct>> = repo.customProducts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun saveCustomProduct(p: CustomProduct) = viewModelScope.launch { repo.saveCustomProduct(p) }
    fun deleteCustomProduct(p: CustomProduct) = viewModelScope.launch { repo.deleteCustomProduct(p) }
    fun clearBought() = viewModelScope.launch { repo.clearBought() }

    fun seedDemo() = viewModelScope.launch { repo.seedDemo() }

    private val planPrefs = app.getSharedPreferences("librus_plan_undo", android.content.Context.MODE_PRIVATE)

    /** Dzieci, dla których można cofnąć ostatnie wstawienie planu z Librusa. */
    val planUndo = MutableStateFlow(planPrefs.all.keys.mapNotNull { it.toLongOrNull() }.toSet())

    fun applyLessons(childId: Long, changes: List<pl.sportfamily.app.librus.LibrusTimetable.Change>) = viewModelScope.launch {
        val undo = repo.applyLessons(changes)
        planPrefs.edit().putString("$childId", undo.toJson()).apply()
        planUndo.value += childId
    }

    fun undoLessons(childId: Long) = viewModelScope.launch {
        planPrefs.getString("$childId", null)?.let { pl.sportfamily.app.librus.LibrusTimetable.Undo.fromJson(it) }?.let { repo.undoLessons(it) }
        planPrefs.edit().remove("$childId").apply()
        planUndo.value -= childId
    }

    private val autoPrefs = app.getSharedPreferences("librus_plan_auto", android.content.Context.MODE_PRIVATE)

    /** Dzieci, którym użytkownik wyłączył samoczynną aktualizację planu (domyślnie jest włączona). */
    val planAutoOff = MutableStateFlow(autoPrefs.all.keys.filter { it.startsWith("off_") }.mapNotNull { it.removePrefix("off_").toLongOrNull() }.toSet())

    fun setPlanAuto(childId: Long, on: Boolean) {
        autoPrefs.edit().apply { if (on) remove("off_$childId") else { putBoolean("off_$childId", true); remove("pending_$childId") } }.apply()
        planAutoOff.value = if (on) planAutoOff.value - childId else planAutoOff.value + childId
    }

    /** Po pobraniu: jeśli plan z Librusa różni się od kalendarza i jest ten sam w dwóch pobraniach, wstawia go. */
    private suspend fun autoApplyPlan(child: Child, lessons: List<pl.sportfamily.app.librus.LibrusLesson>) {
        val d = data.value ?: return
        val (from, until) = pl.sportfamily.app.librus.LibrusTimetable.period(LocalDate.now())
        val result = pl.sportfamily.app.librus.LibrusTimetable.merge(lessons, d.events, d.eventChildren, child.id, from, until)
        val key = "pending_${child.id}"
        // Pierwsze wstawienie planu dziecka (jeszcze nic od Librusa) robimy od razu, dalsze zmiany dopiero po potwierdzeniu.
        val kids = d.eventChildren.filter { it.childId == child.id }.map { it.eventId }.toSet()
        val first = d.events.none { it.importTag == pl.sportfamily.app.librus.LibrusTimetable.TAG && it.id in kids && (it.repeatUntilDay ?: Long.MAX_VALUE) >= from.toEpochDay() }
        val step = pl.sportfamily.app.librus.LibrusTimetable.autoStep(
            result, pl.sportfamily.app.librus.LibrusTimetable.signature(lessons), autoPrefs.getString(key, null), System.currentTimeMillis(),
            week = pl.sportfamily.app.librus.LibrusTimetable.stepKey(LocalDate.now()), immediate = first,
        )
        autoPrefs.edit().apply { if (step.pending == null) remove(key) else putString(key, step.pending) }.apply()
        if (step.apply) {
            applyLessons(child.id, result.save).join()
            val doubles = pl.sportfamily.app.librus.LibrusTimetable.possibleDuplicates(result.days, d.events, d.eventChildren, child.id, from)
            message.value = "Plan lekcji ${child.name} zaktualizowany z Librusa. Cofniesz to w Więcej > Librus." +
                if (doubles.isEmpty()) "" else " Uwaga, te wpisy mogą się powtarzać z planem: ${doubles.joinToString(", ")}."
        }
    }

    private val calPrefs = app.getSharedPreferences("librus_calendar", android.content.Context.MODE_PRIVATE)

    /** Nowe oceny z ostatniego pobrania do pokazania w okienku: (imię dziecka, ocena). */
    val gradeNews = MutableStateFlow<List<Pair<String, pl.sportfamily.app.librus.LibrusGrade>>>(emptyList())
    fun dismissGradeNews() { gradeNews.value = emptyList() }

    /**
     * Po każdym pobraniu z Librusa: wpisy do kalendarza dziecka i okienko z nowymi ocenami.
     * Wywołuje się z ekranu Librusa (ręczne odświeżenie) i z automatycznego odświeżenia po starcie.
     */
    fun onLibrusFetched(child: Child, previous: pl.sportfamily.app.librus.LibrusData?, fresh: pl.sportfamily.app.librus.LibrusData) = viewModelScope.launch {
        val today = LocalDate.now()
        val auto = pl.sportfamily.app.librus.LibrusBackground.auto(getApplication<Application>())
        pl.sportfamily.app.librus.LibrusSync.syncCalendar(getApplication<Application>(), repo, child.id, fresh, auto, today)
        if (!auto) loadPendingCalendar()
        if (child.id !in planAutoOff.value && "plan lekcji" !in fresh.unavailable && fresh.timetable.isNotEmpty()) autoApplyPlan(child, fresh.timetable)
        val news = pl.sportfamily.app.librus.LibrusCalendar.newGrades(previous, fresh, today).map { child.name to it }
        if (news.isNotEmpty()) gradeNews.value = gradeNews.value + news
        // Pasek w Kalendarzu ma pokazać świeżą godzinę także po pobraniu z ekranu Librus w Więcej.
        reloadLibrusStatus(repo.data.first().children)
    }

    /** Wpisy z Librusa czekające na zgodę (tryb "pytaj najpierw"). */
    val pendingCalendar = MutableStateFlow<List<pl.sportfamily.app.librus.LibrusSync.Pending>>(emptyList())

    fun loadPendingCalendar() = viewModelScope.launch {
        val ctx = getApplication<Application>()
        // Zadanie w tle mogło pobrać dane, gdy aplikacja była zwinięta: odświeżamy godzinę i odwołane lekcje.
        val children = repo.data.first().children
        reloadLibrusStatus(children)
        if (pl.sportfamily.app.librus.LibrusBackground.auto(ctx)) { pendingCalendar.value = emptyList(); return@launch }
        pendingCalendar.value = withContext(Dispatchers.IO) { pl.sportfamily.app.librus.LibrusSync.pending(ctx, repo, children, LocalDate.now()) }
    }

    /** [add] = true: dodaje oczekujące wpisy do kalendarza; false: odrzuca je na stałe. */
    fun resolvePendingCalendar(add: Boolean) = viewModelScope.launch {
        val list = pendingCalendar.value
        pendingCalendar.value = emptyList()
        pl.sportfamily.app.librus.LibrusSync.resolve(getApplication<Application>(), repo, list, add, LocalDate.now())
        if (add) message.value = "Dodano do kalendarza: ${list.size}."
    }

    fun dismissPendingCalendar() { pendingCalendar.value = emptyList() }

    private var autoChecked = false
    private val librusFmt = java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")

    /** Stan pobierania z Librusa pokazany w kalendarzu. */
    val librusStatus = MutableStateFlow(LibrusStatus())

    /** Czyta z dysku, kiedy ostatnio pobrano dane (najstarsze z kont dzieci, żeby "aktualne" nie kłamało). */
    private suspend fun reloadLibrusStatus(children: List<Child>) {
        val ctx = getApplication<Application>()
        val loaded = withContext(Dispatchers.IO) { children.mapNotNull { c -> pl.sportfamily.app.librus.LibrusStore.load(ctx, c.id)?.let { c.id to it } } }
        val accounts = loaded.map { it.second }
        val oldest = accounts.map { runCatching { LocalDateTime.parse(it.fetchedAt, librusFmt) }.getOrNull() }.let { l -> if (l.any { it == null }) null else l.filterNotNull().minOrNull() }
        librusStatus.value = librusStatus.value.copy(accounts = accounts.size, fetched = oldest)
        pl.sportfamily.app.librus.LibrusChanges.state.value = loaded.associate { (id, a) -> id to a.data.changes }
    }

    /** Jedno pobranie dla dziecka. Zwraca opis błędu albo null, gdy się udało. */
    private suspend fun fetchLibrusChild(child: Child, account: pl.sportfamily.app.librus.LibrusAccount): String? {
        val ctx = getApplication<Application>()
        return try {
            val data = pl.sportfamily.app.librus.LibrusClient.fetch(account.login, account.password)
            val now = LocalDateTime.now().format(librusFmt)
            withContext(Dispatchers.IO) {
                pl.sportfamily.app.librus.LibrusStore.save(ctx, child.id, pl.sportfamily.app.librus.LibrusAccount(account.login, account.password, now, data))
            }
            onLibrusFetched(child, account.data, data).join()
            null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: pl.sportfamily.app.librus.LibrusException) {
            e.message ?: "Librus odmówił pobrania."
        } catch (e: java.io.IOException) {
            "brak połączenia z Librusem"
        } catch (e: Exception) {
            "nie udało się pobrać danych"
        }
    }

    /** Przycisk "Pobierz dane z Librusa": pobiera dla wszystkich dzieci z kontem i pokazuje wynik. */
    fun refreshLibrus(children: List<Child>) {
        if (librusStatus.value.busy) return
        librusStatus.value = librusStatus.value.copy(busy = true, error = null, justOk = false)
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            var error: String? = null
            for (child in children) {
                val account = withContext(Dispatchers.IO) { pl.sportfamily.app.librus.LibrusStore.load(ctx, child.id) } ?: continue
                calPrefs.edit().putLong("try_${child.id}", System.currentTimeMillis()).apply()
                fetchLibrusChild(child, account)?.let { error = (error?.plus("; ") ?: "") + "${child.name}: $it" }
            }
            reloadLibrusStatus(children)
            librusStatus.value = librusStatus.value.copy(busy = false, error = error, justOk = error == null)
        }
    }

    /** Raz po starcie: dla dzieci z kontem Librusa, którego dane mają ponad 6 godzin, odświeża je po cichu. */
    fun autoRefreshLibrus(children: List<Child>) {
        if (autoChecked) return
        autoChecked = true
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            reloadLibrusStatus(children)
            children.forEach { child ->
                val account = withContext(Dispatchers.IO) { pl.sportfamily.app.librus.LibrusStore.load(ctx, child.id) } ?: return@forEach
                val last = runCatching { LocalDateTime.parse(account.fetchedAt, librusFmt) }.getOrNull()
                val tried = calPrefs.getLong("try_${child.id}", 0)
                val sixHours = 6 * 3600_000L
                if ((last != null && java.time.Duration.between(last, LocalDateTime.now()).toMillis() < sixHours) ||
                    System.currentTimeMillis() - tried < sixHours) return@forEach
                // Próbę zapisujemy przed pobraniem: błędne hasło nie może się powtarzać przy każdym uruchomieniu.
                calPrefs.edit().putLong("try_${child.id}", System.currentTimeMillis()).apply()
                librusStatus.value = librusStatus.value.copy(busy = true)
                val error = fetchLibrusChild(child, account)
                reloadLibrusStatus(children)
                librusStatus.value = librusStatus.value.copy(busy = false, error = error?.let { "${child.name}: $it" }, justOk = false)
            }
        }
    }

    fun addSchoolDayOff(day: LocalDate, label: String) = viewModelScope.launch { repo.addSchoolDayOff(day, label) }
    fun deleteSchoolDayOff(day: LocalDate) = viewModelScope.launch { repo.deleteSchoolDayOff(day) }

    // ---------- Import i eksport planu z Excela ----------

    /** Wczytany plan czekający na zatwierdzenie w podglądzie. */
    val importDraft = MutableStateFlow<ImportDraft?>(null)
    /** Krótki komunikat dla użytkownika (wynik importu lub eksportu). */
    val message = MutableStateFlow<String?>(null)

    fun readImport(uri: Uri) = viewModelScope.launch {
        val ctx = getApplication<Application>()
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val sheets = ctx.contentResolver.openInputStream(uri)!!.use { Xlsx.read(it) }
                val parsed = sheets.map { it.name to PlanImport.parse(it.rows) }
                parsed.maxByOrNull { (_, p) -> p.sections.sumOf { it.items.size } + p.dated.size }
                    ?: error("Plik nie ma żadnego arkusza")
            }
        }
        result.onSuccess { (sheet, plan) ->
            if (plan.isEmpty) message.value = plan.warnings.firstOrNull() ?: "W pliku nie ma planu do zaimportowania."
            else importDraft.value = ImportDraft(plan, sheet)
        }.onFailure { message.value = "Nie udało się odczytać pliku: ${it.message ?: "nieznany błąd"}" }
    }

    fun confirmImport(options: ImportOptions, replace: Boolean) = viewModelScope.launch {
        val plan = importDraft.value?.plan ?: return@launch
        val events = PlanImport.toEvents(plan, options).map { it.event to it.childIds }
        val off = PlanImport.daysOff(plan, options.from)
        val n = repo.importPlan(options.childId, replace, events, off)
        importDraft.value = null
        message.value = buildString {
            append("Dodano do kalendarza: $n")
            if (off.isNotEmpty()) append(", dni bez lekcji: ${off.size}")
            append(".")
        }
    }

    fun export(uri: Uri) = viewModelScope.launch {
        val ctx = getApplication<Application>()
        val d = data.value ?: return@launch
        val r = withContext(Dispatchers.IO) {
            runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { Xlsx.write(it, PlanExport.sheets(d, LocalDate.now())) } }
        }
        message.value = if (r.isSuccess) "Plan zapisany do pliku Excel." else "Nie udało się zapisać pliku: ${r.exceptionOrNull()?.message}"
    }

    suspend fun loadEvent(id: Long): EventDraftSource? {
        val e = repo.getEvent(id) ?: return null
        return EventDraftSource(e, repo.getEventChildIds(id), repo.getChecklist(id), repo.getDayRules(id), repo.getEventPersonIds(id))
    }

    fun saveEvent(event: EventEntity, childIds: List<Long>, checklist: List<ChecklistItem>, rules: List<pl.sportfamily.app.data.EventDayRule> = emptyList(), personIds: List<Long> = emptyList()) =
        viewModelScope.launch { repo.saveEvent(event, childIds, checklist, rules, personIds) }

    /** Zmiana osób tylko dla jednego terminu. Obie wartości null = usuń zmianę. */
    fun setOverride(eventId: Long, day: LocalDate, dropOff: Long?, pickUp: Long?, start: Int? = null, end: Int? = null, alsoTake: String? = null, noTransport: Boolean? = null, skipPeople: Boolean = false) = viewModelScope.launch {
        if (dropOff == null && pickUp == null && start == null && end == null && alsoTake == null && noTransport == null && !skipPeople) repo.clearOverride(eventId, day)
        else repo.setOverride(pl.sportfamily.app.data.OccurrenceOverride(eventId, day.toEpochDay(), start, end, dropOff, pickUp, alsoTake, noTransport, skipPeople))
    }
}

data class EventDraftSource(
    val event: EventEntity,
    val childIds: List<Long>,
    val checklist: List<ChecklistItem>,
    val dayRules: List<pl.sportfamily.app.data.EventDayRule> = emptyList(),
    val personIds: List<Long> = emptyList(),
)

data class ImportDraft(val plan: ParsedPlan, val sheetName: String)

/** [fetched] to najstarsze pobranie z kont dzieci; [error] to powód nieudanego ostatniego pobrania. */
data class LibrusStatus(
    val accounts: Int = 0,
    val fetched: LocalDateTime? = null,
    val busy: Boolean = false,
    val error: String? = null,
    val justOk: Boolean = false,
)
