package pl.sportfamily.app

import pl.sportfamily.app.ui.components.SfIcon

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import pl.sportfamily.app.ui.theme.Sf
import pl.sportfamily.app.ui.theme.ThemeMode
import pl.sportfamily.app.ui.theme.ThemeSettings
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import pl.sportfamily.app.ui.components.pressScale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import pl.sportfamily.app.data.Child
import pl.sportfamily.app.ui.MainViewModel
import pl.sportfamily.app.ui.components.AppIcons
import pl.sportfamily.app.ui.calendar.CalendarScreen
import pl.sportfamily.app.ui.children.ChildrenScreen
import pl.sportfamily.app.ui.event.EditEventScreen
import pl.sportfamily.app.ui.event.EventDetailScreen
import pl.sportfamily.app.ui.more.MoreScreen
import pl.sportfamily.app.ui.tasks.TasksScreen
import pl.sportfamily.app.ui.theme.ChildPalette
import pl.sportfamily.app.ui.theme.SportFamilyTheme
import pl.sportfamily.app.ui.today.TodayScreen
import pl.sportfamily.app.update.UpdateBanner
import java.time.LocalDate

// FragmentActivity: potrzebna do systemowego okna odcisku palca.
class MainActivity : androidx.fragment.app.FragmentActivity() {
    companion object {
        /** Termin do otwarcia z powiadomienia lub widżetu: (id wydarzenia albo WHOLE_DAY, dzień). */
        val openRequest = kotlinx.coroutines.flow.MutableStateFlow<Pair<Long, Long>?>(null)
    }

    private fun readOpenRequest(intent: android.content.Intent?) {
        val id = intent?.getLongExtra(pl.sportfamily.app.notify.Notifier.EXTRA_EVENT, -1L) ?: -1L
        val day = intent?.getLongExtra(pl.sportfamily.app.notify.Notifier.EXTRA_DAY, Long.MIN_VALUE) ?: Long.MIN_VALUE
        if (id >= 0 && day != Long.MIN_VALUE) openRequest.value = id to day
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readOpenRequest(intent)
    }

