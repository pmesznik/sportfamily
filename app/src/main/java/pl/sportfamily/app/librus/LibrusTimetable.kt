package pl.sportfamily.app.librus

import java.time.DayOfWeek
import java.time.LocalDate
import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.EventChild
import pl.sportfamily.app.data.EventEntity
import pl.sportfamily.app.data.SchoolKind
import pl.sportfamily.app.domain.Planner

/**
 * Plan lekcji z Librusa jako bloki "Szkoła" (jeden na dzień tygodnia, lekcje w notatce), czyli w tym samym
 * kształcie co plan z Excela. Istniejący blok dziecka dostaje nowe lekcje i zachowuje id, więc zostają
 * miejsce, osoby wożące i odwołane dni. Wyjścia, kartkówki i sprawdziany to osobne wpisy i ich nie ruszamy.
 */
object LibrusTimetable {
    const val TAG = "librus-plan"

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
        val blocks = events.filter {
            isLessons(it) && childId in kidsOf[it.id].orEmpty() && (it.repeatUntilDay ?: Long.MAX_VALUE) >= today.toEpochDay()
        }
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
                save += Change(
                    EventEntity(
                        title = "Szkoła", category = Category.SCHOOL, schoolKind = SchoolKind.LESSONS,
                        startDay = today.toEpochDay(), startMinute = start, endMinute = end,
                        repeatDays = bit, repeatUntilDay = until.toEpochDay(), notes = notes, importTag = TAG,
                    ),
                    listOf(childId),
                )
            } else {
                val e = old.copy(startMinute = start, endMinute = end, notes = notes)
                if (e != old) save += Change(e, listOf(childId))
            }
        }
        return Result(save, week.map { it.first })
    }
}
