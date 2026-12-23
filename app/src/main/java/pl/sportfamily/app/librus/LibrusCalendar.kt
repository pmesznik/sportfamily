package pl.sportfamily.app.librus

import java.time.LocalDate
import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.EventEntity
import pl.sportfamily.app.data.SchoolKind
import pl.sportfamily.app.domain.SchoolTasks

/**
 * Wszystko, co uczeń ma zrobić do szkoły według Librusa (kartkówki, sprawdziany, prace domowe i inne terminy), jako wpisy w kalendarzu dziecka (te same, co dodaje się
 * ręcznie z menu przedmiotu). Każdy wpis ma stały znacznik [PREFIX]..., więc ponowne pobranie nie dubluje
 * wpisów, a termin usunięty lub przesunięty w Librusie znika też z kalendarza.
 */
object LibrusCalendar {
    const val PREFIX = "librus-cal:"

    /** Wpis do dodania; [tag] jest jego kluczem. */
    data class Item(val tag: String, val event: EventEntity)

    fun isOurs(e: EventEntity) = e.importTag?.startsWith(PREFIX) == true

    // Całe słowa: "odpowiedni strój" to nie odpowiedź, a "protest" to nie test.
    private val quiz = Regex("""kartk|(?<!\p{L})odpowied(ź|zi)(?!\p{L})""")
    private val test = Regex("""sprawdzian|klasów(k|ek)|prac[aęy] klasow|(?<!\p{L})test(?!\p{L}{3})""")

    /** Kartkówka, odpowiedź, sprawdzian, klasówka albo test. */
    fun isTest(e: LibrusEvent) = kindOf(e) != SchoolKind.SCHOOL_EVENT

    private fun kindOf(e: LibrusEvent): SchoolKind {
        val t = "${e.category} ${e.content}".lowercase()
        return when {
            quiz.containsMatchIn(t) -> SchoolKind.QUIZ
            test.containsMatchIn(t) -> SchoolKind.TEST
            else -> SchoolKind.SCHOOL_EVENT
        }
    }

    private fun minutes(hm: String): Int? {
        val p = hm.split(':')
        val h = p.getOrNull(0)?.trim()?.toIntOrNull() ?: return null
        val m = p.getOrNull(1)?.trim()?.toIntOrNull() ?: return null
        return h * 60 + m
    }

    private fun key(vararg parts: String) = (parts.joinToString("|").hashCode().toUInt()).toString(36)

    /** Wszystkie wpisy, które Librus ma od [today] wzwyż. */
    fun items(data: LibrusData, today: LocalDate): List<Item> {
        val out = LinkedHashMap<String, Item>()
        data.events.forEach { e ->
            val kind = kindOf(e)
            val day = runCatching { LocalDate.parse(e.date) }.getOrNull()?.takeIf { it >= today } ?: return@forEach
            val subject = e.subject.ifBlank { e.category }.ifBlank { "przedmiot" }
            val range = e.time.split('-')
            val from = minutes(range.getOrElse(0) { "" })
            val to = minutes(range.getOrElse(1) { "" })
            val timed = from != null && to != null && to > from
            val tag = PREFIX + key(kind.name, e.date, subject, e.content)
            out[tag] = Item(
                tag,
                EventEntity(
                    title = if (kind == SchoolKind.SCHOOL_EVENT) listOf(e.category, e.subject).filter { it.isNotBlank() }.joinToString(": ").ifBlank { "Wydarzenie szkolne" } else SchoolTasks.title(kind, subject),
                    category = Category.SCHOOL,
                    schoolKind = kind,
                    startDay = day.toEpochDay(),
                    allDay = !timed,
                    startMinute = if (timed) from!! else 0,
                    endMinute = if (timed) to!! else 0,
                    travelMinutes = 0,
                    notes = e.content,
                    importTag = tag,
                ),
            )
        }
        data.homework.forEach { h ->
            val day = runCatching { LocalDate.parse(h.due) }.getOrNull()?.takeIf { it >= today } ?: return@forEach
            val subject = h.topic.ifBlank { "zadanie" }
            val tag = PREFIX + key(SchoolKind.HOMEWORK.name, h.due, h.topic, h.text)
            out[tag] = Item(
                tag,
                EventEntity(
                    title = SchoolTasks.title(SchoolKind.HOMEWORK, subject),
                    category = Category.SCHOOL,
                    schoolKind = SchoolKind.HOMEWORK,
                    startDay = day.toEpochDay(),
                    allDay = true,
                    travelMinutes = 0,
                    notes = h.text,
                    importTag = tag,
                ),
            )
        }
        return out.values.toList()
    }

    /**
     * Co zmienić w kalendarzu dziecka: [toAdd] to wpisy, których jeszcze nie ma i nie były wcześniej dodane
     * ([seen], żeby ręcznie usunięty wpis nie wracał), [toRemove] to nasze przyszłe wpisy, których Librus już nie ma.
     */
    data class Plan(val toAdd: List<Item>, val toRemove: List<Long>, val seen: Set<String>)

    fun plan(
        fresh: List<Item>, existing: List<EventEntity>, seen: Set<String>, today: LocalDate,
        eventsAvailable: Boolean = true, homeworkAvailable: Boolean = true,
    ): Plan {
        val have = existing.filter(::isOurs).mapNotNull { it.importTag }.toSet()
        val toAdd = fresh.filter { it.tag !in have && it.tag !in seen }
        val keep = fresh.map { it.tag }.toSet()
        // Dział, którego Librus chwilowo nie oddał, nie ma prawa kasować swoich wpisów.
        val gone = existing.filter { e ->
            val available = if (e.schoolKind == SchoolKind.HOMEWORK) homeworkAvailable else eventsAvailable
            available && isOurs(e) && e.importTag !in keep && e.startDay >= today.toEpochDay()
        }
        // Skasowany wpis znika też ze "widzianych", żeby mógł wrócić, gdyby Librus go znów podał.
        return Plan(toAdd, gone.map { it.id }, seen - gone.mapNotNull { it.importTag }.toSet() + fresh.map { it.tag })
    }

    /** Nowe oceny: tych z poprzedniego pobrania nie ma. Przy pierwszym pobraniu ([previous] == null) pokazujemy tylko dzisiejsze. */
    fun newGrades(previous: LibrusData?, fresh: LibrusData, today: LocalDate): List<LibrusGrade> {
        val current = LibrusStats.current(fresh.grades)
        if (previous == null) return current.filter { it.date == today.toString() }
        fun id(g: LibrusGrade) = listOf(g.subject, g.grade, g.date, g.category, g.comment)
        val old = LibrusStats.current(previous.grades).map(::id).toMutableList()
        return current.filter { g -> !old.remove(id(g)) }.sortedByDescending { it.date }
    }
}
