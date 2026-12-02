package pl.sportfamily.app.librus

import org.junit.Assert.assertEquals
import org.junit.Test

class LibrusParserTest {
    private val subjects = """{"Subjects":[{"Id":1,"Name":"Matematyka"},{"Id":2,"Name":"Historia"}]}"""
    private val categories = """{"Categories":[{"Id":7,"Name":"sprawdzian"}]}"""

    @Test
    fun mapsNamesAndSortsBySubjectThenNewest() {
        val json = """{"Grades":[
            {"Subject":{"Id":1},"Category":{"Id":7},"Grade":"4+","Date":"2026-09-10","Semester":1},
            {"Subject":{"Id":1},"Category":{"Id":7},"Grade":"5","Date":"2026-10-02","Semester":1},
            {"Subject":{"Id":2},"Grade":"3","Date":"2026-11-01","Semester":1,"IsSemesterProposition":true}
        ]}"""
        val grouped = LibrusParser.bySubject(LibrusParser.grades(json, subjects, categories))
        assertEquals(listOf("Historia", "Matematyka"), grouped.map { it.first })
        assertEquals(listOf("5", "4+"), grouped[1].second.map { it.grade })
        assertEquals("sprawdzian", grouped[1].second[0].category)
        assertEquals("przewidywana śródroczna", grouped[0].second[0].kind)
    }

    @Test
    fun toleratesMissingFields() {
        val result = LibrusParser.grades("""{"Grades":[{"Grade":"np"},{"Date":"2026-09-01"}]}""", "{}", "{}")
        assertEquals(1, result.size)
        assertEquals("Inny przedmiot", result[0].subject)
    }
}
