package pl.sportfamily.app.ui.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.io.IOException
import java.security.GeneralSecurityException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch
import pl.sportfamily.app.data.Child
import pl.sportfamily.app.librus.LibrusAccount
import pl.sportfamily.app.librus.LibrusClient
import pl.sportfamily.app.librus.LibrusException
import pl.sportfamily.app.librus.LibrusStore
import pl.sportfamily.app.ui.components.SfCard

/** Konta Librusa: osobne dla każdego dziecka. Dane ogląda się w panelu Szkoła. */
@Composable
fun LibrusSection(children: List<Child>, gate: PasswordGate, onOpenSchool: () -> Unit) {
    var unlocked by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Button(onClick = onOpenSchool, modifier = Modifier.padding(top = 6.dp)) { Text("Otwórz panel Szkoła") }
        LibrusBackgroundCard()
        HiddenLessonsCard(children)
        if (!unlocked) {
            OutlinedButton(
                onClick = { gate.run("Konta Librusa.") { unlocked = true } },
                modifier = Modifier.padding(top = 6.dp),
            ) { Text("Pokaż konta") }
        } else if (children.isEmpty()) {
            Text("Najpierw dodaj dziecko w zakładce Rodzina.", Modifier.padding(top = 8.dp))
        } else {
            children.forEach { LibrusChildCard(it) }
        }
    }
}
@Composable
internal fun LibrusChildCard(child: Child, onChanged: () -> Unit = {}) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val vm: pl.sportfamily.app.ui.MainViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    var account by remember(child.id) { mutableStateOf(LibrusStore.load(context, child.id)) }
    // Celowo remember, nie rememberSaveable: hasło nie trafia do zapisanego stanu ekranu.
    var login by remember(child.id) { mutableStateOf("") }
    var password by remember(child.id) { mutableStateOf("") }
    var busy by remember(child.id) { mutableStateOf(false) }
    var error by remember(child.id) { mutableStateOf<String?>(null) }

    fun fetch(user: String, pass: String) {
        busy = true
        error = null
        scope.launch {
            try {
                val data = LibrusClient.fetch(user, pass)
                val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
                val fresh = LibrusAccount(user, pass, now, data)
                LibrusStore.save(context, child.id, fresh)
                vm.onLibrusFetched(child, account?.data, data)
                account = fresh
                password = ""
                onChanged()
            } catch (e: LibrusException) {
                error = e.message
            } catch (e: IOException) {
                error = "Brak połączenia z Librusem. Sprawdź internet i spróbuj ponownie."
            } catch (e: GeneralSecurityException) {
                error = "Nie udało się bezpiecznie zapisać danych na tym telefonie."
            } finally {
                busy = false
            }
        }
    }

    SfCard(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text(child.name, style = MaterialTheme.typography.titleMedium)
        val a = account
        if (a == null) {
            OutlinedTextField(login, { login = it }, label = { Text("Login Synergii") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                password, { password = it }, label = { Text("Hasło") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            Button(
                onClick = { fetch(login.trim(), password) },
                enabled = !busy && login.isNotBlank() && password.isNotEmpty(),
                modifier = Modifier.padding(top = 8.dp),
            ) { Text(if (busy) "Pobieram..." else "Zaloguj i pobierz dane") }
        } else {
            Text("Pobrano ${a.fetchedAt}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val off = vm.planAutoOff.collectAsState().value
            val canUndo = vm.planUndo.collectAsState().value
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Plan lekcji z Librusa w kalendarzu")
                    Text(
                        "Plan, zadania i terminy trafiają do kalendarza same, także w nowym roku szkolnym. Zmiana planu wchodzi, gdy widać ją w dwóch pobraniach.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = child.id !in off, onCheckedChange = { vm.setPlanAuto(child.id, it) })
            }
            if (child.id in canUndo) TextButton(onClick = { vm.undoLessons(child.id) }) { Text("Cofnij ostatnią zmianę planu") }
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { fetch(a.login, a.password) }, enabled = !busy) { Text(if (busy) "Pobieram..." else "Odśwież") }
                TextButton(
                    onClick = { LibrusStore.delete(context, child.id); account = null; login = ""; error = null; onChanged() },
                    enabled = !busy,
                ) { Text("Wyloguj i usuń dane") }
            }
        }
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/** Sprawdzanie Librusa w tle: włącznik i wybór, czy nowości dodawać same, czy pytać. */
@Composable
private fun LibrusBackgroundCard() {
    val context = LocalContext.current.applicationContext
    var enabled by remember { mutableStateOf(pl.sportfamily.app.librus.LibrusBackground.enabled(context)) }
    var auto by remember { mutableStateOf(pl.sportfamily.app.librus.LibrusBackground.auto(context)) }
    SfCard(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Sprawdzaj Librusa w tle")
                Text(
                    "Co godzinę od 6:00 do 16:00, a od 16:00 do 6:00 co 3 godziny, także przy zamkniętej aplikacji. Nowe sprawdziany, zadania, terminy i oceny pokażą się w powiadomieniu.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = enabled, onCheckedChange = { enabled = it; pl.sportfamily.app.librus.LibrusBackground.setEnabled(context, it) })
        }
        if (enabled) Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Dodawaj do kalendarza same")
                Text(
                    if (auto) "Nowe wpisy trafiają do kalendarza bez pytania." else "Najpierw zapytam w aplikacji, czy dodać.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = auto, onCheckedChange = { auto = it; pl.sportfamily.app.librus.LibrusBackground.setAuto(context, it) })
        }
    }
}

/** Lekcje, na które dziecko nie chodzi, z przyciskiem Przywróć. */
@Composable
private fun HiddenLessonsCard(children: List<Child>) {
    val vm: pl.sportfamily.app.ui.MainViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val data by vm.data.collectAsState()
    val rules = data?.hiddenLessons.orEmpty()
    SfCard(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text("Ukryte lekcje", style = MaterialTheme.typography.titleMedium)
        if (rules.isEmpty()) {
            Text(
                "Jeśli dziecko nie chodzi na jakąś lekcję, przytrzymaj ją w planie (Dzisiaj albo karta Szkoła w kalendarzu) i wybierz \"Nie chodzę na tę lekcję\".",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            children.forEach { c ->
                val mine = rules.filter { it.childId == c.id }
                if (mine.isNotEmpty()) {
                    Text(c.name, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                    mine.forEach { r ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(pl.sportfamily.app.domain.HiddenLessons.describe(r), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = { vm.restoreLesson(r.id) }) { Text("Przywróć") }
                        }
                    }
                }
            }
        }
    }
}
