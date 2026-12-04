package pl.sportfamily.app.ui.school

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import pl.sportfamily.app.domain.PlannerData
import pl.sportfamily.app.librus.LibrusData
import pl.sportfamily.app.librus.LibrusGrade
import pl.sportfamily.app.librus.LibrusStore
import pl.sportfamily.app.librus.LibrusTimetable
import pl.sportfamily.app.ui.components.FilterChip
import pl.sportfamily.app.ui.components.KidDot
import pl.sportfamily.app.ui.more.LibrusChildCard
import pl.sportfamily.app.ui.more.MoreDrawer
import pl.sportfamily.app.ui.more.PasswordGateDialog
import pl.sportfamily.app.ui.more.rememberPasswordGate

/** Panel Szkoła: dane z Librusa i z kalendarza, osobno dla każdego dziecka. Całość za hasłem rodzica. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SchoolScreen(
    data: PlannerData,
    today: LocalDate,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onApplyLessons: (Long, List<LibrusTimetable.Change>) -> Unit,
    canUndo: Set<Long>,
    onUndoLessons: (Long) -> Unit,
    autoPlan: Set<Long>,
    onAutoPlan: (Long, Boolean) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val gate = rememberPasswordGate()
    PasswordGateDialog(gate)
    var unlocked by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        pl.sportfamily.app.security.AppLock.load(context)
        gate.run("Oceny i dane ze szkoły.") { unlocked = true }
    }

    var chosen by rememberSaveable { mutableLongStateOf(0L) }
    val child = data.children.firstOrNull { it.id == chosen } ?: data.children.firstOrNull()
    // Rośnie po pobraniu lub wylogowaniu, żeby ponownie odczytać zaszyfrowany plik.
    var version by remember { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf<LibrusGrade?>(null) }

    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        TextButton(onClick = onBack) { Text("Wróć") }
        Text("Szkoła", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(bottom = 8.dp))

        if (!unlocked) {
            Text("Dane ze szkoły są chronione hasłem rodzica.", Modifier.padding(vertical = 8.dp))
            Button(onClick = { gate.run("Oceny i dane ze szkoły.") { unlocked = true } }) { Text("Odblokuj") }
            return@Column
        }
        if (child == null) {
            Text("Najpierw dodaj dziecko w zakładce Rodzina.")
            return@Column
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            data.children.forEach { c ->
                FilterChip(
                    selected = c.id == child.id,
                    onClick = { chosen = c.id },
                    label = {
                        androidx.compose.foundation.layout.Row(
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) { KidDot(c, 22.dp); Text(c.name) }
                    },
                    modifier = Modifier.heightIn(min = 44.dp),
                )
            }
        }

        val account = remember(child.id, version) { LibrusStore.load(context, child.id) }
        val school = account?.data ?: LibrusData()
        // Osobny stan szuflad i przełączników dla każdego dziecka.
        androidx.compose.runtime.key(child.id) {
            if (account == null) {
                Text("Zaloguj konto Librusa, aby zobaczyć oceny, frekwencję i terminy.", Modifier.padding(top = 10.dp))
                LibrusChildCard(child, onChanged = { version++ })
                // Terminy wpisane ręcznie do kalendarza pokazujemy także bez Librusa.
                MoreDrawer("Ten tydzień", "Kartkówki, dni wolne i wyjścia z kalendarza", startOpen = true) {
                    WeekSection(data, school, child.id, today)
                }
            } else {
                Text(
                    "Pobrano ${account.fetchedAt}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
                SchoolSections(data, school, child.id, today, onGrade = { detail = it }, onApplyLessons = { onApplyLessons(child.id, it) },
                    canUndo = child.id in canUndo, onUndoLessons = { onUndoLessons(child.id) },
                    autoPlan = child.id in autoPlan, onAutoPlan = { onAutoPlan(child.id, it) })
                MoreDrawer("Konto Librusa", "Odświeżanie i wylogowanie", startOpen = true) {
                    LibrusChildCard(child, onChanged = { version++ })
                }
                if (school.unavailable.isNotEmpty()) {
                    Text(
                        "Librus nie udostępnił: ${school.unavailable.joinToString(", ")}.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        }
    }
    detail?.let { GradeDialog(it) { detail = null } }
}
