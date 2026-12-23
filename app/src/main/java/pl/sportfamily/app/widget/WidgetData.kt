package pl.sportfamily.app.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.flow.MutableStateFlow
import pl.sportfamily.app.domain.Occurrence
import pl.sportfamily.app.domain.PlannerData
import pl.sportfamily.app.domain.Planner
import pl.sportfamily.app.domain.ReminderPlanner
import pl.sportfamily.app.domain.SchoolTasks
import pl.sportfamily.app.librus.LibrusChanges
import pl.sportfamily.app.librus.LibrusStats
import pl.sportfamily.app.librus.LibrusStore
import pl.sportfamily.app.ui.hm
import java.time.LocalDate
import java.time.LocalDateTime

/** Alarm na widżecie: odwołana lekcja, zastępstwo albo termin bez osoby, która wiezie. */
internal data class WAlert(val day: LocalDate, val text: String)

/** Podsumowanie szkoły dziecka do widżetu: tylko liczby, bez ocen i przedmiotów (ekran główny jest widoczny dla każdego). */
internal data class WKid(val name: String, val colorArgb: Int, val attendancePct: Int?, val unexcused: Int, val newGrades: Int, val fetchedAt: String)

/** Wszystko, czego potrzebują widżety, policzone raz na odświeżenie. */
internal data class WSnapshot(
    val now: LocalDateTime,
    /** Dzień pokazywany w widżetach "dziś" (dziś albo jutro, gdy dziś już nic) i jego pozycje. */
    val day: LocalDate,
    val items: List<Occurrence>,
    /** Terminy od dziś na 14 dni, po czasie. */
    val upcoming: List<Occurrence>,
    val alerts: List<WAlert>,
    val tasks: List<Occurrence>,
    val kids: List<WKid>,
) {
    val today: LocalDate get() = now.toLocalDate()
    fun forDay(d: LocalDate) = upcoming.filter { it.overlapsDay(d) }
}

internal object WidgetData {
    fun snapshot(c: Context, data: PlannerData, now: LocalDateTime): WSnapshot {
        val today = now.toLocalDate()
        val (day, items) = ReminderPlanner.widgetItems(data, now)
        val upcoming = Planner.occurrences(data, today, today.plusDays(14)).sortedWith(compareBy({ it.date }, { it.start }))
        val accounts = data.children.mapNotNull { ch -> LibrusStore.load(c, ch.id)?.let { ch to it } }

        val alerts = ArrayList<WAlert>()
        val tomorrow = today.plusDays(1)
        val many = accounts.size > 1
        val seen = HashSet<String>()
        for ((ch, acc) in accounts) {
            for (chg in acc.data.changes) {
                val d = runCatching { LocalDate.parse(chg.date) }.getOrNull() ?: continue
                if (d != today && d != tomorrow) continue
                // Lekcja, na którą dziecko nie chodzi (zwolnienie, grupa), nie daje alarmu.
                if (pl.sportfamily.app.domain.HiddenLessons.isHiddenByNumber(data, ch.id, d, chg.number, chg.subject)) continue
                val label = if (chg.kind == pl.sportfamily.app.librus.LibrusLessonChange.CANCELLED) "Odwołane" else "Zastępstwo"
                val text = "$label: ${chg.number}.${if (chg.subject.isNotBlank()) " ${chg.subject}" else ""}, ${if (d == today) "dziś" else "jutro"}" + if (many) " (${ch.name})" else ""
                if (seen.add(text)) alerts += WAlert(d, text)
            }
        }
        // Termin, na który nikt nie wiezie, w najbliższych dwóch dniach.
        upcoming.filter { (it.date == today || it.date == tomorrow) && it.needsDropOff && it.dropOff == null && it.start.isAfter(now) }
            .forEach { alerts += WAlert(it.date, "Nikt nie wiezie: ${it.event.title} o ${it.start.hm()}") }

        val tasks = upcoming.filter { SchoolTasks.isTask(it.event) && it.end.isAfter(now) }

        val weekAgo = today.minusDays(7).toString()
        val kids = accounts.map { (ch, acc) ->
            val att = LibrusStats.attendance(acc.data.attendance)
            WKid(
                ch.name, ch.colorArgb, att.percent, LibrusStats.unexcused(acc.data.attendance),
                LibrusStats.current(acc.data.grades).count { it.date >= weekAgo }, acc.fetchedAt,
            )
        }
        return WSnapshot(now, day, items, upcoming, alerts.sortedBy { it.day }, tasks, kids)
    }
}

/** Zmienia się przy każdym odświeżeniu, żeby widżety przeliczyły "teraz". */
internal object WidgetTicks {
    val value = MutableStateFlow(0L)
}

internal object Widgets {
    private fun all(): List<GlanceAppWidget> = listOf(
        NowWidget(), TimelineWidget(), BentoWidget(), WeekWidget(), PillWidget(), TasksWidget(), SchoolWidget(), DriveWidget(),
    )

    /** Pozostałe widżety (nowe) są na ekranie głównym: wtedy planowanie tyka co minutę. */
    suspend fun anyPlaced(context: Context): Boolean {
        val m = GlanceAppWidgetManager(context)
        return runCatching {
            m.getGlanceIds(TodayWidget::class.java).isNotEmpty() || all().any { m.getGlanceIds(it.javaClass).isNotEmpty() }
        }.getOrDefault(false)
    }

    suspend fun refreshAll(context: Context) {
        WidgetTicks.value.value = System.currentTimeMillis()
        runCatching { TodayWidget.refresh(context) }
        all().forEach { runCatching { it.updateAll(context) } }
    }
}
