package pl.sportfamily.app.ui.more

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import pl.sportfamily.app.ui.components.pressScale
import pl.sportfamily.app.ui.theme.Sf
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
    /** Rozwija szufladę, gdy warunek stanie się prawdą (np. po wczytaniu danych, które ją wypełniają). */
    openWhen: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    var open by rememberSaveable(title) { mutableStateOf(startOpen) }
    androidx.compose.runtime.LaunchedEffect(openWhen) { if (openWhen) open = true }
    val angle by animateFloatAsState(if (open) 180f else 0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow), label = "strzalka")
    val arrowTint by animateColorAsState(if (open) Sf.colors.accent else MaterialTheme.colorScheme.onSurfaceVariant, label = "kolorStrzalki")
    Column(modifier.fillMaxWidth().padding(top = 10.dp)) {
        SfCard(Modifier.fillMaxWidth().pressScale(0.98f), padding = PaddingValues(0.dp)) {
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
                Icon(Icons.Rounded.KeyboardArrowDown, if (open) "Zwiń" else "Rozwiń", Modifier.rotate(angle), tint = arrowTint)
            }
        }
        AnimatedVisibility(
            open,
            enter = expandVertically(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(300, delayMillis = 60)) +
                slideInVertically(tween(300)) { -it / 8 },
            exit = shrinkVertically(tween(240)) + fadeOut(tween(140)),
        ) { Column(Modifier.fillMaxWidth()) { content() } }
    }
}
