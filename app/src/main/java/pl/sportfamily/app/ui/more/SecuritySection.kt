package pl.sportfamily.app.ui.more

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.sportfamily.app.backup.DataTools
import pl.sportfamily.app.backup.ImportResult
import pl.sportfamily.app.security.AppLock
import pl.sportfamily.app.security.Crypto
import pl.sportfamily.app.ui.components.AppIcons
import pl.sportfamily.app.ui.components.SectionHeader
import pl.sportfamily.app.ui.components.SfCard
import pl.sportfamily.app.ui.components.SfIcon
import pl.sportfamily.app.ui.theme.Sf

/** Prośba o hasło przed chronioną operacją. */
class GateRequest(val reason: String, val action: (String) -> Unit)

/**
 * Brama hasła rodzica: [run] wykonuje operację od razu, gdy aplikacja jest odblokowana,
 * a w przeciwnym razie pokazuje okno hasła (albo ustawienia hasła, gdy jeszcze go nie ma).
 */
class PasswordGate {
    var request by mutableStateOf<GateRequest?>(null)

    fun run(reason: String, action: (password: String) -> Unit) {
        val pw = AppLock.currentPassword()
        if (pw != null) action(pw) else request = GateRequest(reason, action)
    }
}

@Composable
fun rememberPasswordGate(): PasswordGate {
    val context = LocalContext.current
    LaunchedEffect(Unit) { AppLock.load(context) }
    return remember { PasswordGate() }
}

/** Okna bramy: podanie hasła albo ustawienie pierwszego hasła. */
@Composable
fun PasswordGateDialog(gate: PasswordGate) {
    val req = gate.request ?: return
    val has by AppLock.hasPassword.collectAsState()
    val context = LocalContext.current
    val activity = context as? androidx.fragment.app.FragmentActivity
    // Odcisk palca próbujemy raz na każdą prośbę; "Użyj PIN-u" pokazuje okno PIN-u.
    var pinFallback by remember(req) { mutableStateOf(false) }
    val useBio = has && !pinFallback && activity != null && AppLock.biometricEnabled(context) && pl.sportfamily.app.security.Biometric.available(context)
    if (useBio) {
        LaunchedEffect(req) {
            pl.sportfamily.app.security.Biometric.prompt(activity!!, req.reason,
                onSuccess = {
                    val pin = AppLock.unlockWithBiometric(context)
                    if (pin != null) { gate.request = null; req.action(pin) } else pinFallback = true
                },
                onFallback = { pinFallback = true },
                onCancel = { gate.request = null },
            )
        }
        return
    }
    if (has) {
        EnterPasswordDialog(
            title = "Podaj PIN rodzica",
            text = req.reason,
            onDismiss = { gate.request = null },
            onOk = { pw -> gate.request = null; req.action(pw) },
        )
    } else {
        SetPasswordDialog(
            title = "Ustaw PIN rodzica",
            text = "${req.reason}\n\nTa operacja jest chroniona PIN-em. Ustaw go teraz: będzie potrzebny do zerowania, eksportu i importu danych.",
            onDismiss = { gate.request = null },
            onSet = { pw -> gate.request = null; req.action(pw) },
        )
    }
}

@Composable
private fun PasswordField(value: String, label: String, newPin: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, { v -> onChange(v.filter { it.isDigit() }.take(12)) }, label = { Text(label) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        // Menedżer haseł (np. Google) może zaproponować zapisanie PIN-u i potem go wpisać.
        modifier = Modifier.fillMaxWidth().semantics {
            contentType = if (newPin) androidx.compose.ui.autofill.ContentType.NewPassword else androidx.compose.ui.autofill.ContentType.Password
        },
    )
}

