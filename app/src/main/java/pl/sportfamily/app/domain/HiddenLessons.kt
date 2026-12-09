package pl.sportfamily.app.domain

import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.HiddenKind
import pl.sportfamily.app.data.HiddenLesson
import pl.sportfamily.app.data.SchoolKind
import java.time.LocalDate

/** Reguły "dziecko nie chodzi na tę lekcję": dopasowanie do lekcji planu i opisy do list. */
object HiddenLessons {
    fun norm(s: String) = s.trim().lowercase()

    /**
     * Czy [lesson] w dniu [day] jest ukryta dla dziecka [childId]. [dayLessons] to pełna lista lekcji tego dnia
     * (przed ukrywaniem), potrzebna regułom "ostatnia/pierwsza lekcja dnia", które liczą się na bieżąco.
     */
    fun isHidden(rules: List<HiddenLesson>, childId: Long, day: LocalDate, lesson: Lesson, dayLessons: List<Lesson>): Boolean {
        val subject = norm(lesson.subject)
        return rules.any { r ->
            r.childId == childId && when (r.kind) {
                HiddenKind.DAY -> r.day == day.toEpochDay() && r.number == lesson.number && norm(r.subject) == subject
                HiddenKind.SLOT -> r.weekday == day.dayOfWeek.value && r.number == lesson.number && norm(r.subject) == subject
                HiddenKind.SUBJECT -> norm(r.subject) == subject
                HiddenKind.LAST -> norm(r.subject) == subject && dayLessons.isNotEmpty() && dayLessons.maxByOrNull { it.startMinute } == lesson
                HiddenKind.FIRST -> norm(r.subject) == subject && dayLessons.isNotEmpty() && dayLessons.minByOrNull { it.startMinute } == lesson
                else -> false
            }
        }
    }

    /** Lekcje dziecka w danym dniu z bloków "Szkoła" (przed ukrywaniem). */
    fun dayLessons(data: PlannerData, childId: Long, day: LocalDate): List<Lesson> {
        val mine = data.eventChildren.filter { it.childId == childId }.map { it.eventId }.toSet()
        val bit = Planner.dayBit(day.dayOfWeek)
        return data.events.filter {
            it.id in mine && it.category == Category.SCHOOL && (it.schoolKind == null || it.schoolKind == SchoolKind.LESSONS) &&
                it.repeatDays and bit != 0 && it.startDay <= day.toEpochDay() && (it.repeatUntilDay ?: Long.MAX_VALUE) >= day.toEpochDay()
        }.flatMap { Lessons.parse(it.notes) }.distinctBy { it.number to it.startMinute }
    }

    /** Czy lekcja o numerze [number] i przedmiocie [subject] jest dla dziecka ukryta (np. odwołanie takiej lekcji nie ma alarmować). */
    fun isHiddenByNumber(data: PlannerData, childId: Long, day: LocalDate, number: Int, subject: String): Boolean {
        if (data.hiddenLessons.none { it.childId == childId }) return false
        val all = dayLessons(data, childId, day)
        val lesson = all.firstOrNull { it.number == number && (subject.isBlank() || norm(it.subject) == norm(subject)) } ?: return false
        return isHidden(data.hiddenLessons, childId, day, lesson, all)
    }

    /** Lekcje ukryte regułami w danym dniu: dziecko -> lekcje (do szarych wpisów w kalendarzu). W dni wolne od szkoły nic. */
    fun hiddenOn(data: PlannerData, day: LocalDate): Map<pl.sportfamily.app.data.Child, List<Lesson>> {
        if (data.hiddenLessons.isEmpty() || day in data.daysOff(day, day)) return emptyMap()
        return data.children.mapNotNull { c ->
            val all = dayLessons(data, c.id, day)
            val hidden = all.filter { isHidden(data.hiddenLessons, c.id, day, it, all) }
            if (hidden.isEmpty()) null else c to hidden
        }.toMap()
    }

    private val days = listOf("poniedziałek", "wtorek", "środa", "czwartek", "piątek")
    private val daysAt = listOf("w poniedziałki", "we wtorki", "w środy", "w czwartki", "w piątki")

    /** Krótki opis reguły do listy "Ukryte lekcje". */
    fun describe(r: HiddenLesson): String = when (r.kind) {
        HiddenKind.DAY -> "${r.subject}: tylko ${LocalDate.ofEpochDay(r.day).let { "${it.dayOfMonth}.${"%02d".format(it.monthValue)}" }}, ${r.number}. lekcja"
        HiddenKind.SLOT -> "${r.subject}: ${r.number}. lekcja ${daysAt.getOrElse(r.weekday - 1) { "" }}".trim()
        HiddenKind.SUBJECT -> "${r.subject}: cały przedmiot"
        HiddenKind.LAST -> "${r.subject}: gdy jest ostatnią lekcją dnia"
        HiddenKind.FIRST -> "${r.subject}: gdy jest pierwszą lekcją dnia"
        else -> r.subject
    }

    @Suppress("unused") val weekdayNames get() = days
}
