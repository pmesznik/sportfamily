package pl.sportfamily.app.domain

import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.ChecklistCheck
import pl.sportfamily.app.data.ChecklistItem
import pl.sportfamily.app.data.Child
import pl.sportfamily.app.data.EventChild
import pl.sportfamily.app.data.EventEntity
import pl.sportfamily.app.data.EventException
import pl.sportfamily.app.data.EventPerson
import pl.sportfamily.app.data.Person
import pl.sportfamily.app.data.asMember
import pl.sportfamily.app.data.SchoolKind
import pl.sportfamily.app.data.TaskEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Komplet danych planu, z którego wyliczamy wystąpienia. */
data class PlannerData(
    val children: List<Child> = emptyList(),
    val persons: List<Person> = emptyList(),
    val events: List<EventEntity> = emptyList(),
    val eventChildren: List<EventChild> = emptyList(),
    /** Dorośli uczestnicy wydarzeń (kolizje osób). */
    val eventPersons: List<EventPerson> = emptyList(),
    val exceptions: List<EventException> = emptyList(),
    val checklist: List<ChecklistItem> = emptyList(),
    val checks: List<ChecklistCheck> = emptyList(),
    val tasks: List<TaskEntity> = emptyList(),
    /** Ręcznie dodane dni wolne od lekcji. */
    val customDaysOff: List<CustomDayOff> = emptyList(),
    /** Inne godziny lub osoby w wybrane dni tygodnia serii. */
    val dayRules: List<pl.sportfamily.app.data.EventDayRule> = emptyList(),
    /** Zmiany pojedynczych terminów. */
    val overrides: List<pl.sportfamily.app.data.OccurrenceOverride> = emptyList(),
    /** Lekcje, na które dzieci nie chodzą (zwolnienia, grupy). */
    val hiddenLessons: List<pl.sportfamily.app.data.HiddenLesson> = emptyList(),
    /** Województwo do terminu ferii; null = ferie nieuwzględniane. */
    val voivodeship: Voivodeship? = null,
) {
    /** Domownicy: rodzina (z kolorem i własnymi zajęciami). Osoby spoza rodziny tylko wożą dzieci. */
    val family: List<Person> get() = persons.filter { it.isFamily }

    /** Dni bez lekcji w przedziale, z opisem (święta, przerwy, ferie, dni dodane ręcznie). */
    fun daysOff(from: LocalDate, to: LocalDate): Map<LocalDate, String> =
        SchoolCalendar.daysOff(from, to, voivodeship, customDaysOff)
}

