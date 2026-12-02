package pl.sportfamily.app.domain

import java.time.Duration
import java.time.LocalDateTime

enum class LineKind { RUNNING, UPCOMING, LESSON, BREAK, NEXT_LESSON }

/** Jedna pozycja z odliczaniem w widżecie, np. "Teraz · jeszcze 25 min" albo "Następne · za 2 h 14 min". */
data class WidgetLine(val kind: LineKind, val label: String, val title: String, val countdown: String, val occ: Occurrence?) {
    val isLesson get() = kind == LineKind.LESSON || kind == LineKind.BREAK || kind == LineKind.NEXT_LESSON
}

/** [lines]: do dwóch pozycji do pokazania na górze, [covered]: terminy, które już są w [lines] albo się skończyły (nie pokazujemy ich drugi raz na liście). */
data class WidgetPlanResult(val lines: List<WidgetLine>, val covered: List<Occurrence>)

/** Co pokazać na górze widżetu: trwające wydarzenie z czasem do końca i następne z czasem do startu; w czasie lekcji lekcję i następną. */
object WidgetPlan {
    const val MAX_LINES = 2

    /** "5 min", "1 h", "2 h 14 min"; zawsze zaokrąglone w górę do pełnej minuty, minimum 1 min. */
    fun span(from: LocalDateTime, to: LocalDateTime): String {
        val sec = Duration.between(from, to).seconds.coerceAtLeast(0)
        val min = maxOf(1L, (sec + 59) / 60)
        val h = min / 60
        val m = min % 60
        return when {
            h == 0L -> "$m min"
            m == 0L -> "$h h"
            else -> "$h h $m min"
        }
    }

    private fun hm(minute: Int) = "%d:%02d".format(minute / 60, minute % 60)

    fun plan(items: List<Occurrence>, now: LocalDateTime): WidgetPlanResult {
        val today = now.toLocalDate()
        val timed = items.filter { !it.allDay }
        val lines = mutableListOf<WidgetLine>()
        val covered = mutableListOf<Occurrence>()
        var others = timed

        val school = timed.firstOrNull { it.date == today && ReminderPlanner.isLessons(it) && it.lessonList.isNotEmpty() }
        if (school != null) {
            val lessons = school.lessonList
            fun at(m: Int) = today.atStartOfDay().plusMinutes(m.toLong())
            fun nextLesson(l: Lesson) = WidgetLine(
                LineKind.NEXT_LESSON, "Następna lekcja", "${l.number}. ${l.subject}",
                "${hm(l.startMinute)} · za ${span(now, at(l.startMinute))}", school,
            )
            when (val st = Lessons.state(lessons, now.hour * 60 + now.minute)) {
                is LessonState.During -> {
                    covered += school; others = others - school
                    lines += WidgetLine(LineKind.LESSON, "Lekcja ${st.lesson.number}", st.lesson.subject, "jeszcze ${span(now, at(st.lesson.endMinute))}", school)
                    st.next?.let { lines += nextLesson(it) }
                }
                is LessonState.Break -> {
                    covered += school; others = others - school
                    lines += WidgetLine(LineKind.BREAK, "Przerwa", "do lekcji ${st.next.number}", "jeszcze ${span(now, at(st.untilMinute))}", school)
                    lines += nextLesson(st.next)
                }
                // Po ostatniej lekcji szkoła się skończyła, wracają zajęcia po szkole.
                LessonState.AfterSchool -> { covered += school; others = others - school }
                else -> {}
            }
        }

        val running = others.filter { !it.start.isAfter(now) && it.end.isAfter(now) }.minByOrNull { it.end }
        val upcoming = others.filter { it.start.isAfter(now) }.sortedBy { it.start }
        val candidates = buildList { running?.let { add(it) }; addAll(upcoming) }
        for (o in candidates) {
            if (lines.size >= MAX_LINES) break
            lines += if (o === running) WidgetLine(LineKind.RUNNING, "Teraz", o.event.title, "jeszcze ${span(now, o.end)}", o)
            else WidgetLine(LineKind.UPCOMING, "Następne", o.event.title, "za ${span(now, o.start)}", o)
        }
        covered += lines.mapNotNull { it.occ }.filter { o -> covered.none { it === o } }
        return WidgetPlanResult(lines, covered)
    }
}
