package pl.sportfamily.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.Child
import pl.sportfamily.app.data.EventChild
import pl.sportfamily.app.data.EventEntity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Odwzorowanie planu Aluni z kopii zapasowej: serie startują 11.11, w czwartek 12.11 jest trening o 15:30. */
class ChildStatsTest {
    private val alunia = Child(id = 2, name = "Alunia", colorArgb = 0)
    private val start = LocalDate.of(2026, 11, 11)

    private fun ev(id: Long, title: String, cat: Category, repeat: Int, s: Int, e: Int, from: LocalDate = start) =
        EventEntity(id = id, title = title, category = cat, startDay = from.toEpochDay(), startMinute = s, endMinute = e,
            repeatDays = repeat, repeatUntilDay = LocalDate.of(2027, 6, 25).toEpochDay())

    private val data = PlannerData(
        children = listOf(alunia),
        events = listOf(
            ev(31, "Tenis", Category.SPORT, 1, 870, 960),            // pn
            ev(32, "Ogólnorozwojówka", Category.SPORT, 2, 960, 1020), // wt
            ev(33, "Ogólnorozwojówka", Category.SPORT, 4, 930, 990),  // śr
            ev(35, "Tenis", Category.SPORT, 24, 930, 1020),            // czw i pt
            ev(51, "Tenis", Category.EXTRA, 2, 870, 960, LocalDate.of(2026, 11, 17)), // wt
            ev(26, "Szkoła", Category.SCHOOL, 1, 495, 830),
        ),
        eventChildren = listOf(31L, 32L, 33L, 35L, 51L, 26L).map { EventChild(it, 2) },
    )
    private val occ = Planner.occurrences(data, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30))

    @Test fun morningBeforeThursdayTrainingOnlyWednesdayIsDone() {
        val s = ChildStats.month(occ, 2, LocalDateTime.of(2026, 11, 12, 7, 30))
        assertEquals(1, s.done)               // środa 11.11 Ogólnorozwojówka
        assertEquals(60L, s.doneMinutes)
        // do 30.11 jeszcze: czw 12/19/26 i pt 13/20/27 (6), pn 16/23/30 (3), wt 17/24 dwa razy (4), śr 18/25 (2)
        assertEquals(15, s.left)
    }

    @Test fun afternoonThursdayTrainingCounted() {
        val s = ChildStats.month(occ, 2, LocalDateTime.of(2026, 11, 12, 17, 30))
        assertEquals(2, s.done)
        assertEquals(150L, s.doneMinutes)
        assertEquals("2,5 h", ChildStats.hoursLabel(s.doneMinutes))
    }

    @Test fun extraActivitiesCountAsTrainingsButSchoolDoesNot() {
        val s = ChildStats.month(occ, 2, LocalDateTime.of(2026, 11, 30, 23, 0))
        val extraTuesdays = occ.count { it.event.id == 51L }
        assertEquals(occ.count { ChildStats.isActivity(it) }, s.done)
        assertEquals(2, extraTuesdays)
    }

    @Test fun hoursLabelWholeAndHalf() {
        assertEquals("3 h", ChildStats.hoursLabel(180))
        assertEquals("1,5 h", ChildStats.hoursLabel(90))
        assertEquals(LocalTime.of(15, 30), LocalTime.of(15, 30))
    }
}
