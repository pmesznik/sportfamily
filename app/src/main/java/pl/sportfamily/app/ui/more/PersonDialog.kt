package pl.sportfamily.app.ui.more

import pl.sportfamily.app.ui.components.AppIcons
import pl.sportfamily.app.ui.components.SfIcon
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.runtime.collectAsState
import pl.sportfamily.app.ui.theme.ThemeMode
import pl.sportfamily.app.ui.theme.ThemeSettings
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import pl.sportfamily.app.data.Person
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import pl.sportfamily.app.data.asMember
import pl.sportfamily.app.domain.PlannerData
import pl.sportfamily.app.ui.components.IconBadge
import pl.sportfamily.app.ui.components.SectionHeader
import pl.sportfamily.app.ui.components.SfCard
import pl.sportfamily.app.ui.theme.Sf

/** Okno dodawania i edycji osoby (domownik albo spoza rodziny); używane w Więcej i w zakładce Rodzina. */
@Composable
fun PersonDialog(p: Person, onSave: (Person) -> Unit, onDismiss: () -> Unit) {
    var name by remember(p) { mutableStateOf(p.name) }
    var phone by remember(p) { mutableStateOf(p.phone) }
    var color by remember(p) { mutableStateOf(p.colorArgb) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Wybór jednego numeru z kontaktów. Android udostępnia tylko wybrany wpis, bez dostępu do całej książki.
    val pickPhone = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val uri = res.data?.data ?: return@rememberLauncherForActivityResult
        runCatching {
            ctx.contentResolver.query(
                uri,
                arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
                null, null, null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    val n = c.getString(0).orEmpty()
                    val num = c.getString(1).orEmpty()
                    if (name.isBlank() || p.id == 0L) name = n
                    phone = num
                }
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (p.id == 0L) (if (p.isFamily) "Nowy domownik" else "Nowa osoba spoza rodziny") else (if (p.isFamily) "Edytuj domownika" else "Edytuj osobę")) },
        text = {
            Column {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            pickPhone.launch(
                                android.content.Intent(android.content.Intent.ACTION_PICK, android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { SfIcon(AppIcons.kontakty, null); Text("  Wybierz z kontaktów") }
                OutlinedTextField(name, { name = it }, label = { Text("Imię lub rola, np. Babcia") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
                OutlinedTextField(phone, { phone = it }, label = { Text("Telefon (opcjonalnie)") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                if (p.isFamily) Text("Kolor", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
                if (p.isFamily) androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    pl.sportfamily.app.ui.theme.ChildPalette.forEachIndexed { i, argb ->
                        val sel = argb == color
                        androidx.compose.foundation.layout.Box(
                            Modifier
                                .size(40.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(androidx.compose.ui.graphics.Color(argb))
                                .then(if (sel) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, androidx.compose.foundation.shape.CircleShape) else Modifier)
                                .clickable { color = argb }
                                .semantics { contentDescription = "Kolor ${i + 1}" + if (sel) ", wybrany" else "" },
                            contentAlignment = Alignment.Center,
                        ) { if (sel) SfIcon(AppIcons.zaznaczone, null, tint = androidx.compose.ui.graphics.Color.White) }
                    }
                }
                Text(
                    "Aplikacja nie ma dostępu do całej książki telefonicznej. Dostaje tylko kontakt, który wybierzesz.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(p.copy(name = name.trim(), phone = phone.trim(), colorArgb = color)) }) { Text("Zapisz") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } },
    )
}
