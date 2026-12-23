package pl.sportfamily.app.librus

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.EventChild
import pl.sportfamily.app.data.EventEntity
import pl.sportfamily.app.data.SchoolKind

/** Plan z Librusa jako jedyne źródło: bez duplikatów z Excela, zmiana roku szkolnego, ostrożne auto-wstawianie. */
class LibrusAutoPlanTest {
    private val plan = listOf(
        LibrusLesson(1, 1, "08:00", "08:45", "Polski"),
        LibrusLesson(1, 2, "08:55", "09:40", "Matematyka"),
    )

    private fun excelBlock(id: Long, days: Int, until: Long?) = EventEntity(
        id = id, title = "Szkoła", category = Category.SCHOOL, schoolKind = SchoolKind.LESSONS,
        startDay = LocalDate.of(2026, 9, 1).toEpochDay(), startMinute = 480, endMinute = 600, repeatDays = days,
        repeatUntilDay = until, placeName = "SP 1", dropOffPersonId = 3, importTag = "xlsx-plan", notes = "1. 8:00-8:45 Stary",
    )

    @Test
    fun periodAndWeekAcrossSchoolYear() {
        assertEquals(LocalDate.of(2026, 12, 2) to LocalDate.of(2027, 6, 25), LibrusTimetable.period(LocalDate.of(2026, 12, 2)))
        assertEquals(LocalDate.of(2027, 3, 1) to LocalDate.of(2027, 6, 25), LibrusTimetable.period(LocalDate.of(2027, 3, 1)))
        // Wakacje: nowy rok szkolny od 1 września.
        assertEquals(LocalDate.of(2027, 9, 1) to LocalDate.of(2028, 6, 30), LibrusTimetable.period(LocalDate.of(2027, 8, 20)))
        assertEquals(LocalDate.of(2027, 9, 1) to LocalDate.of(2028, 6, 30), LibrusTimetable.period(LocalDate.of(2027, 6, 28)))
        assertEquals(LocalDate.of(2026, 12, 7), LibrusTimetable.weekToFetch(LocalDate.of(2026, 12, 2)))
        assertEquals(LocalDate.of(2027, 9, 6), LibrusTimetable.weekToFetch(LocalDate.of(2027, 8, 20)))
    }

    @Test
    fun excelBlockIsTakenOverNotDuplicated() {
        val today = LocalDate.of(2026, 12, 2)
        val r = LibrusTimetable.merge(plan, listOf(excelBlock(5, 1, null)), listOf(EventChild(5, 1)), 1, today, LocalDate.of(2027, 6, 25))
        val e = r.save.single().event
        assertEquals(5L, e.id)
        assertEquals(LibrusTimetable.TAG, e.importTag)
        assertEquals("SP 1", e.placeName)
        assertTrue(e.notes.contains("Matematyka") && !e.notes.contains("Stary"))
    }

    @Test
    fun twoExcelBlocksOnSameDayLeaveOneBlock() {
        val today = LocalDate.of(2026, 12, 2)
        val events = listOf(excelBlock(5, 1, null), excelBlock(6, 1, null))
        val r = LibrusTimetable.merge(plan, events, listOf(EventChild(5, 1), EventChild(6, 1)), 1, today, LocalDate.of(2027, 6, 25))
        // Jeden blok zaktualizowany, drugi zakończony wczoraj.
        assertEquals(1, r.save.count { it.event.notes.contains("Matematyka") })
        assertEquals(today.toEpochDay() - 1, r.save.single { !it.event.notes.contains("Matematyka") }.event.repeatUntilDay)
    }

    @Test
    fun newSchoolYearStartsSeptemberAndInheritsPlaceFromLastYear() {
        val old = excelBlock(5, 1, LocalDate.of(2027, 6, 25).toEpochDay())
        val summer = LocalDate.of(2027, 8, 20)
        val (from, until) = LibrusTimetable.period(summer)
        val r = LibrusTimetable.merge(plan, listOf(old), listOf(EventChild(5, 1)), 1, from, until)
        val added = r.save.single().event
        assertEquals(0L, added.id) // zeszłoroczny blok zostaje w historii
        assertEquals(from.toEpochDay(), added.startDay)
        assertEquals(until.toEpochDay(), added.repeatUntilDay)
        assertEquals("SP 1", added.placeName)
        assertEquals(3L, added.dropOffPersonId)
    }

    @Test
    fun autoAppliesOnlyWhenSamePlanSeenTwiceTwelveHoursApart() {
        val r = LibrusTimetable.merge(plan, emptyList(), emptyList(), 1, LocalDate.of(2026, 12, 2), LocalDate.of(2027, 6, 25))
        val sig = LibrusTimetable.signature(plan)
        val h = 3600_000L
        assertTrue(LibrusTimetable.autoStep(r, sig, null, 0, immediate = true).apply)
        val first = LibrusTimetable.autoStep(r, sig, null, 0, "2026-12-07")
        assertFalse(first.apply)
        // Ten sam tydzień nawet po dobie nie wystarcza: jednorazowy tydzień nie może przepisać planu.
        assertFalse(LibrusTimetable.autoStep(r, sig, first.pending, 30 * h, "2026-12-07").apply)
        // Inny tydzień, ale za wcześnie.
        assertFalse(LibrusTimetable.autoStep(r, sig, first.pending, 6 * h, "2026-12-14").apply)
        val later = LibrusTimetable.autoStep(r, sig, first.pending, 13 * h, "2026-12-14")
        assertTrue(later.apply)
        assertNull(later.pending)
        // Inny podpis zaczyna odliczanie od nowa i nic nie wstawia.
        val other = LibrusTimetable.autoStep(r, LibrusTimetable.signature(plan.drop(1)), first.pending, 13 * h, "2026-12-14")
        assertFalse(other.apply)
        // Kalendarz już zgodny: nic nie czeka.
        val same = LibrusTimetable.merge(plan, listOf(r.save.single().event.copy(id = 9)), listOf(EventChild(9, 1)), 1, LocalDate.of(2026, 12, 2), LocalDate.of(2027, 6, 25))
        assertNull(LibrusTimetable.autoStep(same, sig, first.pending, 13 * h, "2026-12-14").pending)
    }

    @Test
    fun summerCorrectionCanBeConfirmedOnAnotherDay() {
        val d = LocalDate.of(2027, 8, 20)
        assertTrue(LibrusTimetable.stepKey(d) != LibrusTimetable.stepKey(d.plusDays(1)))
        assertEquals(LibrusTimetable.stepKey(LocalDate.of(2026, 12, 2)), LibrusTimetable.stepKey(LocalDate.of(2026, 12, 3)))
    }
}
