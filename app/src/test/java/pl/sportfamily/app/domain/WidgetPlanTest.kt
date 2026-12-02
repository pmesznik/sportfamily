package pl.sportfamily.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.EventChild
import pl.sportfamily.app.data.EventEntity
import pl.sportfamily.app.data.SchoolKind
import pl.sportfamily.app.data.Child
import java.time.LocalDate
import java.time.LocalDateTime

class WidgetPlanTest {
    private val day = LocalDate.of(2026, 11, 17)
    private fun m(h: Int, min: Int = 0) = h * 60 + min
    private fun at(h: Int, min: Int = 0, sec: Int = 0): LocalDateTime = day.atTime(h, min, sec)

    private val lessonsNotes = "1. 8:15-9:00 Matematyka\n2. 9:10-9:55 Plastyka\n3. 10:05-10:50 Polski"
    private val school = EventEntity(
        id = 1, title = "Szkoła", category = Category.SCHOOL, schoolKind = SchoolKind.LESSONS, startDay = day.toEpochDay(),
        startMinute = m(8, 15), endMinute = m(10, 50), notes = lessonsNotes,
    )
    private val tennis = EventEntity(id = 2, title = "Tenis", category = Category.SPORT, startDay = day.toEpochDay(), startMinute = m(16), endMinute = m(17, 30))
    private val english = EventEntity(id = 3, title = "Angielski", category = Category.EXTRA, startDay = day.toEpochDay(), startMinute = m(18), endMinute = m(19))

    private fun plan(now: LocalDateTime, vararg e: EventEntity): WidgetPlanResult {
        val data = PlannerData(children = listOf(Child(1, "Staś", 0)), events = e.toList(), eventChildren = e.map { EventChild(it.id, 1) })
        val items = ReminderPlanner.widgetItems(data, now).second
        return WidgetPlan.plan(items, now)
    }

    @Test fun spanFormatting() {
        assertEquals("5 min", WidgetPlan.span(at(8), at(8, 5)))
        assertEquals("1 min", WidgetPlan.span(at(8), at(8, 0, 20)))
        assertEquals("1 h", WidgetPlan.span(at(8), at(9)))
        assertEquals("2 h 14 min", WidgetPlan.span(at(8), at(10, 14)))
        assertEquals("1 min", WidgetPlan.span(at(8), at(7)))
    }

    @Test fun upcomingEventsCountDownToStart() {
        val r = plan(at(13, 46), tennis, english).lines
        assertEquals(2, r.size)
        assertEquals("Tenis", r[0].title); assertEquals("za 2 h 14 min", r[0].countdown)
        assertEquals("Angielski", r[1].title); assertEquals("za 4 h 14 min", r[1].countdown)
    }

    @Test fun runningEventShowsTimeToEndAndNext() {
        val r = plan(at(16, 30), tennis, english).lines
        assertEquals(LineKind.RUNNING, r[0].kind); assertEquals("jeszcze 1 h", r[0].countdown)
        assertEquals(LineKind.UPCOMING, r[1].kind); assertEquals("za 1 h 30 min", r[1].countdown)
    }

    @Test fun duringLessonShowsCurrentAndNextLesson() {
        val r = plan(at(8, 35), school, tennis).lines
        assertEquals(LineKind.LESSON, r[0].kind)
        assertEquals("Lekcja 1", r[0].label); assertEquals("Matematyka", r[0].title); assertEquals("jeszcze 25 min", r[0].countdown)
        assertEquals(LineKind.NEXT_LESSON, r[1].kind)
        assertEquals("2. Plastyka", r[1].title); assertEquals("9:10 · za 35 min", r[1].countdown)
    }

    @Test fun breakShowsCountdownToNextLesson() {
        val r = plan(at(9, 0, 30), school).lines
        assertEquals(LineKind.BREAK, r[0].kind); assertEquals("jeszcze 10 min", r[0].countdown)
        assertEquals("2. Plastyka", r[1].title)
    }

    @Test fun lastLessonThenNextEventFollows() {
        val r = plan(at(10, 20), school, tennis).lines
        assertEquals("Polski", r[0].title); assertEquals("jeszcze 30 min", r[0].countdown)
        assertEquals("Tenis", r[1].title); assertEquals("za 5 h 40 min", r[1].countdown)
    }

    @Test fun afterSchoolActivitiesComeBack() {
        val res = plan(at(11), school, tennis)
        assertEquals(listOf("Tenis"), res.lines.map { it.title }.take(1))
        assertTrue(res.lines.none { it.isLesson })
    }

    @Test fun beforeSchoolCountsDownToSchoolStart() {
        val r = plan(at(7, 45), school).lines
        assertEquals("Szkoła", r[0].title); assertEquals("za 30 min", r[0].countdown)
    }
}
