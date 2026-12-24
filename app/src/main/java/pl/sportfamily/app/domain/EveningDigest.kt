package pl.sportfamily.app.domain

import pl.sportfamily.app.librus.LibrusLessonChange
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Treść wieczornego powiadomienia "Jutro". Najważniejsze na górze, bo telefon ucina koniec długiego powiadomienia. */
object EveningDigest {
    private val HM = DateTimeFormatter.ofPattern("H:mm")

    /** Linie dla dnia [day]: zmiany w planie, kartkówki i zadania, pakowanie, zajęcia z transportem, lekcje. Pusto, gdy nic nie ma. */
    fun lines(data: PlannerData, day: LocalDate, changes: Map<Long, List<LibrusLessonChange>>): List<String> {
        val occ = Planner.occurrences(data, day, day)
        val (school, rest) = occ.partition { ReminderPlanner.isLessons(it) }
        val (tasks, activities) = rest.partition { SchoolTasks.isTask(it.event) }
        val dayOff = day in data.daysOff(day, day)

        val changeLines = data.children.flatMap { c ->
            if (dayOff) return@flatMap emptyList()
            val mine = school.filter { c in it.children }.flatMap { lessonsOf(it, c.name) }
            // Bez planu lekcji w aplikacji nie ma czego ukrywać: pokazujemy wszystko, co podał Librus.
            val noPlan = HiddenLessons.dayLessons(data, c.id, day).isEmpty()
            changes[c.id].orEmpty().filter { it.date == day.toString() }.distinctBy { it.number }.sortedBy { it.number }.mapNotNull { ch ->
                val lesson = mine.firstOrNull { it.number == ch.number }
                if (lesson == null && !noPlan) return@mapNotNull null
                val subject = ch.subject.ifBlank { lesson?.subject.orEmpty() }
                (if (ch.kind == LibrusLessonChange.CANCELLED) "Odwołane: " else "Zastępstwo: ") + "${ch.number}. $subject".trim() + " (${c.name})"
            }
        }

        val taskLines = tasks.map { o ->
            val label = SchoolTasks.label(o.event.schoolKind!!)
            val title = if (o.event.title.startsWith(label, ignoreCase = true)) o.event.title else "$label: ${o.event.title}"
            val scope = o.event.notes.replace(Regex("\\s+"), " ").trim().let { if (it.length > 80) it.take(80) + "…" else it }
            title + who(o) + if (scope.isEmpty()) "" else ": $scope"
        }

        val packLines = occ.filter { it.date == day }.mapNotNull { o ->
            val left = o.checklist.filter { it.id !in o.checkedIds }
            if (left.isEmpty()) null
            else "Spakuj: " + left.take(5).joinToString(", ") { it.text } + (if (left.size > 5) "…" else "") + " (${o.event.title})"
        }

        val activityLines = activities.map { o ->
            val head = (if (o.allDay) "Cały dzień: " else "${o.start.format(HM)} ") + o.event.title + who(o)
            (listOf(head) + transport(o) + listOfNotNull(o.alsoTake.ifBlank { null }?.let { "zabierz też: $it" })).joinToString(", ")
        }

        val lessonLines = school.flatMap { o ->
            if (o.children.isEmpty()) return@flatMap listOf("Lekcje ${o.start.format(HM)}-${o.end.format(HM)}")
            o.children.mapNotNull { c ->
                val all = lessonsOf(o, c.name)
                if (all.isEmpty() && o.lessonList.isNotEmpty()) return@mapNotNull null // to dziecko jest poza szkołą
                val cancelled = changes[c.id].orEmpty().filter { it.date == day.toString() && it.kind == LibrusLessonChange.CANCELLED }.map { it.number }.toSet()
                val left = all.filter { it.number !in cancelled }
                val body = when {
                    all.isEmpty() -> "${o.start.format(HM)}-${o.end.format(HM)}"
                    left.isEmpty() -> "wszystkie odwołane"
                    else -> "${hm(left.first().startMinute)}-${hm(left.maxOf { it.endMinute })}: " + left.map { it.subject }.distinct().joinToString(", ")
                }
                (listOf("Lekcje (${c.name}) $body") + transport(o)).joinToString(" · ")
            }
        }
        return changeLines + taskLines + packLines + activityLines + lessonLines
    }

    /** Lekcje, na których jest to dziecko (bez ukrytych i zabranych przez wyjście). */
    private fun lessonsOf(o: Occurrence, child: String) = o.lessonList.filter { child !in o.awayByLesson[it.number].orEmpty() }

    private fun transport(o: Occurrence): List<String> = if (o.allDay || o.noTransport || o.adultsOnly) emptyList() else listOfNotNull(
        o.departure?.let { "wyjazd ${it.format(HM)}" },
        if (o.stayFrom != null) null else o.dropOff?.let { "wiezie ${it.name}" } ?: if (o.needsDropOff) "nikt nie wiezie!" else null,
        if (o.stayFor != null) null else o.pickUp?.let { "odbiera ${it.name}" } ?: if (o.needsPickUp) "nikt nie odbiera!" else null,
    )

    private fun who(o: Occurrence) = o.attendees.joinToString(", ") { it.name }.let { if (it.isBlank()) "" else " ($it)" }

    private fun hm(minute: Int) = Planner.minuteToTime(minute).format(HM)
}
