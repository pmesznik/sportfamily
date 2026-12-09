package pl.sportfamily.app.ui.event

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import pl.sportfamily.app.data.Child
import pl.sportfamily.app.data.HiddenKind
import pl.sportfamily.app.data.HiddenLesson
import pl.sportfamily.app.domain.Lesson
import pl.sportfamily.app.ui.MainViewModel

private val WeekdayLower = listOf("poniedziałek", "wtorek", "środa", "czwartek", "piątek", "sobota", "niedziela")

/**
 * "Nie chodzę na tę lekcję": ukrywa lekcję tylko w tym dniu, co tydzień o tej godzinie, cały przedmiot
 * albo (gdy lekcja jest pierwsza lub ostatnia w dniu) przedmiot tylko na takiej lekcji. Reguła jest zapisana
 * przy dziecku, więc przeżywa odświeżanie planu z Librusa.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HideLessonDialog(lesson: Lesson, day: LocalDate, children: List<Child>, dayLessons: List<Lesson>, onDismiss: () -> Unit) {
    val vm: MainViewModel = viewModel()
    var chosen by remember { mutableStateOf(children.map { it.id }.toSet()) }
    val isLast = dayLessons.isNotEmpty() && dayLessons.maxByOrNull { it.startMinute } == lesson
    val isFirst = dayLessons.isNotEmpty() && dayLessons.minByOrNull { it.startMinute } == lesson
    val wd = WeekdayLower[day.dayOfWeek.value - 1]
    fun apply(kind: String) {
        val rules = chosen.map { id ->
            HiddenLesson(
                childId = id, kind = kind, subject = lesson.subject, number = lesson.number,
                weekday = if (kind == HiddenKind.SLOT) day.dayOfWeek.value else 0,
                day = if (kind == HiddenKind.DAY) day.toEpochDay() else 0,
            )
        }
        vm.hideLessons(rules)
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nie chodzę na tę lekcję") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${lesson.number}. ${lesson.subject}", style = MaterialTheme.typography.titleSmall)
                if (children.size > 1) {
                    Text("Dla kogo:", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        children.forEach { c ->
                            FilterChip(
                                selected = c.id in chosen,
                                onClick = { chosen = if (c.id in chosen) chosen - c.id else chosen + c.id },
                                label = { Text(c.name) },
                                modifier = Modifier.heightIn(min = 40.dp),
                            )
                        }
                    }
                }
                val enabled = chosen.isNotEmpty()
                Option("Tylko ${day.dayOfMonth}.${"%02d".format(day.monthValue)}", "ten jeden dzień", enabled) { apply(HiddenKind.DAY) }
                Option("Co tydzień: $wd, ${lesson.number}. lekcja", "${lesson.subject} tylko w tym terminie", enabled) { apply(HiddenKind.SLOT) }
                Option("Cały przedmiot na stałe", "${lesson.subject} znika z planu", enabled) { apply(HiddenKind.SUBJECT) }
                if (isLast) Option("Tylko na ostatniej lekcji dnia", "${lesson.subject} znika, gdy kończy dzień; sprawdza się na bieżąco", enabled) { apply(HiddenKind.LAST) }
                if (isFirst) Option("Tylko na pierwszej lekcji dnia", "${lesson.subject} znika, gdy zaczyna dzień; sprawdza się na bieżąco", enabled) { apply(HiddenKind.FIRST) }
                Text(
                    "Ukryte lekcje wrócisz w Więcej > Librus > Ukryte lekcje.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } },
    )
}

@Composable
private fun Option(title: String, sub: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Column(Modifier.fillMaxWidth()) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
