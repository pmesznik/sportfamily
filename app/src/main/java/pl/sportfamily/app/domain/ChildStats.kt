package pl.sportfamily.app.domain

import pl.sportfamily.app.data.Category
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** Treningi i zajęcia dziecka w miesiącu: odbyte (już zakończone) i jeszcze przed nami do końca miesiąca. */
data class MonthStats(val done: Int, val left: Int, val doneMinutes: Long, val leftMinutes: Long) {
    val doneHours: Double get() = doneMinutes / 60.0
}

object ChildStats {
    /** Zajęcia, które liczymy jako treningi: sport i zajęcia dodatkowe (bez szkoły, rodziny i spraw ważnych). */
    fun isActivity(o: Occurrence) = o.event.category == Category.SPORT || o.event.category == Category.EXTRA

    /**
     * Statystyki dziecka [childId] w miesiącu zawierającym [now]. [occ] to terminy z całego miesiąca.
     * "Odbyte" = już zakończone przed [now] (dzisiejszy trening o 15:30 rano jeszcze się nie liczy).
     * Zajęcia całodniowe (np. turniej) liczą się do liczby, ale nie do godzin.
     */
    fun month(occ: List<Occurrence>, childId: Long, now: LocalDateTime): MonthStats {
        val today = now.toLocalDate()
        val from = today.withDayOfMonth(1)
        val to = today.withDayOfMonth(today.lengthOfMonth())
        val mine = occ.filter { o ->
            isActivity(o) && o.attendees.any { it.id == childId } && o.date >= from && o.date <= to
        }
        fun minutes(l: List<Occurrence>) = l.filter { !it.allDay }.sumOf { Duration.between(it.start, it.end).toMinutes() }
        val (done, left) = mine.partition { !it.end.isAfter(now) }
        return MonthStats(done.size, left.size, minutes(done), minutes(left))
    }

    /** Godziny po polsku: "2,5 h", "3 h". */
    fun hoursLabel(minutes: Long): String {
        val h = minutes / 60.0
        return if (minutes % 60 == 0L) "${minutes / 60} h" else String.format(java.util.Locale.forLanguageTag("pl"), "%.1f h", h)
    }
}
