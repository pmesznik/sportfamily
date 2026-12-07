package pl.sportfamily.app.librus

import kotlinx.coroutines.flow.MutableStateFlow
import pl.sportfamily.app.domain.Lesson
import java.time.LocalDate

/**
 * Jednorazowe odwołania i zastępstwa z Librusa, przypięte do konkretnego dnia i numeru lekcji.
 * To nakładka tylko do wyświetlania: nigdy nie trafia do stałych bloków "Szkoła" ani do planu stałego.
 */
object LibrusChanges {
    /** Zmiany z ostatniego pobrania, wg dziecka. Ustawia [MainViewModel] po wczytaniu kont. */
    val state = MutableStateFlow<Map<Long, List<LibrusLessonChange>>>(emptyMap())

    /**
     * Zmiana dla każdej lekcji dnia [day] (klucz: numer lekcji, wartość: [LibrusLessonChange.CANCELLED] albo
     * [LibrusLessonChange.SUBSTITUTION]) dla wskazanych dzieci. Gdy dzieci różnią się, odwołanie wygrywa
     * tylko wtedy, gdy dotyczy wszystkich dzieci mających tę lekcję; inaczej pokazujemy zastępstwo
     * albo nic (żeby nie przekreślić lekcji, która dla drugiego dziecka się odbywa).
     */
    fun forDay(all: Map<Long, List<LibrusLessonChange>>, kids: Collection<Long>, day: LocalDate, lessons: List<Lesson>): Map<Int, String> {
        val iso = day.toString()
        val numbers = lessons.map { it.number }.toSet()
        val perKid = kids.mapNotNull { all[it] }.map { list -> list.filter { it.date == iso && it.number in numbers }.associate { it.number to it.kind } }
        val withData = perKid.size
        if (withData == 0) return emptyMap()
        val out = HashMap<Int, String>()
        for (n in numbers) {
            val kinds = perKid.mapNotNull { it[n] }
            if (kinds.isEmpty()) continue
            out[n] = when {
                kinds.size == withData && kinds.all { it == LibrusLessonChange.CANCELLED } -> LibrusLessonChange.CANCELLED
                LibrusLessonChange.SUBSTITUTION in kinds -> LibrusLessonChange.SUBSTITUTION
                else -> continue
            }
        }
        return out
    }

    fun label(kind: String): String = if (kind == LibrusLessonChange.CANCELLED) "odwołane" else "zastępstwo"
}
