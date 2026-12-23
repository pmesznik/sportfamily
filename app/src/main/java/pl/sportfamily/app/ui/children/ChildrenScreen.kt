package pl.sportfamily.app.ui.children

import pl.sportfamily.app.ui.components.SfIcon

import pl.sportfamily.app.ui.components.AppIcons

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.Child
import pl.sportfamily.app.ui.components.appear
import pl.sportfamily.app.data.asMember
import pl.sportfamily.app.data.SchoolKind
import pl.sportfamily.app.domain.Planner
import pl.sportfamily.app.domain.PlannerData
import pl.sportfamily.app.ui.components.EmptyState
import pl.sportfamily.app.ui.components.KidDot
import pl.sportfamily.app.ui.components.SfCard
import pl.sportfamily.app.ui.components.ToneChip
import pl.sportfamily.app.ui.components.eventIcon
import pl.sportfamily.app.ui.hm
import pl.sportfamily.app.ui.relativeLabel
import pl.sportfamily.app.ui.theme.ChildPalette
import pl.sportfamily.app.ui.theme.Sf
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChildrenScreen(
    data: PlannerData,
    now: LocalDateTime,
    contentPadding: PaddingValues,
    editRequest: Child?,
    onEditRequestHandled: () -> Unit,
    onSavePerson: (pl.sportfamily.app.data.Person) -> Unit = {},
    onSave: (Child) -> Unit,
    onDelete: (Child) -> Unit,
    onOpenSchool: () -> Unit = {},
) {
    val today = now.toLocalDate()
    var editing by remember { mutableStateOf<Child?>(null) }
    var editingPerson by remember { mutableStateOf<pl.sportfamily.app.data.Person?>(null) }
    if (editRequest != null) { editing = editRequest; onEditRequestHandled() }
    val monthStart = today.withDayOfMonth(1)
    val monthEnd = today.withDayOfMonth(today.lengthOfMonth())
    // Okres statystyk czynności: ten miesiąc, ten rok albo od początku (od najstarszego wydarzenia).
    var period by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
    val periodStart = when (period) {
        0 -> monthStart
        1 -> today.withDayOfYear(1)
        else -> data.events.minOfOrNull { it.startDay }?.let { LocalDate.ofEpochDay(it) } ?: monthStart
    }
    val occ = remember(data, today, periodStart) { Planner.occurrences(data, minOf(monthStart, periodStart), maxOf(monthEnd, today.plusDays(30))) }

    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = contentPadding.calculateTopPadding() + 8.dp, bottom = contentPadding.calculateBottomPadding() + 96.dp)) {
        item { Text("Rodzina", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(vertical = 8.dp)) }
        if (data.children.isNotEmpty()) item {
            Button(onClick = onOpenSchool, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).heightIn(min = 48.dp)) { Text("Szkoła: oceny i terminy") }
        }
        item {
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                listOf("Ten miesiąc", "Ten rok", "Od początku").forEachIndexed { i, label ->
                    pl.sportfamily.app.ui.components.FilterChip(selected = period == i, onClick = { period = i }, label = { Text(label) }, modifier = Modifier.heightIn(min = 40.dp))
                }
            }
        }
        if (data.children.isEmpty()) {
            item {
                EmptyState(AppIcons.tabDzieci, "Brak dzieci", "Dodaj dziecko i wybierz mu kolor. Ten kolor zobaczysz w kalendarzu, na osi dnia i na widgetach.") {
                    Button(onClick = { editing = Child(name = "", colorArgb = ChildPalette.first()) }) { Text("Dodaj dziecko") }
                }
            }
        }
        items(data.children + data.family.map { it.asMember() }, key = { it.id }) { c ->
            val mine = occ.filter { o -> o.attendees.any { it.id == c.id } }
            val stats = pl.sportfamily.app.domain.ChildStats.month(occ, c.id, now)
            val nextSport = mine.firstOrNull { it.start.isAfter(now) && it.event.category != Category.SCHOOL }
            val nextSchool = mine.firstOrNull { it.start.isAfter(now) && it.event.category == Category.SCHOOL && !pl.sportfamily.app.domain.ReminderPlanner.isLessons(it) }
            SfCard(Modifier.fillMaxWidth().padding(bottom = 12.dp).appear(data.children.indexOfFirst { it.id == c.id }.takeIf { it >= 0 } ?: (data.children.size + data.family.indexOfFirst { -it.id == c.id })), onClick = { if (c.id > 0) editing = c else editingPerson = data.family.firstOrNull { it.id == -c.id } }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KidDot(c, 52.dp)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(c.name, style = MaterialTheme.typography.headlineSmall)
                        if (c.id < 0) Text("Dorosły. Stuknij, żeby zmienić imię, telefon i kolor.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else if (c.note.isNotBlank()) Text(c.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                // Treningi i godziny pokazujemy tylko tym, którzy w nich uczestniczą (rodzic bez treningów ich nie widzi).
                if (c.id > 0 || stats.done > 0) {
                    Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Stat("${pl.sportfamily.app.ui.components.animatedInt(stats.done)}", "odbytych treningów i zajęć w tym miesiącu", Modifier.weight(1f))
                        Stat(pl.sportfamily.app.domain.ChildStats.hoursLabel(stats.doneMinutes), "aktywności", Modifier.weight(1f))
                    }
                }
                if (c.id > 0 || stats.left > 0) Text(
                    if (stats.left > 0) "Do końca miesiąca jeszcze ${stats.left} (${pl.sportfamily.app.domain.ChildStats.hoursLabel(stats.leftMinutes)})"
                    else "Do końca miesiąca nic więcej nie zaplanowano",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                // Czynności rozpoznane w wydarzeniach: pokazujemy tylko te, które się odbyły (bez zer).
                val acts = remember(occ, c.id, periodStart, today, now.hour, now.minute) { pl.sportfamily.app.domain.FamilyStats.forMember(occ, c.id, periodStart, today, now) }
                if (acts.isEmpty) {
                    Text("Brak odbytych czynności w tym okresie.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
                } else {
                    FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        acts.counts.entries.sortedByDescending { it.value }.forEach { (k, n) ->
                            ToneChip("${k.label}: ${pl.sportfamily.app.ui.components.animatedInt(n)}", Sf.colors.neutral)
                        }
                        if (acts.drops > 0) ToneChip("Zawiezienia: ${pl.sportfamily.app.ui.components.animatedInt(acts.drops)}", Sf.colors.important)
                        if (acts.pickups > 0) ToneChip("Odbiory: ${pl.sportfamily.app.ui.components.animatedInt(acts.pickups)}", Sf.colors.important)
                    }
                }
                if (nextSport != null || nextSchool != null) {
                    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOfNotNull(nextSport, nextSchool).forEach { o ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                pl.sportfamily.app.ui.components.EventIcon(o.event, Sf.colors.of(o.event.category).main, Modifier.size(20.dp))
                                Text(o.event.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 10.dp).weight(1f))
                                ToneChip("${o.date.relativeLabel(today)} ${o.start.hm()}", Sf.colors.neutral)
                            }
                        }
                    }
                }
            }
        }
        item {
            androidx.compose.foundation.layout.Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedButton(
                    onClick = { editing = Child(name = "", colorArgb = ChildPalette[data.children.size % ChildPalette.size]) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Dodaj dziecko") }
                androidx.compose.material3.OutlinedButton(onClick = { editingPerson = pl.sportfamily.app.data.Person(name = "", colorArgb = ChildPalette[data.family.size % ChildPalette.size]) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Dodaj domownika") }
            }
        }
    }

    editingPerson?.let { p -> pl.sportfamily.app.ui.more.PersonDialog(p, { onSavePerson(it); editingPerson = null }, { editingPerson = null }) }
    editing?.let { c ->
        ChildDialog(
            initial = c,
            onDismiss = { editing = null },
            onSave = { onSave(it); editing = null },
            onDelete = if (c.id != 0L) ({ onDelete(c); editing = null }) else null,
            nextOrder = data.children.size,
        )
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp)) {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChildDialog(initial: Child, onDismiss: () -> Unit, onSave: (Child) -> Unit, onDelete: (() -> Unit)?, nextOrder: Int) {
    var name by remember { mutableStateOf(initial.name) }
    var note by remember { mutableStateOf(initial.note) }
    var color by remember { mutableIntStateOf(initial.colorArgb) }
    var confirmDelete by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "Nowe dziecko" else "Edytuj dziecko") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text("Imię") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(note, { note = it }, label = { Text("Klasa lub opis") }, placeholder = { Text("np. 11 lat, klasa 5a") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                Text("Kolor", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChildPalette.forEachIndexed { i, argb ->
                        val sel = argb == color
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .then(if (sel) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                .clickable { color = argb }
                                .semantics { contentDescription = "Kolor ${i + 1}" + if (sel) ", wybrany" else "" },
                            contentAlignment = Alignment.Center,
                        ) { if (sel) SfIcon(AppIcons.zaznaczone, null, tint = Color.White) }
                    }
                }
                if (onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }, modifier = Modifier.padding(top = 12.dp)) { Text("Usuń dziecko", color = Sf.colors.error.main) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                onSave(initial.copy(name = name.trim(), note = note.trim(), colorArgb = color, sortOrder = if (initial.id == 0L) nextOrder else initial.sortOrder))
            }) { Text("Zapisz") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } },
    )
    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Usunąć ${initial.name}?") },
            text = { Text("Dziecko zniknie z wydarzeń. Same wydarzenia zostaną.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Usuń", color = Sf.colors.error.main) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Anuluj") } },
        )
    }
}
