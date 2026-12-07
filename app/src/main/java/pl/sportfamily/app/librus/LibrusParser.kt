package pl.sportfamily.app.librus

import java.time.LocalDate
import org.json.JSONObject

/** Czyste parsowanie odpowiedzi gateway/api/2.0. Brakujące pola i słowniki nie wywracają importu. */
object LibrusParser {

    /** Słownik Id -> nazwa dla list typu {"Subjects":[{"Id":1,"Name":"..."}]}. */
    fun names(json: String?, key: String): Map<Long, String> =
        rows(json, key).associate { it.optLong("Id") to it.text("Name") }

    /** Users: nauczyciele jako "Imię Nazwisko". */
    fun users(json: String?): Map<Long, String> =
        rows(json, "Users").associate { it.optLong("Id") to "${it.text("FirstName")} ${it.text("LastName")}".trim() }

    fun comments(json: String?): Map<Long, String> =
        rows(json, "Comments").associate { it.optLong("Id") to it.text("Text") }

    fun grades(
        gradesJson: String,
        subjectsJson: String?,
        categoriesJson: String?,
        usersJson: String? = null,
        commentsJson: String? = null,
    ): List<LibrusGrade> {
        val subjects = names(subjectsJson, "Subjects")
        val categories = rows(categoriesJson, "Categories").associateBy { it.optLong("Id") }
        val teachers = users(usersJson)
        val comments = comments(commentsJson)
        return JSONObject(gradesJson).getJSONArray("Grades").objects().mapNotNull { g ->
            val value = g.text("Grade")
            if (value.isEmpty()) return@mapNotNull null
            val category = g.ref("Category")?.let { categories[it] }
            val notes = g.optJSONArray("Comments")?.objects()?.mapNotNull { comments[it.optLong("Id")] }.orEmpty()
            LibrusGrade(
                subject = g.ref("Subject")?.let { subjects[it] } ?: "Inny przedmiot",
                grade = value,
                date = g.text("Date"),
                semester = g.optInt("Semester"),
                category = category?.text("Name").orEmpty(),
                kind = when {
                    g.optBoolean("IsFinal") -> "roczna"
                    g.optBoolean("IsFinalProposition") -> "przewidywana roczna"
                    g.optBoolean("IsSemester") -> "śródroczna"
                    g.optBoolean("IsSemesterProposition") -> "przewidywana śródroczna"
                    else -> ""
                },
                weight = category?.optInt("Weight") ?: 0,
                counts = category?.optBoolean("CountToTheAverage", true) ?: true,
                teacher = g.ref("AddedBy")?.let { teachers[it] }.orEmpty(),
                comment = notes.filter { it.isNotEmpty() }.joinToString("\n"),
            )
        }
    }

    fun attendance(
        json: String,
        typesJson: String?,
        lessonsJson: String? = null,
        subjectsJson: String? = null,
    ): List<LibrusAttendance> {
        val types = rows(typesJson, "Types").associateBy { it.optLong("Id") }
        val subjects = names(subjectsJson, "Subjects")
        val lessonSubject = rows(lessonsJson, "Lessons").associate { it.optLong("Id") to it.ref("Subject") }
        return JSONObject(json).getJSONArray("Attendances").objects().map { a ->
            val type = a.ref("Type")?.let { types[it] }
            LibrusAttendance(
                date = a.text("Date"),
                lessonNo = a.optInt("LessonNo"),
                type = type?.text("Name").orEmpty(),
                short = type?.text("Short").orEmpty(),
                // Bez słownika typów przyjmujemy standard Synergii: Id 100 to obecność.
                presence = type?.optBoolean("IsPresenceKind") ?: (a.ref("Type") == 100L),
                semester = a.optInt("Semester"),
                subject = a.ref("Lesson")?.let { lessonSubject[it] }?.let { subjects[it] }.orEmpty(),
            )
        }
    }

    /** Terminarz: w API Librusa nazywa się "HomeWorks". */
    fun events(json: String, categoriesJson: String?, subjectsJson: String?, usersJson: String? = null): List<LibrusEvent> {
        val categories = names(categoriesJson, "Categories")
        val subjects = names(subjectsJson, "Subjects")
        val teachers = users(usersJson)
        return JSONObject(json).getJSONArray("HomeWorks").objects().map { e ->
            val from = e.text("TimeFrom").take(5)
            val to = e.text("TimeTo").take(5)
            LibrusEvent(
                date = e.text("Date"),
                category = e.ref("Category")?.let { categories[it] }.orEmpty(),
                subject = e.ref("Subject")?.let { subjects[it] }.orEmpty(),
                content = e.text("Content"),
                time = if (from.isNotEmpty() && to.isNotEmpty()) "$from-$to" else from,
                teacher = e.ref("CreatedBy")?.let { teachers[it] }.orEmpty(),
            )
        }.filter { it.date.isNotEmpty() }.sortedBy { it.date }
    }

