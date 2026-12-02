package pl.sportfamily.app.domain

import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.EventEntity
import pl.sportfamily.app.data.SchoolKind
import java.time.LocalDate

/** Kartkówki, sprawdziany, prace domowe i projekty przypięte do lekcji z planu. */
object SchoolTasks {
    /** Rodzaje, które można dodać z menu przedmiotu, w kolejności w menu. */
    val kinds = listOf(SchoolKind.QUIZ, SchoolKind.TEST, SchoolKind.HOMEWORK, SchoolKind.PROJECT)

    fun label(k: SchoolKind): String = when (k) {
        SchoolKind.QUIZ -> "Kartkówka"
        SchoolKind.TEST -> "Sprawdzian"
        SchoolKind.HOMEWORK -> "Praca domowa"
        SchoolKind.PROJECT -> "Projekt"
        SchoolKind.SCHOOL_EVENT -> "Wydarzenie szkolne"
        SchoolKind.LESSONS -> "Lekcje"
        SchoolKind.OUTING -> "Wyjście"
    }

    fun isOuting(e: EventEntity) = e.category == Category.SCHOOL && e.schoolKind == SchoolKind.OUTING

    /** Wyjście w czasie lekcji: zwykłe wydarzenie szkolne, bez dojazdu i kierowcy (dzieci są z klasą). */
    fun newOuting(place: String, day: LocalDate, startMinute: Int, endMinute: Int, notes: String): EventEntity = EventEntity(
        title = if (place.isBlank()) "Wyjście" else "Wyjście: ${place.trim()}",
        category = Category.SCHOOL,
        schoolKind = SchoolKind.OUTING,
        startDay = day.toEpochDay(),
        startMinute = startMinute,
        endMinute = endMinute,
        placeName = place.trim(),
        travelMinutes = 0,
        noTransport = true,
        notes = notes.trim(),
    )

    /**
     * Numery lekcji, które odpadają, bo wypadają w wyjściu tego dnia (dla tych dzieci lub bez przypisanych dzieci).
     * Lekcja odpada, gdy choć trochę nachodzi na wyjście. Nic nie jest zapisywane, to wyliczenie z planu.
     */
    fun cancelledLessons(lessons: List<Lesson>, day: LocalDate, childIds: Set<Long>, dayOccurrences: List<Occurrence>): Set<Int> {
        val outings = dayOccurrences.filter { o ->
            isOuting(o.event) && !o.allDay && o.date == day &&
                (childIds.isEmpty() || o.children.isEmpty() || o.children.any { it.id in childIds })
        }
        if (outings.isEmpty()) return emptySet()
        return lessons.filter { l ->
            outings.any { o ->
                val s = o.start.hour * 60 + o.start.minute
                val e = o.end.hour * 60 + o.end.minute
                l.startMinute < e && l.endMinute > s
            }
        }.map { it.number }.toSet()
    }

    /** "3-5" dla kolejnych numerów, inaczej "3, 5". */
    fun numbersLabel(nums: Set<Int>): String {
        val l = nums.sorted()
        return if (l.size > 2 && l.last() - l.first() == l.size - 1) "${l.first()}-${l.last()}" else l.joinToString(", ")
    }

    /** Podsumowanie dnia, np. "3-5", gdy któreś lekcje odpadają przez wyjście; null, gdy żadne. */
    fun cancelledSummary(day: LocalDate, dayOccurrences: List<Occurrence>): String? {
        val nums = dayOccurrences.filter { o ->
            o.date == day && o.event.category == Category.SCHOOL && (o.event.schoolKind == null || o.event.schoolKind == SchoolKind.LESSONS)
        }.flatMap { o -> cancelledLessons(Lessons.parse(o.event.notes), day, o.children.map { it.id }.toSet(), dayOccurrences) }.toSet()
        return if (nums.isEmpty()) null else numbersLabel(nums)
    }

    fun isTask(e: EventEntity) = e.category == Category.SCHOOL && e.schoolKind in kinds

    /** Tytuł wpisu, np. "Kartkówka: Matematyka". Przedmiot po dwukropku służy do dopasowania do lekcji. */
    fun title(kind: SchoolKind, subject: String) = "${label(kind)}: ${subject.trim()}"

    /** Nowy wpis na czas trwania lekcji (nie cały dzień), bez dojazdu. */
    fun newTask(kind: SchoolKind, lesson: Lesson, day: LocalDate, scope: String): EventEntity = EventEntity(
        title = title(kind, lesson.subject),
        category = Category.SCHOOL,
        schoolKind = kind,
        startDay = day.toEpochDay(),
        startMinute = lesson.startMinute,
        endMinute = lesson.endMinute,
        travelMinutes = 0,
        notes = scope.trim(),
    )

    /**
     * Wpisy przypięte do tej lekcji: ten sam dzień, to samo dziecko (albo brak dzieci) i ten sam przedmiot
     * w tytule; gdy tytuł jest inny (wpis dodany ręcznie), wystarczy ta sama godzina rozpoczęcia.
     */
    fun forLesson(lesson: Lesson, day: LocalDate, childIds: Set<Long>, dayOccurrences: List<Occurrence>): List<Occurrence> =
        dayOccurrences.filter { o ->
            isTask(o.event) && o.date == day &&
                (childIds.isEmpty() || o.children.isEmpty() || o.children.any { it.id in childIds }) &&
                (subjectOf(o.event.title).equals(lesson.subject.trim(), ignoreCase = true) ||
                    (!o.allDay && o.event.startMinute == lesson.startMinute))
        }

    private fun subjectOf(title: String) = title.substringAfter(':', title).trim()
}
