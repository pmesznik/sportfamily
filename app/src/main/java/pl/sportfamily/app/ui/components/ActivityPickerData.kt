package pl.sportfamily.app.ui.components

import pl.sportfamily.app.data.Category

/** Grupa ikon w oknie wyboru zajęć. */
class PickerGroup(val title: String, val icons: List<ActivityIcon>, val category: Category)

private val SportGroups = setOf("Sport: piłki i rakiety", "Sport: siła i ruch", "Sport: woda i zima")

/** Kategoria wydarzenia sugerowana przez grupę ikon: sport, rodzina albo zajęcia dodatkowe. */
private fun categoryOf(group: String): Category = when {
    group in SportGroups -> Category.SPORT
    group == "Rodzina i ważne" -> Category.FAMILY
    group == "Szkoła" -> Category.SCHOOL
    else -> Category.EXTRA
}

/**
 * Grupy ikon do wyboru dla danego rodzaju wydarzenia: pasujące do rodzaju na górze, reszta niżej.
 * Sport: sporty. Zajęcia dodatkowe: muzyka, sztuka, języki itd. Rodzina i ważne: urodziny, lekarz itd.
 */
fun pickerGroups(category: Category): List<PickerGroup> {
    val activity = ActivityIcons.groupBy { it.group }.map { (g, l) -> PickerGroup(g, l, categoryOf(g)) }
    val family = AppIconPack.values.filter { it.group == "Rodzina i ważne" && it.keywords.isNotEmpty() }
        .let { if (it.isEmpty()) emptyList() else listOf(PickerGroup("Rodzina i ważne", it, Category.FAMILY)) }
    val all = activity + family
    val primary: (PickerGroup) -> Boolean = when (category) {
        Category.SPORT -> { g -> g.category == Category.SPORT }
        Category.EXTRA, Category.SCHOOL -> { g -> g.category == Category.EXTRA }
        Category.FAMILY, Category.IMPORTANT, Category.DOCTOR, Category.BIRTHDAY, Category.GUESTS, Category.OUTING, Category.TRIP -> { g -> g.category == Category.FAMILY }
    }
    return all.filter(primary) + all.filterNot(primary)
}

/** Nazwa wydarzenia po wyborze ikony: taka, po której [matchActivityIcon] na pewno wybierze tę ikonę. */
fun titleFor(icon: ActivityIcon): String {
    val candidates = listOf(icon.name) + icon.keywords.map { it.replaceFirstChar(Char::uppercase) }
    return candidates.firstOrNull { matchActivityIcon(it)?.key == icon.key } ?: icon.name
}
