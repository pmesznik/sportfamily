package pl.sportfamily.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import pl.sportfamily.app.ui.theme.Sf
import pl.sportfamily.app.ui.theme.Tone

/**
 * Przycisk wyboru (szkoła, sport, dzieci, dni itd.) z jednoznacznym stanem:
 * WŁĄCZONY = pełne kolorowe tło, ptaszek i pogrubiony tekst; WYŁĄCZONY = tylko cienki szary kontur i szary tekst.
 * Kolor włączonego: [tone] (rodzaj wydarzenia) albo kolor marki (granat w jasnym, pomarańcz w ciemnym motywie).
 */
@Composable
fun FilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    tone: Tone? = null,
) {
    val sf = Sf.colors
    val scheme = MaterialTheme.colorScheme
    val fill = tone?.main ?: sf.brand.main
    // Tekst na pełnym tle: biały na ciemnym, granatowy na jasnym kolorze (np. pomarańczowym).
    val onFill = if (fill.luminance() > 0.4f) Color(0xFF141B3D) else Color.White
    androidx.compose.material3.FilterChip(
        selected = selected, onClick = onClick, modifier = modifier.pressScale(0.93f), enabled = enabled,
        label = {
            androidx.compose.material3.ProvideTextStyle(
                MaterialTheme.typography.labelLarge.copy(fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal),
            ) { label() }
        },
        leadingIcon = if (selected || leadingIcon != null) ({
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (selected) SfIcon(AppIcons.zaznaczone, "włączone", Modifier.size(18.dp), tint = onFill)
                // Ikona rodzaju w kolorze rodzaju znikałaby na pełnym tle tego koloru, więc przy [tone] pokazujemy ją tylko na wyłączonym.
                if (leadingIcon != null && !(selected && tone != null)) leadingIcon()
            }
        }) else null,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Color.Transparent,
            labelColor = scheme.onSurfaceVariant,
            iconColor = scheme.onSurfaceVariant,
            selectedContainerColor = fill,
            selectedLabelColor = onFill,
            selectedLeadingIconColor = onFill,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled, selected = selected,
            borderColor = scheme.outline, selectedBorderColor = fill,
            borderWidth = 1.dp, selectedBorderWidth = 1.dp,
        ),
    )
}
