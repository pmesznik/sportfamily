package pl.sportfamily.app.domain

import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.SchoolKind
import java.text.Normalizer
import java.time.LocalDate

/** Filtr wyszukiwania: rodzaj wydarzeń do pokazania. */
enum class SearchFilter(val label: String) {
    ALL("Wszystko"),
    TESTS("Sprawdziany i kartkówki"),
    HOMEWORK("Prace domowe i projekty"),
    SPORT("Sport"),
    EXTRA("Zajęcia dodatkowe"),
    SCHOOL("Szkoła"),
    FAMILY("Rodzina i ważne"),
}

/** Zakres czasu wyszukiwania. */
enum class SearchWhen(val label: String) { UPCOMING("Nadchodzące"), PAST("Minione"), ALL("Wszystkie") }

/** Wynik: termin wydarzenia. [repeating] = to jedno z wielu powtórzeń serii (pokazujemy tylko jedno). [seriesLabel] opis powtarzania. */
data class SearchHit(val occurrence: Occurrence, val repeating: Boolean)

object EventSearch {
    /** Ile dni wstecz i w przód przeszukujemy. */
    const val RANGE_DAYS = 365L

    internal fun norm(s: String): String =
        Normalizer.normalize(s.lowercase().replace('ł', 'l'), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    fun matchesFilter(e: pl.sportfamily.app.data.EventEntity, f: SearchFilter): Boolean = when (f) {
        SearchFilter.ALL -> true
        SearchFilter.TESTS -> e.category == Category.SCHOOL && (e.schoolKind == SchoolKind.TEST || e.schoolKind == SchoolKind.QUIZ)
        SearchFilter.HOMEWORK -> e.category == Category.SCHOOL && (e.schoolKind == SchoolKind.HOMEWORK || e.schoolKind == SchoolKind.PROJECT)
        SearchFilter.SPORT -> e.category == Category.SPORT
        SearchFilter.EXTRA -> e.category == Category.EXTRA
        SearchFilter.SCHOOL -> e.category == Category.SCHOOL
        SearchFilter.FAMILY -> e.category in setOf(Category.FAMILY, Category.IMPORTANT, Category.DOCTOR, Category.BIRTHDAY, Category.GUESTS, Category.OUTING, Category.TRIP)
    }

    /**
     * Szuka wydarzeń. Wszystkie słowa z [query] muszą pasować (bez wielkości liter i polskich znaków) do nazwy, miejsca,
     * notatek, trenera, imion dzieci albo [extraText] (np. rodzaj wydarzenia: "kartkówka", "sport").
     * Serie powtarzane pokazuje raz (najbliższy termin w przód albo ostatni w tył), pojedyncze terminy każdy osobno.
     */
    fun search(
        data: PlannerData, today: LocalDate, query: String, filter: SearchFilter, whenMode: SearchWhen,
        extraText: (pl.sportfamily.app.data.EventEntity) -> String = { "" },
        childIds: Set<Long> = emptySet(),
    ): List<SearchHit> {
        val words = norm(query).split(' ', ',', '.').filter { it.isNotBlank() }
        val from = when (whenMode) { SearchWhen.UPCOMING -> today; else -> today.minusDays(RANGE_DAYS) }
        val to = when (whenMode) { SearchWhen.PAST -> today.minusDays(1); else -> today.plusDays(RANGE_DAYS) }
        val events = data.events.filter { matchesFilter(it, filter) }
        if (events.isEmpty()) return emptyList()
        val scoped = data.copy(events = events)
        val all = Planner.occurrences(scoped, from, to)
        val kids = data.eventChildren.groupBy({ it.eventId }, { it.childId })

        val matching = all.filter { o ->
            val e = o.event
            (childIds.isEmpty() || (kids[e.id].orEmpty()).any { it in childIds }) &&
                (words.isEmpty() || run {
                    val hay = norm(listOf(e.title, e.placeName, e.address, e.notes, e.coachName, extraText(e), o.children.joinToString(" ") { it.name }).joinToString(" "))
                    words.all { it in hay }
                })
        }
        val hits = matching.groupBy { it.event.id }.flatMap { (_, occs) ->
            val e = occs.first().event
            if (e.repeatDays != 0) {
                val pick = occs.filter { it.date >= today }.minByOrNull { it.start } ?: occs.maxByOrNull { it.start }
                listOfNotNull(pick?.let { SearchHit(it, true) })
            } else occs.map { SearchHit(it, false) }
        }
        return if (whenMode == SearchWhen.PAST) hits.sortedByDescending { it.occurrence.start } else hits.sortedBy { it.occurrence.start }
    }
}
