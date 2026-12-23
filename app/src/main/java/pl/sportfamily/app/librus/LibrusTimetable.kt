package pl.sportfamily.app.librus

import java.time.DayOfWeek
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject
import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.EventChild
import pl.sportfamily.app.data.EventEntity
import pl.sportfamily.app.data.SchoolKind
import pl.sportfamily.app.domain.Lessons
import pl.sportfamily.app.domain.Planner

/**
 * Plan lekcji z Librusa jako bloki "Szkoła" (jeden na dzień tygodnia, lekcje w notatce), czyli w tym samym
 * kształcie co plan z Excela. Istniejący blok dziecka dostaje nowe lekcje i zachowuje id, więc zostają
 * miejsce, osoby wożące i odwołane dni. Wyjścia, kartkówki i sprawdziany to osobne wpisy i ich nie ruszamy.
 */
object LibrusTimetable {
    const val TAG = "librus-plan"

    /**
     * Od kiedy i do kiedy wstawiamy plan. W wakacje plan zaczyna się 1 września nowego roku szkolnego
     * i trwa do ostatniego piątku czerwca, poza wakacjami zaczyna się dziś.
     */
    fun period(today: LocalDate): Pair<LocalDate, LocalDate> {
        val summer = today.isAfter(Planner.schoolYearEnd(today.year)) && today.monthValue < 9
        return if (summer) LocalDate.of(today.year, 9, 1) to Planner.schoolYearEnd(today.year + 1)
        else today to Planner.schoolYearEnd(if (today.monthValue >= 9) today.year + 1 else today.year)
    }

    /** Poniedziałek tygodnia do pobrania: w wakacje pierwszy pełny tydzień roku szkolnego, poza nimi przyszły tydzień. */
    fun weekToFetch(today: LocalDate): LocalDate {
        val base = if (isSummer(today)) LocalDate.of(today.year, 9, 1) else today
        return base.with(java.time.temporal.TemporalAdjusters.next(DayOfWeek.MONDAY))
    }

    private fun isSummer(today: LocalDate) = today.isAfter(Planner.schoolYearEnd(today.year)) && today.monthValue < 9

    /** Znacznik pobrania dla [autoStep]: tydzień planu, a w wakacje dzień, bo wtedy pobieramy ciągle ten sam tydzień września. */
    fun stepKey(today: LocalDate): String = (if (isSummer(today)) today else weekToFetch(today)).toString()

    fun signature(lessons: List<LibrusLesson>): String =
        lessons.sortedWith(compareBy({ it.day }, { it.from })).joinToString("|") { "${it.day}.${it.number}.${it.from}-${it.to}.${it.subject}" }.hashCode().toString()

    /** [apply]: wstaw teraz. [pending]: co zapamiętać do następnego pobrania (null = nic nie czeka). */
    data class AutoStep(val apply: Boolean, val pending: String?)

    /**
     * Automatyczna aktualizacja ostrożnie: zmianę wstawiamy dopiero, gdy ten sam plan widzimy w dwóch
     * pobraniach z różnych tygodni ([week]) i oddalonych o co najmniej [minGapMillis], żeby jednorazowy
     * tydzień (wycieczka, zastępstwa) nie przepisał stałego planu. [pending] ma postać "podpis@czas@tydzień".
     * [immediate] (pierwszy plan dziecka albo nowy rok szkolny) wstawia od razu.
     */
    fun autoStep(
        result: Result, signature: String, pending: String?, now: Long, week: String = "",
        minGapMillis: Long = 12 * 3600_000L, immediate: Boolean = false,
    ): AutoStep {
        if (result.save.isEmpty()) return AutoStep(false, null)
        if (immediate) return AutoStep(true, null)
        val parts = pending?.split('@').orEmpty()
        val sameSig = parts.getOrNull(0) == signature
        val since = parts.getOrNull(1)?.toLongOrNull()
        val firstWeek = parts.getOrNull(2).orEmpty()
        if (sameSig && since != null && firstWeek != week && now - since >= minGapMillis) return AutoStep(true, null)
        if (sameSig && since != null) return AutoStep(false, pending)
        return AutoStep(false, "$signature@$now@$week")
    }

    data class Change(val event: EventEntity, val childIds: List<Long>)

    data class Result(val save: List<Change>, val days: List<Int>)

