package pl.sportfamily.app.ui.school

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.SchoolKind
import pl.sportfamily.app.domain.Planner
import pl.sportfamily.app.domain.PlannerData
import pl.sportfamily.app.domain.SchoolCalendar
import pl.sportfamily.app.librus.LibrusData
import pl.sportfamily.app.librus.LibrusGrade
import pl.sportfamily.app.librus.LibrusLesson
import pl.sportfamily.app.librus.LibrusParser
import pl.sportfamily.app.librus.LibrusStats
import pl.sportfamily.app.librus.LibrusTimetable
import pl.sportfamily.app.ui.components.FilterChip
import pl.sportfamily.app.ui.components.SfCard
import pl.sportfamily.app.ui.components.ToneChip
import pl.sportfamily.app.ui.more.MoreDrawer
import pl.sportfamily.app.ui.theme.Sf
import pl.sportfamily.app.ui.theme.Tone

private val PL = Locale.forLanguageTag("pl")
private val dayName = DateTimeFormatter.ofPattern("EE", PL)
private val dayMonth = DateTimeFormatter.ofPattern("d MMM", PL)
private val weekDays = listOf("Poniedziałek", "Wtorek", "Środa", "Czwartek", "Piątek", "Sobota", "Niedziela")
private val monthNames = listOf("sty", "lut", "mar", "kwi", "maj", "cze", "lip", "sie", "wrz", "paź", "lis", "gru")

private fun shortDate(iso: String): String = runCatching { LocalDate.parse(iso).format(dayMonth) }.getOrDefault(iso)

@Composable
private fun muted(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)

@Composable
private fun Drawer(title: String, summary: String, open: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    MoreDrawer(title, summary, startOpen = open) {
        SfCard(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

@Composable
internal fun SchoolSections(
    data: PlannerData,
    school: LibrusData,
    childId: Long,
    today: LocalDate,
    onGrade: (LibrusGrade) -> Unit,
) {
    val semester = school.grades.maxOfOrNull { it.semester }?.coerceIn(1, 2) ?: 1
    val roman = if (semester == 1) "I" else "II"
    val inSemester = school.grades.filter { it.semester == semester }
    val subjects = LibrusParser.bySubject(inSemester)
    val average = LibrusStats.average(inSemester)

    Drawer("Średnia ocen", "Semestr $roman: ${LibrusStats.format(average)}", open = true) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(LibrusStats.format(average), style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.ExtraBold), modifier = Modifier.weight(1f))
            LibrusStats.monthChange(inSemester, today)?.let { d ->
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        (if (d >= 0) "▲ " else "▼ ") + LibrusStats.format(kotlin.math.abs(d)),
                        color = if (d >= 0) Sf.colors.school.main else Sf.colors.error.main, fontWeight = FontWeight.Bold,
                    )
                    muted("przez 30 dni")
                }
            }
        }
        muted("Średnia ważona z ocen bieżących; plus to 0,5, minus to 0,25.")
        val last = LibrusStats.current(inSemester).sortedByDescending { it.date }.take(6)
        if (last.isEmpty()) muted("Brak ocen.") else {
            muted("Ostatnie oceny")
            GradeRow(last, onGrade, withSubject = true)
        }
    }

    SubjectsDrawer(school.grades, semester, onGrade)

    val summary = school.grades.filter { it.kind.isNotEmpty() }
    Drawer("Oceny proponowane i końcowe", if (summary.isEmpty()) "jeszcze brak" else "${summary.size}") {
        if (summary.isEmpty()) muted("Librus nie ma jeszcze ocen przewidywanych, śródrocznych ani rocznych.")
        LibrusParser.bySubject(summary).forEach { (subject, grades) ->
            Text(subject, fontWeight = FontWeight.Bold)
            grades.sortedBy { it.kind }.forEach { g ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GradeBox(g, onGrade)
                    Text(g.kind)
                }
            }
        }
    }

    val monthly = LibrusStats.monthly(inSemester)
    Drawer("Średnia w semestrze", if (monthly.size < 2) "za mało danych" else "wykres") {
        if (monthly.size < 2) muted("Wykres pojawi się, gdy będą oceny z co najmniej dwóch miesięcy.")
        else {
            Line(monthly.map { it.second }, Sf.colors.accent, Modifier.fillMaxWidth().height(110.dp).semantics {
                contentDescription = monthly.joinToString { "${monthNames[it.first - 1]} ${LibrusStats.format(it.second)}" }
            })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                monthly.forEach { (m, v) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        muted(monthNames[m - 1])
                        Text(LibrusStats.format(v), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }

    Drawer("Przedmioty, trend", "przedmiotów: ${subjects.size}") {
        if (subjects.isEmpty()) muted("Brak ocen.")
        subjects.forEach { (subject, grades) ->
            val trend = LibrusStats.monthly(grades).map { it.second }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(subject, Modifier.weight(1f))
                if (trend.size > 1) Line(
                    trend,
                    if (trend.last() >= trend[trend.size - 2]) Sf.colors.school.main else Sf.colors.error.main,
                    Modifier.width(70.dp).height(22.dp),
                )
                Text(LibrusStats.format(LibrusStats.average(grades)), Modifier.widthIn(min = 52.dp).padding(start = 10.dp), fontWeight = FontWeight.Bold)
            }
        }
    }

    AttendanceDrawer(school)
}

@Composable
private fun gradeTone(grade: String): Tone {
    val v = LibrusStats.value(grade) ?: return Sf.colors.neutral
    return when {
        v >= 3.75 -> Sf.colors.school
        v >= 2.75 -> Sf.colors.important
        else -> Sf.colors.error
    }
}

@Composable
private fun GradeBox(g: LibrusGrade, onClick: (LibrusGrade) -> Unit) {
    val tone = gradeTone(g.grade)
    Box(
        Modifier
            .heightIn(min = 40.dp)
            .widthIn(min = 40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(tone.container)
            .clickable(onClickLabel = "Szczegóły oceny") { onClick(g) }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(g.grade, color = tone.onContainer, fontWeight = FontWeight.ExtraBold) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GradeRow(grades: List<LibrusGrade>, onGrade: (LibrusGrade) -> Unit, withSubject: Boolean = false) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        grades.forEach { g ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GradeBox(g, onGrade)
                if (withSubject) muted(g.subject.take(8))
            }
        }
    }
}

@Composable
private fun SubjectsDrawer(all: List<LibrusGrade>, current: Int, onGrade: (LibrusGrade) -> Unit) {
    // 0 = cały rok.
    var shown by rememberSaveable { mutableIntStateOf(current) }
    val grades = LibrusStats.current(all)
    val count = grades.count { shown == 0 || it.semester == shown }
    Drawer("Oceny z przedmiotów", "ocen: $count", open = true) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(1 to "Semestr I", 2 to "Semestr II", 0 to "Cały rok").forEach { (value, label) ->
                FilterChip(selected = shown == value, onClick = { shown = value }, label = { Text(label) }, modifier = Modifier.heightIn(min = 40.dp))
            }
        }
        if (count == 0) muted(if (shown == 2) "W semestrze II nie ma jeszcze ocen." else "Brak ocen.")
        else LibrusParser.bySubject(grades.filter { shown == 0 || it.semester == shown }).forEach { (subject, list) ->
            Row(Modifier.padding(top = 6.dp)) {
                Text(subject, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                Text(LibrusStats.format(LibrusStats.average(list)), fontWeight = FontWeight.ExtraBold)
            }
            if (shown == 0) {
                listOf(1, 2).forEach { s ->
                    val part = list.filter { it.semester == s }
                    muted(if (s == 1) "Semestr I, średnia: ${LibrusStats.format(LibrusStats.average(part))}" else "Semestr II, średnia: ${LibrusStats.format(LibrusStats.average(part))}")
                    if (part.isEmpty()) muted("brak ocen") else GradeRow(part, onGrade)
                }
            } else GradeRow(list, onGrade)
        }
        if (count > 0) muted("Stuknij ocenę, aby zobaczyć szczegóły.")
    }
}

