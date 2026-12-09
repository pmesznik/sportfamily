package pl.sportfamily.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.Child
import pl.sportfamily.app.data.EventChild
import pl.sportfamily.app.data.EventEntity
import pl.sportfamily.app.data.HiddenKind
import pl.sportfamily.app.data.HiddenLesson
import pl.sportfamily.app.data.SchoolKind
import java.time.DayOfWeek
import java.time.LocalDate

class HiddenLessonsTest {
    private val tue = LocalDate.of(2026, 11, 17)
    private val wed = tue.plusDays(1)
    private val kuba = Child(1, "Kuba", 0)
    private val zosia = Child(2, "Zosia", 0)

    private fun block(id: Long, bit: Int, notes: String) = EventEntity(
        id = id, title = "Szkoła", category = Category.SCHOOL, schoolKind = SchoolKind.LESSONS,
        startDay = tue.minusDays(7).toEpochDay(), startMinute = 8 * 60, endMinute = 14 * 60, repeatDays = bit, notes = notes,
    )

    private val notesTue = "1. 8:00-8:45 Matematyka\n2. 8:55-9:40 Religia\n3. 9:50-10:35 Plastyka\n4. 11:00-11:45 Religia"
    private val notesWed = "1. 8:00-8:45 Plastyka\n2. 8:55-9:40 Matematyka"

    private fun data(rules: List<HiddenLesson>, kids: List<Child> = listOf(kuba)) = PlannerData(
        children = kids,
        events = listOf(block(1, Planner.dayBit(DayOfWeek.TUESDAY), notesTue), block(2, Planner.dayBit(DayOfWeek.WEDNESDAY), notesWed)),
        eventChildren = kids.flatMap { listOf(EventChild(1, it.id), EventChild(2, it.id)) },
        hiddenLessons = rules,
    )

    private fun lessons(d: PlannerData, day: LocalDate) =
        Planner.occurrences(d, day, day).firstOrNull()?.lessonList?.map { it.number }

    @Test fun oneDayOnlyHidesThatDay() {
        val r = HiddenLesson(childId = 1, kind = HiddenKind.DAY, subject = "Plastyka", number = 3, day = tue.toEpochDay())
        assertEquals(listOf(1, 2, 4), lessons(data(listOf(r)), tue))
        assertEquals(listOf(1, 2, 3, 4), lessons(data(listOf(r)), tue.plusDays(7)))
    }

    @Test fun slotHidesOnlyThatWeekdayAndNumber() {
        val r = HiddenLesson(childId = 1, kind = HiddenKind.SLOT, subject = "Religia", weekday = 2, number = 4)
        assertEquals(listOf(1, 2, 3), lessons(data(listOf(r)), tue))
        assertEquals(listOf(1, 2, 3), lessons(data(listOf(r)), tue.plusDays(7)))
        assertEquals(listOf(1, 2), lessons(data(listOf(r)), wed))
    }

    @Test fun subjectHidesEverywhere() {
        val r = HiddenLesson(childId = 1, kind = HiddenKind.SUBJECT, subject = "plastyka")
        assertEquals(listOf(1, 2, 4), lessons(data(listOf(r)), tue))
        assertEquals(listOf(2), lessons(data(listOf(r)), wed))
    }

    @Test fun lastLessonRuleFollowsTheDay() {
        val r = HiddenLesson(childId = 1, kind = HiddenKind.LAST, subject = "Religia")
        // We wtorek Religia jest 2. i 4. (ostatnia): znika tylko 4.
        assertEquals(listOf(1, 2, 3), lessons(data(listOf(r)), tue))
        // Gdy plan się zmieni i ostatnia jest Plastyka, Religia zostaje.
        val changed = data(listOf(r)).copy(events = listOf(block(1, Planner.dayBit(DayOfWeek.TUESDAY), "1. 8:00-8:45 Religia\n2. 8:55-9:40 Plastyka")))
        assertEquals(listOf(1, 2), lessons(changed, tue))
    }

    @Test fun hiddenLastLessonShrinksBlockAndFreesTime() {
        val r = HiddenLesson(childId = 1, kind = HiddenKind.LAST, subject = "Religia")
        val o = Planner.occurrences(data(listOf(r)), tue, tue).single()
        assertEquals(10 * 60 + 35, o.end.hour * 60 + o.end.minute)
    }

    @Test fun allLessonsHiddenRemovesBlock() {
        val r = HiddenLesson(childId = 1, kind = HiddenKind.SUBJECT, subject = "Plastyka")
        val d = data(listOf(r)).copy(events = listOf(block(2, Planner.dayBit(DayOfWeek.WEDNESDAY), "1. 8:00-8:45 Plastyka")), eventChildren = listOf(EventChild(2, 1)))
        assertTrue(Planner.occurrences(d, wed, wed).isEmpty())
    }

    @Test fun ruleIsPerChild() {
        val r = HiddenLesson(childId = 1, kind = HiddenKind.SUBJECT, subject = "Religia")
        val d = data(listOf(r), listOf(kuba, zosia))
        val o = Planner.occurrences(d, tue, tue).single()
        // Zosia chodzi na religię, więc lekcja zostaje, z oznaczeniem, kto nie chodzi.
        assertEquals(listOf(1, 2, 3, 4), o.lessonList.map { it.number })
        assertEquals(listOf("Kuba"), o.awayByLesson[2])
    }

    @Test fun cancellationOfHiddenLessonIsRecognised() {
        val r = HiddenLesson(childId = 1, kind = HiddenKind.SLOT, subject = "Religia", weekday = 2, number = 4)
        assertTrue(HiddenLessons.isHiddenByNumber(data(listOf(r)), 1, tue, 4, "Religia"))
        assertEquals(false, HiddenLessons.isHiddenByNumber(data(listOf(r)), 1, tue, 2, "Religia"))
    }
}
