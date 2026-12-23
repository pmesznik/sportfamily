package pl.sportfamily.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.Child
import pl.sportfamily.app.data.EventChild
import pl.sportfamily.app.data.EventEntity
import pl.sportfamily.app.data.SchoolKind
import java.time.LocalDate

class EventSearchTest {
    private val today = LocalDate.of(2026, 11, 12) // czwartek
    private val zosia = Child(id = 1, name = "Zosia", colorArgb = 0)
    private val kuba = Child(id = 2, name = "Kuba", colorArgb = 0)

    private fun ev(id: Long, title: String, cat: Category, day: LocalDate, kind: SchoolKind? = null, repeat: Int = 0, place: String = "") =
        EventEntity(id = id, title = title, category = cat, schoolKind = kind, startDay = day.toEpochDay(), startMinute = 600, endMinute = 660,
            repeatDays = repeat, placeName = place)

    private val data = PlannerData(
        children = listOf(zosia, kuba),
        events = listOf(
            ev(1, "Matematyka", Category.SCHOOL, today.plusDays(5), SchoolKind.QUIZ),
            ev(2, "Fizyka", Category.SCHOOL, today.plusDays(9), SchoolKind.TEST),
            ev(3, "Tenis", Category.SPORT, today.minusDays(60), repeat = 1 shl 2, place = "Korty Orlik"), // środy
            ev(4, "Szachy", Category.EXTRA, today.plusDays(3)),
            ev(5, "Matematyka", Category.SCHOOL, today.minusDays(20), SchoolKind.TEST),
            ev(6, "Projekt z biologii", Category.SCHOOL, today.plusDays(14), SchoolKind.PROJECT),
        ),
        eventChildren = listOf(EventChild(1, 1), EventChild(2, 1), EventChild(3, 2), EventChild(4, 2), EventChild(5, 1), EventChild(6, 2)),
    )

    private fun extra(e: EventEntity) = (e.schoolKind?.let { listOf(SchoolKind.QUIZ to "Kartkówka", SchoolKind.TEST to "Sprawdzian", SchoolKind.PROJECT to "Projekt").toMap()[it] } ?: "")

    private fun titles(f: SearchFilter, w: SearchWhen = SearchWhen.UPCOMING, q: String = "", kids: Set<Long> = emptySet()) =
        EventSearch.search(data, today, q, f, w, ::extra, kids).map { it.occurrence.event.title }

    @Test fun quizFilterFindsOnlyTestsAndQuizzesInTheFuture() {
        assertEquals(listOf("Matematyka", "Fizyka"), titles(SearchFilter.TESTS))
    }

    @Test fun pastModeFindsOldTest() {
        assertEquals(listOf("Matematyka"), titles(SearchFilter.TESTS, SearchWhen.PAST))
    }

    @Test fun kindWordFindsSubjectWithoutItInTitle() {
        // "kartkowka" bez polskich znaków znajduje wpis o nazwie samego przedmiotu
        assertEquals(listOf("Matematyka"), titles(SearchFilter.ALL, q = "kartkowka"))
        assertEquals(listOf("Matematyka"), titles(SearchFilter.ALL, q = "Kartkówka"))
    }

    @Test fun allWordsMustMatchIncludingChildAndPlace() {
        assertEquals(listOf("Fizyka"), titles(SearchFilter.ALL, q = "sprawdzian zosia"))
        assertTrue(titles(SearchFilter.ALL, q = "tenis zosia").isEmpty())
        assertEquals(listOf("Tenis"), titles(SearchFilter.ALL, q = "orlik"))
    }

    @Test fun repeatingSeriesShownOnce() {
        val hits = EventSearch.search(data, today, "tenis", SearchFilter.SPORT, SearchWhen.UPCOMING)
        assertEquals(1, hits.size)
        assertTrue(hits.single().repeating)
        // najbliższa środa po dzisiejszym czwartku
        assertEquals(LocalDate.of(2026, 11, 18), hits.single().occurrence.date)
    }

    @Test fun childFilterAndExtraCategory() {
        assertEquals(listOf("Szachy"), titles(SearchFilter.EXTRA))
        assertEquals(listOf("Projekt z biologii"), titles(SearchFilter.HOMEWORK))
        assertEquals(listOf("Matematyka", "Fizyka"), titles(SearchFilter.TESTS, kids = setOf(1L)))
        assertTrue(titles(SearchFilter.TESTS, kids = setOf(2L)).isEmpty())
    }

    @Test fun upcomingAreSortedByDate() {
        val all = EventSearch.search(data, today, "", SearchFilter.ALL, SearchWhen.UPCOMING).map { it.occurrence.start }
        assertEquals(all.sorted(), all)
    }

    @Test fun allModeShowsNearestUpcomingTermOfSeries() {
        val hit = EventSearch.search(data, today, "tenis", SearchFilter.SPORT, SearchWhen.ALL).single()
        assertEquals(LocalDate.of(2026, 11, 18), hit.occurrence.date)
    }

    @Test fun familyFilterIncludesTrips() {
        assertTrue(EventSearch.matchesFilter(ev(7, "Góry", Category.TRIP, today), SearchFilter.FAMILY))
    }
}