    private val askNotifications = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
        pl.sportfamily.app.notify.ReminderScheduler.requestRefresh(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) readOpenRequest(intent)
        // Raz pytamy o zgodę na powiadomienia (Android 13+). Później można ją włączyć w Więcej > Przypomnienia.
        if (android.os.Build.VERSION.SDK_INT >= 33 && !pl.sportfamily.app.notify.Notifier.canNotify(this) &&
            !pl.sportfamily.app.notify.ReminderSettings.askedForPermission(this)
        ) {
            pl.sportfamily.app.notify.ReminderSettings.setAskedForPermission(this)
            askNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        ThemeSettings.load(this)
        enableEdgeToEdge()
        setContent {
            val mode by ThemeSettings.mode.collectAsState()
            val dark = when (mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // Jasne lub ciemne ikony paska stanu zgodnie z wybranym motywem, nie z systemem.
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }
            SportFamilyTheme(dark = dark) { App() }
        }
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector, val iconOn: ImageVector)

private val Tabs get() = listOf(
    Tab("today", "Dzisiaj", AppIcons.tabDzisiaj, AppIcons.tabDzisiajOn),
    Tab("calendar", "Kalendarz", AppIcons.tabKalendarz, AppIcons.tabKalendarzOn),
    Tab("children", "Rodzina", AppIcons.tabDzieci, AppIcons.tabDzieciOn),
    Tab("tasks", "Zadania", AppIcons.tabZadania, AppIcons.tabZadaniaOn),
    Tab("more", "Więcej", AppIcons.tabWiecej, AppIcons.tabWiecej),
)

@Composable
private fun App(vm: MainViewModel = viewModel()) {
    val nav = rememberNavController()
    val data by vm.data.collectAsState()
    val now by vm.now.collectAsState()
    val today = now.toLocalDate()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    var calendarDay by rememberSaveable { mutableStateOf(LocalDate.now()) }
    fun go(r: String) = nav.navigate(r) {
        popUpTo("today") { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    val open by MainActivity.openRequest.collectAsState()
    LaunchedEffect(open, data != null) {
        val (id, day) = open ?: return@LaunchedEffect
        if (data == null) return@LaunchedEffect
        MainActivity.openRequest.value = null
        if (id == pl.sportfamily.app.notify.Notifier.WHOLE_DAY) {
            calendarDay = LocalDate.ofEpochDay(day)
            go("calendar")
        } else nav.navigate("event/$id/$day") { launchSingleTop = true }
    }
    val onTab = Tabs.any { it.route == route }

    var childRequest by rememberSaveable { mutableStateOf(false) }
    var taskRequest by rememberSaveable { mutableStateOf(false) }
    var shopping by rememberSaveable { mutableStateOf(false) }

    val d = data
    if (d == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    LaunchedEffect(Unit) { vm.autoRefreshLibrus(d.children) }
    // Po powrocie do aplikacji (też z powiadomienia) sprawdza, czy czekają nowości do dodania.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) vm.loadPendingCalendar() }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    val pendingCal by vm.pendingCalendar.collectAsState()
    if (pendingCal.isNotEmpty()) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = vm::dismissPendingCalendar,
            title = { Text("Nowości z Librusa (${pendingCal.size})") },
            text = {
                Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                    pendingCal.take(12).forEach { Text("${it.child.name}: ${pl.sportfamily.app.librus.LibrusSync.describe(it.item)}") }
                    if (pendingCal.size > 12) Text("i ${pendingCal.size - 12} więcej")
                    Text("Dodać do kalendarza?")
                }
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { vm.resolvePendingCalendar(true) }) { Text("Dodaj") } },
            dismissButton = {
                androidx.compose.foundation.layout.Row {
                    androidx.compose.material3.TextButton(onClick = vm::dismissPendingCalendar) { Text("Później") }
                    androidx.compose.material3.TextButton(onClick = { vm.resolvePendingCalendar(false) }) { Text("Nie dodawaj") }
                }
            },
        )
    }
    val news by vm.gradeNews.collectAsState()
    if (news.isNotEmpty()) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = vm::dismissGradeNews,
            title = { Text(if (news.size == 1) "Nowa ocena" else "Nowe oceny (${news.size})") },
            text = {
                Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    news.take(12).forEach { (child, g) ->
                        Text(
                            "$child: ${g.subject}, ${g.grade}" + listOf(g.category, g.date).filter { it.isNotBlank() }.joinToString(prefix = " (", postfix = ")"),
                        )
                    }
                    if (news.size > 12) Text("i ${news.size - 12} więcej w panelu Szkoła")
                }
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = vm::dismissGradeNews) { Text("OK") } },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            // Tło pod paskiem stanu, żeby przewijana treść nie wchodziła pod godzinę i ikony.
            Column(Modifier.background(MaterialTheme.colorScheme.background)) {
                Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars))
                if (onTab) UpdateBanner()
            }
        },
        bottomBar = {
            if (onTab) NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                Tabs.forEach { t ->
                    val sel = route == t.route
                    NavigationBarItem(
                        selected = sel,
                        onClick = { go(t.route) },
                        icon = {
                            val bounce by androidx.compose.animation.core.animateFloatAsState(
                                if (sel) 1.18f else 1f,
                                androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioHighBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium),
                                label = "ikonaZakladki",
                            )
                            SfIcon(if (sel) t.iconOn else t.icon, null, Modifier.graphicsLayer { scaleX = bounce; scaleY = bounce }, cut = MaterialTheme.colorScheme.primaryContainer)
                        },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        },
        floatingActionButton = {
            when (route) {
                "today", "calendar" -> ExtendedFloatingActionButton(
                    onClick = { nav.navigate("edit?id=-1&day=${(if (route == "calendar") calendarDay else today).toEpochDay()}") },
                    icon = { SfIcon(AppIcons.dodaj, null) }, text = { Text("Dodaj") },
                    modifier = Modifier.pressScale(0.92f), containerColor = Sf.colors.accent, contentColor = Sf.colors.onAccent,
                )
                "tasks" -> if (!shopping) ExtendedFloatingActionButton(
                    onClick = { taskRequest = true }, icon = { SfIcon(AppIcons.dodaj, null) }, text = { Text("Zadanie") },
                    modifier = Modifier.pressScale(0.92f), containerColor = Sf.colors.accent, contentColor = Sf.colors.onAccent,
                )
            }
        },
    ) { pad ->
        NavHost(
            nav, startDestination = "today",
            enterTransition = { fadeIn() }, exitTransition = { fadeOut() },
        ) {
            composable("today") {
                TodayScreen(
                    data = d, now = now, contentPadding = pad,
                    onOpen = { o -> nav.navigate("event/${o.event.id}/${o.date.toEpochDay()}") },
                    onToggleCheck = { id, day -> vm.toggleCheck(id, day) },
                    onToggleTask = vm::toggleTask,
                    onSeedDemo = vm::seedDemo,
                    onAddChild = { go("children"); childRequest = true },
                    onOpenCalendar = { go("calendar") },
                    onOpenTasks = { shopping = false; go("tasks") },
                )
            }
            composable("calendar") {
                CalendarScreen(
                    data = d, today = today, contentPadding = pad,
                    selected = calendarDay, onSelect = { calendarDay = it },
                    onOpen = { o -> nav.navigate("event/${o.event.id}/${o.date.toEpochDay()}") },
                    onSearch = { nav.navigate("search") { launchSingleTop = true } },
                    librus = vm.librusStatus.collectAsState().value, onRefreshLibrus = { vm.refreshLibrus(d.children) },
                )
            }
            composable("search") {
                pl.sportfamily.app.ui.search.SearchScreen(
                    data = d, today = today, contentPadding = pad,
                    onBack = { nav.popBackStack() },
                    onOpen = { o -> nav.navigate("event/${o.event.id}/${o.date.toEpochDay()}") },
                )
            }
            composable("school") {
                pl.sportfamily.app.ui.school.SchoolScreen(
                    data = d, today = today, contentPadding = pad,
                    onBack = { nav.popBackStack() },
                )
            }
            composable("children") {
                ChildrenScreen(
                    data = d, now = now, contentPadding = pad,
                    editRequest = if (childRequest) Child(name = "", colorArgb = ChildPalette[d.children.size % ChildPalette.size]) else null,
                    onEditRequestHandled = { childRequest = false },
                    onSavePerson = vm::savePerson,
                    onSave = vm::saveChild, onDelete = vm::deleteChild,
                    onOpenSchool = { nav.navigate("school") { launchSingleTop = true } },
                )
            }
            composable("tasks") {
                if (shopping) pl.sportfamily.app.ui.tasks.ShoppingScreen(
                    items = vm.shopping.collectAsState().value, custom = vm.customProducts.collectAsState().value, contentPadding = pad,
                    onShowTasks = { shopping = false },
                    onSave = vm::saveShopping, onDelete = vm::deleteShopping, onClearBought = vm::clearBought,
                    onSaveProduct = vm::saveCustomProduct, onDeleteProduct = vm::deleteCustomProduct,
                ) else TasksScreen(
                    data = d, today = today, contentPadding = pad,
                    addRequest = taskRequest, onAddRequestHandled = { taskRequest = false },
                    onToggle = vm::toggleTask, onSave = vm::saveTask, onDelete = vm::deleteTask,
                    onShowShopping = { shopping = true },
                )
            }
            composable("more") {
                val draft by vm.importDraft.collectAsState()
                val msg by vm.message.collectAsState()
                MoreScreen(
                    d, pad, onSavePerson = vm::savePerson, onDeletePerson = vm::deletePerson, onSeedDemo = vm::seedDemo,
                    importDraft = draft, message = msg,
                    onImport = { vm.message.value = null; vm.readImport(it) },
                    onExport = { vm.message.value = null; vm.export(it) },
                    onConfirmImport = { o, r -> vm.confirmImport(o, r) },
                    onDismissImport = { vm.importDraft.value = null },
                    onAddDayOff = { d, l -> vm.addSchoolDayOff(d, l) },
                    onDeleteDayOff = { vm.deleteSchoolDayOff(it) },
                    onOpenSchool = { nav.navigate("school") { launchSingleTop = true } },
                )
            }
            composable(
                "event/{id}/{day}",
                arguments = listOf(navArgument("id") { type = NavType.LongType }, navArgument("day") { type = NavType.LongType }),
                enterTransition = {
                    scaleIn(androidx.compose.animation.core.spring(0.8f, androidx.compose.animation.core.Spring.StiffnessMediumLow), initialScale = 0.82f,
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.3f)) +
                        slideInVertically(androidx.compose.animation.core.spring(0.8f, androidx.compose.animation.core.Spring.StiffnessMediumLow)) { it / 6 } +
                        fadeIn(androidx.compose.animation.core.tween(220))
                },
                popExitTransition = {
                    scaleOut(androidx.compose.animation.core.tween(220), targetScale = 0.88f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.3f)) +
                        fadeOut(androidx.compose.animation.core.tween(200))
                },
            ) { entry ->
                val id = entry.arguments!!.getLong("id")
                val day = LocalDate.ofEpochDay(entry.arguments!!.getLong("day"))
                EventDetailScreen(
                    data = d, eventId = id, day = day,
                    onBack = { nav.popBackStack() },
                    onEdit = { nav.navigate("edit?id=$id&day=${day.toEpochDay()}") },
                    onToggleCheck = { item, dd -> vm.toggleCheck(item, dd) },
                    onCancelOccurrence = { vm.cancelOccurrence(id, day); nav.popBackStack() },
                    onDelete = { vm.deleteEvent(id); nav.popBackStack() },
                    onSplit = { vm.splitEvent(id); nav.popBackStack() },
                    onSetOverride = { d, p, s, e, a, n, sk -> vm.setOverride(id, day, d, p, s, e, a, n, sk) },
                    onAddSchoolTask = { e, kids -> vm.saveEvent(e, kids, emptyList()) },
                    onOpenOccurrence = { o -> nav.navigate("event/${o.event.id}/${o.date.toEpochDay()}") },
                )
            }
            composable(
                "edit?id={id}&day={day}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType; defaultValue = -1L },
                    navArgument("day") { type = NavType.LongType; defaultValue = LocalDate.now().toEpochDay() },
                ),
            ) { entry ->
                val id = entry.arguments!!.getLong("id").takeIf { it > 0 }
                val day = LocalDate.ofEpochDay(entry.arguments!!.getLong("day"))
                EditEventScreen(
                    data = d, eventId = id, initialDay = day,
                    load = vm::loadEvent,
                    onSave = { e, kids, list, rules, people -> vm.saveEvent(e, kids, list, rules, people); nav.popBackStack() },
                    onClose = { nav.popBackStack() },
                )
            }
        }
    }
}
