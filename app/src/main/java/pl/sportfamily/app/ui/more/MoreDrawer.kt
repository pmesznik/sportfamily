package pl.sportfamily.app.ui.more

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pl.sportfamily.app.ui.components.SfCard

/**
 * Szuflada w zakładce Więcej: nagłówek z krótkim opisem i strzałką, po dotknięciu rozwija zawartość.
 * Stan (otwarta/zamknięta) przetrwa obrót ekranu; szuflady odróżnia [title].
 */
@Composable
fun MoreDrawer(
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
    startOpen: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    var open by rememberSaveable(title) { mutableStateOf(startOpen) }
    val angle by animateFloatAsState(if (open) 180f else 0f, label = "strzalka")
    Column(modifier.fillMaxWidth().padding(top = 10.dp).animateContentSize()) {
        SfCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clickable(role = Role.Button) { open = !open }
                    .semantics { stateDescription = if (open) "Rozwinięte" else "Zwinięte" }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Rounded.KeyboardArrowDown, if (open) "Zwiń" else "Rozwiń", Modifier.rotate(angle))
            }
        }
        AnimatedVisibility(open) { Column(Modifier.fillMaxWidth()) { content() } }
    }
}
