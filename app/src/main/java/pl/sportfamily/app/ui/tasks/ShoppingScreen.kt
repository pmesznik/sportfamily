package pl.sportfamily.app.ui.tasks

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pl.sportfamily.app.data.CustomProduct
import pl.sportfamily.app.data.ShoppingItem
import pl.sportfamily.app.ui.components.AppIcons
import pl.sportfamily.app.ui.components.FilterChip
import pl.sportfamily.app.ui.components.SectionHeader
import pl.sportfamily.app.ui.components.SfIcon
import pl.sportfamily.app.ui.components.pressScale
import pl.sportfamily.app.ui.theme.Sf

/** Lista zakupów z kafelkami: dotknięcie dodaje produkt, kolejne oznacza go jako kupiony. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShoppingScreen(
    items: List<ShoppingItem>,
    custom: List<CustomProduct>,
    contentPadding: PaddingValues,
    onShowTasks: () -> Unit,
    onSave: (ShoppingItem) -> Unit,
    onDelete: (ShoppingItem) -> Unit,
    onClearBought: () -> Unit,
    onSaveProduct: (CustomProduct) -> Unit,
    onDeleteProduct: (CustomProduct) -> Unit,
) {
    val context = LocalContext.current
    var typed by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<ShoppingItem?>(null) }
    // Okno własnego produktu: nowy (pusta nazwa) albo zapisany wcześniej.
    var product by remember { mutableStateOf<CustomProduct?>(null) }
    val (bought, toBuy) = items.partition { it.bought }
    val names = items.map { it.name }.toSet()
    val suggestions = (custom.map { productFor(it.name, custom) } + ShoppingProducts).filter { it.name !in names }
    val isCustom = { name: String -> ShoppingProducts.none { it.name == name } }
    val add = {
        typedItem(typed, items, custom)?.let { item ->
            if (isCustom(item.name) && custom.none { it.name == item.name }) onSaveProduct(CustomProduct(item.name))
            onSave(item)
            typed = ""
        }
        Unit
    }
    val copy = {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Lista zakupów", shoppingText(toBuy)))
        // Od Androida 13 system sam pokazuje, co trafiło do schowka.
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, "Lista skopiowana", Toast.LENGTH_SHORT).show()
    }
    val full: androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }

    // 12 kolumn: kafelki do kupienia po 3 w rzędzie, podpowiedzi po 4.
    LazyVerticalGrid(
        GridCells.Fixed(12),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = contentPadding.calculateTopPadding() + 8.dp, bottom = contentPadding.calculateBottomPadding() + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(span = full) { TasksHeader(shopping = true) { if (!it) onShowTasks() } }
        item(span = full) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    typed, { typed = it }, placeholder = { Text("Dopisz produkt") }, singleLine = true, shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }), modifier = Modifier.weight(1f),
                )
                FilledIconButton(
                    onClick = add, modifier = Modifier.size(56.dp), shape = RoundedCornerShape(16.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Sf.colors.accent, contentColor = Sf.colors.onAccent),
                ) { SfIcon(AppIcons.dodaj, "Dodaj do listy") }
            }
        }
        item(span = full) {
            SectionHeader("Do kupienia (${toBuy.size})", action = if (toBuy.isEmpty()) null else "Kopiuj listę", onAction = copy)
        }
        if (toBuy.isEmpty()) item(span = full) {
            Text(if (bought.isEmpty()) "Lista jest pusta. Dotknij produktu poniżej albo go dopisz." else "Wszystko kupione.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(toBuy, key = { "k-${it.name}" }, span = { GridItemSpan(4) }) { item ->
            BuyTile(item, productFor(item.name, custom), Modifier.animateItem(), onClick = { onSave(item.copy(bought = true)) }, onLongClick = { editing = item })
        }
        if (bought.isNotEmpty()) item(span = full) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                bought.forEach { item ->
                    FilterChip(
                        selected = false, onClick = { onSave(item.copy(bought = false)) },
                        label = { Text(item.name, textDecoration = TextDecoration.LineThrough) },
                        leadingIcon = { SfIcon(AppIcons.zaznaczone, "Kupione", Modifier.size(18.dp)) },
                    )
                }
                TextButton(onClick = onClearBought) { Text("Wyczyść kupione") }
            }
        }
        if (toBuy.isNotEmpty()) item(span = full) {
            Text("Dotknij, gdy kupisz. Przytrzymaj, żeby wpisać ilość albo usunąć z listy.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item(span = full) { SectionHeader("Dotknij, żeby dodać") }
        item(key = "wlasny", span = { GridItemSpan(3) }) {
            SuggestionTile("Własny", AppIcons.dodaj, Sf.colors.neutral.main, Modifier, onClick = { product = CustomProduct("") })
        }
        items(suggestions, key = { "p-${it.name}" }, span = { GridItemSpan(3) }) { p ->
            val own = custom.firstOrNull { it.name == p.name }
            SuggestionTile(p.name, p.icon.line, tone(p).main, Modifier.animateItem(), onLongClick = own?.let { { product = it } }, onClick = { onSave(ShoppingItem(p.name)) })
        }
        if (custom.isNotEmpty()) item(span = full) {
            Text("Przytrzymaj własny produkt, żeby zmienić symbol albo go usunąć.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    product?.let { old ->
        ProductDialog(
            old, onDismiss = { product = null },
            onDelete = { onDeleteProduct(old); product = null },
            onSave = { name, symbol ->
                if (old.name.isEmpty()) typedItem(name, items, custom)?.let { item ->
                    if (isCustom(item.name)) onSaveProduct(CustomProduct(item.name, symbol))
                    onSave(item)
                } else onSaveProduct(old.copy(symbol = symbol))
                product = null
            },
        )
    }

    editing?.let { item ->
        var amount by remember(item) { mutableStateOf(item.amount) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(item.name) },
            text = { OutlinedTextField(amount, { amount = it }, label = { Text("Ile, np. 2 szt.") }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = { onSave(item.copy(amount = amount.trim())); editing = null }) { Text("Zapisz") } },
            dismissButton = { TextButton(onClick = { onDelete(item); editing = null }) { Text("Usuń z listy") } },
        )
    }
}

@Composable
private fun tone(p: Product) = p.category?.let { Sf.colors.of(it) } ?: Sf.colors.neutral

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BuyTile(item: ShoppingItem, product: Product, modifier: Modifier, onClick: () -> Unit, onLongClick: () -> Unit) {
    val tone = tone(product)
    Column(
        modifier.fillMaxWidth().heightIn(min = 112.dp).pressScale(0.95f).clip(RoundedCornerShape(22.dp)).background(tone.container)
            .combinedClickable(onClickLabel = "Kupione", onLongClickLabel = "Ilość i usuwanie", onLongClick = onLongClick, onClick = onClick)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SfIcon(product.icon.line, null, Modifier.size(42.dp), tint = tone.main)
        Text(item.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = tone.onContainer, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (item.amount.isNotEmpty()) Text(item.amount, style = MaterialTheme.typography.bodySmall, color = tone.onContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SuggestionTile(name: String, icon: ImageVector, tint: Color, modifier: Modifier, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Column(
        modifier.fillMaxWidth().heightIn(min = 84.dp).pressScale(0.95f).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surface)
            .combinedClickable(onClickLabel = "Dodaj", onLongClickLabel = "Zmień albo usuń", onLongClick = onLongClick, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        SfIcon(icon, null, Modifier.size(30.dp), tint = tint)
        Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Nazwa i symbol własnego produktu. Zapisanemu produktowi zmienia się tylko symbol. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProductDialog(old: CustomProduct, onDismiss: () -> Unit, onDelete: () -> Unit, onSave: (String, String) -> Unit) {
    val isNew = old.name.isEmpty()
    var name by remember { mutableStateOf(old.name) }
    var symbol by remember { mutableStateOf(old.symbol.ifEmpty { Symbols.first().icon.key }) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Własny produkt" else old.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (isNew) OutlinedTextField(
                    name, { name = it }, label = { Text("Nazwa") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth(),
                )
                Text("Symbol", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Symbols.forEach { s ->
                        val on = s.icon.key == symbol
                        Box(
                            Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(tone(s).container)
                                .then(if (on) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(14.dp)) else Modifier)
                                .selectable(on, role = Role.RadioButton) { symbol = s.icon.key },
                            contentAlignment = Alignment.Center,
                        ) { SfIcon(s.icon.line, s.name, Modifier.size(30.dp), tint = tone(s).main) }
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(name, symbol) }) { Text(if (isNew) "Dodaj" else "Zapisz") } },
        dismissButton = { if (isNew) TextButton(onClick = onDismiss) { Text("Anuluj") } else TextButton(onClick = onDelete) { Text("Usuń produkt") } },
    )
}
