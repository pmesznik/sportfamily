package pl.sportfamily.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider as GlanceColor
import kotlinx.coroutines.flow.first
import pl.sportfamily.app.SportFamilyApp
import pl.sportfamily.app.domain.Occurrence
import pl.sportfamily.app.domain.ReminderPlanner
import pl.sportfamily.app.domain.SchoolTasks
import pl.sportfamily.app.domain.WidgetPlan
import pl.sportfamily.app.ui.WeekdayShort
import pl.sportfamily.app.ui.cap
import pl.sportfamily.app.ui.hm
import pl.sportfamily.app.ui.longLabel
import pl.sportfamily.app.ui.shortLabel
import pl.sportfamily.app.ui.theme.SchoolSettings
import pl.sportfamily.app.ui.theme.ThemeMode
import pl.sportfamily.app.ui.theme.ThemeSettings
import java.time.LocalDate
import java.time.LocalDateTime

// ---------- Wspólna podstawa ----------

/** Podstawa widżetów: te same dane, motyw i przezroczystość co w widżecie "Dziś"; treść rysuje [Body]. */
internal abstract class SfWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    @Composable
    abstract fun Body(context: Context, s: WSnapshot)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as SportFamilyApp
        ThemeSettings.load(context)
        WidgetSettings.load(context)
        val first = runCatching { app.repository.data.first() }.getOrNull()
        provideContent {
            val data by app.repository.data.collectAsState(initial = first)
            val mode by ThemeSettings.mode.collectAsState()
            val alpha by WidgetSettings.alpha.collectAsState()
            val tick by WidgetTicks.value.collectAsState()
            val snap = remember(tick, data) {
                data?.let { WidgetData.snapshot(context, it.copy(voivodeship = SchoolSettings.voivodeship.value), LocalDateTime.now()) }
            }
            CompositionLocalProvider(LocalPal provides palette(mode, alpha)) {
                if (snap == null) Shell(context) { T("Otwórz aplikację, żeby wczytać dane.", 13, Muted) }
                else Body(context, snap)
            }
        }
    }
}

internal abstract class SfReceiver : GlanceAppWidgetReceiver() {
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        pl.sportfamily.app.notify.ReminderScheduler.requestRefresh(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: android.appwidget.AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        pl.sportfamily.app.notify.ReminderScheduler.requestRefresh(context)
    }
}

@Composable
internal fun T(text: String, size: Int, color: GlanceColor, bold: Boolean = false, lines: Int = 1, modifier: GlanceModifier = GlanceModifier) =
    Text(text, modifier = modifier, style = TextStyle(color = color, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal), maxLines = lines)

/** Szklana tafla na całą powierzchnię widżetu; dotknięcie otwiera aplikację. */
@Composable
internal fun Shell(context: Context, content: @Composable ColumnScope.() -> Unit) {
    Column(
        GlanceModifier.fillMaxSize().background(Bg).cornerRadius(22.dp).padding(10.dp)
            .clickable(actionStartActivity(open(context, null))),
        content = content,
    )
}

@Composable
private fun Header(title: String, right: String = "") {
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        T(title, 13, Fg, bold = true, modifier = GlanceModifier.defaultWeight())
        if (right.isNotBlank()) T(right, 12, Muted)
    }
}

/** Pasek alarmu na górze: pierwsza zmiana i liczba pozostałych. */
@Composable
private fun AlertBar(context: Context, alerts: List<WAlert>) {
    if (alerts.isEmpty()) return
    Column(
        GlanceModifier.fillMaxWidth().background(Card).cornerRadius(12.dp).padding(horizontal = 10.dp, vertical = 5.dp)
            .clickable(actionStartActivity(open(context, null)))
    ) {
        T(alerts.first().text + if (alerts.size > 1) "   +${alerts.size - 1}" else "", 12, Warn, bold = true)
    }
    Spacer(GlanceModifier.height(4.dp))
}

private fun kidColor(o: Occurrence): GlanceColor = o.attendees.firstOrNull()?.let { GlanceColor(Color(it.colorArgb)) } ?: GlanceColor(Color(0xFFFF7A35))