    private fun minutes(hm: String): Int? {
        val p = hm.split(':')
        val h = p.getOrNull(0)?.toIntOrNull() ?: return null
        val m = p.getOrNull(1)?.toIntOrNull() ?: return null
        return h * 60 + m
    }

    private fun hm(m: Int) = "%d:%02d".format(m / 60, m % 60)

    private fun isLessons(e: EventEntity) =
        e.category == Category.SCHOOL && (e.schoolKind == null || e.schoolKind == SchoolKind.LESSONS) && e.repeatDays != 0

    /**
     * Dni bez lekcji w pobranym tygodniu zostawiamy bez zmian (mogło to być święto albo dzień wolny).
     * Blok wspólny z rodzeństwem albo obejmujący kilka dni nie jest nadpisywany: odpinamy od niego to
     * dziecko albo importowane dni i dodajemy osobne bloki.
     */
    fun merge(
        lessons: List<LibrusLesson>,
        events: List<EventEntity>,
        links: List<EventChild>,
        childId: Long,
        today: LocalDate,
        until: LocalDate,
    ): Result {
        val week = lessons.filter { it.day in 1..5 }.groupBy { it.day }.toSortedMap().mapNotNull { (day, list) ->
            val parsed = list.mapNotNull { l ->
                val from = minutes(l.from) ?: return@mapNotNull null
                val to = minutes(l.to) ?: return@mapNotNull null
                Triple(from, to, l)
            }.sortedBy { it.first }
            if (parsed.isEmpty()) null else day to parsed
        }
        if (week.isEmpty()) return Result(emptyList(), emptyList())
        val imported = week.fold(0) { mask, (day, _) -> mask or Planner.dayBit(DayOfWeek.of(day)) }

        val kidsOf = links.groupBy({ it.eventId }, { it.childId })
        val mine = events.filter { isLessons(it) && childId in kidsOf[it.id].orEmpty() }
        val blocks = mine.filter { (it.repeatUntilDay ?: Long.MAX_VALUE) >= today.toEpochDay() }
        // Miejsce i osoby wożące bierzemy też z bloków z zeszłego roku szkolnego (najnowszy pierwszy).
        val inherit = mine.sortedByDescending { it.repeatUntilDay ?: Long.MAX_VALUE }
        // Własny blok jednego dnia można po prostu zaktualizować (po jednym na dzień).
        val reuse = blocks.filter { kidsOf[it.id] == listOf(childId) && Integer.bitCount(it.repeatDays) == 1 && it.repeatDays and imported != 0 }
            .distinctBy { it.repeatDays }.associateBy { it.repeatDays }

        val save = ArrayList<Change>()
        blocks.filter { it.repeatDays and imported != 0 && it !in reuse.values }.forEach { e ->
            val kids = kidsOf[e.id].orEmpty()
            val rest = e.repeatDays and imported.inv()
            if (kids.size > 1) {
                save += Change(e, kids - childId)
                if (rest != 0) save += Change(e.copy(id = 0, repeatDays = rest), listOf(childId))
            } else {
                // Blok bez żadnego dnia kończymy wczoraj, zamiast kasować historię.
                save += if (rest != 0) Change(e.copy(repeatDays = rest), kids)
                else Change(e.copy(repeatUntilDay = today.toEpochDay() - 1), kids)
            }
        }

        week.forEach { (day, parsed) ->
            // Numeracja jak w Librusie.
            val notes = parsed.joinToString("\n") { (from, to, l) -> "${l.number}. ${hm(from)}-${hm(to)} ${l.subject}" }
            val start = parsed.first().first
            val end = parsed.maxOf { it.second }
            val bit = Planner.dayBit(DayOfWeek.of(day))
            val old = reuse[bit]
            if (old == null) {
                // Miejsce, dojazd i osoby wożące przejmujemy z dotychczasowego bloku tego dnia.
                val from = inherit.firstOrNull { it.repeatDays and bit != 0 }
                save += Change(
                    EventEntity(
                        title = "Szkoła", category = Category.SCHOOL, schoolKind = SchoolKind.LESSONS,
                        startDay = today.toEpochDay(), startMinute = start, endMinute = end,
                        repeatDays = bit, repeatUntilDay = until.toEpochDay(), notes = notes, importTag = TAG,
                        placeName = from?.placeName.orEmpty(), address = from?.address.orEmpty(),
                        travelMinutes = from?.travelMinutes ?: 0, bufferMinutes = from?.bufferMinutes ?: 10,
                        dropOffPersonId = from?.dropOffPersonId, pickUpPersonId = from?.pickUpPersonId,
                        noTransport = from?.noTransport ?: false,
                    ),
                    listOf(childId),
                )
            } else {
                // Blok przejmuje Librus (znacznik), więc ponowny import z Excela z zastąpieniem go nie zdubluje.
                val e = old.copy(startMinute = start, endMinute = end, notes = notes, importTag = TAG)
                if (e != old) save += Change(e, listOf(childId))
            }
        }
        return Result(save, week.map { it.first })
    }

