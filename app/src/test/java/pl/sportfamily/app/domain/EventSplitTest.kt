package pl.sportfamily.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.EventEntity
import java.time.LocalDate

class EventSplitTest {
    private val d1 = LocalDate.of(2026, 11, 20)
    private fun ev(days: Long, allDay: Boolean = false, repeat: Int = 0) = EventEntity(
        id = 7, title = "Turniej", category = Category.SPORT, startDay = d1.toEpochDay(), endDay = d1.toEpochDay() + days,
        allDay = allDay, startMinute = 9 * 60, endMinute = 14 * 60, repeatDays = repeat, placeName = "Hala", importTag = "x",
    )

    @Test fun twoDayEventSplitsIntoTwo() {
        val p = EventSplit.split(ev(1))
        assertEquals(2, p.size)
        assertEquals(9 * 60, p[0].startMinute); assertEquals(EventSplit.END_OF_DAY, p[0].endMinute)
        assertEquals(0, p[1].startMinute); assertEquals(14 * 60, p[1].endMinute)
        assertTrue(p.all { it.startDay == it.endDay && it.id == 0L && it.title == "Turniej" && it.placeName == "Hala" && it.importTag == null })
        assertEquals(d1.toEpochDay() + 1, p[1].startDay)
    }

    @Test fun middleDaysAreAllDay() {
        val p = EventSplit.split(ev(3))
        assertEquals(4, p.size)
        assertFalse(p[0].allDay); assertTrue(p[1].allDay); assertTrue(p[2].allDay); assertFalse(p[3].allDay)
    }

    @Test fun allDayStaysAllDay() {
        assertTrue(EventSplit.split(ev(2, allDay = true)).all { it.allDay })
    }

    @Test fun singleDayAndRepeatingCannotSplit() {
        assertFalse(EventSplit.canSplit(ev(0)))
        assertFalse(EventSplit.canSplit(ev(1, repeat = 1)))
    }
}
