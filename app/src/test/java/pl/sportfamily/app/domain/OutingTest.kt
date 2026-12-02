package pl.sportfamily.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.Child
import pl.sportfamily.app.data.EventChild
import pl.sportfamily.app.data.EventEntity
import pl.sportfamily.app.data.SchoolKind
import java.time.LocalDate

class OutingTest {
    private val mon = LocalDate.of(2026, 11, 23) // poniedziałek
    private val kid = Child(1L, "Staś", 0)
    private val other = Child(2L, "Ala", 0)
    private val lessonsNotes = "1. 8:00-8:45 Polski\n2. 9:00-9:45 Mat\n3. 10:00-10:45 Plastyka\n4. 11:00-11:45 Muzyka\n5. 12:00-12:45 Wf"

    private val school = EventEntity(id = 1L, title = "Szkoła", category = Category.SCHOOL, schoolKind = SchoolKind.LESSONS,
        startDay = mon.toEpochDay(), startMinute = 8 * 60, endMinute = 13 * 60, repeatDays = 7, notes = lessonsNotes)

    private fun occ(vararg extra: EventEntity, kids: List<EventChild> = emptyList()) = Planner.occurrences(
        PlannerData(children = listOf(kid, other), events = listOf(school) + extra,
            eventChildren = listOf(EventChild(1L, 1), EventChild(1L, 2)) + kids), mon, mon.plusDays(3))

    @Test fun cinemaHidesOnlyCoveredLessons() {
        val cinema = EventEntity(id = 2L, title = "Kino", category = Category.SCHOOL, schoolKind = SchoolKind.OUTING,
            startDay = mon.toEpochDay(), startMinute = 10 * 60, endMinute = 11 * 60 + 45)
        val o = occ(cinema, kids = listOf(EventChild(2L, 1L), EventChild(2L, 2L)))
        val lessons = o.first { it.event.id == 1L && it.date == mon }
        assertEquals(setOf(3, 4), lessons.skippedLessons)
        assertEquals(listOf(1, 2, 5), lessons.lessonList.map { it.number })
    }

    @Test fun outingOfOneChildOnlyMarksSharedLessons() {
        val cinema = EventEntity(id = 2L, title = "Kino", category = Category.SCHOOL, schoolKind = SchoolKind.OUTING,
            startDay = mon.toEpochDay(), startMinute = 10 * 60, endMinute = 11 * 60 + 45)
        val o = occ(cinema, kids = listOf(EventChild(2L, 1L))).first { it.event.id == 1L && it.date == mon }
        assertTrue(o.skippedLessons.isEmpty()) // Ala ma wszystkie lekcje, więc blok zostaje
        assertEquals(listOf("Staś"), o.awayByLesson[3])
        assertEquals(listOf("Staś"), o.awayByLesson[4])
        assertNull(o.awayByLesson[1])
    }

    @Test fun wholeDayTripRemovesSchoolOnTripDaysOnly() {
        val trip = EventEntity(id = 3L, title = "Wycieczka", category = Category.SCHOOL, schoolKind = SchoolKind.OUTING,
            startDay = mon.toEpochDay(), endDay = mon.plusDays(1).toEpochDay(), allDay = true)
        val o = occ(trip, kids = listOf(EventChild(3L, 1L), EventChild(3L, 2L)))
        val schoolDays = o.filter { it.event.id == 1L }.map { it.date }
        assertTrue(mon !in schoolDays && mon.plusDays(1) !in schoolDays)
        assertEquals(setOf(mon.plusDays(2)), schoolDays.toSet()) // środa
    }

    @Test fun lessonsLostNamesOnlyTheChildWhoLeaves() {
        val cinema = EventEntity(id = 2L, title = "Kino", category = Category.SCHOOL, schoolKind = SchoolKind.OUTING,
            startDay = mon.toEpochDay(), startMinute = 10 * 60, endMinute = 11 * 60 + 45)
        val data = PlannerData(children = listOf(kid, other), events = listOf(school, cinema),
            eventChildren = listOf(EventChild(1L, 1), EventChild(1L, 2), EventChild(2L, 1)))
        assertEquals(mapOf(kid to setOf(3, 4)), Planner.lessonsLost(data, mon))
        assertTrue(Planner.lessonsLost(data, mon.plusDays(1)).isEmpty())
    }

    @Test fun lessonsLostWorksWhenTheWholeSchoolBlockDisappears() {
        val trip = EventEntity(id = 3L, title = "Wycieczka", category = Category.SCHOOL, schoolKind = SchoolKind.OUTING,
            startDay = mon.toEpochDay(), endDay = mon.plusDays(1).toEpochDay(), allDay = true)
        val data = PlannerData(children = listOf(kid, other), events = listOf(school, trip),
            eventChildren = listOf(EventChild(1L, 1), EventChild(1L, 2), EventChild(3L, 1), EventChild(3L, 2)))
        val lost = Planner.lessonsLost(data, mon.plusDays(1))
        assertEquals(setOf(kid, other), lost.keys)
        assertEquals("1-5", Planner.numbersLabel(lost.getValue(kid)))
    }

    @Test fun familyTripLastsDaysAndNeedsNoSchool() {
        val trip = EventEntity(id = 4L, title = "Zakopane", category = Category.TRIP, startDay = mon.toEpochDay(),
            endDay = mon.plusDays(3).toEpochDay(), allDay = true)
        val o = occ(trip, kids = listOf(EventChild(4L, 1L), EventChild(4L, 2L)))
        assertNull(o.firstOrNull { it.event.id == 1L && it.date == mon })
        assertEquals(4, (o.first { it.event.id == 4L }.end.toLocalDate().toEpochDay() - mon.toEpochDay() + 1).toInt())
        assertEquals(ActivityKind.TRIP, FamilyStats.classify(o.first { it.event.id == 4L }))
    }
}