/** Wiersz osi dnia: godzina, pasek w kolorze dziecka, ikona i tytuł; z wyjazdem, gdy jeszcze przed nim. */
@Composable
private fun TimeRow(context: Context, o: Occurrence, now: LocalDateTime, label: String? = null, labelWidth: Int = 44, wide: Boolean = LocalSize.current.width >= 300.dp) {
    Row(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp).clickable(actionStartActivity(open(context, o))), verticalAlignment = Alignment.CenterVertically) {
        T(label ?: if (o.allDay) "cały" else o.start.hm(), 12, Muted, bold = true, modifier = GlanceModifier.width(labelWidth.dp))
        Box(GlanceModifier.width(4.dp).height(16.dp).cornerRadius(2.dp).background(kidColor(o))) {}
        Spacer(GlanceModifier.width(6.dp))
        WIcon(o, 14.dp)
        Spacer(GlanceModifier.width(5.dp))
        val dep = o.departure
        T(o.event.title, 13, Fg, modifier = if (wide && o.event.placeName.isBlank()) GlanceModifier.defaultWeight() else GlanceModifier)
        // Przy szerszym widżecie dochodzi miejsce zajęć.
        if (wide && o.event.placeName.isNotBlank()) T("  " + o.event.placeName, 11, Muted, modifier = GlanceModifier.defaultWeight())
        if (dep != null && dep.isAfter(now)) T("  wyjazd ${dep.hm()}", 11, Accent)
    }
}

private fun dayTag(d: LocalDate, today: LocalDate): String = when (d.toEpochDay() - today.toEpochDay()) {
    0L -> "dziś"
    1L -> "jutro"
    else -> d.shortLabel()
}

private fun dayLabel(d: LocalDate, today: LocalDate) = if (d == today) "Dziś" else if (d == today.plusDays(1)) "Jutro" else d.shortLabel().cap()

// ---------- 1. Teraz 2x2 ----------

internal class NowWidget : SfWidget() {
    @Composable
    override fun Body(context: Context, s: WSnapshot) {
        val plan = WidgetPlan.plan(s.items, s.now)
        val line = plan.lines.firstOrNull()
        val o = line?.occ ?: s.items.firstOrNull { !it.allDay && it.end.isAfter(s.now) }
        Column(GlanceModifier.fillMaxSize().background(Bg).cornerRadius(22.dp).padding(10.dp).clickable(actionStartActivity(open(context, o)))) {
            if (line == null && o == null) {
                T("Teraz", 12, Accent, bold = true)
                T(if (s.items.isEmpty()) "Nic nie zaplanowano" else "Reszta dnia wolna", 15, Fg, bold = true, lines = 2)
                return@Column
            }
            T(if (line != null) "${line.label} · ${line.countdown}" else "Następne", 12, Accent, bold = true, lines = 2)
            Spacer(GlanceModifier.height(2.dp))
            T(line?.title ?: o!!.event.title, 17, Fg, bold = true, lines = 2)
            val sub = if (line?.isLesson == true) "" else o?.let { subText(it, s.now, compact = true) }.orEmpty()
            if (sub.isNotBlank()) T(sub, 12, if (sub.endsWith("!")) Warn else Muted, bold = sub.endsWith("!"), lines = 2)
            val tall = LocalSize.current.height >= 170.dp
            // Im wyższy widżet, tym więcej: druga pozycja z odliczaniem, kolejne zajęcia i wszystkie alarmy.
            if (tall) {
                plan.lines.getOrNull(1)?.let { n -> Spacer(GlanceModifier.height(4.dp)); T("${n.label}: ${n.title} · ${n.countdown}", 12, Muted, lines = 2) }
                val rows = ((LocalSize.current.height.value - 150f) / 22f).toInt().coerceIn(0, 6)
                if (rows > 0) {
                    Spacer(GlanceModifier.height(4.dp))
                    s.items.filter { it !== line?.occ && it !== plan.lines.getOrNull(1)?.occ }.take(rows).forEach { TimeRow(context, it, s.now, wide = false) }
                }
            }
            val shown = if (tall) s.alerts.take(3) else s.alerts.take(1)
            if (shown.isNotEmpty()) Spacer(GlanceModifier.defaultWeight().height(2.dp))
            shown.forEach { T(it.text, 11, Warn, bold = true, lines = 2) }
        }
    }
}

internal class NowWidgetReceiver : SfReceiver() { override val glanceAppWidget: GlanceAppWidget = NowWidget() }

