package pl.sportfamily.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.Child
import pl.sportfamily.app.data.EventChild
import pl.sportfamily.app.data.EventEntity
import pl.sportfamily.app.data.EventPerson
import pl.sportfamily.app.data.OccurrenceOverride
import pl.sportfamily.app.data.Person
import java.time.LocalDate

class PeopleConflictTest {
    private val day = LocalDate.of(2026, 11, 24)
    private val mama = Person(1, "Mama")
    private val tata = Person(2, "Tata")
    private val kid = Child(1, "Staś", 0)
    private fun m(h: Int, min: Int = 0) = h * 60 + min

    private fun ev(id: Long, title: String, cat: Category, s: Int, e: Int, place: String = "", travel: Int = 0, drop: Long? = null, pick: Long? = null) =
        EventEntity(id = id, title = title, category = cat, startDay = day.toEpochDay(), startMinute = s, endMinute = e,
            placeName = place, travelMinutes = travel, bufferMinutes = 0, dropOffPersonId = drop, pickUpPersonId = pick)

    private fun conflicts(events: List<EventEntity>, people: List<EventPerson>, kids: List<EventChild> = emptyList(), ov: List<OccurrenceOverride> = emptyList()) =
        Planner.conflicts(Planner.occurrences(
            PlannerData(children = listOf(kid), persons = listOf(mama, tata), events = events, eventChildren = kids, eventPersons = people, overrides = ov), day, day,
        ))

    @Test fun samePersonInTwoEventsAtOnceConflicts() {
        val c = conflicts(
            listOf(ev(1, "Lekarz", Category.DOCTOR, m(10), m(11)), ev(2, "Zebranie", Category.IMPORTANT, m(10, 30), m(11, 30))),
            listOf(EventPerson(1, 1), EventPerson(2, 1)),
        )
        assertTrue(c.any { it.kind == ConflictKind.PERSON_OVERLAP })
    }

    @Test fun differentPeopleDoNotConflict() {
        val c = conflicts(
            listOf(ev(1, "Lekarz", Category.DOCTOR, m(10), m(11)), ev(2, "Fryzjer", Category.FAMILY, m(10), m(11))),
            listOf(EventPerson(1, 1), EventPerson(2, 2)),
        )
        assertTrue(c.none { it.kind == ConflictKind.PERSON_OVERLAP })
    }

    @Test fun adultAtEventClashesWithDrivingChild() {
        // Mama ma lekarza 15:00-16:00, a o 15:30 ma zawieźć Stasia (wyjazd 15:10).
        val tennis = ev(2, "Tenis", Category.SPORT, m(15, 30), m(17), place = "Korty", travel = 20, drop = 1, pick = 2)
        val c = conflicts(listOf(ev(1, "Lekarz", Category.DOCTOR, m(15), m(16)), tennis), listOf(EventPerson(1, 1)), listOf(EventChild(2, 1)))
        assertTrue(c.any { it.kind == ConflictKind.PERSON_OVERLAP })
    }

    @Test fun skipFlagSilencesThatOccurrence() {
        val events = listOf(ev(1, "Lekarz", Category.DOCTOR, m(10), m(11)), ev(2, "Zebranie", Category.IMPORTANT, m(10, 30), m(11, 30)))
        val people = listOf(EventPerson(1, 1), EventPerson(2, 1))
        val skip = listOf(OccurrenceOverride(1, day.toEpochDay(), skipPeopleConflicts = true), OccurrenceOverride(2, day.toEpochDay(), skipPeopleConflicts = true))
        assertTrue(conflicts(events, people, ov = skip).none { it.kind == ConflictKind.PERSON_OVERLAP })
        // Wystarczy wyłączyć jeden z dwóch terminów, żeby kolizja zniknęła.
        assertEquals(0, conflicts(events, people, ov = skip.take(1)).count { it.kind == ConflictKind.PERSON_OVERLAP })
    }

    @Test fun newCategoriesHaveLabelsAndTones() {
        assertEquals(listOf("Lekarz", "Urodziny", "Goście", "Wyjście"),
            listOf(Category.DOCTOR, Category.BIRTHDAY, Category.GUESTS, Category.OUTING).map { pl.sportfamily.app.ui.components.categoryLabel(it) })
    }

    @Test fun adultsOnlyEventNeedsNoDriverAndShowsAsMember() {
        val gym = ev(1, "Siłownia", Category.SPORT, m(18), m(19), place = "Klub", travel = 15)
        val occ = Planner.occurrences(PlannerData(persons = listOf(mama, tata), events = listOf(gym), eventPersons = listOf(EventPerson(1, 2))), day, day)
        assertTrue(Planner.conflicts(occ).isEmpty())
        assertTrue(occ.single().departure == null)
        assertEquals(listOf(-2L), occ.single().attendees.map { it.id })
        assertEquals("Tata", occ.single().attendees.single().name)
    }
}
