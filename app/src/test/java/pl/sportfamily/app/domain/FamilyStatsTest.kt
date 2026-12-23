package pl.sportfamily.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.Child
import pl.sportfamily.app.data.EventChild
import pl.sportfamily.app.data.EventEntity
import pl.sportfamily.app.data.EventPerson
import pl.sportfamily.app.data.Person
import pl.sportfamily.app.data.SchoolKind
import java.time.LocalDate
import java.time.LocalDateTime

class FamilyStatsTest {
    private val d0 = LocalDate.of(2026, 11, 2) // poniedziałek
    private val now = LocalDateTime.of(2026, 11, 18, 12, 0)
    private val mama = Person(1, "Mama")
    private val tata = Person(2, "Tata")
    private val kid = Child(1, "Staś", 0)

    private fun ev(id: Long, title: String, cat: Category, kind: SchoolKind? = null, repeat: Int = 0, travel: Int = 0, drop: Long? = null, pick: Long? = null, place: String = "") =
        EventEntity(id = id, title = title, category = cat, schoolKind = kind, startDay = d0.toEpochDay(), startMinute = 16 * 60, endMinute = 17 * 60,
            repeatDays = repeat, repeatUntilDay = d0.plusDays(60).toEpochDay(), travelMinutes = travel, placeName = place, dropOffPersonId = drop, pickUpPersonId = pick)

    private fun occ(events: List<EventEntity>, kids: List<EventChild> = emptyList(), people: List<EventPerson> = emptyList()) =
        Planner.occurrences(PlannerData(children = listOf(kid), persons = listOf(mama, tata), events = events, eventChildren = kids, eventPersons = people), d0, d0.plusDays(40))

    private fun one(title: String, cat: Category, kind: SchoolKind? = null) =
        FamilyStats.classify(occ(listOf(ev(1, title, cat, kind))).first())

    @Test fun classifiesByKeywordThenCategory() {
        assertEquals(ActivityKind.DOCTOR, one("Wizyta u pediatry", Category.FAMILY))
        assertEquals(ActivityKind.DENTIST, one("Dentysta", Category.IMPORTANT))
        assertEquals(ActivityKind.TOURNAMENT, one("Turniej tenisa U12", Category.IMPORTANT))
        assertEquals(ActivityKind.TENNIS, one("Tenis", Category.SPORT))
        assertEquals(ActivityKind.SWIM, one("Basen", Category.EXTRA))
        assertEquals(ActivityKind.TRAINING, one("Ogólnorozwojówka", Category.SPORT))
        assertEquals(ActivityKind.EXTRA, one("Robotyka", Category.EXTRA))
        assertEquals(ActivityKind.BIRTHDAY, one("Urodziny Kuby", Category.FAMILY))
        assertEquals(ActivityKind.GUESTS, one("Babcia i dziadek", Category.GUESTS))
        assertEquals(ActivityKind.TEST, one("Sprawdzian z matematyki", Category.SCHOOL, SchoolKind.TEST))
        assertEquals(ActivityKind.MEETING, one("Zebranie z rodzicami", Category.SCHOOL, SchoolKind.SCHOOL_EVENT))
        assertNull(one("Szkoła", Category.SCHOOL, SchoolKind.LESSONS))
        assertNull(one("Coś rodzinnego", Category.FAMILY))
    }

    @Test fun parentDoesNotGetTrainingsHeDidNotAttend() {
        val o = occ(listOf(ev(1, "Tenis", Category.SPORT, repeat = 1)), kids = listOf(EventChild(1, 1)))
        val kidStats = FamilyStats.forMember(o, 1, d0, now.toLocalDate(), now)
        val dad = FamilyStats.forMember(o, -2, d0, now.toLocalDate(), now)
        assertEquals(3, kidStats.counts[ActivityKind.TENNIS]) // 2, 9, 16 listopada
        assertTrue(dad.isEmpty)
    }

    @Test fun drivingCountsAndOnlyWhatHappened() {
        val e = ev(1, "Tenis", Category.SPORT, repeat = 1, travel = 20, drop = 1, pick = 2, place = "Korty")
        val o = occ(listOf(e), kids = listOf(EventChild(1, 1)))
        val mum = FamilyStats.forMember(o, -1, d0, now.toLocalDate(), now)
        val dad = FamilyStats.forMember(o, -2, d0, now.toLocalDate(), now)
        assertEquals(3, mum.drops); assertEquals(0, mum.pickups)
        assertEquals(3, dad.pickups); assertEquals(0, dad.drops)
        assertTrue(mum.counts.isEmpty()) // jazda nie jest treningiem rodzica
    }

    @Test fun adultAttendingCountsHisOwnVisit() {
        val o = occ(listOf(ev(1, "Lekarz", Category.DOCTOR)), people = listOf(EventPerson(1, 2)))
        val dad = FamilyStats.forMember(o, -2, d0, now.toLocalDate(), now)
        assertEquals(1, dad.counts[ActivityKind.DOCTOR])
        assertEquals(setOf(ActivityKind.DOCTOR), dad.counts.keys) // brak zer dla niewykonanych czynności
    }

    @Test fun futureAndOutOfRangeNotCounted() {
        val o = occ(listOf(ev(1, "Tenis", Category.SPORT, repeat = 1)), kids = listOf(EventChild(1, 1)))
        val s = FamilyStats.forMember(o, 1, LocalDate.of(2026, 11, 10), now.toLocalDate(), now)
        assertEquals(1, s.counts[ActivityKind.TENNIS]) // tylko 16.11
    }

    @Test fun recognisesAtLeastTwentyFiveActivities() = assertEquals(26, ActivityKind.entries.size)

    @Test fun explicitCategoryWinsOverWordsInTitle() {
        assertEquals(ActivityKind.DOCTOR, one("Operacja kolana", Category.DOCTOR))
        assertEquals(ActivityKind.DOCTOR, one("Zabieg", Category.DOCTOR))
        assertEquals(ActivityKind.DENTIST, one("Ortodonta", Category.DOCTOR))
        assertEquals(ActivityKind.GUESTS, one("Wizyta babci", Category.GUESTS))
    }
}
