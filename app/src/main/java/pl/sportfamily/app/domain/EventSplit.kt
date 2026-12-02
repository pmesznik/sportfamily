package pl.sportfamily.app.domain

import pl.sportfamily.app.data.EventEntity

/** Rozdzielanie zajęcia trwającego kilka dni na osobne zajęcia, po jednym na każdy dzień. */
object EventSplit {
    /** Koniec dnia dla zajęć z godziną (23:59). */
    const val END_OF_DAY = 23 * 60 + 59

    fun canSplit(e: EventEntity) = e.repeatDays == 0 && e.endDay > e.startDay

    /**
     * Zwraca zajęcia, po jednym na dzień od [EventEntity.startDay] do [EventEntity.endDay]:
     * pierwszy dzień od godziny startu do końca dnia, ostatni od początku dnia do godziny końca, środkowe całodniowe.
     * Zajęcia całodniowe dzielą się na całodniowe. Nowe zajęcia mają id 0 i nie mają znacznika importu.
     */
    fun split(e: EventEntity): List<EventEntity> {
        if (!canSplit(e)) return listOf(e)
        val days = (e.startDay..e.endDay).toList()
        return days.mapIndexed { i, day ->
            val first = i == 0
            val last = i == days.lastIndex
            val whole = e.allDay || (!first && !last)
            e.copy(
                id = 0, startDay = day, endDay = day, importTag = null,
                allDay = whole,
                startMinute = if (whole) 0 else if (first) e.startMinute else 0,
                endMinute = if (whole) 0 else if (last) e.endMinute else END_OF_DAY,
            )
        }
    }
}
