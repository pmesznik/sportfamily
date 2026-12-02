package pl.sportfamily.app.librus

import java.time.LocalDate
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.EventChild
import pl.sportfamily.app.data.EventEntity
import pl.sportfamily.app.data.SchoolKind

class LibrusPanelTest {
    private val subjects = """{"Subjects":[{"Id":1,"Name":"Matematyka"}]}"""

    @Test
    fun gradeDetailsAndWeightedAverage() {
        val grades = LibrusParser.grades(
            """{"Grades":[
                {"Subject":{"Id":1},"Category":{"Id":7},"AddedBy":{"Id":3},"Comments":[{"Id":9}],"Grade":"5","Date":"2026-10-01","Semester":1},
                {"Subject":{"Id":1},"Category":{"Id":8},"Grade":"2+","Date":"2026-11-01","Semester":1},
                {"Subject":{"Id":1},"Grade":"4","Date":"2026-11-02","Semester":1,"IsSemesterProposition":true},
                {"Subject":{"Id":1},"Grade":"np","Date":"2026-11-03","Semester":1}
            ]}""",
            subjects,
            """{"Categories":[{"Id":7,"Name":"sprawdzian","Weight":3},{"Id":8,"Name":"kartkówka","Weight":1}]}""",
            """{"Users":[{"Id":3,"FirstName":"Anna","LastName":"Nowak"}]}""",
            """{"Comments":[{"Id":9,"Text":"ułamki"}]}""",
        )
        assertEquals("Anna Nowak", grades[0].teacher)
        assertEquals("ułamki", grades[0].comment)
        assertEquals(3, grades[0].weight)
        assertEquals((5.0 * 3 + 2.5) / 4, LibrusStats.average(grades)!!, 0.001)
        assertNull(LibrusStats.value("np"))
    }

    @Test
    fun attendanceEventsAndHomework() {
        val attendance = LibrusParser.attendance(
            """{"Attendances":[{"Date":"2026-11-02","LessonNo":1,"Type":{"Id":100},"Lesson":{"Id":5}},{"Date":"2026-11-02","LessonNo":2,"Type":{"Id":1},"Lesson":{"Id":5}}]}""",
            """{"Types":[{"Id":100,"Name":"Obecność","Short":"ob","IsPresenceKind":true},{"Id":1,"Name":"Nieobecność","Short":"nb","IsPresenceKind":false}]}""",
            """{"Lessons":[{"Id":5,"Subject":{"Id":1}}]}""",
            subjects,
        )
        assertEquals(50, LibrusStats.attendance(attendance).percent)
        assertEquals(1, LibrusStats.unexcused(attendance))
        assertEquals("Matematyka", attendance[1].subject)

        val events = LibrusParser.events(
            """{"HomeWorks":[{"Date":"2026-12-03","Content":"ułamki","Category":{"Id":2},"Subject":{"Id":1},"TimeFrom":"08:00:00","TimeTo":null}]}""",
            """{"Categories":[{"Id":2,"Name":"Kartkówka"}]}""",
            subjects,
        )
        assertEquals("08:00", events[0].time)
        assertTrue(LibrusStats.isTest(events[0]))
        val notes = LibrusStats.notes(LibrusData(events = events), 1, LocalDate.of(2026, 12, 2))
        assertEquals("Jutro", notes.single().label)

        val homework = LibrusParser.homework("""{"HomeWorkAssignments":[{"Topic":"Zad. 5","Text":"str. 10","Date":"2026-12-01","DueDate":"2026-12-04"}]}""")
        assertEquals("2026-12-04", homework[0].due)
    }

    @Test
    fun storedDataSurvivesRoundTripAndOldFormat() {
        val data = LibrusData(
            grades = listOf(LibrusGrade("Matematyka", "5", "2026-10-01", 1, "sprawdzian", weight = 3)),
            timetable = listOf(LibrusLesson(1, 1, "08:00", "08:45", "Matematyka")),
            unavailable = listOf("frekwencja"),
        )
        assertEquals(data, LibrusData.fromJson(JSONObject(data.toJson().toString())))
        val old = LibrusData.fromJson(JSONObject("""{"grades":[{"subject":"A","grade":"4","date":"","semester":1,"category":"","kind":""}]}"""))
        assertTrue(old.grades.single().counts)
    }