data class Occurrence(
    val event: EventEntity,
    val date: LocalDate,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val children: List<Child>,
    val dropOff: Person?,
    val pickUp: Person?,
    val checklist: List<ChecklistItem>,
    val checkedIds: Set<Long>,
    /** Ten termin ma własną zmianę (inna osoba lub godzina tylko tego dnia). */
    val changedThisDay: Boolean = false,
    /** Ten dzień tygodnia ma w serii własne ustawienia. */
    val dayRule: pl.sportfamily.app.data.EventDayRule? = null,
    /** Kogo jeszcze zabrać w tym terminie (termin, potem seria). */
    val alsoTake: String = "",
    /** Transport nie dotyczy tego terminu (seria albo zmiana na ten dzień). */
    val noTransport: Boolean = false,
    /** Zawiezienie nie dotyczy (wybrano "Nie dotyczy" przy Zawozi). */
    val dropOffNA: Boolean = false,
    /** Odbiór nie dotyczy (wybrano "Nie dotyczy" przy Odbiera). */
    val pickUpNA: Boolean = false,
    /** Dziecko jest już na miejscu po poprzednich zajęciach w tym samym miejscu (nazwa tamtych zajęć). */
    val stayFrom: String? = null,
    /** Dziecko zostaje na miejscu na kolejne zajęcia w tym samym miejscu (nazwa tamtych zajęć). */
    val stayFor: String? = null,
    /** Dorośli uczestnicy (np. tata na wizycie u lekarza). */
    val people: List<Person> = emptyList(),
    /** W tym terminie nie sprawdzamy kolizji dorosłych. */
    val skipPeopleConflicts: Boolean = false,
    /** Numery lekcji, które dziecko ma wolne z powodu wyjścia ze szkoły (kino, wycieczka). */
    val skippedLessons: Set<Int> = emptySet(),
    /** Lekcje, na których nie ma tylko części dzieci z bloku szkoły: numer lekcji -> imiona dzieci poza szkołą. */
    val awayByLesson: Map<Int, List<String>> = emptyMap(),
) {
    /** Lekcje tego dnia bez tych, które pokrywa wyjście. */
    val lessonList: List<Lesson> get() = Lessons.parse(event.notes).filter { it.number !in skippedLessons }
    val isOuting: Boolean get() = event.category == Category.TRIP || (event.category == Category.SCHOOL && event.schoolKind == SchoolKind.OUTING)
    val key: String get() = "${event.id}_${date.toEpochDay()}"
    /** Dzieci i dorośli uczestnicy razem (do kolorów i znaczników). Dorośli mają ujemne id. */
    val attendees: List<Child> get() = children + people.map { it.asMember() }
    /** Samo wydarzenie dorosłych, np. wizyta taty u lekarza: bez dojazdu i osób wożących. */
    val adultsOnly: Boolean get() = children.isEmpty() && people.isNotEmpty()
    val allDay: Boolean get() = event.allDay
    val multiDay: Boolean get() = event.endDay > event.startDay

    /** Godzina wyjazdu: start minus dojazd minus zapas. Brak, gdy dojazd nieustawiony. */
    val departure: LocalDateTime?
        get() = if (event.travelMinutes > 0 && !event.allDay && stayFrom == null && !noTransport && !dropOffNA && !adultsOnly)
            start.minusMinutes((event.travelMinutes + event.bufferMinutes).toLong()) else null

    val checklistDone: Int get() = checklist.count { it.id in checkedIds }
    /** Czy trzeba kogoś do zawiezienia / odbioru: nie, gdy dziecko zostaje w tym samym miejscu na kolejne zajęcia. */
    val needsDropOff: Boolean get() = needsTransport && stayFrom == null && !dropOffNA
    val needsPickUp: Boolean get() = needsTransport && stayFor == null && !pickUpNA
    val needsTransport: Boolean
        get() = !noTransport && !adultsOnly && (event.travelMinutes > 0 || event.placeName.isNotBlank()) && !event.allDay && (event.category != Category.SCHOOL || event.schoolKind == SchoolKind.OUTING)

    /** Ktoś naprawdę jedzie po dziecko (także ze szkoły): nie zostaje na kolejne zajęcia, a dojazd nie jest wyłączony. */
    val hasPickUpTrip: Boolean get() = stayFor == null && !noTransport && !pickUpNA && !adultsOnly

    fun overlapsDay(day: LocalDate): Boolean =
        !start.toLocalDate().isAfter(day) && !end.toLocalDate().isBefore(day)
}

enum class ConflictKind { NO_DRIVER, NO_PICKUP, CHILD_OVERLAP, DRIVER_OVERLAP, PERSON_OVERLAP }

data class Conflict(val kind: ConflictKind, val a: Occurrence, val b: Occurrence? = null)

