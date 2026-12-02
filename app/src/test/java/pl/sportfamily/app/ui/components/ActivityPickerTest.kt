package pl.sportfamily.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.sportfamily.app.data.Category

class ActivityPickerTest {
    @Test fun everyPickedTitleGivesBackTheSameIcon() {
        val bad = pickerGroups(Category.SPORT).flatMap { it.icons }.filter { matchActivityIcon(titleFor(it))?.key != it.key }
        assertTrue("Ikony, które po wyborze nie wracają: " + bad.joinToString { "${it.name} -> ${titleFor(it)}" }, bad.isEmpty())
    }

    @Test fun sportGroupsComeFirstForSport() {
        assertEquals(Category.SPORT, pickerGroups(Category.SPORT).first().category)
        assertEquals(Category.EXTRA, pickerGroups(Category.EXTRA).first().category)
    }

    @Test fun everyIconIsOfferedOnce() {
        val all = pickerGroups(Category.EXTRA).flatMap { it.icons }
        assertEquals(all.size, all.map { it.key }.toSet().size)
    }
}

class ManualIconTest {
    private fun ev(title: String, key: String?) = pl.sportfamily.app.data.EventEntity(
        title = title, category = Category.EXTRA, startDay = 0, iconKey = key,
    )

    @Test fun manualIconWinsOverTitle() {
        val maths = ActivityIcons.first { it.name.contains("atemat", ignoreCase = true) }
        assertEquals(maths.key, eventSfIcon(ev("Zajęcia u pani Ani", maths.key)).key)
        assertEquals(maths.key, eventSfIcon(ev("Szachy", maths.key)).key)
    }

    @Test fun noManualIconFallsBackToTitle() {
        assertEquals(matchActivityIcon("Szachy")?.key, eventSfIcon(ev("Szachy", null)).key)
    }
}