// ---------- 2. Oś dnia + alarm 4x2 ----------

internal class TimelineWidget : SfWidget() {
    @Composable
    override fun Body(context: Context, s: WSnapshot) = Shell(context) {
        AlertBar(context, s.alerts)
        Header(dayLabel(s.day, s.today) + " · " + s.day.longLabel().substringAfter(", "), "${s.items.size}")
        if (s.items.isEmpty()) { T("Dziś i jutro nic nie zaplanowano.", 13, Muted); return@Shell }
        val rows = ((LocalSize.current.height.value - 40f - if (s.alerts.isEmpty()) 0f else 28f) / 22f).toInt().coerceIn(1, 8)
        s.items.take(rows).forEach { TimeRow(context, it, s.now) }
    }
}

internal class TimelineWidgetReceiver : SfReceiver() { override val glanceAppWidget: GlanceAppWidget = TimelineWidget() }

// ---------- 3. Bento 4x4 ----------

internal class BentoWidget : SfWidget() {
    @Composable
    override fun Body(context: Context, s: WSnapshot) = Shell(context) {
        AlertBar(context, s.alerts)
        val plan = WidgetPlan.plan(s.items, s.now)
        val line = plan.lines.firstOrNull()
        Row(GlanceModifier.fillMaxWidth()) {
            Column(GlanceModifier.defaultWeight().background(Card).cornerRadius(14.dp).padding(10.dp)) {
                if (line == null) { T(dayLabel(s.day, s.today), 12, Accent, bold = true); T("Nic w planie", 15, Fg, bold = true) }
                else {
                    T("${line.label} · ${line.countdown}", 12, Accent, bold = true, lines = 2)
                    T(line.title, 16, Fg, bold = true, lines = 2)
                    val sub = if (line.isLesson) "" else line.occ?.let { subText(it, s.now, compact = true) }.orEmpty()
                    if (sub.isNotBlank()) T(sub, 12, if (sub.endsWith("!")) Warn else Muted, lines = 2)
                }
            }
            Spacer(GlanceModifier.width(6.dp))
            Column(GlanceModifier.defaultWeight().background(Card).cornerRadius(14.dp).padding(10.dp)) {
                T("Kartkówki i zadania", 12, Accent, bold = true)
                T(if (s.tasks.isEmpty()) "brak" else "${s.tasks.size}", 22, Fg, bold = true)
                s.tasks.firstOrNull()?.let { T("${dayTag(it.date, s.today)}: ${it.event.title}", 11, Muted, lines = 2) }
            }
        }
        Spacer(GlanceModifier.height(6.dp))
        T(dayLabel(s.day, s.today), 12, Muted, bold = true)
        val rows = ((LocalSize.current.height.value - 190f - if (s.alerts.isEmpty()) 0f else 28f) / 22f).toInt().coerceIn(0, 10)
        s.items.filter { it !== line?.occ }.take(rows).forEach { TimeRow(context, it, s.now) }
        // Jutro: pierwsza pozycja, gdy pokazujemy dziś.
        val tomorrow = s.forDay(s.day.plusDays(1)).filter { !ReminderPlanner.isLessons(it) }.firstOrNull()
        if (tomorrow != null) {
            Spacer(GlanceModifier.defaultWeight().height(2.dp))
            T("Jutro: ${if (tomorrow.allDay) "" else tomorrow.start.hm() + " "}${tomorrow.event.title}", 12, Muted, lines = 1)
        }
    }
}

internal class BentoWidgetReceiver : SfReceiver() { override val glanceAppWidget: GlanceAppWidget = BentoWidget() }

// ---------- 4. Tydzień 4x4 ----------

