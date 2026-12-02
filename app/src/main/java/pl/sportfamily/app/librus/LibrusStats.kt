package pl.sportfamily.app.librus

import java.time.LocalDate
import java.util.Locale

/** Obliczenia do panelu Szkoła. Czyste funkcje, bez Androida. */
object LibrusStats {

    /** "4+" = 4,5, "5-" = 4,75. Null dla "np", "bz", "+" i innych znaków spoza skali 1 do 6. */
    fun value(grade: String): Double? {
        val g = grade.trim()
        val n = g.firstOrNull()?.digitToIntOrNull()?.takeIf { it in 1..6 } ?: return null
        return when (g.drop(1)) {
            "" -> n.toDouble()
            "+" -> n + 0.5
            "-" -> n - 0.25
            else -> null
        }
    }

    /** Oceny bieżące, bez śródrocznych, rocznych i przewidywanych. */
    fun current(grades: List<LibrusGrade>) = grades.filter { it.kind.isEmpty() }

    /** Średnia ważona z ocen bieżących liczonych do średniej; brak wagi = 1. */
    fun average(grades: List<LibrusGrade>): Double? {
        var sum = 0.0
        var weights = 0
        current(grades).forEach { g ->
            val v = value(g.grade)
            if (v == null || !g.counts) return@forEach
            val w = g.weight.coerceAtLeast(1)
            sum += v * w
            weights += w
        }
        return if (weights == 0) null else sum / weights
    }

    fun format(x: Double?): String = if (x == null) "brak" else String.format(Locale.US, "%.2f", x).replace('.', ',')

    /** Zmiana średniej w ostatnich 30 dniach; null, gdy nie ma z czym porównać. */
    fun monthChange(grades: List<LibrusGrade>, today: LocalDate): Double? {
        val limit = today.minusDays(30).toString()
        val before = average(grades.filter { it.date <= limit }) ?: return null
        val now = average(grades) ?: return null
        return now - before
    }

    /** Średnia narastająco na koniec każdego miesiąca z ocenami: (miesiąc 1..12, średnia). */
    fun monthly(grades: List<LibrusGrade>): List<Pair<Int, Double>> {
        val dated = current(grades).filter { it.date.length >= 7 }
        return dated.map { it.date.take(7) }.distinct().sorted().mapNotNull { month ->
            val avg = average(dated.filter { it.date.take(7) <= month }) ?: return@mapNotNull null
            (month.drop(5).toIntOrNull() ?: return@mapNotNull null) to avg
        }
    }

    /** Spadek: średnia narastająco malała w dwóch ostatnich miesiącach z ocenami. */
    fun falling(grades: List<LibrusGrade>): Boolean {
        val m = monthly(grades).takeLast(3)
        return m.size == 3 && m[1].second < m[0].second && m[2].second < m[1].second
    }

    data class Attendance(val total: Int, val present: Int, val byType: List<Pair<String, Int>>) {
        val percent: Int? get() = if (total == 0) null else present * 100 / total
    }

    fun attendance(list: List<LibrusAttendance>) = Attendance(
        total = list.size,
        present = list.count { it.presence },
        // Zwykła obecność nie trafia na listę, ale spóźnienia (też liczone jako obecność) tak.
        byType = list.filter { !it.presence || !it.type.equals("Obecność", ignoreCase = true) }
            .groupingBy { it.type.ifBlank { "Inny wpis" } }.eachCount()
            .toList().sortedByDescending { it.second },
    )

    fun unexcused(list: List<LibrusAttendance>): Int =
        list.count { !it.presence && (it.short.equals("nb", true) || it.type.equals("Nieobecność", true)) }

    private val quizWords = listOf("kartk", "sprawdzian", "klasów", "test", "praca klasowa", "odpowied")

    fun isTest(e: LibrusEvent): Boolean = "${e.category} ${e.content}".lowercase().let { t -> quizWords.any { it in t } }

    fun upcoming(events: List<LibrusEvent>, today: LocalDate, limit: Int = 20): List<LibrusEvent> =
        events.filter { it.date >= today.toString() }.sortedBy { it.date }.take(limit)

    data class Note(val label: String, val text: String, val urgent: Boolean)

    /** "Do uwagi": jutrzejsze sprawdziany, słabe lub spadające przedmioty, nieobecności bez usprawiedliwienia. */
    fun notes(data: LibrusData, semester: Int, today: LocalDate): List<Note> {
        val out = ArrayList<Note>()
        val tomorrow = today.plusDays(1).toString()
        data.events.filter { it.date == tomorrow && isTest(it) }.forEach {
            out += Note("Jutro", listOf(it.category, it.subject, it.content).filter(String::isNotBlank).joinToString(", "), true)
        }
        LibrusParser.bySubject(data.grades.filter { it.semester == semester }).forEach { (subject, grades) ->
            val avg = average(grades)
            if (avg != null && avg < 3.0) out += Note(subject, "średnia ${format(avg)}", false)
            else if (falling(grades)) out += Note(subject, "średnia spada drugi miesiąc z rzędu", false)
        }
        val missing = unexcused(data.attendance)
        if (missing > 0) out += Note("Frekwencja", "nieobecności bez usprawiedliwienia: $missing", false)
        return out
    }
}
