package pl.sportfamily.app.domain

import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.SchoolKind
import java.text.Normalizer
import java.time.LocalDate
import java.time.LocalDateTime

/** Czynności, które aplikacja rozpoznaje w wydarzeniach i zlicza w statystykach rodziny. */
enum class ActivityKind(val label: String) {
    TRAINING("Treningi"), TENNIS("Tenis"), FOOTBALL("Piłka nożna"), SWIM("Pływanie"), GYM("Siłownia i fitness"), BIKE_RUN("Bieganie i rower"),
    TOURNAMENT("Turnieje i zawody"), EXTRA("Zajęcia dodatkowe"), LANG("Języki obce"), MUSIC("Muzyka"), TUTOR("Korepetycje"),
    TEST("Sprawdziany"), QUIZ("Kartkówki"), PROJECT("Projekty i prace domowe"), SCHOOL_EVENT("Wydarzenia szkolne"), MEETING("Zebrania i wywiadówki"),
    DOCTOR("Wizyty u lekarza"), DENTIST("Dentysta"), HAIR("Fryzjer"),
    BIRTHDAY("Urodziny"), GUESTS("Goście"), OUTING("Wyjścia"), CULTURE("Kino, teatr, koncert"), TRIP("Obozy i wyjazdy"), CEREMONY("Uroczystości rodzinne"),
    ERRANDS("Sprawy i zakupy"),
}

/** Statystyki jednej osoby: ile razy była na czynności, ile razy zawiozła i odebrała dziecko. */
data class MemberActivityStats(val counts: Map<ActivityKind, Int>, val drops: Int, val pickups: Int) {
    val total: Int get() = counts.values.sum()
    val isEmpty: Boolean get() = counts.isEmpty() && drops == 0 && pickups == 0
}

object FamilyStats {
    private val keywords: List<Pair<ActivityKind, List<String>>> = listOf(
        ActivityKind.TOURNAMENT to listOf("turniej", "zawody", "mistrzost", "puchar", "sparing"),
        ActivityKind.DENTIST to listOf("dentyst", "stomatolog", "ortodont"),
        ActivityKind.DOCTOR to listOf("lekarz", "przychodn", "pediatr", "szczepien", "okulist", "badanie", "laryngolog", "kardiolog", "wizyta"),
        ActivityKind.HAIR to listOf("fryzjer"),
        ActivityKind.MEETING to listOf("zebrani", "wywiadowk", "konsultacj"),
        ActivityKind.BIRTHDAY to listOf("urodzin", "imienin"),
        ActivityKind.CEREMONY to listOf("komuni", "chrzest", "slub", "wesele", "msza", "pogrzeb", "bierzmowan"),
        ActivityKind.TRIP to listOf("oboz", "koloni", "wyjazd", "wakacj", "wycieczk"),
        ActivityKind.CULTURE to listOf("kino", "teatr", "koncert", "film", "opera", "muzeum", "wystaw"),
        ActivityKind.ERRANDS to listOf("urzad", "bank", "poczta", "zakupy", "sklep", "paczk"),
        ActivityKind.TUTOR to listOf("korepet"),
        ActivityKind.LANG to listOf("angiel", "niemiec", "hiszpan", "francus", "wlosk", "jezyk"),
        ActivityKind.MUSIC to listOf("pian", "gitar", "skrzyp", "muzyk", "spiew", "perkus", "wokal", "flet"),
        ActivityKind.SWIM to listOf("basen", "plyw"),
        ActivityKind.TENNIS to listOf("tenis"),
        ActivityKind.FOOTBALL to listOf("pilka nozn", "futbol"),
        ActivityKind.GYM to listOf("silown", "fitness", "gym", "joga", "pilates", "crossfit"),
        ActivityKind.BIKE_RUN to listOf("rower", "bieg", "biegan"),
    )

    private fun fold(s: String) = Normalizer.normalize(s.lowercase().replace('ł', 'l'), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    /** Do której czynności należy termin; null = nie liczymy (np. zwykłe lekcje w szkole). Jedno wydarzenie to jedna czynność. */
    fun classify(o: Occurrence): ActivityKind? {
        val e = o.event
        if (e.category == Category.SCHOOL) {
            val t = fold(e.title)
            return when {
                keywords.first { it.first == ActivityKind.MEETING }.second.any { it in t } -> ActivityKind.MEETING
                e.schoolKind == SchoolKind.TEST -> ActivityKind.TEST
                e.schoolKind == SchoolKind.QUIZ -> ActivityKind.QUIZ
                e.schoolKind == SchoolKind.HOMEWORK || e.schoolKind == SchoolKind.PROJECT -> ActivityKind.PROJECT
                e.schoolKind == SchoolKind.SCHOOL_EVENT -> ActivityKind.SCHOOL_EVENT
                e.schoolKind == SchoolKind.OUTING -> ActivityKind.OUTING
                else -> null
            }
        }
        val t = fold(e.title)
        // Jednoznaczna kategoria wygrywa ze słowami z nazwy: "Operacja" u lekarza to nie opera.
        when (e.category) {
            Category.DOCTOR -> return if (keywords.first { it.first == ActivityKind.DENTIST }.second.any { it in t }) ActivityKind.DENTIST else ActivityKind.DOCTOR
            Category.BIRTHDAY -> return ActivityKind.BIRTHDAY
            Category.GUESTS -> return ActivityKind.GUESTS
            else -> Unit
        }
        keywords.firstOrNull { (_, words) -> words.any { it in t } }?.let { return it.first }
        return when (e.category) {
            Category.OUTING -> ActivityKind.OUTING
            Category.TRIP -> ActivityKind.TRIP
            Category.SPORT -> ActivityKind.TRAINING
            Category.EXTRA -> ActivityKind.EXTRA
            else -> null
        }
    }

    /**
     * Statystyki [memberId] (dziecko: id dodatnie, dorosły: ujemne, jak w [Occurrence.attendees]) z odbytych czynności
     * (zakończonych przed [now]) między [from] i [to]. Dorosły zlicza tylko to, w czym uczestniczył, oraz kursy z dzieckiem.
     */
    fun forMember(occ: List<Occurrence>, memberId: Long, from: LocalDate, to: LocalDate, now: LocalDateTime): MemberActivityStats {
        val done = occ.filter { !it.date.isBefore(from) && !it.date.isAfter(to) && !it.end.isAfter(now) }
        val counts = HashMap<ActivityKind, Int>()
        done.filter { o -> o.attendees.any { it.id == memberId } }.forEach { o -> classify(o)?.let { counts.merge(it, 1, Int::plus) } }
        var drops = 0
        var pickups = 0
        if (memberId < 0) {
            val personId = -memberId
            drops = done.count { it.needsDropOff && it.dropOff?.id == personId }
            pickups = done.count { it.needsPickUp && it.pickUp?.id == personId }
        }
        return MemberActivityStats(counts.toMap(), drops, pickups)
    }
}