internal class WeekWidget : SfWidget() {
    @Composable
    override fun Body(context: Context, s: WSnapshot) = Shell(context) {
        Header("Najbliższy tydzień", "${s.today.dayOfMonth}.${"%02d".format(s.today.monthValue)}")
        Spacer(GlanceModifier.height(4.dp))
        Row(GlanceModifier.fillMaxWidth()) {
            for (i in 0..6) {
                val d = s.today.plusDays(i.toLong())
                val n = s.forDay(d).count { !ReminderPlanner.isLessons(it) }
                Column(
                    GlanceModifier.defaultWeight().padding(horizontal = 1.dp).background(if (i == 0) Card else Bg).cornerRadius(10.dp).padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    T(WeekdayShort[d.dayOfWeek.value - 1], 11, Muted)
                    T("${d.dayOfMonth}", 15, Fg, bold = true)
                    T(if (n == 0) "·" else "$n", 12, if (n == 0) Muted else Accent, bold = true)
                }
            }
        }
        Spacer(GlanceModifier.height(6.dp))
        val rows = ((LocalSize.current.height.value - 120f) / 22f).toInt().coerceIn(2, 9)
        val list = s.upcoming.filter { it.end.isAfter(s.now) && !ReminderPlanner.isLessons(it) && it.date <= s.today.plusDays(6) }.take(rows)
        if (list.isEmpty()) T("W tym tygodniu nic poza szkołą.", 13, Muted)
        list.forEach { TimeRow(context, it, s.now, label = dayTag(it.date, s.today).cap() + if (it.allDay) "" else " " + it.start.hm(), labelWidth = 92) }
    }
}

internal class WeekWidgetReceiver : SfReceiver() { override val glanceAppWidget: GlanceAppWidget = WeekWidget() }

// ---------- 5. Pigułka zmian 4x1 ----------

internal class PillWidget : SfWidget() {
    @Composable
    override fun Body(context: Context, s: WSnapshot) {
        val alert = s.alerts.firstOrNull()
        val next = s.upcoming.firstOrNull { !ReminderPlanner.isLessons(it) && !it.allDay && it.end.isAfter(s.now) }
        val tall = LocalSize.current.height >= 90.dp
        Column(
            GlanceModifier.fillMaxSize().background(if (alert != null) Card else Bg).cornerRadius(if (tall) 22.dp else 28.dp).padding(horizontal = 14.dp, vertical = 6.dp)
                .clickable(actionStartActivity(open(context, if (alert == null) next else null))),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tall) {
                // Wysoka pigułka: wszystkie zmiany pod sobą i następne zajęcia na dole.
                val rows = ((LocalSize.current.height.value - 40f) / 20f).toInt().coerceIn(1, 8)
                s.alerts.take(rows).forEach { T(it.text, 13, Warn, bold = true) }
                if (next != null && s.alerts.size < rows) {
                    val running = !next.start.isAfter(s.now)
                    T((if (running) "Teraz: " else "Następne: ") + (if (running) "" else next.start.hm() + " ") + next.event.title + " · " + (if (running) "do ${next.end.hm()}" else "za ${WidgetPlan.span(s.now, next.start)}"), 13, Fg, bold = true)
                } else if (alert == null) T("Sharetime · brak zmian i zajęć", 13, Muted)
                return@Column
            }
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (alert != null) {
                    T("Zmiana", 12, Accent, bold = true)
                    Spacer(GlanceModifier.width(8.dp))
                    T(alert.text, 13, Warn, bold = true, modifier = GlanceModifier.defaultWeight())
                    if (s.alerts.size > 1) T("  +${s.alerts.size - 1}", 12, Muted, bold = true)
                } else if (next != null) {
                    val running = !next.start.isAfter(s.now)
                    T(if (running) "Teraz" else "Następne", 12, Accent, bold = true)
                    Spacer(GlanceModifier.width(8.dp))
                    T((if (running) "" else next.start.hm() + " ") + next.event.title, 13, Fg, bold = true, modifier = GlanceModifier.defaultWeight())
                    T(if (running) "do ${next.end.hm()}" else "za ${WidgetPlan.span(s.now, next.start)}", 12, Muted)
                } else {
                    T("Sharetime · brak zmian i zajęć", 13, Muted)
                }
            }
        }
    }
}

internal class PillWidgetReceiver : SfReceiver() { override val glanceAppWidget: GlanceAppWidget = PillWidget() }

// ---------- 6. Kartkówki i zadania 4x2 ----------

