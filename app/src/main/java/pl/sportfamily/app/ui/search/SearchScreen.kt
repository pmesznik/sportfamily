package pl.sportfamily.app.ui.search

import androidx.compose.material.icons.rounded.Search
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import pl.sportfamily.app.domain.EventSearch
import pl.sportfamily.app.domain.Occurrence
import pl.sportfamily.app.domain.PlannerData
import pl.sportfamily.app.domain.SearchFilter
import pl.sportfamily.app.domain.SearchWhen
import pl.sportfamily.app.ui.calendar.AgendaCard
import pl.sportfamily.app.ui.components.AppIcons
import pl.sportfamily.app.ui.components.FilterChip
import pl.sportfamily.app.ui.components.KidDot
import pl.sportfamily.app.ui.components.SfIcon
import pl.sportfamily.app.ui.components.categoryLabel
import pl.sportfamily.app.ui.components.schoolKindLabel
import pl.sportfamily.app.ui.longLabel
import java.time.LocalDate

/** Wyszukiwanie zajęć, kartkówek, sprawdzianów i innych wydarzeń z filtrami rodzaju, czasu i dziecka. */
@Composable
fun SearchScreen(
    data: PlannerData,
    today: LocalDate,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onOpen: (Occurrence) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(SearchFilter.ALL) }
    var whenMode by rememberSaveable { mutableStateOf(SearchWhen.UPCOMING) }
    var kids by rememberSaveable { mutableStateOf(setOf<Long>()) }
    val focus = remember { FocusRequester() }

    // Do wyszukiwania dodajemy rodzaj wydarzenia, żeby "kartkówka" znajdowała też wpisy o nazwie samego przedmiotu.
    val extra: (pl.sportfamily.app.data.EventEntity) -> String = { e ->
        categoryLabel(e.category) + " " + (e.schoolKind?.let { schoolKindLabel(it) } ?: "") +
            (if (e.schoolKind == pl.sportfamily.app.data.SchoolKind.TEST) " klasówka" else "")
    }
    val hits = remember(data, today, query, filter, whenMode, kids) {
        EventSearch.search(data, today, query, filter, whenMode, extra, kids)
    }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 32.dp,
        ),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                IconButton(onClick = onBack) { SfIcon(AppIcons.poprzedni, "Wróć") }
                Text("Szukaj", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 4.dp))
            }
        }
        item {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                label = { Text("Nazwa, miejsce, dziecko, np. matematyka") },
                singleLine = true,
                leadingIcon = { SfIcon(androidx.compose.material.icons.Icons.Rounded.Search, null) },
                trailingIcon = if (query.isNotEmpty()) ({ IconButton(onClick = { query = "" }) { SfIcon(AppIcons.zamknij, "Wyczyść") } }) else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        item {
            Text("Co", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SearchFilter.entries.toList(), key = { it.name }) { f ->
                    FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) }, modifier = Modifier.heightIn(min = 40.dp))
                }
            }
        }
        item {
            Text("Kiedy", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchWhen.entries.forEach { w ->
                    FilterChip(selected = whenMode == w, onClick = { whenMode = w }, label = { Text(w.label) }, modifier = Modifier.heightIn(min = 40.dp))
                }
            }
        }
        if (data.children.size > 1) item {
            Text("Dziecko", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(data.children, key = { "c${it.id}" }) { c ->
                    val on = c.id in kids
                    FilterChip(
                        selected = on, onClick = { kids = if (on) kids - c.id else kids + c.id },
                        label = { Text(c.name) }, leadingIcon = { KidDot(c, 20.dp) }, modifier = Modifier.heightIn(min = 40.dp),
                    )
                }
            }
        }
        item {
            Text(
                if (hits.isEmpty()) "Nic nie znaleziono. Zmień słowa, rodzaj albo czas (Wszystkie szuka rok wstecz i rok w przód)."
                else "Znaleziono: ${hits.size}" + (if (hits.any { it.repeating }) ". Zajęcia powtarzane pokazują jeden termin." else ""),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
            )
        }
        items(hits, key = { "${it.occurrence.key}" }) { h ->
            val o = h.occurrence
            Column(Modifier.fillMaxWidth()) {
                Text(
                    o.date.longLabel() + (if (h.repeating) " · powtarza się" else ""),
                    style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
                )
                AgendaCard(o, o.date, false, onClick = { onOpen(o) })
            }
        }
    }
}
