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
    onApplyLessons: (List<LibrusTimetable.Change>) -> Unit,
    canUndo: Boolean,
    onUndoLessons: () -> Unit,
    autoPlan: Boolean,
    onAutoPlan: (Boolean) -> Unit,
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

    Drawer("Ten tydzień", "Kartkówki, dni wolne i wyjścia", open = true) { WeekSection(data, school, childId, today) }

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

    val notes = LibrusStats.notes(school, semester, today)
    Drawer("Do uwagi", if (notes.isEmpty()) "nic pilnego" else "${notes.size}", open = notes.isNotEmpty()) {
        if (notes.isEmpty()) muted("Nic nie wymaga uwagi.")
        notes.forEach { n ->
            Column {
                ToneChip(n.label, if (n.urgent) Sf.colors.important else Sf.colors.error)
                Text(n.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }

    AttendanceDrawer(school)

    val homework = school.homework.sortedBy { it.due }
    val open = homework.filter { it.due >= today.toString() }
    Drawer("Zadania domowe", if ("zadania domowe" in school.unavailable) "niedostępne" else "do oddania: ${open.size}") {
        val shown = open + homework.filter { it.due < today.toString() }.takeLast(5).reversed()
        if (shown.isEmpty()) muted("Brak zadań.")
        shown.forEach { h ->
            Column {
                Text(h.topic.ifBlank { "Zadanie" }, fontWeight = FontWeight.Bold)
                if (h.text.isNotBlank()) Text(h.text, style = MaterialTheme.typography.bodyMedium)
                muted(listOf("termin ${shortDate(h.due)}" + if (h.due < today.toString()) " (minął)" else "", h.teacher).filter { it.isNotBlank() }.joinToString(", "))
            }
        }
    }

    val upcoming = LibrusStats.upcoming(school.events, today)
    Drawer("Terminarz", if ("terminarz" in school.unavailable) "niedostępny" else "nadchodzące: ${upcoming.size}") {
        if (upcoming.isEmpty()) muted("Brak nadchodzących terminów.")
        upcoming.forEach { e ->
            DatedRow(
                LocalDate.parse(e.date),
                listOf(e.category, e.subject).filter { it.isNotBlank() }.joinToString(": ").ifBlank { "Termin" },
                listOf(e.content, e.time, e.teacher).filter { it.isNotBlank() }.joinToString(", "),
            )
        }
    }

    TimetableDrawer(data, school.timetable, "plan lekcji" in school.unavailable, childId, today, onApplyLessons, canUndo, onUndoLessons, autoPlan, onAutoPlan)
}

private data class Soon(val date: LocalDate, val title: String, val detail: String)

/** Pasek pięciu najbliższych dni szkolnych i najbliższe kartkówki (Librus i wpisy z kalendarza). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WeekSection(data: PlannerData, school: LibrusData, childId: Long, today: LocalDate) {
    val days = generateSequence(today) { it.plusDays(1) }.filter { it.dayOfWeek.value <= 5 }.take(5).toList()
    val occurrences = remember(data, today, childId) {
        Planner.occurrences(data, today, today.plusDays(30)).filter { o -> o.children.any { it.id == childId } && o.event.category == Category.SCHOOL }
    }
    // Wpisy dodane z Librusa są już na liście z Librusa, więc ich tu nie dublujemy.
    val fromCalendar = occurrences.filter { !pl.sportfamily.app.librus.LibrusCalendar.isOurs(it.event) }.filter { it.event.schoolKind == SchoolKind.QUIZ || it.event.schoolKind == SchoolKind.TEST }
        .map { Soon(it.date, it.event.title, it.event.notes) }
    val fromLibrus = LibrusStats.upcoming(school.events, today, 40).filter(LibrusStats::isTest).mapNotNull { e ->
        val date = runCatching { LocalDate.parse(e.date) }.getOrNull() ?: return@mapNotNull null
        Soon(date, listOf(e.category, e.subject).filter { it.isNotBlank() }.joinToString(": "), e.content)
    }
    val tests = (fromLibrus + fromCalendar).sortedBy { it.date }
    val outings = occurrences.filter { it.event.schoolKind == SchoolKind.OUTING }.map { it.date }.toSet()
    val off = data.daysOff(today, days.last())

    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        days.forEach { d ->
            val marks = listOfNotNull(
                Sf.colors.accent.takeIf { tests.any { it.date == d } }?.let { it to "kartkówka" },
                Sf.colors.school.main.takeIf { d in off }?.let { it to "wolne" },
                Sf.colors.extra.main.takeIf { d in outings }?.let { it to "wyjście" },
            )
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .then(if (d == today) Modifier.border(2.dp, Sf.colors.accent, RoundedCornerShape(14.dp)) else Modifier)
                    .semantics(mergeDescendants = true) { contentDescription = "${d.format(dayMonth)} ${marks.joinToString { it.second }}" }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                muted(d.format(dayName))
                Text("${d.dayOfMonth}", fontWeight = FontWeight.Bold)
                Row(Modifier.height(8.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    marks.forEach { Dot(it.first) }
                }
            }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf("kartkówka" to Sf.colors.accent, "dzień wolny" to Sf.colors.school.main, "wyjście" to Sf.colors.extra.main).forEach { (label, color) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Dot(color); muted(label) }
        }
    }
    muted("Najbliższe kartkówki i sprawdziany", Modifier.padding(top = 4.dp))
    if (tests.isEmpty()) muted("Brak zapowiedzianych.")
    tests.take(4).forEach {
        DatedRow(it.date, it.title, it.detail, tag = if (it.date == today) "dziś" else if (it.date == today.plusDays(1)) "jutro" else null)
    }
}

@Composable
private fun Dot(color: Color) = Box(Modifier.size(8.dp).clip(CircleShape).background(color))

@Composable
private fun DatedRow(date: LocalDate, title: String, detail: String, tag: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.width(48.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("${date.dayOfMonth}", fontWeight = FontWeight.Bold)
            muted(monthNames[date.monthValue - 1])
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold)
            if (detail.isNotBlank()) muted(detail)
        }
        if (tag != null) ToneChip(tag, Sf.colors.important)
    }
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
private fun TimetableDrawer(
    data: PlannerData,
    lessons: List<LibrusLesson>,
    unavailable: Boolean,
    childId: Long,
    today: LocalDate,
    onApply: (List<LibrusTimetable.Change>) -> Unit,
    canUndo: Boolean,
    onUndo: () -> Unit,
    auto: Boolean,
    onAuto: (Boolean) -> Unit,
) {
    var confirm by remember { mutableStateOf(false) }
    val period = remember(today) { LibrusTimetable.period(today) }
    val result = remember(lessons, data.events, data.eventChildren, childId, today) {
        LibrusTimetable.merge(lessons, data.events, data.eventChildren, childId, period.first, period.second)
    }
    Drawer("Plan lekcji", if (unavailable) "niedostępny" else if (lessons.isEmpty()) "brak" else "z Librusa") {
        if (lessons.isEmpty()) muted("Librus nie podał planu na ten ani przyszły tydzień.")
        lessons.groupBy { it.day }.toSortedMap().forEach { (day, list) ->
            Text(weekDays[day - 1], fontWeight = FontWeight.Bold)
            list.forEach { muted("${it.number}. ${it.from}-${it.to}  ${it.subject}") }
        }
        if (lessons.isNotEmpty()) {
            if (result.save.isEmpty()) muted("Kalendarz ma już ten plan.")
            else Button(onClick = { confirm = true }) { Text("Wstaw plan do kalendarza") }
        }
        if (lessons.isNotEmpty() || auto) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Aktualizuj plan automatycznie")
                    muted("Po pobraniu z Librusa plan sam się poprawi (też w nowym roku szkolnym), gdy ta sama zmiana pojawi się w dwóch pobraniach.")
                }
                Switch(checked = auto, onCheckedChange = onAuto)
            }
        }
        if (canUndo) {
            muted("Plan z Librusa jest wstawiony. Cofnięcie przywróci poprzednie bloki.")
            TextButton(onClick = onUndo) { Text("Cofnij wstawienie planu") }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Wstawić plan lekcji?") },
        text = {
            val preview = LibrusTimetable.preview(lessons, data.events, data.eventChildren, childId, period.first)
            val doubles = LibrusTimetable.possibleDuplicates(result.days, data.events, data.eventChildren, childId, period.first)
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Lekcje w blokach \"Szkoła\" zostaną zastąpione. Wyjścia, kartkówki i sprawdziany zostają. Zmianę można potem cofnąć.")
                preview.forEach { d ->
                    Column {
                        Text(weekDays[d.day - 1], fontWeight = FontWeight.Bold)
                        muted("Teraz: " + d.now.joinToString("; ").ifBlank { "brak" })
                        muted("Po: ${d.after}")
                    }
                }
                if (doubles.isNotEmpty()) Text(
                    "Uwaga, te wpisy zostaną obok nowych i mogą się powtarzać: ${doubles.joinToString(", ")}.",
                    color = Sf.colors.error.main,
                )
            }
        },
        confirmButton = { TextButton(onClick = { confirm = false; onApply(result.save); onAuto(true) }) { Text("Wstaw i aktualizuj automatycznie") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Anuluj") } },
    )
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