internal class TasksWidget : SfWidget() {
    @Composable
    override fun Body(context: Context, s: WSnapshot) = Shell(context) {
        Header("Kartkówki i zadania", if (s.tasks.isEmpty()) "" else "${s.tasks.size} w 14 dni")
        Spacer(GlanceModifier.height(2.dp))
        if (s.tasks.isEmpty()) { T("Nic na horyzoncie.", 13, Muted); return@Shell }
        val rows = ((LocalSize.current.height.value - 40f) / 22f).toInt().coerceIn(1, 8)
        s.tasks.take(rows).forEach { o ->
            val warn = o.date.toEpochDay() - s.today.toEpochDay() <= 1
            Row(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp).clickable(actionStartActivity(open(context, o))), verticalAlignment = Alignment.CenterVertically) {
                T(dayTag(o.date, s.today).cap(), 12, if (warn) Warn else Muted, bold = true, modifier = GlanceModifier.width(58.dp))
                T(o.event.title, 13, Fg, modifier = GlanceModifier.defaultWeight())
            }
        }
    }
}

internal class TasksWidgetReceiver : SfReceiver() { override val glanceAppWidget: GlanceAppWidget = TasksWidget() }

// ---------- 7. Szkoła: frekwencja i nowe oceny 4x2 (same liczby, bez ocen) ----------

internal class SchoolWidget : SfWidget() {
    @Composable
    override fun Body(context: Context, s: WSnapshot) = Shell(context) {
        Header("Szkoła (Librus)")
        Spacer(GlanceModifier.height(4.dp))
        if (s.kids.isEmpty()) { T("Połącz Librusa w Więcej > Librus.", 13, Muted); return@Shell }
        s.kids.forEach { k ->
            Row(GlanceModifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(GlanceModifier.width(4.dp).height(30.dp).cornerRadius(2.dp).background(GlanceColor(Color(k.colorArgb)))) {}
                Spacer(GlanceModifier.width(8.dp))
                Column(GlanceModifier.defaultWeight()) {
                    T(k.name, 14, Fg, bold = true)
                    T("pobrano ${k.fetchedAt}", 10, Muted)
                }
                Column(horizontalAlignment = Alignment.End) {
                    T("frekwencja " + (k.attendancePct?.let { "$it%" } ?: "brak"), 12, Fg, bold = true)
                    val extra = buildList {
                        if (k.newGrades > 0) add("nowe oceny: ${k.newGrades}")
                        if (k.unexcused > 0) add("nieusprawiedliwione: ${k.unexcused}")
                    }
                    T(if (extra.isEmpty()) "bez nowości" else extra.joinToString(" · "), 11, if (k.unexcused > 0) Warn else Muted)
                }
            }
        }
    }
}

internal class SchoolWidgetReceiver : SfReceiver() { override val glanceAppWidget: GlanceAppWidget = SchoolWidget() }

// ---------- 8. Wożenie 4x2: kto zawozi i odbiera ----------

internal class DriveWidget : SfWidget() {
    @Composable
    override fun Body(context: Context, s: WSnapshot) = Shell(context) {
        Header("Kto wiezie", "dziś i jutro")
        Spacer(GlanceModifier.height(2.dp))
        val trips = s.upcoming.filter { (it.date == s.today || it.date == s.today.plusDays(1)) && it.needsTransport && it.end.isAfter(s.now) }
        if (trips.isEmpty()) { T("Żadnych kursów na dziś i jutro.", 13, Muted); return@Shell }
        val rows = ((LocalSize.current.height.value - 40f) / 34f).toInt().coerceIn(1, 5)
        trips.take(rows).forEach { o ->
            val dep = o.departure
            val dropWarn = o.needsDropOff && o.dropOff == null && o.start.isAfter(s.now)
            val pickWarn = o.needsPickUp && o.pickUp == null
            val parts = buildList {
                if (o.needsDropOff && o.start.isAfter(s.now)) add("zawozi: " + (o.dropOff?.name ?: "nikt!"))
                if (o.needsPickUp) add("odbiera ${o.end.hm()}: " + (o.pickUp?.name ?: "nikt!"))
            }
            Column(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp).clickable(actionStartActivity(open(context, o)))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(dayTag(o.date, s.today).cap() + " " + (dep ?: o.start).hm(), 12, Accent, bold = true, modifier = GlanceModifier.width(76.dp))
                    T(o.event.title, 13, Fg, bold = true, modifier = GlanceModifier.defaultWeight())
                }
                if (parts.isNotEmpty()) T(parts.joinToString(" · "), 11, if (dropWarn || pickWarn) Warn else Muted)
            }
        }
    }
}

internal class DriveWidgetReceiver : SfReceiver() { override val glanceAppWidget: GlanceAppWidget = DriveWidget() }

