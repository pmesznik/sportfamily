package pl.sportfamily.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/**
 * Sprężyste "wciśnięcie": element lekko się zmniejsza pod palcem i odskakuje po puszczeniu.
 * Niczego nie przechwytuje, więc kliknięcie działa jak wcześniej.
 */
fun Modifier.pressScale(scaleDown: Float = 0.95f): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val s by animateFloatAsState(
        if (pressed) scaleDown else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "wcisniecie",
    )
    this
        .graphicsLayer { scaleX = s; scaleY = s }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    pressed = e.changes.any { it.pressed }
                }
            }
        }
}

/** Liczba "dobiegająca" od zera do [target] przy pierwszym pokazaniu i płynnie zmieniająca się potem. */
@Composable
fun animatedInt(target: Int, millis: Int = 700): Int {
    var shown by remember { mutableIntStateOf(0) }
    LaunchedEffect(target) { shown = target }
    val v by animateIntAsState(shown, tween(millis), label = "licznik")
    return v
}

/** Wjazd elementu przy pierwszym pokazaniu: wynurza się z dołu i rozjaśnia, kolejne z lekkim opóźnieniem ([order] od 0). */
fun Modifier.appear(order: Int = 0): Modifier = composed {
    val a = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(order.coerceIn(0, 6) * 70L)
        a.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow))
    }
    graphicsLayer {
        alpha = a.value.coerceIn(0f, 1f)
        translationY = (1f - a.value) * 56.dp.toPx()
    }
}

private class Confetto(val angle: Float, val speed: Float, val color: androidx.compose.ui.graphics.Color, val size: Float, val spin: Float)

/**
 * Konfetti: sypie się z góry kontenera, gdy [done] zmieni się z fałszu na prawdę (np. ostatnia rzecz spakowana).
 * Rysuje tylko w swoim obszarze i nie przechwytuje dotyku.
 */
@Composable
fun ConfettiOverlay(done: Boolean, modifier: Modifier = Modifier) {
    var wasDone by remember { mutableStateOf(done) }
    val t = remember { androidx.compose.animation.core.Animatable(1f) }
    val pieces = remember {
        val rnd = kotlin.random.Random(7)
        val colors = listOf(0xFFFF6A1F, 0xFF141B3D, 0xFF29966B, 0xFF3479C7, 0xFFE99A3C, 0xFFD16B8A, 0xFF8A70C7)
        List(70) {
            Confetto(
                angle = (-100f + rnd.nextFloat() * 160f) * (Math.PI.toFloat() / 180f) - Math.PI.toFloat() / 2f + Math.PI.toFloat() / 2f,
                speed = 0.35f + rnd.nextFloat() * 0.75f,
                color = androidx.compose.ui.graphics.Color(colors[rnd.nextInt(colors.size)]),
                size = 6f + rnd.nextFloat() * 8f,
                spin = (rnd.nextFloat() - 0.5f) * 900f,
            )
        }
    }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(done) {
        if (done && !wasDone) {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            t.snapTo(0f); t.animateTo(1f, tween(1700))
        }
        wasDone = done
    }
    androidx.compose.foundation.Canvas(modifier) {
        val p = t.value
        if (p >= 1f) return@Canvas
        val cx = size.width / 2f
        val cy = size.height * 0.25f
        pieces.forEach { c ->
            val x = cx + kotlin.math.cos(c.angle) * c.speed * size.width * p * 0.9f
            val y = cy + kotlin.math.sin(c.angle) * c.speed * size.height * p * 0.8f + size.height * 1.1f * p * p
            val alpha = (1f - p * p).coerceIn(0f, 1f)
            rotate(c.spin * p, androidx.compose.ui.geometry.Offset(x, y)) {
                drawRect(
                    c.color.copy(alpha = alpha),
                    topLeft = androidx.compose.ui.geometry.Offset(x - c.size / 2f, y - c.size / 2f),
                    size = androidx.compose.ui.geometry.Size(c.size, c.size * 0.6f),
                )
            }
        }
    }
}
