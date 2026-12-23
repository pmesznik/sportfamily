package pl.sportfamily.app.librus

import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.assertEquals
import pl.sportfamily.app.data.SchoolKind

class LibrusCalendarTest {
    private val today = LocalDate.of(2026, 12, 4)
    private val data = LibrusData(
        events = listOf(
            LibrusEvent("2026-12-08", "Kartkówka", "Matematyka", "ułamki", "9:00-9:45"),
            LibrusEvent("2026-12-09", "Zebranie", "", "z rodzicami"),
            LibrusEvent("2026-11-01", "Sprawdzian", "Fizyka", "stare"),
        ),
        homework = listOf(LibrusHomework("Wypracowanie", "2 strony", "2026-12-03", "2026-12-10")),
    )

    @Test fun addsEverythingFromToday() {
        val items = LibrusCalendar.items(data, today)
        assertEquals(3, items.size)
        assertEquals(SchoolKind.QUIZ, items[0].event.schoolKind)
        assertEquals(SchoolKind.SCHOOL_EVENT, items[1].event.schoolKind)
        assertEquals(SchoolKind.HOMEWORK, items[2].event.schoolKind)
    }

    @Test fun secondSyncDoesNotDuplicate() {
        val items = LibrusCalendar.items(data, today)
        val first = LibrusCalendar.plan(items, emptyList(), emptySet(), today)
        assertEquals(3, first.toAdd.size)
        val saved = first.toAdd.mapIndexed { i, it -> it.event.copy(id = i + 1L) }
        val second = LibrusCalendar.plan(items, saved, first.seen, today)
        assertEquals(0, second.toAdd.size)
        assertEquals(0, second.toRemove.size)
        // Usunięty ręcznie nie wraca, a zniknięty z Librusa znika z kalendarza.
        assertEquals(0, LibrusCalendar.plan(items, saved.drop(1), first.seen, today).toAdd.size)
        assertEquals(3, LibrusCalendar.plan(emptyList(), saved, first.seen, today).toRemove.size)
    }

    @Test fun newGrades() {
        val a = LibrusGrade("Mat", "5", "2026-12-01", 1, "Kartkówka")
        val b = LibrusGrade("Pol", "4", "2026-12-04", 1, "Praca")
        assertEquals(listOf(b), LibrusCalendar.newGrades(LibrusData(grades = listOf(a)), LibrusData(grades = listOf(a, b)), today))
        assertEquals(listOf(b), LibrusCalendar.newGrades(null, LibrusData(grades = listOf(a, b)), today))
    }

    @Test fun unavailableSectionKeepsItsEntries() {
        val items = LibrusCalendar.items(data, today)
        val first = LibrusCalendar.plan(items, emptyList(), emptySet(), today)
        val saved = first.toAdd.mapIndexed { i, it -> it.event.copy(id = i + 1L) }
        // Librus nie oddał zadań domowych: ich wpis zostaje i nie jest dodawany ponownie.
        val noHw = items.filter { it.event.schoolKind != SchoolKind.HOMEWORK }
        val p = LibrusCalendar.plan(noHw, saved, first.seen, today, homeworkAvailable = false)
        assertEquals(0, p.toRemove.size)
        assertEquals(0, LibrusCalendar.plan(items, saved, p.seen, today).toAdd.size)
    }

    @Test fun recognisesKindByWholeWords() {
        fun kind(category: String, content: String) =
            LibrusCalendar.items(LibrusData(events = listOf(LibrusEvent("2026-12-08", category, "Polski", content))), today).single().event.schoolKind
        assertEquals(SchoolKind.SCHOOL_EVENT, kind("Wycieczka", "odpowiedni strój, protest"))
        assertEquals(SchoolKind.QUIZ, kind("Odpowiedź ustna", ""))
        assertEquals(SchoolKind.TEST, kind("Praca klasowa", "lektura"))
        assertEquals(SchoolKind.TEST, kind("Inne", "Test z gramatyki"))
        assertEquals(SchoolKind.TEST, kind("Klasówka", ""))
    }
}
