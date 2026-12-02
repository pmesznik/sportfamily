package pl.sportfamily.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.Child
import pl.sportfamily.app.data.EventChild
import pl.sportfamily.app.data.EventEntity
import pl.sportfamily.app.data.SchoolKind
import java.time.LocalDate

class OutingTest {
    private val day = LocalDate.of(2026, 11, 17)
    private val kid = Child(1, "Staś", 0)
    private val kid2 = Child(2, "Ola", 0)
    private val lessons = listOf(
        Lesson(1, 480, 525, "Matematyka"), Lesson(2, 535, 580, "Polski"), Lesson(3, 590, 635, "Angielski"),
        Lesson(4, 655, 700, "Biologia"), Lesson(5, 710, 755, "Historia"), Lesson(6, 765, 810, "WF"),
    )
    private val school = EventEntity(
        id = 1, title = "Szkoła", category = Category.SCHOOL, schoolKind = SchoolKind.LESSONS, startDay = day.toEpochDay(),
        startMinute = 480, endMinute = 810,
        notes = "1. 8:00-8:45 Matematyka\n2. 8:55-9:40 Polski\n3. 9:50-10:35 Angielski\n4. 10:55-11:40 Biologia\n5. 11:50-12:35 Historia\n6. 12:45-13:30 WF",
    )

    private fun occ(outing: EventEntity, kidId: Long) = Planner.occurrences(
        PlannerData(children = listOf(kid, kid2), events = listOf(school, outing),
            eventChildren = listOf(EventChild(1, 1), EventChild(1, 2), EventChild(outing.id, kidId))),
        day, day,
    )

    @Test fun outingCancelsOverlappingLessonsOnlyForItsChild() {
        val o = SchoolTasks.newOuting("Kino", day, 580, 765, "").copy(id = 5)
        val all = occ(o, 1L)
        assertEquals(setOf(3, 4, 5), SchoolTasks.cancelledLessons(lessons, day, setOf(1L), all))
        assertEquals(emptySet<Int>(), SchoolTasks.cancelledLessons(lessons, day, setOf(2L), all))
    }

    @Test fun summaryAndNoOuting() {
        val o = SchoolTasks.newOuting("Kino", day, 590, 755, "").copy(id = 5)
        assertEquals("3-5", SchoolTasks.cancelledSummary(day, occ(o, 1L)))
        val plain = Planner.occurrences(PlannerData(children = listOf(kid), events = listOf(school), eventChildren = listOf(EventChild(1, 1))), day, day)
        assertNull(SchoolTasks.cancelledSummary(day, plain))
    }

    @Test fun outingIsNeverTransportOrTask() {
        val e = SchoolTasks.newOuting("  Kino Helios ", day, 580, 765, "")
        assertEquals("Wyjście: Kino Helios", e.title)
        assertEquals(false, SchoolTasks.isTask(e))
        assertEquals(true, e.noTransport)
        assertEquals("3-5", SchoolTasks.numbersLabel(setOf(3, 4, 5)))
        assertEquals("3, 5", SchoolTasks.numbersLabel(setOf(3, 5)))
    }
}
