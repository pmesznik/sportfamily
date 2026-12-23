package pl.sportfamily.app.ui.event

import androidx.compose.foundation.layout.Box
import pl.sportfamily.app.ui.components.AppIcons
import pl.sportfamily.app.ui.components.SfIcon

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pl.sportfamily.app.domain.Occurrence
import pl.sportfamily.app.domain.Planner
import pl.sportfamily.app.domain.PlannerData
import pl.sportfamily.app.ui.WeekdayShort
import pl.sportfamily.app.ui.components.IconBadge
import pl.sportfamily.app.ui.components.KidChip
import pl.sportfamily.app.ui.components.ProgressBar
import pl.sportfamily.app.ui.components.SectionHeader
import pl.sportfamily.app.ui.components.SfCard
import pl.sportfamily.app.ui.components.SquareCheck
import pl.sportfamily.app.ui.components.ToneChip
import pl.sportfamily.app.ui.components.categoryLabel
import pl.sportfamily.app.ui.components.eventIcon
import pl.sportfamily.app.ui.components.schoolKindLabel
import pl.sportfamily.app.ui.hm
import pl.sportfamily.app.ui.longLabel
import pl.sportfamily.app.ui.shortLabel
import pl.sportfamily.app.ui.minutesLabel
import pl.sportfamily.app.ui.theme.Sf
import pl.sportfamily.app.ui.today.openNavigation
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EventDetailScreen(
    data: PlannerData,
    eventId: Long,
    day: LocalDate,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onToggleCheck: (Long, LocalDate) -> Unit,
    onCancelOccurrence: () -> Unit,
    onDelete: () -> Unit,
    /** Rozdziela zajęcie wielodniowe na osobne zajęcia po jednym na dzień. */
    onSplit: () -> Unit = {},
    onSetOverride: (Long?, Long?, Int?, Int?, String?, Boolean?, Boolean) -> Unit = { _, _, _, _, _, _, _ -> },
    /** Nowa kartkówka, sprawdzian, praca domowa lub projekt dla dzieci z bloku Szkoła. */
    onAddSchoolTask: (pl.sportfamily.app.data.EventEntity, List<Long>) -> Unit = { _, _ -> },
    onOpenOccurrence: (Occurrence) -> Unit = {},
) {
    var lessonMenu by remember { mutableStateOf<pl.sportfamily.app.domain.Lesson?>(null) }
    var hideLesson by remember { mutableStateOf<pl.sportfamily.app.domain.Lesson?>(null) }
    val dayOcc = remember(data, day) { Planner.occurrences(data, day, day) }
    // Najpierw termin z całego dnia: tylko tam widać pobyt na miejscu między zajęciami i lekcje opuszczone przez wyjście.
    val occ: Occurrence? = remember(data, eventId, day) {
        dayOcc.firstOrNull { it.event.id == eventId } ?: Planner.occurrences(data.copy(events = data.events.filter { it.id == eventId }), day, day).firstOrNull()
    }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmSplit by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }
    var changingDay by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val sf = Sf.colors

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(onClick = onBack) { SfIcon(AppIcons.wstecz, "Wstecz") } },
                actions = {
                    if (occ != null) {
                        IconButton(onClick = onEdit) { SfIcon(AppIcons.edytuj, "Edytuj") }
                        IconButton(onClick = { confirmDelete = true }) { SfIcon(AppIcons.usun, "Usuń") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        if (occ == null) {
            Text("Tego terminu już nie ma.", Modifier.padding(pad).padding(24.dp))
            return@Scaffold
        }
        val e = occ.event
        val tone = sf.of(e.category)
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 32.dp)
        ) {
            ToneChip(e.schoolKind?.let { schoolKindLabel(it) } ?: categoryLabel(e.category), tone, eventIcon(e))
            Text(e.title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 10.dp))
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                occ.attendees.forEach { KidChip(it) }
            }

            SfCard(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    val whenText = when {
                        occ.allDay && occ.multiDay -> "${occ.start.toLocalDate().shortLabel()} do ${occ.end.toLocalDate().shortLabel()}, cały dzień"
                        occ.allDay -> "${day.longLabel()}, cały dzień"
                        occ.multiDay -> "${occ.start.toLocalDate().shortLabel()} ${occ.start.hm()} do ${occ.end.toLocalDate().shortLabel()} ${occ.end.hm()}"
                        else -> "${day.longLabel()}, ${occ.start.hm()} do ${occ.end.hm()}"
                    }
                    Detail(AppIcons.wyjazd, whenText, occ.departure?.let { "Wyjazd ${it.hm()} (${e.travelMinutes} min dojazdu + ${e.bufferMinutes} min zapasu)" })
                    if (e.repeatDays != 0) {
                        val days = (0..6).filter { e.repeatDays and (1 shl it) != 0 }.joinToString(", ") { WeekdayShort[it] }
                        Detail(AppIcons.powtarzanie, (if (e.repeatEveryWeeks > 1) "Co ${e.repeatEveryWeeks} tygodnie" else "Co tydzień") + ": $days", e.repeatUntilDay?.let { "do ${LocalDate.ofEpochDay(it).shortLabel()}" })
                    }
                    if (e.placeName.isNotBlank() || e.address.isNotBlank()) {
                        Detail(AppIcons.miejsce, e.placeName.ifBlank { e.address }, e.address.takeIf { e.placeName.isNotBlank() && it.isNotBlank() })
                    }
                    val lessons = remember(e.notes, occ.skippedLessons) { if (e.category == pl.sportfamily.app.data.Category.SCHOOL) occ.lessonList else emptyList() }
                    if (lessons.isNotEmpty()) {
                        val now = java.time.LocalDateTime.now()
                        Text("Lekcje (${lessons.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val kids = occ.children.map { it.id }.toSet()
                        val allChanges by pl.sportfamily.app.librus.LibrusChanges.state.collectAsState()
                        val lessonChanges = remember(allChanges, kids, day, lessons) { pl.sportfamily.app.librus.LibrusChanges.forDay(allChanges, kids, day, lessons) }
                        pl.sportfamily.app.ui.components.LessonList(
                            lessons, if (day == now.toLocalDate()) now.hour * 60 + now.minute else null,
                            badges = { l -> pl.sportfamily.app.domain.SchoolTasks.forLesson(l, day, kids, dayOcc).mapNotNull { it.event.schoolKind }.map { pl.sportfamily.app.domain.SchoolTasks.label(it) } + occ.awayByLesson[l.number].orEmpty().map { "$it poza szkołą" } },
                            changes = { l -> lessonChanges[l.number] },
                            onLessonClick = { lessonMenu = it },
                            onLessonLongClick = { hideLesson = it },
                        )
                        Text("Stuknij przedmiot, żeby dodać kartkówkę, sprawdzian, pracę domową albo projekt. Przytrzymaj, jeśli dziecko nie chodzi na tę lekcję.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (e.notes.isNotBlank()) Detail(AppIcons.notatki, e.notes, null)
                }
            }

            val repeating = occ.event.repeatDays != 0
            if (occ.needsTransport || occ.noTransport || occ.dropOff != null || occ.pickUp != null || (repeating && data.persons.isNotEmpty())) {
                val transportSummary = if (occ.noTransport) "Nie dotyczy" else listOfNotNull(
                    if (occ.stayFrom == null) "Tam: ${occ.dropOff?.name ?: if (occ.needsDropOff) "brak!" else "-"}" else null,
                    if (occ.stayFor == null) "Powrót: ${occ.pickUp?.name ?: if (occ.needsPickUp) "brak!" else "-"}" else null,
                ).joinToString(" · ").let { if (it == "Tam: - · Powrót: -") "Nie ustawiono" else it }.ifBlank { "Szczegóły" }
                pl.sportfamily.app.ui.more.MoreDrawer("Transport", transportSummary,
                    startOpen = (occ.needsDropOff && occ.dropOff == null) || (occ.needsPickUp && occ.pickUp == null) || occ.changedThisDay) {
                    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (occ.changedThisDay) ToneChip("Zmiana tylko na ten dzień", sf.important, AppIcons.zmianaTerminu)
                        if (occ.stayFrom != null || occ.stayFor != null) {
                            Detail(AppIcons.wyjazd, "To samo miejsce: ${occ.event.placeName}",
                                listOfNotNull(occ.stayFrom?.let { "Dziecko jest już na miejscu po: $it, bez dojazdu" }, occ.stayFor?.let { "Zostaje na miejscu na: $it, bez odbioru" }).joinToString(". "))
                        }
                        if (occ.noTransport) {
                            Detail(AppIcons.transport, "Transport nie dotyczy",
                                if (occ.changedThisDay && !occ.event.noTransport) "Tylko w tym dniu: bez wyjazdu i przypomnień o przewozie."
                                else "Bez wyjazdu, przypomnień i ostrzeżeń o przewozie.")
                        } else {
                            if (occ.stayFrom == null) TransportRow("Tam", occ.dropOff, occ.departure?.hm()?.let { "wyjazd $it" }, warn = occ.needsDropOff, notApplicable = occ.dropOffNA)
                            if (occ.stayFor == null) TransportRow("Powrót", occ.pickUp, "odbiór ${occ.end.hm()}", warn = occ.needsPickUp, notApplicable = occ.pickUpNA)
                        }
                        if (occ.alsoTake.isNotBlank()) Detail(AppIcons.zabierzTez, "Zabierz też: ${occ.alsoTake}", null)
                        if (repeating && data.persons.isNotEmpty()) {
                            OutlinedButton(onClick = { changingDay = true }, shape = RoundedCornerShape(12.dp)) {
                                Text(if (occ.changedThisDay) "Zmień lub cofnij zmianę na ten dzień" else "Zmień na ten dzień")
                            }
                        }
                    }
                }
            }

            if (e.coachName.isNotBlank() || e.coachPhone.isNotBlank()) {
                pl.sportfamily.app.ui.more.MoreDrawer("Trener", e.coachName.ifBlank { e.coachPhone }) {
                    Column(Modifier.padding(top = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(AppIcons.trener, sf.brand)
                        Column(Modifier.padding(start = 12.dp).weight(1f)) {
                            Text(e.coachName.ifBlank { "Trener" }, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                            if (e.coachPhone.isNotBlank()) Text(e.coachPhone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (e.coachPhone.isNotBlank()) IconButton(onClick = { pl.sportfamily.app.ui.dial(context, e.coachPhone) }) {
                            SfIcon(AppIcons.telefon, "Zadzwoń do trenera", tint = sf.brand.main)
                        }
                    }
                    }
                }
            }

            if (occ.checklist.isNotEmpty()) {
                SectionHeader("Lista rzeczy")
                Box(Modifier.fillMaxWidth()) {
                SfCard(Modifier.fillMaxWidth(), padding = PaddingValues(start = 4.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)) {
                    Row(Modifier.padding(start = 12.dp, bottom = 4.dp)) {
                        Text("Spakowane", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        Text("${occ.checklistDone} z ${occ.checklist.size}", style = MaterialTheme.typography.labelLarge)
                    }
                    ProgressBar(occ.checklistDone / occ.checklist.size.toFloat(), sf.school.main, Modifier.fillMaxWidth().padding(start = 12.dp, bottom = 4.dp))
                    occ.checklist.forEach { item ->
                        val checked = item.id in occ.checkedIds
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SquareCheck(checked, { onToggleCheck(item.id, day) }, item.text)
                            Text(item.text, style = MaterialTheme.typography.bodyMedium,
                                color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                pl.sportfamily.app.ui.components.ConfettiOverlay(occ.checklistDone == occ.checklist.size, Modifier.matchParentSize())
                }
            }

            Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (e.address.isNotBlank() || e.placeName.isNotBlank()) {
                    Button(
                        onClick = { openNavigation(context, e.address.ifBlank { e.placeName }) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp),
                    ) { SfIcon(AppIcons.nawigacja, null, Modifier.size(20.dp)); Text("  Nawiguj") }
                }
                if (pl.sportfamily.app.domain.EventSplit.canSplit(e)) {
                    OutlinedButton(
                        onClick = { confirmSplit = true },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp),
                    ) { SfIcon(AppIcons.zmianaTerminu, null, Modifier.size(20.dp)); Text("  Rozdziel na dni") }
                }
                if (e.repeatDays != 0) {
                    OutlinedButton(
                        onClick = { confirmCancel = true },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp),
                    ) { SfIcon(AppIcons.odwolane, null, Modifier.size(20.dp)); Text("  Odwołaj ten") }
                }
            }
        }
    }

    val hl = hideLesson
    if (hl != null && occ != null && (e0IsLessons(occ))) {
        HideLessonDialog(hl, day, occ.children, pl.sportfamily.app.domain.Lessons.parse(occ.event.notes), onDismiss = { hideLesson = null })
    }
    val lm = lessonMenu
    if (lm != null && occ != null) {
        val kids = occ.children.map { it.id }
        LessonTaskDialog(
            lesson = lm, day = day,
            existing = pl.sportfamily.app.domain.SchoolTasks.forLesson(lm, day, kids.toSet(), dayOcc),
            onOpen = { lessonMenu = null; onOpenOccurrence(it) },
            onDismiss = { lessonMenu = null },
            onSave = { kind, scope ->
                lessonMenu = null
                onAddSchoolTask(pl.sportfamily.app.domain.SchoolTasks.newTask(kind, lm, day, scope), kids)
            },
        )
    }
    if (changingDay && occ != null) {
        val ov = data.overrides.firstOrNull { it.eventId == occ.event.id && it.day == day.toEpochDay() }
        var drop by remember { mutableStateOf(ov?.dropOffPersonId) }
        var pick by remember { mutableStateOf(ov?.pickUpPersonId) }
        val baseStart = occ.dayRule?.startMinute ?: occ.event.startMinute
        val baseEnd = occ.dayRule?.endMinute ?: occ.event.endMinute
        var s by remember { mutableStateOf(ov?.startMinute) }
        var en by remember { mutableStateOf(ov?.endMinute) }
        var picking by remember { mutableStateOf<String?>(null) }
        var also by remember { mutableStateOf(ov?.alsoTake ?: occ.event.alsoTake) }
        var none by remember { mutableStateOf(ov?.noTransport ?: occ.event.noTransport) }
        var skipPeople by remember { mutableStateOf(ov?.skipPeopleConflicts ?: false) }
        val effS = s ?: baseStart
        val effE = en ?: baseEnd
        val badTime = !occ.allDay && effE <= effS
        val baseDrop = occ.dayRule?.dropOffPersonId ?: occ.event.dropOffPersonId
        val basePick = occ.dayRule?.pickUpPersonId ?: occ.event.pickUpPersonId
        AlertDialog(
            onDismissRequest = { changingDay = false },
            title = { Text("Zmiana: ${day.longLabel().lowercase()}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!occ.allDay) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { picking = "s" }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("Od ${minutesLabel(effS)}") }
                            OutlinedButton(onClick = { picking = "e" }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("Do ${minutesLabel(effE)}") }
                        }
                        if (badTime) Text("Koniec musi być po początku", color = sf.error.main, style = MaterialTheme.typography.bodySmall)
                    }
                    NotApplicableRow(none, if (occ.event.noTransport) "W całej serii transport nie dotyczy" else "Nie trzeba nikogo wozić tego dnia") { none = it }
                    if (!none) {
                        PersonChoice("Zawozi", drop, data.persons, "jak w serii (${personName(data.persons, null, baseDrop)})") { drop = it }
                        PersonChoice("Odbiera", pick, data.persons, "jak w serii (${personName(data.persons, null, basePick)})") { pick = it }
                    }
                    if (occ.people.isNotEmpty()) {
                        NotApplicableRow(skipPeople, "Dotyczy: ${occ.people.joinToString { it.name }}", title = "Nie sprawdzaj kolizji dorosłych") { skipPeople = it }
                    }
                    androidx.compose.material3.OutlinedTextField(also, { also = it }, label = { Text("Zabierz też (tylko ten dzień)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Zmiana dotyczy tylko tego terminu. Pozostałe terminy serii zostają bez zmian.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(enabled = !badTime, onClick = {
                    changingDay = false
                    onSetOverride(drop, pick, s?.takeIf { it != baseStart }, en?.takeIf { it != baseEnd }, also.trim().takeIf { it != occ.event.alsoTake.trim() }, none.takeIf { it != occ.event.noTransport }, skipPeople)
                }) { Text("Zapisz") }
            },
            dismissButton = {
                Row {
                    if (ov != null) TextButton(onClick = { changingDay = false; onSetOverride(null, null, null, null, null, null, false) }) { Text("Cofnij zmianę") }
                    TextButton(onClick = { changingDay = false }) { Text("Anuluj") }
                }
            },
        )
        picking?.let { which ->
            MinutePickerDialog(
                title = if (which == "s") "Początek" else "Koniec",
                minutes = if (which == "s") effS else effE,
                onDismiss = { picking = null },
                onPick = { v ->
                    if (which == "s") { val len = (effE - effS).coerceAtLeast(30); s = v; en = (v + len).coerceAtMost(23 * 60 + 59) } else en = v
                    picking = null
                },
            )
        }
    }
    if (confirmSplit && occ != null) {
        val parts = remember(occ.event) { pl.sportfamily.app.domain.EventSplit.split(occ.event) }
        AlertDialog(
            onDismissRequest = { confirmSplit = false },
            title = { Text("Rozdzielić na osobne zajęcia (${parts.size})?") },
            text = {
                Text(
                    "Zamiast jednego zajęcia \"${occ.event.title}\" powstanie ${parts.size} osobnych, po jednym na dzień: " +
                        parts.joinToString("; ") { p ->
                            val d = LocalDate.ofEpochDay(p.startDay).shortLabel()
                            if (p.allDay) "$d cały dzień" else "$d ${pl.sportfamily.app.domain.Planner.minuteToTime(p.startMinute).let { "%d:%02d".format(it.hour, it.minute) }} do ${pl.sportfamily.app.domain.Planner.minuteToTime(p.endMinute).let { "%d:%02d".format(it.hour, it.minute) }}"
                        } +
                        ". Dzieci, miejsce, osoby wożące i lista rzeczy skopiują się do każdego. Każde zajęcie edytujesz potem osobno.",
                )
            },
            confirmButton = { TextButton(onClick = { confirmSplit = false; onSplit() }) { Text("Rozdziel") } },
            dismissButton = { TextButton(onClick = { confirmSplit = false }) { Text("Anuluj") } },
        )
    }
    if (confirmDelete && occ != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(if (occ.event.repeatDays != 0) "Usunąć całą serię?" else "Usunąć wydarzenie?") },
            text = {
                Text(
                    if (occ.event.repeatDays != 0) "Znikną wszystkie terminy \"${occ.event.title}\". Żeby usunąć tylko ten jeden dzień, użyj \"Odwołaj ten\"."
                    else "\"${occ.event.title}\" zostanie usunięte razem z listą rzeczy."
                )
            },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Usuń", color = sf.error.main) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Anuluj") } },
        )
    }
    if (confirmCancel && occ != null) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text("Odwołać ten termin?") },
            text = { Text("${occ.event.title}, ${day.longLabel()}. Pozostałe terminy serii zostaną.") },
            confirmButton = { TextButton(onClick = { confirmCancel = false; onCancelOccurrence() }) { Text("Odwołaj") } },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("Zostaw") } },
        )
    }
}