    data class DayPreview(val day: Int, val now: List<String>, val after: String)

    private fun describe(e: EventEntity): String {
        val subjects = Lessons.parse(e.notes).map { it.subject }
        return if (subjects.isEmpty()) "${e.title} ${hm(e.startMinute)}-${hm(e.endMinute)}" else subjects.joinToString(", ")
    }

    /** Podgląd przed zapisem: dzień po dniu, co jest teraz i co będzie. */
    fun preview(
        lessons: List<LibrusLesson>,
        events: List<EventEntity>,
        links: List<EventChild>,
        childId: Long,
        today: LocalDate,
    ): List<DayPreview> {
        val mine = links.filter { it.childId == childId }.map { it.eventId }.toSet()
        return lessons.filter { it.day in 1..5 }.groupBy { it.day }.toSortedMap().map { (day, list) ->
            val bit = Planner.dayBit(DayOfWeek.of(day))
            val now = events.filter {
                isLessons(it) && it.id in mine && it.repeatDays and bit != 0 && (it.repeatUntilDay ?: Long.MAX_VALUE) >= today.toEpochDay()
            }.map(::describe)
            DayPreview(day, now, list.sortedBy { minutes(it.from) }.joinToString(", ") { it.subject })
        }
    }

    /**
     * Cykliczne wpisy wyglądające na plan lekcji, których import nie rozpoznaje (blok bez dziecka albo
     * szkoła wpisana jako inny rodzaj). Zostaną obok nowych bloków, więc ostrzegamy.
     */
    fun possibleDuplicates(
        days: List<Int>,
        events: List<EventEntity>,
        links: List<EventChild>,
        childId: Long,
        today: LocalDate,
    ): List<String> {
        val mask = days.fold(0) { m, d -> m or Planner.dayBit(DayOfWeek.of(d)) }
        val kidsOf = links.groupBy({ it.eventId }, { it.childId })
        return events.filter { e ->
            val kids = kidsOf[e.id].orEmpty()
            val title = e.title.lowercase()
            val looksLikeSchool = (e.category == Category.SCHOOL && e.schoolKind != SchoolKind.OUTING) ||
                "szkoła" in title || "lekcj" in title
            e.repeatDays and mask != 0 && (e.repeatUntilDay ?: Long.MAX_VALUE) >= today.toEpochDay() &&
                looksLikeSchool && (kids.isEmpty() || childId in kids) && !(isLessons(e) && childId in kids)
        }.map { "${it.title} ${hm(it.startMinute)}-${hm(it.endMinute)}" }.distinct()
    }

    /** Pola bloku, które import potrafi zmienić. */
    data class Before(val id: Long, val start: Int, val end: Int, val notes: String, val days: Int, val until: Long?, val childIds: List<Long>)

    /** Zapis do cofnięcia ostatniego wstawienia: poprzednie wartości i id dodanych bloków. */
    data class Undo(val changed: List<Before>, val added: List<Long>) {
        fun toJson(): String = JSONObject()
            .put("added", JSONArray(added))
            .put("changed", JSONArray(changed.map { b ->
                JSONObject().put("id", b.id).put("start", b.start).put("end", b.end).put("notes", b.notes)
                    .put("days", b.days).put("until", b.until ?: -1L).put("kids", JSONArray(b.childIds))
            }))
            .toString()

        companion object {
            fun fromJson(text: String): Undo? = runCatching {
                val j = JSONObject(text)
                fun longs(a: JSONArray) = (0 until a.length()).map { a.getLong(it) }
                Undo(
                    j.getJSONArray("changed").objects().map { b ->
                        Before(
                            b.getLong("id"), b.getInt("start"), b.getInt("end"), b.getString("notes"), b.getInt("days"),
                            b.getLong("until").takeIf { it >= 0 }, longs(b.getJSONArray("kids")),
                        )
                    },
                    longs(j.getJSONArray("added")),
                )
            }.getOrNull()
        }
    }
}
