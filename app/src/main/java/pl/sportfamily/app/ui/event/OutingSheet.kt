package pl.sportfamily.app.ui.event

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import pl.sportfamily.app.data.Child
import pl.sportfamily.app.data.EventEntity
import pl.sportfamily.app.domain.Lesson
import pl.sportfamily.app.domain.SchoolTasks
import pl.sportfamily.app.ui.components.KidDot
import pl.sportfamily.app.ui.longLabel
import pl.sportfamily.app.ui.minutesLabel
import pl.sportfamily.app.ui.theme.Sf
import java.time.LocalDate

/**
 * Arkusz "Wyjście w czasie lekcji": kto idzie, dokąd, które lekcje odpadają (od-do) i godziny.
 * Lekcje bierze z planu wybranych dzieci; bez planu zostają same godziny.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OutingSheet(
    day: LocalDate,
    children: List<Child>,
    lessonsFor: (Set<Long>) -> List<Lesson>,
    onDismiss: () -> Unit,
    onSave: (EventEntity, List<Long>) -> Unit,
) {
    var kids by remember { mutableStateOf(if (children.size == 1) setOf(children.first().id) else emptySet<Long>()) }
    var place by remember { mutableStateOf("") }
    var from by remember { mutableStateOf<Int?>(null) }
    var to by remember { mutableStateOf<Int?>(null) }
    var start by remember { mutableStateOf(9 * 60) }
    var end by remember { mutableStateOf(12 * 60) }
    val lessons = remember(kids) { lessonsFor(kids) }
    val sf = Sf.colors

    fun applyRange(a: Int, b: Int) {
        from = a; to = b
        lessons.firstOrNull { it.number == a }?.let { start = it.startMinute }
        lessons.firstOrNull { it.number == b }?.let { end = it.endMinute }
    }
    fun tap(n: Int) {
        val f = from; val t = to
        if (f == null || t == null || f != t) applyRange(n, n) else applyRange(minOf(f, n), maxOf(f, n))
    }
    val chosen = if (from != null && to != null) lessons.filter { it.number in from!!..to!! } else emptyList()
    val valid = kids.isNotEmpty() && end > start

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Wyjście w czasie lekcji", style = MaterialTheme.typography.headlineSmall)
            Text(day.longLabel(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Text("Kto idzie", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                children.forEach { c ->
                    FilterChip(
                        selected = c.id in kids,
                        onClick = { kids = if (c.id in kids) kids - c.id else kids + c.id; from = null; to = null },
                        label = { Text(c.name) }, leadingIcon = { KidDot(c, 20.dp) },
                        modifier = Modifier.heightIn(min = 40.dp),
                    )
                }
            }

            OutlinedTextField(
                place, { place = it }, label = { Text("Dokąd") }, placeholder = { Text("np. Kino Helios") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Kino", "Teatr", "Muzeum", "Wycieczka").forEach { s ->
                    FilterChip(selected = place == s, onClick = { place = s }, label = { Text(s) }, modifier = Modifier.heightIn(min = 40.dp))
                }
            }

            Text("Które lekcje odpadają", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
            if (lessons.isEmpty()) {
                Text(
                    if (kids.isEmpty()) "Wybierz dziecko, pokażę jego lekcje." else "Brak planu lekcji na ten dzień. Ustaw godziny poniżej.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    lessons.forEach { l ->
                        FilterChip(
                            selected = l in chosen, onClick = { tap(l.number) },
                            label = { Text("${l.number}. ${l.subject.take(10)}") },
                            modifier = Modifier.heightIn(min = 40.dp),
                        )
                    }
                }
                Text(
                    if (chosen.isEmpty()) "Stuknij pierwszą i ostatnią lekcję, która odpada."
                    else "Bez lekcji ${SchoolTasks.numbersLabel(chosen.map { it.number }.toSet())}: ${minutesLabel(chosen.first().startMinute)}-${minutesLabel(chosen.last().endMinute)}",
                    style = MaterialTheme.typography.bodySmall, color = if (chosen.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else sf.school.onContainer,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                TimeStepper("Wychodzą", start, Modifier.weight(1f)) { start = it.coerceIn(0, 24 * 60 - 5) }
                TimeStepper("Wracają", end, Modifier.weight(1f)) { end = it.coerceIn(0, 24 * 60 - 1) }
            }
            if (end <= start) Text("Powrót musi być po wyjściu", color = sf.error.main, style = MaterialTheme.typography.bodySmall)

            Button(
                onClick = { onSave(SchoolTasks.newOuting(place, day, start, end, ""), kids.toList()) },
                enabled = valid, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(top = 8.dp),
            ) { Text("Dodaj do kalendarza") }
        }
    }
}

@Composable
private fun TimeStepper(label: String, minute: Int, modifier: Modifier, onChange: (Int) -> Unit) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(minutesLabel(minute), style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { onChange(minute - 5) }, modifier = Modifier.heightIn(min = 40.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)) { Text("-5") }
            OutlinedButton(onClick = { onChange(minute + 5) }, modifier = Modifier.heightIn(min = 40.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)) { Text("+5") }
        }
    }
}
