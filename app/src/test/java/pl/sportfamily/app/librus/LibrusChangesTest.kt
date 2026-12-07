package pl.sportfamily.app.librus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.sportfamily.app.domain.Lesson
import java.time.LocalDate

class LibrusChangesTest {
    private fun entry(no: Int, subject: String, canceled: Boolean = false, subst: Boolean = false, org: String? = null) =
        """{"LessonNo":"$no","HourFrom":"08:00","HourTo":"08:45","IsCanceled":$canceled,"IsSubstitutionClass":$subst,
        "Subject":{"Name":"$subject"}${org?.let { ""","OrgSubject":{"Name":"$it"}""" } ?: ""}}"""

    private val json = """{"Timetable":{
        "2026-12-10":[[],[${entry(1, "A", canceled = true)}],[${entry(2, "B", subst = true, org = "C")}],[${entry(3, "D")}]],
        "2026-12-11":[[${entry(0, "E", canceled = true)}]],
        "bad-date":[[${entry(1, "F", canceled = true)}]]}}"""

    @Test fun parserFindsCancelledAndSubstitutionOnly() {
        val c = LibrusParser.changes(json)
        assertEquals(
            listOf(
                LibrusLessonChange("2026-12-10", 1, LibrusLessonChange.CANCELLED, "A"),
                LibrusLessonChange("2026-12-10", 2, LibrusLessonChange.SUBSTITUTION, "C"),
                LibrusLessonChange("2026-12-11", 0, LibrusLessonChange.CANCELLED, "E"),
            ), c,
        )
    }

    @Test fun cancellationBeatsSubstitutionInSameSlot() {
        val j = """{"Timetable":{"2026-12-10":[[${entry(1, "A", canceled = true)},${entry(1, "A2", subst = true)}]]}}"""
        assertEquals(LibrusLessonChange.CANCELLED, LibrusParser.changes(j).single().kind)
    }

    @Test fun changesDoNotAffectPermanentPlanParsing() {
        // Odwołana lekcja nadal jest w planie stałym (flagi ignoruje parser planu, jak dotąd).
        assertTrue(LibrusParser.timetable(json).isNotEmpty())
    }

    @Test fun jsonRoundTrip() {
        val d = LibrusData(changes = LibrusParser.changes(json))
        assertEquals(d.changes, LibrusData.fromJson(d.toJson()).changes)
    }

    private val lessons = listOf(Lesson(1, 480, 525, "A"), Lesson(2, 535, 580, "B"), Lesson(3, 590, 635, "D"))
    private val day = LocalDate.of(2026, 12, 10)
    private fun ch(n: Int, k: String, date: String = "2026-12-10") = LibrusLessonChange(date, n, k, "")

    @Test fun bindsByDayAndLessonNumber() {
        val all = mapOf(1L to listOf(ch(1, "cancelled"), ch(2, "substitution"), ch(3, "cancelled", "2026-12-17")))
        assertEquals(mapOf(1 to "cancelled", 2 to "substitution"), LibrusChanges.forDay(all, listOf(1L), day, lessons))
        assertEquals(emptyMap<Int, String>(), LibrusChanges.forDay(all, listOf(1L), day.plusDays(1), lessons))
    }

    @Test fun ignoresChangesOfOtherChildren() {
        val all = mapOf(1L to listOf(ch(1, "cancelled")), 2L to emptyList())
        assertEquals(emptyMap<Int, String>(), LibrusChanges.forDay(all, listOf(3L), day, lessons))
    }

    @Test fun cancellationShownOnlyWhenAllChildrenWithPlanHaveIt() {
        val all = mapOf(1L to listOf(ch(1, "cancelled"), ch(2, "cancelled")), 2L to listOf(ch(1, "cancelled"), ch(2, "substitution")))
        val r = LibrusChanges.forDay(all, listOf(1L, 2L), day, lessons)
        assertEquals("cancelled", r[1])
        assertEquals("substitution", r[2])
        val onlyOne = mapOf(1L to listOf(ch(1, "cancelled")), 2L to emptyList())
        assertEquals(emptyMap<Int, String>(), LibrusChanges.forDay(onlyOne, listOf(1L, 2L), day, lessons))
    }
}
