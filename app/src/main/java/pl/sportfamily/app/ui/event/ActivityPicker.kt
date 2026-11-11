package pl.sportfamily.app.ui.event

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pl.sportfamily.app.data.Category
import pl.sportfamily.app.ui.components.ActivityIcon
import pl.sportfamily.app.ui.components.PickerGroup
import pl.sportfamily.app.ui.components.pickerGroups
import pl.sportfamily.app.ui.theme.Sf

/** Okno wyboru zajęć z ikonami (z wyszukiwarką). Wybór ustawia nazwę i, jeśli trzeba, rodzaj wydarzenia. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActivityPickerDialog(category: Category, autoAvailable: Boolean = false, onAuto: () -> Unit = {}, onDismiss: () -> Unit, onPick: (ActivityIcon, PickerGroup) -> Unit) {
    var query by remember { mutableStateOf("") }
    val groups = remember(category) { pickerGroups(category) }
    val q = query.trim().lowercase()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Wybierz ikonę zajęć") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, label = { Text("Szukaj, np. szachy") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
                    var any = false
                    groups.forEach { g ->
                        val icons = if (q.isEmpty()) g.icons else g.icons.filter { ic -> q in ic.name.lowercase() || ic.keywords.any { q in it } }
                        if (icons.isEmpty()) return@forEach
                        any = true
                        Text(g.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            icons.forEach { ic ->
                                Column(
                                    Modifier.width(76.dp).clickable { onPick(ic, g) }.padding(vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(Modifier.size(32.dp)) {
                                        Icon(ic.line, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.matchParentSize())
                                        Icon(ic.dot, null, tint = Sf.colors.accent, modifier = Modifier.matchParentSize())
                                    }
                                    Text(ic.name, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                    if (!any) Text("Nic nie pasuje. Wpisz własną nazwę w polu Nazwa.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Zamknij") } },
        dismissButton = if (autoAvailable) ({ TextButton(onClick = onAuto) { Text("Dobierz po nazwie") } }) else null,
    )
}
