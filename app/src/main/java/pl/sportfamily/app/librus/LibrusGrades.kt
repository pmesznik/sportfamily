package pl.sportfamily.app.librus

import org.json.JSONArray
import org.json.JSONObject

/** Jedna ocena z Librusa. [kind] to dopisek dla ocen śródrocznych, rocznych i przewidywanych. */
data class LibrusGrade(
    val subject: String,
    val grade: String,
    val date: String,
    val semester: Int,
    val category: String,
    val kind: String = "",
)

/** Czyste parsowanie odpowiedzi Grades, Subjects i Grades/Categories. Brakujące pola nie wywracają importu. */
object LibrusParser {
    fun grades(gradesJson: String, subjectsJson: String, categoriesJson: String): List<LibrusGrade> {
        val subjects = names(subjectsJson, "Subjects")
        val categories = names(categoriesJson, "Categories")
        return JSONObject(gradesJson).getJSONArray("Grades").objects().mapNotNull { g ->
            val value = g.optString("Grade").trim()
            if (value.isEmpty()) return@mapNotNull null
            LibrusGrade(
                subject = subjects[g.optJSONObject("Subject")?.optLong("Id")] ?: "Inny przedmiot",
                grade = value,
                date = g.optString("Date"),
                semester = g.optInt("Semester"),
                category = categories[g.optJSONObject("Category")?.optLong("Id")].orEmpty(),
                kind = when {
                    g.optBoolean("IsFinal") -> "roczna"
                    g.optBoolean("IsFinalProposition") -> "przewidywana roczna"
                    g.optBoolean("IsSemester") -> "śródroczna"
                    g.optBoolean("IsSemesterProposition") -> "przewidywana śródroczna"
                    else -> ""
                },
            )
        }
    }

    /** Przedmioty alfabetycznie, w każdym oceny od najnowszej. */
    fun bySubject(grades: List<LibrusGrade>): List<Pair<String, List<LibrusGrade>>> =
        grades.groupBy { it.subject }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
            .map { (subject, list) -> subject to list.sortedByDescending { it.date } }

    private fun names(json: String, key: String): Map<Long?, String> =
        JSONObject(json).optJSONArray(key)?.objects()
            ?.associate { (it.optLong("Id") as Long?) to it.optString("Name") }.orEmpty()

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
}