object Planner {
    /** Polski rok szkolny kończy się w ostatni piątek czerwca. */
    fun schoolYearEnd(year: Int): LocalDate =
        LocalDate.of(year, 6, 30).with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.FRIDAY))


    fun dayBit(dow: DayOfWeek): Int = 1 shl (dow.value - 1)

    /** Daty wystąpień wydarzenia w przedziale [from, to] (włącznie). */
    fun datesFor(e: EventEntity, from: LocalDate, to: LocalDate, cancelledDays: Set<Long> = emptySet()): List<LocalDate> {
        if (e.repeatDays == 0) {
            val s = LocalDate.ofEpochDay(e.startDay)
            val en = LocalDate.ofEpochDay(maxOf(e.endDay, e.startDay))
            return if (!en.isBefore(from) && !s.isAfter(to) && e.startDay !in cancelledDays) listOf(s) else emptyList()
        }
        val first = maxOf(from.toEpochDay(), e.startDay)
        val last = minOf(to.toEpochDay(), e.repeatUntilDay ?: Long.MAX_VALUE)
        if (first > last) return emptyList()
        val out = ArrayList<LocalDate>()
        // Co N tygodni: liczymy tygodnie od poniedziałku tygodnia, w którym seria się zaczyna.
        val every = e.repeatEveryWeeks.coerceAtLeast(1)
        val startMonday = LocalDate.ofEpochDay(e.startDay).let { it.minusDays(it.dayOfWeek.value - 1L) }.toEpochDay()
        var d = first
        while (d <= last) {
            val date = LocalDate.ofEpochDay(d)
            val week = Math.floorDiv(d - startMonday, 7L)
            if (e.repeatDays and dayBit(date.dayOfWeek) != 0 && week % every == 0L && d !in cancelledDays) out += date
            d++
        }
        return out
    }

    fun occurrences(data: PlannerData, from: LocalDate, to: LocalDate): List<Occurrence> {
        val childById = data.children.associateBy { it.id }
        val personById = data.persons.associateBy { it.id }
        val childrenByEvent = data.eventChildren.groupBy({ it.eventId }, { it.childId })
        val peopleByEvent = data.eventPersons.groupBy({ it.eventId }, { it.personId })
        val cancelled = data.exceptions.groupBy({ it.eventId }, { it.day })
        val itemsByEvent = data.checklist.groupBy { it.eventId }
        val checksByDay = data.checks.groupBy({ it.day }, { it.itemId })
        val off = data.daysOff(from, to)
        val rulesByEvent = data.dayRules.groupBy { it.eventId }.mapValues { (_, l) -> l.associateBy { it.weekday } }
        val overrides = data.overrides.associateBy { it.eventId to it.day }
        // Pierwsza ustawiona wartość wygrywa: zmiana terminu, potem dzień tygodnia, potem seria. NOBODY = nikt.
        fun isNA(vararg ids: Long?): Boolean = ids.firstOrNull { it != null } == pl.sportfamily.app.data.NOBODY
        fun person(vararg ids: Long?): Person? {
            val id = ids.firstOrNull { it != null } ?: return null
            return if (id == pl.sportfamily.app.data.NOBODY) null else personById[id]
        }

        return data.events.flatMap { e ->
            val lessons = e.category == Category.SCHOOL && (e.schoolKind == null || e.schoolKind == SchoolKind.LESSONS)
            datesFor(e, from, to, cancelled[e.id]?.toSet() ?: emptySet())
                // W dni wolne od szkoły nie ma lekcji. Sprawdziany, prace domowe i treningi zostają.
                .filter { !(lessons && e.repeatDays != 0 && it in off) }
                .map { date ->
                val rule = if (e.repeatDays != 0) rulesByEvent[e.id]?.get(date.dayOfWeek.value) else null
                val ov = overrides[e.id to date.toEpochDay()]
                val sMin = ov?.startMinute ?: rule?.startMinute ?: e.startMinute
                val eMin = ov?.endMinute ?: rule?.endMinute ?: e.endMinute
                val start: LocalDateTime
                val end: LocalDateTime
                if (e.allDay) {
                    start = date.atStartOfDay()
                    end = date.plusDays(e.endDay - e.startDay).atTime(LocalTime.MAX)
                } else {
                    start = date.atTime(minuteToTime(sMin))
                    val endDate = date.plusDays(e.endDay - e.startDay)
                    val rawEnd = endDate.atTime(minuteToTime(eMin))
                    // Po północy (np. 23:00-01:00): koniec następnego dnia. Inaczej błędny koniec = start + 1 h.
                    val overnight = !rawEnd.isAfter(start) && sMin >= 20 * 60 && eMin <= 6 * 60 && eMin < sMin
                    end = when {
                        rawEnd.isAfter(start) -> rawEnd
                        overnight -> rawEnd.plusDays(1)
                        else -> start.plusHours(1)
                    }
                }
                Occurrence(
                    event = e,
                    date = date,
                    start = start,
                    end = end,
                    children = childrenByEvent[e.id].orEmpty().mapNotNull { childById[it] }
                        .sortedBy { it.sortOrder },
                    dropOff = person(ov?.dropOffPersonId, rule?.dropOffPersonId, e.dropOffPersonId),
                    pickUp = person(ov?.pickUpPersonId, rule?.pickUpPersonId, e.pickUpPersonId),
                    checklist = itemsByEvent[e.id].orEmpty(),
                    checkedIds = checksByDay[date.toEpochDay()].orEmpty().toSet(),
                    changedThisDay = ov != null,
                    dayRule = rule,
                    alsoTake = (ov?.alsoTake ?: e.alsoTake).trim(),
                    noTransport = ov?.noTransport ?: e.noTransport,
                    dropOffNA = isNA(ov?.dropOffPersonId, rule?.dropOffPersonId, e.dropOffPersonId),
                    pickUpNA = isNA(ov?.pickUpPersonId, rule?.pickUpPersonId, e.pickUpPersonId),
                    people = peopleByEvent[e.id].orEmpty().mapNotNull { personById[it] },
                    skipPeopleConflicts = ov?.skipPeopleConflicts ?: false,
                )
            }
        }.sortedWith(compareBy<Occurrence>({ !it.allDay }, { it.start }, { it.event.title }))
            .let { applyOutings(it, data.hiddenLessons) }
            .let { markStays(it) }
    }

    private fun isLessonBlock(o: Occurrence) =
        o.event.category == Category.SCHOOL && (o.event.schoolKind == null || o.event.schoolKind == SchoolKind.LESSONS)

    /**
     * Wyjście ze szkoły i ukryte lekcje (dziecko na nie nie chodzi) zabierają dziecku lekcje; gdy nic nie zostaje,
     * blok lekcji znika, a gdy zostają, blok zaczyna się od pierwszej i kończy na ostatniej pozostałej lekcji.
     */
    private fun applyOutings(all: List<Occurrence>, hidden: List<pl.sportfamily.app.data.HiddenLesson>): List<Occurrence> {
        val outings = all.filter { it.isOuting }
        if (outings.isEmpty() && hidden.isEmpty()) return all
        return all.mapNotNull { o ->
            if (!isLessonBlock(o)) return@mapNotNull o
            val kids = o.children.map { it.id }.toSet()
            val mine = outings.filter { out -> out.children.any { it.id in kids } }
            val hasHidden = hidden.any { it.childId in kids }
            if (mine.isEmpty() && !hasHidden) return@mapNotNull o
            val lessons = Lessons.parse(o.event.notes)
            if (lessons.isEmpty()) {
                // Bez rozpisanych lekcji: blok znika, gdy wyjście obejmuje cały jego czas.
                return@mapNotNull if (mine.any { !it.start.isAfter(o.start) && !it.end.isBefore(o.end) }) null else o
            }
            fun skippedBy(c: Child): Set<Int> = lessons.filter {
                coveredByOuting(it, o.date, c, outings) || HiddenLessons.isHidden(hidden, c.id, o.date, it, lessons)
            }.map { it.number }.toSet()
            val perChild = o.children.associateWith { skippedBy(it) }
            // Znika to, czego nie ma żadne dziecko z bloku; reszta dostaje oznaczenie, kto jest poza szkołą.
            val skipped = perChild.values.reduce { a, b -> a intersect b }
            val away = lessons.map { it.number }.filter { it !in skipped }.mapNotNull { n ->
                perChild.filter { n in it.value }.keys.map { it.name }.takeIf { it.isNotEmpty() }?.let { n to it }
            }.toMap()
            when {
                skipped.size == lessons.size -> null
                skipped.isEmpty() && away.isEmpty() -> o
                else -> {
                    val left = lessons.filter { it.number !in skipped }
                    // Blok kurczy się do pozostałych lekcji: czas po ostatniej albo przed pierwszą jest wolny.
                    val trimmed = if (skipped.isEmpty() || o.allDay || o.multiDay) o else o.copy(
                        start = o.date.atStartOfDay().plusMinutes(left.minOf { it.startMinute }.toLong()),
                        end = o.date.atStartOfDay().plusMinutes(left.maxOf { it.endMinute }.toLong()),
                    )
                    trimmed.copy(skippedLessons = skipped, awayByLesson = away)
                }
            }
        }
    }

    private fun coveredByOuting(l: Lesson, day: LocalDate, c: Child, outings: List<Occurrence>): Boolean {
        val ls = day.atStartOfDay().plusMinutes(l.startMinute.toLong())
        val le = day.atStartOfDay().plusMinutes(l.endMinute.toLong())
        return outings.any { out -> out.children.any { it.id == c.id } && out.start.isBefore(le) && out.end.isAfter(ls) }
    }

    /**
     * Które lekcje tracą dzieci tego dnia przez wyjścia i wyjazdy. Liczone z planu sprzed wyjść,
     * bo blok szkoły, z którego nic nie zostaje, znika z [occurrences].
     */
    fun lessonsLost(data: PlannerData, day: LocalDate): Map<Child, Set<Int>> {
        val outings = occurrences(data, day, day).filter { it.isOuting }
        if (outings.isEmpty()) return emptyMap()
        val ids = outings.map { it.event.id }.toSet()
        val blocks = occurrences(data.copy(events = data.events.filterNot { it.id in ids }), day, day)
            .filter { isLessonBlock(it) && it.date == day }
        return outings.flatMap { it.children }.distinctBy { it.id }.associateWith { c ->
            blocks.filter { b -> b.children.any { it.id == c.id } }
                .flatMap { Lessons.parse(it.event.notes) }
                .filter { coveredByOuting(it, day, c, outings) }
                .map { it.number }.toSortedSet()
        }.filterValues { it.isNotEmpty() }
    }

    /** "3-5" dla trzech i więcej kolejnych numerów, inaczej "3, 5". */
    fun numbersLabel(numbers: Set<Int>): String {
        val l = numbers.sorted()
        return if (l.size > 2 && l.last() - l.first() == l.size - 1) "${l.first()}-${l.last()}" else l.joinToString(", ")
    }

    /** Maks. przerwa, w której dziecko zostaje na miejscu między zajęciami w tym samym miejscu. */
    const val STAY_GAP_MINUTES = 90L

    private fun place(o: Occurrence) = o.event.placeName.trim().lowercase()

    /** Zajęcia w tym samym miejscu jedne po drugich (np. tenis i ogólnorozwojowe na tych samych kortach): bez przewozu. */
    private fun markStays(all: List<Occurrence>): List<Occurrence> {
        val timed = all.filter { !it.allDay && !it.multiDay && place(it).isNotEmpty() }
        fun follows(a: Occurrence, b: Occurrence): Boolean =
            a.event.id != b.event.id && a.date == b.date && place(a) == place(b) &&
                a.children.any { c -> b.children.any { it.id == c.id } } &&
                !a.end.isAfter(b.start) && java.time.Duration.between(a.end, b.start).toMinutes() <= STAY_GAP_MINUTES
        return all.map { o ->
            if (o !in timed) o
            else {
                val prev = timed.filter { follows(it, o) }.maxByOrNull { it.end }
                val next = timed.filter { follows(o, it) }.minByOrNull { it.start }
                if (prev == null && next == null) o else o.copy(stayFrom = prev?.event?.title, stayFor = next?.event?.title)
            }
        }
    }

    /**
     * Konflikty: brak kierowcy, to samo dziecko w dwóch miejscach naraz,
     * ta sama osoba wiezie lub odbiera w nakładających się oknach.
     */
    fun conflicts(occ: List<Occurrence>): List<Conflict> {
        val out = ArrayList<Conflict>()
        occ.filter { it.needsDropOff && it.dropOff == null }.forEach { out += Conflict(ConflictKind.NO_DRIVER, it) }
        occ.filter { it.needsPickUp && it.pickUp == null }.forEach { out += Conflict(ConflictKind.NO_PICKUP, it) }

        val timed = occ.filter { !it.allDay && !it.multiDay }
        for (i in timed.indices) for (j in i + 1 until timed.size) {
            val a = timed[i]
            val b = timed[j]
            if (a.event.id == b.event.id) continue
            val sharedChild = a.children.any { c -> b.children.any { it.id == c.id } }
            val schoolPair = a.event.category == Category.SCHOOL || b.event.category == Category.SCHOOL
            if (sharedChild && !schoolPair && overlaps(a.start, a.end, b.start, b.end)) {
                out += Conflict(ConflictKind.CHILD_OVERLAP, a, b)
                continue
            }
            if (personConflict(a, b) || personConflict(b, a)) {
                out += Conflict(ConflictKind.PERSON_OVERLAP, a, b)
                continue
            }
            if (a.dropOff != null && a.dropOff.id == b.dropOff?.id && a.departure != null && b.departure != null &&
                a.event.placeName != b.event.placeName &&
                overlaps(a.departure!!, a.start, b.departure!!, b.start)
            ) {
                out += Conflict(ConflictKind.DRIVER_OVERLAP, a, b)
                continue
            }
            if (a.pickUp != null && a.pickUp.id == b.pickUp?.id && a.event.placeName != b.event.placeName && a.hasPickUpTrip && b.hasPickUpTrip &&
                overlaps(a.end, a.end.plusMinutes(a.event.travelMinutes.toLong()), b.end, b.end.plusMinutes(b.event.travelMinutes.toLong()))
            ) {
                out += Conflict(ConflictKind.DRIVER_OVERLAP, a, b)
                continue
            }
            // Odbiór jednego dziecka kontra zawóz drugiego przez tę samą osobę (w obie strony).
            if (a.event.placeName != b.event.placeName && (pickThenDrop(a, b) || pickThenDrop(b, a))) {
                out += Conflict(ConflictKind.DRIVER_OVERLAP, a, b)
            }
        }
        return out.sortedBy { it.a.start }
    }

    /** Dorosły uczestnik [a] jest w tym czasie zajęty czymś innym w [b]: też jako uczestnik albo wiozący/odbierający. */
    private fun personConflict(a: Occurrence, b: Occurrence): Boolean {
        if (a.people.isEmpty() || a.skipPeopleConflicts) return false
        return a.people.any { p ->
            val attends = b.people.any { it.id == p.id } && !b.skipPeopleConflicts && overlaps(a.start, a.end, b.start, b.end)
            val drops = b.dropOff?.id == p.id && b.departure != null && overlaps(a.start, a.end, b.departure!!, b.start)
            val picks = b.pickUp?.id == p.id && b.stayFor == null && b.needsPickUp &&
                overlaps(a.start, a.end, b.end, b.end.plusMinutes(b.event.travelMinutes.toLong()))
            attends || drops || picks
        }
    }

    /** [pick] odbiera osoba, która w tym samym czasie ma zawieźć [drop]. */
    private fun pickThenDrop(pick: Occurrence, drop: Occurrence): Boolean {
        if (!pick.hasPickUpTrip) return false
        val who = pick.pickUp ?: return false
        if (who.id != drop.dropOff?.id) return false
        val dep = drop.departure ?: return false
        return overlaps(pick.end, pick.end.plusMinutes(pick.event.travelMinutes.toLong()), dep, drop.start)
    }

    private fun overlaps(s1: LocalDateTime, e1: LocalDateTime, s2: LocalDateTime, e2: LocalDateTime) =
        s1.isBefore(e2) && s2.isBefore(e1)

    fun minuteToTime(m: Int): LocalTime = LocalTime.of((m / 60).coerceIn(0, 23), m % 60)
}