/** Sprawdza hasło rodzica (albo, z [check], dowolne inne hasło, np. hasło pliku). */
@Composable
fun EnterPasswordDialog(
    title: String, text: String, onDismiss: () -> Unit, onOk: (String) -> Unit,
    check: (suspend (String) -> Boolean)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pw by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text, style = MaterialTheme.typography.bodyMedium)
                PasswordField(pw, "PIN") { pw = it; error = null }
                error?.let { Text(it, color = Sf.colors.error.main, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(enabled = pw.isNotEmpty() && !busy, onClick = {
                busy = true
                scope.launch {
                    val ok = withContext(Dispatchers.Default) { check?.invoke(pw) ?: AppLock.verify(context, pw) }
                    busy = false
                    if (ok) onOk(pw) else error = "Zły PIN."
                }
            }) { Text(if (busy) "Sprawdzam…" else "OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } },
    )
}

@Composable
fun SetPasswordDialog(title: String, text: String, onDismiss: () -> Unit, onSet: (String) -> Unit) {
    val context = LocalContext.current
    val autofill = androidx.compose.ui.platform.LocalAutofillManager.current
    val scope = rememberCoroutineScope()
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    val error = when {
        a.isNotEmpty() && a.length < Crypto.MIN_LENGTH -> "PIN musi mieć co najmniej ${Crypto.MIN_LENGTH} cyfry."
        b.isNotEmpty() && a != b -> "PIN-y się różnią."
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text, style = MaterialTheme.typography.bodyMedium)
                PasswordField(a, "Nowy PIN (co najmniej ${Crypto.MIN_LENGTH} cyfry)", newPin = true) { a = it }
                PasswordField(b, "Powtórz PIN", newPin = true) { b = it }
                error?.let { Text(it, color = Sf.colors.error.main, style = MaterialTheme.typography.bodySmall) }
                Text("Zapamiętaj go albo zapisz w menedżerze haseł. Aplikacji nie da się odblokować bez PIN-u lub odcisku palca.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(enabled = a.length >= Crypto.MIN_LENGTH && a == b, onClick = {
                scope.launch {
                    withContext(Dispatchers.Default) { AppLock.setPassword(context, a) }
                    autofill?.commit() // menedżer haseł zapisze nowy PIN
                    onSet(a)
                }
            }) { Text("Ustaw") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } },
    )
}