    @Test
    fun timetableParsingUsesPlannedSubject() {
        val lessons = LibrusParser.timetable(
            """{"Timetable":{"2026-12-07":[[],[{"LessonNo":"1","HourFrom":"08:00","HourTo":"08:45","Subject":{"Name":"Zastępstwo"},"OrgSubject":{"Name":"Polski"}}]],"2026-12-08":[]}}"""
        )
        assertEquals(listOf(LibrusLesson(1, 1, "08:00", "08:45", "Polski")), lessons)
    }

    private val today = LocalDate.of(2026, 12, 2)
    private val until = LocalDate.of(2027, 6, 25)
    private val plan = listOf(LibrusLesson(1, 1, "08:00", "08:45", "Polski"))

    private fun block(id: Long, days: Int) = EventEntity(
        id = id, title = "Szkoła", category = Category.SCHOOL, schoolKind = SchoolKind.LESSONS,
        startDay = today.minusDays(60).toEpochDay(), startMinute = 480, endMinute = 600, repeatDays = days, placeName = "SP 1",
    )

    @Test
    fun ownDayBlockKeepsIdAndPlace() {
        val r = LibrusTimetable.merge(plan, listOf(block(5, 1)), listOf(EventChild(5, 1)), 1, today, until)
        val saved = r.save.single()
        assertEquals(5L, saved.event.id)
        assertEquals("SP 1", saved.event.placeName)
        assertEquals("1. 8:00-8:45 Polski", saved.event.notes)
        // Drugi raz nic się nie zmienia.
        assertTrue(LibrusTimetable.merge(plan, listOf(saved.event), listOf(EventChild(5, 1)), 1, today, until).save.isEmpty())
    }

    @Test
    fun sharedBlockStaysForSiblingAndOutingsAreIgnored() {
        val outing = block(9, 0).copy(schoolKind = SchoolKind.OUTING)
        val links = listOf(EventChild(5, 1), EventChild(5, 2), EventChild(9, 1))
        val r = LibrusTimetable.merge(plan, listOf(block(5, 3), outing), links, 1, today, until)
        assertEquals(listOf(2L), r.save.first { it.event.id == 5L }.childIds)
        assertEquals(3, r.save.first { it.event.id == 5L }.event.repeatDays)
        val added = r.save.filter { it.event.id == 0L }
        assertEquals(listOf(2, 1), added.map { it.event.repeatDays }) // wtorek ze starego bloku, poniedziałek z Librusa
        assertTrue(added.all { it.childIds == listOf(1L) })
        assertTrue(r.save.none { it.event.id == 9L })
    }

    @Test
    fun manualWeekBlockKeepsTransportAndPreviewShowsIt() {
        val manual = block(5, 31).copy(notes = "1. 8:00-8:45 Chemia", travelMinutes = 20, dropOffPersonId = 3)
        val loose = block(7, 1).copy(title = "Lekcje")
        val events = listOf(manual, loose)
        val links = listOf(EventChild(5, 1))
        val added = LibrusTimetable.merge(plan, events, links, 1, today, until).save.single { it.event.id == 0L }.event
        assertEquals(20, added.travelMinutes)
        assertEquals(3L, added.dropOffPersonId)
        assertEquals(listOf("Chemia"), LibrusTimetable.preview(plan, events, links, 1, today).single().now)
        assertEquals(1, LibrusTimetable.possibleDuplicates(listOf(1), events, links, 1, today).size)
        val undo = LibrusTimetable.Undo(listOf(LibrusTimetable.Before(5, 480, 600, "a\nb", 31, null, listOf(1L))), listOf(9L))
        assertEquals(undo, LibrusTimetable.Undo.fromJson(undo.toJson()))
    }
}
