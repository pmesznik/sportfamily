package pl.sportfamily.app.ui.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import pl.sportfamily.app.librus.LibrusParser
import pl.sportfamily.app.librus.LibrusStore
import pl.sportfamily.app.ui.components.SfCard

/** Oceny z Librusa: osobne konto dla każdego dziecka, pobieranie tylko na żądanie. Podgląd za hasłem rodzica. */
@Composable
fun LibrusSection(children: List<Child>, gate: PasswordGate) {
    var unlocked by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        if (!unlocked) {
            OutlinedButton(
                onClick = { gate.run("Konta Librusa i oceny.") { unlocked = true } },
                modifier = Modifier.padding(top = 6.dp),
            ) { Text("Pokaż konta i oceny") }
        } else if (children.isEmpty()) {
            Text("Najpierw dodaj dziecko w zakładce Dzieci.", Modifier.padding(top = 8.dp))
        } else {
            children.forEach { LibrusChildCard(it) }
        }
    }
}

@Composable
private fun LibrusChildCard(child: Child) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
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
                val grades = LibrusClient.fetchGrades(user, pass)
                val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
                val fresh = LibrusAccount(user, pass, now, grades)
                LibrusStore.save(context, child.id, fresh)
                account = fresh
                password = ""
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
            ) { Text(if (busy) "Pobieram..." else "Zaloguj i pobierz oceny") }
        } else {
            Text("Pobrano ${a.fetchedAt}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (a.grades.isEmpty()) Text("Brak ocen.", Modifier.padding(top = 8.dp))
            LibrusParser.bySubject(a.grades).forEach { (subject, grades) ->
                Text(subject, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(top = 10.dp))
                grades.forEach { g ->
                    val details = listOf(g.kind, g.category, g.date).filter { it.isNotBlank() }.joinToString(", ")
                    Text("${g.grade}   $details", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { fetch(a.login, a.password) }, enabled = !busy) { Text(if (busy) "Pobieram..." else "Odśwież") }
                TextButton(
                    onClick = { LibrusStore.delete(context, child.id); account = null; login = ""; error = null },
                    enabled = !busy,
                ) { Text("Wyloguj i usuń dane") }
            }
        }
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