@Composable
private fun Detail(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String?) {
    Row(verticalAlignment = Alignment.Top) {
        SfIcon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
/** [warn]: brak osoby to problem (zajęcia z dojazdem). Gdy przewóz nie jest wymagany, np. do szkoły, bez czerwieni. */
private fun TransportRow(label: String, person: pl.sportfamily.app.data.Person?, sub: String?, warn: Boolean = true, notApplicable: Boolean = false) {
    val sf = Sf.colors
    val context = androidx.compose.ui.platform.LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        val bad = person == null && warn
        IconBadge(AppIcons.transport, if (bad) sf.error else sf.brand)
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(
                "$label: " + (person?.name ?: if (notApplicable) "nie dotyczy" else if (warn) "nikt nie przypisany" else "nie ustawiono"),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (bad) sf.error.onContainer else if (person == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (person != null && person.phone.isNotBlank()) {
            IconButton(onClick = { pl.sportfamily.app.ui.dial(context, person.phone) }) {
                SfIcon(AppIcons.telefon, "Zadzwoń: ${person.name}", tint = sf.brand.main)
            }
        }
    }
}

private fun e0IsLessons(o: Occurrence) = o.event.category == pl.sportfamily.app.data.Category.SCHOOL && (o.event.schoolKind == null || o.event.schoolKind == pl.sportfamily.app.data.SchoolKind.LESSONS)
