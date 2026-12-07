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
    /** Waga z kategorii; 0 = Librus jej nie podał. */
    val weight: Int = 0,
    /** Czy kategoria liczy się do średniej. */
    val counts: Boolean = true,
    val teacher: String = "",
    val comment: String = "",
)

/** Wpis frekwencji. [presence] = true dla obecności. */
data class LibrusAttendance(
    val date: String,
    val lessonNo: Int,
    val type: String,
    val short: String,
    val presence: Boolean,
    val semester: Int,
    val subject: String = "",
)

/** Termin z terminarza Librusa (sprawdzian, kartkówka, wydarzenie). */
data class LibrusEvent(
    val date: String,
    val category: String,
    val subject: String,
    val content: String,
    val time: String = "",
    val teacher: String = "",
)

data class LibrusHomework(
    val topic: String,
    val text: String,
    val given: String,
    val due: String,
    val teacher: String = "",
)

/** Lekcja z planu: [day] to 1 = poniedziałek ... 7 = niedziela. */
data class LibrusLesson(val day: Int, val number: Int, val from: String, val to: String, val subject: String)

/**
 * Jednorazowa zmiana w planie na konkretny dzień: odwołana lekcja albo zastępstwo. [date] to ISO (2026-12-10),
 * [kind] to [CANCELLED] albo [SUBSTITUTION]. Nigdy nie trafia do stałego planu tygodnia.
 */
data class LibrusLessonChange(val date: String, val number: Int, val kind: String, val subject: String) {
    companion object {
        const val CANCELLED = "cancelled"
        const val SUBSTITUTION = "substitution"
    }
}

/** Wszystko, co ostatnio pobraliśmy. [unavailable] to działy, których Librus nie udostępnił temu kontu. */
data class LibrusData(
    val grades: List<LibrusGrade> = emptyList(),
    val attendance: List<LibrusAttendance> = emptyList(),
    val events: List<LibrusEvent> = emptyList(),
    val homework: List<LibrusHomework> = emptyList(),
    val timetable: List<LibrusLesson> = emptyList(),
    val unavailable: List<String> = emptyList(),
    val changes: List<LibrusLessonChange> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject()
        .put("grades", array(grades) {
            put("subject", it.subject).put("grade", it.grade).put("date", it.date).put("semester", it.semester)
                .put("category", it.category).put("kind", it.kind).put("weight", it.weight)
                .put("counts", it.counts).put("teacher", it.teacher).put("comment", it.comment)
        })
        .put("attendance", array(attendance) {
            put("date", it.date).put("lessonNo", it.lessonNo).put("type", it.type).put("short", it.short)
                .put("presence", it.presence).put("semester", it.semester).put("subject", it.subject)
        })
        .put("events", array(events) {
            put("date", it.date).put("category", it.category).put("subject", it.subject)
                .put("content", it.content).put("time", it.time).put("teacher", it.teacher)
        })
        .put("homework", array(homework) {
            put("topic", it.topic).put("text", it.text).put("given", it.given).put("due", it.due).put("teacher", it.teacher)
        })
        .put("timetable", array(timetable) {
            put("day", it.day).put("number", it.number).put("from", it.from).put("to", it.to).put("subject", it.subject)
        })
        .put("unavailable", JSONArray(unavailable))
        .put("changes", array(changes) {
            put("date", it.date).put("number", it.number).put("kind", it.kind).put("subject", it.subject)
        })

    private fun <T> array(list: List<T>, fill: JSONObject.(T) -> Unit) =
        JSONArray(list.map { item -> JSONObject().apply { fill(item) } })

    companion object {
        /** Czyta też starszy zapis, w którym były same oceny. */
        fun fromJson(j: JSONObject): LibrusData {
            fun <T> read(key: String, map: (JSONObject) -> T): List<T> = j.optJSONArray(key)?.objects()?.map(map).orEmpty()
            val missing = j.optJSONArray("unavailable")
            return LibrusData(
                grades = read("grades") {
                    LibrusGrade(
                        it.optString("subject"), it.optString("grade"), it.optString("date"), it.optInt("semester"),
                        it.optString("category"), it.optString("kind"), it.optInt("weight"),
                        it.optBoolean("counts", true), it.optString("teacher"), it.optString("comment"),
                    )
                },
                attendance = read("attendance") {
                    LibrusAttendance(
                        it.optString("date"), it.optInt("lessonNo"), it.optString("type"), it.optString("short"),
                        it.optBoolean("presence"), it.optInt("semester"), it.optString("subject"),
                    )
                },
                events = read("events") {
                    LibrusEvent(
                        it.optString("date"), it.optString("category"), it.optString("subject"),
                        it.optString("content"), it.optString("time"), it.optString("teacher"),
                    )
                },
                homework = read("homework") {
                    LibrusHomework(it.optString("topic"), it.optString("text"), it.optString("given"), it.optString("due"), it.optString("teacher"))
                },
                timetable = read("timetable") {
                    LibrusLesson(it.optInt("day"), it.optInt("number"), it.optString("from"), it.optString("to"), it.optString("subject"))
                },
                changes = read("changes") {
                    LibrusLessonChange(it.optString("date"), it.optInt("number"), it.optString("kind"), it.optString("subject"))
                },
                unavailable = missing?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty(),
            )
        }
    }
}

internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