@Composable
private fun AttendanceDrawer(school: LibrusData) {
    val stats = LibrusStats.attendance(school.attendance)
    val summary = when {
        "frekwencja" in school.unavailable -> "niedostępna"
        stats.percent == null -> "brak wpisów"
        else -> "obecność ${stats.percent}%"
    }
    Drawer("Frekwencja", summary) {
        if (stats.total == 0) muted("Brak wpisów o frekwencji.")
        else {
            Text("Obecność na ${stats.present} z ${stats.total} wpisów")
            stats.byType.forEach { (type, n) ->
                Row { Text(type, Modifier.weight(1f)); Text("$n", fontWeight = FontWeight.Bold) }
            }
            val absences = school.attendance.filter { !it.presence }.sortedByDescending { it.date }.take(10)
            if (absences.isNotEmpty()) muted("Ostatnie nieobecności")
            absences.forEach { a ->
                muted(listOf(shortDate(a.date), "lekcja ${a.lessonNo}", a.subject, a.type).filter { it.isNotBlank() }.joinToString(", "))
            }
        }
    }
}

@Composable
private fun Line(values: List<Double>, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val min = values.min() - 0.1
        val span = (values.max() + 0.1 - min)
        val pad = 4.dp.toPx()
        val points = values.mapIndexed { i, v ->
            Offset(
                pad + (size.width - 2 * pad) * i / (values.size - 1),
                (pad + (size.height - 2 * pad) * (1 - (v - min) / span)).toFloat(),
            )
        }
        val path = Path().apply {
            moveTo(points.first().x, points.first().y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        }
        drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(color, pad, points.last())
    }
}

/** Szczegóły jednej oceny: za co, waga, data, nauczyciel, komentarz. */
@Composable
internal fun GradeDialog(g: LibrusGrade, onClose: () -> Unit) {
    val rows = listOf(
        "Rodzaj" to g.kind,
        "Za co" to g.category,
        "Komentarz" to g.comment,
        "Waga" to if (g.weight > 0) "${g.weight}" else "",
        "Do średniej" to if (g.counts && g.kind.isEmpty()) "tak" else "nie",
        "Data" to shortDate(g.date),
        "Semestr" to if (g.semester == 1) "I" else if (g.semester == 2) "II" else "",
        "Nauczyciel" to g.teacher,
    ).filter { it.second.isNotBlank() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("${g.subject}: ${g.grade}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rows.forEach { (label, value) -> Column { muted(label); Text(value) } }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Zamknij") } },
    )
}