// ---------- 9. Pod ręką 4x4: wszystko najważniejsze w jednym widżecie ----------

internal class HandyWidget : SfWidget() {
    @Composable
    override fun Body(context: Context, s: WSnapshot) = Shell(context) {
        AlertBar(context, s.alerts)
        val plan = WidgetPlan.plan(s.items, s.now)
        val line = plan.lines.firstOrNull()
        Row(GlanceModifier.fillMaxWidth()) {
            Column(GlanceModifier.defaultWeight().background(Card).cornerRadius(14.dp).padding(8.dp)) {
                if (line == null) { T(dayLabel(s.day, s.today), 11, Accent, bold = true); T("Nic w planie", 14, Fg, bold = true) }
                else {
                    T("${line.label} · ${line.countdown}", 11, Accent, bold = true, lines = 2)
                    T(line.title, 14, Fg, bold = true, lines = 2)
                }
            }
            Spacer(GlanceModifier.width(6.dp))
            Column(GlanceModifier.defaultWeight().background(Card).cornerRadius(14.dp).padding(8.dp)) {
                T("Kartkówki i zadania", 11, Accent, bold = true)
                T(if (s.tasks.isEmpty()) "brak" else "${s.tasks.size}", 20, Fg, bold = true)
                s.tasks.firstOrNull()?.let { T("${dayTag(it.date, s.today)}: ${it.event.title}", 10, Muted, lines = 1) }
            }
        }
        Spacer(GlanceModifier.height(6.dp))
        val trip = s.upcoming.firstOrNull { (it.date == s.today || it.date == s.today.plusDays(1)) && it.needsTransport && it.end.isAfter(s.now) }
        Row(GlanceModifier.fillMaxWidth()) {
            Column(GlanceModifier.defaultWeight().background(Card).cornerRadius(14.dp).padding(8.dp)) {
                T("Kto wiezie", 11, Accent, bold = true)
                if (trip == null) T("brak kursów", 13, Muted)
                else {
                    T("${dayTag(trip.date, s.today).cap()} ${(trip.departure ?: trip.start).hm()} ${trip.event.title}", 12, Fg, bold = true, lines = 1)
                    val who = when {
                        trip.needsDropOff && trip.dropOff == null && trip.start.isAfter(s.now) -> "zawozi: nikt!"
                        trip.needsDropOff && trip.start.isAfter(s.now) -> "zawozi: " + trip.dropOff!!.name
                        trip.needsPickUp -> "odbiera: " + (trip.pickUp?.name ?: "nikt!")
                        else -> ""
                    }
                    if (who.isNotBlank()) T(who, 11, if (who.endsWith("!")) Warn else Muted, bold = who.endsWith("!"))
                }
            }
            Spacer(GlanceModifier.width(6.dp))
            Column(GlanceModifier.defaultWeight().background(Card).cornerRadius(14.dp).padding(8.dp)) {
                T("Szkoła", 11, Accent, bold = true)
                if (s.kids.isEmpty()) T("brak Librusa", 13, Muted)
                else s.kids.take(2).forEach { k ->
                    T(k.name + ": " + (k.attendancePct?.let { "$it%" } ?: "–") + if (k.newGrades > 0) " · +${k.newGrades}" else "", 12, if (k.unexcused > 0) Warn else Fg, bold = k.unexcused > 0, lines = 1)
                }
            }
        }
        Spacer(GlanceModifier.height(6.dp))
        T(dayLabel(s.day, s.today), 12, Muted, bold = true)
        val rows = ((LocalSize.current.height.value - 250f - if (s.alerts.isEmpty()) 0f else 28f) / 22f).toInt().coerceIn(0, 8)
        s.items.filter { it !== line?.occ }.take(rows).forEach { TimeRow(context, it, s.now) }
        val tomorrow = s.forDay(s.day.plusDays(1)).filter { !ReminderPlanner.isLessons(it) }.firstOrNull()
        if (tomorrow != null) {
            Spacer(GlanceModifier.defaultWeight().height(2.dp))
            T("Jutro: ${if (tomorrow.allDay) "" else tomorrow.start.hm() + " "}${tomorrow.event.title}", 12, Muted, lines = 1)
        }
    }
}

internal class HandyWidgetReceiver : SfReceiver() { override val glanceAppWidget: GlanceAppWidget = HandyWidget() }