/** Dane i bezpieczeństwo: hasło rodzica, eksport, import, przykładowy tydzień i zerowanie aplikacji. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecuritySection(gate: PasswordGate, onSeedDemo: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val has by AppLock.hasPassword.collectAsState()
    var message by remember { mutableStateOf<String?>(null) }
    var exportPw by remember { mutableStateOf<String?>(null) }
    var importUri by remember { mutableStateOf<Uri?>(null) }
    var askFilePw by remember { mutableStateOf<Uri?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmDemo by remember { mutableStateOf(false) }
    var settingPw by remember { mutableStateOf(false) }
    var confirmRemovePw by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val pw = exportPw
        exportPw = null
        if (uri != null && pw != null) scope.launch { message = DataTools.export(context, uri, pw) ?: "Dane wyeksportowane i zaszyfrowane PIN-em rodzica." }
        else if (uri != null) message = "Eksport został przerwany, plik jest pusty. Spróbuj jeszcze raz."
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> importUri = uri }

    fun doImport(uri: Uri, pw: String?) = scope.launch {
        when (val r = DataTools.import(context, uri, pw)) {
            ImportResult.NeedsPassword -> askFilePw = uri
            is ImportResult.Error -> message = r.message
        }
    }

    SfCard(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text(
            "Dane są zapisane na tym telefonie. Kopię w chmurze ustawisz w szufladzie Kopia zapasowa. " +
                "Aplikacja łączy się z internetem tylko po to, żeby sprawdzić nową wersję i pobrać dane z Librusa, jeśli podasz konto.",
            style = MaterialTheme.typography.bodyMedium,
        )

        Text("PIN rodzica", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp))
        Text(
            if (has) "Ustawiony. Chroni zerowanie, eksport i import danych, przywracanie i miejsce kopii oraz plan z Excela."
            else "Nie ustawiony. Aplikacja poprosi o niego przy pierwszej chronionej operacji.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            if (!has) OutlinedButton(onClick = { settingPw = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.heightIn(min = 48.dp)) { Text("Ustaw PIN") }
            else {
                OutlinedButton(onClick = { gate.run("Zmiana PIN-u rodzica.") { settingPw = true } }, shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)) { Text("Zmień PIN") }
                OutlinedButton(onClick = { gate.run("Usunięcie PIN-u rodzica.") { confirmRemovePw = true } }, shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)) { Text("Usuń PIN") }
            }
        }

        if (has && pl.sportfamily.app.security.Biometric.available(context)) {
            var bio by remember { mutableStateOf(AppLock.biometricEnabled(context)) }
            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Odcisk palca zamiast PIN-u", style = MaterialTheme.typography.titleSmall)
                    Text("PIN zostaje jako zapasowy.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                androidx.compose.material3.Switch(checked = bio, onCheckedChange = { bio = it; AppLock.setBiometricEnabled(context, it) })
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        Text("Wszystkie dane do pliku i z pliku", style = MaterialTheme.typography.titleSmall)
        Text(
            "Zapisuje wszystko (dzieci, zajęcia, osoby, listy, zadania) w jednym pliku .sfk zaszyfrowanym PIN-em, np. żeby przenieść dane na inny telefon. " +
                "Wczytanie pliku zastępuje wszystkie obecne dane. Plan lekcji z Excela jest w osobnej szufladzie Plan z Excela.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            OutlinedButton(onClick = {
                gate.run("Eksport wszystkich danych do pliku.") { pw -> exportPw = pw; exportLauncher.launch(DataTools.exportFileName()) }
            }, shape = RoundedCornerShape(12.dp), modifier = Modifier.heightIn(min = 48.dp)) { SfIcon(AppIcons.eksportuj, null); Text("  Zapisz wszystkie dane do pliku") }
            OutlinedButton(onClick = {
                gate.run("Import danych z pliku. Obecne dane zostaną zastąpione.") { importLauncher.launch(arrayOf("*/*")) }
            }, shape = RoundedCornerShape(12.dp), modifier = Modifier.heightIn(min = 48.dp)) { SfIcon(AppIcons.importuj, null); Text("  Wczytaj wszystkie dane z pliku") }
        }

        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        OutlinedButton(onClick = { confirmDemo = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.heightIn(min = 48.dp)) {
            SfIcon(AppIcons.przyklad, null); Text("  Wczytaj przykładowy tydzień")
        }
        OutlinedButton(
            onClick = { gate.run("Wyzerowanie aplikacji: usunięcie wszystkich danych i ustawień.") { confirmReset = true } },
            shape = RoundedCornerShape(12.dp), modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp),
        ) { SfIcon(AppIcons.usun, null, tint = Sf.colors.error.main); Text("  Wyzeruj aplikację", color = Sf.colors.error.main) }

        message?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp), color = Sf.colors.brand.onContainer) }
    }

    if (settingPw) SetPasswordDialog(
        title = if (has) "Nowy PIN rodzica" else "Ustaw PIN rodzica",
        text = "PIN chroni zerowanie, eksport i import danych, przywracanie i miejsce kopii oraz plan z Excela.",
        onDismiss = { settingPw = false },
        onSet = { settingPw = false; message = "PIN ustawiony." },
    )
    if (confirmRemovePw) AlertDialog(
        onDismissRequest = { confirmRemovePw = false },
        title = { Text("Usunąć PIN rodzica?") },
        text = { Text("Przy następnej chronionej operacji aplikacja poprosi o ustawienie nowego PIN-u.") },
        confirmButton = { TextButton(onClick = { confirmRemovePw = false; AppLock.removePassword(context); message = "PIN usunięty." }) { Text("Usuń") } },
        dismissButton = { TextButton(onClick = { confirmRemovePw = false }) { Text("Anuluj") } },
    )
    importUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { importUri = null },
            title = { Text("Zastąpić dane?") },
            text = { Text("Wszystkie obecne dane w aplikacji zostaną zastąpione danymi z pliku. Aplikacja uruchomi się ponownie.") },
            confirmButton = { TextButton(onClick = { importUri = null; doImport(uri, AppLock.currentPassword()) }) { Text("Importuj", color = Sf.colors.error.main) } },
            dismissButton = { TextButton(onClick = { importUri = null }) { Text("Anuluj") } },
        )
    }
    askFilePw?.let { uri ->
        EnterPasswordDialog(
            title = "PIN pliku",
            text = "Plik zaszyfrowano innym PIN-em (np. na innym telefonie). Podaj PIN, którym go wyeksportowano.",
            onDismiss = { askFilePw = null },
            onOk = { pw -> askFilePw = null; doImport(uri, pw) },
            check = { pw ->
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                bytes != null && Crypto.decrypt(bytes, pw) != null
            },
        )
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text("Wyzerować aplikację?") },
        text = {
            Text("Zostaną usunięte wszystkie dzieci, zajęcia, osoby, listy, zadania, dni wolne i ustawienia, także PIN i ustawienia kopii. " +
                "Tego nie da się cofnąć. Jeśli chcesz zachować dane, najpierw je wyeksportuj.")
        },
        confirmButton = { TextButton(onClick = { confirmReset = false; scope.launch { DataTools.reset(context) } }) { Text("Wyzeruj", color = Sf.colors.error.main) } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Anuluj") } },
    )
    if (confirmDemo) AlertDialog(
        onDismissRequest = { confirmDemo = false },
        title = { Text("Wczytać przykładowy tydzień?") },
        text = { Text("Dodaje przykładowe dzieci i zajęcia do wypróbowania aplikacji. Obecne dane zostają.") },
        confirmButton = { TextButton(onClick = { confirmDemo = false; onSeedDemo() }) { Text("Wczytaj") } },
        dismissButton = { TextButton(onClick = { confirmDemo = false }) { Text("Anuluj") } },
    )
}