    fun homework(json: String, usersJson: String? = null): List<LibrusHomework> {
        val teachers = users(usersJson)
        return JSONObject(json).getJSONArray("HomeWorkAssignments").objects().map { h ->
            LibrusHomework(
                topic = h.text("Topic"),
                text = h.text("Text"),
                given = h.text("Date"),
                due = h.text("DueDate"),
                teacher = h.ref("Teacher")?.let { teachers[it] }.orEmpty(),
            )
        }.sortedByDescending { it.due }
    }

    /**
     * Timetables?weekStart=...: {"Timetable":{"2026-12-07":[[lekcja], [], ...]}}.
     * Przy zastępstwie bierzemy przedmiot z planu (OrgSubject), bo budujemy stały plan tygodnia.
     */
    fun timetable(json: String): List<LibrusLesson> {
        val table = JSONObject(json).getJSONObject("Timetable")
        return table.keys().asSequence().toList().flatMap { key ->
            val day = runCatching { LocalDate.parse(key).dayOfWeek.value }.getOrNull() ?: return@flatMap emptyList()
            val slots = table.optJSONArray(key) ?: return@flatMap emptyList()
            (0 until slots.length()).mapNotNull { i ->
                val entries = slots.optJSONArray(i)?.objects().orEmpty()
                val first = entries.firstOrNull() ?: return@mapNotNull null
                val subject = entries.map { e ->
                    (e.optJSONObject("OrgSubject") ?: e.optJSONObject("Subject"))?.text("Name").orEmpty()
                }.filter { it.isNotEmpty() }.distinct().joinToString(" / ")
                val from = first.text("HourFrom").take(5)
                val to = first.text("HourTo").take(5)
                if (subject.isEmpty() || from.isEmpty() || to.isEmpty()) return@mapNotNull null
                LibrusLesson(day, first.text("LessonNo").toIntOrNull() ?: i, from, to, subject)
            }
        }.sortedWith(compareBy({ it.day }, { it.from }))
    }

    /**
     * Jednorazowe zmiany z tego samego formatu co [timetable]: odwołana lekcja (IsCanceled) albo zastępstwo
     * (IsSubstitutionClass). Przedmiot z planu (OrgSubject), żeby dało się dopasować do stałej lekcji.
     * Odwołanie ma pierwszeństwo przed zastępstwem w tym samym slocie.
     */
    fun changes(json: String): List<LibrusLessonChange> {
        val table = JSONObject(json).getJSONObject("Timetable")
        return table.keys().asSequence().toList().sorted().flatMap { key ->
            runCatching { LocalDate.parse(key) }.getOrNull() ?: return@flatMap emptyList()
            val slots = table.optJSONArray(key) ?: return@flatMap emptyList()
            (0 until slots.length()).mapNotNull { i ->
                val entries = slots.optJSONArray(i)?.objects().orEmpty()
                val first = entries.firstOrNull() ?: return@mapNotNull null
                val kind = when {
                    entries.any { it.optBoolean("IsCanceled") } -> LibrusLessonChange.CANCELLED
                    entries.any { it.optBoolean("IsSubstitutionClass") } -> LibrusLessonChange.SUBSTITUTION
                    else -> return@mapNotNull null
                }
                val subject = entries.map { e -> (e.optJSONObject("OrgSubject") ?: e.optJSONObject("Subject"))?.text("Name").orEmpty() }
                    .filter { it.isNotEmpty() }.distinct().joinToString(" / ")
                LibrusLessonChange(key, first.text("LessonNo").toIntOrNull() ?: i, kind, subject)
            }
        }
    }

    /** Przedmioty alfabetycznie, w każdym oceny od najnowszej. */
    fun bySubject(grades: List<LibrusGrade>): List<Pair<String, List<LibrusGrade>>> =
        grades.groupBy { it.subject }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
            .map { (subject, list) -> subject to list.sortedByDescending { it.date } }

    private fun rows(json: String?, key: String): List<JSONObject> =
        json?.let { runCatching { JSONObject(it).optJSONArray(key)?.objects() }.getOrNull() }.orEmpty()

    private fun JSONObject.ref(key: String): Long? = optJSONObject(key)?.optLong("Id")

    /** Tekst bez "null" dla pól ustawionych na null. */
    private fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key).trim()
}
